package studio.tingye.reader;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

abstract class PaperActivity extends Activity {
  static final int paper=0xffeceef0, panel=0xfff4f5f6, ink=0xff1f2328,
      blue=0xff1f5fa8, muted=0xff6b7280, line=0xffc3c7cc, white=0xffffffff, hot=ink;
  static final int[] pigments={blue,ink,blue,muted,ink};
  static final int[] stocks={panel,panel,panel,panel,panel};
  LinearLayout shell, body, bar, nav;
  private LinearLayout root;
  private final FrostPane frost=new FrostPane();
  boolean frosted;
  int chrome(){return frosted?0xcaf4f5f6:panel;}
  FrameLayout stage;
  private View directory;
  String header;
  static final String[] TAB_IDS = {"desk", "home", "shelf", "search", "atlas"};
  static final android.view.animation.LinearInterpolator SETTLE=new android.view.animation.LinearInterpolator();
  ScrollView scroll;
  ScrollView sideScroll;
  LinearLayout sideBody;
  private LinearLayout workspace;
  int place;

  boolean tablet() { return getResources().getConfiguration().screenWidthDp>=600; }

  /** Open a second reading column only when both columns remain comfortable to read. */
  LinearLayout secondary() {
    if(getResources().getConfiguration().screenWidthDp<840)return body;
    scroll.setFillViewport(true);
    sideScroll.setFillViewport(true);
    sideScroll.setVisibility(View.VISIBLE);
    return sideBody;
  }

  void touchAction(View v, Runnable action) {
    if(v.getBackground()==null)v.setBackground(TideControls.button(this,false,true));
    v.setFocusable(true);
    v.setOnClickListener(
        x -> {
          if(!x.isEnabled())return;
          x.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
          onContentAction();
          action.run();
        });
  }

  void onContentAction() {}

  void nextStudyScenery() {}
  void finishTheme(String screen) {
    if(this instanceof WordActivity)Workbench.finish((WordActivity)this,workspace,header);
  }
  void scenicCard(View card) {card.setBackground(surface(white,2,line));}
  void scenicDock(View v) {v.setBackgroundColor(panel);}
  void joinedGlass(View v,boolean primary){v.setBackground(TideControls.button(this,primary,false));}
  void glass(View v, boolean primary,Runnable run){joinedGlass(v,primary);touchAction(v,run);}
  void arrive(View v,int duration){v.setAlpha(1f);}

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    getWindow().setStatusBarColor(paper);
    getWindow().setNavigationBarColor(paper);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
  }

  int dp(float x) {
    return Math.round(x * getResources().getDisplayMetrics().density);
  }

  LinearLayout box(boolean vertical) {
    return box(vertical,0);
  }

  LinearLayout box(boolean vertical,int clippedRadius) {
    LinearLayout v=new LinearLayout(this) {
      @Override public void onViewAdded(View child) {
        super.onViewAdded(child);
        TideControls.style(child);
      }
    };
    v.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
    if (!vertical) { v.setBaselineAligned(false); v.setGravity(Gravity.CENTER_VERTICAL); }
    return v;
  }

  @Override protected void onDestroy(){frost.close();super.onDestroy();}

  void pad(View v, int l, int t, int r, int b) {
    v.setPadding(dp(l), dp(t), dp(r), dp(b));
  }

  Drawable surface(int color, int radius, int edge) {
    return TideControls.surface(this,color,color,radius,edge);
  }

  void click(View v, int color, int radius, int edge, Runnable run) {
    v.setBackground(TideControls.button(this,color==blue||edge==blue,color==0));
    touchAction(v, run);
    v.setFocusable(true);
  }

  TextView txt(String s, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setText(Workbench.typeset(s));
    t.setTextSize(size>=19?16:size>=16?14:Math.max(11,size==15?14:size));
    t.setTextColor(TideControls.tone(color));
    t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
    t.setIncludeFontPadding(false);
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }

  TextView serif(String s, int size, int color) {
    TextView t = txt(s, size, color, false);

    return t;
  }

  void add(LinearLayout p, View v, int height) {
    boolean toolbarAction = "compact.action".equals(v.getTag()) && (p==body||p==sideBody) && tablet();
    if(height>=44 && height<=64 && (v.isClickable() || v instanceof EditText))height=40;
    p.addView(v, new LinearLayout.LayoutParams(toolbarAction?-2:-1, height < 0 ? height : dp(height)));
  }

  void wide(LinearLayout p, View v) {
    p.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
  }

  void gap(LinearLayout p, int n) {
    n=Math.max(4,Math.min(12,Math.round(n/4f)*4));
    View v = new View(this);
    p.addView(
        v,
        new LinearLayout.LayoutParams(
            p.getOrientation() == LinearLayout.VERTICAL ? 1 : dp(n),
            p.getOrientation() == LinearLayout.VERTICAL ? dp(n) : 1));
  }

  void rule(LinearLayout p) {
    View v = new View(this);
    v.setBackgroundColor(line);
    p.addView(v, new LinearLayout.LayoutParams(-1, 1));
  }

  ImageView icon(int glyph, int color) {
    ImageView i = new ImageView(this);
    i.setImageResource(glyph);
    i.setColorFilter(TideControls.tone(color));
    i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    return i;
  }

  void sym(LinearLayout row, int glyph, int color, int size) {
    row.addView(icon(glyph, color), new LinearLayout.LayoutParams(dp(size), dp(size)));
  }

  View action(String label, int glyph, boolean primary, Runnable run) {
    LinearLayout v = box(false);
    v.setTag("compact.action");
    v.setMinimumHeight(dp(36));
    v.setGravity(Gravity.CENTER);
    glass(v,primary,run);
    pad(v,8,4,8,4);
    if(glyph!=0){sym(v,glyph,primary?blue:ink,18);gap(v,8);}
    TextView caption=txt(label,13,primary?blue:ink,primary);
    caption.setGravity(Gravity.CENTER);
    v.addView(caption,new LinearLayout.LayoutParams(-2,-2));
    v.setContentDescription(label);
    return v;
  }

  ImageButton iconButton(int glyph, String label, Runnable run) {
    ImageButton b = new ImageButton(this);
    b.setImageResource(glyph);
    b.setColorFilter(ink);
    b.setScaleType(ImageView.ScaleType.FIT_CENTER);
    pad(b,6,6,6,6);
    b.setContentDescription(label);
    glass(b, false, run);
    return b;
  }

  void title(String label, String aux) {
    gap(body, 12);
    add(body, txt(label, 25, ink, true), -2);
    if (!aux.isEmpty()) {
      gap(body, 5);
      add(body, txt(aux, 14, muted, false), -2);
    }
    gap(body, 12);
  }

  void section(String left, String right) {
    section(body, left, right);
  }

  void section(LinearLayout host, String left, String right) {
    if(host.getChildCount()>0)gap(host, 8);
    LinearLayout r = box(false);r.setMinimumHeight(dp(32));r.setBackgroundColor(paper);pad(r,8,0,8,0);
    wide(r, txt(left, 13, ink, true));
    r.addView(txt(right, 12, muted, false));
    add(host, r, -2);
    rule(host);
  }

  void row(LinearLayout p, String name, String desc, int glyph, Runnable open) {
    LinearLayout r = box(false);
    click(r, 0, 0, 0, open);
    pad(r,8,4,8,4);
    r.setMinimumHeight(dp(desc.isEmpty()?36:40));
    r.setGravity(Gravity.CENTER_VERTICAL);
    if(glyph!=R.drawable.s_arrow) {
      sym(r, glyph, ink, 20);
      gap(r, 8);
    }
    LinearLayout stack = box(true);
    add(stack, txt(name, 13, ink, false), -2);
    if (!desc.isEmpty()) {
      
      add(stack, txt(desc, 12, muted, false), -2);
    }
    wide(r, stack);
    sym(r, R.drawable.s_arrow, muted, 16);
    add(p, r, -2);
    rule(p);
  }

  void layout(String name, boolean back, Runnable backFn, Runnable capture) {
    frosted=!name.isEmpty() && this instanceof WordActivity && !"course".equals(((WordActivity)this).screen)
                && FrostPane.enabled(this);
    if (root == null) {
      root = box(true);
      FrameLayout layers = new FrameLayout(this);
      layers.setBackgroundColor(paper);
      layers.addView(frost.attach(this),new FrameLayout.LayoutParams(-1,-1));
      layers.addView(root,new FrameLayout.LayoutParams(-1,-1));
      stage = new FrameLayout(this);
      root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));
      setContentView(layers);
    }
    frost.show(this,frosted);
    closeDirectory();
    header=name;
    if (shell != null) {
      if (shell.getVisibility() != View.INVISIBLE) stage.removeView(shell);
    }
    shell = box(true);
    shell.setBackgroundColor(Color.TRANSPARENT);
    shell.setFocusableInTouchMode(true);
    stage.addView(shell, new FrameLayout.LayoutParams(-1, -1));
    bar=box(false);pad(bar,8,0,8,0);bar.setBackgroundColor(chrome());
    add(shell,bar,44);
    if(back){
      bar.addView(iconButton(R.drawable.s_back,"返回",backFn),dp(36),dp(36));gap(bar,8);
    } else if(!docked() && this instanceof WordActivity){
      bar.addView(iconButton(R.drawable.s_tree,"目录",()->{
        if(!closeDirectory() && ((WordActivity)this).data!=null)directory=Workbench.drawer((WordActivity)this);
      }),dp(36),dp(36));gap(bar,8);
    }
    if(!back && !docked() && bar.getChildCount()>0)bar.getChildAt(0).setTag("directory.open");
    TextView heading=txt(name.equals("学习")?"学习工作台":name,19,ink,true);
    heading.setSingleLine();heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
    wide(bar,heading);
    if(capture!=null)bar.addView(iconButton(R.drawable.s_camera,"拍照取词",capture),dp(36),dp(36));
    rule(shell);
    scroll = new ScrollView(this);
    scroll.setFillViewport(false);
    scroll.setVerticalScrollBarEnabled(false);
    FrameLayout readingArea=new FrameLayout(this);
    shell.addView(readingArea,new LinearLayout.LayoutParams(-1,0,1));
    workspace=box(false);
    workspace.setGravity(Gravity.TOP);
    int width=getResources().getConfiguration().screenWidthDp;
    readingArea.setBackgroundColor(frosted?0xd3ffffff:white);
    FrameLayout.LayoutParams columns=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER_HORIZONTAL);
    readingArea.addView(workspace,columns);
    workspace.addView(scroll,new LinearLayout.LayoutParams(0,-1,1));
    body = box(true);
    int gutter=12;
    pad(body,gutter,8,gutter,16);
    FrameLayout.LayoutParams sheet=new FrameLayout.LayoutParams(-1,-2);
    scroll.addView(body,sheet);
    sideScroll=new ScrollView(this);
    sideScroll.setBackgroundColor(frosted?0x99f4f5f6:panel);
    sideBody=box(true);
    pad(sideBody,gutter,8,gutter,16);
    FrameLayout.LayoutParams sideSheet=new FrameLayout.LayoutParams(-1,-2);
    sideScroll.addView(sideBody,sideSheet);
    workspace.addView(sideScroll,new LinearLayout.LayoutParams(0,-1,1f));
    sideScroll.setVisibility(View.GONE);
  }

  static int tabIndex(String id) {
    return java.util.Arrays.asList(TAB_IDS).indexOf(id);
  }

  boolean docked(){return getResources().getConfiguration().screenWidthDp>=840;}
  boolean closeDirectory(){
    if(directory==null)return false;
    stage.removeView(directory);directory=null;
    shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    shell.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
    View trigger=bar.findViewWithTag("directory.open");
    if(trigger!=null && !trigger.isInTouchMode())trigger.requestFocus();
    return true;
  }
  void showTabs(boolean visible){if(nav!=null)nav.setVisibility(visible?View.VISIBLE:View.GONE);}
  void tabs(String current,java.util.function.Consumer<String> select){
    nav=box(false);nav.setBackgroundColor(frosted?0xcfeceef0:paper);
    String owner=current;
    if(tabIndex(current)<0){
      if(current.equals("bookwords")||current.equals("library"))owner="shelf";
      else if(current.equals("detail")||current.equals(StudyText.PAGE))owner="search";
      else if(current.equals("life")||current.equals("errors")||current.equals("role_chat")||StudyDesk.module(current)>=0)owner="desk";
      else owner="atlas";
    }
    String[] names={"学习","斩词","词库","搜词","我的"};
    for(int i=0;i<names.length;i++){
      String id=TAB_IDS[i];boolean active=id.equals(owner);
      LinearLayout tab=box(true);
      tab.setGravity(Gravity.CENTER);
      TextView label=txt(names[i],13,active?blue:ink,active);
      label.setGravity(Gravity.CENTER);
      tab.addView(label,new LinearLayout.LayoutParams(-1,0,1));
      View edge=new View(this);edge.setBackgroundColor(active?blue:line);
      tab.addView(edge,-1,dp(2));
      if(!active){edge.setBackground(new android.graphics.drawable.InsetDrawable(new ColorDrawable(line),0,dp(2)-1,0,0));}
      tab.setContentDescription(names[i]);tab.setSelected(active);
      touchAction(tab,()->{if(!id.equals(current))select.accept(id);});
      tab.setBackground(TideControls.navigation(this,false));
      nav.addView(tab,new LinearLayout.LayoutParams(docked()?dp(88):0,-1,docked()?0:1));
    }
    shell.addView(nav,2,new LinearLayout.LayoutParams(-1,dp(36)));
  }
}
