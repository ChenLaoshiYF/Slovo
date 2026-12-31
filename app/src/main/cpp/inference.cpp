#include <jni.h>
#include <llama.h>
#ifdef SLOVO_GPU
#include <ggml-backend.h>
#include <cstring>
#include <cstdio>
#endif
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <mutex>
#include <string>
#include <vector>

namespace {
std::mutex engine_lock;
std::once_flag initialized;
std::atomic<bool> interrupted{false};
llama_model *model = nullptr;
llama_adapter_lora *loaded_adapter = nullptr;
std::string adapter_path;
#ifdef SLOVO_GPU
std::atomic<int> active_layers{0};
ggml_backend_dev_t devices[] = { nullptr, nullptr };
ggml_backend_dev_t slovo_gpu() {
    auto d=ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_GPU);
    // Mobile SoCs typically expose an integrated, shared-memory GPU.
    return d ? d : ggml_backend_dev_by_type(GGML_BACKEND_DEVICE_TYPE_IGPU);
}
#endif

bool stop_requested(void *) {
    return interrupted.load(std::memory_order_relaxed);
}

void log_message(enum ggml_log_level level, const char *message, void *) {
#ifdef SLOVO_GPU
    // b7371 emits the final count after buffer placement. Never infer success
    // merely from a driver string or a requested layer count.
    if (const auto *line = std::strstr(message, "offloaded ")) {
        int done=0,total=0;
        if (std::sscanf(line, "offloaded %d/%d layers to GPU", &done, &total)==2 && done>0 && total>=done)
            active_layers.store(done);
    }
#endif
    if (level == GGML_LOG_LEVEL_ERROR || level == GGML_LOG_LEVEL_WARN) {
        __android_log_write(ANDROID_LOG_WARN, "SlovoLocal", message);
    }
}

std::string bytes_from(JNIEnv *env, jbyteArray array) {
    std::string bytes(env->GetArrayLength(array), '\0');
    env->GetByteArrayRegion(array, 0, static_cast<jsize>(bytes.size()),
                            reinterpret_cast<jbyte *>(bytes.data()));
    return bytes;
}
} // namespace

extern "C" JNIEXPORT jbyteArray JNICALL
Java_studio_tingye_reader_LocalLanguageModel_infer(JNIEnv *env, jclass, jbyteArray asset,
                                                   jbyteArray input, jint threads, jint limit,
                                                   jbyteArray adapter, jboolean deterministic) {
    std::lock_guard<std::mutex> guard(engine_lock);
    interrupted.store(false, std::memory_order_relaxed);
    std::call_once(initialized, [] {
        llama_log_set(log_message, nullptr);
        llama_backend_init();
    });
    if (!model) {
        llama_model_params params = llama_model_default_params();
#ifdef SLOVO_GPU
        active_layers.store(0);
        devices[0]=slovo_gpu();
        if (!devices[0] || !llama_supports_gpu_offload()) return nullptr;
        params.devices = devices;
        params.n_gpu_layers = 999;
        params.split_mode = LLAMA_SPLIT_MODE_NONE;
        params.main_gpu = 0;
#else
        params.n_gpu_layers = 0;
#endif
        params.use_mmap = true;
        model = llama_model_load_from_file(bytes_from(env, asset).c_str(), params);
    }
    if (!model) return nullptr;
#ifdef SLOVO_GPU
    if (active_layers.load() <= 0) return nullptr;
#endif
    std::string prompt = bytes_from(env, input);
    const llama_vocab *vocab = llama_model_get_vocab(model);
    std::vector<llama_token> tokens(1536);
    int count = llama_tokenize(vocab, prompt.data(), static_cast<int32_t>(prompt.size()),
                               tokens.data(), static_cast<int32_t>(tokens.size()), false, true);
    if (count <= 0) return nullptr;
    llama_context_params parameters = llama_context_default_params();
    if (count + limit + 8 > 1536) return nullptr;
    parameters.n_ctx = 1536;
    parameters.n_batch = 1536;
#ifdef SLOVO_GPU
    parameters.n_ubatch = 192;
#else
    parameters.n_ubatch = 96;
#endif
    parameters.n_threads = threads;
    parameters.n_threads_batch = threads;
    parameters.abort_callback = stop_requested;
    llama_context *context = llama_init_from_model(model, parameters);
    if (!context) return nullptr;
    if (adapter) {
        std::string requested = bytes_from(env, adapter);
        if (requested != adapter_path || !loaded_adapter) {
            if (loaded_adapter) llama_adapter_lora_free(loaded_adapter);
            loaded_adapter = llama_adapter_lora_init(model, requested.c_str());
            adapter_path = loaded_adapter ? requested : "";
        }
        if (!loaded_adapter || llama_set_adapter_lora(context, loaded_adapter, 1.0f) != 0) {
            llama_free(context);
            return nullptr;
        }
    }
    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    if (adapter || deterministic) {
        llama_sampler_chain_add(sampler, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(sampler, llama_sampler_init_penalties(128, 1.08f, 0.0f, 0.2f));
        llama_sampler_chain_add(sampler, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.8f, 1));
        llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.4f));
        llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }
    std::string answer;
    int status = llama_decode(context, llama_batch_get_one(tokens.data(), count));
    bool finished = false;
    for (int step = 0; status == 0 && step < limit && !stop_requested(nullptr); ++step) {
        llama_token next = llama_sampler_sample(sampler, context, -1);
        if (llama_vocab_is_eog(vocab, next)) {
            finished = true;
            break;
        }
        char piece[512];
        int length = llama_token_to_piece(vocab, next, piece, sizeof(piece), 0, false);
        if (length > 0) answer.append(piece, length);
        status = llama_decode(context, llama_batch_get_one(&next, 1));
    }
    llama_sampler_free(sampler);
    llama_free(context);
    if (answer.empty() || status != 0 || stop_requested(nullptr) || (deterministic && !finished)) return nullptr;
    jbyteArray response = env->NewByteArray(static_cast<jsize>(answer.size()));
    if (response) env->SetByteArrayRegion(response, 0, static_cast<jsize>(answer.size()),
                                        reinterpret_cast<const jbyte *>(answer.data()));
    return response;
}

extern "C" JNIEXPORT void JNICALL
Java_studio_tingye_reader_LocalLanguageModel_interrupt(JNIEnv *, jclass) {
    interrupted.store(true, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_studio_tingye_reader_LocalLanguageModel_release(JNIEnv *, jclass) {
    std::lock_guard<std::mutex> guard(engine_lock);
    if (loaded_adapter) llama_adapter_lora_free(loaded_adapter);
    loaded_adapter = nullptr;
    adapter_path.clear();
    if (model) llama_model_free(model);
    model = nullptr;
}

