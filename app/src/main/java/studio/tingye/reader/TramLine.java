package studio.tingye.reader;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import static studio.tingye.reader.Atelier.*;

/** A winding walk of six real, individually focusable stops per chapter. */
final class TramLine extends LinearLayout {
    private final WordActivity a;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path track=new Path(),traveled=new Path(),stroke=new Path();
    private final PathMeasure measure=new PathMeasure();
    private final int complete;
    private final Drawable guide;
    private final boolean move;
    private final float[] bends={.50f,.30f,.235f,.39f,.636f,.745f};
    private final DashPathEffect dots;
    private long appeared;
    private int painted;
    private static final int[] STOPS={BIRD,HOUSE,MAP,TEA,COMPASS,TRAIN,MAIL,TIME,OPEN,CARDS,PHOTO,SNOW,
        BOOKS,QUILL,CLIP,CAMERA,PUZZLE,STAR,HEART,CARDS,CASES,HELP,LAMP,RADIO,
        TRAIN,COMPASS,LANDS,SEND,MAP,TIME,CHAT,OPEN,PENCILS,HELP,IDEA,FLOWER};

    TramLine(WordActivity a,int complete,int chapter){
        super(a);this.a=a;this.complete=complete;setOrientation(VERTICAL);
        guide=object(a,50+(chapter*2+4)%12,108);
        setWillNotDraw(false);move=motion(a);
        ink.setStyle(Paint.Style.STROKE);ink.setStrokeCap(Paint.Cap.ROUND);
        dots=new DashPathEffect(new float[]{a.dp(2),a.dp(8)},0);
        setBackground(paper(a,0x4afffdf6,0xb0ffffff,29));
        a.pad(this,0,12,0,10);
    }
    static View companion(WordActivity a,int index,int size){
        ImageView v=image(a,50+Math.floorMod(index+4,12));
        v.setTag("trail.guide");
        if(motion(a)){
            v.setPivotX(size*.5f);v.setPivotY(size*.88f);
            v.setRotation(-6);v.setTranslationY(a.dp(5));
            v.animate().rotation(0).translationY(0).setDuration(480)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.15f)).start();
        }
        return v;
    }
    void addStation(int index,String name,int count,int score,String state,Runnable select){
        boolean current=index==complete,passed=index<complete;
        LinearLayout station=a.box(true);
        station.setGravity(Gravity.CENTER_HORIZONTAL);
        a.pad(station,0,1,0,3);
        ImageView disk=image(a,passed?YES:current?STOPS[index]:LOCK);
        disk.setDuplicateParentStateEnabled(true);
        disk.setBackground(new Token(a,current,passed));
        a.pad(disk,18,12,18,16);
        if(!current&&!passed)disk.setImageAlpha(155);
        station.addView(disk,a.dp(70),a.dp(60));
        TextView label=a.txt(name,14,current?PINE:INK,true);
        label.setGravity(Gravity.CENTER);label.setMaxLines(2);
        LinearLayout caption=a.box(false);
        caption.setGravity(Gravity.CENTER);
        caption.setBackground(paper(a,current?0xf1d3f4e9:0xcafffef8,0xaaffffff,11));
        if(current||passed){
            TextView mark=a.txt(current?state:score+"/3",11,INK,true);
            mark.setGravity(Gravity.CENTER);
            mark.setTextColor(current?Color.WHITE:PINE);
            mark.setBackground(paper(a,current?PINE:0xcbbce7dc,0,9));
            a.pad(mark,5,3,5,3);
            caption.addView(mark,new LayoutParams(-2,-2));
        }
        a.pad(label,current||passed?4:8,2,7,3);
        caption.addView(label,new LayoutParams(-2,-2));
        station.addView(caption,new LayoutParams(-2,-2));
        station.setTag("trail.level."+index);
        station.setContentDescription("第 "+(index+1)+" 关，"+name+"，"+count+" 题，"+state+(passed?"，"+score+" 星":""));
        station.setSelected(current);
        station.setBackgroundColor(Color.TRANSPARENT);
        station.setMinimumHeight(a.dp(89));
        if(current||passed)a.touchAction(station,select);
        else{
            Runnable reset=()->{
                label.setText(name);label.setTextColor(INK);
                caption.setBackground(paper(a,0xcafffef8,0xaaffffff,11));
            };
            a.touchAction(station,()->{
                select.run();
                label.removeCallbacks(reset);
                label.setText("先过第 "+index+" 关");
                label.setTextColor(Color.WHITE);
                caption.setBackground(paper(a,PINE,0xaaffffff,11));
                label.postDelayed(reset,2100);
            });
        }
        addView(station,new LayoutParams(-2,-2));
        if(current)painted=index%6;
        else if(passed)painted=Math.max(painted,index%6);
    }
    protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws);
        for(int k=0;k<getChildCount();k++){
            LayoutParams lp=(LayoutParams)getChildAt(k).getLayoutParams();
            lp.width=Math.min(a.dp(153),Math.round(w*.49f));
            lp.leftMargin=Math.max(0,Math.min(w-lp.width,Math.round(w*bends[k]-lp.width*.5f)));
        }
        super.onMeasure(ws,hs);
    }
    protected void onLayout(boolean change,int l,int t,int r,int b){
        super.onLayout(change,l,t,r,b);
        track.rewind();traveled.rewind();
        float px=0,py=0;
        for(int i=0;i<getChildCount();i++){
            ViewGroup row=(ViewGroup)getChildAt(i);View im=row.getChildAt(0);
            float x=row.getLeft()+im.getLeft()+im.getWidth()/2f,y=row.getTop()+im.getTop()+im.getHeight()/2f;
            if(i==0){track.moveTo(x,y);traveled.moveTo(x,y);}
            else{
                track.cubicTo(px,(y+py)/2,x,(y+py)/2,x,y);
                if(i<=painted)traveled.cubicTo(px,(y+py)/2,x,(y+py)/2,x,y);
            }
            px=x;py=y;
        }
        measure.setPath(track,false);
        if(appeared==0)appeared=android.os.SystemClock.elapsedRealtime();
    }
    protected void onDraw(Canvas c){
        super.onDraw(c);
        if(getChildCount()<6)return;
        float t=move?Math.min(1,(android.os.SystemClock.elapsedRealtime()-appeared)/860f):1;
        float k=1-(1-t)*(1-t)*(1-t);
        stroke.rewind();measure.getSegment(0,measure.getLength()*k,stroke,true);
        ink.setStrokeWidth(a.dp(8));ink.setColor(0xafffffff);c.drawPath(stroke,ink);
        ink.setPathEffect(dots);ink.setColor(0xaa53817b);ink.setStrokeWidth(a.dp(3));c.drawPath(stroke,ink);
        ink.setPathEffect(null);
        if(painted>0){ink.setColor(0xff168575);ink.setAlpha(Math.round(255*k));ink.setStrokeWidth(a.dp(5));c.drawPath(traveled,ink);}
        int s=Math.min(a.dp(144),Math.round(getWidth()*.34f));
        int x=Math.round(getWidth()*.73f),y=getChildAt(2).getTop()+a.dp(22);
        guide.setBounds(x-s/2,y-s/2,x+s/2,y+s/2);
        int n=c.save();c.rotate((float)(-8*Math.sin(t*Math.PI*2)*(1-t)),x,y+s*.4f);
        guide.draw(c);c.restoreToCount(n);
        if(t<1)postInvalidateOnAnimation();
    }
    /** Tactile pressed rim. The hit target and label never move. */
    private static final class Token extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean current,passed;
        final float d;
        boolean down,focus;
        final RectF face=new RectF();
        Shader glaze;
        Token(WordActivity a,boolean active,boolean done){current=active;passed=done;d=a.getResources().getDisplayMetrics().density;}
        public boolean isStateful(){return true;}
        protected boolean onStateChange(int[] state){
            down=focus=false;
            for(int id:state){down|=id==android.R.attr.state_pressed;focus|=id==android.R.attr.state_focused;}
            invalidateSelf();return true;
        }
        protected void onBoundsChange(Rect b){
            glaze=new LinearGradient(0,0,0,b.height(),0x9effffff,0x0dffffff,Shader.TileMode.CLAMP);
        }
        public void draw(Canvas c){
            Rect b=getBounds();
            face.set(5*d,5*d,b.width()-5*d,b.height()-10*d);
            p.setShader(null);p.setStyle(Paint.Style.FILL);
            if(current||focus){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2*d);p.setColor(PINE);
                c.drawOval(1*d,1*d,b.width()-d,b.height()-d,p);p.setStyle(Paint.Style.FILL);
            }
            face.offset(0,d*5);p.setColor(current||passed?0xff307c72:0xff93a7ab);c.drawOval(face,p);
            face.offset(0,down?-d:-d*5);
            p.setColor(down?0xff92d7c6:current?0xff71dcc4:passed?0xffafdfcf:0xffd9e4e4);
            c.drawOval(face,p);p.setShader(glaze);c.drawOval(face,p);
            p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d);p.setColor(0xdbffffff);c.drawOval(face,p);
        }
        public void setAlpha(int n){}
        public void setColorFilter(ColorFilter filter){}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}