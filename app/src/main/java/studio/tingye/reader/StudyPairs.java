package studio.tingye.reader;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;

/** One small bidirectional index for guided lessons, writing feedback and OCR. */
final class StudyPairs {
  private final Map<String,String> zh=new HashMap<>(),ru=new HashMap<>(),revisions=new HashMap<>();
  private static String sentence(String source){
    return source.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ").replaceFirst("[。.!！]+$","");
  }
  private static String label(String source,boolean chinese){
    return SentenceMemory.key(source,chinese).replaceFirst("[!.]+$","");
  }
  private static void add(Map<String,String> map,String key,String value){
    String old=map.putIfAbsent(key,value);
    // If two contexts require different answers leave the choice to the main translator.
    if(old!=null&&!old.equals(value))map.put(key,"");
  }
  private void pair(String russian,String chinese){
    add(zh,label(chinese,true),russian);
    add(ru,label(russian,false),chinese);
  }
  private static String read(Context a,String name)throws IOException{
    try(BufferedReader in=new BufferedReader(new InputStreamReader(a.getAssets().open(name),"UTF-8"))){
      StringBuilder data=new StringBuilder();String line;
      while((line=in.readLine())!=null)data.append(line);
      return data.toString();
    }
  }
  StudyPairs(Context a)throws IOException,JSONException{
    for(String name:new String[]{"course-desk.json","trail-lessons.json"}){
      JSONArray units=new JSONObject(read(a,name)).getJSONArray("units");
      for(int u=0;u<units.length();u++){
        JSONArray examples=units.getJSONObject(u).getJSONArray("items");
        for(int i=0;i<examples.length();i++){
          JSONArray row=examples.getJSONArray(i);
          pair(row.getString(0),row.getString(1));
        }
      }
    }
    JSONArray situations=new JSONArray(read(a,"life-guide.json"));
    for(int i=0;i<situations.length();i++){
      JSONArray items=situations.getJSONObject(i).getJSONArray("items");
      for(int n=0;n<items.length();n++){
        JSONArray row=items.getJSONArray(n);
        pair(row.getString(1),row.getString(2));pair(row.getString(3),row.getString(4));
      }
    }
    JSONArray contrasts=new JSONArray(read(a,"learning-pitfalls.json"));
    for(int i=0;i<contrasts.length();i++){
      JSONObject item=contrasts.getJSONObject(i);
      String good=item.getString("ru"),meaning=item.getString("zh"),bad=item.getString("wrong");
      pair(good,meaning);
      add(revisions,sentence(bad),good+"\n如果想说「"+meaning.replaceFirst("。$","")+"」，"+item.getString("why"));
    }
  }
  String correction(String text){
    String query=text.replaceFirst("^(帮我|请)?(改错|纠错|改一下|检查这句|改病句)[：:，, ]*","");
    return revisions.getOrDefault(sentence(query),"");
  }
  String find(String text,boolean chinese){
    return (chinese?zh:ru).getOrDefault(label(text,chinese),"");
  }
}
