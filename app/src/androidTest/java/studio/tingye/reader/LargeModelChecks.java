package studio.tingye.reader;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import org.json.JSONArray;

/** Developer benchmark with an already verified, locally imported optional model.
 *  Exercises IPC + Vulkan + target-language decoding. No app preferences are changed. */
final class LargeModelChecks {
    static String run(Context c,CourseModels.Pack pack) throws Exception {
        File model=pack.ready(c);
        if(!pack.installed(c))throw new AssertionError("install "+pack.id+" in the isolated test target first");
        long free=EnginePolicy.memory(c).availMem;
        String why=EnginePolicy.reason(c,model.length());
        if(!why.isEmpty())throw new AssertionError("free="+free+" "+why);
        JSONObject result=new JSONObject();
        result.put("id",pack.id).put("bytes",model.length()).put("availableAtStart",free);
        result.put("automaticChoice",CourseModels.recommended(c));
        result.put("automaticActive",CourseModels.active(c)==pack);
        String[] input={"你好。","我爱你。","我喜欢读书。","我明天不能去图书馆。","Мы живём рядом с вокзалом.","В понедельник мы не работаем."};
        JSONArray rows=new JSONArray();
        try{
            for(int i=0;i<input.length;i++){
                if(EnginePolicy.warm(c)||EnginePolicy.memory(c).lowMemory)throw new AssertionError("device needs a break");
                String text=input[i];
                boolean ru=LocalLanguageModel.toRussian(text);
                String prompt=LocalLanguageModel.turn("system",LocalLanguageModel.directional(ru))+
                    LocalLanguageModel.turn("user",text)+"<|im_start|>assistant\n<think>\n\n</think>\n\n";
                long start=SystemClock.elapsedRealtime();
                Bundle b=GpuLink.call(c,EnginePerformance.args(model,prompt,EnginePolicy.threads(c),64,null,true),false,130);
                long ms=SystemClock.elapsedRealtime()-start;
                if(!EnginePerformance.usable(b))throw new AssertionError("no GPU output at "+i+" after "+ms+" ms");
                String output=LocalLanguageModel.cleanResult(new String(b.getByteArray("result"),StandardCharsets.UTF_8));
                JSONObject row=new JSONObject().put("source",text).put("target",output).put("ms",ms)
                    .put("layers",b.getInt("layers")).put("device",b.getString("device"))
                    .put("nextAdmission",EnginePolicy.reason(c,model.length()));
                rows.put(row);
                if(ru?!output.matches("(?s).*[ЁёА-Яа-я].*"):!output.matches("(?s).*[一-鿿].*"))
                    throw new AssertionError("language "+row);
            }
            return result.put("results",rows).toString();
        }finally{
            GpuLink.disconnect();
        }
    }
}
