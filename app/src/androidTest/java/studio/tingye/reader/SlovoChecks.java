package studio.tingye.reader;

import android.app.Instrumentation;
import android.os.Bundle;
import com.k2fsa.sherpa.onnx.*;
import java.lang.reflect.Method;
import java.util.*;
import org.json.*;

/** Device-level regression checks, excluded from distributed APKs. */
public final class SlovoChecks extends Instrumentation {
  private Bundle arguments;
  private int checks;
  @Override public void onCreate(Bundle arguments) { super.onCreate(arguments);this.arguments=arguments;start(); }
  private void require(boolean value,String label) {
    if(!value)throw new AssertionError(label);
    checks++;android.util.Log.i("SlovoChecks","PASS "+label);
  }
  @Override public void onStart() {
    Bundle output=new Bundle();
    try {
      String suite=arguments.getString("suite","data");
      String evidence="";
      if(java.util.Arrays.asList("desk","packs","feed","ask","path","topics","polish","workbook","extras").contains(suite)){new DeskChecks(this).run(suite);require(true,suite);}
      else if(java.util.Arrays.asList("states9","offline9","bars9","pages10","glass10","themeReset10","themeFirst10","themeReturn10","themeOn10").contains(suite)){new StateChecks(this).run(suite);require(true,suite);}
      else if(suite.equals("classroom")){new WorkbenchChecks(this).classroom();require(true,"classroom");}
      else if(suite.equals("screens")){new WorkbenchChecks(this).run();require(true,"screens");}
      else if(suite.equals("engines")){evidence=EngineChecks.run(this);require(true,suite);}
      else if(suite.equals("gpu-q17")||suite.equals("gpu-q4")){
        evidence=LargeModelChecks.run(getTargetContext(),suite.equals("gpu-q17")?CourseModels.Pack.Q17:CourseModels.Pack.Q4);
        require(true,suite);
      }
      else if(suite.equals("gpu-calibration")){
        android.content.Context target=getTargetContext();
        StringBuilder events=new StringBuilder();
        String result=EnginePerformance.calibrate(target,EnginePerformance.ticket(),step->events.append(step).append(" / "));
        evidence=events.toString()+result;
        require(EnginePolicy.calibrated(target)&&result.contains(" ms")&&result.contains(" 层")&&result.contains("GPU "),evidence);
      }
      else if(suite.equals("examples")){evidence=ExampleChecks.run(this);require(true,suite);}
      else if(suite.equals("engine-ui")){evidence=new EngineUiChecks(this).run();require(true,suite);}
      else if(suite.equals("updateRoutes")){evidence=UpdateRouteChecks.run(this);require(true,suite);}
      else if(suite.startsWith("art16")){evidence=new ArtChecks(this).run(suite);require(true,suite);}
      else if(suite.equals("trail")){TrailChecks trail=new TrailChecks(this);trail.run();evidence=trail.results.toString();require(true,"trail");}
      else if(suite.equals("life")){new LifeChecks(this).run();require(true,"life");}
      else if(suite.equals("speech"))speech();
      else if(suite.equals("photo15"))photo15();
      else if(suite.equals("pronunciation")){new PronunciationChecks(this).run();require(true,"pronunciation examples, listening rounds and retries");}
      else if(suite.equals("installer"))installer();
      else if(suite.equals("secondary")){new InterfaceAudit(this).secondaryPanels();require(true,"secondary");}
      else if(suite.equals("reference15")){evidence=new ReferenceChecks(this).run();require(true,suite);}
      else if(suite.equals("keyboard")){new InterfaceAudit(this).keyboardOnly();require(true,"keyboard");}
      else if(suite.equals("interface")){new InterfaceAudit(this).run();require(true,"layout and role conversations");}
      else if(suite.equals("evidence"))evidence();
      else if(suite.equals("adapt"))adapt();
      else if(suite.equals("chat"))chat();
      else if(suite.equals("review-order"))reviewOrder();
      else if(suite.equals("recall-replay"))recallReplay();
      else if(suite.equals("translation-weights"))translationWeights();
      else if(suite.equals("translation-memory"))translationMemory();
      else data();
      output.putString("stream","PASS "+suite+" · "+checks+" checks\n"+evidence);finish(-1,output);
    } catch(Throwable error) {
      android.util.Log.e("SlovoChecks","FAIL",error);
      output.putString("stream","FAIL "+error+"\n");finish(0,output);
    }
  }
  private void reviewOrder() throws Exception {
    Lexicon lex = new Lexicon(getTargetContext());
    try (StudyStore store = new StudyStore(getTargetContext(), lex)) {
      android.database.sqlite.SQLiteDatabase db = store.getWritableDatabase();
      db.beginTransaction();
      try {
        store.cards.clear();
        store.goal = 0;
        store.session = new StudyStore.Session();
        long now = System.currentTimeMillis();
        long day = (long) MemoryModel.DAY;
        StudyStore.Card lowerRisk = testCard("low", now - 7 * day, now - 2 * day, 14, 1);
        StudyStore.Card higherRisk = testCard("high", now - 7 * day, now - day, 3, 1);
        StudyStore.Card future = testCard("future", now - 7 * day, now + day, .5, 1);
        StudyStore.Card newWord = testCard("new", 0, 0, 2, 0);
        for (StudyStore.Card card : Arrays.asList(lowerRisk, higherRisk, future, newWord))
          store.cards.put(card.k, card);
        store.start();
        require(store.session.queue.equals(Arrays.asList("high", "low")),
            "lower predicted recall takes precedence, future and unstudied cards stay out");
        store.cards.remove("high");
        store.start();
        require(store.session.queue.equals(Arrays.asList("high", "low")),
            "in-progress queue keeps its order");
      } finally {
        db.endTransaction();
      }
    } finally {
      lex.close();
    }
  }

  private StudyStore.Card testCard(String key, long last, long due, double half, int seen) {
    StudyStore.Card card = new StudyStore.Card(new Lexicon.Word(key, key, "", ""));
    card.seen = seen;
    card.last = last;
    card.due = due;
    card.half = half;
    return card;
  }

  private void recallReplay() throws Exception {
    Lexicon lex = new Lexicon(getTargetContext());
    try (StudyStore store = new StudyStore(getTargetContext(), lex)) {
      android.database.sqlite.SQLiteDatabase db = store.getWritableDatabase();
      db.beginTransaction();
      try {
        long now = System.currentTimeMillis();
        store.cards.clear();
        store.clearChat();
        store.plan = lex.books.get(0).k;
        store.goal = 50;
        store.session = new StudyStore.Session();
        System.arraycopy(MemoryModel.PRIOR, 0, store.weights, 0, store.weights.length);
        for (int i = 0; i < 26; i++) {
          StudyStore.Card card = testCard("due" + i, now - (long) MemoryModel.DAY, now - 1000, 2, 1);
          store.cards.put(card.k, card);
        }
        store.start();
        int batchSize = store.session.queue.size();
        String key = lex.book(store.plan).words.get(0);
        store.session = new StudyStore.Session();
        store.session.day = StudyStore.today();
        store.session.queue.add(key);
        store.grade(key, 0, StudyStore.AnswerSource.SELF_REPORT, now);
        long originalDue = store.cards.get(key).due;
        store.grade(key, 2, StudyStore.AnswerSource.DIRECT, now + 30_000);
        StudyStore.Card retry = store.cards.get(key);
        android.util.Log.i("SlovoChecks", "REPLAY batch=" + batchSize + " newBefore26=" + (batchSize-25)
            + " shortRetryHits=" + retry.hits + " originalDueMinutes=" + (originalDue-now)/60000.0
            + " retryDueMinutes=" + (retry.due-now)/60000.0);
        require(batchSize == 25, "all outstanding due batches precede new learning");
        require(retry.hits == 0 && retry.due == originalDue, "30-second retry preserves the spaced appointment");
        require(retry.seen == 2 && retry.miss == 1, "retry still appears in practice activity");
        require(store.estimate(key, 2, StudyStore.AnswerSource.DIRECT, originalDue).card.due > originalDue,
            "successful on-time relearning can graduate");
        long later = now + (long) MemoryModel.DAY;
        StudyStore.Estimate choice = store.estimate(key, 2, StudyStore.AnswerSource.CHOICE_CORRECT, later);
        StudyStore.Estimate direct = store.estimate(key, 2, StudyStore.AnswerSource.DIRECT, later);
        require(!choice.calibrated && choice.card.hits == 0 && choice.card.due < direct.card.due,
            "choice recognition does not produce long-term evidence");
        require(direct.calibrated && direct.card.hits == 1, "spaced direct recall updates the model");
        StudyStore.Estimate wrong = store.estimate(key, 1, StudyStore.AnswerSource.CHOICE_WRONG, later);
        require(!wrong.calibrated && wrong.card.miss == 2 && wrong.card.due == later + 480_000,
            "wrong recognition schedules relearning without calibrating the model");
        require(MemoryModel.boundedWeight(1,-1)==0 && MemoryModel.boundedWeight(2,1)==0,
            "learned weights preserve the directions of success and lapses");
        double weakHalf = .12 * .45;
        double weakAtDue = MemoryModel.recall(MemoryModel.delay(weakHalf,2)/MemoryModel.DAY,weakHalf);
        require(Math.abs(weakAtDue-MemoryModel.TARGET)<.0001,
            "short half-life reaches the recall target without a six-hour artificial floor");
        MemoryModel.Replay replay = new MemoryModel.Replay();
        for (int i=0;i<10;i++) replay.observe(.9, 2);
        replay.observe(.4,1);
        replay.observe(.25,0);
        require(replay.scored==1 && replay.observed==11 && replay.modelError==.0625 && replay.baselineError==1,
            "replay compares against previous answers only");
      } finally { db.endTransaction(); }
    } finally { lex.close(); }
  }

  private void evidence() throws Exception {
    Lexicon lex=new Lexicon(getTargetContext());
    try {
      Set<String> keys=new HashSet<>();
      for(Lexicon.Book book:lex.books)keys.addAll(book.words);
      for(String key:keys){
        JSONObject row=lex.reviewEvidence.getJSONObject(key);
        String ipa=row.getString("ipa");JSONArray pair=row.getJSONArray("line");
        if(!(ipa.startsWith("[") && ipa.endsWith("]") || ipa.startsWith("/") && ipa.endsWith("/"))
            || ipa.matches("(?s).*[А-Яа-яЁё].*") || !pair.getString(0).matches("(?s).*[А-Яа-яЁё].*")
            || !pair.getString(1).matches("(?s).*\\p{IsHan}.*"))
          throw new AssertionError("Incomplete card "+key);
      }
      require(keys.size()==7219,"all 7219 distinct study words include IPA and bilingual sentences");
      require(lex.publishedWord("вс").ru.equals("всё"),"legacy key displays corrected headword");
      require(lex.reviewEvidence.getJSONObject("город").getString("ipa").contains("ˈ"),"stress in city IPA");
    }finally{lex.close();}
  }

  private void adapt() throws Exception {
    for(String input:new String[]{"Я не работаю в пятницу.","我需要两张票。","Мы купили три книги."}) {
      String reply=LocalLanguageModel.translate(getTargetContext(),input);
      android.util.Log.i("SlovoChecks","TRANSLATION "+input+" => "+reply);
      if(input.contains("пятницу"))require((reply.contains("五") && (reply.contains("不") || reply.contains("没"))),"weekday and negation preserved");
      else if(input.contains("票"))require(reply.contains("два билета"),"number and gender agreement");
      else require(reply.contains("三") && (reply.contains("书") || reply.contains("書")),"book count preserved");
    }
    Lexicon lex=new Lexicon(getTargetContext());
    StudyStore store=new StudyStore(getTargetContext(),lex);
    android.database.sqlite.SQLiteDatabase db=store.getWritableDatabase();
    db.beginTransaction();
    try {
      store.clearChat();
      Lexicon.Book book=lex.books.get(0);
      String word=book.words.get(book.words.size()-1);
      String modelWord=book.words.get(book.words.size()-2);
      store.recordChat("POLISH",Collections.singleton(word),Collections.singleton(modelWord));
      store.recordChat("TRANSLATE",Collections.singleton(word),Collections.singleton(modelWord));
      require(Arrays.equals(store.chatHabits(),new int[]{2,2,1}),"portrait reflects multi-turn practice");
      require(store.interests().get(word)>1.9,"repeat exposure increases recommendation weight");
      require(store.interests().get(modelWord)<.81, "assistant vocabulary has a smaller interest weight");
      store.plan=book.k;store.goal=100;store.session=new StudyStore.Session();store.start();
      require(store.session.queue.contains(word),"conversation vocabulary enters new-word queue");
      require(Collections.frequency(store.session.queue,word)==1,"no duplicated recommendation");
      store.clearChat();require(store.interests().isEmpty(),"forget conversation dataset");
    } finally { db.endTransaction();store.close();lex.close(); }
  }

  private void translationWeights() throws Exception {
    android.content.Context context=getTargetContext();
    android.content.SharedPreferences prefs=CourseModels.prefs(context);
    String previous=prefs.getString("desk.model",null);
    String ru="Маша ещё не отправила два письма.";
    String chinese="昨晚我买了两张音乐会门票。";
    try {
      prefs.edit().putString("desk.model",CourseModels.BASE).commit();
      String adapted=LocalLanguageModel.translate(context,ru);
      String baseline=LocalLanguageModel.translateModel(context,ru,null);
      android.util.Log.i("SlovoChecks","WEIGHTS BASE "+ru+" => "+baseline);
      android.util.Log.i("SlovoChecks","WEIGHTS LORA "+ru+" => "+adapted);
      require(!baseline.equals(adapted), "same greedy decoder produces different text with translation weights");
      String rawChinese=LocalLanguageModel.translateModel(context,chinese,LocalLanguageModel.TRANSLATION_ADAPTER);
      android.util.Log.i("SlovoChecks","WEIGHTS RAW "+chinese+" => "+rawChinese);
      String translated=LocalLanguageModel.translate(context,chinese);
      require(translated.equals("Вчера вечером я купил два билета на концерт."),"classifier time and quantity");
      require(TranslationAgreement.tickets("她订了三张火车票").equals("Она забронировала три билета на поезд."),"feminine ticket booking");
      require(TranslationAgreement.tickets("我们需要11张机票。").contains("11 билетов на самолёт"),"teens override final digit");
      require(TranslationAgreement.tickets("我想买21张电影票").contains("21 билет в кино"),"21 requires singular");
      require(TranslationAgreement.tickets("他们买了22张票").contains("купили 22 билета"),"22 requires genitive singular");
      require(TranslationAgreement.tickets("他没买两张电影票")==null,"no unsupported negation reversal");
      android.util.Log.i("SlovoChecks","WEIGHTS CHECKED "+chinese+" => "+translated);
      require(translated.matches("(?s).*[А-Яа-яЁё].*") && LocalLanguageModel.toRussian(chinese),
          "Chinese source chooses a Russian translation");
      require(!LocalLanguageModel.toRussian("Пожалуйста, напишите имя Анна (安娜)."),
          "a Chinese name in a Russian sentence does not flip translation direction");
      require(TranslationAgreement.weekdays("в четве́рг",true)==TranslationAgreement.weekdays("星期四",false)
          && TranslationAgreement.weekdays("周四，星期一不上班",false)!=TranslationAgreement.weekdays("星期四",false)
          && TranslationAgreement.weekdays("в этой среде",true)==0,
          "weekday checks detect changed and added dates without confusing the word for environment");
      for(CourseModels.Pack pack:CourseModels.Pack.values()) {
        if(!pack.installed(context)) continue;
        prefs.edit().putString("desk.model",pack.id).commit();
        require(CourseModels.active(context)==pack, "installed "+pack.id+" model selected for conversation");
        String reply=LocalLanguageModel.complete(context,
            "Ты учитель русского. Ответь кратко по-русски.","Поздоровайся с учеником.",48);
        require(reply.matches("(?s).*[А-Яа-яЁё]{2,}.*"),pack.id+" model and course adapter load in JNI");
        require(adapted.equals(LocalLanguageModel.translate(context,ru)),
            pack.id+" selection preserves bundled translation weights");
      }
    } finally {
      if(previous==null) prefs.edit().remove("desk.model").commit();
      else prefs.edit().putString("desk.model",previous).commit();
    }
  }

  private void translationMemory() throws Exception {
    WordActivity a=(WordActivity)startActivitySync(new android.content.Intent(getTargetContext(),WordActivity.class)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
    try {
      for(int i=0;i<100 && a.data==null;i++)Thread.sleep(100);
      require(a.data!=null,"study activity becomes ready");
      require(a.translations.find("入住时要交多少押金？").contains("залог"),"life guide Chinese to Russian");
      require(a.translations.find("Я пишу письмо маме.").contains("妈妈"),"course sentence offline");
      require(a.translations.reviewedCorrection("检查这句：Я пишу письмо маму.").contains("маме"),"teacher correction");
      require(a.translations.reviewedCorrection("Я пишу письмо маме.").isEmpty(),"correct sentence not corrected");
      require(a.translations.find("请填写电话号码。").equals("Укажите номер телефона."),
          "Chinese input reaches the offline memory and preserves original Russian spelling");
      require(a.translations.find("Где находится камера хранения?").equals("行李寄存处在哪里？"),
          "existing Russian-to-Chinese exact match still works");
      require(a.translations.find("行李寄存处在哪里？").equals("Где находится камера хранения?")
          && a.translations.find("行李寄存处在哪里。").isEmpty(),
          "full-width question mark is canonicalized without conflating statement and question");
      require(a.translations.find("Ты дома?").equals("你在家里吗？")
          && a.translations.find("Ты дома.").isEmpty(),
          "Russian declarative and question keep their own meanings");
      require(a.translations.find("Где находится камера хранения").equals("行李寄存处在哪里？")
          && a.translations.find("行李寄存处在哪里").equals("Где находится камера хранения?"),
          "an explicit question word works in both directions when typing without punctuation");
      require(a.translations.translate("请填写电话号码。行李寄存处在哪里？").equals(
          "Укажите номер телефона.\nГде находится камера хранения?"),
          "local chat can translate two verified sentences without generation");
      require(a.translations.find("Укажите номер телефона. Где находится камера хранения?").equals(
          "请填写电话号码。\n行李寄存处在哪里？"), "Russian passages retrieve both exact sentences");
      require(a.translations.find("Укажите номер телефона. Чужая фраза про снежного кита.").isEmpty(),
          "a missing phrase cannot vanish from the translated passage");
      String hints=a.translations.hints("Это мой паспорт.");
      require(!hints.isEmpty() && hints.equals(a.translations.hints("Это мой па́спорт.")),
          "a printed stress mark cannot split a Russian word into two glossary tokens");
      String broken="На этой неделе Анна не работает в четверг.";
      try {
        String clean=LocalLanguageModel.translate(getTargetContext(),broken);
        android.util.Log.i("SlovoChecks","WEEKDAY RETRY => "+clean);
        require(TranslationAgreement.weekdays(clean,false)==TranslationAgreement.weekdays(broken,true),
            "wrong weekday is repaired before being displayed");
      } catch(java.io.IOException error) {
        require("译文中的星期未能核对".equals(error.getMessage()),
            "unresolved wrong weekday is surfaced as an error");
      }
    } finally { runOnMainSync(a::finish); }
  }

  // Mixed printed text plus an unmodified UI screenshot from the physical pixel pipeline.
  private void photo15()throws Exception{
    android.content.Context c=getTargetContext();
    java.io.File file=new java.io.File(c.getCacheDir(),"language-sheet.png");
    android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(1640,730,android.graphics.Bitmap.Config.ARGB_8888);
    android.graphics.Canvas canvas=new android.graphics.Canvas(b);canvas.drawColor(android.graphics.Color.WHITE);
    android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    p.setColor(android.graphics.Color.BLACK);p.setTextSize(64);
    canvas.drawText("Этот стол занимает много места.",72,130,p);
    canvas.drawText("Мы стали друзьями.",72,270,p);
    canvas.drawText("Good morning everyone.",72,410,p);
    canvas.drawText("我正在学习俄语。",72,550,p);
    try(java.io.FileOutputStream stream=new java.io.FileOutputStream(file)){
      require(b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream),"printed sheet");
    }finally{b.recycle();}
    PhotoText page=PhotoWords.scan(c,android.net.Uri.fromFile(file));
    android.util.Log.i("SlovoChecks","Printed: "+page.text.replace("\n"," | "));
    // Import the controlled screenshot into private test storage without requesting storage permission.
    java.io.File shot=new java.io.File(c.getCacheDir(),"photo15.png");
    java.security.MessageDigest imageHash=java.security.MessageDigest.getInstance("SHA-256");
    try(java.io.InputStream input=new android.os.ParcelFileDescriptor.AutoCloseInputStream(
            getUiAutomation().executeShellCommand("cat /data/local/tmp/slovo-photo15.png"));
        java.io.FileOutputStream output=new java.io.FileOutputStream(shot)){
      byte[] bytes=new byte[8192];
      for(int n;(n=input.read(bytes))!=-1;){output.write(bytes,0,n);imageHash.update(bytes,0,n);}
    }
    String sha=String.format(java.util.Locale.ROOT,"%064x",new java.math.BigInteger(1,imageHash.digest()));
    android.util.Log.i("SlovoChecks","photo15 hash="+sha);
    PhotoText screen=PhotoWords.scan(c,android.net.Uri.fromFile(shot));
    android.util.Log.i("SlovoChecks","Screen: "+screen.text.replace("\n"," | "));
    android.util.Log.i("SlovoChecks","Screen words: "+screen.russianWords);
    require(page.russianWords.contains("занимает")&&page.russianWords.contains("друзьями"),"Russian terms");
    require(page.englishPhrases.stream().anyMatch(v->v.toLowerCase(Locale.ROOT).contains("good morning")),"English phrase");
    require(page.text.replace(" ","").contains("学习俄语"),"Chinese phrase");
    require(screen.russianWords.contains("занимает"),"real screen target");
    require(java.util.Collections.disjoint(screen.russianWords, java.util.Arrays.asList("х","ям","ия"))
        && screen.russianWords.containsAll(java.util.Arrays.asList("занимать","он","она","оно","место","дорога","час")),
        "ignore icon fragments and retain short pronouns");
    String input="Я в РФ и он. Да. 我 俄语\nУ ям есть края.\nх 42 UI";
    PhotoText sample=new PhotoText(input,true);
    require(sample.text.equals(input) && sample.russianWords.containsAll(java.util.Arrays.asList("я","в","рф","и","он","да","у","ям"))
        && !sample.russianWords.contains("х") && new PhotoText(input).russianWords.contains("х"),
        "preserve transcription, manual correction and context");
    String word=screen.russianWords.get(screen.russianWords.indexOf("занимает"));
    OfflineSpeech synth=new OfflineSpeech(c);
    Method prepare=OfflineSpeech.class.getDeclaredMethod("prepare");prepare.setAccessible(true);
    OfflineTts engine=(OfflineTts)prepare.invoke(synth);
    GeneratedAudio voice=engine.generate(word,0,1f);
    double energy=0;for(float v:voice.getSamples())energy+=v*v;
    android.util.Log.i("SlovoChecks","Read "+word+" at "+voice.getSampleRate()+" Hz, "+voice.getSamples().length+" samples");
    require(voice.getSampleRate()==22050&&energy>1&&voice.getSamples().length>4000,"OCR to offline speech");
  }
  private void speech() throws Exception {
    OfflineSpeech wrapper=new OfflineSpeech(getTargetContext());
    Method prepare=OfflineSpeech.class.getDeclaredMethod("prepare");prepare.setAccessible(true);
    OfflineTts engine=(OfflineTts)prepare.invoke(wrapper);
    for(String text:new String[]{"занимает","занимающимися","электромагнитный","Здравствуйте! Я учусь в университете.",
        "Этот стол занимает много места.","Вчера мы гуляли по набережной."}) {
      long start=android.os.SystemClock.elapsedRealtime();
      GeneratedAudio audio=engine.generate(text,0,1f);
      float peak=0;double energy=0;
      for(float value:audio.getSamples()) { peak=Math.max(peak,Math.abs(value));energy+=value*value; }
      require(audio.getSampleRate()==22050,"sample rate "+text);
      require(audio.getSamples().length>4000 && peak>.01 && energy>1,"non-silent PCM "+text);
      android.util.Log.i("SlovoChecks","SPEECH "+text+" samples="+audio.getSamples().length+" ms="+(android.os.SystemClock.elapsedRealtime()-start));
    }
    GeneratedAudio sample=engine.generate("Этот стол занимает много места.",0,1f);
    Method play=OfflineSpeech.class.getDeclaredMethod("play",float[].class,int.class,int.class,float.class);play.setAccessible(true);
    long start=android.os.SystemClock.elapsedRealtime();
    play.invoke(wrapper,sample.getSamples(),sample.getSampleRate(),0,1f);
    long normal=android.os.SystemClock.elapsedRealtime()-start;
    start=android.os.SystemClock.elapsedRealtime();
    play.invoke(wrapper,sample.getSamples(),sample.getSampleRate(),0,.72f);
    long slow=android.os.SystemClock.elapsedRealtime()-start;
    android.util.Log.i("SlovoChecks","PLAYBACK normalMs="+normal+" slowMs="+slow);
    require(slow>normal*1.12,"slow playback is audibly longer using the same PCM");
    Method assets=OfflineSpeech.class.getDeclaredMethod("prepareAssets");assets.setAccessible(true);
    java.io.File folder=(java.io.File)assets.invoke(wrapper);
    for(String[] input:new String[][]{{"Hello world. Learn Russian every day.","en-us"},{"你好，我正在学俄语。","cmn"}}) {
      float[] pcm=ClassicSpeech.synthesize(folder,input[0],input[1]);
      float peak=0;double energy=0;
      for(float value:pcm){peak=Math.max(peak,Math.abs(value));energy+=value*value;}
      require(pcm.length>8000 && peak>.01 && energy>1,"bundled auxiliary voice "+input[1]);
      play.invoke(wrapper,pcm,22050,0,1f);
    }
    wrapper.close();
  }
  private void data() throws Exception {
    // The repository needs an attached Activity context; construct via its owning activity.
    final WordActivity[] owner=new WordActivity[1];
    android.content.Intent launch=new android.content.Intent(getTargetContext(),WordActivity.class)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
    owner[0]=(WordActivity)startActivitySync(launch);
    DictionaryDetails details=new DictionaryDetails(owner[0]);
    JSONObject form=details.resolve("занимает");JSONObject root=form.getJSONObject("entry");
    require(root.getString("word").equals("занимать"),"inflection resolves to exact lemma");
    require(form.getString("form").equals("занима́ет"),"stress on inflected form");
    require(root.getJSONArray("senses").length()>=5,"complete meanings");
    require(root.getJSONArray("government").length()>=5,"case government");
    require(root.getJSONArray("forms").length()>=12,"verb conjugation");
    require(root.getJSONArray("examples").length()>=8,"bilingual examples");
    for(String word:new String[]{"книга","красивый","читать","учиться"}) {
      JSONObject entry=details.resolve(word).getJSONObject("entry");
      require(entry.getJSONArray("forms").length()>=6,"paradigm "+word);
    }
    details.close();
    require(TutorGuide.answer("CAFE","我想要一杯不加糖的咖啡").contains("кофе без сахара"),"reviewed cafe expression");
    require(TutorGuide.answer("STATION","我想明天去莫斯科").contains("до Москвы на завтра"),"reviewed station expression");
    require(!TutorGuide.answer("STATION","去莫斯科").contains("завтра"),"no invented travel date");
    require(TutorGuide.answer("TUTOR","Я студент и я учиться русский язык.").contains("я учу русский язык"),"reviewed beginner grammar correction");
    JSONObject valid=new JSONObject().put("url","https://github.com/ChenLaoshiYF/Slovo/releases/download/v0.9.0/Slovo-ARM64.apk")
        .put("sha256",String.join("",Collections.nCopies(64,"a"))).put("size",555000000);
    AppUpdates.validateAsset(valid);require(true,"official release asset accepted");
    for(String bad:new String[]{"http://github.com/ChenLaoshiYF/Slovo/releases/download/v1/a.apk",
        "https://evil.example/a.apk","https://github.com/Other/repo/releases/download/v1/a.apk"}) {
      valid.put("url",bad);boolean rejected=false;
      try {AppUpdates.validateAsset(valid);}catch(Exception expected){rejected=true;}
      require(rejected,"invalid update host rejected");
    }
  }
  private void chat() throws Exception {
    Class<?> roleClass=Class.forName("studio.tingye.reader.RoleChat$Role");
    Method instruction=roleClass.getDeclaredMethod("instruction");instruction.setAccessible(true);
    for(Object role:roleClass.getEnumConstants()) {
      String prompt=(String)instruction.invoke(role);
      String user=role.toString().equals("CAFE")?"我想要一杯不加糖的咖啡":
          role.toString().equals("STATION")?"我想明天去莫斯科":role.toString().equals("STUDENT")?"我学电子科学，我不太会俄语":"我不知道怎么用俄语介绍自己";
      switch(role.toString()){
        case "POLISH":user="Я учиться в университете.";break;
        case "COMPOSE":user="给老师写一封俄文邮件，请问周五能否见面。";break;
        case "EXPAND":user="Осенью мы поехали на Байкал.";break;
        case "TRANSLATE":user="我想去莫斯科。";break;
      }
      String reply=WritingPractice.answer(getTargetContext(),role.toString(),prompt,Collections.emptyList(),user);
      android.util.Log.i("SlovoChecks","CHAT "+role+" USER "+user+" REPLY "+reply);
      if(role.toString().equals("COMPOSE"))require(reply.contains("пятницу") && reply.contains("уважением"),"email addresses the requested day and register");
      if(role.toString().equals("EXPAND"))require(reply.length()>user.length()+12,"expansion adds material");
      require(!reply.isEmpty(),"reply "+role);
      require(reply.matches("(?s).*[А-Яа-яЁё]{2,}.*"),"Russian teaching response "+role);
    }
    Object tutor=Enum.valueOf((Class)roleClass,"TUTOR");String prompt=(String)instruction.invoke(tutor);
    List<String> history=new ArrayList<>();
    for(String user:new String[]{"我不会俄语","Я студент и я учиться русский язык.","先别教俄语了，陪我聊聊天气", "那明天呢？"}) {
      String reply=LocalLanguageModel.chat(getTargetContext(),prompt,history,user);
      android.util.Log.i("SlovoChecks","MULTI USER "+user+" REPLY "+reply);
      require(reply.matches("(?s).*[А-Яа-яЁё]{2,}.*"),"Russian maintained in multi-turn");
      history.add(user);history.add(reply);
    }
    LocalLanguageModel.stop();
  }

  /** Run on a versionCode 10 QA build after copying the published APK into its cache. */
  private void installer() throws Exception {
    android.content.Context context=getTargetContext();
    java.io.File file=UpdateFile.file(context);
    java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
    try(java.io.InputStream in=new java.io.FileInputStream(file)) {
      byte[] buffer=new byte[65536];for(int n;(n=in.read(buffer))!=-1;)digest.update(buffer,0,n);
    }
    StringBuilder sha=new StringBuilder();
    for(byte b:digest.digest())sha.append(String.format(Locale.ROOT,"%02x",b&255));
    require(sha.toString().equals("4492bbc7ad53bdc78158c24f32161b1550377b798dd70b45d65cf6e6b0affeb0"),"published complete APK checksum");
    AppUpdates.verify(context,file,11);require(true,"published APK package, version and installed certificate");
    require(context.getPackageManager().canRequestPackageInstalls(),"installer permission granted in Android settings");
    WordActivity owner=(WordActivity)startActivitySync(new android.content.Intent(context,WordActivity.class)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
    java.lang.reflect.Field field=WordActivity.class.getDeclaredField("updates");field.setAccessible(true);
    AppUpdates updates=(AppUpdates)field.get(owner);
    java.lang.reflect.Field release=AppUpdates.class.getDeclaredField("release");release.setAccessible(true);
    release.set(updates,new JSONObject().put("versionCode",11));
    Method install=AppUpdates.class.getDeclaredMethod("install");install.setAccessible(true);
    runOnMainSync(()->{try {install.invoke(updates);}catch(Exception e){throw new RuntimeException(e);}});
    require(true,"app-owned content URI passed to the Android installer");
    // Keep the test's launch task alive while the tester confirms installation.
    // Replacing the target package will end instrumentation, as expected.
    Thread.sleep(120000);
  }
}
