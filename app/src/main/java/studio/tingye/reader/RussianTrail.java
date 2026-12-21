package studio.tingye.reader;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The original twelve lessons keep their order and question numbers across upgrades. */
final class RussianTrail {
    static final String PREFIX = "course.trail.";
    static final String ERRORS = PREFIX + "errors";
    private static final int PER_STAGE = 6;
    private static final int QUESTIONS = 4;
    private static final int[] INKS = {0xff236454, 0xff395984, 0xff994328, 0xff695486, 0xff266579, 0xff74521a};
    private static final int[] WASH = {0xffd9efe4, 0xffdfeaf6, 0xfff9e5d8, 0xffece5f6, 0xffdceef3, 0xfff6eaca};
    private static final int GOLD = 0xff935906;
    private final WordActivity a;
    private JSONArray lessons, stages;
    private int chapter = -1, lesson = -1, step, mistakes, wrong = -1;
    private int result = -1, earned;
    private boolean answered, transcript;
    private final ArrayList<Integer> review = new ArrayList<>();
    private int reviewIndex;

    RussianTrail(WordActivity activity) { a = activity; }

    private SharedPreferences prefs() { return a.getPreferences(0); }

    private JSONObject load(String name) throws IOException, JSONException {
        try (InputStream in = a.getAssets().open(name);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096];
            int n;
            while ((n = in.read(bytes)) != -1) buffer.write(bytes, 0, n);
            return new JSONObject(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    JSONArray units() throws IOException, JSONException {
        if (lessons == null) {
            JSONArray all = load("course-desk.json").getJSONArray("units");
            JSONObject extra = load("trail-lessons.json");
            JSONArray additional = extra.getJSONArray("units");
            for (int i = 0; i < additional.length(); i++) all.put(additional.getJSONObject(i));
            stages = extra.getJSONArray("stages");
            if (all.length() != stages.length() * PER_STAGE) throw new JSONException("课程章节数量不符");
            lessons = all;
        }
        return lessons;
    }

    private int completed() {
        return Math.max(0, Math.min(lessons.length(), prefs().getInt("course.completed", 0)));
    }

    private int count(int index) { return lessons.optJSONObject(index).has("gap") ? 4 : 3; }
    private String title(int index) { return lessons.optJSONObject(index).optString("title"); }
    private int currentChapter() { return Math.min(stages.length() - 1, completed() / PER_STAGE); }
    private void repaint() { a.show("course"); }

    void open() {
        chapter = -1;
        lesson = result = -1;
        review.clear();
        repaint();
    }

    boolean back() {
        if (!"course".equals(a.screen) || lesson < 0) return false;
        if (!review.isEmpty()) chapter = currentChapter();
        lesson = -1;
        review.clear();
        repaint();
        return true;
    }

    void save(Bundle b) {
        b.putInt("trail.chapter", chapter);
        b.putInt("trail.lesson", lesson);
        b.putInt("trail.step", step);
        b.putInt("trail.mistakes", mistakes);
        b.putInt("trail.selected",selected);
        b.putInt("trail.wrong", wrong);
        b.putBoolean("trail.answer", answered);
        b.putBoolean("trail.transcript", transcript);
        b.putIntegerArrayList("trail.review", new ArrayList<>(review));
        b.putInt("trail.reviewIndex", reviewIndex);
    }

    void restore(Bundle b) {
        chapter = b.getInt("trail.chapter", -1);
        lesson = b.getInt("trail.lesson", b.getInt("deskLesson", -1));
        step = b.getInt("trail.step", b.getInt("deskStep", 0));
        mistakes = b.getInt("trail.mistakes", 0);
        selected=b.getInt("trail.selected",-1);
        wrong = b.getInt("trail.wrong", -1);
        answered = b.getBoolean("trail.answer");
        transcript = b.getBoolean("trail.transcript");
        review.clear();
        ArrayList<Integer> saved = b.getIntegerArrayList("trail.review");
        if (saved != null) review.addAll(saved);
        reviewIndex = b.getInt("trail.reviewIndex", 0);
    }

    private void resetQuestion() {
        selected=-1;
        wrong = -1;
        answered = false;
        transcript = false;
    }

    void start(int index) {
        try {
            if (index < 0 || index >= units().length()) return;
            if (index > completed()) {
                a.tip("先通过第 " + (index) + " 关「" + title(index - 1) + "」");
                return;
            }
            review.clear();
            result = -1;
            chapter = index / PER_STAGE;
            lesson = index;
            step = index == completed() ? Math.max(0, Math.min(count(index)-1, prefs().getInt("course.step", 0))) : 0;
            mistakes = index == completed() ? prefs().getInt(PREFIX + "miss." + index, 0) : 0;
            resetQuestion();
            repaint();
        } catch (IOException | JSONException e) { a.fail(e); }
    }

    private Set<String> errors() {
        return new HashSet<>(prefs().getStringSet(ERRORS, Collections.emptySet()));
    }

    // A stable lesson/question ID, independent of shuffled answer order.
    private int questionId() { return lesson * QUESTIONS + step; }

    private void startReview() {
        review.clear();
        Set<String> pending = errors();
        for (int i = 0; i <= completed() && i < lessons.length(); i++) {
            for (int j = 0; j < count(i); j++) {
                int id = i * QUESTIONS + j;
                if (pending.contains(String.valueOf(id))) review.add(id);
            }
        }
        if (review.isEmpty()) { a.tip("还没有错题"); return; }
        result = -1;
        reviewIndex = 0;
        nextReview();
    }

    private void nextReview() {
        int id = review.get(reviewIndex);
        lesson = id / QUESTIONS;
        step = id % QUESTIONS;
        resetQuestion();
        repaint();
    }

    void render() {
        try {
            units();
            if (chapter < 0 || chapter >= stages.length()) chapter = currentChapter();
            if (lesson < 0 || lesson >= lessons.length() || lesson > completed() || step < 0 || step >= count(lesson)) {
                lesson = -1;
                review.clear();
                page();map();
            } else {page();question();}
        } catch (IOException | JSONException e) { a.fail(e); }
    }

    private TextView text(LinearLayout host, String label, int size, int color, boolean bold) {
        TextView view = a.txt(label, size, color, bold);
        a.add(host, view, -2);
        return view;
    }

    private TextView link(String label, int color, Runnable action) {
        TextView view = a.txt(label, 14, color, true);
        view.setGravity(Gravity.CENTER);
        a.pad(view, 8, 4, 8, 4);
        view.setMinimumHeight(a.dp(48));
        a.click(view, 0, 10, 0, action);
        return view;
    }

    private static String stars(int n) {
        return n == 3 ? "★★★" : n == 2 ? "★★☆" : n == 1 ? "★☆☆" : "";
    }

    private static final int[] POP={0xff58bc12,0xff169fec,0xffab62ed,0xffff8240,0xff00b7ab,0xffea5893};
    private static final int DARK=0xff41464c, LIGHT=0xffe6e9ed, WHITE=0xffffffff;
    private int selected=-1;

    private void page() {
        a.shell.setBackgroundColor(WHITE);
        a.bar.setBackgroundColor(WHITE);
        a.bar.getChildAt(0).setBackgroundColor(WHITE);
        ((View)a.scroll.getParent()).setBackgroundColor(WHITE);
        a.body.setBackgroundColor(WHITE);
        a.sideBody.setBackgroundColor(WHITE);
        while(a.bar.getChildCount()>1)a.bar.removeViewAt(1);
        a.pad(a.bar,6,0,12,0);a.gap(a.bar,6);
        if(lesson<0){
            int total=0;
            for(int i=0;i<completed();i++)total+=prefs().getInt(PREFIX+"stars."+i,0);
            a.wide(a.bar,a.txt("中文学俄语",17,DARK,true));
            a.bar.addView(a.txt("★ "+total,17,0xffdd8a00,true));
            a.gap(a.bar,10);
            TextView retry=link("错题 "+errors().size(),0xff138ac9,this::startReview);
            retry.setContentDescription("错题回练");
            a.bar.addView(retry);
        }else{
            int max=review.isEmpty()?count(lesson):review.size();
            int pos=review.isEmpty()?step:reviewIndex;
            android.widget.FrameLayout meter=new android.widget.FrameLayout(a);
            meter.setBackground(a.surface(LIGHT,8,0));
            View fill=new View(a);
            fill.setBackground(a.surface(0xff65ce18,8,0));
            meter.addView(fill,-1,-1);
            fill.setPivotX(0);
            fill.setScaleX((float)pos/max);
            float end=(pos+(answered?1f:0f))/max;
            if(answered)fill.animate().scaleX(end).setDuration(250).start();
            a.bar.addView(meter,new LinearLayout.LayoutParams(0,a.dp(14),1));
            a.gap(a.bar,14);
            a.bar.addView(a.txt((pos+1)+" / "+max,15,DARK,true));
        }
    }

    private void map() throws JSONException {
        int done=completed(), color=POP[chapter];
        LinearLayout route=a.body, menu=a.secondary();
        boolean wide=menu!=route;
        JSONObject stage=stages.getJSONObject(chapter);
        LinearLayout banner=a.box(false);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setBackground(a.surface(color,17,0));
        a.pad(banner,17,12,14,13);
        LinearLayout labels=a.box(true);
        text(labels,"第 "+(chapter+1)+" 章    ·    "+stage.getString("level"),13,0xeaffffff,true);
        a.gap(labels,3);
        text(labels,stage.getString("title"),21,WHITE,true);
        a.wide(banner,labels);
        TextView counter=a.txt(Math.max(0,Math.min(6,done-chapter*6))+" / 6  ☰",16,WHITE,true);
        banner.addView(counter);
        a.touchAction(banner,()->{
            String[] list=new String[stages.length()];
            for(int i=0;i<list.length;i++)list[i]="第 "+(i+1)+" 章    "+stages.optJSONObject(i).optString("title");
            LinearLayout chooser=a.box(false);
            chooser.setGravity(Gravity.CENTER_VERTICAL);
            a.pad(chooser,18,10,12,0);
            chooser.addView(new Doll(),a.dp(59),a.dp(72));
            chooser.addView(a.txt("选择章节",19,DARK,true));
            new FeedbackDialog(a).setCustomTitle(chooser).setItems(list,(d,i)->{chapter=i;result=-1;repaint();}).show();
        });
        banner.setContentDescription("选择章节，"+stage.optString("title"));
        a.add(route,banner,-2);
        if(result>=0){
            TextView win=text(route,title(result)+"  ·  已通过    "+stars(earned),16,0xffbe7800,true);
            win.setGravity(Gravity.CENTER);a.pad(win,0,12,0,0);
        }
        if(chapter!=currentChapter()){
            a.add(menu,link("回到学习进度",INKS[chapter],()->{chapter=currentChapter();result=-1;repaint();}),-2);
        }
        a.gap(route,9);
        android.widget.FrameLayout field=new android.widget.FrameLayout(a);
        a.add(route,field,-2);
        LinearLayout road=new Road(done-chapter*6,color);
        field.addView(road,-1,-2);
        int[] x={0,-55,-81,-46,24,63};
        int dir=chapter%2==0?1:-1;
        for(int i=0;i<6;i++){
            int index=6*chapter+i, dx=x[i]*dir;
            boolean active=index==done, passed=index<done;
            int score=prefs().getInt(PREFIX+"stars."+index,0);
            LinearLayout row=a.box(true);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            int shift=Math.min(Math.abs(dx),Math.max(0,(a.getResources().getConfiguration().screenWidthDp-164)/2))*Integer.signum(dx);
            a.pad(row,Math.max(0,shift*2),0,Math.max(0,-shift*2),0);
            if(active){
                TextView flag=a.txt(prefs().getInt("course.step",0)>0?"继续":"开始",15,INKS[chapter],true);
                flag.setGravity(Gravity.CENTER);flag.setBackground(a.surface(WHITE,12,0xffd6dce1));
                row.addView(flag,a.dp(72),a.dp(36));
                a.touchAction(flag,()->start(index));
                a.gap(row,3);
            }
            View node=new Coin(active,passed,i==5,color);
            row.addView(node,a.dp(86),a.dp(74));
            String status=active?"开始":passed?"重练":"未解锁";
            node.setContentDescription("第 "+(index+1)+" 关，"+title(index)+"，"+status);
            a.touchAction(node,()->start(index));
            TextView name=a.txt(title(index),13,passed||active?DARK:0xff737c85,true);
            name.setGravity(Gravity.CENTER);
            name.setBackground(a.surface(WHITE,9,0));
            a.pad(name,5,0,5,0);
            row.addView(name,-2,-2);
            if(passed){
                TextView earnedStars=a.txt(stars(score),13,0xffb87300,true);
                earnedStars.setGravity(Gravity.CENTER);
                earnedStars.setBackground(a.surface(WHITE,7,0));
                row.addView(earnedStars,-2,-2);
            }
            a.touchAction(row,()->start(index));
            a.add(road,row,-2);
            if(active)row.post(()->{
                if(row.isAttachedToWindow() && row.getBottom()+field.getTop()>a.scroll.getHeight()-a.dp(36))
                    a.scroll.scrollTo(0,Math.max(0,row.getTop()+field.getTop()-a.scroll.getHeight()/3));
            });
        }
        android.widget.FrameLayout.LayoutParams art=new android.widget.FrameLayout.LayoutParams(a.dp(108),a.dp(132),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        art.topMargin=a.dp(191);
        View doll=new Doll();
        doll.setTranslationX(a.dp(69)*dir);
        field.addView(doll,art);
        a.gap(menu,12);
        text(menu,stage.getString("caption"),14,DARK,false);
        a.gap(menu,10);
        LinearLayout chapters=a.box(wide);
        for(int i=0;i<6;i++){
            int index=i;
            JSONObject ch=stages.getJSONObject(i);
            String name=ch.getString("level")+"   "+ch.getString("title");
            TextView tab=link(wide?name:String.valueOf(i+1),chapter==i?WHITE:INKS[i],()->{chapter=index;result=-1;repaint();});
            tab.setContentDescription("第 "+(i+1)+" 章，"+name);
            tab.setBackground(a.surface(chapter==i?POP[i]:WASH[i],13,0));
            if(i>0)a.gap(chapters,wide?8:3);
            if(wide)a.add(chapters,tab,-2);else a.wide(chapters,tab);
        }
        a.add(menu,chapters,-2);
    }

    private final class Road extends LinearLayout {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        final int progress,color;
        final android.graphics.DashPathEffect dots=new android.graphics.DashPathEffect(new float[]{a.dp(5),a.dp(10)},0);
        Road(int done,int accent){
            super(a); setOrientation(VERTICAL);
            progress=done;color=accent;
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override protected void dispatchDraw(Canvas c){
            float x=0,y=0;
            for(int i=0;i<getChildCount();i++){
                LinearLayout row=(LinearLayout)getChildAt(i);
                View node=row.getChildAt(0);
                for(int k=1;k<row.getChildCount()&&!(node instanceof Coin);k++)node=row.getChildAt(k);
                float nx=row.getLeft()+node.getLeft()+node.getWidth()/2f;
                float ny=row.getTop()+node.getTop()+node.getHeight()/2f;
                if(i>0){
                    path.reset();path.moveTo(x,y);
                    path.cubicTo(x,y+(ny-y)*.62f,nx,ny-(ny-y)*.62f,nx,ny);
                    pen.setPathEffect(null);pen.setStrokeWidth(a.dp(8));
                    pen.setColor(i<=progress?color:0xffeef1f5);c.drawPath(path,pen);
                    pen.setPathEffect(dots);pen.setStrokeWidth(a.dp(3));
                    pen.setColor(i<=progress?0x95ffffff:0xffbbc7d3);c.drawPath(path,pen);
                }
                x=nx;y=ny;
            }
            super.dispatchDraw(c);
        }
    }

    private final class Coin extends View {
        final boolean active,passed,last;
        final int color;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path shape=new Path();
        Coin(boolean on, boolean won, boolean finalNode,int accent){
            super(a);active=on;passed=won;last=finalNode;
            color=on?accent:won?0xffffc322:0xffe4e7eb;
        }
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/86f,getHeight()/74f);
            if(active){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);
                p.setColor(LIGHT);c.drawOval(3,3,83,71,p);
                p.setColor(color);p.setStrokeCap(Paint.Cap.ROUND);
                c.drawArc(3,3,83,71,-90,360f*prefs().getInt("course.step",0)/count(completed()),false,p);
                p.setStyle(Paint.Style.FILL);
            }
            p.setColor(active?android.graphics.Color.rgb(android.graphics.Color.red(color)*3/4,android.graphics.Color.green(color)*3/4,android.graphics.Color.blue(color)*3/4):passed?0xffe89a03:0xffc4cbd2);
            c.drawOval(10,15,76,65,p);
            c.translate(0,isPressed()?6:0);
            p.setColor(color);c.drawOval(10,8,76,59,p);
            p.setColor(0x40ffffff);c.drawOval(23,13,45,19,p);
            p.setColor(active||passed?WHITE:0xffa9b1bd);
            if(last){
                c.drawRoundRect(32,23,54,40,8,8,p);c.drawRect(32,23,54,30,p);
                c.drawRect(41,39,45,45,p);c.drawRoundRect(34,44,52,48,2,2,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);
                c.drawOval(27,25,38,36,p);c.drawOval(48,25,59,36,p);p.setStyle(Paint.Style.FILL);
            }else if(passed){
                p.setStrokeWidth(6);p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(32,34,40,42,p);c.drawLine(40,42,55,26,p);
            }else if(active){
                shape.reset();
                for(int n=0;n<10;n++){
                    double angle=n*Math.PI/5-Math.PI/2;int radius=n%2==0?16:8;
                    float x=43+radius*(float)Math.cos(angle),y=34+radius*(float)Math.sin(angle);
                    if(n==0)shape.moveTo(x,y);else shape.lineTo(x,y);
                }
                shape.close();p.setPathEffect(new android.graphics.CornerPathEffect(2));c.drawPath(shape,p);p.setPathEffect(null);
            }else{
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4);c.drawRoundRect(36,23,50,39,7,7,p);
                p.setStyle(Paint.Style.FILL);c.drawRoundRect(31,31,55,47,4,4,p);
            }
        }
    }

    private final class Doll extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final long born=android.os.SystemClock.uptimeMillis();
        final boolean exercise=lesson>=0;
        final boolean success=exercise&&answered, retry=exercise&&!success&&wrong>=0;
        final int scarf=new int[]{0xffff605a,0xff965fe2,0xffed528c,0xff287ee6,0xffee8832,0xff00a38e}[chapter];
        final boolean motion=android.animation.ValueAnimator.areAnimatorsEnabled()
            && !((android.os.PowerManager)a.getSystemService(android.content.Context.POWER_SERVICE)).isPowerSaveMode();
        Doll(){super(a);}
        @Override public void onWindowVisibilityChanged(int state){
            super.onWindowVisibilityChanged(state);
            if(state==VISIBLE)invalidate();
        }
        void oval(Canvas c,int color,float x,float y,float w,float h){p.setColor(color);c.drawOval(x-w,y-h,x+w,y+h,p);}
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/108f,getHeight()/132f);
            oval(c,0xffe8eef3,54,120,48,7);
            long ms=motion?android.os.SystemClock.uptimeMillis()-born:0;
            float wave=(float)Math.sin(ms*.005);
            float bounce=ms<720?(float)Math.abs(Math.sin(ms*Math.PI/360))*(1-ms/720f):0;
            float nod=retry&&ms<580?(float)Math.sin(ms*.026)*6:0;
            c.translate(nod,-2*wave-(success?14:3)*bounce);
            c.rotate(-6+wave*3+(exercise&&selected>=0?5:0),54,113);
            boolean blink=ms%3300>3140;
            if(motion&&isShown()&&getWindowVisibility()==VISIBLE)
                postInvalidateDelayed(ms<800?32:55);
            oval(c,0xff166ca9,54,90,37,31);
            oval(c,0xff29acec,54,82,34,32);
            oval(c,scarf,54,48,32,34);
            oval(c,0xffffddad,54,49,25,23);
            oval(c,0xff653930,50,31,15,6);
            if(exercise&&step==1){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);p.setColor(0xff313c74);
                c.drawArc(21,10,87,83,180,180,false,p);
                p.setStyle(Paint.Style.FILL);
                oval(c,0xff313c74,22,49,7,12);oval(c,0xff313c74,86,49,7,12);
            }
            if(exercise&&step==3){
                p.setColor(0xff333b58);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);
                c.drawCircle(44,48,8,p);c.drawCircle(64,48,8,p);c.drawLine(52,47,56,47,p);
                p.setStyle(Paint.Style.FILL);
            }
            if(exercise&&step==2){
                oval(c,0xff375cb0,54,20,27,10);
                oval(c,0xff24428c,66,26,22,4);
            }
            for(int i=-1;i<=1;i+=2){
                if(success||blink){
                    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.6f);p.setColor(0xff512e2b);
                    c.drawArc(40+i*10+10,45,48+i*10+10,53,195,150,false,p);
                    p.setStyle(Paint.Style.FILL);
                }else oval(c,0xff512e2b,54+i*10+(exercise&&selected>=0?2:0),48,3,5);
                oval(c,0xffff9480,54+i*17,56,5,3);
                oval(c,scarf,54+i*8,77,9,6);
                float hand=(float)Math.sin(ms*.014);
                oval(c,scarf,54+i*(34+(i>0?3*hand:0)),i<0&&!success?84:59+7*hand,8,10);
            }
            p.setColor(0xff913834);p.setStrokeWidth(2.5f);p.setStyle(Paint.Style.STROKE);
            if(retry)c.drawArc(49,56,59,63,195,150,false,p);else c.drawArc(49,51,59,60,15,150,false,p);p.setStyle(Paint.Style.FILL);
            for(int n=0;n<6;n++)oval(c,WHITE,54+8*(float)Math.cos(n*Math.PI/3),99+8*(float)Math.sin(n*Math.PI/3),5,5);
            oval(c,0xffffbf1e,54,99,6,6);
            c.rotate(wave*18,87,27);oval(c,0xffffbc13,87,27,3,8);oval(c,0xffffbc13,87,27,8,3);
            oval(c,0xffffbc13,16,43,4,4);
        }
    }

    private void footer(TextView button,boolean success) {
        LinearLayout dock=a.box(true);
        dock.setBackgroundColor(success?0xffd8f9b6:WHITE);
        a.pad(dock,20,12,20,16);
        dock.setGravity(Gravity.CENTER_HORIZONTAL);
        int width=a.getResources().getConfiguration().screenWidthDp;
        dock.addView(button,width>600?a.dp(460):-1,a.dp(54));
        a.add(a.shell,dock,-2);
    }

    private void question() throws JSONException {
        JSONObject unit = lessons.getJSONObject(lesson);
        JSONArray items = unit.getJSONArray("items");
        boolean reviewing = !review.isEmpty();
        LinearLayout prompt = a.body;
        LinearLayout options = a.secondary();
        if (reviewing) {
            text(prompt, "错题回练   " + (reviewIndex+1) + " / " + review.size(), 14, PaperActivity.hot, true);
        } else {
            text(prompt, "第 " + (lesson+1) + " 关   ·   " + unit.getString("level"), 13, INKS[lesson / PER_STAGE], true);
        }
        a.gap(prompt, 6);
        text(prompt, title(lesson) + "  ·  " + (step+1) + "/" + count(lesson), 15, DARK, true);
        a.gap(prompt, 17);

        boolean gap = step == 3;
        JSONObject fill = gap ? unit.getJSONObject("gap") : null;
        JSONArray pair = gap ? null : items.getJSONArray(step);
        String ru = gap ? fill.getString("prompt").replace("___", fill.getJSONArray("answers").getString(0))
                : pair.getString(0);
        String explanation = gap ? fill.getString("why") : pair.getString(1);
        String[] instructions = {"选出这句的意思", "听一句俄语，选出它的意思", "这句话用俄语怎么说？", "选一个词填进去"};
        text(prompt, instructions[step], 22, DARK, true);
        a.gap(prompt, 10);
        LinearLayout scene=a.box(false);
        scene.setGravity(Gravity.CENTER_VERTICAL);
        scene.addView(new Doll(),a.dp(86),a.dp(112));
        a.gap(scene,8);
        String sample=step==2?explanation:gap?fill.getString("prompt"):step==1&&!transcript?"听一听":ru;
        TextView bubble=a.txt(sample,sample.length()>33?17:21,DARK,true);
        a.pad(bubble,16,14,16,14);
        bubble.setBackground(a.surface(WHITE,18,0xffc9d2db));
        if(step!=2&&!gap)a.touchAction(bubble,()->a.voice.playExtracted(ru));
        scene.addView(bubble,new LinearLayout.LayoutParams(-2,-2));
        a.add(prompt,scene,-2);
        PracticeGrid tools = new PracticeGrid(a, false);
        if (step == 0 || step == 1)
            tools.addView(a.action("听这句话", R.drawable.s_audio, step == 1, () -> a.voice.playExtracted(ru)));
        if (step == 1) {
            tools.addView(link(transcript ? "收起原文" : "看听力原文", PaperActivity.blue, () -> {
                transcript = !transcript;
                repaint();
            }));
        } else if (!reviewing && !answered) {
            tools.addView(link("先学这三句", PaperActivity.blue, () -> preview(items)));
        }
        if (tools.getChildCount() > 0) {
            a.gap(prompt, 8);
            a.add(prompt, tools, -2);
        }

        if (options != prompt) text(options, answered ? "本题回顾" : "选择答案", 16, PaperActivity.ink, true);
        a.gap(options, 20);
        int correct = gap ? 0 : step;
        if (answered) {
            TextView ok=text(options,wrong<0?"✓  答对了":"✓  这次答对了",20,0xff347f08,true);
            ok.setBackground(a.surface(0xffd8f9b6,16,0));a.pad(ok,14,13,14,13);
            a.gap(options, 8);
            if ((step != 0 && !(step == 1 && transcript)) || options != prompt) a.add(options, a.serif(ru, 21, PaperActivity.ink), -2);
            if (step != 2 || options != prompt) {
                a.gap(options, 6);
                text(options, explanation, 16, PaperActivity.ink, false);
            }
            a.gap(options, 12);
            PracticeGrid next = new PracticeGrid(a, false);
            TextView go=link("继续",WHITE,this::advance);
            go.setBackground(raised(0xff58bc12,0xff409509));
            footer(go,true);
            next.addView(a.action("再听一遍", R.drawable.s_audio, false, () -> a.voice.playExtracted(ru)));
            a.add(options, next, -2);
            return;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 3; i++) order.add(i);
        Collections.shuffle(order, new Random(53L + questionId() * 137L + (reviewing ? 29 : 0)));
        TextView check=a.txt("检查",17,WHITE,true);
        check.setGravity(Gravity.CENTER);
        TextView[] choices=new TextView[3];
        for (int index : order) {
            String choice = gap ? fill.getJSONArray("answers").getString(index)
                    : items.getJSONArray(index).getString(step == 2 ? 0 : 1);
            TextView button = a.txt(choice, 16, index == wrong ? PaperActivity.hot : PaperActivity.ink, false);
            button.setMinimumHeight(a.dp(58));
            a.pad(button, 14, 11, 14, 11);
            choices[index]=button;
            button.setGravity(Gravity.CENTER);
            a.touchAction(button,()->{
                selected=index;
                if(android.animation.ValueAnimator.areAnimatorsEnabled()){
                    button.setScaleX(.97f);button.setScaleY(.95f);
                    button.animate().scaleX(1f).scaleY(1f).setDuration(170).setInterpolator(new android.view.animation.OvershootInterpolator()).start();
                }
                highlight(choices,check);
            });
            if (index == wrong) button.setEnabled(false);
            a.add(options, button, -2);
            a.gap(options, 10);
        }
        a.touchAction(check,()->{if(selected>=0){int pick=selected;selected=-1;answer(pick,correct);}});
        highlight(choices,check);
        if (wrong >= 0) {
            TextView feedback=text(options, "再试一次。", 16, 0xffc72b39, true);
            feedback.setBackground(a.surface(0xffffe2e4,14,0));a.pad(feedback,14,10,14,10);
            if (gap) text(options, explanation, 14, PaperActivity.muted, false);
        }
        a.gap(options,14);
        footer(check,false);
    }

    private void highlight(TextView[] choices,TextView check){
        for(int i=0;i<3;i++){
            boolean on=selected==i;
            choices[i].setSelected(on);
            choices[i].setTextColor(on?0xff087ebb:i==wrong?0xffce3838:DARK);
            choices[i].setBackground(raised(on?0xffddf4ff:i==wrong?0xffffe6e7:WHITE,on?0xff61c8f8:i==wrong?0xffffa9aa:0xffdee2e6));
        }
        check.setEnabled(selected>=0);
        check.setTextColor(selected>=0?WHITE:0xff838b94);
        check.setBackground(raised(selected>=0?0xff58bc12:LIGHT,selected>=0?0xff409509:0xffd8dce1));
    }

    private android.graphics.drawable.Drawable raised(int top,int edge){
        android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(
            new android.graphics.drawable.Drawable[]{a.surface(edge,15,0),a.surface(top,14,0)});
        layers.setLayerInset(1,a.dp(2),a.dp(2),a.dp(2),a.dp(5));
        return layers;
    }

    private void preview(JSONArray items) {
        LinearLayout host = a.box(true);
        a.pad(host, 16, 6, 16, 8);
        for (int i = 0; i < items.length(); i++) {
            JSONArray pair = items.optJSONArray(i);
            String phrase = pair.optString(0);
            a.add(host, a.action(phrase, R.drawable.s_audio, false, () -> a.voice.playExtracted(phrase)), -2);
            text(host, pair.optString(1), 14, PaperActivity.ink, false);
            a.gap(host, 8);
        }
        new FeedbackDialog(a).setTitle("本课三句话").setView(host).setPositiveButton("去练习", null).show();
    }

    private void answer(int index, int correct) {
        if (answered) return;
        Set<String> pending = errors();
        String key = String.valueOf(questionId());
        SharedPreferences.Editor edit = prefs().edit();
        if (index == correct) {
            answered = true;
            // A correct retry after seeing feedback stays in the notebook for an unaided attempt.
            if (wrong < 0 && !review.isEmpty()) pending.remove(key);
        } else {
            wrong = index;
            pending.add(key);
            if (review.isEmpty()) {
                mistakes |= 1 << step;
                if (lesson == completed()) edit.putInt(PREFIX + "miss." + lesson, mistakes);
            }
        }
        edit.putStringSet(ERRORS, pending).apply();
        repaint();
    }

    private void advance() {
        if (!answered) return;
        resetQuestion();
        if (!review.isEmpty()) {
            if (++reviewIndex < review.size()) {
                nextReview();
            } else {
                review.clear();
                chapter = currentChapter();
                lesson = -1;
                repaint();
                int remaining = errors().size();
                a.tip(remaining == 0 ? "错题已练完" : "还剩 " + remaining + " 题，下次再试");
            }
            return;
        }
        boolean isCurrent = lesson == completed();
        if (++step < count(lesson)) {
            if (isCurrent) prefs().edit().putInt("course.step", step).apply();
        } else {
            earned = Math.max(1, 3 - Integer.bitCount(mistakes));
            String key = PREFIX + "stars." + lesson;
            SharedPreferences.Editor edit = prefs().edit()
                    .putInt(key, Math.max(earned, prefs().getInt(key, 0)))
                    .remove(PREFIX + "miss." + lesson);
            if (isCurrent) edit.putInt("course.completed", lesson+1).putInt("course.step", 0);
            edit.apply();
            result = lesson;
            lesson = -1;
            if (isCurrent) chapter = currentChapter();
        }
        repaint();
    }
}
