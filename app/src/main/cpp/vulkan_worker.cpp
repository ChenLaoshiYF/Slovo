// Compiled only into the private accelerator process library. Keep CPU
// inference independent of libvulkan on devices without a usable driver.
#define SLOVO_GPU 1
#define Java_studio_tingye_reader_LocalLanguageModel_infer Java_studio_tingye_reader_VulkanEngine_infer
#define Java_studio_tingye_reader_LocalLanguageModel_release Java_studio_tingye_reader_VulkanEngine_release
#define Java_studio_tingye_reader_LocalLanguageModel_interrupt Java_studio_tingye_reader_VulkanEngine_interrupt
#include "inference.cpp"

extern "C" JNIEXPORT jstring JNICALL
Java_studio_tingye_reader_VulkanEngine_device(JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> guard(engine_lock);
    std::call_once(initialized, [] {
        llama_log_set(log_message, nullptr);
        llama_backend_init();
    });
    auto gpu = slovo_gpu();
    if (!gpu || !llama_supports_gpu_offload()) return nullptr;
    return env->NewStringUTF(ggml_backend_dev_description(gpu));
}

extern "C" JNIEXPORT jint JNICALL
Java_studio_tingye_reader_VulkanEngine_layers(JNIEnv *, jclass) {
    return active_layers.load();
}
