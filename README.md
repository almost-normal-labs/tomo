# tomo.

**100% offline, privacy-first Android AI GUI agent with hands-free voice control and Qualcomm Hexagon NPU acceleration.**

`tomo.` lets you control your Android phone completely hands-free — built for **accessibility**, driving, or anytime your hands are busy — with **zero cloud APIs, zero root, and zero Shizuku**.

---

## Highlights

- **Always-On Hands-Free Accessibility (`ManosLibres` + `Habla`):**
  - Continuous ultra-light **Silero VAD** (~5 MB RAM) foreground microphone service.
  - Say **«Tomo, ...»** to run any command, continue naturally for 10 seconds without repeating the wake word, and confirm/cancel sensitive actions (**«Sí» / «No»**) purely by voice.
  - Built-in offline **Text-to-Speech** reads answers and permission prompts aloud so `tomo.` works eyes-free.
- **Qualcomm Hexagon HTP NPU Acceleration (`native/sico.c`):**
  - Runs both **LLM (`Q4_0`)** and **Vision projector (`mmproj-Q8_0`)** directly on **Hexagon HTP0** (supports Snapdragon 8 Gen 2 / 3 / Elite / Elite Gen 5 via bundled `v73`–`v85` backends, with automatic CPU fallback on other SoCs).
  - Real **Radix LCP zero-copy KV cache**, on-NPU greedy argmax (`HTP_OP_ARGMAX`), two-phase speculative JSON injection, lazy projector loading, and `MSG_TRIM_VISION` memory management.
- **Smart Hardware Onboarding (`Catalog.java`):**
  - Auto-detects RAM, free storage, and Snapdragon NPU to recommend the ideal verified model pair (1-tap SHA-256 download from Hugging Face):
    - **Potente (12+ GB RAM):** `MAI-UI-8B` + `Parakeet TDT v3 0.6B` (~5.8 GB)
    - **Equilibrado (8 GB RAM):** `MAI-UI-2B` + `Parakeet TDT v3 0.6B` (~2.0 GB)
    - **Ligero (6 GB RAM):** `MAI-UI-2B` + `Canary 180M Flash` (~1.6 GB)
- **Safety-First (`Riesgo.java`):**
  - Acts automatically on safe navigation, queries, alarms, timers, and searches, while **always asking confirmation** before sensitive actions (paying, sending, deleting, confirming, logging out).
- **Tiny Footprint:** **~43 MB APK** (pure Java + C, no bloated framework, no Vosk).

---

## Real Benchmarks (Samsung Galaxy S26 Ultra · Snapdragon SM8850)

Measured on-device with `MAI-UI-8B (i1-Q4_0)` + `mmproj-Q8_0` on Hexagon HTP0 (`F16 KV`, `HTP Argmax`, `Radix LCP`):

| Mode | Warm Click | Warm Answer | Speedup vs 4B Baseline |
|---|---:|---:|---:|
| **TREE (0-vision, RichTree + Radix LCP)** | **807 ms** | **1,495 ms** | **18.3×** |
| **FAST 512px (visual)** | **1,237 ms** | **2,103 ms** | **12.0×** |
| **FAST 640px (visual)** | **1,288 ms** | **2,004 ms** | **11.5×** |
| **SMART 640px (bounded thinking)** | **2,591 ms** | **2,623 ms** | **5.7×** |
| **DETAIL 1024px (full thinking)** | **5,130 ms** | **3,439 ms** | **5.1×–7.6×** |

Local voice transcription (`Parakeet TDT v3 0.6B int8`): **~91 ms warm**.

---

## Requirements

- Android **14+** (API 34+), **ARM64 (`arm64-v8a`)**
- **6 GB RAM** minimum (`MAI-UI-2B` + `Canary 180M`) · **12 GB RAM** recommended (`MAI-UI-8B` + `Parakeet TDT v3`)
- Permissions: Microphone (`RECORD_AUDIO`), Accessibility Service (`tomo.`), and Internet (used strictly to download verified open-source weights from Hugging Face).

---

## Building from Source (Windows PowerShell)

```powershell
# 1. Prepare Android build tools & dependencies (once)
.\prepare.ps1 -Work "$env:TEMP\tomo-sdk"

# 2. Build native C library (liblupa.so + llama.cpp Hexagon HTP)
.\native.ps1 -Work "$env:TEMP\tomo-sdk"

# 3. Compile Java, run unit tests (Test + DecisionTest), package & sign APK
.\build.ps1 -Work "$env:TEMP\tomo-sdk"

# 4. Audit APK native symbols & 16 KB ELF alignment
python .\verify.py "$env:TEMP\tomo-sdk"
```

---

## Architecture

- [`native/sico.c`](native/sico.c) — C bridge to `llama.cpp` + `mtmd` + Hexagon HTP0 (Radix LCP KV, on-NPU argmax, speculative JSON injection, lazy/trimmable vision).
- [`src/ManosLibres.java`](src/ManosLibres.java) & [`src/Habla.java`](src/Habla.java) — Continuous Silero VAD microphone foreground service, wake-word (`Tomo`), voice confirmation, and offline TTS.
- [`src/Voz.java`](src/Voz.java) — `sherpa-onnx` local ASR (`Parakeet TDT v3` & `Canary 180M Flash`) + `Silero VAD`.
- [`src/Catalog.java`](src/Catalog.java) & [`src/Weights.java`](src/Weights.java) — Hardware inspection, model profiles, and SHA-256 verified downloader.
- [`src/Agent.java`](src/Agent.java), [`src/Mission.java`](src/Mission.java), [`src/Router.java`](src/Router.java), [`src/Riesgo.java`](src/Riesgo.java) — Deterministic instant reflexes, RichTree semantic UI serializer, event-driven settle, loop detection, and sensitive-action guardrails.
- [`src/Panel.java`](src/Panel.java), [`src/Superficie.java`](src/Superficie.java), [`src/Mascota.java`](src/Mascota.java) — Native «Sello sereno» UI, compact 40 dp floating bubble, and pixel-art mascots.

---

## License

Licensed under the **Apache License 2.0**. See [`LICENSE`](LICENSE) and [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
