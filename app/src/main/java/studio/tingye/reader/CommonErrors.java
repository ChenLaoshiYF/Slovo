package studio.tingye.reader;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.util.*;
import org.json.*;

/** Short contrast drills. Misses survive relaunch and clear only on a later correct attempt. */
final class CommonErrors {
  private final WordActivity a;
  private final LinkedHashMap<String,List<Integer>> groups=new LinkedHashMap<>();
  private final ArrayList<Integer> order=new ArrayList<>();
  private JSONArray rows;
  private int at=-1,choice=-1;
  private boolean swapped;
  private String group="";
  private SharedPreferences prefs;
  CommonErrors(WordActivity a){this.a=a;}
  void save(Bundle out){
    out.putIntegerArrayList("errors.order",new ArrayList<>(order));
    out.putString("errors.group",group);out.putInt("errors.index",at);
    out.putInt("errors.choice",choice);out.putBoolean("errors.swap",swapped);
  }
  void restore(Bundle b){
    ArrayList<Integer> old=b.getIntegerArrayList("errors.order");
    if(old==null)return;
    order.addAll(old);group=b.getString("errors.group","");at=b.getInt("errors.index",-1);
    choice=b.getInt("errors.choice",-1);swapped=b.getBoolean("errors.swap");
  }
  private void load()throws Exception{
    if(rows!=null)return;
    prefs=a.getSharedPreferences("russian-contrasts",0);
    StringBuilder json=new StringBuilder();
    try(BufferedReader in=new BufferedReader(new InputStreamReader(a.getAssets().open("learning-pitfalls.json"),"UTF-8"))){
      String line;while((line=in.readLine())!=null)json.append(line);
    }
    JSONArray source=new JSONArray(json.toString());
    for(int i=0;i<source.length();i++)groups.computeIfAbsent(source.getJSONObject(i).getString("group"),k->new ArrayList<>()).add(i);
    rows=source;
    if(at>=order.size() || order.stream().anyMatch(n->n<0 || n>=rows.length()))at=-1;
  }
  private String key(int id){return rows.optJSONObject(id).optString("title");}
  private int state(int id){return prefs.getInt(key(id),0);}
  private void start(String name,List<Integer> numbers){
    order.clear();order.addAll(numbers);
    order.sort(Comparator.comparingInt(this::state));
    group=name;newQuestion(0);
  }
  private void newQuestion(int pos){
    at=pos;choice=-1;swapped=java.util.concurrent.ThreadLocalRandom.current().nextBoolean();
    a.show("errors");
  }
  boolean back(){if(at<0)return false;newQuestion(-1);return true;}
  void render(){
    try{load();if(at<0)index();else question();}catch(Exception error){a.fail(error);}
  }
  private void index(){
    ArrayList<Integer> mistakes=new ArrayList<>();int known=0;
    for(int i=0;i<rows.length();i++){int status=state(i);if(status<0)mistakes.add(i);else if(status>0)known++;}
    a.gap(a.body,10);
    a.add(a.body,a.txt("辨对了 "+known+" / "+rows.length()+" 处",19,PaperActivity.ink,true),-2);
    a.gap(a.body,5);a.add(a.body,a.txt("每组先练上次选错的句子。",14,PaperActivity.muted,false),-2);
    if(!mistakes.isEmpty()){
      a.gap(a.body,10);a.add(a.body,a.action("回练错题  ·  "+mistakes.size(),0,true,()->start("错题",mistakes)),-2);
    }
    LinearLayout side=a.secondary();int g=0;
    for(Map.Entry<String,List<Integer>> entry:groups.entrySet()){
      String title=entry.getKey();List<Integer> ids=entry.getValue();
      int passed=0;for(int id:ids)if(state(id)>0)passed++;
      LinearLayout target=g<5?a.body:side;
      if(g==0||g==5)a.gap(target,10);
      LinearLayout button=a.box(false);button.setGravity(Gravity.CENTER_VERTICAL);
      a.click(button,0,9,0,()->start(title,ids));button.setContentDescription(title);
      a.pad(button,5,8,5,8);button.setMinimumHeight(a.dp(40));
      TextView n=a.serif(String.format(Locale.ROOT,"%02d",g+1),17,PaperActivity.pigments[g%5]);
      button.addView(n,a.dp(36),-2);
      LinearLayout column=a.box(true);a.wide(button,column);
      a.add(column,a.txt(title,16,PaperActivity.ink,true),-2);a.gap(column,2);
      a.add(column,a.txt(key(ids.get(0))+"、"+key(ids.get(1)),12,PaperActivity.muted,false),-2);
      button.addView(a.txt(passed+" / "+ids.size()+"  ›",13,PaperActivity.blue,true));
      a.add(target,button,-2);a.rule(target);g++;
    }
  }
  private void select(boolean right){
    if(choice!=-1)return;
    choice=right?1:0;
    prefs.edit().putInt(key(order.get(at)),right?1:-1).apply();
    a.show("errors");
  }
  private CharSequence emphasize(String good,String bad){
    int first=0, end=good.length(), badEnd=bad.length();
    while(first<end && first<badEnd && good.charAt(first)==bad.charAt(first))first++;
    while(end>first && badEnd>first && good.charAt(end-1)==bad.charAt(badEnd-1)){end--;badEnd--;}
    while(first>0 && good.charAt(first-1)!=' ')first--;
    while(end<good.length() && good.charAt(end)!=' ')end++;
    SpannableString text=new SpannableString(good);
    if(first<end)text.setSpan(new ForegroundColorSpan(PaperActivity.blue),first,end,33);
    return text;
  }
  private void question()throws JSONException{
    JSONObject row=rows.getJSONObject(order.get(at));
    String ru=row.getString("ru"),wrong=row.getString("wrong");
    a.gap(a.body,14);
    a.add(a.body,a.txt(group+"      "+(at+1)+" / "+order.size(),14,PaperActivity.blue,true),-2);a.gap(a.body,13);
    a.add(a.body,a.txt(row.getString("zh"),20,PaperActivity.ink,true),-2);a.gap(a.body,8);
    a.add(a.body,a.txt("下面哪句表达了这个意思？",14,PaperActivity.muted,false),-2);
    for(int i=0;i<2;i++){
      boolean right=(i==0)!=swapped;
      TextView line=a.serif(right?ru:wrong,19,PaperActivity.ink);
      line.setContentDescription(right?ru:wrong);
      a.pad(line,15,12,15,12);line.setMinHeight(a.dp(40));a.gap(a.body,10);
      if(choice<0)a.click(line,PaperActivity.white,13,PaperActivity.line,()->select(right));
      else{
        line.setBackground(a.surface(right?PaperActivity.white:PaperActivity.paper,2,right?PaperActivity.blue:PaperActivity.line));
        if(right)line.setText(emphasize(ru,wrong));
        else line.setTextColor(PaperActivity.muted);
      }
      a.add(a.body,line,-2);
    }
    if(choice==-1)return;
    LinearLayout notes=a.secondary();
    a.gap(notes,16);a.add(notes,a.txt((choice==1?"答对了  ·  ":"再看一眼  ·  ")+row.getString("title"),17,
            choice==1?PaperActivity.blue:PaperActivity.hot,true),-2);
    a.gap(notes,9);a.add(notes,a.txt(row.getString("why"),16,PaperActivity.ink,false),-2);
    if(!row.getString("group").equals("重音辨义")){
      a.gap(notes,12);a.add(notes,a.action("听正确例句",R.drawable.s_audio,false,()->a.voice.playExtracted(ru)),-2);
    }
    a.gap(notes,12);boolean last=at+1==order.size();
    a.add(notes,a.action(last?"完成这组":"下一题",R.drawable.s_arrow,true,()->newQuestion(last?-1:at+1)),-2);
  }
}
