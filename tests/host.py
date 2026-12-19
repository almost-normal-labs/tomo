import os,subprocess
ld=os.path.abspath('sdk/android-15/lld-bin/lld.exe')
defs={'ggml-base':'ggml_backend_buft_get_device ggml_backend_buffer_get_type','mtmd':'mtmd_helper_log_set mtmd_bitmap_free mtmd_bitmap_init mtmd_context_params_default mtmd_helper_eval_chunks mtmd_init_from_file mtmd_input_chunks_free mtmd_input_chunks_init mtmd_support_vision mtmd_tokenize','ggml':'ggml_backend_dev_by_name','llama':'llama_backend_init llama_batch_get_one llama_context_default_params llama_decode llama_get_memory llama_init_from_model llama_log_set llama_memory_clear llama_model_default_params llama_model_get_vocab llama_model_load_from_file llama_sampler_free llama_sampler_init_greedy llama_sampler_sample llama_token_to_piece llama_vocab_is_eog','msvcrt':'strlen strstr memcpy memset'}
for k,v in defs.items():
 open(k+'.def','w').write('LIBRARY '+k+'.dll\nEXPORTS\n'+'\n'.join(v.split())+'\n')
 subprocess.check_call([ld,'-flavor','link','/dll','/noentry','/machine:x64','/def:'+k+'.def','/implib:'+k+'.lib','/out:'+k+'.dll'])
subprocess.check_call([ld,'-flavor','link','/dll','/noentry','/nodefaultlib','/out:win/lupa.dll','/export:lupa_step','/export:lupa_load','host.obj']+[k+'.lib' for k in defs])



