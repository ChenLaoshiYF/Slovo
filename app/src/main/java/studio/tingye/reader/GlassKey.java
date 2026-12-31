package studio.tingye.reader;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;

/** A fixed bottom action takes its colour and refraction from the very same view of the lake. */
final class GlassKey extends Drawable implements View.OnAttachStateChangeListener,View.OnLayoutChangeListener {
    final WordActivity a;
    final View view;
    private final boolean primary;
    private LiquidDock.Optics glass;
    private boolean pressed,focused,enabled=true,dirty=true;
    private int opacity=255;
    float pulse;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bevel=new Path();
    private Shader glint,edge,contact;
    private final Matrix sparkAt=new Matrix();
    private ValueAnimator anim;
    static void dress(WordActivity host,LinearLayout row){
        if(!host.frosted)return;
        for(int i=0;i<row.getChildCount();i++){
            View child=row.getChildAt(i);
            if((child instanceof LinearLayout||child instanceof android.widget.TextView && child.isClickable() && !(child instanceof android.widget.EditText))&&child.getBackground() instanceof Atelier.KeyState){
                Atelier.KeyState old=(Atelier.KeyState)child.getBackground();
                if(!old.flat)child.setBackground(new GlassKey(host,child,old.primary));
            }
        }
    }
    private GlassKey(WordActivity host, View v,boolean accent){
        a=host;view=v;primary=accent;
        v.addOnAttachStateChangeListener(this);
        if(v.isAttachedToWindow())onViewAttachedToWindow(v);
    }
    public void onViewAttachedToWindow(View v){
        v.addOnLayoutChangeListener(this);
        a.frost.track(this,true);dirty=true;
    }
    public void onViewDetachedFromWindow(View v){
        if(anim!=null)anim.cancel();
        if(glass!=null){glass.close();glass=null;}
        a.frost.track(this,false);v.removeOnLayoutChangeListener(this);
    }
    public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){refresh();}
    public void refresh(){dirty=true;invalidateSelf();}
    protected void onBoundsChange(Rect r){
        if(r.isEmpty())return;
        int w=r.width(),h=r.height();
        float inset=a.dp(1);
        Atelier.perimeter(bevel,inset,inset,w-2*inset,h-2*inset,h*.456f);
        contact=new RadialGradient(0,0,.87f*h,0xf2ffffff,0x00ffffff,Shader.TileMode.CLAMP);
        setHotspot(w/2f,h/2f);
        glint=new LinearGradient(0,0,0,h,
            new int[]{0xd8ffffff,0x75ffffff,0x05f9ffff,0x05fffefa,0x2a30575e,0xb2ffffff},
            new float[]{0,.086f,.30f,.72f,.9f,1},Shader.TileMode.CLAMP);
        edge=new LinearGradient(0,0,w,h,new int[]{0xfcffffff,0x82ffffff,0xffeaffff,0x44648588,0xeeffffff},
                new float[]{0,.32f,.58f,.79f,1},Shader.TileMode.CLAMP);
        dirty=true;
    }
    public void setHotspot(float x,float y){
        if(contact==null)return;
        sparkAt.setTranslate(x,y);
        contact.setLocalMatrix(sparkAt);
        if(pressed)invalidateSelf();
    }
    public boolean isStateful(){return true;}
    protected boolean onStateChange(int[] state){
        boolean press=false;enabled=false;focused=false;
        for(int id:state){
            if(id==android.R.attr.state_pressed)press=true;
            if(id==android.R.attr.state_enabled)enabled=true;
            if(id==android.R.attr.state_focused)focused=true;
        }
        if(pressed!=press){
            pressed=press;
            if(anim!=null)anim.cancel();
            float dest=pressed?1f:0f;
            if(!Atelier.motion(a))pulse=dest;
            else {
                anim=ValueAnimator.ofFloat(pulse,dest);
                anim.setDuration(pressed?85:195);
                anim.setInterpolator(new PathInterpolator(.15f,.78f,.20f,1f));
                anim.addUpdateListener(v->{pulse=(float)v.getAnimatedValue();invalidateSelf();});
                anim.start();
            }
        }
        invalidateSelf();return true;
    }
    private void layer(Canvas c,int color,Shader gradient,float width){
        pen.setColor(color);pen.setShader(gradient);pen.setAlpha(Color.alpha(color)*opacity/255);
        pen.setStyle(width==0?Paint.Style.FILL:Paint.Style.STROKE);pen.setStrokeWidth(width);c.drawPath(bevel,pen);
    }
    public void draw(Canvas c){
        if(getBounds().isEmpty())return;
        int save=c.save();c.clipPath(bevel);
        if(dirty&&glass==null&&c.isHardwareAccelerated())glass=LiquidDock.keyOptics(a);
        if(glass!=null&&c.isHardwareAccelerated()){
            try{glass.draw(this,c,dirty);}catch(RuntimeException bad){glass.close();glass=null;}
        }
        dirty=false;
        boolean sampled=glass==null&&a.frost.behindGlass(c,view);
        int veil=glass==null&&!sampled?0xdafffdf5:0xaffffefa;
        layer(c,!enabled?0xdde0e6e4:primary?0xbdb1e7dd:veil,null,0);
        if(pulse>.01f)layer(c,Color.argb(Math.round(66*pulse),13,95,100),null,0);
        layer(c,0xe6ffffff,glint,0);
        if(pulse>.01f&&contact!=null){
            layer(c,Color.argb((int)(80*pulse),255,255,255),contact,0);
            layer(c,Color.argb((int)(235*pulse),255,255,255),contact,a.dp(3));
        }
        c.restoreToCount(save);
        layer(c,focused?Atelier.PINE:0x52ffffff,focused?null:edge,a.dp(focused?1.5f:1));
        if(!focused)layer(c,0xf0ffffff,edge,a.dp(.65f));
    }
    public void setAlpha(int alpha){opacity=alpha;invalidateSelf();}
    public void setColorFilter(ColorFilter f){pen.setColorFilter(f);invalidateSelf();}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
