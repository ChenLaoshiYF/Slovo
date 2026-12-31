package studio.tingye.reader;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import java.io.File;
import java.util.Locale;

/** A GPU driver is only a candidate until a complete, checked inference runs. */
final class EnginePolicy {
    static final String MODE="accel.mode", AUTO="auto", CPU="cpu", GPU="gpu";
    static final long MIB=1048576L;
    static final String[] MODES={AUTO,CPU,GPU};
    static final String[] TITLES={"实测择优","只用 CPU","优先 GPU"};
    static String mode(Context c){return CourseModels.prefs(c).getString(MODE,AUTO);}
    static int position(Context c){
        String current=mode(c);
        for(int i=0;i<MODES.length;i++)if(current.equals(MODES[i]))return i;
        return 0;
    }
    static ActivityManager.MemoryInfo memory(Context c){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        ((ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m);
        return m;
    }
    static boolean warm(Context c){
        PowerManager p=(PowerManager)c.getSystemService(Context.POWER_SERVICE);
        return p!=null&&(p.isPowerSaveMode() || (Build.VERSION.SDK_INT>=29 &&
                p.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_MODERATE));
    }
    static int threads(Context c){
        int max=Runtime.getRuntime().availableProcessors();
        return threads(max,memory(c).totalMem/MIB,warm(c),Process.is64Bit());
    }
    static int threads(int n,long mib,boolean restricted,boolean wide){
        int cap=restricted?2:(!wide||mib<5000)?3:mib>=11000?6:4;
        return Math.max(1,Math.min(cap,n-1));
    }
    static boolean gpuBuild(){
        if(Build.VERSION.SDK_INT<29||!Process.is64Bit())return false;
        for(String abi:Build.SUPPORTED_64_BIT_ABIS)
            if("arm64-v8a".equals(abi)||"x86_64".equals(abi))return true;
        return false;
    }
    static String reason(Context c,long modelSize){
        if(!gpuBuild())return "需要 64 位 Android 10 或更高版本";
        if(!c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION,0x00401000))
            return "未检测到 Vulkan 1.1";
        if(warm(c))return "省电模式或机身温度较高";
        ActivityManager.MemoryInfo m=memory(c);
        if(m.lowMemory||m.availMem<Math.max(m.threshold,512*MIB)+modelSize*3/2+400*MIB)
            return "可用内存不足";
        return "";
    }
    static boolean software(String device){
        if(device==null)return true;
        String d=device.toLowerCase(Locale.ROOT);
        return d.isEmpty()||d.contains("swiftshader")||d.contains("llvmpipe")||d.contains("lavapipe")||d.contains("software")||d.contains("emulator")||d.contains("gfxstream")||d.contains("virtualbox");
    }
    static String stamp(){return Build.FINGERPRINT+"/"+BuildConfig.VERSION_NAME+"/vk3";}
    static boolean calibrated(Context c){
        return stamp().equals(CourseModels.prefs(c).getString("accel.stamp",""));
    }
    static boolean faster(long cpu,long gpu){
        return cpu>0&&gpu>0&&gpu<=cpu*.90;
    }
    // Count both the wait for the first translation and the steady-state throughput.
    static boolean faster(long cpuFirst,long gpuFirst,long cpu,long gpu){
        return cpuFirst>0&&gpuFirst>0&&faster(cpu,gpu)&&faster(cpuFirst+cpu,gpuFirst+gpu);
    }
    static boolean useGpu(Context c,File file){
        String mode=mode(c);
        if(CPU.equals(mode)||!reason(c,file.length()).isEmpty())return false;
        SharedPreferences p=CourseModels.prefs(c);
        if(p.getLong("accel.blockUntil",0)>System.currentTimeMillis())return false;
        return GPU.equals(mode)||(calibrated(c)&&p.getBoolean("accel.faster",false));
    }
    static void failed(Context c){
        CourseModels.prefs(c).edit().putLong("accel.blockUntil",System.currentTimeMillis()+1800000)
                .putString("accel.last","GPU 未完成推理，已切回 CPU").apply();
    }
    static void record(Context c,String device,int layers,long ms){
        CourseModels.prefs(c).edit().putString("accel.last",device+" · "+layers+" 层 · "+ms+" ms").apply();
    }
    static String status(Context c){
        String why=reason(c,396705472L);
        SharedPreferences p=CourseModels.prefs(c);
        if(!why.isEmpty()&&!CPU.equals(mode(c)))return "CPU · "+why;
        String name=TITLES[position(c)];
        if(CPU.equals(mode(c)))return name+" · "+threads(c)+" 线程上限";
        if(p.getLong("accel.blockUntil",0)>System.currentTimeMillis())return name+" · GPU 暂停，当前使用 CPU";
        if(!calibrated(c)&&AUTO.equals(mode(c)))return name+" · 点此测速";
        return name+" · "+p.getString("accel.last","等待模型运行");
    }
    static String details(Context c){
        ActivityManager.MemoryInfo m=memory(c);
        SharedPreferences p=CourseModels.prefs(c);
        String result="可用内存 "+m.availMem/MIB+" MB　CPU "+threads(c)+" 线程上限";
        String reason=reason(c,396705472L);
        if(!reason.isEmpty())result+="\n"+reason;
        if(calibrated(c))result+="\n"+p.getString("accel.report","");
        else result+="\n用内置模型翻译同样的 3 句。答案一致，且后两句和三句总耗时都至少缩短 10%，才自动选择 GPU。";
        return result;
    }
    private EnginePolicy(){}
}
