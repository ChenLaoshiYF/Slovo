package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.ComponentName;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class EngineChecks {
    private static int n;
    private static void yes(boolean condition,String name) {
        if(!condition)throw new AssertionError(name);
        n++;
    }
    static String run(Instrumentation i) throws Exception {
        Context c=i.getTargetContext();
        JSONObject report=new JSONObject();
        SharedPreferences prefs=CourseModels.prefs(c);
        yes(EnginePolicy.threads(8,12000,false,true)==6,"large");
        yes(EnginePolicy.threads(6,7000,false,true)==4,"normal");
        yes(EnginePolicy.threads(8,12000,true,true)==2,"thermal");
        yes(EnginePolicy.threads(1,2000,false,true)==1,"small");
        yes(EnginePolicy.threads(8,14000,false,false)==3,"32 bit");
        yes(!EnginePolicy.faster(0,100)&&EnginePolicy.faster(100,90)&&!EnginePolicy.faster(100,91),"speed");
        yes(EnginePolicy.faster(1000,1500,2000,1000)
                &&!EnginePolicy.faster(1000,2001,2000,1000)
                &&!EnginePolicy.faster(4000,100,100,91)
                &&!EnginePolicy.faster(0,100,2000,1000),"startup and steady-state speed");
        yes(EnginePolicy.software("SwiftShader Device (Subzero)")&&EnginePolicy.software(null),"renderer");
        yes(!EnginePerformance.valid(1,"привет")&&EnginePerformance.valid(1,"я тебя люблю"),"answers");
        String[] days={"星期一","星期二","星期三","星期四","星期五","星期六","星期日"};
        for(String rel:new String[]{"昨天","前天","今天","明天","后天"}){
            for(String day:days){
                for(String op:new String[]{"是","不是"}){
                    String zh=rel+op+day+"。";
                    String ru=CalendarPhrases.translate(zh);
                    yes(ru!=null&&zh.equals(CalendarPhrases.translate(ru)),"round-trip "+zh);
                }
            }
        }
        yes("Позавчера была среда.".equals(CalendarPhrases.translate("前天是星期三。")),"gender");
        yes("Вчера было воскресенье.".equals(CalendarPhrases.translate("昨天星期天")),"neuter");
        yes("Какой завтра будет день недели?".equals(CalendarPhrases.translate("明天星期几")),"question");
        yes("明天是星期几？".equals(CalendarPhrases.translate("Какой завтра будет день недели?")),"question reverse");
        yes(CalendarPhrases.translate("我星期三去上课。")==null,"open input");
        yes(CalendarPhrases.changedDigits("共 15 元","Всего 50 юаней"),"price changed");
        yes(!CalendarPhrases.changedDigits("共 15.50 元","Всего 15,5 юаня"),"decimal mark");
        yes("Сейчас она живёт в Пекине.".equals(LocalLanguageModel.translate(c,"她现在住在北京。")),"Beijing");
        yes("В следующую пятницу она едет в Пекин.".equals(LocalLanguageModel.translate(c,"她下周五去北京。")),"travel case");
        yes("我没有俄汉词典。".equals(LocalLanguageModel.translate(c,"У меня нет русско-китайского словаря.")),"negation");
        yes("У неё 114 книг.".equals(LocalLanguageModel.translate(c,"她有114本书。")),"teen");
        yes("У меня две книги.".equals(LocalLanguageModel.translate(c,"我有两本书。")),"gender agreement");
        yes(!TranslationChecks.check("我住在北京。","Я живу в Бэйке.",true).isEmpty(),"reject name");
        yes(!TranslationChecks.check("我昨天到了。","Я приеду завтра.",true).isEmpty(),"reject time");
        yes(LocalLanguageModel.adapter(c,LocalLanguageModel.CLASSROOM_ADAPTER).length()==657792L,"course weights");
        yes(CourseModels.Pack.Q17.source().startsWith("https://www.modelscope.cn/")&&CourseModels.Pack.Q4.source().startsWith("https://www.modelscope.cn/"),"mainland model source");
        ServiceInfo si=c.getPackageManager().getServiceInfo(new ComponentName(c,InferenceService.class),0);
        yes(!si.exported&&si.processName.endsWith(":slovo_gpu"),"service boundary");
        Bundle fake=new Bundle();
        fake.putString("device","test card");
        fake.putByteArray("result","привет".getBytes(StandardCharsets.UTF_8));
        yes(!EnginePerformance.usable(fake),"no offload");
        fake.putInt("layers",10);
        yes(EnginePerformance.usable(fake),"offload");
        fake.putString("device","llvmpipe");
        yes(!EnginePerformance.usable(fake),"emulated");
        fake.putString("device","test card");
        fake.putByteArray("result","<think>bad</think>".getBytes(StandardCharsets.UTF_8));
        yes(!EnginePerformance.usable(fake),"empty answer");
        int epoch=EnginePerformance.ticket();
        EnginePerformance.cancel();
        try{EnginePerformance.calibrate(c,epoch,s->{});throw new AssertionError("ignores cancel");}
        catch(InterruptedIOException expected){n++;}
        String orig=prefs.getString(EnginePolicy.MODE,null);
        try{
            if(EnginePolicy.gpuBuild()){
                long start=SystemClock.elapsedRealtime();
                Bundle device=GpuLink.call(c,new Bundle(),true,25);
                report.put("probeMs",SystemClock.elapsedRealtime()-start);
                report.put("device",device==null?"unreachable":device.getString("device","unavailable"));
                yes(device!=null,"worker response");
                Bundle unsafe=EnginePerformance.args(new File("missing.gguf"),"test",1,16,null,true);
                unsafe.putString("file","../escape.gguf");
                Bundle result=GpuLink.call(c,unsafe,false,4);
                yes(result!=null&&!EnginePerformance.usable(result),"bad file");
                GpuLink.disconnect();
            }
            report.put("eligibility",EnginePolicy.reason(c,396705472L));
            prefs.edit().putString(EnginePolicy.MODE,EnginePolicy.CPU).commit();
            yes(!EnginePolicy.useGpu(c,new File("unused")),"cpu always");
            String[] examples={"你好。","我爱你。","我喜欢读书。"};
            for(int j=0;j<examples.length;j++){
                if(j==1)prefs.edit().putString(EnginePolicy.MODE,EnginePolicy.GPU).commit();
                long start=SystemClock.elapsedRealtime();
                String s=LocalLanguageModel.translateModel(c,examples[j],LocalLanguageModel.TRANSLATION_ADAPTER);
                report.put("ms"+j,SystemClock.elapsedRealtime()-start);
                report.put("answer"+j,s);
                yes(!s.isEmpty()&&s.matches("(?s).*[А-Яа-яЁё].*"),"model"+j);
                boolean correct=EnginePerformance.valid(j,EnginePerformance.normal(s.getBytes(StandardCharsets.UTF_8)));
                report.put("accepted"+j,correct);
                yes(correct,"incomplete calibration answer "+s);
            }
            yes("Сегодня понедельник.".equals(LocalLanguageModel.translate(c,"今天是星期一。")),"calendar in app");
            yes(!EnginePerformance.valid(1,"люблю")&&!EnginePerformance.valid(2,"я не люблю читать"),"fragment or negation");
            report.put("status",EnginePolicy.status(c));
            report.put("assertions",n);
            return report.toString();
        }finally{
            prefs.edit().putString(EnginePolicy.MODE,orig).commit();
            LocalLanguageModel.stop();
        }
    }
}
