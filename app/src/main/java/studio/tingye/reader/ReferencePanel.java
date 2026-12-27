package studio.tingye.reader;

import android.view.*;
import android.widget.*;
import java.util.*;
import static studio.tingye.reader.PaperActivity.*;

/** Sentence and morphology results are prepared on the same worker as the offline dictionary. */
final class ReferencePanel {
  final WordActivity a;
  ReferencePanel(WordActivity a){this.a=a;}
  static final class Result {
    String query,layout="";
    boolean phrase;
    String note="",meaning="";
    List<RuIndex.Reading> forms;
    List<RuIndex.Pair> samples;
  }
  Result load(String q){
    Result result=new Result();result.query=q;
    String normalized=RuIndex.clean(q);
    result.forms=a.lex.reference.forms(normalized);
    result.samples=a.lex.reference.examples(q,5);
    result.phrase=RuIndex.TOKEN.matcher(q).find()&&normalized.contains(" ");
    if(result.phrase){
      org.json.JSONArray guide=a.lex.reference.guide(q);
      result.note=guide.optString(4);result.meaning=guide.optString(1);
    }
    if(normalized.matches("[a-z]{3,32}")){
      String typed=RuIndex.fixLayout(normalized);
      if(a.lex.reference.word(typed)!=null||!a.lex.reference.forms(typed).isEmpty())result.layout=typed;
    }
    return result;
  }
  void links(LinearLayout host,String from){
    LinearLayout actions=a.box(false);
    a.wide(actions,a.action("文本精读",R.drawable.desk_read,false,()->a.texts.open(from,null)));
    a.gap(actions,8);
    a.wide(actions,a.action(a.texts.bookLabel(),R.drawable.s_book,false,()->a.texts.book(from)));
    a.add(host,actions,-2);
  }
  void heading(LinearLayout host,Result data){
    String q=data.query;
    if(data.phrase){
      if(!data.meaning.isEmpty()){
        a.row(host,data.meaning,data.note,R.drawable.s_audio,()->a.voice.playExtracted(q));
      }
      a.add(host,a.action("逐句精读",R.drawable.desk_read,true,()->a.texts.open("search",q)),-2);
      return;
    }
    if(!data.layout.isEmpty())a.row(host,data.layout,"按俄文键盘转换",R.drawable.s_search,()->a.searchBox.setText(data.layout));
    String key=RuIndex.clean(q);
    ArrayList<RuIndex.Reading> items=new ArrayList<>();
    for(RuIndex.Reading r:data.forms)if(!r.word.k.equals(key)&&!r.label.isEmpty())items.add(r);
    if(items.isEmpty())return;
    LinearLayout top=a.box(false);top.setGravity(Gravity.CENTER_VERTICAL);
    TextView label=a.txt(q+"  ·  "+(items.size()==1?"词形分析":"可能的原形"),13,blue,true);
    label.setTag("reference.forms");a.pad(label,8,4,4,4);a.wide(top,label);
    top.addView(a.iconButton(R.drawable.s_audio,"朗读原词 "+q,()->a.voice.playExtracted(q)),a.dp(40),a.dp(40));
    a.add(host,top,-2);
    LinearLayout hostRows=a.box(true);a.add(host,hostRows,-2);
    readings(hostRows,items,false);
  }
  private void readings(LinearLayout group,List<RuIndex.Reading> items,boolean full){
    group.removeAllViews();
    for(int i=0;i<Math.min(full?items.size():3,items.size());i++){
      RuIndex.Reading r=items.get(i);
      a.row(group,r.word.ru+"   "+a.brief(r.word.zh),r.label,R.drawable.s_arrow,()->a.open(r.word,"search"));
    }
    if(items.size()>3)a.add(group,a.action(full?"收起分析":"所有原形 · "+items.size(),0,false,()->readings(group,items,!full)),-2);
  }
  void word(LinearLayout host,Lexicon.Word w){
    LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout text=a.box(true);a.pad(text,8,4,8,4);text.setMinimumHeight(a.dp(40));
    a.add(text,a.txt(w.ru,14,ink,true),-2);
    a.add(text,a.txt(a.brief(w.zh),12,muted,false),-2);
    a.touchAction(text,()->a.open(w,"search"));a.wide(row,text);
    row.addView(a.iconButton(R.drawable.s_audio,"朗读 "+w.ru,()->a.voice.playExtracted(w.ru)),a.dp(40),a.dp(40));
    a.add(host,row,-2);a.rule(host);
  }
  void samples(LinearLayout host,List<RuIndex.Pair> list,String from,String key){
    if(list.isEmpty())return;
    LinearLayout block=a.box(true);a.add(host,block,-2);
    show(block,list,from,key,false);
  }
  private void show(LinearLayout block,List<RuIndex.Pair> list,String from,String key,boolean expanded){
    block.removeAllViews();
    Workbench.band(a,block,"双语语境","点句精读");
    for(int i=0;i<Math.min(expanded?list.size():2,list.size());i++){
      RuIndex.Pair p=list.get(i);
      sample(block,p.ru,p.zh,p.source,from,key);
    }
    if(list.size()>2)a.add(block,a.action(expanded?"收起例句":"再看 "+(list.size()-2)+" 句",0,false,()->show(block,list,from,key,!expanded)),-2);
  }
  void sample(LinearLayout host,String ru,String zh,String src,String from,String key){
    LinearLayout row=a.box(false),words=a.box(true);row.setGravity(Gravity.CENTER_VERTICAL);
    a.pad(words,8,6,4,6);words.setMinimumHeight(a.dp(40));
    TextView russian=a.txt(ru,14,ink,false);russian.setLineSpacing(a.dp(2),1);
    a.add(words,russian,-2);
    if(!zh.isEmpty())a.add(words,a.txt(zh,13,muted,false),-2);
    a.touchAction(words,()->a.texts.example(from,ru,zh,src,key));a.wide(row,words);
    row.addView(a.iconButton(R.drawable.s_audio,"朗读 "+ru,()->a.voice.playExtracted(ru)),a.dp(40),a.dp(40));
    row.addView(a.iconButton(R.drawable.s_plus,"摘录 "+ru,()->a.texts.bookmark(ru,zh,src,key)),a.dp(40),a.dp(40));
    a.add(host,row,-2);a.rule(host);
  }
}
