package studio.tingye.reader;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.*;
import java.io.*;
import java.util.zip.GZIPInputStream;
import org.json.*;

/** Full licensed dictionary data, read on the I/O worker rather than the UI thread. */
final class DictionaryDetails {
  private final WordActivity a;
  private SQLiteDatabase db;
  DictionaryDetails(WordActivity activity) { a=activity; }

  private void prepare() throws IOException {
    if(db!=null)return;
    File file=new File(a.getFilesDir(),"dictionary-details-v3.sqlite");
    if(!file.isFile()) {
      File part=new File(file.getPath()+".part");
      try(InputStream input=new GZIPInputStream(a.getAssets().open("dictionary-details.bin"));
          OutputStream output=new FileOutputStream(part)) {
        byte[] buffer=new byte[65536];
        for(int n;(n=input.read(buffer))!=-1;)output.write(buffer,0,n);
      }
      if(!part.renameTo(file))throw new IOException("无法准备详细词典");
      // The previous file was also an unpacked, read-only asset. Learner data lives in StudyStore.
      File previous=new File(a.getFilesDir(),"dictionary-details-v2.sqlite");
      if(previous.isFile() && !previous.delete())android.util.Log.i("Slovo","Older dictionary cache retained");
    }
    db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY);
  }

  JSONObject entry(String key) throws Exception {
    prepare();
    try(Cursor c=db.rawQuery("SELECT body FROM entries WHERE k=?",new String[]{Lexicon.key(key)})) {
      return c.moveToFirst()?new JSONObject(c.getString(0)):null;
    }
  }

  synchronized JSONObject resolve(String key) throws Exception {
    JSONObject exact=entry(key);
    if(exact!=null && exact.has("lemma")) {
      JSONObject base=entry(exact.optString("lemma"));
      if(base!=null) return new JSONObject().put("entry",base).put("form",exact.optString("stress",key))
          .put("formLabel",exact.optString("formLabel")).put("ipa",exact.optString("ipa"));
    }
    if(exact==null || exact.optJSONArray("forms")==null || exact.optJSONArray("forms").length()==0) {
      try(Cursor c=db.rawQuery("SELECT k,label FROM forms WHERE f=? ORDER BY k LIMIT 4",new String[]{Lexicon.key(key)})) {
        while(c.moveToNext()) {
          JSONObject base=entry(c.getString(0));
          if(base!=null && base.optJSONArray("forms")!=null && base.optJSONArray("forms").length()>0)
            return new JSONObject().put("entry",base).put("form",exact==null?key:exact.optString("stress",key))
                .put("formLabel",c.getString(1)).put("ipa",exact==null?"":exact.optString("ipa"));
        }
      }
    }
    return exact==null?null:new JSONObject().put("entry",exact);
  }

  void render(Lexicon.Word word) {
    LinearLayout main=a.box(true);
    a.add(a.body,main,-2);
    TextView loading=a.txt("正在打开详细词条…",14,PaperActivity.muted,false);
    a.add(main,loading,-2);
    LinearLayout side=a.secondary();
    LinearLayout extra=side==a.body?main:a.box(true);
    if(extra!=main)a.add(side,extra,-2);
    a.io.execute(()->{
      JSONObject value=null; String failure="";
      try { value=resolve(word.ru); }
      catch(Exception error) { failure="详细词条没有打开，点此重试"; android.util.Log.w("Slovo","Dictionary details",error); }
      String base=word.k;
      if(value!=null&&value.optJSONObject("entry")!=null)base=Lexicon.key(value.optJSONObject("entry").optString("word",word.ru));
      JSONArray zh=a.lex.reference.entry(base);
      if(zh.length()>=7)try{
        if(value==null)value=new JSONObject().put("entry",new JSONObject().put("word",word.ru));
        JSONObject row=value.getJSONObject("entry");
        String[] fields={"stress","ipa","pos","senses","partner","aspect","gender"};
        for(int index=0;index<fields.length;index++){
          String key=fields[index];
          if(key.equals("senses")){
            JSONArray more=zh.optJSONArray(index),old=row.optJSONArray("senses");
            if(old==null){row.put(key,more);continue;}
            if(more!=null)for(int m=0;m<more.length()&&old.length()<8;m++){
              String gloss=more.optString(m);
              boolean known=false;
              for(int n=0;n<old.length();n++)if(old.optString(n).contains(gloss)){known=true;break;}
              if(!known)old.put(gloss);
            }
          }else if(row.optString(key).isEmpty()&&!zh.optString(index).isEmpty())row.put(key,zh.optString(index));
        }
      }catch(JSONException problem){android.util.Log.w("Slovo","Entry notes",problem);}
      JSONArray extraForms=a.lex.reference.rows("G"+base);
      java.util.List<RuIndex.Pair> pairs=a.lex.reference.examples(base,7);
      if(value==null&&(extraForms.length()>0||!pairs.isEmpty()))try{
        value=new JSONObject().put("entry",new JSONObject().put("word",word.ru));
      }catch(JSONException ignored){}
      JSONObject result=value; String problem=failure;
      a.ui.post(()->{
        if(a.isDestroyed() || !main.isAttachedToWindow())return;
        main.removeAllViews();
        if(!problem.isEmpty()) {
          a.add(main,a.action(problem,0,false,()->a.show("detail")),-2);return;
        }
        if(result==null) {
          a.add(main,a.txt("这条词暂时只有简明释义。可以查看在线词典。",14,PaperActivity.muted,false),-2);
          online(main,word.ru);return;
        }
        draw(main,extra,result,word,extraForms,pairs);
        a.finishTheme("detail");
      });
    });
  }

  private void title(LinearLayout target,String text) {
    a.gap(target,12); a.add(target,a.txt(text,15,PaperActivity.blue,true),-2); a.gap(target,6);
  }
  private void text(LinearLayout target,String value,int size) {
    if(value.isEmpty())return;
    TextView label=a.txt(value,size,PaperActivity.ink,false);
    label.setLineSpacing(a.dp(4),1f); a.selectableWords(label,"detail"); a.add(target,label,-2);
  }
  private void draw(LinearLayout main,LinearLayout extra,JSONObject result,Lexicon.Word original,JSONArray extraForms,java.util.List<RuIndex.Pair> samples) {
    JSONObject e=result.optJSONObject("entry");
    String lemma=e.optString("word",original.ru), stress=e.optString("stress",lemma);
    JSONObject card=a.lex.reviewEvidence.optJSONObject(original.k);
    boolean needsIpa=card==null || card.optString("ipa").isEmpty();
    if(result.has("form")) {
      title(main,"词形来源");
      text(main,result.optString("form")+" ← "+stress,21);
      text(main,result.optString("formLabel"),15);
      if(needsIpa && !result.optString("ipa").isEmpty())text(main,result.optString("ipa"),16);
      a.gap(main,8);
      if(!Lexicon.key(lemma).equals(original.k)) a.add(main,a.action("查看原形 · "+stress,R.drawable.s_arrow,true,()->lookup(lemma)),-2);
      a.add(main,a.action("听原形 · "+stress,R.drawable.s_audio,false,()->a.voice.play(lemma)),-2);
    } else {
      String ipa=needsIpa?e.optString("ipa"):"";
      String head=!stress.equals(original.ru)&&stress.contains("́")?stress:"";
      if(!head.isEmpty()||!ipa.isEmpty())text(main,(head+(ipa.isEmpty()?"":"    IPA  "+ipa)).trim(),16);
    }
    String grammar=String.join("  ·  ",new String[]{e.optString("pos"),e.optString("aspect"),e.optString("gender"),e.optString("animate")})
        .replaceAll("^(  ·  )+|(  ·  )+$","").replaceAll("(  ·  ){2,}","  ·  ");
    text(main,grammar,15);
    String partner=e.optString("partner");
    if(!partner.isEmpty()) {
      a.gap(main,7);
      a.add(main,a.action("体的对应词 · "+partner,0,false,()->lookup(partner)),-2);
    }
    JSONArray senses=e.optJSONArray("senses");
    if(senses!=null && senses.length()>0) {
      title(main,"详细释义");
      for(int i=0;i<senses.length();i++) {
        text(main,(senses.length()>1?(i+1)+". ":"")+senses.optString(i),17);a.gap(main,10);
      }
    }
    String english=e.optString("english");
    if(!english.isEmpty()) { title(main,"英释参考"); text(main,english,15); }
    JSONArray government=e.optJSONArray("government");
    if(government!=null) {
      title(main,"常用接格");
      for(int i=0;i<government.length();i++) {
        JSONArray line=government.optJSONArray(i);if(line==null)continue;
        text(main,line.optString(0),16);
        example(main,line.optString(1),line.optString(2));
      }
    }
    for(String[] pair:new String[][]{{"collocations","常用搭配"},{"synonyms","近义词"},{"antonyms","反义词"},{"related","相关词"},{"derived","派生词"}}) {
      JSONArray words=e.optJSONArray(pair[0]);if(words==null || words.length()==0)continue;
      title(main,pair[1]);
      for(int i=0;i<words.length();i++) {
        Object item=words.opt(i);
        if(item instanceof JSONArray) { JSONArray row=(JSONArray)item;example(main,row.optString(0),row.optString(1)); }
        else text(main,String.valueOf(item),16);
      }
    }
    if(!e.optString("notes").isEmpty()) { title(main,"用法提醒"); text(main,e.optString("notes"),16); }
    JSONArray forms=e.optJSONArray("forms");
    boolean extended=(forms==null||forms.length()==0)&&extraForms.length()>0;
    if(extended)forms=extraForms;
    if(forms!=null && forms.length()>0) {
      title(extra,"词形变化 · "+stress);

      a.gap(extra,9);
      if(!drawNounForms(extra,forms)) {
        LinearLayout table=a.box(true);a.add(extra,table,-2);
        drawOtherForms(table,forms,false);
      }

    }
    JSONArray examples=e.optJSONArray("examples");
    if(examples!=null && examples.length()>0) {
      title(extra,"双语例句");
      for(int i=0;i<examples.length();i++) {
        JSONArray line=examples.optJSONArray(i);if(line==null)continue;
        example(extra,line.optString(0),line.optString(1));
      }
    }
    java.util.HashSet<String> seen=new java.util.HashSet<>();
    if(examples!=null)for(int i=0;i<examples.length();i++)if(examples.optJSONArray(i)!=null)
      seen.add(RuIndex.clean(examples.optJSONArray(i).optString(0)));
    java.util.List<RuIndex.Pair> more=new java.util.ArrayList<>();
    for(RuIndex.Pair p:samples)if(seen.add(RuIndex.clean(p.ru)))more.add(p);
    a.referencePanel.samples(extra,more,"detail",lemma);
    online(extra,lemma);
    a.gap(extra,14);
    text(extra,"释义 · 中文维基词典 / Kaikki，CC BY-SA 4.0\n变化表 · "+(extended?"OpenCorpora，CC BY-SA 3.0":"OpenRussian，CC BY-SA 4.0")+"\n例句 · Tatoeba，CC BY 2.0 FR，及词汐编写。",12);
  }

  private static final String[] CASES={"主格","属格","与格","宾格","工具格","前置格"};
  private boolean drawNounForms(LinearLayout host,JSONArray forms) {
    String[][] values=new String[6][2];
    for(int i=0;i<forms.length();i++){
      JSONArray pair=forms.optJSONArray(i);
      if(pair==null)return false;
      String[] label=pair.optString(0).split(" · ",2);
      if(label.length!=2)return false;
      int number="单数".equals(label[0])?0:"复数".equals(label[0])?1:-1;
      int index=java.util.Arrays.asList(CASES).indexOf(label[1]);
      if(number<0||index<0||values[index][number]!=null)return false;
      values[index][number]=pair.optString(1);
    }
    String[] numbers={"一","二","三","四","五","六"};
    text(host,"点词听读音，长按查词",12);
    a.gap(host,5);
    LinearLayout table=a.box(true,10);
    table.setBackground(a.surface(PaperActivity.panel,2,PaperActivity.line));
    for(int i=-1;i<6;i++){
      if(i>=0 && values[i][0]==null && values[i][1]==null)continue;
      LinearLayout row=a.box(false);
      row.setGravity(Gravity.CENTER_VERTICAL);
      if(i<0)row.setBackgroundColor(0xffeceef0);
      else if(i%2==1)row.setBackgroundColor(0xfff4f5f6);
      TextView tag=a.txt(i<0?"格":(i+1)+"  "+CASES[i],12,PaperActivity.blue,true);
      if(i>=0)tag.setContentDescription(numbers[i]+"格 · "+CASES[i]);
      a.pad(tag,9,4,2,4);
      row.addView(tag,new LinearLayout.LayoutParams(0,-2,.75f));
      for(int n=0;n<2;n++){
        String value=i<0?(n==0?"单数":"复数"):values[i][n];
        TextView cell=i<0?a.txt(value,12,PaperActivity.muted,true):
            a.serif(value==null?"—":value,16,PaperActivity.ink);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        a.pad(cell,4,3,4,3);
        cell.setMinimumHeight(a.dp(i<0?32:36));
        if(i>=0 && value!=null){
          a.selectableWords(cell,"detail");
          cell.setContentDescription("朗读 "+value);
          a.touchAction(cell,()->a.voice.playExtracted(value));
          cell.setBackground(TideControls.button(a,false,true));
        }
        row.addView(cell,new LinearLayout.LayoutParams(0,-2,1f));
      }
      a.add(table,row,-2);
    }
    a.add(host,table,-2);
    return true;
  }

  private void drawOtherForms(LinearLayout table,JSONArray forms,boolean expanded){
    table.removeAllViews();
    int shown=expanded?forms.length():Math.min(6,forms.length());
    for(int i=0;i<shown;i++){
      JSONArray pair=forms.optJSONArray(i);if(pair==null)continue;
      LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);a.pad(row,8,2,4,2);
      if(i%2==0)row.setBackground(a.surface(PaperActivity.line,2,0));
      row.addView(a.txt(pair.optString(0),14,PaperActivity.muted,false),new LinearLayout.LayoutParams(0,-2,.72f));
      String value=pair.optString(1);TextView form=a.txt(value,17,PaperActivity.ink,false);
      a.selectableWords(form,"detail");a.wide(row,form);
      row.addView(a.iconButton(R.drawable.s_audio,"朗读 "+value,()->a.voice.playExtracted(value)),a.dp(36),a.dp(36));
      a.add(table,row,-2);
    }
    if(forms.length()>6){
      a.gap(table,6);
      a.add(table,a.action(expanded?"收起词形":"查看其余 "+(forms.length()-6)+" 个词形",0,false,
          ()->drawOtherForms(table,forms,!expanded)),-2);
    }
  }

  private void example(LinearLayout target,String ru,String zh) {
    a.referencePanel.sample(target,ru,zh,"词典例句","detail",a.shown==null?"":a.shown.k);
  }
  private void online(LinearLayout target,String lemma) {
    title(target,"继续学习");
    a.add(target,a.action("问俄语老师",R.drawable.s_orb,false,()->a.openTutor(lemma)),-2);
    a.gap(target,10);
    if (!BuildConfig.OPPO_OFFLINE) a.add(target,a.action("维基词典 · 查看完整词条",0,false,()->browse("https://ru.wiktionary.org/wiki/"+Uri.encode(lemma))),-2);
    a.gap(target,7);
    if (!BuildConfig.OPPO_OFFLINE) a.add(target,a.action("OpenRussian · 更多用法",0,false,()->browse("https://en.openrussian.org/ru/"+Uri.encode(lemma))),-2);
  }
  private void browse(String url) {
    try { a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
    catch(android.content.ActivityNotFoundException missing) { a.tip("当前设备没有浏览器"); }
  }
  private void lookup(String term) {
    String clean=term.split("[,; ]")[0].trim();
    a.io.execute(()->{
      try {
        java.util.List<Lexicon.Word> matches=a.lex.search(clean,true);
        Lexicon.Word word=matches.isEmpty()?new Lexicon.Word(Lexicon.key(clean),clean,"","俄语词条"):matches.get(0);
        a.ui.post(()->{ if(!a.isDestroyed())a.open(word,"detail"); });
      } catch(IOException problem) { a.ui.post(()->a.tip("这次没有查到")); }
    });
  }
  void close() { if(db!=null) { db.close();db=null; } }
}
