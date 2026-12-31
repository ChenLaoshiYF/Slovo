package studio.tingye.reader;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import static studio.tingye.reader.PaperActivity.*;

/** Window chrome uses physical-pixel borders and never changes the measured bounds on press. */
final class TideControls {
  static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
  static GradientDrawable rect(Context c,int fill,int edge,int curve){
    GradientDrawable d=new GradientDrawable();
    d.setColor(fill);
    if(edge!=0)d.setStroke(1,edge);
    d.setCornerRadius(dp(c,Math.min(3,curve)));
    return d;
  }
  static int tone(int value) {
    if(value==blue||value==ink||value==muted)return value;
    return ink;
  }
  static Drawable surface(Context c,int top,int unused,int radius,int edge) {
    if(Atelier.on(c))return Atelier.paper(c,top==0?0:top==white?Atelier.GLAZE:top==paper?0xb2e7eee6:0xe8fffaf1,
        edge==blue?Atelier.PINE:edge==0?0:Atelier.EDGE,Math.max(19,Math.min(34,radius+11)));
    int fill=top==0?0:top==white||top==-1?white:top==paper?paper:panel;
    return rect(c,fill,edge==blue?blue:edge==0?0:line,radius);
  }
  static Drawable button(Context c,boolean accent,boolean flat) {
    StateListDrawable states=new StateListDrawable();
    if(Atelier.on(c))return Atelier.button(c,accent,flat);
    int radius=flat?0:2;
    states.addState(new int[]{-android.R.attr.state_enabled},rect(c,paper,line,radius));
    states.addState(new int[]{android.R.attr.state_pressed},rect(c,0xffd8dde2,blue,radius));
    states.addState(new int[]{android.R.attr.state_focused},rect(c,white,blue,radius));
    states.addState(new int[]{android.R.attr.state_selected},rect(c,white,blue,radius));
    int base=c instanceof PaperActivity && ((PaperActivity)c).frosted ? 0xcfffffff : white;
    states.addState(new int[]{},rect(c,flat?0:base,accent?blue:flat?0:line,radius));
    return states;
  }
  // Selected navigation is marked on one edge. It is not a push button.
  static Drawable navigation(Context c, boolean rail){
    if(Atelier.on(c))return Atelier.button(c,false,true);
    StateListDrawable states=new StateListDrawable();
    states.addState(new int[]{android.R.attr.state_pressed},rect(c,0xffd8dde2,0,0));
    states.addState(new int[]{android.R.attr.state_focused},rect(c,white,blue,0));
    Drawable selected=rect(c,white,0,0);
    if(rail){
      LayerDrawable layers=new LayerDrawable(new Drawable[]{new ColorDrawable(blue),selected});
      layers.setLayerInset(1,dp(c,3),0,0,0);
      selected=layers;
    }
    states.addState(new int[]{android.R.attr.state_selected},selected);
    states.addState(new int[]{},new ColorDrawable(0));
    return states;
  }
  static void style(View v){
    Context c=v.getContext();
    if(Atelier.on(c)){Atelier.style(v);return;}
    v.setStateListAnimator(null);
    v.setElevation(0);
    if(v instanceof TextView){
      TextView t=(TextView)v;
      t.setShadowLayer(0,0,0,0);
      float size=t.getTextSize()/c.getResources().getDisplayMetrics().scaledDensity;
      if(size>16)t.setTextSize(15);else if(size<11)t.setTextSize(11);
      int fg=tone(t.getCurrentTextColor());
      if(fg==muted && c instanceof PaperActivity && ((PaperActivity)c).frosted)fg=0xff435061;
      t.setTextColor(fg);
      t.setHintTextColor(muted);
      if(v instanceof EditText)t.setTextSize(14);
      if(v instanceof EditText && v.getBackground()!=null)v.setBackground(button(c,false,false));
    }
    if(v instanceof CompoundButton){
      CompoundButton toggle=(CompoundButton)v;
      ColorStateList colors=new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{blue,muted});
      toggle.setButtonTintList(colors);toggle.setBackground(null);
      if(toggle instanceof Switch){
        Switch sw=(Switch)toggle;
        GradientDrawable thumb=rect(c,white,muted,2);thumb.setSize(dp(c,16),dp(c,16));
        GradientDrawable track=rect(c,paper,line,2);track.setSize(dp(c,36),dp(c,16));
        sw.setThumbDrawable(thumb);sw.setTrackDrawable(track);sw.setThumbTintList(colors);
        sw.setTrackTintList(ColorStateList.valueOf(line));sw.setSwitchMinWidth(dp(c,36));
      }
    }
    if(v instanceof SeekBar){
      SeekBar scale=(SeekBar)v;
      scale.setThumbTintList(ColorStateList.valueOf(blue));
      scale.setProgressTintList(ColorStateList.valueOf(blue));
      scale.setProgressBackgroundTintList(ColorStateList.valueOf(line));
    }
    if(v instanceof Spinner){
      Spinner picker=(Spinner)v;
      picker.setElevation(0);picker.setBackground(button(c,false,false));
      picker.setPopupBackgroundDrawable(rect(c,white,line,2));
      picker.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
        if(picker.getSelectedView() instanceof TextView){
          TextView value=(TextView)picker.getSelectedView();
          value.setTextSize(13);value.setTextColor(ink);value.setMinHeight(dp(c,32));
          value.setCompoundDrawablesWithIntrinsicBounds(0,0,R.drawable.s_arrow,0);
        }
      });
    }
  }
  static void dialogButton(Button b,boolean primary){
    b.setBackground(button(b.getContext(),primary,false));
    if(Atelier.on(b.getContext())){
      b.setMinHeight(dp(b.getContext(),48));b.setAllCaps(false);b.setTextSize(14);
      b.setTextColor(primary?Atelier.PINE:Atelier.INK);
      if(b.getText().length()<=6){
        b.setCompoundDrawablesWithIntrinsicBounds(Atelier.object(b.getContext(),primary?Atelier.YES:Atelier.CROSS,18),null,null,null);
        b.setCompoundDrawablePadding(dp(b.getContext(),5));
      }return;
    }
    b.setTextColor(primary?blue:ink);b.setTextSize(13);
    b.setMinHeight(dp(b.getContext(),36));b.setMinimumHeight(dp(b.getContext(),36));
  }
}
