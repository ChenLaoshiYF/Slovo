package studio.tingye.reader;

/** Loaded exclusively by the private GPU worker on Android 10+. */
final class VulkanEngine {
    private VulkanEngine() {}
    static { System.loadLibrary("slovo_vulkan"); }
    static native String device();
    static native int layers();
    static native byte[] infer(byte[] file, byte[] prompt, int threads, int limit, byte[] adapter, boolean greedy);
    static native void interrupt();
    static native void release();
}
