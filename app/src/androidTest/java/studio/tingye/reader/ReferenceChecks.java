package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.*;
import android.view.*;
import java.util.*;
import org.json.*;

/** End-to-end tests use the real launcher, local speech, local dictionary and Android UI. Disposable AVD only. */
final class ReferenceChecks {
  final Instrumentation test;
  final DeskChecks ui;
  final StateChecks capture;
  final StringBuilder evidence=new StringBuilder();
  WordActivity a;
  ReferenceChecks(Instrumentation test){this.test=test;capture=new StateChecks(test);ui=capture.ui;}
  void check(boolean ok,String label){if(!ok)throw new AssertionError(label);evidence.append("OK ").append(label).append("\n");android.util.Log.i("StateAudit","reference "+label);}
  void snap(String name)throws Exception{
    if(a.frosted){
      for(int i=0;i<140&&!capture.planeReady();i++)Thread.sleep(90);
      check(capture.planeReady(),"rendered glass "+name);
    }
    Thread.sleep(260);capture.snap("ref-"+name);
  }
  void click(String name)throws Exception{ui.main(()->ui.click(name));Thread.sleep(180);}
  void tag(String name)throws Exception{
    for(int i=0;i<200;i++){
      boolean[] ok={false};ui.main(()->ok[0]=a.shell.findViewWithTag(name)!=null);
      if(ok[0])return;Thread.sleep(80);
    }
    throw new AssertionError("missing tag "+name);
  }
  void find(String q,String k)throws Exception{
    List<Lexicon.Word> found=a.lex.search(q,false);
    check(found.stream().anyMatch(w->w.k.equals(k)),q+" -> "+k);
  }
  JSONArray book()throws Exception{return new JSONArray(a.getPreferences(0).getString(StudyText.BOOK,"[]"));}
  private void documents()throws Exception{
    if(android.os.Build.VERSION.SDK_INT<29)return;
    android.content.ContentResolver resolver=a.getContentResolver();
    android.content.ContentValues values=new android.content.ContentValues();
    values.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,"slovo-test-"+System.nanoTime()+".txt");
    values.put(android.provider.MediaStore.MediaColumns.MIME_TYPE,"text/plain");
    android.net.Uri uid=resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
    if(uid==null)throw new AssertionError("document");
    try{
      String sample="Мы стали друзьями.\nЯ читаю книгу.";
      try(java.io.OutputStream out=resolver.openOutputStream(uid,"wt")){
        out.write(("\uFEFF"+sample).getBytes("UTF-8"));
      }
      ui.main(()->{a.texts.open("desk","");a.onActivityResult(StudyText.READ_FILE,-1,new Intent().setData(uid));});
      ui.waitFor(sample);
      check(ui.edit(a.body).getText().toString().equals(sample),"content URI import and UTF-8 BOM");
      ui.main(()->a.onActivityResult(StudyText.EXPORT,-1,new Intent().setData(uid)));
      boolean ok=false;
      for(int t=0;t<80&&!ok;t++){
        Thread.sleep(100);
        try(java.io.InputStream in=resolver.openInputStream(uid)){
          byte[] bytes=new byte[4096];int n=in.read(bytes);
          if(n>0)ok=new String(bytes,0,n,"UTF-8").equals(a.texts.exportText());
        }
      }
      check(ok,"document provider TSV bytes");
    }finally{resolver.delete(uid,null,null);}
  }
  void lessons() throws Exception{
    // Exercise the actual activity reply dispatcher, not the ungrounded generic generation method.
    RoleChat live=new RoleChat(a);
    Class<?> type=Class.forName("studio.tingye.reader.RoleChat$Role");
    java.lang.reflect.Method reply=RoleChat.class.getDeclaredMethod("reply",type,boolean.class,CloudAi.Provider.class,List.class,String.class);
    reply.setAccessible(true);
    List<String> turns=new ArrayList<>();
    String active="";
    String intro="我不知道怎么用俄语介绍自己";
    String[][] probes={
      {"TUTOR","教我怎么打招呼","Здравствуйте"},{"TUTOR","老师呢","Ивановна"},
      {"TUTOR","Я студент и я учиться русский язык.","учу русский язык"},
      {"TUTOR","陪我聊聊天气","погода"},{"TUTOR","那明天呢？","будет завтра"},
      {"CAFE","我想要一杯不加糖的咖啡","кофе без сахара"},{"CAFE","打包","с собой"},
      {"CAFE","我想喝一杯不加糖的绿茶","зелёного чая без сахара"},
      {"STATION","我想明天去莫斯科","до Москвы на завтра"},{"STATION","往返","обратный билет"},
      {"EXAM",intro,"изучаете"},{"HOTEL",intro,"бронь"},{"GUIDE",intro,"посмотреть"},
      {"EDITOR",intro,"изучаю"},{"STUDENT","我学电子科学，我不太会俄语","электронику"},
      {"STUDENT","我喜欢天文学","Мне нравится астро"},{"STUDENT","那数学呢？","нравится математ"},
      {"STUDENT","我不喜欢篮球","не нравится баскет"},{"STUDENT","那音乐呢？","не нравится муз"},
      {"EXPAND","Весной мы ездили на море.","по берегу"},{"COMPOSE","给老师写一封俄文邮件，请问周二能否见面。","во вторник"}
    };
    for(String[] p:probes){
      if(!active.equals(p[0])){turns.clear();active=p[0];}
      Object role=Enum.valueOf((Class)type,p[0]);
      String value=(String)reply.invoke(live,role,false,null,turns,p[1]);
      check(value.toLowerCase(Locale.ROOT).contains(p[2].toLowerCase(Locale.ROOT)) &&
          value.matches("(?s)^[«А-Яа-яЁё].*")&&!value.contains("/no"),"teaching "+p[0]+" "+p[2]+" / "+value.split("\n")[0]);
      turns.add(p[1]);turns.add(value);
    }
    check(RoleContext.interest(a.lex.reference,"CAFE",turns,"我喜欢篮球").isEmpty(),"interest context isolated");
    check(RoleContext.interest(a.lex.reference,"TUTOR",turns,"我喜欢看俄罗斯电影").isEmpty(),"no partial interest match");
    check("Я учусь.".equals(LocalLanguageModel.cleanResult("<think>ignore</think>Я учусь. /no\n\n(Note: explanation)")),"no leaked prompt");
    check(RoleContext.dialogue("TUTOR",Collections.emptyList(),"那明天呢？").isEmpty(),"unrelated chat stays isolated");
  }
  String run()throws Exception{
    Intent launch=new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    a=ui.a=capture.a=(WordActivity)test.startActivitySync(launch);
    for(int i=0;i<300&&a.data==null;i++)Thread.sleep(100);
    ui.waitFor("文本精读");
    ui.main(()->a.getPreferences(0).edit().remove(StudyText.BOOK).commit());
    ui.main(()->a.show("desk"));
    check(a.feedback.offline(),"offline");
    if(!a.frosted){ui.main(()->a.show("settings"));click("工程灰阶");ui.main(()->a.show("desk"));}
    snap("01-desk");
    long t=SystemClock.elapsedRealtime();
    String[][] cases={{"занимает","занимать"},{"стали","стать"},{"стали","сталь"},{"кни́ги","книга"},{"друзьями","друг"},{"временем","время"},{"красную","красный"},{"университетом","университет"},{"помогите","помочь"},{"меня","я"},{"Москве","москва"},{"занимаюсь","заниматься"},{"ghbdtn","привет"},{"privet","привет"},{"Moskva","москва"},{"大学","университет"},{"书","книга"}};
    for(String[] row:cases)find(row[0],row[1]);
    evidence.append("elapsedFor17ms=").append(SystemClock.elapsedRealtime()-t).append('\n');
    check(a.lex.reference.examples("сталь",10).stream().noneMatch(pair->pair.ru.contains("стали друзьями")),"no homograph leak into steel");
    find("могу","мочь");find("маме","мама");find("работой","работа");
    check(a.lex.reference.forms("по").isEmpty(),"no phantom preposition");
    check(a.lex.reference.entry("мама").optString(1).contains("mam"),"IPA from attested headword");
    check(a.lex.reference.guide("Мы стали друзьями.").optString(3).equals("стать"),"стали verb");
    check(a.lex.reference.guide("Эта деталь сделана из стали.").optString(3).equals("сталь"),"стали noun");
    check(a.translations.find("Я читаю книгу.").equals("我在读书。"),"lesson translation");
    check(!a.translations.find("занимает").isEmpty(),"offline inflected word");
    check(a.lex.reference.forms("книги").stream().anyMatch(r->r.label.contains("属格")&&r.label.contains("复数")&&r.label.contains("宾格")),"ambiguous cases");
    List<RuIndex.Pair> pairs=a.lex.reference.examples("книга",5);
    check(!pairs.isEmpty()&&!a.lex.reference.examples("大学",2).isEmpty(),"bilingual concordance");
    RuIndex.Pair p=pairs.get(0);
    check(!a.translations.find(p.ru).isEmpty()&&!a.translations.find(p.zh).isEmpty(),"both directions");
    check(StudyText.tsv("=1+1\tx\n").equals("'=1+1 x"),"safe export");
    ui.main(()->a.texts.intercept(new Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT,"книги")));
    tag("reference.forms");ui.waitFor("双语语境");snap("02-case");
    ui.main(()->a.searchBox.setText("стали"));Thread.sleep(450);tag("reference.forms");snap("03-stali");
    ui.main(()->a.searchBox.setText("ghbdtn"));ui.waitFor("按俄文键盘转换");snap("04-keyboard");
    ui.main(()->a.searchBox.setText("大学"));ui.waitFor("双语语境");snap("05-zh");
    ui.main(()->a.searchBox.setText("занимает"));Thread.sleep(380);tag("reference.forms");snap("06-verb");
    Lexicon.Word head=a.lex.reference.word("занимать");
    ui.main(()->a.open(head,"search"));ui.waitFor("继续学习");snap("07-entry");
    ui.main(()->a.texts.example("detail",p.ru,p.zh,p.source,"книга"));tag("reference.loaded");snap("08-context");
    ui.main(()->a.onBackPressed());check(a.screen.equals("detail"),"back to detail");
    ui.main(()->a.show("desk"));click("文本精读");snap("09-input");
    ui.main(()->ui.edit(a.body).setText("Я читаю книгу. Мы идём в библиотеку."));
    click("逐句精读");tag("reference.loaded");snap("10-read");
    check(ui.find(a.body,"我在读书。")!=null,"visible exact translation");
    click("选择 книга");ui.waitFor("加入所选 1");snap("16-selected");click("取消选择 книга");
    click("下一句");tag("reference.loaded");snap("11-next");
    click("上一句");tag("reference.loaded");click("译这句");check(a.screen.equals("ai_translate"),"translation launch");
    check(ui.edit(a.body).getText().toString().equals("Я читаю книгу."),"prefill");
    ui.main(()->a.onBackPressed());tag("reference.loaded");
    click("存摘句");click("存摘句");check(book().length()==1,"dedup");
    ui.main(()->a.texts.book("desk"));snap("12-book");
    check(a.texts.exportText().contains("Я читаю книгу.\t我在读书。")&&a.texts.exportText().contains("\tкнигу\t0\t0"),"exported pair and target");
    click("原句填空");snap("13-cloze");click("提示");snap("17-hint");
    String key=book().getJSONObject(0).getString("w");
    ui.main(()->ui.edit(a.body).setText(key.toUpperCase(Locale.ROOT)));click("检查");snap("14-feedback");
    JSONObject record=book().getJSONObject(0);
    check(record.getInt("hits")==1&&record.getLong("due")>System.currentTimeMillis(),"right answer scheduled");
    click("查看本轮结果");click("回摘句本");click("原句填空");click("看答案");
    check(book().getJSONObject(0).getInt("miss")==1,"reveal scheduled");
    documents();
    ui.main(()->a.texts.intercept(new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT,"Она пишет письмо. Я читаю книгу.")));
    tag("reference.loaded");snap("15-share");check(a.screen.equals(StudyText.PAGE),"share sentence");
    ui.main(()->a.texts.open("desk","Мы стали друзьями. Эта деталь сделана из стали."));
    tag("reference.loaded");check(ui.find(a.shell,"стали → стать")!=null,"verb headword in reader");snap("18-verb-in-context");
    click("下一句");tag("reference.loaded");check(ui.find(a.shell,"стали → сталь")!=null,"noun headword in reader");snap("19-noun-in-context");
    ui.main(()->{a.show("settings");ui.click("工程灰阶");a.texts.open("desk","Я живу в Москве.");});
    tag("reference.loaded");check(!a.frosted,"gray reader");snap("20-gray");
    ui.main(()->{a.show("settings");ui.click("工程灰阶");a.getPreferences(0).edit().remove(StudyText.BOOK).commit();a.texts.book("desk");});
    check(a.frosted,"return glass");snap("21-empty");
    ui.main(()->a.texts.open("desk",""));ui.main(()->ui.edit(a.body).setText("123"));click("逐句精读");snap("22-invalid");
    ui.main(()->a.texts.open("desk","Тест. "+String.join("",Collections.nCopies(210,"я "))));
    tag("reference.loaded");click("下一句");tag("reference.loaded");snap("23-long");
    lessons();
    ui.main(()->a.finish());
    return evidence.toString();
  }
}
