package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import java.util.*;
import org.json.JSONObject;

/** Exercise the actual offline files, question builder and UI with a reversible practice round. */
final class PronunciationChecks {
  private final DeskChecks ui;
  PronunciationChecks(Instrumentation test){ui=new DeskChecks(test);}

  void run() throws Exception {
    WordActivity a=(WordActivity)ui.test.startActivitySync(new Intent(ui.test.getTargetContext(),WordActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    ui.a=a;
    for(int i=0;i<250 && a.data==null;i++)Thread.sleep(80);
    ui.check(a.data!=null,"lexicon ready");
    List<StudyLabEngine.Entry> entries=new ArrayList<>();
    for(Lexicon.Word word:a.lex.core.values()) {
      JSONObject evidence=a.lex.reviewEvidence.optJSONObject(word.k);
      String ipa=evidence==null || evidence.optBoolean("derived") ? "" : evidence.optString("ipa");
      JSONObject usage=a.lex.usage.optJSONObject(word.k);
      entries.add(new StudyLabEngine.Entry(word.k,word.ru,word.zh,word.pos,
          usage==null?word.ru:usage.optString("stress",word.ru),"","","",ipa));
    }
    StudyLabEngine engine=new StudyLabEngine(entries);
    StudyLabEngine.Mode ipa=StudyLabEngine.Mode.IPA, stress=StudyLabEngine.Mode.STRESS;
    ui.check(engine.pools.get(ipa).size()==PronunciationExercises.items.size(),"every IPA item has a dictionary reading");
    for(String id:engine.pools.get(ipa)) {
      StudyLabEngine.Question q=engine.question(ipa,id,18);
      String sound=q.answer.substring(1,q.answer.length()-1);
      ui.check(engine.words.get(id).ipa.contains(sound) && !q.material.contains("[")
          && q.reason.contains(engine.words.get(id).ipa) && new HashSet<>(q.choices).size()==3,"IPA "+id);
      try(AssetFileDescriptor fd=a.getAssets().openFd("voices/"+Lexicon.key(q.audio)+".mp3")){
        ui.check(fd.getLength()>128,"packaged audio "+id);
      }
    }
    Random seeds=new Random(73627);Set<Integer> positions=new HashSet<>();
    for(int i=0;i<40;i++) {
      StudyLabEngine.Question q=engine.question(stress,"рука",seeds.nextLong());
      positions.add(q.choices.indexOf(q.answer));
      ui.check(q.audio.equals("рука") && q.accepts("рука́") && !q.accepts("ру́ка")
          && !q.material.contains("́") && q.reason.contains("第 2 个音节"),"stress answer and prompt");
    }
    ui.check(positions.equals(new HashSet<>(Arrays.asList(0,1))),"two-syllable stress has no fixed answer position");
    SharedPreferences prefs=a.getSharedPreferences("slovo.study.lab.1",0);
    Map<String,?> original=prefs.getAll();
    try {
      prefs.edit().remove("round").commit();
      ui.main(()->{
        a.openLab("home");
        ui.click("听与写");
        ui.click("发音入门");
        ui.click("分清两种嘘声，听例词");
        ui.click("对照听 щётка"); ui.click("听慢速"); a.voice.stop();
        ui.click("听音选音标");
        ui.check(ui.find(a.body,"听原速")!=null && ui.find(a.body,"听慢速")!=null,"two replay speeds");
        StudyLab.Round round=StudyLab.Round.restore(prefs.getString("round",""),engine);
        StudyLab.Ref ref=round.current();
        StudyLabEngine.Question question=engine.question(ref.mode,ref.id,ref.seed(round.seed));
        String wrong=question.choices.get(question.choices.get(0).equals(question.answer)?1:0);
        ui.click(wrong);
        ui.check(ui.find(a.body,"再看一眼")!=null && ui.find(a.body,question.reason)!=null,"phonetic feedback");
        ui.check(prefs.getBoolean("fix/"+ref.key(),false),"mistake queued");
        ui.click("下一题");
        String pending=prefs.getString("round","");
        a.onBackPressed();
        ui.check(prefs.getString("round","").equals(pending),"guide preserves unfinished rounds");
        ui.click("听音选音标");
        ui.check(ui.find(a.body,"2 / 3")!=null,"same round resumes at second question");
        a.voice.stop();
      });
    } finally {
      ui.main(a::finish);
      SharedPreferences.Editor reset=prefs.edit();
      for(String key:prefs.getAll().keySet())if(!original.containsKey(key))reset.remove(key);
      for(Map.Entry<String,?> item:original.entrySet()) {
        String key=item.getKey();Object value=item.getValue();
        if(value instanceof Boolean)reset.putBoolean(key,(Boolean)value);
        else if(value instanceof Integer)reset.putInt(key,(Integer)value);
        else if(value instanceof Long)reset.putLong(key,(Long)value);
        else if(value instanceof String)reset.putString(key,(String)value);
      }
      reset.commit();
    }
  }
}
