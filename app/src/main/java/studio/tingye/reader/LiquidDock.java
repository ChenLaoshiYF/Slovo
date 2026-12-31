package studio.tingye.reader;

import android.animation.*;
import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import java.util.function.Consumer;
import static studio.tingye.reader.Atelier.*;

/** Two optical layers. Only the strip beneath navigation is recorded, never its own text. */
final class LiquidDock extends LinearLayout {
    private final WordActivity a;
    private final Consumer<String> go;
    final int current;
    private final int height,gutter,space;
    private final Path outline=new Path(),focus=new Path();
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader rim,reflection,water;
    private final float prior;
    private float cell,down,downY,slide,press;
    private boolean vertical;
    private final ImageView[] symbols=new ImageView[5];
    private final TextView[] captions=new TextView[5];
    private int preview=-1;
    int litTab(){return preview;}
    // A preview never submits a route. Selection for accessibility changes only on release.
    private void light(int next){
        if(preview==next)return;
        preview=next;
        for(int i=0;i<symbols.length;i++){
            boolean on=i==next;
            symbols[i].setAlpha(on?1f:.82f);
            captions[i].setTextColor(on?PINE:INK);
            captions[i].getPaint().setFakeBoldText(on);
            captions[i].invalidate();
        }
    }
    @Override protected boolean drawChild(Canvas canvas,View child,long time){
        if(!moving||press<.01f||cell<=0)return super.drawChild(canvas,child,time);
        float offset=(child.getLeft()+child.getWidth()*.5f-getPaddingLeft())/cell-.5f;
        float weight=Math.max(0,1-Math.abs(offset-slide))*press;
        if(weight<.01f)return super.drawChild(canvas,child,time);
        int save=canvas.save();
        try{
            float scale=1+.061f*weight;
            canvas.scale(scale,scale,child.getLeft()+child.getWidth()*.5f,getHeight()*.54f);
            return super.drawChild(canvas,child,time);
        }finally{canvas.restoreToCount(save);}
    }
    float positionNow(){return slide;}
    private boolean dragging,overlay,dirty=true;
    private final boolean moving;
    private ValueAnimator tween;
    private Optics optic;
    private final ViewTreeObserver.OnScrollChangedListener tracking=this::refresh;
    private final int[] origin=new int[2],position=new int[2];
    private ViewGroup content;
    static Optics keyOptics(WordActivity a){
        if(Build.VERSION.SDK_INT>=31&&!a.getPreferences(0).getBoolean("glass.simple",false)){
            try{return new FrostNode(a);}catch(RuntimeException bad){android.util.Log.w("SlovoGlass","Lightweight key",bad);}
        }
        return null;
    }
    interface Optics {
        void draw(GlassKey key,Canvas canvas,boolean dirty);
        void draw(LiquidDock bar,Canvas canvas,boolean dirty);
        void close();
    }
    LiquidDock(WordActivity a,String id,float previous,Consumer<String> go){
        super(a);this.a=a;this.go=go;
        current=PaperActivity.tabIndex(id);
        prior=previous<0?current:previous;slide=prior;
        moving=motion(a);
        boolean compact=getResources().getConfiguration().screenHeightDp<630;
        gutter=a.dp(compact?7:11);
        space=a.dp(compact?6:9);
        height=a.dp((compact?62:68)+(getResources().getConfiguration().fontScale>1.28?8:0));
        setPadding(gutter+a.dp(4),space+a.dp(4),gutter+a.dp(4),space+a.dp(4));
        setWillNotDraw(false);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER);setBaselineAligned(false);
        String[] labels={"学习","斩词","词库","搜词","我的"};
        for(int i=0;i<5;i++){
            final int index=i;
            boolean active=i==current;
            LinearLayout tab=a.box(true);tab.setGravity(Gravity.CENTER);tab.setContentDescription(labels[i]);tab.setTag("tab."+PaperActivity.TAB_IDS[i]);
            ImageView im=image(a,i);int size=a.dp(compact?25:28);
            symbols[i]=im;tab.addView(im,size,size);a.gap(tab,2);
            TextView label=a.txt(labels[i],12,INK,false);captions[i]=label;
            label.setGravity(Gravity.CENTER);tab.addView(label,-1,-2);
            tab.setSelected(active);
            a.touchAction(tab,()->choose(index));
            tab.setBackground(null);
            tab.setOnFocusChangeListener((v,on)->{if(!isInTouchMode())move(on?index:current);});
            addView(tab,new LinearLayout.LayoutParams(0,-1,1));
        }
        light(current);
    }
    void mount(){
        int w=getResources().getConfiguration().screenWidthDp;
        int wide=w>625?a.dp(564):-1;
        // A single centered lens must not cover the last key on either half of a tablet.
        overlay=!a.docked()&&!"home".equals(a.screen);
        int total=height+2*space;
        if(overlay){
            content=a.workspace;
            a.readingArea.addView(this,new FrameLayout.LayoutParams(wide,total,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM));
            insets(true);
        }else{
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(wide,total);lp.gravity=Gravity.CENTER_HORIZONTAL;
            a.shell.addView(this,lp);
        }
    }
    void insets(boolean visible){
        if(!overlay)return;
        int size=visible?height+space*2:0;
        for(ScrollView v:new ScrollView[]{a.scroll,a.sideScroll}){
            v.setClipToPadding(false);v.setPadding(0,0,0,size);
        }
    }
    void refresh(){dirty=true;invalidate();}
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(overlay)getViewTreeObserver().addOnScrollChangedListener(tracking);
        if(Build.VERSION.SDK_INT>=31&&isHardwareAccelerated()&&!a.getPreferences(0).getBoolean("glass.simple",false)){
            try{optic=new FrostNode(a);}catch(RuntimeException e){android.util.Log.w("SlovoGlass","Using native tint",e);}
        }
        if(prior!=current)move(current);
    }
    protected void onDetachedFromWindow(){
        if(tween!=null)tween.cancel();
        if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnScrollChangedListener(tracking);
        if(optic!=null){optic.close();optic=null;}
        super.onDetachedFromWindow();
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        cell=(w-getPaddingLeft()-getPaddingRight())/5f;
        perimeter(outline,gutter,space,w-2*gutter,height,height*.5f);
        rim=new LinearGradient(gutter,space,w-gutter,h-space,new int[]{0xffffffff,0x52ffffff,0xeaffffff,0x33557481,0xffffffff},new float[]{0,.24f,.53f,.81f,1},Shader.TileMode.CLAMP);
        water=new LinearGradient(0,space,0,h-space,
            new int[]{0x3937696e,0x4704565b,0x20fffefa,0x02faffff,0x1d106169,0x9affffff,0xc1ffffff},
            new float[]{0,.067f,.19f,.48f,.78f,.91f,1f},Shader.TileMode.CLAMP);
        reflection=new LinearGradient(0,space,0,h-space,new int[]{0xeaffffff,0x13e9ffff,0x1d367070,0xa4ffffff},new float[]{0,.12f,.84f,1f},Shader.TileMode.CLAMP);
        refresh();
    }
    private void move(float target){
        if(tween!=null)tween.cancel();
        if(!moving||!isAttachedToWindow()||(target==slide&&press<.01f)){
            slide=target;press=0;invalidate();return;
        }
        float pressure=press,travel=Math.min(1f,Math.abs(slide-target));
        tween=ValueAnimator.ofFloat(slide,target);tween.setDuration((long)(148+149*travel));
        tween.setInterpolator(new PathInterpolator(.17f,.86f,.23f,1f));
        tween.addUpdateListener(v->{
            slide=(float)v.getAnimatedValue();
            float f=v.getAnimatedFraction();
            press=Math.min(1f,pressure*(1-f)+(float)Math.sin(f*Math.PI)*.83f*travel);
            invalidate();
        });tween.start();
    }
    private int index(float x){return Math.min(4,Math.max(0,Math.round((x-getPaddingLeft())/cell-.5f)));}
    private void choose(int next){
        if(current==next){
            if(moving){a.scroll.smoothScrollTo(0,0);a.sideScroll.smoothScrollTo(0,0);}
            else{a.scroll.scrollTo(0,0);a.sideScroll.scrollTo(0,0);}
            light(current);move(current);return;
        }
        go.accept(PaperActivity.TAB_IDS[next]);
    }
    public boolean dispatchTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(tween!=null)tween.cancel();
                down=e.getX();downY=e.getY();press=moving?.48f:0;dragging=false;vertical=false;
                if(cell>0)light(index(down));
                invalidate();break;
            case MotionEvent.ACTION_POINTER_DOWN:
                vertical=true;dragging=false;light(current);move(current);break;
            case MotionEvent.ACTION_MOVE:
                float dx=Math.abs(e.getX()-down),dy=Math.abs(e.getY()-downY);
                if(!dragging&&!vertical&&dy>a.dp(10)&&dy>dx){vertical=true;light(current);move(current);}
                if(!vertical&&dx>a.dp(8))dragging=true;
                if(dragging){
                    slide=Math.max(0,Math.min(4,(e.getX()-getPaddingLeft())/cell-.5f));
                    light(index(e.getX()));press=moving?1:0;invalidate();
                }break;
            case MotionEvent.ACTION_CANCEL:
                dragging=false;vertical=false;light(current);move(current);break;
            case MotionEvent.ACTION_UP:
                light(current);
                if(dragging||vertical){
                    dragging=false;MotionEvent stop=MotionEvent.obtain(e);stop.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(stop);stop.recycle();
                    if(vertical||e.getY()<-a.dp(25)||e.getY()>getHeight()+a.dp(25)||e.getX()<-a.dp(16)||e.getX()>getWidth()+a.dp(16))move(current);
                    else getChildAt(index(e.getX())).performClick();
                    return true;
                }
                move(current);break;
        }
        return super.dispatchTouchEvent(e);
    }
    public boolean onInterceptTouchEvent(MotionEvent e){return dragging||super.onInterceptTouchEvent(e);}
    public boolean onTouchEvent(MotionEvent e){return true;}
    private void under(Canvas c){
        a.frost.sample(c,this);
        if(!overlay||content==null)return;
        int save=c.save();content.getLocationInWindow(origin);getLocationInWindow(position);
        c.translate(origin[0]-position[0],origin[1]-position[1]);content.draw(c);
        c.restoreToCount(save);
    }
    private void paint(Canvas c,Path path,int color,Shader shader,float stroke){
        brush.setShader(shader);brush.setColor(color);
        brush.setStyle(stroke==0?Paint.Style.FILL:Paint.Style.STROKE);brush.setStrokeWidth(stroke);c.drawPath(path,brush);
    }
    protected void onDraw(Canvas c){
        super.onDraw(c);
        if(cell<=0)return;
        float cx=getPaddingLeft()+cell*(.5f+slide),cy=getHeight()/2f;
        float width=cell*(1f+press*.115f),h=height-a.dp(8)+press*a.dp(4);
        perimeter(focus,cx-width/2f,cy-h/2f,width,h,h*.5f);
        int clip=c.save();c.clipPath(outline);
        if(optic!=null&&c.isHardwareAccelerated()){
            try{optic.draw(this,c,dirty);dirty=false;}
            catch(RuntimeException e){optic.close();optic=null;android.util.Log.w("SlovoGlass","Reduced optics",e);}
        }
        boolean sampled=optic==null&&a.frost.behindGlass(c,this);
        paint(c,outline,optic!=null||sampled?0x88fffefa:0xd0fffefa,null,0);
        paint(c,outline,0x57ffffff,reflection,0);
        paint(c,focus,0x42366261,null,a.dp(1.5f));
        paint(c,focus,0x788cddd1,null,0);
        paint(c,focus,0xebffffff,water,0);
        paint(c,focus,0x91ffffff,reflection,0);
        paint(c,focus,0xccffffff,rim,a.dp(1));
        c.restoreToCount(clip);
        paint(c,outline,0xfaffffff,rim,Math.max(1f,getResources().getDisplayMetrics().density*.85f));
    }
    @android.annotation.TargetApi(31)
    private static final class FrostNode implements Optics {
        final RenderNode strip=new RenderNode("Slovo real scenery and scrolling page");
        final RenderEffect blur;
        final Lensing lens;
        int w,h;
        FrostNode(WordActivity a){
            int r=a.dp(5);blur=RenderEffect.createBlurEffect(r,r,Shader.TileMode.CLAMP);
            Lensing advanced=null;
            if(Build.VERSION.SDK_INT>=33){
                try{advanced=new Lensing();}catch(RuntimeException e){android.util.Log.w("SlovoGlass","Using only Gaussian",e);}
            }
            lens=advanced;
            strip.setRenderEffect(blur);
            android.util.Log.i("SlovoGlass",lens==null?"Gaussian":"AGSL + Gaussian");
        }
        public void draw(GlassKey key,Canvas out,boolean dirty){
            int width=key.getBounds().width(),height=key.getBounds().height();
            if(width!=w||height!=h){w=width;h=height;strip.setPosition(0,0,w,h);dirty=true;}
            if(dirty||!strip.hasDisplayList()){
                RecordingCanvas buf=strip.beginRecording(w,h);
                try{key.a.frost.sample(buf,key.view);}finally{strip.endRecording();}
            }
            if(lens!=null)lens.key(strip,blur,w,h,key.pulse);
            out.drawRenderNode(strip);
        }
        public void draw(LiquidDock bar,Canvas out,boolean dirty){
            if(w!=bar.getWidth()||h!=bar.getHeight()){
                w=bar.getWidth();h=bar.getHeight();strip.setPosition(0,0,w,h);dirty=true;
            }
            if(dirty||!strip.hasDisplayList()){
                RecordingCanvas buf=strip.beginRecording(w,h);
                try{bar.under(buf);}finally{strip.endRecording();}
            }
            if(lens!=null)lens.bind(strip,blur,bar);
            out.drawRenderNode(strip);
        }
        public void close(){strip.discardDisplayList();}
    }
    private interface Lens {
        void bind(RenderNode node,RenderEffect blur,LiquidDock dock);
        void key(RenderNode node,RenderEffect blur,int width,int height,float press);
    }
    @android.annotation.TargetApi(33)
    private static final class Lensing implements Lens {
        static final String OPTICS=
          "uniform shader scene; uniform float4 shape; uniform float4 pill;"+
          "float contour(float2 u){float2 s=max(u,float2(0.));float L=length(s);float m=min(s.x,s.y)/max(1.,L);return L*(1.-.075*m*m);}"+
          "half4 main(float2 p){"+
          "float radius=min(pill.z,pill.w);float2 uv=p-pill.xy; float2 q=abs(uv)-pill.zw+float2(radius);"+
          "float df=contour(q)+min(max(q.x,q.y),0.)-radius;"+
          "float inside=1.-smoothstep(-1.,1.,df); float edge=smoothstep(-pill.w*.48,0.,df)*inside;"+
          "float2 rim=p-shape.xy;float2 t=abs(rim)-float2(shape.z-shape.w,0.);"+
          "float r=smoothstep(shape.w*.62,shape.w,contour(t));"+
          "float2 n=normalize(max(q,float2(.001))*sign(uv)+float2(.0001));float2 o=normalize(max(t,float2(.001))*sign(rim)+float2(.0001));"+
          "float2 pos=p-uv*.135*inside-n*edge*pill.w*.48-o*r*shape.w*.42;"+
          "float2 d=n*edge*pill.w*.05+o*r*shape.w*.039; half4 m=scene.eval(pos);"+
          "float f=dot(normalize(float2(-.54,-.84)),n);float white=edge*pow(abs(f),7.)*.57+r*pow(abs(o.y),6.)*.19;"+
          "half3 rgb=half3(scene.eval(pos+d).r,m.g,scene.eval(pos-d).b);"+
          "return half4(rgb*(1.-.16*edge-.08*r)+white,1.);}";
        final RuntimeShader shader=new RuntimeShader(OPTICS);
        float lastX=-999,lastH=-999,lastW;
        public void key(RenderNode node,RenderEffect blur,int width,int height,float press){
            if(lastX==press&&lastH==height&&lastW==width)return;
            float x=width*.5f,y=height*.5f;
            shader.setFloatUniform("shape",x,y,x,y);
            shader.setFloatUniform("pill",x,y,x-2,y-2-press*y*.095f);
            node.setRenderEffect(RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader,"scene"),blur));
            lastX=press;lastH=height;lastW=width;
        }
        public void bind(RenderNode node,RenderEffect blur,LiquidDock dock){
            float x=dock.getPaddingLeft()+dock.cell*(.5f+dock.slide),w=dock.getWidth(),y=dock.getHeight()/2f;
            float h=(dock.height-dock.a.dp(8)+dock.press*dock.a.dp(4))*.5f;
            if(x==lastX&&h==lastH&&w==lastW)return;
            shader.setFloatUniform("shape",w/2,y,w/2-dock.gutter,dock.height/2f);
            shader.setFloatUniform("pill",x,y,dock.cell*(1f+dock.press*.115f)/2,h);
            node.setRenderEffect(RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader,"scene"),blur));
            lastX=x;lastH=h;lastW=w;
        }
    }
}
