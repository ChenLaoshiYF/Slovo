package studio.tingye.reader;

import android.app.ActivityManager;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** A read-only portrait. The only inputs are learning evidence and OS graphics capabilities. */
final class ParticlePortrait extends FrameLayout implements TextureView.SurfaceTextureListener {
    static final String HIGH_QUALITY="particleHighQuality";
    final float[] signals;
    private final boolean dense,still;
    private final Rect visible=new Rect();
    private final ViewTreeObserver.OnScrollChangedListener watcher=this::check;
    private final TextureView surface;
    AuroraRenderer renderer;
    private boolean inactive;
    int activeFrames(){return renderer==null?0:renderer.frames;}
    static float[] encode(RecallLens p){
        float[] x=new float[9];
        for(int i=0;i<6;i++)x[i]=(float)p.axes[i].signal();
        x[6]=(float)(1-Math.exp(-p.exposures/50d));
        x[7]=(float)(1-Math.exp(-(p.tasks*2+p.chatDays+p.chatCount*.08)/12d));
        x[8]=p.orientation();
        return x;
    }
    ParticlePortrait(WordActivity a,RecallLens p){
        super(a);setTag("portrait.field");signals=encode(p);
        setContentDescription("学习粒子像，"+p.exposures+" 次练习，具体记录见下方。");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        ActivityManager manager=(ActivityManager)a.getSystemService(Context.ACTIVITY_SERVICE);
        boolean low=manager!=null&&manager.isLowRamDevice();
        PowerManager pm=(PowerManager)a.getSystemService(Context.POWER_SERVICE);
        boolean save=pm!=null&&pm.isPowerSaveMode();
        dense=!low&&!save&&a.getPreferences(0).getBoolean(HIGH_QUALITY,false);
        still=!Atelier.motion(a)||save||low;
        setBackgroundColor(a.frosted?0xff040a1d:PaperActivity.panel);
        addView(new Still(a,signals),-1,-1);
        if(a.frosted&&!low){
            surface=new TextureView(a);surface.setOpaque(false);surface.setSurfaceTextureListener(this);
            surface.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(surface,-1,-1);
        }else surface=null;
        setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View v,Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),a.dp(a.frosted?25:2));}
        });
        setClipToOutline(true);
    }
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();getViewTreeObserver().addOnScrollChangedListener(watcher);
    }
    protected void onDetachedFromWindow(){
        if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnScrollChangedListener(watcher);
        if(renderer!=null)renderer.visible(false);super.onDetachedFromWindow();
    }
    public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);inactive=!focused;check();}
    protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);check();}
    private void check(){if(renderer!=null)renderer.visible(!inactive&&isShown()&&getWindowVisibility()==VISIBLE&&getLocalVisibleRect(visible));}
    public void onSurfaceTextureAvailable(SurfaceTexture st,int w,int h){
        if(renderer!=null)return;
        renderer=new AuroraRenderer(getContext(),st,w,h,signals,dense,still,()->{
            if(surface!=null&&surface.getSurfaceTexture()==st)surface.setVisibility(GONE);
        });renderer.start();post(this::check);
    }
    public void onSurfaceTextureSizeChanged(SurfaceTexture st,int w,int h){if(renderer!=null)renderer.resize(w,h);}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st){
        boolean release=renderer==null||renderer.stopWindow();renderer=null;return release;
    }
    public void onSurfaceTextureUpdated(SurfaceTexture st){}
    /** Static software fallback. All geometry is retained and reused across redraws. */
    static final class Still extends View {
        private final float[] s;private final boolean color;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[][] layers=new float[6][];
        private Shader nebula;
        Still(WordActivity a,float[] x){super(a);s=x;color=a.frosted;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        protected void onSizeChanged(int w,int h,int oldW,int oldH){
            float r=Math.min(w,h)*.5f;if(r<=0)return;
            nebula=new RadialGradient(w/2f,h/2f,r,0xff1a3166,0xff030b20,Shader.TileMode.CLAMP);
            Random rng=new Random(709L);
            for(int band=0;band<6;band++){
                float[] xy=layers[band]=new float[3200];
                for(int i=0;i<xy.length;i+=2){
                    double t=rng.nextDouble()*Math.PI*2,v=rng.nextDouble(),a=t+band*.78+s[8]+v*.28;
                    double d=r*(.42+.29*s[band]+.17*Math.sin(t*3+v*2+s[8])+.04*rng.nextFloat());
                    double x=d*Math.cos(a),y=d*Math.sin(a)*Math.cos(band*.34+s[1]+v*.19);
                    double q=band*.74+s[3];xy[i]=(float)(w/2.+x*Math.cos(q)-y*Math.sin(q));
                    xy[i+1]=(float)(h/2.+x*Math.sin(q)+y*Math.cos(q));
                }
            }
        }
        protected void onDraw(Canvas c){
            if(nebula==null)return;
            if(color){paint.setShader(nebula);c.drawPaint(paint);paint.setShader(null);}
            paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(Math.max(1f,getWidth()/442f));
            for(int k=0;k<6;k++){
                paint.setColor(color?RecallLens.COLORS[k]:PaperActivity.blue);
                paint.setAlpha(color?168:100);c.drawPoints(layers[k],paint);
            }
        }
    }
}
