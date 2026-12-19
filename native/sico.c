#include "llama.h"
#include "mtmd-helper.h"
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#if defined(__linux__) && !defined(_WIN32)
#include <time.h>
#endif

#define CTX_SIZE 2048
#define EVAL_BATCH 512
#define EVAL_UBATCH 512
#define PREFIX_SLOTS 2
#define PREFIX_MAX_STATE (24U * 1024U * 1024U)
#define USER_SPLIT "<|im_end|>\n<|im_start|>user\n"
#define USER_SPLIT_KEEP 11
#define MAI_JSON_SUFFIX "{\"name\":\"mobile_use\",\"arguments\":{\"action\":\""
#define MAI_THINK_SUFFIX "<thinking>\n"
#define MAI_TOOL_BOILERPLATE "<tool_call>\n{\"name\":\"mobile_use\",\"arguments\":{\"action\":\""

static int64_t now_ms(void) {
#if defined(__linux__) && !defined(_WIN32)
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000LL + (int64_t)(ts.tv_nsec / 1000000L);
#else
    return 0;
#endif
}

static int last_timings[6];
int lupa_timing(int idx) { return (idx >= 0 && idx < 6) ? last_timings[idx] : 0; }

// One worker thread per private Android inference service.
static struct llama_model *model;
static struct llama_context *ctx;
static mtmd_context *vision;
static struct llama_sampler *greedy;
static struct llama_sampler_seq_config sampler_cfg;
static int backend_sampler;
static ggml_backend_dev_t devices[2];
static ggml_backend_dev_t saved_htp;
static char *saved_proj;
static int saved_n_batch = 4;
static int active_backend_mode;
static int htp_buffer;
static int observed;

// Radix LCP token buffer for zero-copy multi-turn KV reuse on pure-Transformer text steps (RichTree).
static llama_token live_toks[CTX_SIZE];
static int live_tok_count;
static int live_is_text;

struct spec_entry {
    const char *str;
    llama_token toks[48];
    int n;
};
static struct spec_entry spec_cache[16];
static int spec_cache_len;

struct prefix_slot {
    char *text;
    size_t text_len;
    uint64_t hash;
    uint8_t *state;
    size_t state_size;
    llama_pos n_pos;
    uint64_t stamp;
};
static struct prefix_slot prefix_cache[PREFIX_SLOTS];
static uint64_t cache_clock;
static int live_prefix_slot = -1;
static int last_prefix_slot = -1;

static uint64_t fnv1a(const char *s, size_t n) {
    uint64_t h = 14695981039346656037ULL;
    for (size_t i = 0; i < n; i++) {
        h ^= (unsigned char)s[i];
        h *= 1099511628211ULL;
    }
    return h;
}

static int bytes_eq(const char *a, const char *b, size_t n) {
    for (size_t i = 0; i < n; i++) {
        if (a[i] != b[i]) return 0;
    }
    return 1;
}

static void detect_threads(int npu, int *out_decode, int *out_batch) {
    int batch = 4;
#if defined(__linux__) && !defined(_WIN32)
    long freqs[16];
    long max_freq = 0;
    int read_count = 0;
    int present = 0;
    {
        FILE *fp = fopen("/sys/devices/system/cpu/present", "r");
        if (fp) {
            int lo = 0, hi = 0;
            if (fscanf(fp, "%d-%d", &lo, &hi) == 2 && hi >= lo) present = hi - lo + 1;
            fclose(fp);
        }
    }
    int limit = (present > 0 && present <= 16) ? present : 16;
    for (int i = 0; i < limit; i++) {
        freqs[i] = 0;
        char path[96];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i);
        FILE *f = fopen(path, "r");
        if (f) {
            long khz = 0;
            if (fscanf(f, "%ld", &khz) == 1 && khz > 0) {
                freqs[i] = khz;
                if (khz > max_freq) max_freq = khz;
                read_count++;
            }
            fclose(f);
        }
    }
    if (read_count >= 4 && max_freq > 0) {
        int fast = 0;
        long threshold = (max_freq * 7) / 10;
        for (int i = 0; i < limit; i++) {
            if (freqs[i] >= threshold) fast++;
        }
        batch = fast >= 4 ? (fast > 6 ? 6 : fast) : 4;
    } else if (present >= 8) {
        batch = 6;
    } else if (present >= 4) {
        batch = present;
    }
#else
    batch = 4;
#endif
    *out_batch = npu ? batch : 4;
    *out_decode = 4;
}

// Request one completed matrix product per step. Never read tensor contents.
static bool observe(struct ggml_tensor *t, bool ask, void *arg) {
    if (ask) {
        if (observed) return false;
        return t->op == GGML_OP_MUL_MAT && t->buffer &&
            ggml_backend_buft_get_device(ggml_backend_buffer_get_type(t->buffer)) == devices[0];
    }
    if (t->op == GGML_OP_MUL_MAT && t->buffer &&
        ggml_backend_buft_get_device(ggml_backend_buffer_get_type(t->buffer)) == devices[0]) {
        observed = 1;
    }
    return true;
}
int lupa_observed(void) { return observed; }

static void monitor(enum ggml_log_level level, const char *s, void *arg) {
    if ((strstr(s, "HTP0") || strstr(s, "OpenCL")) && strstr(s, "model buffer size")) htp_buffer = 1;
}

static void free_slot(struct prefix_slot *slot) {
    free(slot->text);
    free(slot->state);
    memset(slot, 0, sizeof(*slot));
}

static int eval_text_direct(const char *s, size_t len, llama_pos *pos) {
    if (!s || len == 0) return 0;
    const struct llama_vocab *vocab = llama_model_get_vocab(model);
    llama_token stack_toks[1024];
    llama_token *toks = stack_toks;
    int cap = 1024;
    int n = llama_tokenize(vocab, s, (int32_t)len, toks, cap, false, true);
    if (n < 0) {
        cap = -n;
        toks = (llama_token *)malloc((size_t)cap * sizeof(llama_token));
        if (!toks) return -1;
        n = llama_tokenize(vocab, s, (int32_t)len, toks, cap, false, true);
    }
    int rc = 0;
    if (n < 0 || *pos + n >= CTX_SIZE) {
        rc = -1;
    } else {
        for (int off = 0; off < n; off += EVAL_BATCH) {
            int chunk = n - off;
            if (chunk > EVAL_BATCH) chunk = EVAL_BATCH;
            if (llama_decode(ctx, llama_batch_get_one(toks + off, chunk))) { rc = -1; break; }
            *pos += chunk;
        }
    }
    if (toks != stack_toks) free(toks);
    return rc;
}

static int ensure_vision(void) {
    if (vision) return 0;
    if (!model || !saved_proj || !saved_proj[0]) return -4;
    struct mtmd_context_params vp = mtmd_context_params_default();
    vp.n_threads = saved_n_batch;
    vp.warmup = false;
    vp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_AUTO;
    vp.image_max_tokens = 512;
    if (active_backend_mode == 1 && saved_htp) {
        vp.use_gpu = true;
        vp.device = saved_htp;
        vision = mtmd_init_from_file(saved_proj, model, vp);
        if (vision && !mtmd_support_vision(vision)) {
            mtmd_free(vision);
            vision = NULL;
        }
    }
    if (!vision) {
        vp.use_gpu = false;
        vp.device = NULL;
        vision = mtmd_init_from_file(saved_proj, model, vp);
    }
    if (!vision || !mtmd_support_vision(vision)) {
        if (vision) { mtmd_free(vision); vision = NULL; }
        return -4;
    }
    return 0;
}

static int can_trim_text_kv(void) {
    return model && ctx &&
        !llama_model_is_recurrent(model) &&
        !llama_model_is_hybrid(model);
}

int lupa_trim_vision(void) {
    if (!vision) return 0;
    mtmd_free(vision);
    vision = NULL;
    return 1;
}

static int eval_prefix(const char *prefix, size_t len, llama_pos *out_pos) {
    uint64_t h = fnv1a(prefix, len);
    for (int i = 0; i < PREFIX_SLOTS; i++) {
        struct prefix_slot *slot = &prefix_cache[i];
        if (slot->text && slot->text_len == len && slot->hash == h &&
            bytes_eq(slot->text, prefix, len)) {
            if (live_prefix_slot == i) {
                slot->stamp = ++cache_clock;
                *out_pos = slot->n_pos;
                return 1;
            }
            // Pure Transformer (Qwen3-VL / MAI-UI-8B): zero-copy instant KV trim on-device!
            if (last_prefix_slot == i && slot->n_pos > 0 && can_trim_text_kv()) {
                llama_memory_t mem = llama_get_memory(ctx);
                if (llama_memory_seq_rm(mem, 0, slot->n_pos, -1) &&
                    llama_memory_seq_pos_max(mem, 0) == slot->n_pos - 1) {
                    slot->stamp = ++cache_clock;
                    live_prefix_slot = i;
                    *out_pos = slot->n_pos;
                    return 1;
                }
            }
            // Fallback for hybrid recurrent models (Qwen3.5 / Sico-GUI-4B) or slot switches.
            if (slot->state && slot->state_size > 0) {
                llama_memory_clear(llama_get_memory(ctx), false);
                size_t rd = llama_state_seq_set_data(ctx, slot->state, slot->state_size, 0);
                if (rd > 0 && rd == slot->state_size) {
                    slot->stamp = ++cache_clock;
                    live_prefix_slot = i;
                    last_prefix_slot = i;
                    *out_pos = slot->n_pos;
                    return 1;
                }
                free_slot(slot);
            }
        }
    }

    live_prefix_slot = -1;
    last_prefix_slot = -1;
    llama_memory_clear(llama_get_memory(ctx), false);
    llama_pos pos = 0;
    if (eval_text_direct(prefix, len, &pos)) return -1;

    int victim = 0;
    for (int i = 1; i < PREFIX_SLOTS; i++) {
        if (!prefix_cache[i].text || prefix_cache[i].stamp < prefix_cache[victim].stamp) {
            victim = i;
        }
    }
    char *copy = (char *)malloc(len + 1);
    if (copy) {
        memcpy(copy, prefix, len);
        copy[len] = 0;
        uint8_t *buf = NULL;
        size_t sz = 0;
        // Skip RAM state snapshot for pure Transformers (MAI-UI-8B): saves ~24 MB RAM + ~40 ms on step 0.
        if (!can_trim_text_kv()) {
            sz = llama_state_seq_get_size(ctx, 0);
            if (sz > 0 && sz <= PREFIX_MAX_STATE) {
                buf = (uint8_t *)malloc(sz);
                if (buf) {
                    size_t wr = llama_state_seq_get_data(ctx, buf, sz, 0);
                    if (wr != sz) { free(buf); buf = NULL; sz = 0; }
                } else {
                    sz = 0;
                }
            } else {
                sz = 0;
            }
        }
        free_slot(&prefix_cache[victim]);
        prefix_cache[victim].text = copy;
        prefix_cache[victim].text_len = len;
        prefix_cache[victim].hash = h;
        prefix_cache[victim].state = buf;
        prefix_cache[victim].state_size = sz;
        prefix_cache[victim].n_pos = pos;
        prefix_cache[victim].stamp = ++cache_clock;
        live_prefix_slot = victim;
        last_prefix_slot = victim;
    }
    *out_pos = pos;
    return 0;
}

// npu: 0 = CPU, 1 = Hexagon HTP0 (LLM + lazy Vision), 2 = OpenCL GPU (if present)
int lupa_load(const char *weights, const char *proj, int npu) {
    int mode = npu & 3;
    htp_buffer = 0;
    observed = 0;
    live_prefix_slot = -1;
    last_prefix_slot = -1;
    live_tok_count = 0;
    live_is_text = 0;
    spec_cache_len = 0;
    backend_sampler = 0;
    active_backend_mode = mode;
#if defined(__linux__) && !defined(_WIN32)
    setenv("GGML_HEXAGON_POWER_MODE", "burst", 0);
    setenv("GGML_HEXAGON_OPFUSION", "1", 0);
    if (npu & 4) setenv("GGML_HEXAGON_OPPOLL", "0", 1);
    else if (npu & 8) setenv("GGML_HEXAGON_OPPOLL", "100", 1);
    if (npu & 16) setenv("GGML_HEXAGON_RT_REPACK", "0", 1);
#endif
    llama_log_set(monitor, NULL);
    mtmd_helper_log_set(monitor, NULL);
    llama_backend_init();
    devices[0] = NULL;
    devices[1] = NULL;
    saved_htp = (mode == 1) ? ggml_backend_dev_by_name("HTP0") : NULL;
    if (mode == 1) {
        if (!(devices[0] = saved_htp)) return -1;
    } else if (mode == 2) {
        ggml_backend_dev_t gpu = ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_GPU);
        if (!gpu) return -1;
        devices[0] = gpu;
    }
    int n_decode = 4, n_batch = 4;
    detect_threads(mode != 0, &n_decode, &n_batch);
    saved_n_batch = n_batch;
    struct llama_model_params mp = llama_model_default_params();
    mp.devices = devices;
    mp.n_gpu_layers = mode ? 99 : 0;
    if (npu & 32) mp.load_mode = LLAMA_LOAD_MODE_DIRECT_IO;
    else if (npu & 64) mp.load_mode = LLAMA_LOAD_MODE_NONE;
    model = llama_model_load_from_file(weights, mp);
    if (!model) return -2;
    if (!proj || !proj[0]) return -4;
    FILE *pf = fopen(proj, "rb");
    if (!pf) return -4;
    fclose(pf);
    free(saved_proj);
    saved_proj = strdup(proj);
    if (!saved_proj) return -4;
    greedy = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (!greedy) return -4;
    llama_sampler_chain_add(greedy, llama_sampler_init_greedy());
    struct llama_context_params cp = llama_context_default_params();
    cp.n_ctx = CTX_SIZE;
    cp.n_batch = EVAL_BATCH;
    cp.n_ubatch = EVAL_UBATCH;
    cp.n_seq_max = 1;
    cp.n_outputs_max = 1;
    cp.n_outputs_max_per_seq = 1;
    cp.n_threads = n_decode;
    cp.n_threads_batch = n_batch;
    cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_AUTO;
    cp.no_perf = true;
    cp.offload_kqv = true;
    cp.op_offload = true;
    cp.swa_full = false;
    cp.type_k = GGML_TYPE_F16;
    cp.type_v = GGML_TYPE_F16;
    // Enable on-NPU greedy argmax (HTP_OP_ARGMAX) to transfer 4 bytes instead of 608 KB logits over FastRPC.
    sampler_cfg.seq_id = 0;
    sampler_cfg.sampler = greedy;
    if (mode != 0) {
        cp.samplers = &sampler_cfg;
        cp.n_samplers = 1;
    }
    ctx = llama_init_from_model(model, cp);
    if (ctx && cp.n_samplers > 0) {
        backend_sampler = 1;
    } else if (!ctx) {
        cp.samplers = NULL;
        cp.n_samplers = 0;
        ctx = llama_init_from_model(model, cp);
    }
    if (!ctx) return -3;
    vision = NULL; // Lazy-loaded only on visual steps (saves ~752 MB DMA RAM & ~1.2 s on text-only steps!).
    return mode ? (htp_buffer ? 2 : 1) : 0;
}

static int eval_text_radix(const char *prompt, size_t len, llama_pos *out_pos, int *out_lcp, int allow_exact) {
    const struct llama_vocab *vocab = llama_model_get_vocab(model);
    llama_token new_toks[CTX_SIZE];
    int n_new = llama_tokenize(vocab, prompt, (int32_t)len, new_toks, CTX_SIZE - 16, false, true);
    if (n_new <= 0 || n_new >= CTX_SIZE - 16) return -10;

    llama_memory_t mem = llama_get_memory(ctx);
    int lcp = 0;
    if (live_is_text && live_tok_count > 0) {
        int max_keep = allow_exact ? n_new : (n_new - 1);
        int lim = live_tok_count < max_keep ? live_tok_count : max_keep;
        while (lcp < lim && live_toks[lcp] == new_toks[lcp]) lcp++;
        if (allow_exact && lcp == n_new && live_tok_count >= n_new) {
            // Exact prefix already resident in KV cache (0 ms warm!).
            *out_pos = (llama_pos)n_new;
            if (out_lcp) *out_lcp = lcp;
            return 0;
        }
        if (lcp > 0) {
            if (!llama_memory_seq_rm(mem, 0, lcp, -1) ||
                llama_memory_seq_pos_max(mem, 0) != (llama_pos)(lcp - 1)) {
                lcp = 0;
            }
        }
    }
    if (lcp == 0) {
        llama_memory_clear(mem, false);
    }
    live_prefix_slot = -1;
    last_prefix_slot = -1;
    for (int off = lcp; off < n_new; off += EVAL_BATCH) {
        int chunk = n_new - off;
        if (chunk > EVAL_BATCH) chunk = EVAL_BATCH;
        if (llama_decode(ctx, llama_batch_get_one(new_toks + off, chunk))) {
            live_is_text = 0;
            live_tok_count = 0;
            llama_memory_clear(mem, false);
            return -1;
        }
    }
    memcpy(live_toks, new_toks, (size_t)n_new * sizeof(llama_token));
    live_tok_count = n_new;
    live_is_text = 1;
    *out_pos = (llama_pos)n_new;
    if (out_lcp) *out_lcp = lcp;
    return 0;
}

int lupa_warm(const char *prefix) {
    if (!ctx || !prefix || !prefix[0]) return -5;
    size_t len = strlen(prefix);
    const char *split = strstr(prefix, USER_SPLIT);
    if (split) len = (size_t)(split - prefix) + USER_SPLIT_KEEP;
    llama_pos pos = 0;
    if (can_trim_text_kv()) {
        int rc = eval_text_radix(prefix, len, &pos, NULL, 1);
        return rc < 0 ? -7 : (int)pos;
    }
    int rc = eval_prefix(prefix, len, &pos);
    return rc < 0 ? -7 : (int)pos;
}

static void json_scan(const char *s, int from, int to, int *depth, int *in_str, int *esc, int *stop_pos, int stop_on_bracket) {
    for (int c = from; c < to; c++) {
        char ch = s[c];
        if (*in_str) {
            if (*esc) *esc = 0;
            else if (ch == '\\') *esc = 1;
            else if (ch == '"') *in_str = 0;
        } else {
            if (ch == '"') *in_str = 1;
            else if (ch == '{') (*depth)++;
            else if (ch == '}') {
                (*depth)--;
                if (*depth == 0) {
                    *stop_pos = c + 1;
                    return;
                }
            } else if (stop_on_bracket && ch == ']' && *depth == 2) {
                *stop_pos = -(c + 1); // negative signals ']' auto-close "}}"
                return;
            }
        }
    }
}

static const char *action_arg_spec(const char *act, int len, int *stop_on_bracket) {
    *stop_on_bracket = 0;
    if ((len == 5 && bytes_eq(act, "click", 5)) ||
        (len == 10 && bytes_eq(act, "long_press", 10)) ||
        (len == 12 && bytes_eq(act, "double_click", 12))) {
        *stop_on_bracket = 1;
        return ",\"coordinate\":[";
    }
    if (len == 4 && bytes_eq(act, "drag", 4)) return ",\"start_coordinate\":[";
    if ((len == 4 && bytes_eq(act, "open", 4)) ||
        (len == 6 && bytes_eq(act, "answer", 6)) ||
        (len == 8 && bytes_eq(act, "ask_user", 8))) {
        return ",\"text\":\"";
    }
    if (len == 5 && bytes_eq(act, "swipe", 5)) return ",\"direction\":\"";
    if (len == 13 && bytes_eq(act, "system_button", 13)) return ",\"button\":\"";
    if (len == 9 && bytes_eq(act, "terminate", 9)) return ",\"status\":\"";
    return NULL;
}

static int tokenize_spec_cached(const struct llama_vocab *vocab, const char *inj, llama_token *dst, int cap) {
    for (int i = 0; i < spec_cache_len; i++) {
        if (strcmp(spec_cache[i].str, inj) == 0) {
            int n = spec_cache[i].n;
            if (n > cap) return 0;
            memcpy(dst, spec_cache[i].toks, (size_t)n * sizeof(llama_token));
            return n;
        }
    }
    int n = llama_tokenize(vocab, inj, (int32_t)strlen(inj), dst, cap, false, true);
    if (n > 0 && n <= 48 && spec_cache_len < 16) {
        spec_cache[spec_cache_len].str = inj;
        memcpy(spec_cache[spec_cache_len].toks, dst, (size_t)n * sizeof(llama_token));
        spec_cache[spec_cache_len].n = n;
        spec_cache_len++;
    }
    return n;
}

static int decode_with_inject(const struct llama_vocab *vocab, llama_token first_tok, const char *inj, llama_pos *pos, char *out, int *used, int cap) {
    llama_token toks[64];
    toks[0] = first_tok;
    int n_total = 1;
    size_t slen = inj ? strlen(inj) : 0;
    if (slen > 0 && *used + (int)slen < cap - 1) {
        int n_inj = tokenize_spec_cached(vocab, inj, toks + 1, 63);
        if (n_inj > 0 && *pos + 1 + n_inj < CTX_SIZE) {
            n_total = 1 + n_inj;
        } else {
            slen = 0;
        }
    } else {
        slen = 0;
    }
    if (llama_decode(ctx, llama_batch_get_one(toks, n_total))) return -9;
    if (live_is_text && live_tok_count + n_total < CTX_SIZE) {
        memcpy(live_toks + live_tok_count, toks, (size_t)n_total * sizeof(llama_token));
        live_tok_count += n_total;
    } else if (live_is_text) {
        live_is_text = 0;
        live_tok_count = 0;
    }
    *pos += n_total;
    if (slen > 0) {
        memcpy(out + *used, inj, slen);
        *used += (int)slen;
        out[*used] = 0;
    }
    return n_total;
}

int lupa_step(const char *prompt, const unsigned char *rgb, int w, int h, char *out, int cap) {
    observed = 0;
    memset(last_timings, 0, sizeof(last_timings));
    int64_t t0 = now_ms();
    bool text_only = (!rgb && !w && !h);
    if (!ctx || !greedy || !prompt || cap <= 1 ||
        (!text_only && (!rgb || w <= 0 || h <= 0 || w > 1536 || h > 1536))) return -5;

    llama_pos pos = 0;
    size_t kv_used = 0;
    size_t prompt_len = strlen(prompt);
    int64_t t1 = t0;
    int rc = 0;
    int lcp = 0;

    // Fast-path: Radix LCP zero-copy KV reuse for pure-Transformer text steps (RichTree).
    if (text_only && can_trim_text_kv()) {
        rc = eval_text_radix(prompt, prompt_len, &pos, &lcp, 0);
        kv_used = (size_t)pos;
        t1 = t0; // prefix trim is folded into radix eval
    } else {
        live_is_text = 0;
        live_tok_count = 0;
        if (!text_only && ensure_vision() != 0) return -4;
        mtmd_bitmap *image = text_only ? NULL : mtmd_bitmap_init(w, h, rgb);
        if (!text_only && !image) return -6;

        const char *eval_text = prompt;
        size_t eval_len = prompt_len;
        const char *split = strstr(prompt, USER_SPLIT);
        if (split && (size_t)(split - prompt) > 0) {
            size_t prefix_len = (size_t)(split - prompt) + USER_SPLIT_KEEP;
            if (eval_prefix(prompt, prefix_len, &pos) >= 0) {
                eval_text = prompt + prefix_len;
                eval_len -= prefix_len;
            } else {
                live_prefix_slot = -1;
                last_prefix_slot = -1;
                llama_memory_clear(llama_get_memory(ctx), false);
                pos = 0;
            }
        } else {
            live_prefix_slot = -1;
            last_prefix_slot = -1;
            llama_memory_clear(llama_get_memory(ctx), false);
        }
        t1 = now_ms();
        live_prefix_slot = -1;
        if (text_only) {
            rc = eval_text_direct(eval_text, eval_len, &pos);
            kv_used = (size_t)pos;
        } else {
            mtmd_input_chunks *chunks = mtmd_input_chunks_init();
            if (!chunks) {
                mtmd_bitmap_free(image);
                return -7;
            }
            mtmd_input_text text = { eval_text, eval_len, false, true };
            const mtmd_bitmap *images[] = { image };
            rc = mtmd_tokenize(vision, chunks, &text, images, 1);
            if (!rc) {
                size_t chunk_toks = mtmd_helper_get_n_tokens(chunks);
                if ((size_t)pos + chunk_toks >= CTX_SIZE - 16) {
                    mtmd_input_chunks_free(chunks);
                    mtmd_bitmap_free(image);
                    return -10;
                }
                kv_used = (size_t)pos + chunk_toks;
                rc = mtmd_helper_eval_chunks(vision, ctx, chunks, pos, 0, EVAL_BATCH, true, &pos);
            }
            mtmd_input_chunks_free(chunks);
            mtmd_bitmap_free(image);
        }
    }
    if (rc) return rc == -10 ? -10 : -7;
    last_timings[0] = (int)(t1 - t0);
    last_timings[5] = lcp;

    int64_t t2 = now_ms();
    last_timings[1] = (int)(t2 - t1);
    last_timings[4] = (int)pos;

    size_t jsuf_len = sizeof(MAI_JSON_SUFFIX) - 1;
    size_t tsuf_len = sizeof(MAI_THINK_SUFFIX) - 1;
    // phase: 0=none, 1=thinking, 2=mai_action_name, 3=mai_action_args
    int phase = 0;
    int smart_think = 0;
    int think_tokens = 0;
    int action_start = 0;
    int j_depth = 2, j_str = 1, j_esc = 0;
    int stop_on_bracket = 0;
    if (prompt_len >= jsuf_len && bytes_eq(prompt + prompt_len - jsuf_len, MAI_JSON_SUFFIX, jsuf_len)) {
        phase = 2;
    } else if (prompt_len >= tsuf_len && bytes_eq(prompt + prompt_len - tsuf_len, MAI_THINK_SUFFIX, tsuf_len)) {
        phase = 1;
        smart_think = (strstr(prompt, "<=10 words") != NULL);
    }

    const struct llama_vocab *vocab = llama_model_get_vocab(model);
    int used = 0;
    int n_gen = 0;
    out[0] = 0;
    for (int step = 0; step < 512 && pos < CTX_SIZE - 1 && kv_used < CTX_SIZE - 1; step++) {
        llama_token token = backend_sampler ? llama_get_sampled_token_ith(ctx, -1) : LLAMA_TOKEN_NULL;
        if (token == LLAMA_TOKEN_NULL) token = llama_sampler_sample(greedy, ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        n_gen++;
        int len = llama_token_to_piece(vocab, token, out + used, cap - used - 1, 0, true);
        if (len < 0) { used = -8; break; }
        int prev_used = used;
        used += len;
        out[used] = 0;

        const char *inject = NULL;
        int next_phase = phase;
        int next_stop_bracket = stop_on_bracket;

        if (phase == 1) {
            think_tokens++;
            int tail = prev_used - 16;
            if (tail < 0) tail = 0;
            const char *end_tag = strstr(out + tail, "</thinking>");
            if (end_tag) {
                const char *after = end_tag + 11;
                if (after[0] == 0) {
                    inject = "\n" MAI_TOOL_BOILERPLATE;
                    next_phase = 2;
                } else if (after[0] == '\n' && after[1] == 0) {
                    inject = MAI_TOOL_BOILERPLATE;
                    next_phase = 2;
                }
            } else if (smart_think && think_tokens >= 18 && !strstr(out + tail, "</think")) {
                inject = "</thinking>\n" MAI_TOOL_BOILERPLATE;
                next_phase = 2;
            }
        } else if (phase == 2 || phase == 3) {
            int stop_pos = 0;
            json_scan(out, prev_used, used, &j_depth, &j_str, &j_esc, &stop_pos, phase == 3 ? stop_on_bracket : 0);
            if (stop_pos > 0) {
                used = stop_pos;
                out[used] = 0;
                break;
            }
            if (stop_pos < 0) {
                int br_end = -stop_pos;
                if (br_end + 2 < cap - 1) {
                    used = br_end;
                    out[used++] = '}';
                    out[used++] = '}';
                    out[used] = 0;
                }
                break;
            }
            if (phase == 2 && strchr(out + action_start, '"') != NULL) {
                const char *act_ptr = out + action_start;
                const char *q = strchr(act_ptr, '"');
                if (q) {
                    int act_len = (int)(q - act_ptr);
                    if (act_len == 4 && bytes_eq(act_ptr, "wait", 4)) {
                        int close_at = (int)((q + 1) - out);
                        if (close_at + 2 < cap - 1) {
                            used = close_at;
                            out[used++] = '}';
                            out[used++] = '}';
                            out[used] = 0;
                        }
                        break;
                    }
                    int sb = 0;
                    const char *spec = action_arg_spec(act_ptr, act_len, &sb);
                    next_phase = 3;
                    next_stop_bracket = sb;
                    if (spec) {
                        const char *after = q + 1;
                        size_t alen = strlen(after);
                        size_t slen = strlen(spec);
                        if (alen < slen && bytes_eq(after, spec, alen)) {
                            inject = spec + alen;
                        }
                    }
                }
            }
        }

        int tail = prev_used - 16;
        if (tail < 0) tail = 0;
        if (strstr(out + tail, "</tool_call>") || strstr(out + tail, "</model_answer>")) break;

        int pre_inj_used = used;
        int drc = decode_with_inject(vocab, token, inject, &pos, out, &used, cap);
        if (drc < 0) { used = drc; break; }
        kv_used += (size_t)drc;

        if (phase == 1 && next_phase == 2) {
            if (used > pre_inj_used) {
                phase = 2;
                action_start = used;
                j_depth = 2;
                j_str = 1;
                j_esc = 0;
                stop_on_bracket = 0;
            }
        } else if (phase == 2 && next_phase == 3) {
            phase = 3;
            stop_on_bracket = next_stop_bracket;
            if (used > pre_inj_used) {
                int sp = 0;
                json_scan(out, pre_inj_used, used, &j_depth, &j_str, &j_esc, &sp, 0);
            }
        }
    }
    last_timings[2] = (int)(now_ms() - t2);
    last_timings[3] = n_gen;
    return used;
}
