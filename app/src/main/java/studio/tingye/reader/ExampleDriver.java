package studio.tingye.reader;

/** Native NNAPI is optional and never loaded by the main application process. */
final class ExampleDriver {
    static {System.loadLibrary("slovo_accelerator");}
    static native int count();
    static native String prepare(byte[] matrix,float[] scale);
    static native float[] scores(float[] q);
    static native void close();
}
