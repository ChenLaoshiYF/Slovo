package studio.tingye.reader;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The model ships with the APK. It is prepared and memory-mapped only on the first request. */
final class LocalLanguageModel {
  static final String ENABLED="onDeviceLanguageModel";
  static final String TRANSLATION_ADAPTER="ru-zh-v2.gguf";
  static final String CLASSROOM_ADAPTER="ru-zh-v3.gguf";
  static final String LARGE_TRANSLATION="translation.power";
  private static final int CHUNKS=8;
  private static final long BYTES=396705472L;
  private static final ExecutorService RELEASE=Executors.newSingleThreadExecutor();
  private static final Set<String> verifiedAdapters = new HashSet<>();
  private static volatile boolean loaded;
  private static boolean available=true;

  static boolean enabled(SharedPreferences prefs) { return prefs.getBoolean(ENABLED,false); }

  static synchronized boolean loadLibrary() {
    if(!available) return false;
    if(!loaded) {
      try { System.loadLibrary("slovo_inference"); loaded=true; }
      catch(UnsatisfiedLinkError error) {
        available=false;
        android.util.Log.w("Slovo","Local inference library is unavailable",error);
      }
    }
    return loaded;
  }

  static String complete(Context context,String instruction,String text,int tokens) throws IOException {
    return respond(context,turn("system",instruction)+turn("user",text),tokens);
  }

  static final String TRANSLATION="中文译成俄语，俄文译成中文。忠实保留否定、人名、数字、时态和体。只输出译文。 /no_think";

  static String translate(Context context,String text) throws IOException {
    if(text == null || text.trim().isEmpty()) throw new IOException("先输入要翻译的文字");
    String calendar=CalendarPhrases.translate(text);
    if(calendar!=null)return calendar;
    RuIndex.Pair exact=ScenarioPhrases.of(context).find(text);
    if(exact!=null)return toRussian(text)?exact.ru:exact.zh;
    String ticket=TranslationAgreement.tickets(text);
    if(ticket!=null)return ticket;
    String travel=TranslationAgreement.travel(text);
    if(travel!=null)return travel;
    CourseGrammar.Pair grammar=CourseGrammar.parse(text);
    if(grammar!=null)return grammar.translation();
    boolean target=toRussian(text);
    String weights=TranslationChecks.classroom(text)?CLASSROOM_ADAPTER:TRANSLATION_ADAPTER;
    CourseModels.Pack large=translationPack(context);
    String invalid="";
    for(int attempt=0;attempt<2;attempt++){
      if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("已取消");
      String prompt=large!=null?turn("system",directional(target))+turn("user",text):translationPrompt(text);
      if(attempt>0)prompt=turn("system",TRANSLATION+TranslationChecks.hints(text,target)
          +(TranslationAgreement.weekdays(text,!target)==0?"":TranslationAgreement.weekdayInstruction(TranslationAgreement.weekdays(text,!target),target))
          +" 保留时间、数字和原句的肯定或否定语气，不添加原文没有的信息。")+turn("user",text);
      String result;
      try{
        CourseModels.Pack current=attempt==0?large:null;
        String chosen=attempt==1&&CLASSROOM_ADAPTER.equals(weights)&&large==null?TRANSLATION_ADAPTER:weights;
        result=generate(context,prompt,192,current,current==null?chosen:null,true);
      }catch(java.io.InterruptedIOException cancelled){throw cancelled;}
      catch(IOException failure){
        if(attempt!=0||large==null||Thread.currentThread().isInterrupted()||"已取消".equals(failure.getMessage()))throw failure;
        continue;
      }
      invalid=TranslationChecks.check(text,result,target);
      if(invalid.isEmpty())return target?TranslationAgreement.correct(result):result;
    }
    throw new IOException(invalid+"，请拆成短句再试");
  }

  static CourseModels.Pack translationPack(Context c){
    if(!CourseModels.prefs(c).getBoolean(LARGE_TRANSLATION,true)||EnginePolicy.warm(c))return null;
    CourseModels.Pack active=CourseModels.active(c);
    return active!=null&&active.qwen3()?active:null;
  }

  static boolean toRussian(String text) {
    long chinese = text.codePoints().filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN).count();
    long russian = text.codePoints().filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.CYRILLIC).count();
    return chinese > 0 && (russian == 0 || chinese * 2 >= russian);
  }

  static String translateModel(Context context, String text, String weights) throws IOException {
    return generate(context,translationPrompt(text),192,null,weights,true);
  }

  static String directional(boolean target){
    return (target?"将用户发来的中文翻译成自然、准确的俄语。只输出俄语译文。":"将用户发来的俄语翻译成自然、准确的简体中文。只输出中文译文。")
        +"保留人名、地名、时间、数量和否定。不要回答原文的问题。 /no_think";
  }

  static String translationPrompt(String text) {
    boolean toRussian=toRussian(text);
    int days=TranslationAgreement.weekdays(text,!toRussian);
    String instruction=TRANSLATION+(days!=0?TranslationAgreement.weekdayInstruction(days,toRussian):"");
    return turn("system",instruction)+turn("user",text);
  }

  static String chat(Context context,String instruction,List<String> history,String message)
      throws IOException {
    if(instruction.equals(TRANSLATION))return translate(context,message);
    StringBuilder prompt=new StringBuilder(turn("system",instruction));
    int first=Math.max(0,history.size()-6);
    for(int i=first;i<history.size();i++) {
      String text=history.get(i);
      int limit=text.offsetByCodePoints(0,Math.min(180,text.codePointCount(0,text.length())));
      prompt.append(turn(i%2==0?"user":"assistant",text.substring(0,limit)));
    }
    String current=turn("user",message);
    try {
      return respond(context,prompt.append(current).toString(),224);
    } catch(IOException error) {
      if(first==history.size() || Thread.currentThread().isInterrupted()
          || !"端侧模型暂未生成文字".equals(error.getMessage()))throw error;
      return respond(context,turn("system",instruction)+current,160);
    }
  }

  static String turn(String role,String text) {
    return "<|im_start|>"+role+"\n"+text.replace("<|","‹|")+"<|im_end|>\n";
  }

  private static String respond(Context context,String prompt,int tokens) throws IOException {
    CourseModels.Pack pack=CourseModels.active(context);
    return generate(context,prompt,tokens,pack,pack==null?null:pack.adapterName(),false);
  }

  static synchronized File adapter(Context context,String name) throws IOException {
    File target=new File(context.getNoBackupFilesDir(),name);
    String expected;
    switch(name) {
      case CLASSROOM_ADAPTER:
        expected="5cb35952cfd4a024be6452c0655b4cf137e656a3714dde48d56ad6c0d8508c5b";
        break;
      case TRANSLATION_ADAPTER:
        expected="7c26e370b9fe30163c514f75c72709f6c86664ba1ac1f24d8174a94fde8bb963";
        break;
      case "course-lite-v1.gguf":
        expected="29bddf7159a6676d260ca8d6107ab71a242fb9dd6d56f059d37518aa67e043da";
        break;
      case "course-plus-v1.gguf":
        expected="12190f421b696ece89da264f9248897aa84c795f782ff0b74dfa4d98204e6b96";
        break;
      default: throw new IOException("找不到适配权重");
    }
    if(target.isFile() && (verifiedAdapters.contains(name) || expected.equals(sha256(target)))) {
      verifiedAdapters.add(name);
      return target;
    }
    File tmp=new File(target.getPath()+".part");
    try {
      try(InputStream in=context.getAssets().open("ai/"+name);
          FileOutputStream out=new FileOutputStream(tmp)) {
        byte[] buf=new byte[65536];int n;
        while((n=in.read(buf))!=-1)out.write(buf,0,n);
      }
      if(!expected.equals(sha256(tmp)) || !tmp.renameTo(target)) throw new IOException("无法校验端侧权重");
      verifiedAdapters.add(name);
      return target;
    } finally {
      tmp.delete();
    }
  }

  private static String sha256(File file) throws IOException {
    try(InputStream in=new FileInputStream(file)) {
      MessageDigest digest=MessageDigest.getInstance("SHA-256");
      byte[] buffer=new byte[65536];
      for(int n;(n=in.read(buffer))!=-1;) digest.update(buffer,0,n);
      StringBuilder hex = new StringBuilder(64);
      for(byte value:digest.digest()) hex.append(String.format(Locale.ROOT,"%02x",value&255));
      return hex.toString();
    } catch(NoSuchAlgorithmException error) {
      throw new IOException("无法校验端侧权重",error);
    }
  }

  private static String generate(Context context,String prompt,int tokens,CourseModels.Pack pack,
                                 String weights,boolean deterministic) throws IOException {
    if(!loadLibrary()) throw new IOException("模型不支持此系统架构");
    File model=pack==null?prepare(context):pack.ready(context);
    if(Thread.currentThread().isInterrupted()) throw new IOException("已取消");
    prompt += "<|im_start|>assistant\n"+(pack==null || pack.qwen3()?"<think>\n\n</think>\n\n":"");
    int threads=EnginePolicy.threads(context);
    File adapter=weights==null?null:adapter(context,weights);
    byte[] result=EnginePerformance.generate(context,model,prompt,threads,tokens,adapter,deterministic);
    if(result==null) throw new IOException("端侧模型暂未生成文字");
    return cleanResult(new String(result,StandardCharsets.UTF_8));
  }

  private static String runningPath="";
  static synchronized byte[] run(File model,String prompt,int threads,int tokens,File adapter,boolean deterministic) {
    if(!runningPath.equals(model.getPath())){release();runningPath=model.getPath();}
    return infer(runningPath.getBytes(StandardCharsets.UTF_8),prompt.getBytes(StandardCharsets.UTF_8),threads,tokens,
        adapter==null?null:adapter.getPath().getBytes(StandardCharsets.UTF_8),deterministic);
  }

  static synchronized File prepare(Context context) throws IOException {
    File model=new File(context.getNoBackupFilesDir(),"qwen3-0.6b-q4km-v1.gguf");
    if(model.isFile() && model.length()==BYTES)return model;
    File partial=new File(model.getPath()+".part");
    try(FileOutputStream output=new FileOutputStream(partial)) {
      byte[] buffer=new byte[256*1024];
      for(int part=0;part<CHUNKS;part++) {
        try(InputStream input=context.getAssets().open("ai/qwen-q4.part"+part)) {
          for(int n;(n=input.read(buffer))!=-1;) {
            if(Thread.currentThread().isInterrupted()) throw new IOException("已取消");
            output.write(buffer,0,n);
          }
        }
      }
    } catch(IOException error) {
      partial.delete();
      throw error;
    }
    if(partial.length()!=BYTES || !partial.renameTo(model)) {
      partial.delete();
      throw new IOException("无法准备端侧模型文件");
    }
    new File(context.getNoBackupFilesDir(),"qwen-0.5b-q4-v1.gguf").delete();
    return model;
  }

  static synchronized void unloadCpu() {
    if(loaded&&!runningPath.isEmpty()){release();runningPath="";}
  }

  static void cancel() {
    EnginePerformance.cancel();
    GpuLink.cancel();
    if(loaded) interrupt();
  }

  static void stop() {
    EnginePerformance.cancel();
    GpuLink.disconnect();
    if(!loaded)return;
    interrupt();
    RELEASE.execute(LocalLanguageModel::unloadCpu);
  }

  private static native byte[] infer(byte[] filename,byte[] prompt,int threads,int maxTokens,byte[] adapter,boolean deterministic);
  private static native void interrupt();
  private static native void release();

  // Strip model control tokens and trailing meta-commentary, preserving learner text such as URLs.
  static String cleanResult(String raw){
    String text=raw.replaceAll("(?is)<think>.*?(?:</think>|$)","")
        .replaceAll("(?is)<\\|(?:im_end|im_start|endoftext)\\|>.*$","")
        .replaceAll("(?im)^\\s*\\(?(?:note|instruction|system|assistant)\\s*:[^\\r\\n]*","")
        .replaceAll("(?i)(?<!\\S)/(?:no(?:_think)?|think)(?=\\s|$)","").trim();
    return text.replaceAll("[ \\t]+\\n","\n").replaceAll("\\n{3,}","\n\n");
  }
}
