package studio.tingye.reader;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.*;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import static studio.tingye.reader.PaperActivity.*;

/** The user's text stays in this activity. Only an explicit save writes an excerpt to local storage. */
final class StudyText {
  static final int READ_FILE=271, EXPORT=272, MAX=16000;
  static final String PAGE="textdesk", BOOK="excerpts.v1";
  private final WordActivity a;
  private String parent="desk",mode="input",text="",target="",translation="",source="我的文本",filter="";
  private String seed="",answer="",reveal="",export="";
  private final LinkedHashSet<String> selected=new LinkedHashSet<>();
  private final List<String> lines=new ArrayList<>();
  private int pos,limit=16,step,score,ticket;
  private boolean unseen=false;
  private EditText field;
  private final ArrayList<String> drill=new ArrayList<>();
  StudyText(WordActivity a){this.a=a;}
  String title(){return mode.equals("book")?"我的摘句":mode.equals("test")?"原句填空":"文本精读";}
  private JSONArray saved(){
    try{return new JSONArray(a.getPreferences(0).getString(BOOK,"[]"));}catch(JSONException ignored){return new JSONArray();}
  }
  private void store(JSONArray items){a.getPreferences(0).edit().putString(BOOK,items.toString()).apply();}
  private int find(JSONArray book,String ru){
    for(int i=0;i<book.length();i++)if(book.optJSONObject(i)!=null&&book.optJSONObject(i).optString("r").equals(ru))return i;
    return -1;
  }
  private int due(JSONArray book){
    int n=0;for(int i=0;i<book.length();i++)if(book.optJSONObject(i).optLong("due")<=System.currentTimeMillis())n++;return n;
  }
  String bookLabel(){JSONArray b=saved();return "摘句本"+(b.length()>0?" · "+b.length():"");}
  void save(Bundle b){
    EditText active=field;remember();field=active;
    if(savedDetail!=null){b.putStringArray("txParentWord",new String[]{savedDetail.k,savedDetail.ru,savedDetail.zh,savedDetail.pos,savedFrom});}
    b.putString("txMode",mode);b.putString("txParent",parent);b.putString("txDraft",text);
    b.putString("txTarget",target);b.putString("txTranslation",translation);b.putString("txOrigin",source);
    b.putInt("txPos",pos);b.putString("txFilter",filter);b.putBoolean("txNew",unseen);
    b.putStringArrayList("txPicked",new ArrayList<>(selected));b.putInt("txLimit",limit);
    b.putStringArrayList("txDrill",new ArrayList<>(drill));b.putInt("txStep",step);b.putInt("txScore",score);
    b.putString("txSeed",seed);b.putString("txReveal",reveal);b.putString("txAnswer",answer);
  }
  void restore(Bundle b){
    String[] row=b.getStringArray("txParentWord");
    if(row!=null&&row.length==5){savedDetail=new Lexicon.Word(row[0],row[1],row[2],row[3]);savedFrom=row[4];}
    parent=b.getString("txParent","desk");mode=b.getString("txMode","input");text=b.getString("txDraft","");
    target=b.getString("txTarget","");translation=b.getString("txTranslation","");source=b.getString("txOrigin","我的文本");
    pos=b.getInt("txPos");unseen=b.getBoolean("txNew");limit=b.getInt("txLimit",16);filter=b.getString("txFilter","");
    if(b.getStringArrayList("txPicked")!=null)selected.addAll(b.getStringArrayList("txPicked"));
    if(b.getStringArrayList("txDrill")!=null)drill.addAll(b.getStringArrayList("txDrill"));
    step=b.getInt("txStep");score=b.getInt("txScore");seed=b.getString("txSeed","");reveal=b.getString("txReveal","");answer=b.getString("txAnswer","");
    if(mode.equals("read"))split();
  }
  void remember(){
    if(field==null)return;String v=field.getText().toString();
    if(mode.equals("input"))text=v;
    if(mode.equals("test"))answer=v;
    if(mode.equals("book"))filter=v;
    field=null;
  }
  void leave(){ticket++;remember();}
  void open(String from,String raw){
    field=null;target="";unseen=false;parent=from;mode="input";if(raw!=null)text=raw;pos=0;selected.clear();translation="";source="我的文本";
    if(raw!=null&&!raw.trim().isEmpty()&&raw.length()<=MAX&&RuIndex.TOKEN.matcher(raw).find()){mode="read";split();}
    a.show(PAGE);
  }
  void book(String from){field=null;parent=from;mode="book";filter="";limit=16;a.show(PAGE);}
  private Lexicon.Word savedDetail;
  private String savedFrom="search";
  void example(String from,String ru,String zh,String origin,String focus){
    savedDetail=a.shown;savedFrom=a.detailFrom;
    field=null;selected.clear();unseen=false;parent=from;mode="read";text=ru;pos=0;split();
    translation=lines.size()==1?zh:"";source=origin;target=Lexicon.key(focus);a.show(PAGE);
  }
  void intercept(Intent intent){
    String action=intent==null?"":intent.getAction();
    if(!Intent.ACTION_SEND.equals(action)&&!Intent.ACTION_PROCESS_TEXT.equals(action))return;
    CharSequence extra=intent.getCharSequenceExtra(Intent.ACTION_SEND.equals(action)?Intent.EXTRA_TEXT:Intent.EXTRA_PROCESS_TEXT);
    if(extra==null||extra.length()==0)return;
    if(extra.length()>MAX){a.tip("一次最多接收 16,000 个字符。请选中一段再分享。");return;}
    String input=extra.toString().trim();
    if(input.isEmpty())return;
    if(input.length()<=72&&!input.matches("(?s).*\\s.*") && !input.matches(".*[。！？.!?].*")){
      a.query=input;a.show("search");
    }else open("desk",input);
  }
  void back(){
    remember();
    if(mode.equals("test")){mode="book";a.show(PAGE);}
    else if(mode.equals("read")&&source.equals("摘句本")){mode="book";a.show(PAGE);}
    else if(mode.equals("read")&&!parent.equals("detail")){mode="input";a.show(PAGE);}
    else if(parent.equals("detail")&&savedDetail!=null){a.shown=savedDetail;a.detailFrom=savedFrom;a.show("detail");}
    else a.show(parent);
  }
  private void split(){
    lines.clear();
    for(String phrase:text.trim().split("(?:\\r?\\n)+|(?<=[.!?…。？！])\\s+(?=[«„“A-ZА-ЯЁа-яё0-9])")){
      String line=phrase.trim();
      while(line.length()>160){
        int clamped=line.lastIndexOf(" ",160);if(clamped<64)clamped=160;
        if(Character.isHighSurrogate(line.charAt(clamped-1)))clamped--;
        lines.add(line.substring(0,clamped));line=line.substring(clamped).trim();
      }
      if(!line.isEmpty())lines.add(line);
      if(lines.size()>800){lines.clear();break;}
    }
    pos=Math.max(0,Math.min(pos,lines.size()-1));if(lines.isEmpty())mode="input";
  }
  private View button(String label,boolean active,Runnable run){
    View view=a.action(label,0,active,run==null?()->{}:run);
    if(run==null){view.setEnabled(false);view.setAlpha(.5f);view.setFocusable(false);}
    return view;
  }
  private void duo(LinearLayout host,String l,Runnable left,String r,Runnable right){
    LinearLayout group=a.box(false);a.wide(group,button(l,false,left));a.gap(group,8);
    a.wide(group,button(r,true,right));a.add(host,group,-2);
  }
  private TextView line(LinearLayout host,String s,boolean secondary){
    TextView t=a.txt(s,secondary?12:14,secondary?muted:ink,false);t.setLineSpacing(a.dp(3),1);a.pad(t,8,6,8,6);a.add(host,t,-2);return t;
  }
  private EditText edit(LinearLayout host,String hint,String value,boolean many){
    EditText v=new EditText(a);v.setTextColor(ink);v.setTextSize(14);v.setHint(hint);v.setHintTextColor(muted);
    v.setContentDescription(hint);v.setBackground(a.surface(white,2,line));a.pad(v,8,8,8,8);
    if(many){v.setGravity(Gravity.START|Gravity.TOP);v.setMinLines(5);v.setMaxLines(10);v.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX+1)});}
    else v.setSingleLine();
    v.setText(value);v.setSelection(value.length());v.setMinimumHeight(a.dp(40));a.add(host,v,-2);return v;
  }
  void render(){
    ticket++;
    switch(mode){
      case "read":read();break;
      case "book":shelf();break;
      case "test":quiz();break;
      default:input();
    }
  }
  private void input(){
    LinearLayout page=a.body;
    Workbench.band(a,page,"俄语原文","本机处理");a.gap(page,8);
    field=edit(page,"粘贴俄语短文，或从其他应用分享文字",text,true);
    a.gap(page,8);
    duo(page,"导入 TXT",this::pick,"逐句精读",()->{
      String raw=field.getText().toString().trim();
      if(raw.length()>MAX){a.tip("请分成 16,000 个字符以内的段落");return;}
      if(!RuIndex.TOKEN.matcher(raw).find()){a.tip("请先输入俄语");return;}
      remember();text=raw;pos=0;translation="";source="我的文本";mode="read";split();
      a.show(PAGE);if(lines.isEmpty())a.tip("段落过多，请分段阅读");
    });
    a.gap(page,8);duo(page,"清空",()->field.setText(""),bookLabel(),()->{remember();mode="book";a.show(PAGE);});
    line(page,"支持 UTF-8 纯文本，最多 16,000 个字符。只保存你主动摘录的句子。",true);
    LinearLayout aside=a.secondary();
    Workbench.band(a,aside,"试读","点一句开始");
    for(String s:new String[]{"Я читаю книгу. Мы идём в библиотеку.","Я живу в Москве. Я учусь в университете.","Вчера я встретился с друзьями."}){
      Workbench.lineItem(a,aside,0,s,"",()->{remember();open(parent,s);});
    }
  }
  private void pick(){
    try{a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain"),READ_FILE);}
    catch(ActivityNotFoundException e){a.tip("未找到文件选择器，可直接粘贴原文。");}
  }
  void file(int request,Uri uri){
    int id=++ticket;String payload=request==EXPORT&&export.isEmpty()?exportText():export;export="";
    a.io.execute(()->{
      try{
        if(!"content".equals(uri.getScheme()))throw new IOException("unsupported uri");
        if(request==EXPORT){
          if(payload.isEmpty())throw new IOException("no data");
          try(OutputStream stream=a.getContentResolver().openOutputStream(uri,"wt")){
            if(stream==null)throw new IOException();stream.write(payload.getBytes(StandardCharsets.UTF_8));
          }
          a.ui.post(()->{if(!a.isDestroyed())a.tip("摘句已导出");});return;
        }
        if(request!=READ_FILE)return;
        StringBuilder b=new StringBuilder();
        try(InputStream input=a.getContentResolver().openInputStream(uri)){
          if(input==null)throw new IOException();
          Reader reader=new InputStreamReader(input,StandardCharsets.UTF_8.newDecoder());
          char[] chars=new char[2048];for(int n;(n=reader.read(chars))!=-1;){
            b.append(chars,0,n);if(b.length()>MAX+1)throw new IOException("size");
          }
        }
        String value=b.toString().replaceFirst("^\\uFEFF","");
        if(value.length()>MAX||value.trim().isEmpty()||value.indexOf(0)>=0)throw new IOException();
        a.ui.post(()->{if(id==ticket&&PAGE.equals(a.screen)&&field!=null&&!a.isDestroyed()){field.setText(value);field.setSelection(0);}});
      }catch(Exception e){a.ui.post(()->{if(!a.isDestroyed())a.tip(request==EXPORT?"导出失败，请重新选择保存位置。":"请选择 16,000 字符以内的 UTF-8 文本。");});}
    });
  }
  static String tsv(String value){
    String clean=value.replaceAll("[\\t\\r\\n]+"," ").trim();return clean.matches("^[=+@-].*")?"'"+clean:clean;
  }
  private void exportAll(){
    export=exportText();if(export.isEmpty())return;
    try{a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        .setType("text/tab-separated-values").putExtra(Intent.EXTRA_TITLE,"词汐摘句.tsv"),EXPORT);}
    catch(ActivityNotFoundException e){export="";a.tip("未找到文件选择器");}
  }
  String exportText(){
    JSONArray b=saved();if(b.length()==0)return "";
    StringBuilder out=new StringBuilder("\uFEFF俄文\t中文\t出处\t填空词\t答对\t需加强\n");
    for(int i=0;i<b.length();i++){
      JSONObject v=b.optJSONObject(i);for(String k:new String[]{"r","z","src","w","hits"})out.append(tsv(v.optString(k,""))).append('\t');
      out.append(v.optInt("miss")).append('\n');
    }
    return out.toString();
  }
  void bookmark(String r,String zh,String origin,String focus){
    JSONArray b=saved();int prior=find(b,r);
    if(prior>=0){a.tip("这句已在摘句本里");return;}
    if(b.length()>=500){a.tip("摘句已满 500 条，请先导出整理。");return;}
    Matcher m=RuIndex.TOKEN.matcher(r);String chosen="";
    while(m.find()){
      String w=m.group();if(Lexicon.key(w).equals(Lexicon.key(focus))){chosen=w;break;}
      if(w.length()>chosen.length())chosen=w;
    }
    if(chosen.isEmpty()){a.tip("选一句含俄语的原文");return;}
    try{
      JSONObject entry=new JSONObject().put("r",r).put("z",zh).put("src",origin).put("w",chosen).put("due",0).put("hits",0).put("miss",0);
      JSONArray next=new JSONArray().put(entry);for(int i=0;i<b.length();i++)next.put(b.optJSONObject(i));
      store(next);a.tip("已存入摘句本，填空词为 "+chosen);
    }catch(JSONException e){a.tip("未能保存摘句");}
  }
  private void read(){
    if(lines.isEmpty()){mode="input";input();return;}
    String ru=lines.get(pos);LinearLayout page=a.body;
    Workbench.band(a,page,"逐句精读",(pos+1)+" / "+lines.size());a.gap(page,4);
    LinearLayout words=a.box(true);TextView sentence=line(page,ru,false);sentence.setTextSize(16);
    sentence.setTag("reference.sentence");sentence.setBackground(a.surface(white,2,line));
    TextView meaning=line(page,"正在查找离线译文…",true);
    duo(page,"上一句",pos==0?null:()->move(-1),"下一句",pos+1>=lines.size()?null:()->move(1));
    a.gap(page,6);duo(page,"听原句",()->a.voice.playExtracted(ru),"慢速",()->a.voice.playSlow(ru));
    a.gap(page,6);
    LinearLayout tools=a.box(false);
    a.wide(tools,button("译这句",false,()->a.translateFromText(ru)));a.gap(tools,8);
    View save=button("存摘句",true,()->bookmark(ru,translation,source,target));
    save.setEnabled(false);save.setAlpha(.5f);a.wide(tools,save);a.add(page,tools,-2);
    a.gap(page,8);
    LinearLayout aside=a.secondary();

    LinearLayout notes=a.box(true);
    if(aside!=page)line(page,"点蓝色词查看释义。用加号选词，确认后再加入词库。",true);
    a.add(page,notes,-2);
    if(lines.size()>1&&aside!=page){
      Workbench.band(a,page,"前后文","点句定位");
      for(int n=Math.max(0,pos-2);n<Math.min(lines.size(),pos+3);n++){
        final int here=n;
        if(here!=pos)Workbench.lineItem(a,page,0,lines.get(n),"",()->move(here-pos));
      }
    }
    Workbench.band(a,aside,"句中词语","点词看原形");a.add(aside,words,-2);
    int id=++ticket;
    String given=translation;
    a.io.execute(()->{
      try{
        JSONArray guide=a.lex.reference.guide(ru);
        String zh=guide.optString(1,given);
        if(zh.isEmpty())zh=a.translations.find(ru);
        Map<String,List<Lexicon.Word>> vocab=new LinkedHashMap<>();
        Matcher matcher=RuIndex.TOKEN.matcher(ru);
        while(matcher.find()&&vocab.size()<80){
          String token=matcher.group(),k=Lexicon.key(token);if(vocab.containsKey(k))continue;
          List<Lexicon.Word> options=a.lex.search(k,true);
          List<RuIndex.Reading> readings=a.lex.reference.forms(k);
          String preferred="";
          if(guide.length()>=5&&Lexicon.key(guide.optString(2)).equals(k))preferred=guide.optString(3);
          else if(options.isEmpty()||!options.get(0).k.equals(k)||options.get(0).zh.matches(".*(的第.人称|的复数|的单数|的过去时).*")){
            for(RuIndex.Reading x:readings)if(!x.word.k.equals(k)&&!x.label.isEmpty()){preferred=x.word.k;break;}
          }
          if(!preferred.isEmpty()){
            Lexicon.Word first=a.lex.reference.word(preferred);
            if(first!=null){options.removeIf(w->w.k.equals(first.k));options.add(0,first);}
          }
          vocab.put(k,options);
        }
        final String z=zh;
        a.ui.post(()->{
          if(id!=ticket||a.isDestroyed()||!PAGE.equals(a.screen))return;
          if(guide.length()>=5){
            if(target.isEmpty())target=Lexicon.key(guide.optString(2));
            Workbench.band(a,notes,"用法","词汐");
            line(notes,guide.optString(4),false);
          }
          translation=z;save.setEnabled(true);save.setAlpha(1f);meaning.setText(z.isEmpty()?"句库未收录整句。可看下方词义，或点「译这句」。":z);
          if(!z.isEmpty())meaning.setTextColor(ink);
          SpannableString spans=new SpannableString(ru);Matcher m=RuIndex.TOKEN.matcher(ru);
          while(m.find()){
            String k=Lexicon.key(m.group());List<Lexicon.Word> opts=vocab.get(k);if(opts==null||opts.isEmpty())continue;
            spans.setSpan(new ClickableSpan(){
              @Override public void updateDrawState(TextPaint ds){ds.setColor(blue);ds.setUnderlineText(k.equals(target));}
              @Override public void onClick(View v){target=k;choose(k,opts);}
            },m.start(),m.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
          }
          sentence.setText(spans);sentence.setMovementMethod(LinkMovementMethod.getInstance());sentence.setHighlightColor(0x331f5fa8);
          terms(words,vocab);
        });
      }catch(Exception e){a.ui.post(()->{if(id==ticket&&!a.isDestroyed()){save.setEnabled(true);save.setAlpha(1f);meaning.setText("暂时无法读取本机词库，仍可听读并摘录。");}});}
    });
  }
  private void move(int delta){pos+=delta;translation="";target="";selected.clear();a.show(PAGE);}
  private void choose(String k,List<Lexicon.Word> opts){
    if(opts.size()==1){a.open(opts.get(0),PAGE);return;}
    ArrayList<String> titles=new ArrayList<>();for(Lexicon.Word w:opts)titles.add(w.ru+"   "+a.brief(w.zh));
    new FeedbackDialog(a).setTitle(k+" · 选择词义").setItems(titles.toArray(new String[0]),(d,i)->a.open(opts.get(i),PAGE)).setNegativeButton("返回",null).show();
  }
  private void terms(LinearLayout host,Map<String,List<Lexicon.Word>> map){
    host.removeAllViews();LinkedHashMap<String,Lexicon.Word> available=new LinkedHashMap<>();
    int known=0;for(List<Lexicon.Word> options:map.values())if(!options.isEmpty()){
      Lexicon.Word word=options.get(0);available.put(word.k,word);
      if(a.data.cards.containsKey(word.k)&&a.data.cards.get(word.k).seen>0)known++;
    }
    selected.retainAll(available.keySet());
    if(unseen)selected.removeIf(k->a.data.cards.containsKey(k)&&a.data.cards.get(k).seen>0);
    TextView overview=line(host,map.size()+" 个不同词形　"+known+" 个已学",true);
    overview.setTag("reference.loaded");
    if(available.isEmpty()){line(host,"这句还没有可加入的词。",true);return;}
    duo(host,unseen?"显示全部":"只看未学",()->{unseen=!unseen;terms(host,map);},"加入所选 "+selected.size(),selected.isEmpty()?null:()->{
      List<Lexicon.Word> chosen=new ArrayList<>();for(String k:selected)if(available.containsKey(k))chosen.add(available.get(k));
      if(!chosen.isEmpty())a.saveWords(chosen,Collections.emptyList());
    });
    if(unseen&&known==map.size())line(host,"这句的词都学过了。",true);
    for(Map.Entry<String,List<Lexicon.Word>> e:map.entrySet()){
      String k=e.getKey();List<Lexicon.Word> opts=e.getValue();
      if(opts.isEmpty()){Workbench.lineItem(a,host,0,k,"听原词",()->a.voice.playExtracted(k));continue;}
      Lexicon.Word w=opts.get(0);StudyStore.Card c=a.data.cards.get(w.k);
      if(unseen&&c!=null&&c.seen>0)continue;
      LinearLayout item=a.box(false);a.pad(item,0,4,0,4);
      boolean tick=selected.contains(w.k);TextView mark=a.txt(tick?"✓":"＋",16,tick?blue:muted,true);
      mark.setGravity(Gravity.CENTER);mark.setSelected(tick);
      mark.setContentDescription((tick?"取消选择 ":"选择 ")+w.ru);
      a.touchAction(mark,()->{if(tick)selected.remove(w.k);else selected.add(w.k);terms(host,map);});
      item.addView(mark,a.dp(44),a.dp(48));
      LinearLayout mid=a.box(true);a.wide(item,mid);
      a.add(mid,a.txt(k.equals(w.k)?w.ru:k+" → "+w.ru,14,ink,true),-2);
      a.add(mid,a.txt(a.brief(w.zh)+(opts.size()>1?"  ·  "+opts.size()+" 个候选":""),12,muted,false),-2);
      a.touchAction(mid,()->{target=k;choose(k,opts);});
      item.addView(a.iconButton(R.drawable.s_audio,"听词形 "+k,()->a.voice.playExtracted(k)),a.dp(44),a.dp(48));a.add(host,item,-2);a.rule(host);
    }
  }
  private void shelf(){
    JSONArray book=saved();LinearLayout page=a.body;
    Workbench.band(a,page,"本机摘句",book.length()+" 句　待练 "+due(book));a.gap(page,8);
    duo(page,"导出 TSV",book.length()==0?null:this::exportAll,"原句填空",book.length()==0?null:this::begin);
    if(book.length()==0){a.feedback.inline(page,"empty","在词条例句或精读中点「存摘句」。","去精读",()->{mode="input";a.show(PAGE);});return;}
    a.gap(page,8);field=edit(page,"筛选原文或译文",filter,false);
    LinearLayout list=a.box(true);a.add(a.secondary(),list,-2);showList(list);
    field.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence v,int s,int c,int n){}
      public void onTextChanged(CharSequence v,int s,int n,int c){filter=v.toString();limit=16;showList(list);}
      public void afterTextChanged(Editable v){}
    });
  }
  private void showList(LinearLayout list){
    list.removeAllViews();JSONArray b=saved();int found=0;String q=Lexicon.key(filter);
    for(int i=0;i<b.length();i++){
      JSONObject v=b.optJSONObject(i);String r=v.optString("r"),z=v.optString("z");
      if(!Lexicon.key(r+" "+z).contains(q))continue;
      if(++found>limit){a.add(list,button("更多摘句",false,()->{limit+=16;showList(list);}),-2);break;}
      a.gap(list,8);
      TextView header=line(list,r,false);a.touchAction(header,()->{
        remember();text=r;source="摘句本";translation=z;target=Lexicon.key(v.optString("w"));pos=0;mode="read";split();a.show(PAGE);
      });
      if(!z.isEmpty())line(list,z,true);
      String status=v.optLong("due")<=System.currentTimeMillis()?"待练":new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(v.optLong("due")))+" 复习";
      line(list,v.optString("src")+"　"+status,true);
      duo(list,"听原句",()->a.voice.playExtracted(r),"移除",()->new FeedbackDialog(a).setTitle("移除这条摘句？")
          .setMessage(r).setNegativeButton("保留",null).setPositiveButton("移除",(d,p)->{
            JSONArray current=saved();int n=find(current,r);if(n>=0)current.remove(n);remember();store(current);a.show(PAGE);
          }).show());a.gap(list,8);a.rule(list);
    }
    if(found==0)line(list,"没有匹配的摘句。",true);
  }
  private void begin(){
    remember();drill.clear();JSONArray b=saved();
    for(int i=0;i<b.length();i++)if(b.optJSONObject(i).optLong("due")<=System.currentTimeMillis())drill.add(b.optJSONObject(i).optString("r"));
    if(drill.isEmpty())for(int i=0;i<b.length();i++)drill.add(b.optJSONObject(i).optString("r"));
    Collections.shuffle(drill);while(drill.size()>10)drill.remove(drill.size()-1);
    step=score=0;answer=reveal="";mode="test";a.show(PAGE);
  }
  private void quiz(){
    if(step>=drill.size()){
      Workbench.band(a,a.body,"本轮结果",score+" / "+drill.size());
      line(a.body,"答对 "+score+" 句，需再练 "+(drill.size()-score)+" 句。",false);
      a.add(a.body,button("回摘句本",true,this::back),-2);
      LinearLayout recap=a.secondary();Workbench.band(a,recap,"本轮原句","点句听读");
      for(String phrase:drill)a.row(recap,phrase,"",R.drawable.s_audio,()->a.voice.playExtracted(phrase));
      return;
    }
    String r=drill.get(step);JSONArray b=saved();int i=find(b,r);
    if(i<0){step++;quiz();return;}
    JSONObject curr=b.optJSONObject(i);seed=curr.optString("w");
    Workbench.band(a,a.body,"填入原句中的词",(step+1)+" / "+drill.size());
    String masked=r.replaceAll("(?iu)(?<![а-яё])"+Pattern.quote(seed)+"(?![а-яё])","______");
    line(a.body,masked,false);if(!curr.optString("z").isEmpty())line(a.body,curr.optString("z"),true);
    a.add(a.body,button("听原句",false,()->a.voice.playExtracted(r)),-2);a.gap(a.body,8);
    LinearLayout details=a.box(true);
    if(reveal.isEmpty()){
      field=edit(a.body,"按原文填写词形",answer,false);a.gap(a.body,8);
      duo(a.body,"看答案",()->grade(curr,b,false),"检查",()->{
        if(field.length()==0){a.tip("请填写词形");return;}
        grade(curr,b,Lexicon.key(field.getText().toString()).equals(Lexicon.key(seed)));
      });
    }else{
      TextView feedback=line(a.body,reveal,false);feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      line(a.body,r,false);
      a.add(a.body,button(step+1<drill.size()?"下一句":"查看本轮结果",true,()->{step++;answer=reveal="";a.show(PAGE);}),-2);
    }
    LinearLayout side=a.secondary();
    a.gap(side,12);Workbench.band(a,side,"本句记录",curr.optString("src"));
    line(side,"答对 "+curr.optInt("hits")+" 次　需加强 "+curr.optInt("miss")+" 次",true);
    a.add(side,details,-2);
    int id=++ticket;
    if(reveal.isEmpty()){
      line(details,"按原文填入完整词形，可省略重音符号。",true);
      a.add(details,button("提示",false,()->{
        details.removeAllViews();
        line(details,"共 "+Lexicon.key(seed).length()+" 个字母"+(seed.length()>2?"，首字母 "+seed.charAt(0):""),false);
      }),-2);
    }else a.io.execute(()->{
      JSONArray guide=a.lex.reference.guide(r);String gloss=guide.optString(4);
      java.util.List<RuIndex.Reading> forms=a.lex.reference.forms(seed);
      a.ui.post(()->{
        if(id!=ticket||a.isDestroyed()||!PAGE.equals(a.screen))return;
        if(!gloss.isEmpty())line(details,gloss,false);
        for(RuIndex.Reading reading:forms)if(!reading.label.isEmpty()){
          a.row(details,reading.word.ru+"   "+a.brief(reading.word.zh),reading.label,R.drawable.s_arrow,()->a.open(reading.word,PAGE));
        }
      });
    });
  }
  private void grade(JSONObject curr,JSONArray b,boolean correct){
    if(!reveal.isEmpty()||field==null)return;
    int hit=curr.optInt("hits")+(correct?1:0),miss=curr.optInt("miss")+(correct?0:1);
    double half=MemoryModel.half(MemoryModel.PRIOR,MemoryModel.features(hit,miss,seed.length()));
    long when=System.currentTimeMillis()+MemoryModel.delay(half,correct?2:0);
    try{curr.put("hits",hit).put("miss",miss).put("due",when);store(b);}catch(JSONException e){a.tip("未能记录本次练习。");return;}
    if(correct)score++;reveal=(correct?"正确　":"原词　")+seed+"　·　"+new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(when))+" 再练";
    remember();a.show(PAGE);
  }
}
