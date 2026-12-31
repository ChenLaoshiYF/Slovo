package studio.tingye.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** The only per-query GPU/NPU state is elapsed time and device identity.
 * The basic, always-available implementation is native int8 or Java int8. */
final class ExampleAcceleration {
    private static final PrivateLink LINK=new PrivateLink(ExampleService.class,45_000);
    private static final AtomicBoolean STARTING=new AtomicBoolean();
    private static volatile long last;
    private static volatile int generation;
    private static final String KEY="examples.hw";
    private static final String[] REQUESTS={
        "我要到火车站买两张票","В библиотеке очень тихо.","你明天有时间吗","Он изучает русский язык.",
        "这道题的答案是什么","Где находится ближайшая аптека?","实验室的温度","Мне нужно снять наличные."};
    private static final String ID=EnginePolicy.stamp()+"/"+ExampleModel.ID;
    private ExampleAcceleration(){}
    static void stop(){generation++;last=0;LINK.disconnect();}
    static String status(Context c){
        SharedPreferences p=CourseModels.prefs(c);
        if(!EnginePolicy.gpuBuild())return "CPU · 本机离线检索";
        if(!ID.equals(p.getString(KEY+".id","")))return "CPU · 可检测专用加速器";
        if(!p.getBoolean(KEY,false))return "CPU · "+p.getString(KEY+".short","本机离线检索");
        return EnginePolicy.warm(c)?"CPU · 设备省电或升温":"专用加速器通过测速 · 自动回退";
    }
    static String report(Context c){
        SharedPreferences p=CourseModels.prefs(c);
        return ID.equals(p.getString(KEY+".id",""))?p.getString(KEY+".report",""):"";
    }
    private static String finish(Context c,int id,String text,String label,boolean use){
        if(id==generation)CourseModels.prefs(c).edit().putBoolean(KEY,use).putString(KEY+".id",ID)
                .putString(KEY+".short",label).putString(KEY+".report",text).apply();
        return text;
    }
    static void disable(Context c){
        stop();finish(c,generation,"只使用本机 CPU。可在此重新检测。","已手动选择",false);
    }
    static String reason(Context c){
        if(!EnginePolicy.gpuBuild())return "仅在 64 位 Android 10 及以上系统检测。";
        if(EnginePolicy.warm(c))return "请在关闭省电模式、设备冷却后再试。";
        android.app.ActivityManager.MemoryInfo m=EnginePolicy.memory(c);
        return m.lowMemory||m.availMem-m.threshold<200*EnginePolicy.MIB?"可用内存不足。":"";
    }
    private static Bundle remote(Context c,float[] q,int ms)throws IOException{
        Bundle args=new Bundle();
        args.putFloatArray("q",q);
        return LINK.call(c.getApplicationContext(),args,ExampleService.SCORE,ms);
    }
    static int best(float[] a){
        int n=0;for(int i=1;i<a.length;i++)if(a[i]>a[n])n=i;
        return n;
    }
    static boolean close(float[] reference,float[] got){
        if(reference==null||got==null||got.length!=reference.length||got.length==0)return false;
        double err=0;
        for(int i=0;i<got.length;i++){
            float diff=Math.abs(reference[i]-got[i]);
            if(!Float.isFinite(diff)||diff>.018f)return false;
            err+=diff*diff;
        }
        return err/got.length<0.00003 && reference[best(got)]>=reference[best(reference)]-.003;
    }
    static String calibrate(Context c)throws IOException{
        int id=generation;
        String why=reason(c);
        if(!why.isEmpty())return why;
        try{
            Bundle b=LINK.call(c,new Bundle(),ExampleService.PROBE,6000);
            if(b==null||!b.containsKey("count"))return finish(c,id,"系统加速服务不可用，使用 CPU。","驱动不可用",false);
            if(b.getInt("count")==0)return finish(c,id,"系统没有向词汐开放可用的专用加速器。例句检索使用 CPU。","未开放专用加速器",false);
            ExampleModel model=ExampleModel.get(c);
            long[] cp=new long[REQUESTS.length],hw=cp.clone();
            String driver="";
            for(int k=-1;k<REQUESTS.length;k++){
                if(id!=generation||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                if(EnginePolicy.warm(c))return "设备升温或已开启省电，测速已停止。";
                float[] x=model.encode(k<0?"Привет":REQUESTS[k]);
                long t=System.nanoTime();
                float[] cpu=model.cpu(x);
                long start=System.nanoTime();
                Bundle got=remote(c,x,k<0?16000:2000);
                long end=System.nanoTime();
                if(got==null||got.getString("device","").isEmpty()||!close(cpu,got.getFloatArray("scores")))
                    return finish(c,id,"驱动不支持此计算，或检索结果超出误差范围。已使用 CPU。","计算未通过",false);
                driver=got.getString("device");
                if(k>=0){cp[k]=start-t;hw[k]=end-start;}
            }
            Arrays.sort(cp);Arrays.sort(hw);
            long a=(cp[3]+cp[4])/2,bm=(hw[3]+hw[4])/2;
            boolean fast=EnginePolicy.faster(a,bm);
            String value=String.format(Locale.ROOT,"%s\n8 条中俄查询 · 中位耗时\nCPU %.2f ms　专用加速器 %.2f ms\n已计入通信时间，不计首次预热。%s",
                    driver,a/1e6,bm/1e6,fast?"后续优先使用专用加速器。":"本机保留 CPU。");
            if(fast)last=SystemClock.elapsedRealtime();
            return finish(c,id,value,fast?"加速可用":"实测保留 CPU",fast);
        }finally{
            if(id!=generation||!CourseModels.prefs(c).getBoolean(KEY,false))LINK.disconnect();
        }
    }
    static float[] score(Context c,ExampleModel m,float[] x){
        SharedPreferences p=CourseModels.prefs(c);
        if(!p.getBoolean(KEY,false)||!ID.equals(p.getString(KEY+".id",""))||!reason(c).isEmpty())return m.cpu(x);
        int id=generation;
        if(last==0||SystemClock.elapsedRealtime()-last>36_000){
            if(STARTING.compareAndSet(false,true)){
                Thread worker=new Thread(()->{
                    try{
                        if(id!=generation)return;
                        Bundle b=remote(c,x,7000);
                        if(id!=generation)return;
                        if(b!=null&&close(m.cpu(x),b.getFloatArray("scores")))last=SystemClock.elapsedRealtime();
                        else finish(c,id,"专用加速器重启后未通过检查，已恢复 CPU。","已回退",false);
                    }catch(IOException|RuntimeException ignored){
                        finish(c,id,"专用加速器暂不可用，已恢复 CPU。","已回退",false);
                    }finally{STARTING.set(false);}
                },"slovo-verify-examples");
                worker.start();
            }
            return m.cpu(x);
        }
        try{
            Bundle b=remote(c,x,80);
            float[] scores=b==null?null:b.getFloatArray("scores");
            if(scores!=null&&scores.length==m.count){
                last=SystemClock.elapsedRealtime();return scores;
            }
        }catch(IOException|RuntimeException ignored){}
        finish(c,id,"专用加速器未及时响应，已恢复 CPU。","已回退",false);
        return m.cpu(x);
    }
}
