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
    if(a.frosted){Journal.band(a,p,left,right);return;}
    LinearLayout r=a.box(false);r.setBackgroundColor(paper);a.pad(r,8,0,8,0);
    r.setMinimumHeight(a.dp(32));a.pad(r,8,4,8,4);
    a.wide(r,a.txt(left,13,ink,true));
    if(!right.isEmpty()){a.gap(r,8);r.addView(cell(a,right,12,muted,false));}
    a.add(p,r,-2);a.rule(p);
  }
  static LinearLayout lineItem(WordActivity a,LinearLayout p,int icon,String name,String value,Runnable action){
    if(a.frosted)return Journal.item(a,p,icon,name,value,action,false);
    LinearLayout r=a.box(false);a.pad(r,8,0,8,0);
    if(icon!=0){a.sym(r,icon,ink,20);a.gap(r,8);}
    r.setMinimumHeight(a.dp(36));a.pad(r,8,4,8,4);
    a.wide(r,a.txt(name,13,ink,false));
    if(!value.isEmpty()){a.gap(r,8);r.addView(cell(a,value,12,muted,false));}
    if(action!=null){
      r.setContentDescription(name);a.touchAction(r,action);
      if(icon==0){a.gap(r,8);a.sym(r,R.drawable.s_arrow,muted,14);}
    }
    a.add(p,r,-2);a.rule(p);return r;
  }
  private static String branch(String page){
    switch(page){
      case "bookwords":case "library":return "shelf";
      case StudyText.PAGE:case "detail":return "search";
      case "quotes":case "portrait":case "keepsakes":case "recent":case "assistant":return "atlas";
      case "updates":case "reminder_settings":case "ai_settings":case "credits":return "settings";
      case "lab":return "home";
      default:return page;
    }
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
      String id=branches[i][1];boolean current=id.equals(branch(a.screen));
      LinearLayout item=a.box(false);a.pad(item,12,0,8,0);
      a.sym(item,glyphs[i],current?blue:ink,20);a.gap(item,8);
      a.wide(item,cell(a,branches[i][0],13,current?blue:ink,current));
      a.touchAction(item,()->{
        if(id.equals(a.screen)){a.closeDirectory();return;}
        int mod=StudyDesk.module(id);
        if(mod>=0)a.desk.open(mod);else a.show(id);
      });
      item.setSelected(current);item.setBackground(TideControls.navigation(a,true));a.add(p,item,32);
    }
    return p;
  }
  static View drawer(WordActivity a){
    FrameLayout cover=new FrameLayout(a);cover.setBackgroundColor(0x331f2328);cover.setOnClickListener(v->a.closeDirectory());
    ScrollView pane=new ScrollView(a);pane.setBackgroundColor(panel);pane.addView(tree(a));
    cover.addView(pane,a.dp(200),-1);
    View border=new View(a);border.setBackgroundColor(line);
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(1,-1);lp.leftMargin=a.dp(200);
    cover.addView(border,lp);a.stage.addView(cover,-1,-1);
    a.shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    a.shell.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    a.shell.clearFocus();
    cover.setTag("directory.overlay");
    pane.setFocusableInTouchMode(true);pane.requestFocus();
    return cover;
  }
  private static void command(WordActivity a,int icon,String label,Runnable run){
    LinearLayout button=a.box(false);a.pad(button,8,0,8,0);button.setGravity(Gravity.CENTER);a.sym(button,icon,ink,18);a.gap(button,4);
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
      command(a,R.drawable.s_chat,"对话",()->a.show("role_chat"));
      if(a.getResources().getConfiguration().screenWidthDp>=360)command(a,R.drawable.s_clock,"记录",()->a.show("recent"));
    }
    if(!a.screen.equals("settings")&&!a.screen.equals("home")){
      a.gap(a.bar,8);
      a.bar.addView(a.iconButton(R.drawable.s_gear,"设置",()->a.show("settings")),a.dp(36),a.dp(36));
    }
    if(a.docked()){
      ScrollView tree=new ScrollView(a);tree.addView(tree(a));tree.setBackgroundColor(panel);
      w.addView(tree,0,new LinearLayout.LayoutParams(a.dp(168),-1));split(a,w,1);
      if(a.sideScroll.getVisibility()!=View.VISIBLE){
        a.sideScroll.setVisibility(View.VISIBLE);
        a.sideScroll.setLayoutParams(new LinearLayout.LayoutParams(a.dp(248),-1));
        LinearLayout p=a.sideBody;a.pad(p,12,8,12,8);
        band(a,p,"属性",title);
        lineItem(a,p,0,"已完成关卡",a.getPreferences(0).getInt("course.completed",0)+" / 36",null);
        lineItem(a,p,0,"新词目标",a.data.goal+" 词 / 日",null);
        lineItem(a,p,0,"今日已学",a.data.todayCount()+" 次",null);
        lineItem(a,p,0,"待复习",a.data.due()+" 词",null);
        a.gap(p,12);band(a,p,"相关操作","");
        lineItem(a,p,R.drawable.s_clock,"最近练过","",()->a.show("recent"));
        lineItem(a,p,R.drawable.s_curve,"记忆曲线","",()->a.show("memory"));
        lineItem(a,p,R.drawable.s_camera,"拍照取词","",a::photoMenu);
        lineItem(a,p,R.drawable.s_audio,"发音入门","",a::openPronunciation);
      }
      split(a,w,w.indexOfChild(a.sideScroll));
      toggle(a,tree,w.getChildAt(1),"目录","tree");
      toggle(a,a.sideScroll,w.getChildAt(w.indexOfChild(a.sideScroll)-1),"属性","properties");
    }
    a.rule(a.shell);
    LinearLayout status=a.box(false);status.setBackgroundColor(a.chrome());
    TextView progress=cell(a,"",11,ink,false);progress.setTag("workbench.status");
    a.pad(progress,8,0,8,0);a.wide(status,progress);
    split(a,status,status.getChildCount());
    TextView network=cell(a,"离线",11,ink,false);
    network.setTag("workbench.offline");
    network.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    a.pad(network,4,0,4,0);status.addView(network);
    network.setVisibility(a.feedback.offline()?View.VISIBLE:View.GONE);
    TextView count=cell(a,"新词 "+a.data.todayNew()+"/"+a.data.goal,11,ink,false);
    count.setTag("workbench.goal");a.pad(count,8,0,8,0);status.addView(count);
    split(a,status,status.getChildCount());
    boolean compact=a.getResources().getConfiguration().screenWidthDp<360 ||
        a.getResources().getConfiguration().fontScale>1.15f;
    TextView version=cell(a,(compact?"v":"词汐 ")+BuildConfig.VERSION_NAME,11,muted,false);
    version.setTag("workbench.version");
    a.pad(version,8,0,8,0);status.addView(version);a.add(a.shell,status,24);
    updateStatus(a,progress);
  }
  private static void toggle(WordActivity a,View pane,View separator,String name,String tag){
    TextView button=a.txt("收起"+name,12,ink,false);
    button.setGravity(Gravity.CENTER);button.setTag("toggle."+tag);
    a.pad(button,8,0,8,0);
    a.touchAction(button,()->{
      boolean hide=pane.getVisibility()==View.VISIBLE;
      if(hide && pane.hasFocus()){
        pane.clearFocus();
        if(!button.isInTouchMode())button.requestFocus();
      }
      pane.setVisibility(hide?View.GONE:View.VISIBLE);
      separator.setVisibility(pane.getVisibility());
      button.setText((hide?"展开":"收起")+name);
      button.setSelected(hide);
      button.setContentDescription(button.getText());
    });
    button.setContentDescription(button.getText());
    a.gap(a.bar,8);a.bar.addView(button,-2,a.dp(32));
  }
  private static void updateStatus(WordActivity a,TextView t){
    // A late dictionary/network callback must not overwrite the active state.
    if(a.shell.findViewWithTag("state.page")!=null)return;
    String task=a.screen.equals("desk")?"已过关 "+a.getPreferences(0).getInt("course.completed",0)+"/36":a.header;
    if(a.screen.equals("home") && a.data.session.active())
      task="本轮 "+(a.data.session.index+1)+"/"+a.data.session.queue.size();
    if(a.screen.equals("home")&&a.reviewingPrevious())task="回看已练词";
    if(a.screen.equals("role_chat"))task=a.chatStatus();
    if(StudyDesk.module(a.screen)>=0)task=a.desk.taskLabel(a.screen);
    t.setText(typeset(task.replaceAll(" {2,}"," ")));
    TextView goal=a.shell.findViewWithTag("workbench.goal");
    if(goal!=null)goal.setText(typeset("新词 "+a.data.todayNew()+"/"+a.data.goal));
  }
  static void refresh(WordActivity a){
    TextView t=a.shell.findViewWithTag("workbench.status");
    if(t!=null)updateStatus(a,t);
  }
}
