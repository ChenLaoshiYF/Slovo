package studio.tingye.reader;

import android.graphics.Typeface;
import android.text.*;
import android.text.style.TypefaceSpan;
import android.view.*;
import android.widget.*;
import java.util.regex.*;
import static studio.tingye.reader.PaperActivity.*;

/** Shared command strip, project explorer and read-only inspector. */
final class Workbench {
  private static final Pattern NUMBER=Pattern.compile("[0-9]+(?:[./:][0-9]+)*");
  static CharSequence typeset(String s){
    if(s==null)return "";
    Matcher m=NUMBER.matcher(s);
    if(!m.find())return s;
    SpannableString text=new SpannableString(s);
    do{text.setSpan(new TypefaceSpan("monospace"),m.start(),m.end(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}while(m.find());
    return text;
  }
  static TextView cell(WordActivity a,String s,int size,int color,boolean bold){
    TextView t=a.txt(s,size,color,bold);
    t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
    return t;
  }
  static void band(WordActivity a,LinearLayout p,String left,String right){
    LinearLayout r=a.box(false);r.setBackgroundColor(paper);a.pad(r,8,0,8,0);
    a.wide(r,cell(a,left,13,ink,true));r.addView(cell(a,right,12,muted,false));
    a.add(p,r,32);a.rule(p);
  }
  static LinearLayout lineItem(WordActivity a,LinearLayout p,int icon,String name,String value,Runnable action){
    LinearLayout r=a.box(false);a.pad(r,8,0,8,0);
    if(icon!=0){a.sym(r,icon,ink,16);a.gap(r,8);}
    a.wide(r,cell(a,name,13,ink,false));
    if(!value.isEmpty())r.addView(cell(a,value,12,muted,false));
    if(action!=null){
      r.setContentDescription(name);a.touchAction(r,action);
      if(icon==0){a.gap(r,8);a.sym(r,R.drawable.s_arrow,muted,14);}
    }
    a.add(p,r,36);a.rule(p);return r;
  }
  private static LinearLayout tree(WordActivity a){
    LinearLayout p=a.box(true);p.setBackgroundColor(panel);
    band(a,p,"项目目录","RU");
    String[][] branches={{"学习工作台","desk"},{"今日斩词","home"},{"词库","shelf"},{"搜词","search"},{"学习记录","atlas"},
      {"俄语闯关","course"},{"听力电台","radio"},{"拼句台","puzzle"},{"格的用法","cases"},{"城市读本","readings"},
      {"俄语对话","role_chat"},{"在俄生活","life"},{"易错辨析","errors"},{"记忆曲线","memory"},{"设置","settings"}};
    int[] glyphs={R.drawable.s_book,R.drawable.s_home,R.drawable.s_shelf,R.drawable.s_search,R.drawable.s_clock,
        R.drawable.desk_route,R.drawable.desk_radio,R.drawable.desk_puzzle,R.drawable.desk_cases,R.drawable.desk_read,
        R.drawable.s_orb,R.drawable.s_book,R.drawable.s_check,R.drawable.s_options,R.drawable.s_gear};
    for(int i=0;i<branches.length;i++){
      if(i==5)band(a,p,"专项练习","");
      if(i==10)band(a,p,"工具","");
      String id=branches[i][1];boolean current=id.equals(a.screen);
      LinearLayout item=a.box(false);a.pad(item,12,0,8,0);
      a.sym(item,glyphs[i],current?blue:muted,16);a.gap(item,8);
      a.wide(item,cell(a,branches[i][0],13,current?blue:ink,current));
      a.touchAction(item,()->{
        if(current){a.closeDirectory();return;}
        int mod=StudyDesk.module(id);
        if(mod>=0)a.desk.open(mod);else a.show(id);
      });
      item.setSelected(current);a.add(p,item,32);
    }
    return p;
  }
  static View drawer(WordActivity a){
    FrameLayout cover=new FrameLayout(a);cover.setOnClickListener(v->a.closeDirectory());
    ScrollView pane=new ScrollView(a);pane.setBackgroundColor(panel);pane.addView(tree(a));
    cover.addView(pane,a.dp(200),-1);
    View border=new View(a);border.setBackgroundColor(line);
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(1,-1);lp.leftMargin=a.dp(200);
    cover.addView(border,lp);a.stage.addView(cover,-1,-1);return cover;
  }
  private static void command(WordActivity a,int icon,String label,Runnable run){
    LinearLayout button=a.box(false);a.pad(button,8,0,8,0);a.sym(button,icon,ink,16);a.gap(button,4);
    button.addView(cell(a,label,12,ink,false));button.setContentDescription(label);
    a.touchAction(button,run);a.bar.addView(button,-2,a.dp(32));
  }
  private static void split(WordActivity a,LinearLayout w,int at){
    View v=new View(a);v.setBackgroundColor(line);w.addView(v,at,new LinearLayout.LayoutParams(1,-1));
  }
  static void finish(WordActivity a,LinearLayout w,String title){
    View old=a.shell.findViewWithTag("workbench.status");
    if(old!=null){updateStatus(a,(TextView)old);return;}
    if(a.screen.equals("desk")){
      command(a,R.drawable.s_orb,"对话",()->a.show("role_chat"));
      if(a.getResources().getConfiguration().screenWidthDp>=360)command(a,R.drawable.s_clock,"记录",()->a.show("recent"));
    }
    if(!a.screen.equals("settings")&&!a.screen.equals("home")){
      a.gap(a.bar,8);
      a.bar.addView(a.iconButton(R.drawable.s_gear,"设置",()->a.show("settings")),a.dp(32),a.dp(32));
    }
    if(a.docked()){
      ScrollView tree=new ScrollView(a);tree.addView(tree(a));tree.setBackgroundColor(panel);
      w.addView(tree,0,new LinearLayout.LayoutParams(a.dp(168),-1));split(a,w,1);
      if(a.sideScroll.getVisibility()!=View.VISIBLE){
        a.sideScroll.setVisibility(View.VISIBLE);
        a.sideScroll.setLayoutParams(new LinearLayout.LayoutParams(a.dp(248),-1));
        LinearLayout p=a.sideBody;a.pad(p,8,8,8,8);
        band(a,p,"属性",title);
        lineItem(a,p,0,"已完成关卡",a.getPreferences(0).getInt("course.completed",0)+" / 36",null);
        lineItem(a,p,0,"新词目标",a.data.goal+" 词 / 日",null);
        lineItem(a,p,0,"今日已学",a.data.todayCount()+" 次",null);
        lineItem(a,p,0,"待复习",a.data.due()+" 词",null);
        a.gap(p,12);band(a,p,"相关操作","");
        lineItem(a,p,R.drawable.s_clock,"最近练过","",()->a.show("recent"));
        lineItem(a,p,R.drawable.s_options,"记忆曲线","",()->a.show("memory"));
        lineItem(a,p,R.drawable.s_camera,"拍照取词","",a::photoMenu);
        lineItem(a,p,R.drawable.s_audio,"发音入门","",a::openPronunciation);
      }
      split(a,w,w.indexOfChild(a.sideScroll));
    }
    a.rule(a.shell);
    LinearLayout status=a.box(false);status.setBackgroundColor(paper);a.pad(status,12,0,12,0);
    TextView progress=cell(a,"",11,ink,false);progress.setTag("workbench.status");a.wide(status,progress);
    updateStatus(a,progress);
    status.addView(cell(a,"词汐  "+BuildConfig.VERSION_NAME,11,muted,false));a.add(a.shell,status,28);
  }
  private static void updateStatus(WordActivity a,TextView t){
    int n=a.getPreferences(0).getInt("course.completed",0);
    t.setText(typeset("关卡 "+n+"/36    |    今日新词 "+a.data.todayNew()+"/"+a.data.goal));
  }
}
