package studio.tingye.reader;

/** Same signed integer dot product on all devices, including 32-bit Android 8. */
final class VectorCpu {
    static final int D=96;
    private static final boolean JNI=load();
    private static boolean load(){
        try{System.loadLibrary("slovo_vector");return true;}
        catch(LinkageError|SecurityException e){return false;}
    }
    static boolean nativeLoaded(){return JNI;}
    static native int[] dot(byte[] rows,byte[] query);
    static int[] javaDot(byte[] rows,byte[] q){
        if(q.length!=D||rows.length%D!=0)throw new IllegalArgumentException();
        int[] scores=new int[rows.length/D];
        for(int i=0;i<scores.length;i++){
            int n=i*D,sum=0;
            for(int k=0;k<D;k++)sum+=q[k]*rows[n+k];
            scores[i]=sum;
        }
        return scores;
    }
    static int[] compute(byte[] rows,byte[] q){
        if(JNI)try{
            int[] v=dot(rows,q);
            if(v!=null)return v;
        }catch(LinkageError ignored){}
        return javaDot(rows,q);
    }
    private VectorCpu(){}
}
