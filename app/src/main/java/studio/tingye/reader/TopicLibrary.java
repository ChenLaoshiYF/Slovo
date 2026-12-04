package studio.tingye.reader;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Offline vocabulary index, opened on the same I/O worker as dictionary search. */
final class TopicLibrary {
  private static final int PAGE = 16;
  private static final String[] ZONES = {"all","daily","exam","pro","local","grammar"};
  private static final String[] TITLES = {"大词典","日常区","考试专区","专业区","地方俚语区","语法句型"};
  private static final String[] DESCRIPTIONS = {"按字母或俄文前缀查找","餐桌、车站和家里","A1 至 C2 分级词表","从政治、建筑到化工","各地的生活用语","带着例句练用法"};
  private final WordActivity a;
  private SQLiteDatabase db;
  private String zone="", group="", groupName="", filter="";
  private int page, index, generation;
  private boolean practice, revealed;

  TopicLibrary(WordActivity a) { this.a=a; }

  private synchronized SQLiteDatabase database() throws IOException {
    if (db!=null) return db;
    File file=new File(a.getFilesDir(),"topic-library-012r2.sqlite");
    if (!file.isFile()) {
      File temp=File.createTempFile("topic-library-", ".part", a.getFilesDir());
      try {
        try (InputStream in=new GZIPInputStream(a.getAssets().open("topic-library.bin"),65536);
             OutputStream out=new BufferedOutputStream(new FileOutputStream(temp))) {
          byte[] buf=new byte[65536];
          for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
        }
        if(!temp.renameTo(file) && !file.isFile())throw new IOException("词库没有展开，请检查剩余空间");
      } finally { if(temp.exists())temp.delete(); }
    }
    db=SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
    return db;
  }

  synchronized boolean isPrepared(){return db!=null;}
  synchronized void close(){ if(db!=null){db.close();db=null;} }

  void save(Bundle b) {
    b.putString("topic.zone",zone); b.putString("topic.group",group); b.putString("topic.name",groupName);
    b.putString("topic.filter",filter); b.putInt("topic.page",page); b.putInt("topic.index",index);
    b.putBoolean("topic.practice",practice); b.putBoolean("topic.revealed",revealed);
  }
  void restore(Bundle b) {
    zone=b.getString("topic.zone",""); group=b.getString("topic.group",""); groupName=b.getString("topic.name","");
    filter=b.getString("topic.filter",""); page=b.getInt("topic.page"); index=b.getInt("topic.index");
    practice=b.getBoolean("topic.practice"); revealed=b.getBoolean("topic.revealed");
  }
  private int zoneIndex(){ return Math.max(0,Arrays.asList(ZONES).indexOf(zone)); }
  String title(){ return practice?"分组练习":group.isEmpty()?TITLES[zoneIndex()]:groupName; }
  private void openZone(int i){
    zone=ZONES[i]; group=""; groupName=""; filter=""; page=0; practice=false; revealed=false;
    a.show("library");
  }

  void shelf(LinearLayout parent) {
    a.gap(parent,16);
    LinearLayout heading=a.box(true);
    heading.setTag("topic-shelf");
    a.add(parent,heading,-2);
    a.section(heading,"分类词库","勾选常用分类");
    CheckBox filter=new CheckBox(a);
    filter.setText("只看已勾选");
    filter.setTextColor(PaperActivity.ink);
    filter.setMinHeight(a.dp(48));
    filter.setChecked(a.getPreferences(0).getBoolean("topic.onlySelected",false));
    a.add(parent,filter,-2);
    LinearLayout covers=a.box(true);
    a.add(parent,covers,-2);
    drawCovers(covers,filter.isChecked());
    filter.setOnCheckedChangeListener((v,checked)->{
      a.getPreferences(0).edit().putBoolean("topic.onlySelected",checked).apply();
      drawCovers(covers,checked);
    });
  }

  private void drawCovers(LinearLayout host,boolean onlySelected) {
    host.removeAllViews();
    int columns=a.getResources().getConfiguration().screenWidthDp>=420?3:2;
    LinearLayout line=null;
    int shown=0;
    for(int i=0;i<ZONES.length;i++) {
      final int zoneIndex=i;
      String pref="topic.selected."+ZONES[i];
      boolean selected=a.getPreferences(0).getBoolean(pref,false);
      if(onlySelected&&!selected)continue;
      if(shown%columns==0){
        line=a.box(false);
        line.setWeightSum(columns);
        a.add(host,line,-2);
        a.gap(host,8);
      } else a.gap(line,8);
      LinearLayout tile=a.box(true,12);
      tile.setBackground(a.surface(0xfff7f6ee,12,0xffb7cabc));
      int imageId=a.getResources().getIdentifier("topic_"+ZONES[i],"drawable",a.getPackageName());
      ImageView photo=new ImageView(a);
      photo.setImageResource(imageId==0?R.drawable.desk_baikal:imageId);
      photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
      a.add(tile,photo,122);
      TextView name=a.txt(TITLES[i],15,PaperActivity.ink,true);
      name.setGravity(Gravity.CENTER_VERTICAL);
      a.pad(name,8,2,2,2);
      a.click(name,0x00ffffff,7,0,()->openZone(zoneIndex));
      a.touchAction(photo,()->openZone(zoneIndex));
      LinearLayout caption=a.box(false);
      caption.setGravity(Gravity.CENTER_VERTICAL);
      a.wide(caption,name);
      CheckBox toggle=new CheckBox(a);
      toggle.setContentDescription("勾选"+TITLES[i]);
      toggle.setChecked(selected);
      toggle.setGravity(Gravity.CENTER);
      caption.addView(toggle,a.dp(48),a.dp(48));
      toggle.setOnCheckedChangeListener((v,checked)->{
        a.getPreferences(0).edit().putBoolean(pref,checked).apply();
        if(onlySelected)drawCovers(host,true);
      });
      a.add(tile,caption,48);
      line.addView(tile,new LinearLayout.LayoutParams(0,-2,1));
      shown++;
    }
    if(shown==0)note(host,"还没有勾选的分类。取消筛选后可以选择。");
  }

  void back(){
    if(practice){practice=false;revealed=false;}
    else if(!group.isEmpty()){group="";filter="";page=0;}
    else {
      a.show("shelf");
      View anchor=a.shell.findViewWithTag("topic-shelf");
      if(anchor!=null)anchor.post(()->anchor.requestRectangleOnScreen(
          new android.graphics.Rect(0,0,anchor.getWidth(),anchor.getHeight()),true));
      return;
    }
    a.show("library");
  }

  private interface Job<T>{ T run() throws Exception; }
  private <T> void read(Job<T> job,java.util.function.Consumer<T> done){
    int ticket=++generation;
    TextView loading=a.txt("正在打开离线词库…",14,PaperActivity.muted,false);
    a.add(a.body,loading,-2);
    a.io.execute(()->{
      try {
        T result=job.run();
        a.ui.post(()->{if(active(ticket)){a.body.removeView(loading);done.accept(result);}});
      } catch(Exception error){
        a.ui.post(()->{if(active(ticket)){a.body.removeView(loading);a.fail(error);}});
      }
    });
  }
  private boolean active(int id){return !a.isDestroyed() && a.screen.equals("library") && id==generation;}
  private void note(LinearLayout parent,String message){
    TextView v=a.txt(message,14,PaperActivity.muted,false);
    a.pad(v,1,7,1,9);a.add(parent,v,-2);
  }

  void render() {
    if(group.isEmpty()) {
      String current=zone;
      String note=DESCRIPTIONS[zoneIndex()];
      if(current.equals("exam"))note="按 OpenRussian 标注的等级分组。每组只列本级收录词，适合分级补词。备考 ТРКИ 时请同时参考考试大纲。";
      if(current.equals("local"))note="有些说法跨地区使用。点进词条可以看它在当地的意思。";
      if(current.equals("all"))note="俄语版维基词典的原始拼写单独保留。全库按查词拼写归并，中文、俄文与英文释义分别显示。";
      if(current.equals("pro"))note="同一个词可以跨专业。分组内优先给出本学科的义项。";
      note(a.body,note);
      if(current.equals("exam"))a.row(a.body,"中高考与俄语专八专项","查看书架上的按主题补充练习",R.drawable.s_shelf,a::openExamShelf);
      LinearLayout list=a.secondary();
      read(()->{
        List<String[]> rows=new ArrayList<>();
        try(Cursor c=database().rawQuery("select id,title,n from groups where zone=? order by ord",new String[]{current})){
          while(c.moveToNext())rows.add(new String[]{c.getString(0),c.getString(1),c.getString(2)});
        } return rows;
      },rows->{for(String[] r:rows)a.row(list,r[1],r[2]+(current.equals("grammar")?" 个句型":" 条"),R.drawable.s_arrow,()->{
          group=r[0];groupName=r[1];filter="";page=0;practice=false;a.show("library");
        });});
      return;
    }
    String id=group, prefix=filter;
    if(practice) {
      int position=index;
      read(()->query(id,prefix,position,1),result->exercise(result));
      return;
    }
    EditText field=new EditText(a);
    field.setSingleLine(true);field.setHint(zone.equals("grammar")?"输入例句的俄文开头":"输入俄文开头");
    field.setText(filter);field.setSelectAllOnFocus(true);field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    Runnable apply=()->{filter=Lexicon.key(field.getText().toString());page=0;a.show("library");};
    LinearLayout bar=a.box(false);a.wide(bar,field);
    bar.addView(a.iconButton(R.drawable.s_search,"在本组查找",apply),a.dp(48),a.dp(48));
    field.setOnEditorActionListener((v,action,event)->{if(action!=EditorInfo.IME_ACTION_SEARCH)return false;apply.run();return true;});
    a.add(a.body,bar,54);
    LinearLayout list=a.secondary();
    final int current=page;
    read(()->query(id,prefix,current*PAGE,PAGE),result->{
      if(result.total==0){note(list,"没有匹配的词");return;}
      String count=result.total+(zone.equals("grammar")?" 个句型":" 条");
      a.add(a.body,a.action(prefix.isEmpty()?"练习这一组":"练习搜索结果",R.drawable.s_book,true,()->{
        index=filter.isEmpty()?a.getSharedPreferences("topic-practice",0).getInt(group,0):0;
        practice=true;revealed=false;a.show("library");
      }),52);
      a.section(list,count,"第 "+(current+1)+" / "+((result.total+PAGE-1)/PAGE)+" 页");
      for(Lexicon.Word w:result.rows)a.row(list,w.ru,brief(w.zh),R.drawable.s_arrow,()->a.open(w,"library"));
      LinearLayout pages=a.box(false);
      if(current>0)a.wide(pages,a.action("上一页",R.drawable.s_back,false,()->{page--;a.show("library");}));
      if((current+1)*PAGE<result.total)a.wide(pages,a.action("下一页",R.drawable.s_arrow,false,()->{page++;a.show("library");}));
      a.add(list,pages,52);
    });
  }

  static final class Result{
    final List<Lexicon.Word> rows=new ArrayList<>();
    int total;
  }
  private Result query(String id,String prefix,int start,int limit) throws IOException {
    boolean edition=id.equals("ruedition");
    boolean all=id.equals("all") || id.equals("head") || id.equals("form") || id.startsWith("pos_");
    List<String> args=new ArrayList<>();
    String source=edition?"ru_index r join words w on w.k=r.k where 1=1":all?"words w where 1=1":"members m join words w on w.k=m.k where m.g=?";
    if(!all && !edition)args.add(id);
    if(id.startsWith("pos_")){source+=" and w.part=?";args.add(id);}
    if(id.equals("head"))source+=" and w.form=0";
    if(id.equals("form"))source+=" and w.form=1";
    if(!prefix.isEmpty()){source+=" and w.k>=? and w.k<?";args.add(prefix);args.add(prefix+"\uffff");}
    String[] bindings=args.toArray(new String[0]);
    Result r=new Result();
    String countSql=prefix.isEmpty()?"select n from groups where id=?":edition?"select count(*) from ru_index where k>=? and k<?":"select count(*) from "+source;
    String[] countArgs=prefix.isEmpty()?new String[]{id}:bindings;
    try(Cursor c=database().rawQuery(countSql,countArgs)){if(c.moveToFirst())r.total=c.getInt(0);}
    String meaning=edition?"case when r.gloss='' then w.gloss else '俄释 · '||r.gloss end":all?"w.gloss":"case when m.gloss='' then w.gloss when substr(m.gloss,1,2) in ('英释','俄释') and substr(w.gloss,1,2) not in ('英释','俄释') then w.gloss||char(10)||m.gloss else m.gloss end";
    String sql="select w.k,"+(edition?"r.ru":"w.ru")+","+meaning+",w.pos from "+source+(edition?" order by r.k,r.ru":all?" order by w.k":" order by m.rank,m.k")+" limit "+limit+" offset "+start;
    try(Cursor c=database().rawQuery(sql,bindings)){
      while(c.moveToNext())r.rows.add(new Lexicon.Word(c.getString(0),c.getString(1),c.getString(2),c.getString(3)));
    }return r;
  }

  void extendExact(String raw,List<Lexicon.Word> found) throws IOException {
    String k=Lexicon.key(raw);
    if(!k.matches("[а-я].{0,99}") || found.stream().anyMatch(w->w.k.equals(k)))return;
    try(Cursor c=database().rawQuery("select k,ru,gloss,pos from words where k=?",new String[]{k})){
      if(c.moveToFirst())found.add(0,new Lexicon.Word(c.getString(0),c.getString(1),c.getString(2),c.getString(3)));
    }
  }
  void extendSearch(String raw,List<Lexicon.Word> found) throws IOException {
    String prefix=Lexicon.key(raw);
    if(!prefix.matches("[а-я].{0,99}"))return;
    Set<String> seen=new HashSet<>();
    for(Lexicon.Word w:found)seen.add(w.k);
    try(Cursor c=database().rawQuery("select k,ru,gloss,pos from words where k>=? and k<? order by k limit 36",new String[]{prefix,prefix+"\uffff"})){
      while(c.moveToNext()){
        String k=c.getString(0);
        if(!seen.add(k))continue;
        Lexicon.Word w=new Lexicon.Word(k,c.getString(1),c.getString(2),c.getString(3));
        if(k.equals(prefix))found.add(0,w);else if(found.size()<36)found.add(w);
      }
    }
  }

  void dictionaryNote(Lexicon.Word word,LinearLayout host) {
    if(word.zh.startsWith("俄释 · ") && a.detailFrom.equals("library"))return;
    LinearLayout block=a.box(true);a.add(host,block,-2);
    a.io.execute(()->{
      try {
        String original="";
        try(Cursor c=database().rawQuery("select gloss from ru_index where k=? and gloss!='' order by (ru=?) desc,ru limit 1",new String[]{word.k,word.ru})){
          if(c.moveToFirst())original=c.getString(0);
        }
        final String gloss=original;
        a.ui.post(()->{if(!a.isDestroyed() && block.isAttachedToWindow() && !gloss.isEmpty()){
          a.section(block,"俄语释义","俄语维基词典");
          TextView definition=a.txt(gloss,16,PaperActivity.ink,false);a.selectableWords(definition,"detail");a.add(block,definition,-2);
        }});
      } catch(IOException e){android.util.Log.w("Slovo","Russian entry",e);}
    });
  }
  private static String brief(String text){return text.length()>100?text.substring(0,99)+"…":text;}
  private void exercise(Result result) {
    if(result.total==0){practice=false; a.show("library");return;}
    if(result.rows.isEmpty()){index=0;a.show("library");return;}
    Lexicon.Word w=result.rows.get(0);
    a.section(a.body,groupName,(index+1)+" / "+result.total);a.gap(a.body,20);
    TextView russian=a.serif(w.ru,30,PaperActivity.ink);
    a.add(a.body,russian,-2);a.gap(a.body,16);
    a.add(a.body,a.action("听俄语",R.drawable.s_audio,false,()->a.voice.play(w.ru)),50);
    LinearLayout controls=a.secondary();
    if(!revealed){
      a.gap(controls,12);a.add(controls,a.action("看释义",0,true,()->{revealed=true;a.show("library");}),52);return;
    }
    a.gap(controls,16);a.add(controls,a.txt(w.zh,19,PaperActivity.ink,false),-2);a.gap(controls,16);
    a.add(controls,a.action("加入生词本",R.drawable.s_plus,false,()->{
      try{int n=a.data.addToBook("mine",Collections.singletonList(w));a.tip(n==0?"已经在生词本里":"已加入生词本");}
      catch(Exception e){a.fail(e);}
    }),52);
    a.gap(controls,7);boolean last=index+1==result.total;
    a.add(controls,a.action(last?"完成这组":"下一个",R.drawable.s_check,true,()->{
      index=last?0:index+1;if(filter.isEmpty())a.getSharedPreferences("topic-practice",0).edit().putInt(group,index).apply();
      if(last){practice=false;a.tip("这组练完了");}revealed=false;a.show("library");
    }),52);
  }
}
