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
  private final ProfessionCatalog professions;
  private SQLiteDatabase db;
  private String zone="", group="", groupName="", filter="";
  private int page, index, generation;
  private boolean practice, revealed, coreOnly;

  TopicLibrary(WordActivity a) {
    this.a = a;
    professions = new ProfessionCatalog(a);
  }

  private synchronized SQLiteDatabase database() throws IOException {
    if (db == null) db = openIndex(a, "topic-library.bin", "topic-library-012r2.sqlite");
    return db;
  }

  static SQLiteDatabase openIndex(WordActivity a, String asset, String name) throws IOException {
    File file=new File(a.getFilesDir(),name);
    if (!file.isFile()) {
      File temp=File.createTempFile("topic-library-", ".part", a.getFilesDir());
      try {
        try (InputStream in=new GZIPInputStream(a.getAssets().open(asset),65536);
             OutputStream out=new BufferedOutputStream(new FileOutputStream(temp))) {
          byte[] buf=new byte[65536];
          for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
        }
        if(!temp.renameTo(file) && !file.isFile())throw new IOException("词库没有展开，请检查剩余空间");
      } finally { if(temp.exists())temp.delete(); }
    }
    return SQLiteDatabase.openDatabase(file.getPath(),null,SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
  }

  synchronized boolean isPrepared(){return db!=null;}
  synchronized void close(){ if(db!=null){db.close();db=null;} professions.close(); }

  void save(Bundle b) {
    b.putBoolean("topic.desk",fromDesk);
    b.putString("topic.zone",zone); b.putString("topic.group",group); b.putString("topic.name",groupName);
    b.putString("topic.filter",filter); b.putInt("topic.page",page); b.putInt("topic.index",index);
    b.putBoolean("topic.practice",practice); b.putBoolean("topic.revealed",revealed);
    b.putBoolean("topic.coreOnly",coreOnly);
  }
  void restore(Bundle b) {
    fromDesk=b.getBoolean("topic.desk");
    zone=b.getString("topic.zone",""); group=b.getString("topic.group",""); groupName=b.getString("topic.name","");
    filter=b.getString("topic.filter",""); page=b.getInt("topic.page"); index=b.getInt("topic.index");
    practice=b.getBoolean("topic.practice"); revealed=b.getBoolean("topic.revealed");
    coreOnly=b.getBoolean("topic.coreOnly");
  }
  private int zoneIndex(){ return Math.max(0,Arrays.asList(ZONES).indexOf(zone)); }
  String title(){ return practice?"分组练习":group.isEmpty()?TITLES[zoneIndex()]:groupName; }
  private boolean fromDesk;
  void professionalDesk(){openZone(3);fromDesk=true;}
  private void openZone(int i){
    fromDesk=false;
    zone=ZONES[i]; group=""; groupName=""; filter=""; page=0; practice=false; revealed=false; coreOnly=false;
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
    filter.setMinHeight(a.dp(36));
    filter.setChecked(a.getPreferences(0).getBoolean("topic.onlySelected",false));
    a.add(parent,filter,-2);
    if(a.frosted)a.gap(parent,8);
    LinearLayout covers=a.box(true);
    a.add(parent,covers,-2);
    drawCovers(covers,filter.isChecked());
    filter.setOnCheckedChangeListener((v,checked)->{
      v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
      a.getPreferences(0).edit().putBoolean("topic.onlySelected",checked).apply();
      drawCovers(covers,checked);
    });
  }

  private void drawCovers(LinearLayout host,boolean onlySelected) {
    host.removeAllViews();
    int columns=2;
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
      tile.setBackground(a.surface(PaperActivity.panel,2,PaperActivity.line));
      if(a.frosted){
        ImageView landscape=new ImageView(a);
        int image=a.getResources().getIdentifier("topic_"+ZONES[i],"drawable",a.getPackageName());
        landscape.setImageResource(image!=0?image:R.drawable.land_lake);
        landscape.setScaleType(ImageView.ScaleType.CENTER_CROP);
        landscape.setOutlineProvider(new android.view.ViewOutlineProvider(){
          public void getOutline(View v,android.graphics.Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),a.dp(16));}
        });landscape.setClipToOutline(true);
        a.pad(tile,5,5,5,3);landscape.setContentDescription("打开"+TITLES[i]);
        landscape.setBackground(Atelier.paper(a,0,0,16));a.touchAction(landscape,()->openZone(zoneIndex));
        a.add(tile,landscape,a.docked()?115:84);
      }
      TextView name=a.txt(TITLES[i],15,PaperActivity.ink,true);
      name.setGravity(Gravity.CENTER_VERTICAL);
      a.pad(name,8,2,2,2);
      a.click(name,0,7,0,()->openZone(zoneIndex));
      name.setMinHeight(a.dp(36));
      LinearLayout caption=a.box(false);
      caption.setGravity(Gravity.CENTER_VERTICAL);
      a.wide(caption,name);
      CheckBox toggle=new CheckBox(a);
      toggle.setContentDescription("勾选"+TITLES[i]);
      toggle.setChecked(selected);
      toggle.setGravity(Gravity.CENTER);
      caption.addView(toggle,a.dp(a.frosted?48:36),a.dp(a.frosted?48:36));
      toggle.setOnCheckedChangeListener((v,checked)->{
        v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        a.getPreferences(0).edit().putBoolean(pref,checked).apply();
        if(onlySelected)drawCovers(host,true);
      });
      a.add(tile,caption,a.frosted?-2:36);
      line.addView(tile,new LinearLayout.LayoutParams(0,-2,1));
      shown++;
    }
    if(shown==0)note(host,"还没有勾选的分类。取消筛选后可以选择。");
  }

  void back(){
    if(practice){practice=false;revealed=false;}
    else if(!group.isEmpty()){group="";filter="";page=0;coreOnly=false;}
    else {
      if(fromDesk){fromDesk=false;a.show("desk");return;}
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
    LinearLayout loading=a.box(true);
    a.feedback.inline(loading,"loading","正在打开离线词库…",null,null);
    a.add(a.body,loading,-2);
    a.io.execute(()->{
      try {
        T result=job.run();
        a.ui.post(()->{if(active(ticket)){a.body.removeView(loading);done.accept(result);}});
      } catch(Exception error){
        a.ui.post(()->{if(active(ticket)){loading.removeAllViews();a.feedback.inline(loading,"error","词库未打开，请检查剩余空间。","重试",()->{a.body.removeView(loading);read(job,done);});}});
      }
    });
  }
  private boolean active(int id){return !a.isDestroyed() && a.screen.equals("library") && id==generation;}
  private void note(LinearLayout parent,String message){
    TextView v=a.txt(message,14,PaperActivity.muted,false);
    a.pad(v,1,7,1,9);a.add(parent,v,-2);
  }

  void render() {
    if (zone.equals("pro") && group.isEmpty()) {
      professionShelf();
      return;
    }
    if(group.isEmpty()) {
      String current=zone;
      String note=DESCRIPTIONS[zoneIndex()];
      if(current.equals("exam"))note="按 OpenRussian 标注的等级分组。每组只列本级收录词，适合分级补词。备考 ТРКИ 时请同时参考考试大纲。";
      if(current.equals("local"))note="有些说法跨地区使用。点进词条可以看它在当地的意思。";
      if(current.equals("all"))note="俄语版维基词典的原始拼写单独保留。全库按查词拼写归并，中文、俄文与英文释义分别显示。";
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
    boolean professional=zone.equals("pro"), focused=coreOnly;
    if(practice) {
      int position=index;
      read(()->professional ? professions.browse(id,prefix,focused,position,1)
          : query(id,prefix,position,1),this::exercise);
      return;
    }
    String hint = professional ? "搜中文或俄文术语" : zone.equals("grammar") ? "输入例句的俄文开头" : "输入俄文开头";
    searchBar(hint, false);
    if (professional) {
      CheckBox core = new CheckBox(a);
      core.setChecked(coreOnly);
      core.setText("只看重点中俄词汇");
      core.setTextSize(14);
      core.setTextColor(PaperActivity.ink);
      core.setMinHeight(a.dp(36));
      core.setOnCheckedChangeListener((box,checked)->{
        coreOnly=checked;
        page=0;
        a.show("library");
      });
      a.add(a.body,core,-2);
    }
    LinearLayout list=a.secondary();
    final int current=page;
    read(()->professional ? professions.browse(id,prefix,focused,current*PAGE,PAGE)
        : query(id,prefix,current*PAGE,PAGE),result->{
      if(result.total==0){note(list,focused?"重点词里没有匹配项，可以取消勾选再找。":"没有匹配的词");return;}
      String count=result.total+(zone.equals("grammar")?" 个句型":" 条");
      a.add(a.body,a.action(prefix.isEmpty()?"练习这一组":"练习搜索结果",R.drawable.s_book,true,this::beginPractice),48);
      a.section(list,count,"第 "+(current+1)+" / "+((result.total+PAGE-1)/PAGE)+" 页");
      for(Lexicon.Word w:result.rows) {
        if (professional) termRow(list,w);
        else a.row(list,w.ru,brief(w.zh),R.drawable.s_arrow,()->a.open(w,"library"));
      }
      LinearLayout pages=a.box(false);
      if(current>0)a.wide(pages,a.action("上一页",R.drawable.s_back,false,()->{page--;a.show("library");}));
      if((current+1)*PAGE<result.total)a.wide(pages,a.action("下一页",R.drawable.s_arrow,false,()->{page++;a.show("library");}));
      a.add(list,pages,52);
    });
  }

  private void searchBar(String hint, boolean allFields) {
    EditText field = new EditText(a);
    field.setSingleLine(true);
    field.setHint(hint);
    field.setTextSize(15);
    field.setTextColor(PaperActivity.ink);
    field.setHintTextColor(PaperActivity.muted);
    field.setBackground(null);
    field.setText(filter);
    field.setSelectAllOnFocus(true);
    field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    a.pad(field,12,4,4,4);
    field.setMinHeight(a.dp(36));
    Runnable apply = () -> {
      String text = Lexicon.key(field.getText().toString());
      if (allFields) openSubject(ProfessionCatalog.ALL,"全部专业",text,false);
      else {
        filter = text;
        page = 0;
        a.show("library");
      }
    };
    LinearLayout bar = a.box(false);
    bar.setBackground(a.surface(PaperActivity.panel,2,PaperActivity.line));
    a.wide(bar,field);
    bar.addView(a.iconButton(R.drawable.s_search,allFields?"跨专业查找":"在本组查找",apply),a.dp(36),a.dp(36));
    field.setOnEditorActionListener((v,action,event) -> {
      if (action != EditorInfo.IME_ACTION_SEARCH) return false;
      apply.run();
      return true;
    });
    a.add(a.body,bar,-2);
  }

  private void openSubject(String id, String name, String text, boolean focused) {
    group = id;
    groupName = name;
    filter = text;
    coreOnly = focused;
    page = 0;
    practice = false;
    revealed = false;
    a.show("library");
  }

  private void professionShelf() {
    searchBar("搜全部专业 · 例如 雷达、антенна",true);
    LinearLayout right = a.secondary();
    read(professions::subjects,subjects -> {
      int total = 0, core = 0;
      for (ProfessionCatalog.Subject subject : subjects) {
        total += subject.total;
        core += subject.core;
      }
      String coreLabel = core + " 个重点术语";
      a.row(a.body,coreLabel,"中俄对照 · 跨专业练习",R.drawable.s_book,
          () -> openSubject(ProfessionCatalog.ALL,"全部专业","",true));
      int section = -1;
      String name = "";
      PracticeGrid grid = null;
      for (ProfessionCatalog.Subject subject : subjects) {
        if (!subject.section.equals(name)) {
          name = subject.section;
          section++;
          LinearLayout target = section < 2 ? a.body : right;
          a.section(target,name,"");
          grid = new PracticeGrid(a,true);
          a.add(target,grid,-2);
        }
        LinearLayout cell = a.box(true);
        a.click(cell,PaperActivity.panel,13,PaperActivity.line,() -> openSubject(subject.id,subject.title,"",false));
        cell.setMinimumHeight(a.dp(40));
        cell.setGravity(Gravity.CENTER_VERTICAL);
        a.pad(cell,10,8,10,8);
        a.add(cell,a.txt(subject.title,15,PaperActivity.ink,true),-2);
        a.gap(cell,3);
        a.add(cell,a.txt(subject.total+" 条　重点 "+subject.core,12,
            PaperActivity.pigments[section % PaperActivity.pigments.length],false),-2);
        grid.addView(cell);
      }
      note(right,subjects.size()+" 个专业 · "+total+" 条分科释义。俄释来自俄语维基词典，通用义供对照。");
    });
  }

  private void termRow(LinearLayout host, Lexicon.Word term) {
    LinearLayout row = a.box(false);
    a.click(row,PaperActivity.paper,8,0,() -> a.open(term,"library"));
    a.pad(row,8,7,8,7);
    row.setMinimumHeight(a.dp(40));
    LinearLayout text = a.box(true);
    a.add(text,a.txt(term.ru,16,PaperActivity.ink,true),-2);
    a.gap(text,3);
    TextView gloss = a.txt(term.zh,13,PaperActivity.muted,false);
    gloss.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
    a.add(text,gloss,-2);
    a.wide(row,text);
    a.gap(row,8);
    row.addView(a.iconButton(R.drawable.s_audio,"听 "+term.ru,() -> a.voice.play(term.ru)),a.dp(36),a.dp(36));
    a.add(host,row,-2);
    a.rule(host);
  }

  private String progressKey() {
    return zone.equals("pro") ? "professions.v1." + (coreOnly ? "core." : "") + group : group;
  }

  private void beginPractice() {
    android.content.SharedPreferences saved = a.getSharedPreferences("topic-practice",0);
    String key = progressKey();
    String id = group;
    int old = saved.getInt(id,0);
    if (zone.equals("pro") && !coreOnly && filter.isEmpty() && !saved.contains(key) && old > 0) {
      read(() -> professions.previousPosition(id,old),this::startAt);
    } else {
      startAt(filter.isEmpty() ? saved.getInt(key,0) : 0);
    }
  }

  private void startAt(int position) {
    index = position;
    practice = true;
    revealed = false;
    a.show("library");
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
    professions.supplement(k,found,true);
    if (found.stream().anyMatch(w->w.k.equals(k))) return;
    try(Cursor c=database().rawQuery("select k,ru,gloss,pos from words where k=?",new String[]{k})){
      if(c.moveToFirst())found.add(0,new Lexicon.Word(c.getString(0),c.getString(1),c.getString(2),c.getString(3)));
    }
  }
  void suggestTerms(String raw,List<Lexicon.Word> found) throws IOException {
    if(raw.length()>=2 && found.size()<12)professions.supplement(Lexicon.key(raw),found,false);
  }
  void extendSearch(String raw,List<Lexicon.Word> found) throws IOException {
    String prefix=Lexicon.key(raw);
    professions.supplement(prefix,found,false);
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
    a.section(a.body,groupName,(index+1)+" / "+result.total);
    a.gap(a.body,12);
    LinearLayout prompt=a.box(false);
    TextView russian=a.serif(w.ru,w.ru.length()>24?22:27,PaperActivity.ink);
    a.wide(prompt,russian);
    a.gap(prompt,8);
    prompt.addView(a.iconButton(R.drawable.s_audio,"听俄语",()->a.voice.play(w.ru)),a.dp(36),a.dp(36));
    a.add(a.body,prompt,-2);
    LinearLayout controls=a.secondary();
    if(!revealed){
      a.gap(controls,12);a.add(controls,a.action("看释义",0,true,()->{revealed=true;a.show("library");}),48);return;
    }
    a.gap(controls,12);a.add(controls,a.txt(w.zh,16,PaperActivity.ink,false),-2);a.gap(controls,12);
    PracticeGrid actions=new PracticeGrid(a,false);
    actions.addView(a.action("加入生词本",R.drawable.s_plus,false,()->{
      try{int n=a.data.addToBook("mine",Collections.singletonList(w));a.tip(n==0?"已经在生词本里":"已加入生词本");}
      catch(Exception e){a.fail(e);}
    }));
    boolean last=index+1==result.total;
    actions.addView(a.action(last?"完成这组":"下一个",R.drawable.s_check,true,()->{
      index=last?0:index+1;if(filter.isEmpty())a.getSharedPreferences("topic-practice",0).edit().putInt(progressKey(),index).apply();
      if(last){practice=false;a.tip("这组练完了");}revealed=false;a.show("library");
    }));
    a.add(controls,actions,-2);
  }
}
