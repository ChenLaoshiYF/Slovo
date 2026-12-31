package studio.tingye.reader;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/** Single local text job at a time. Only fixed bilingual tasks are used for timing. */
final class EnginePerformance {
    private static final AtomicInteger EPOCH=new AtomicInteger();
    private static final String[] TEST={"你好。","我爱你。","我喜欢读书。"};
    private static final String[] REQUIRED={"привет|здравствуй|здравствуйте|добрый день","я тебя люблю|я люблю тебя","я люблю читать|я люблю читать книги|мне нравится читать|мне нравится читать книги"};
    private static final String SUFFIX="<|im_start|>assistant\n<think>\n\n</think>\n\n";
    interface Progress { void step(String text); }
    private EnginePerformance(){}
    static void cancel(){EPOCH.incrementAndGet();}
    static int ticket(){return EPOCH.get();}
    private static void check(int epoch)throws InterruptedIOException {
        if(epoch!=ticket()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("已取消");
    }
    static Bundle args(File model,String prompt,int threads,int tokens,File adapter,boolean deterministic){
        Bundle b=new Bundle();
        b.putString("file",model.getName());
        if(adapter!=null)b.putString("adapter",adapter.getName());
        b.putByteArray("text",prompt.getBytes(StandardCharsets.UTF_8));
        b.putInt("threads",threads);
        b.putInt("count",tokens);
        b.putBoolean("greedy",deterministic);
        return b;
    }
    static boolean usable(Bundle b){
        if(b==null||EnginePolicy.software(b.getString("device"))||b.getInt("layers")<=0)return false;
        byte[] bytes=b.getByteArray("result");
        if(bytes==null||bytes.length==0||bytes.length>32768)return false;
        String text=LocalLanguageModel.cleanResult(new String(bytes,StandardCharsets.UTF_8));
        return !text.isEmpty()&&text.indexOf('\ufffd')<0;
    }
    static synchronized byte[] generate(Context c,File model,String prompt,int threads,int tokens,File adapter,boolean greedy)
            throws IOException {
        int epoch=ticket();
        check(epoch);
        if(EnginePolicy.useGpu(c,model)&&tokens>0&&tokens<=512&&prompt.length()<8192){
            long start=SystemClock.elapsedRealtime();
            Bundle info=GpuLink.call(c,new Bundle(),true,8);
            check(epoch);
            if(info!=null&&!EnginePolicy.software(info.getString("device"))){
                LocalLanguageModel.unloadCpu();
                check(epoch);
                Bundle result=GpuLink.call(c,args(model,prompt,threads,tokens,adapter,greedy),false,Math.min(115,(model.length()>1024*EnginePolicy.MIB?55:25)+tokens/3));
                check(epoch);
                if(usable(result)){
                    EnginePolicy.record(c,result.getString("device"),result.getInt("layers"),SystemClock.elapsedRealtime()-start);
                    return result.getByteArray("result");
                }
            }
            GpuLink.disconnect();
            EnginePolicy.failed(c);
        }
        check(epoch);
        return LocalLanguageModel.run(model,prompt,threads,tokens,adapter,greedy);
    }
    static String prompt(String text){
        return LocalLanguageModel.translationPrompt(text)+SUFFIX;
    }
    static String normal(byte[] data){
        return data==null?"":LocalLanguageModel.cleanResult(new String(data,StandardCharsets.UTF_8))
                .toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[\\p{Punct}«»…\\s]+"," ").trim();
    }
    static boolean valid(int i,String answer){
        if(i<0||i>=REQUIRED.length||answer.isEmpty()||answer.length()>60)return false;
        for(String part:REQUIRED[i].split("\\|"))if(answer.equals(part))return true;
        return false;
    }
    static synchronized String calibrate(Context c,int epoch,Progress p)throws IOException{
        check(epoch);
        String why=EnginePolicy.reason(c,396705472L);
        if(!why.isEmpty())return why+"。本次使用 CPU。";
        p.step("检查 Vulkan 驱动…");
        GpuLink.disconnect();
        Bundle info=GpuLink.call(c,new Bundle(),true,10);
        check(epoch);
        if(info==null||EnginePolicy.software(info.getString("device"))){
            GpuLink.disconnect();
            EnginePolicy.failed(c);
            return "没有可用的硬件 Vulkan 驱动，已使用 CPU。";
        }
        if(!LocalLanguageModel.loadLibrary())throw new IOException("模型不支持此系统架构");
        try{
            LocalLanguageModel.unloadCpu();
            File model=LocalLanguageModel.prepare(c);
            File weights=LocalLanguageModel.adapter(c,LocalLanguageModel.TRANSLATION_ADAPTER);
            int threads=EnginePolicy.threads(c);
            String[] answers=new String[TEST.length];
            long cpu=0,gpu=0,cpuFirst=0,gpuFirst=0;
            int layers=0;
            for(int device=0;device<2;device++){
                if(device==1)LocalLanguageModel.unloadCpu();
                for(int i=0;i<TEST.length;i++){
                    check(epoch);
                    if(EnginePolicy.warm(c))return "设备升温或已开启省电，测速已停止。";
                    p.step((device==0?"CPU":"GPU")+(i==0?" 加载并翻译首句…":" 译文核对 "+i+"/2…"));
                    String prompt=prompt(TEST[i]);
                    long start=SystemClock.elapsedRealtime();
                    byte[] answer;
                    if(device==0){
                        answer=LocalLanguageModel.run(model,prompt,threads,32,weights,true);
                    }else{
                        Bundle b=GpuLink.call(c,args(model,prompt,threads,32,weights,true),false,i==0?65:35);
                        check(epoch);
                        if(!usable(b)){EnginePolicy.failed(c);return "GPU 未完成推理，已切回 CPU。";}
                        layers=b.getInt("layers");
                        answer=b.getByteArray("result");
                    }
                    long elapsed=SystemClock.elapsedRealtime()-start;
                    check(epoch);
                    if(i>0){if(device==0)cpu+=elapsed;else gpu+=elapsed;}
                    else if(device==0)cpuFirst=elapsed;
                    else gpuFirst=elapsed;
                    String clean=normal(answer);
                    if(!valid(i,clean)||(device==1&&!clean.equals(answers[i]))){
                        EnginePolicy.failed(c);
                        return "译文未通过一致性检查，保留 CPU。";
                    }
                    answers[i]=clean;
                }
            }
            check(epoch);
            boolean fast=EnginePolicy.faster(cpuFirst,gpuFirst,cpu,gpu);
            String report="内置 0.6B · 三句中译俄\n首句　CPU "+cpuFirst+" ms　GPU "+gpuFirst+
                    " ms\n续译　CPU "+cpu+" ms　GPU "+gpu+" ms\n合计　CPU "+(cpu+cpuFirst)+" ms　GPU "+(gpu+gpuFirst)+
                    " ms\n"+info.getString("device")+" · "+layers+" 层\n自动模式将选 "+(fast?"GPU":"CPU")+"。";
            CourseModels.prefs(c).edit().putString("accel.stamp",EnginePolicy.stamp()).putBoolean("accel.faster",fast)
                    .putString("accel.report",report).putString("accel.last",fast?"GPU 通过测速":"CPU 更合适")
                    .remove("accel.blockUntil").apply();
            return report;
        }finally{
            GpuLink.disconnect();
            LocalLanguageModel.unloadCpu();
        }
    }
}
