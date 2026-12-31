package studio.tingye.reader;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.*;
import static studio.tingye.reader.Atelier.*;

/** Keep native checked/gesture/accessibility semantics while drawing a visible track and mark. */
final class LakeControls {
    private static final int[][] STATES = {
        {-android.R.attr.state_enabled}, {android.R.attr.state_checked,android.R.attr.state_pressed},
        {android.R.attr.state_checked},{android.R.attr.state_pressed},{}
    };
    private static StateListDrawable material(Context c,int w,int h,int[] fill,int[] border){
        StateListDrawable states=new StateListDrawable();
        for(int k=0;k<STATES.length;k++){
            GradientDrawable d=new GradientDrawable();
            d.setSize(px(c,w),px(c,h));
            d.setCornerRadius(px(c,h)*.5f);
            d.setColor(fill[k]);
            d.setStroke(Math.max(1,Math.round(c.getResources().getDisplayMetrics().density*.85f)),border[k]);
            states.addState(STATES[k],d);
        }
        return states;
    }
    static void slider(Switch s){
        Context c=s.getContext();
        s.setBackground(null);s.setShowText(false);s.setThumbTintList(null);s.setTrackTintList(null);
        s.setSplitTrack(false);s.setSwitchMinWidth(px(c,46));s.setSwitchPadding(0);
        int[] whites={0xffeff3f0,0xffd4f9f1,0xffffffff,0xffe6f8f4,0xfffefefa};
        int[] rim={0x60889c9b,0x888bc9be,0xffeaf9f5,0xff97b1ab,0xff93aaa8};
        Drawable gem=material(c,24,24,whites,rim);
        s.setThumbDrawable(new InsetDrawable(gem,px(c,2)));
        s.setTrackDrawable(material(c,46,28,
            new int[]{0x80597777,0xff00494c,0xff08716e,0xff99aca9,0xffb5c4c1},
            new int[]{0x50ffffff,0xff045860,0xff005450,0xff567a74,0xff819693}));
    }
    static void check(CheckBox b){
        if(b.getButtonDrawable() instanceof Mark)return;
        boolean label=b.length()!=0;
        b.setButtonTintList(null);b.setButtonDrawable(new Mark(b,label));b.setMinHeight(px(b.getContext(),46));
        if(label){
            b.setBackground(button(b.getContext(),false,false));b.setTextSize(14);b.setTextColor(INK);
            b.setPadding(px(b.getContext(),6),0,px(b.getContext(),10),0);
        }else b.setBackground(null);
    }
    private static final class Mark extends Drawable {
        private final CheckBox target;
        private final boolean label;
        private final float unit;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path tick=new Path();
        private int opacity=255;
        Mark(CheckBox box,boolean label){
            this.target=box;this.label=label;unit=box.getResources().getDisplayMetrics().density;
            tick.moveTo(-5.3f,0);tick.lineTo(-1.35f,3.9f);tick.lineTo(5.7f,-4.1f);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        }
        public boolean isStateful(){return true;}
        protected boolean onStateChange(int[] state){invalidateSelf();return true;}
        public int getIntrinsicWidth(){return Math.round(unit*(label?36:24));}
        public int getIntrinsicHeight(){return Math.round(unit*24);}
        public void draw(Canvas c){
            int save=c.save();
            c.translate(label?getBounds().exactCenterX():target.getWidth()*.5f,getBounds().exactCenterY());
            c.scale(unit,unit);
            boolean on=target.isChecked(),down=target.isPressed();
            int alpha=target.isEnabled()?opacity:opacity/2;
            p.setStyle(Paint.Style.FILL);p.setColor(on?PINE:down?0xffc1e8db:0xfff9fcf8);p.setAlpha(alpha);
            c.drawCircle(0,0,10.3f,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.25f);p.setColor(on?PINE:0xff547978);p.setAlpha(alpha);
            c.drawCircle(0,0,10.3f,p);
            if(on){
                p.setStrokeWidth(2.2f);p.setColor(Color.WHITE);p.setAlpha(alpha);c.drawPath(tick,p);
            }
            if(target.isFocused()||down){
                p.setStrokeWidth(1.1f);p.setColor(PINE);p.setAlpha(alpha);c.drawCircle(0,0,13,p);
            }
            c.restoreToCount(save);
        }
        public void setAlpha(int n){opacity=n;invalidateSelf();}
        public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
