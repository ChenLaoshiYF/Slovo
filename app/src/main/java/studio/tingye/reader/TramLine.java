package studio.tingye.reader;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import static studio.tingye.reader.Atelier.*;

/** Six actual stops, each a button. The line follows measured centers, including large type. */
final class TramLine extends LinearLayout {
    private final WordActivity a;
    private final Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path track=new Path(),traveled=new Path(),segment=new Path();
    private final PathMeasure measure=new PathMeasure();
    private final int complete;
    private long appeared;
    private static final int[] STOPS={BIRD,HOUSE,MAP,TEA,COMPASS,TRAIN,MAIL,TIME,OPEN,CARDS,PHOTO,SNOW,
        BOOKS,QUILL,CLIP,CAMERA,PUZZLE,STAR,HEART,CARDS,CASES,CROSS,LAMP,RADIO,
        TRAIN,COMPASS,LANDS,SEND,MAP,TIME,CHAT,OPEN,PENCILS,HELP,IDEA,FLOWER};
    TramLine(WordActivity a,int complete){
        super(a);this.a=a;this.complete=complete;setOrientation(VERTICAL);
        setWillNotDraw(false);line.setStyle(Paint.Style.STROKE);line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(a.dp(3));setBackground(paper(a,0x98fffaf0,0xceffffff,27));a.pad(this,7,6,7,6);
    }
    void addStation(int index,String name,int count,int score,String state,Runnable select){
        boolean current=index==complete,passed=index<complete;
        LinearLayout station=a.box(false);
        int offset=new int[]{4,24,33,13,2,20}[index%6];
        a.pad(station,offset,6,8,6);
        ImageView emblem=image(a,STOPS[index]);
        emblem.setBackground(round(a,current));emblem.setAlpha(index>complete?.64f:1f);
        a.pad(emblem,8,8,8,8);station.addView(emblem,a.dp(48),a.dp(48));
        LinearLayout meta=a.box(true);a.pad(meta,11,2,6,2);a.wide(station,meta);
        a.add(meta,a.txt(name,16,current?PINE:passed?INK:FADE,true),-2);
        a.gap(meta,4);
        a.add(meta,a.txt("第 "+(index+1)+" 关  ·  "+count+" 题"+(passed?"  ·  "+score+"/3":""),12,FADE,false),-2);
        station.addView(image(a,passed?YES:current?PLAY:LOCK),a.dp(19),a.dp(19));a.gap(station,6);
        station.addView(a.txt(state,13,current?PINE:FADE,current));
        station.setTag("trail.level."+index);
        station.setContentDescription("第 "+(index+1)+" 关，"+name+"，"+state);
        a.touchAction(station,select);station.setSelected(current);
        station.setBackground(button(a,false,true));a.add(this,station,-2);
    }
    protected void onLayout(boolean change,int l,int t,int r,int b){
        super.onLayout(change,l,t,r,b);
        track.reset();traveled.reset();
        float px=0,py=0;
        for(int i=0;i<getChildCount();i++){
            ViewGroup row=(ViewGroup)getChildAt(i);View im=row.getChildAt(0);
            float x=row.getLeft()+im.getLeft()+im.getWidth()/2f,y=row.getTop()+im.getTop()+im.getHeight()/2f;
            if(i==0){track.moveTo(x,y);traveled.moveTo(x,y);}
            else{
                track.cubicTo(px,(y+py)/2,x,(y+py)/2,x,y);
                if(row.isSelected()||row.getTag().toString().startsWith("trail.level.")&&Integer.parseInt(row.getTag().toString().substring(12))<=complete)
                    traveled.cubicTo(px,(py+y)/2,x,(py+y)/2,x,y);
            }
            px=x;py=y;
        }
        measure.setPath(traveled,false);
        if(appeared==0)appeared=android.os.SystemClock.elapsedRealtime();
    }
    protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        line.setColor(0x885c8783);canvas.drawPath(track,line);
        line.setColor(0xff128373);
        float progress=motion(a)?Math.min(1,(android.os.SystemClock.elapsedRealtime()-appeared)/580f):1;
        segment.reset();measure.getSegment(0,measure.getLength()*(1-(1-progress)*(1-progress)),segment,true);
        canvas.drawPath(segment,line);
        if(progress<1&&measure.getLength()>0)postInvalidateOnAnimation();
    }
}
