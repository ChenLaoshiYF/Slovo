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
                routeNotice("先通过第 " + (index) + " 关「" + title(index - 1) + "」", false);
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
        if (review.isEmpty()) { routeNotice("还没有错题"); return; }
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
        view.setMinimumHeight(a.dp(a.frosted?48:36));
        a.click(view, 0, 10, 0, action);
        if(a.frosted){
            int id=label.startsWith("错题")?Atelier.UNDO:label.equals("继续")?Atelier.NEXT:label.contains("原文")?Atelier.OPEN:Atelier.CARDS;
            view.setCompoundDrawablesWithIntrinsicBounds(Atelier.object(a,id,19),null,null,null);
            view.setCompoundDrawablePadding(a.dp(7));view.setBackground(TideControls.button(a,false,false));
        }
        return view;
    }

    private static final int DARK=PaperActivity.ink, WHITE=PaperActivity.white;
    private int selected=-1;

    private void page(){
        if(lesson<0){
            TextView retry=link("错题 "+errors().size(),PaperActivity.blue,this::startReview);
            retry.setContentDescription("错题回练");
            a.bar.addView(retry);
        }else{
            int max=review.isEmpty()?count(lesson):review.size();
            int pos=review.isEmpty()?step:reviewIndex;
            TextView progress=a.txt("题目  "+(pos+1)+" / "+max,12,DARK,true);
            progress.setTag("trail.progress");a.bar.addView(progress);
        }
    }

    // Keep route feedback in the route. A separate timed window can outlive it.
    private void routeNotice(String message) { routeNotice(message,true); }

    private void routeNotice(String message, boolean reveal) {
        View target = a.shell.findViewWithTag("trail.notice");
        if (!(target instanceof TextView)) return;
        TextView label = (TextView) target;
        label.setTextColor(PaperActivity.blue);
        label.setText(message);
        if(a.frosted&&reveal)label.post(()->label.requestRectangleOnScreen(new android.graphics.Rect(0,0,label.getWidth(),label.getHeight()+a.dp(6)),false));
    }

    private void map() throws JSONException {
        int done=completed();
        LinearLayout route=a.body,menu=a.secondary();
        JSONObject stage=stages.getJSONObject(chapter);
        if(a.frosted){
            LinearLayout marker=a.box(false);
            marker.setGravity(Gravity.CENTER_VERTICAL);
            a.pad(marker,15,10,15,10);
            marker.setBackground(Atelier.paper(a,0xe20b625f,0x98ffffff,19));
            LinearLayout caption=a.box(true);
            TextView top=a.txt("第 "+(chapter+1)+" 章   ·   "+stage.getString("level"),12,Atelier.INK,false);
            top.setTextColor(0xffd2f6e7);a.add(caption,top,-2);
            TextView title=a.txt(stage.getString("title"),18,Atelier.INK,true);
            title.setTextColor(0xffffffff);a.add(caption,title,-2);
            a.wide(marker,caption);
            TextView score=a.txt(Math.min(6,Math.max(0,done-chapter*6))+" / 6",15,Atelier.INK,true);
            score.setTextColor(0xffffffff);marker.addView(score);
            a.gap(marker,9);marker.addView(Atelier.image(a,Atelier.MENU),a.dp(26),a.dp(26));
            marker.setContentDescription("章节目录，"+stage.getString("title")+"，"+score.getText());
            a.touchAction(marker,()->{
                View menuTitle=a.shell.findViewWithTag("trail.chapters");
                if(menuTitle!=null)menuTitle.requestRectangleOnScreen(new android.graphics.Rect(0,0,menuTitle.getWidth(),menuTitle.getHeight()),false);
                if(menuTitle!=null)menuTitle.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
            });
            a.add(route,marker,-2);a.gap(route,9);
        }else Workbench.band(a,route,"第 "+(chapter+1)+" 章    "+stage.getString("title"),stage.getString("level"));
        if(result>=0){
            TextView summary=text(route,title(result)+"   已通过     本次得分 "+earned+"/3",13,PaperActivity.blue,true);
            a.pad(summary,8,8,8,8);
            if(a.frosted){summary.setBackground(Atelier.paper(a,0xe7eef9f4,0,16));a.gap(route,6);}
        }
        if(a.frosted){
            TramLine line=new TramLine(a,done,chapter);
            for(int i=0;i<PER_STAGE;i++){
                int n=chapter*PER_STAGE+i;
                String state=n==done?(prefs().getInt("course.step",0)>0?"继续":"开始"):n<done?"重练":"未解锁";
                line.addStation(n,title(n),count(n),prefs().getInt(PREFIX+"stars."+n,0),state,()->start(n));
            }
            a.add(route,line,-2);
            if(result>=0&&done/6==chapter&&done%6>2){
                View upcoming=line.getChildAt(done%6);
                upcoming.post(()->{if(upcoming.isAttachedToWindow())upcoming.requestRectangleOnScreen(
                    new android.graphics.Rect(0,0,upcoming.getWidth(),upcoming.getHeight()),true);});
            }
        }else{
            lessonRow(route,-1,done);
            for(int i=0;i<PER_STAGE;i++)lessonRow(route,chapter*PER_STAGE+i,done);
        }
        a.gap(route,12);
        TextView notice = text(route, stage.getString("caption"), 13, PaperActivity.muted, false);
        if(a.frosted){
            notice.setBackground(Atelier.paper(a,0xd9fffcf7,0x88ffffff,16));
            a.pad(notice,12,9,12,9);
        }
        notice.setTag("trail.notice");
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        if(chapter!=currentChapter()){
            a.gap(route,8);
            a.add(route,link("回到学习进度",PaperActivity.blue,()->{chapter=currentChapter();result=-1;repaint();}),-2);
        }
        if(menu==route)a.gap(menu,12);
        if(a.frosted)menu=Journal.page(a,menu);
        Workbench.band(a,menu,"章节目录","已完成");
        menu.getChildAt(menu.getChildCount()-1).setTag("trail.chapters");
        for(int i=0;i<stages.length();i++){
            int index=i;
            JSONObject ch=stages.getJSONObject(i);
            String name=ch.getString("level")+"   "+ch.getString("title");
            int n=Math.min(6,Math.max(0,done-i*PER_STAGE));
            LinearLayout tab=Workbench.lineItem(a,menu,chapter==i?R.drawable.s_arrow:R.drawable.s_book,
                    (i+1)+"   "+name,n+" / 6",()->{chapter=index;result=-1;repaint();});
            tab.setContentDescription("第 "+(i+1)+" 章，"+name);
            tab.setSelected(chapter==i);
        }
    }

    private void lessonRow(LinearLayout host,int index,int done){
        boolean labels=index<0,active=index==done,passed=index<done;
        LinearLayout row=a.box(false);a.pad(row,8,0,8,0);
        int score=prefs().getInt(PREFIX+"stars."+index,0);
        String status=active?(prefs().getInt("course.step",0)>0?"继续":"开始"):passed?"重练":"未解锁";
        String[] cells=labels?new String[]{"关","课题","题量","得分","状态"}:
                new String[]{String.format(java.util.Locale.ROOT,"%02d",index+1),title(index),""+count(index),passed?score+"/3":"—",status};
        int[] widths={32,0,40,44,52};
        for(int i=0;i<cells.length;i++){
            TextView field=Workbench.cell(a,cells[i],labels?12:13,labels?PaperActivity.muted:
                    active?PaperActivity.blue:passed?DARK:PaperActivity.muted,active);
            field.setGravity(i<2?Gravity.START|Gravity.CENTER_VERTICAL:Gravity.END|Gravity.CENTER_VERTICAL);
            row.addView(field,new LinearLayout.LayoutParams(a.dp(widths[i]),-1,i==1?1:0));
        }
        if(!labels){
            row.setTag("trail.level."+index);
            row.setContentDescription("第 "+(index+1)+" 关，"+title(index)+"，"+status);
            a.touchAction(row,()->start(index));row.setSelected(active);row.setBackground(TideControls.navigation(a,true));
        }
        a.add(host,row,labels?32:40);a.rule(host);
    }

    String taskLabel(){
        if(!review.isEmpty())return "错题 "+(reviewIndex+1)+"/"+review.size();
        if(lesson>=0 && a.body.getTag()!=null && a.body.getTag().toString().startsWith("trail.question."))
            return "第 "+(lesson+1)+" 关   题 "+(step+1)+"/"+count(lesson);
        return "已过关 "+completed()+"/36";
    }
    private TextView selectionNote;
    private void footer(TextView button,boolean success){
        LinearLayout host=a.docked()?a.sideBody:a.body;
        LinearLayout dock=a.box(false);
        a.pad(dock,0,4,0,4);
        selectionNote=a.txt(success?"已核对":selected>=0?"已选择，待检查":wrong>=0?"再试一次。":"请选择一个答案",13,PaperActivity.ink,false);
        a.wide(dock,selectionNote);
        if(a.frosted){
            selectionNote.setBackground(Atelier.paper(a,0xd3fffdf7,0x87ffffff,18));
            selectionNote.setMinHeight(a.dp(44));
            selectionNote.setGravity(Gravity.CENTER);
            a.pad(selectionNote,8,4,8,4);a.gap(dock,9);
            button.setBackground(Atelier.button(a,true,false));
            button.setTextColor(Atelier.PINE);
            dock.addView(button,a.dp(118),a.dp(49));a.dock(dock);
            if(review.isEmpty()){
                a.gap(a.body,14);
                String[] tasks={"读句子","听句子","说俄语","补全句子"};
                LinearLayout phases=a.box(false);
                phases.setBackground(Atelier.paper(a,0xc4fffcf7,0x99ffffff,21));
                a.pad(phases,7,10,7,10);
                for(int i=0;i<count(lesson);i++){
                    if(i>0)a.gap(phases,6);
                    boolean done=i<step||i==step&&answered;
                    LinearLayout chip=a.box(true);chip.setGravity(Gravity.CENTER);
                    chip.addView(Atelier.image(a,done?Atelier.YES:new int[]{Atelier.OPEN,Atelier.SOUND,Atelier.CHAT,Atelier.PUZZLE}[i]),a.dp(22),a.dp(22));
                    a.gap(chip,5);
                    TextView task=a.txt(tasks[i],12,done||i==step?Atelier.PINE:Atelier.FADE,i==step);task.setGravity(Gravity.CENTER);chip.addView(task);
                    chip.setAlpha(i>step?.87f:1f);a.wide(phases,chip);
                }
                a.add(a.body,phases,-2);
                if(!a.docked())a.body.addView(new android.widget.Space(a),new LinearLayout.LayoutParams(-1,0,.25f));
            }
            return;
        }
        dock.addView(button,a.dp(112),a.dp(36));a.add(host,dock,-2);
        if(!review.isEmpty())return;
        a.gap(a.body,12);
        Workbench.band(a,a.body,"本关进度",(step+(answered?1:0))+" / "+count(lesson));
        String[] tasks={"俄译中","听力理解","中译俄","补全句子"};
        for(int i=0;i<count(lesson);i++){
            boolean done=i<step||i==step&&answered;
            String state=done?((mistakes&(1<<i))==0?"正确":"已订正"):i==step?"作答中":"未开始";
            Workbench.lineItem(a,a.body,done?R.drawable.s_check:i==step?R.drawable.s_arrow:R.drawable.s_clock,
                (i+1)+"    "+tasks[i],state,null);
        }
        a.gap(a.body,12);
        int first=lesson/PER_STAGE*PER_STAGE;
        Workbench.band(a,a.body,"第 "+(first/PER_STAGE+1)+" 章    "+stages.optJSONObject(first/PER_STAGE).optString("title"),"关卡顺序");
        for(int i=first;i<first+PER_STAGE;i++){
            boolean here=i==lesson;
            Workbench.lineItem(a,a.body,here?R.drawable.s_arrow:i<completed()?R.drawable.s_check:R.drawable.s_book,
                String.format(java.util.Locale.ROOT,"%02d    %s",i+1,title(i)),here?"当前":i<completed()?"已完成":i==completed()?"可练习":"未解锁",null);
        }
        if(a.docked()){
            a.gap(host,12);
            Workbench.band(a,host,"本题说明","");
            String[] hints={"先看整句，再比较三个中文选项。可以点俄语原句重听。","先听一遍再选。听不清时，可重听或打开原文。",
                    "注意人称和语序，再选出与中文对应的俄语句子。","根据前后的介词、词尾和语境，确定空缺处的词形。"};
            TextView help=a.txt(hints[step],13,PaperActivity.ink,false);a.pad(help,8,8,8,8);a.add(host,help,-2);
            a.rule(host);
            Workbench.lineItem(a,host,0,"本课题量",count(lesson)+" 题",null);
            Workbench.lineItem(a,host,0,"本次答错",Integer.bitCount(mistakes)+" 题",null);
            Workbench.lineItem(a,host,0,"历史最高",prefs().getInt(PREFIX+"stars."+lesson,0)+" / 3",null);
        }
    }

    private void question() throws JSONException {
        JSONObject unit = lessons.getJSONObject(lesson);
        JSONArray items = unit.getJSONArray("items");
        boolean reviewing = !review.isEmpty();
        LinearLayout prompt = a.body;
        LinearLayout options = a.secondary();
        boolean together=options==prompt;
        android.content.res.Configuration size=a.getResources().getConfiguration();
        boolean shortPage=a.frosted&&together&&(size.screenHeightDp<660||size.fontScale>1.18f&&size.screenHeightDp<740);
        a.body.setTag("trail.question."+questionId());
        if(a.frosted){
            a.scroll.setFillViewport(true);
            if(!together)a.sideScroll.setFillViewport(true);
            // Empty weight collapses in a short scroll viewport. On a tall phone, keep
            // the illustration and the alternatives within reach without enlarging text.
            if(together)prompt.addView(new android.widget.Space(a),new LinearLayout.LayoutParams(-1,0,.23f));
            if(!together)prompt.setGravity(Gravity.CENTER_VERTICAL);
            prompt=Journal.page(a,prompt);
            if(shortPage)a.pad(prompt,9,7,9,8);
            if(!together)options.setGravity(Gravity.CENTER_VERTICAL);
        }
        if(a.frosted&&!shortPage){
            android.widget.ProgressBar meter=new android.widget.ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            meter.setMax(reviewing?review.size():count(lesson));
            meter.setProgress((reviewing?reviewIndex:step)+(answered?1:0));
            meter.setProgressTintList(android.content.res.ColorStateList.valueOf(Atelier.PINE));
            a.add(prompt,meter,8);a.gap(prompt,7);
        }
        String heading=reviewing?"错题回练   " + (reviewIndex+1) + " / " + review.size():"第 " + (lesson+1) + " 关   ·   " + title(lesson);
        if(shortPage){
            LinearLayout title=a.box(false);
            title.setGravity(Gravity.CENTER_VERTICAL);
            a.wide(title,a.txt(heading,14,reviewing?Atelier.BRICK:Atelier.PINE,true));
            a.gap(title,7);
            title.addView(a.txt(new String[]{"选中文","听音选义","选俄语","选词填空"}[step],13,Atelier.INK,true));
            a.add(prompt,title,-2);a.gap(prompt,5);
        }else{
            text(prompt,heading,14,reviewing?PaperActivity.hot:PaperActivity.blue,true);
            a.gap(prompt,8);
        }

        boolean gap = step == 3;
        JSONObject fill = gap ? unit.getJSONObject("gap") : null;
        JSONArray pair = gap ? null : items.getJSONArray(step);
        String ru = gap ? fill.getString("prompt").replace("___", fill.getJSONArray("answers").getString(0))
                : pair.getString(0);
        String explanation = gap ? fill.getString("why") : pair.getString(1);
        String[] instructions = {"选出这句的意思", "听一句俄语，选出它的意思", "这句话用俄语怎么说？", "选一个词填进去"};
        if(!shortPage){
            text(prompt, instructions[step], 22, DARK, true);
            a.gap(prompt, 8);
        }
        LinearLayout scene=a.box(false);
        scene.setGravity(Gravity.CENTER_VERTICAL);
        String sample=step==2?explanation:gap?fill.getString("prompt"):step==1&&!transcript?"听一听":ru;
        TextView bubble=a.txt(sample,shortPage||sample.length()>33?17:21,DARK,true);
        a.pad(bubble,12,8,12,8);
        bubble.setBackground(a.surface(WHITE,2,PaperActivity.panel));
        if(step!=2&&!gap)a.touchAction(bubble,()->a.voice.playExtracted(ru));
        if(a.frosted){
            int side=a.dp(shortPage?48:a.docked()?118:84);
            scene.addView(TramLine.companion(a,lesson+step,side),side,side);
            a.gap(scene,shortPage?6:11);
            if(shortPage){a.pad(bubble,9,7,8,7);bubble.setMinHeight(a.dp(48));bubble.setGravity(Gravity.CENTER_VERTICAL);}
            else a.pad(bubble,14,15,14,15);
            if(step!=2&&!gap){
                bubble.setCompoundDrawablesWithIntrinsicBounds(null,null,Atelier.object(a,Atelier.SOUND,21),null);
                bubble.setCompoundDrawablePadding(a.dp(7));
            }
            a.wide(scene,bubble);
        }else scene.addView(bubble,new LinearLayout.LayoutParams(-1,-2));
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
            a.gap(prompt, shortPage?5:8);
            a.add(prompt, tools, -2);
        }

        if(together){
            a.gap(options,10);
            if(a.frosted)options.addView(new android.widget.Space(a),new LinearLayout.LayoutParams(-1,0,.52f));
        }
        if(a.frosted&&answered)options=Journal.page(a,options);
        if(!shortPage||answered){
            Workbench.band(a,options,answered?"本题回顾":"选择答案",answered?"":"单选");
            a.gap(options,8);
        }
        int correct = gap ? 0 : step;
        if (answered) {
            TextView ok=text(options,wrong<0?"答对了":"这次答对了",20,PaperActivity.blue,true);
            ok.setBackground(a.surface(PaperActivity.paper,2,0));a.pad(ok,8,8,8,8);
            a.gap(options, 8);
            if ((step != 0 && !(step == 1 && transcript)) || !together) a.add(options, a.serif(ru, 21, PaperActivity.ink), -2);
            if (step != 2 || !together) {
                a.gap(options, 6);
                text(options, explanation, 16, PaperActivity.ink, false);
            }
            a.gap(options, 12);
            PracticeGrid next = new PracticeGrid(a, false);
            TextView go=link("继续",WHITE,this::advance);
            go.setBackground(TideControls.button(a,true,false));go.setTextColor(PaperActivity.blue);

            next.addView(a.action("再听一遍", R.drawable.s_audio, false, () -> a.voice.playExtracted(ru)));
            a.add(options, next, -2);footer(go,true);
            return;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 3; i++) order.add(i);
        Collections.shuffle(order, new Random(53L + questionId() * 137L + (reviewing ? 29 : 0)));
        TextView check=a.txt("检查",17,WHITE,true);
        check.setTag("trail.submit");
        check.setGravity(Gravity.CENTER);
        TextView[] choices=new TextView[3];
        for (int index : order) {
            String choice = gap ? fill.getJSONArray("answers").getString(index)
                    : items.getJSONArray(index).getString(step == 2 ? 0 : 1);
            TextView button = a.txt(choice, 16, index == wrong ? PaperActivity.hot : PaperActivity.ink, false);
            button.setMinimumHeight(a.dp(shortPage?48:a.frosted?(size.screenHeightDp>=730?57:52):40));
            a.pad(button,12,8,12,8);
            button.setTag("trail.answer."+index);
            choices[index]=button;
            button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            a.touchAction(button,()->{
                if(a.shell.findViewWithTag("trail.submit")!=check)return;
                selected=index;
                highlight(choices,check);
            });
            if (index == wrong) button.setEnabled(false);
            a.add(options, button, -2);
            a.gap(options, shortPage?5:a.frosted?8:4);
        }
        a.touchAction(check,()->{
            if(selected>=0 && check.getParent()!=null && a.shell.findViewWithTag("trail.submit")==check){
                int pick=selected;
                selected=-1;
                answer(pick,correct);
            }
        });
        a.gap(options,4);
        footer(check,false);
        highlight(choices,check);
        if(wrong>=0 && gap){
            TextView info=text(options, explanation, 14, PaperActivity.muted, false);
            if(a.frosted){info.setBackground(Atelier.paper(a,0xd8fffcf7,0,18));a.pad(info,10,8,10,8);}
        }
    }

    private void highlight(TextView[] choices,TextView check){
        for(int i=0;i<3;i++){
            boolean on=selected==i;
            choices[i].setSelected(on);
            choices[i].setTextColor(on?PaperActivity.blue:i==wrong?PaperActivity.muted:DARK);
            choices[i].setBackground(TideControls.button(a,on,false));
            choices[i].setCompoundDrawablePadding(a.dp(8));
            if(a.frosted){
                int ix=((android.view.ViewGroup)choices[i].getParent()).indexOfChild(choices[i]);
                choices[i].setCompoundDrawablesWithIntrinsicBounds(Atelier.object(a,on?Atelier.YES:i==wrong?Atelier.CROSS:
                    new int[]{Atelier.CARDS,Atelier.LAMP,Atelier.QUILL}[(ix/2)%3],22),null,null,null);
                choices[i].setTextColor(i==wrong?Atelier.BRICK:on?Atelier.PINE:Atelier.INK);
            }else choices[i].setCompoundDrawablesWithIntrinsicBounds(0,0,on?R.drawable.s_check:0,0);
        }
        if(selected>=0)selectionNote.setText("已选择，待检查");
        check.setEnabled(selected>=0);
        check.setTextColor(selected>=0?PaperActivity.blue:PaperActivity.muted);
        if(!(check.getBackground() instanceof GlassKey))check.setBackground(TideControls.button(a,true,false));
        if(a.frosted){
            check.setCompoundDrawablesWithIntrinsicBounds(Atelier.object(a,Atelier.YES,19),null,null,null);
            check.setCompoundDrawablePadding(a.dp(6));a.pad(check,18,0,19,0);
            check.setTextColor(selected>=0?Atelier.PINE:Atelier.FADE);
        }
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
        if(wrong<0)RecallLens.record(a,step==1?RecallLens.EAR:step==3?RecallLens.CLOZE:step==2?RecallLens.PRODUCE:RecallLens.MEANING,
            "#"+questionId(),index==correct,-1,step==1&&transcript);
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
                routeNotice(remaining == 0 ? "错题已练完" : "还剩 " + remaining + " 题，下次再试");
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
