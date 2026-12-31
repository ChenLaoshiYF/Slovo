package studio.tingye.reader;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** Original phrases. Both directions of exact lookup are independent of the ML option. */
final class ScenarioPhrases {
    private static final Pattern END=Pattern.compile("[.!?。！？…]+$");
    private static volatile ScenarioPhrases instance;
    final List<RuIndex.Pair> list=new ArrayList<>();
    private final Map<String,RuIndex.Pair> exact=new HashMap<>();
    static String key(String raw){
        return END.matcher(raw.trim().replace("\u0301","").toLowerCase(Locale.ROOT).replace('ё','е')
                .replaceAll("\\s+"," ")).replaceFirst("");
    }
    private ScenarioPhrases(Context c){
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(
                c.getAssets().open("ru-scenarios.txt"),StandardCharsets.UTF_8))){
            String line;
            while((line=reader.readLine())!=null){
                String[] items=line.split("\\|",-1);
                if(items.length!=3||items[1].isEmpty()||items[2].isEmpty())continue;
                RuIndex.Pair p=new RuIndex.Pair(items[1],items[2],"词汐 · "+items[0]);
                list.add(p);
                exact.put(key(p.ru),p);exact.put(key(p.zh),p);
            }
        }catch(IOException ignored){list.clear();exact.clear();}
    }
    static ScenarioPhrases of(Context c){
        if(instance==null)synchronized(ScenarioPhrases.class){
            if(instance==null)instance=new ScenarioPhrases(c.getApplicationContext());
        }
        return instance;
    }
    RuIndex.Pair find(String query){
        if(query==null||query.length()>240)return null;
        RuIndex.Pair p=exact.get(key(query));
        if(p!=null&&query.trim().matches(".*[?？]$")&&!p.ru.endsWith("?")&&!p.zh.endsWith("？"))return null;
        return p;
    }
}
