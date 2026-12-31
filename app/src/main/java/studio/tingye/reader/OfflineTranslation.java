package studio.tingye.reader;

import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Shared by photo OCR and the manual translator. No network is needed for local matches. */
final class OfflineTranslation {
  private static final Pattern RUSSIAN=Pattern.compile("[А-Яа-яЁё]+(?:-[А-Яа-яЁё]+)*");
  private final WordActivity a;
  private final LruCache<String,String> matches=new LruCache<>(96);
  private final LruCache<String,String> generated=new LruCache<>(64);
  private JSONObject sentences;
  private StudyPairs course;
  private synchronized StudyPairs course() throws IOException,JSONException{
    if(course==null)course=new StudyPairs(a);
    return course;
  }
  String reviewedCorrection(String text){
    try{return course().correction(text);}
    catch(IOException|JSONException error){return "";}
  }
  private JSONObject chineseSentences;

  OfflineTranslation(WordActivity activity) { a=activity; }

  private synchronized JSONObject sentences() throws IOException, JSONException {
    if (sentences == null) sentences = readAsset("photo_sentences.json");
    return sentences;
  }

  private synchronized JSONObject chineseSentences() throws IOException, JSONException {
    if (chineseSentences == null) chineseSentences = readAsset("chinese_sentences.json");
    return chineseSentences;
  }

  private JSONObject readAsset(String filename) throws IOException, JSONException {
    try(InputStream file=a.getAssets().open(filename)) {
      ByteArrayOutputStream bytes=new ByteArrayOutputStream();
      byte[] buffer=new byte[8192];
      for(int n;(n=file.read(buffer))!=-1;)bytes.write(buffer,0,n);
      return new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
    }
  }

  String find(String input) throws IOException, JSONException {
    String calendar=CalendarPhrases.translate(input);
    if(calendar!=null)return calendar;
    RuIndex.Pair phrase=ScenarioPhrases.of(a).find(input);
    if(phrase!=null)return LocalLanguageModel.toRussian(input)?phrase.ru:phrase.zh;
    CourseGrammar.Pair grammar=CourseGrammar.parse(input);
    if(grammar!=null)return grammar.translation();
    String cached=matches.get(input);
    if(cached!=null)return cached;
    String result="";
    boolean chinese=LocalLanguageModel.toRussian(input);
    if(!chinese&&a.lex!=null){
      String local=a.lex.reference.guide(input).optString(1);
      if(!local.isEmpty()){matches.put(input,local);return local;}
    }
    String trusted=course().find(input,chinese);
    if(!trusted.isEmpty()){matches.put(input,trusted);return trusted;}
    String normalized=SentenceMemory.key(input,chinese);
    String headword=normalized.replaceFirst("[.!?…]+$","");
    if(!chinese && RUSSIAN.matcher(headword).matches()) {
      List<Lexicon.Word> words=a.lex.search(headword,true);
      if(!words.isEmpty()) {
        LinkedHashSet<String> meanings=new LinkedHashSet<>();
        for(Lexicon.Word word:words) {
          if(!word.zh.isEmpty())meanings.add(a.brief(word.zh));
          if(meanings.size()==3)break;
        }
        result=String.join(" ／ ",meanings);
      }
    } else {
      StudyPairs reviewed=course();
      JSONObject index=chinese ? chineseSentences() : sentences();
      result=SentenceMemory.translate(input,chinese,key->{
        String fixed=reviewed.find(key,chinese);
        if(!fixed.isEmpty())return fixed;
        if(chinese)return index.optString(key,"");
        JSONArray row=index.optJSONArray(key);
        return row==null?"":row.optString(0);
      });
    }
    if(result.isEmpty() && a.lex!=null){
      RuIndex.Pair entry=a.lex.reference.sentence(input);
      if(entry!=null)result=chinese?entry.ru:entry.zh;
      if(result.isEmpty() && chinese && headword.length()<=10 && headword.matches("[一-鿿]+")){
        JSONArray ids=a.lex.reference.rows("Z"+headword);
        LinkedHashSet<String> words=new LinkedHashSet<>();
        for(int i=0;i<ids.length()&&words.size()<3;i++){
          Lexicon.Word w=a.lex.reference.word(ids.optString(i));
          if(w!=null)words.add(w.ru);
        }
        if(!words.isEmpty())result=String.join(" / ",words);
      }
    }
    if(!normalized.isEmpty())matches.put(input,result);
    return result;
  }

  private Map<String,String> words(String text) throws Exception {
    Map<String,String> result=new LinkedHashMap<>();
    Matcher tokens=RUSSIAN.matcher(SentenceMemory.key(text,false));
    while(tokens.find() && result.size()<7) {
      String token=Lexicon.key(tokens.group());
      if(token.length()<3 || result.containsKey(token))continue;
      List<Lexicon.Word> matches=a.lex.search(token,true);
      if(matches.isEmpty())continue;
      String meaning=matches.get(0).zh.split("[、，,；;。]",2)[0].trim();
      if(!meaning.isEmpty() && meaning.length()<=22)result.put(token,meaning);
    }
    return result;
  }

  String hints(String sentence) throws Exception {
    StringBuilder note=new StringBuilder();
    for(Map.Entry<String,String> item:words(sentence).entrySet()) {
      if(note.length()>0)note.append(" · ");
      note.append(item.getKey()).append(' ').append(item.getValue());
    }
    return note.toString();
  }

  String translate(String sentence) throws IOException {
    try {
      String exact=find(sentence);
      if(!exact.isEmpty())return exact;
    } catch(IOException | JSONException error) {
      android.util.Log.w("Slovo","Translation memory is unavailable",error);
    }
    return infer(sentence);
  }

  String infer(String sentence) throws IOException {
    String source=sentence.trim();
    CourseModels.Pack pack=LocalLanguageModel.translationPack(a);
    String cacheKey=(pack==null?"mini":pack.id)+"|"+source;
    String cached=generated.get(cacheKey);
    if(cached!=null)return cached;
    String translated=LocalLanguageModel.translate(a,source);
    generated.put(cacheKey,translated);
    return translated;
  }
}
