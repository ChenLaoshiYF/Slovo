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
    setBackgroundColor(a.frosted?0xc4fffaf3:PaperActivity.paper);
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
    entry.setBackground(a.surface(PaperActivity.white,2,PaperActivity.line));
    a.pad(entry,0,3,4,3);
    int target=a.dp(a.frosted?48:36);
    entry.addView(a.iconButton(R.drawable.s_back,"收起查询书框",cancel),target,target);
    field=new EditText(a);
    field.setContentDescription("搜索框");
    field.setTextSize(14);field.setSingleLine();field.setHint(a.frosted && getResources().getConfiguration().screenWidthDp<380?"查词或提问":"俄语、中文或问题");
    field.setHintTextColor(PaperActivity.muted);field.setTextColor(PaperActivity.ink);
    field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    field.setBackground(null);field.setMinHeight(a.dp(a.frosted?48:36));
    field.setText(draft);field.setSelection(draft.length());
    field.setOnEditorActionListener((v,id,e)->{
      if(id!=EditorInfo.IME_ACTION_SEARCH && (e==null || e.getKeyCode()!=KeyEvent.KEYCODE_ENTER || e.getAction()!=KeyEvent.ACTION_DOWN))return false;
      submit.run();return true;
    });
    a.wide(entry,field);if(a.frosted)field.setBackground(null);
    clear=a.txt("×",23,PaperActivity.muted,false);clear.setGravity(Gravity.CENTER);
    clear.setContentDescription("清空输入");a.touchAction(clear,()->field.setText(""));
    entry.addView(clear,target,target);
    entry.addView(a.iconButton(R.drawable.s_search,"查单词",submit),target,target);
    TextView ask=a.txt("问 AI",14,PaperActivity.blue,true);
    ask.setGravity(Gravity.CENTER);a.pad(ask,9,0,9,0);ask.setMinHeight(target);ask.setMinimumWidth(target);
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
    if(a.frosted&&Atelier.motion(a)){
      entry.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
        public boolean onPreDraw(){
          entry.getViewTreeObserver().removeOnPreDrawListener(this);
          int[] target=new int[2];entry.getLocationInWindow(target);
          entry.setTranslationY(origin[1]-target[1]);
          entry.animate().translationY(0).setDuration(330).setInterpolator(new android.view.animation.PathInterpolator(.2f,.84f,.18f,1)).start();
          return true;
        }
      });
    }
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
  }
  private void changed(){
    generation++;
    removeCallbacks(refresh);
    suggestions.removeAllViews();
    android.content.res.Configuration c=getResources().getConfiguration();
    boolean room=c.screenWidthDp>=(a.frosted?(c.fontScale<=1.15f?336:366):380);
    clear.setVisibility(field.length()==0 || !room ? GONE : VISIBLE);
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
        java.util.Set<String> lemmas=new java.util.HashSet<>();for(RuIndex.Reading form:a.lex.reference.forms(key))lemmas.add(form.word.k);
        top.sort(Comparator.comparingInt(w->w.k.equals(key)||w.zh.equals(query)||lemmas.contains(w.k)?0:a.lex.core.containsKey(w.k)&&w.k.startsWith(key)?1:w.zh.startsWith(query)?2:w.k.startsWith(key)?3:4));
        a.ui.post(()->showRows(ticket,query,top.subList(0,Math.min(4,top.size()))));
      }catch(Exception e){a.ui.post(()->showRows(ticket,query,Collections.emptyList()));}
    });
  }
  private void showRows(int ticket,String query,List<Lexicon.Word> results){
    if(ticket!=generation || !isAttachedToWindow())return;
    suggestions.removeAllViews();
    if(results.isEmpty()){
      TextView ask=a.txt("问老师  ·  "+query,15,PaperActivity.blue,false);
      ask.setMinHeight(a.dp(a.frosted?48:36));
      a.pad(ask,8,4,8,4);a.touchAction(ask,()->a.askFromDesk(field));a.add(suggestions,ask,-2);
    }
    // Closest hit stays beside the keyboard, even when only one result fits.
    for(int i=results.size()-1;i>=0;i--){
      Lexicon.Word word=results.get(i);
      LinearLayout line=a.box(false);line.setGravity(Gravity.CENTER_VERTICAL);
      line.setMinimumHeight(a.dp(a.frosted?48:36));a.pad(line,8,0,4,0);
      line.setContentDescription("查阅 "+word.ru);
      a.click(line,0,8,0,()->{a.rememberLookup(word);a.open(word,"desk");});
      TextView ru=a.serif(word.ru,18,PaperActivity.ink), zh=a.txt(a.brief(word.zh),13,PaperActivity.muted,false);
      int usable=Math.max(a.dp(72),area.getWidth()-a.dp(a.frosted?72:56));
      float head=ru.getPaint().measureText(word.ru);
      float gloss=zh.getPaint().measureText(zh.getText().toString());
      if(head+gloss>usable || head>usable*0.68f || gloss>usable*.55f){
        LinearLayout pair=a.box(true);
        a.pad(pair,0,4,8,4);a.add(pair,ru,-2);a.add(pair,zh,-2);a.wide(line,pair);
      }else{
        line.addView(ru,new LinearLayout.LayoutParams(Math.max((int)Math.ceil(head),Math.min(usable-(int)Math.ceil(gloss),(int)(usable*.55f))),-2));
        a.gap(line,8);a.wide(line,zh);
      }
      int target=a.dp(a.frosted?48:36);
      line.addView(a.iconButton(R.drawable.s_audio,"试听 "+word.ru,()->a.voice.play(word.ru)),target,target);
      a.add(suggestions,line,-2);if(i>0)a.rule(suggestions);
    }
    list.post(()->list.scrollTo(0,Math.max(0,suggestions.getHeight()-list.getHeight())));
  }
}
