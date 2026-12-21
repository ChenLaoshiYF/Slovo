package studio.tingye.reader;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

/** A dedicated search surface. Its baseline is tied to the window, not the scroll position. */
final class FocusedLookup extends FrameLayout {
  final WordActivity a;
  final EditText field;
  private final LinearLayout area, suggestions, entry;
  private final TextView clear;
  private int generation;
  private int fullHeight;
  private final int[] origin = new int[2];
  private final int initialWidth;
  private final ScrollView list;
  private boolean start=true;
  private final Runnable refresh=this::search;

  FocusedLookup(WordActivity activity,View source,String draft,Runnable cancel, Runnable submit) {
    super(activity);a=activity;
    source.getLocationInWindow(origin);
    initialWidth=source.getWidth();
    fullHeight=a.stage.getHeight();
    setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        new int[]{0xe1ecf3ee,0xf0f6f5ee,0xe0edf0e8}));
    area=a.box(true);
    addView(area,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
    list=new ScrollView(a);
    list.setFillViewport(true);
    list.setVerticalScrollBarEnabled(false);
    LinearLayout align=a.box(true);align.setGravity(Gravity.BOTTOM);
    suggestions=a.box(true);
    suggestions.setContentDescription("关键词提示");
    a.add(align,suggestions,-2);
    list.addView(align,-1,-2);
    area.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    a.gap(area,6);
    entry=a.box(false);
    entry.setGravity(Gravity.CENTER_VERTICAL);
    entry.setBackground(a.surface(0xfffefefa,19,0xff97b5a9));
    entry.setElevation(a.dp(3));a.pad(entry,0,3,4,3);
    entry.addView(a.iconButton(R.drawable.s_back,"收起查询书框",cancel),a.dp(48),a.dp(48));
    field=new EditText(a);
    field.setContentDescription("搜索框");
    field.setTextSize(16);field.setSingleLine();field.setHint("俄语、中文或问题");
    field.setHintTextColor(0xff64756f);field.setTextColor(PaperActivity.ink);
    field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    field.setBackground(null);field.setMinHeight(a.dp(48));
    field.setText(draft);field.setSelection(draft.length());
    field.setOnEditorActionListener((v,id,e)->{
      if(id!=EditorInfo.IME_ACTION_SEARCH && (e==null || e.getKeyCode()!=KeyEvent.KEYCODE_ENTER || e.getAction()!=KeyEvent.ACTION_DOWN))return false;
      submit.run();return true;
    });
    a.wide(entry,field);
    clear=a.txt("×",23,PaperActivity.muted,false);clear.setGravity(Gravity.CENTER);
    clear.setContentDescription("清空输入");a.touchAction(clear,()->field.setText(""));
    entry.addView(clear,a.dp(48),a.dp(48));
    entry.addView(a.iconButton(R.drawable.s_search,"查单词",submit),a.dp(48),a.dp(48));
    TextView ask=a.txt("问 AI",14,0xfff7fcf8,true);
    ask.setGravity(Gravity.CENTER);a.pad(ask,9,0,9,0);ask.setMinHeight(a.dp(48));
    a.click(ask,PaperActivity.blue,15,0,()->a.askFromDesk(field));
    entry.addView(ask);
    a.add(area,entry,-2);
    field.addTextChangedListener(new TextWatcher(){
      public void beforeTextChanged(CharSequence s,int st,int count,int after){}
      public void onTextChanged(CharSequence s,int st,int before,int count){}
      public void afterTextChanged(Editable value){changed();}
    });
    changed();
  }
  void present(){
    a.showTabs(false);
    for(int i=0;i<a.shell.getChildCount();i++)a.shell.getChildAt(i).setVisibility(GONE);
    a.shell.addView(this,-1,-1);
    a.body=area;
    field.requestFocus();
    field.post(()->{
      if(!isAttachedToWindow()||!field.hasFocus())return;
      ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);
    });
  }
  @Override protected void onMeasure(int ws,int hs){
    int width=MeasureSpec.getSize(ws),height=MeasureSpec.getSize(hs);
    fullHeight=Math.max(fullHeight,height);
    int band=Math.min(width-a.dp(width<a.dp(380)?16:32),a.dp(660));
    int bottom=Math.min(height-a.dp(9),fullHeight/2+a.dp(27));
    // Ignore intrinsic photo dimensions. In landscape keep the edit row above the IME.
    area.measure(MeasureSpec.makeMeasureSpec(Math.max(0,band),MeasureSpec.EXACTLY),
        MeasureSpec.makeMeasureSpec(Math.max(a.dp(60),bottom),MeasureSpec.EXACTLY));
    setMeasuredDimension(width,height);
  }
  @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
    int x=(r-l-area.getMeasuredWidth())/2;
    area.layout(x,0,x+area.getMeasuredWidth(),area.getMeasuredHeight());
    if(!start)return;
    start=false;
    if(initialWidth==0 || !android.animation.ValueAnimator.areAnimatorsEnabled())return;
    int[] pos=new int[2];entry.getLocationInWindow(pos);
    entry.setPivotX(0);entry.setPivotY(0);
    entry.setTranslationY(origin[1]-pos[1]);entry.setTranslationX(origin[0]-pos[0]);
    entry.setScaleX(Math.min(1f,(float)initialWidth/Math.max(1,entry.getWidth())));
    entry.animate().translationY(0).translationX(0).scaleX(1).setDuration(310).setInterpolator(PaperActivity.SETTLE).start();
  }
  private void changed(){
    generation++;
    removeCallbacks(refresh);
    suggestions.removeAllViews();
    clear.setVisibility(field.length()==0 || getResources().getConfiguration().screenWidthDp<380 ? GONE : VISIBLE);
    if(field.getText().toString().trim().length()>0)postDelayed(refresh,85);
  }
  @Override protected void onDetachedFromWindow(){
    generation++;removeCallbacks(refresh);super.onDetachedFromWindow();
  }
  private void search(){
    final int ticket=generation;
    final String query=field.getText().toString().trim();
    if(query.isEmpty() || !isAttachedToWindow())return;
    a.io.execute(()->{
      try{
        List<Lexicon.Word> found=a.lex.search(query,false);
        try{a.topics.suggestTerms(query,found);}catch(java.io.IOException ignored){}
        if(found.isEmpty() && query.length()<45)found=a.lex.closeSpellings(query);
        List<Lexicon.Word> top=new ArrayList<>(found);
        String key=Lexicon.key(query);
        top.sort(Comparator.comparingInt(w->w.k.equals(key)||w.zh.equals(query)?0:a.lex.core.containsKey(w.k)&&w.k.startsWith(key)?1:w.zh.startsWith(query)?2:w.k.startsWith(key)?3:4));
        a.ui.post(()->showRows(ticket,query,top.subList(0,Math.min(4,top.size()))));
      }catch(Exception e){a.ui.post(()->showRows(ticket,query,Collections.emptyList()));}
    });
  }
  private void showRows(int ticket,String query,List<Lexicon.Word> results){
    if(ticket!=generation || !isAttachedToWindow())return;
    suggestions.removeAllViews();
    if(results.isEmpty()){
      TextView ask=a.txt("问老师  ·  "+query,15,PaperActivity.blue,false);
      ask.setMinHeight(a.dp(48));ask.setSingleLine();ask.setEllipsize(TextUtils.TruncateAt.END);
      a.pad(ask,12,0,8,0);a.touchAction(ask,()->a.askFromDesk(field));a.add(suggestions,ask,-2);
    }
    // Closest hit stays beside the keyboard, even when only one result fits.
    for(int i=results.size()-1;i>=0;i--){
      Lexicon.Word word=results.get(i);
      LinearLayout line=a.box(false);line.setGravity(Gravity.CENTER_VERTICAL);
      line.setMinimumHeight(a.dp(48));a.pad(line,9,2,3,2);
      line.setContentDescription("查阅 "+word.ru);
      a.click(line,0x00ffffff,8,0,()->{a.rememberLookup(word);a.open(word,"desk");});
      TextView ru=a.serif(word.ru,18,PaperActivity.ink), zh=a.txt(a.brief(word.zh),13,PaperActivity.muted,false);
      for(TextView cell:new TextView[]{ru,zh}){cell.setSingleLine(true);cell.setEllipsize(TextUtils.TruncateAt.END);a.wide(line,cell);}
      a.pad(ru,0,0,7,0);
      line.addView(a.iconButton(R.drawable.s_audio,"试听 "+word.ru,()->a.voice.play(word.ru)),a.dp(48),a.dp(48));
      a.add(suggestions,line,-2);if(i>0)a.rule(suggestions);
    }
    list.post(()->list.scrollTo(0,Math.max(0,suggestions.getHeight()-list.getHeight())));
  }
}
