package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Exercises the course through the same views as a learner, restoring only course data. */
final class TrailChecks {
    // Instrumentation is lossless, unlike the small, shared logcat ring buffer.
    final StringBuilder results=new StringBuilder();
    private void record(String line){
        results.append(line).append('\n');
        android.util.Log.i("TrailAudit",line);
    }
    private final DeskChecks ui;
    private final Instrumentation test;

    TrailChecks(Instrumentation test) {
        this.test = test;
        ui = new DeskChecks(test);
    }

    private void capture(String name) throws Exception {
        test.waitForIdleSync();
        Thread.sleep(300);
        Bitmap picture = test.getUiAutomation().takeScreenshot();
        ui.check(picture != null, "trail screenshot " + name);
        try (FileOutputStream out = new FileOutputStream(new File(ui.a.getExternalFilesDir(null), "trail-" + name + ".png"))) {
            ui.check(picture.compress(Bitmap.CompressFormat.PNG, 100, out), "save trail screenshot");
        } finally {
            picture.recycle();
        }
    }

    private void reset(SharedPreferences prefs, Map<String, ?> values) {
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("course.") || key.startsWith("desk.cursor.")) editor.remove(key);
        }
        for (String key : values.keySet()) {
            if (!key.startsWith("course.") && !key.startsWith("desk.cursor.")) continue;
            Object value = values.get(key);
            if (value instanceof Integer) editor.putInt(key, (Integer)value);
            else if (value instanceof Long) editor.putLong(key, (Long)value);
            else if (value instanceof Float) editor.putFloat(key, (Float)value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean)value);
            else if (value instanceof String) editor.putString(key, (String)value);
            else if (value instanceof Set) {
                Set<String> strings = new HashSet<>();
                for (Object item : (Set<?>)value) strings.add((String)item);
                editor.putStringSet(key, strings);
            }
        }
        ui.check(editor.commit(), "course preferences saved");
    }

    private Bitmap render(View v){
        Bitmap bitmap=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(bitmap));
        return bitmap;
    }

    private void press(int index) throws Exception {
        test.waitForIdleSync();
        ui.main(()->{
            View row=ui.a.shell.findViewWithTag("trail.level."+index);
            ui.check(row!=null&&row.isClickable()&&row.isEnabled(),"station "+(index+1));
            View node=row;
            if(ui.a.frosted)ui.check(row.getHeight()>=ui.a.dp(48)&&row.getHeight()<=ui.a.dp(110),"comfortable stop");
            else ui.check(row.getHeight()>=ui.a.dp(32)&&row.getHeight()<=ui.a.dp(40),"row height");
            View label=((ViewGroup)row).getChildAt(1);
            ui.check(label.getWidth()>=ui.a.dp(20)&&label.getHeight()>=ui.a.dp(12),"title readable");
            ui.check(row.getScaleX()==1f&&row.getScaleY()==1f&&row.getElevation()==0,"flat row");
            Bitmap normal=render(node);
            row.setPressed(true);
            Bitmap down=render(node);
            ui.check(!normal.sameAs(down),"button depresses "+(index+1));
            row.setPressed(false);
            normal.recycle();down.recycle();
            row.performClick();
        });
    }

    private int visibleAtOnce,scrolls,checked;
    private void auditBounds(View chosen,View submit){
        if(!ui.a.frosted)return;
        android.graphics.Rect area=new android.graphics.Rect();
        boolean all=true;
        for(int k=0;k<3;k++){
            View v=ui.a.shell.findViewWithTag("trail.answer."+k);
            ui.check(v!=null&&v.getHeight()>=ui.a.dp(48)&&v.getWidth()>=ui.a.dp(48),"choice "+k+" hit area");
            all&=v.getLocalVisibleRect(area)&&area.height()+1>=v.getHeight()&&area.width()+1>=v.getWidth();
        }
        if(all)visibleAtOnce++;
        checked++;
        ui.check(submit.getLocalVisibleRect(area)&&area.height()>=ui.a.dp(48),"uncovered footer");
        if(!chosen.getLocalVisibleRect(area)||area.height()+1<chosen.getHeight()){
            chosen.requestRectangleOnScreen(new android.graphics.Rect(0,0,chosen.getWidth(),chosen.getHeight()),true);
            scrolls++;
        }
        ui.check(chosen.getLocalVisibleRect(area)&&area.height()+1>=chosen.getHeight()&&area.width()+1>=chosen.getWidth(),"selected answer reachable");
    }
    private int audited;
    private void solve(JSONObject unit, int step) throws Exception {
        String answer = step == 3 ? unit.getJSONObject("gap").getJSONArray("answers").getString(0)
                : unit.getJSONArray("items").getJSONArray(step).getString(step == 2 ? 0 : 1);
        test.waitForIdleSync();
        ui.main(() -> {
            ui.check(ui.a.shell.findViewWithTag(ui.a.frosted?"trail.progress":"workbench.status")!=null,"status line");
            View option=ui.find(ui.a.shell,answer);
            ui.check(option!=null&&option.isEnabled()&&option.getHeight()>=ui.a.dp(36),"choice bounds");
            View submit=ui.find(ui.a.shell,"检查");
            auditBounds(option,submit);
            ui.check(!submit.isEnabled()||option.isSelected(),"no blank submit");
            ui.click(answer);
            ui.check(submit.isEnabled()&&option.isSelected(),"selection confirmed");
            if(ui.a.frosted)ui.check(submit.getBackground() instanceof GlassKey&&submit.getHeight()>=ui.a.dp(48),"glass submit keeps its feedback");
            ui.click("检查");
            ui.check(ui.find(ui.a.shell,"继续")!=null,"correct response");
            if(ui.a.frosted)ui.check(ui.find(ui.a.shell,"继续").getBackground() instanceof GlassKey,"glass continue key");

            ui.click("继续");
        });
        audited++;
    }

    void run() throws Exception {
        ui.a = (WordActivity)test.startActivitySync(new Intent(test.getTargetContext(), WordActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for (int i = 0; i < 250 && ui.a.data == null; i++) Thread.sleep(80);
        ui.check(ui.a.data != null, "main app is ready");
        SharedPreferences prefs = ui.a.getPreferences(0);
        Map<String, ?> old = new HashMap<>(prefs.getAll());
        try (EvidenceGuard guard=new EvidenceGuard(ui.a)) {
            reset(prefs, new HashMap<>());
            JSONArray units = new RussianTrail(ui.a).units();
            ui.check(units.length() == 36, "six stages of six lessons");
            ui.main(() -> {
                ui.a.show("desk");
                View map=ui.a.shell.findViewWithTag("desk.route");
                View resume=ui.a.shell.findViewWithTag("desk.resume");
                ui.check(map!=null&&resume!=null&&map!=resume,"separate home route and lesson targets");
                resume.performClick();
                ui.check("trail.question.0".equals(ui.a.body.getTag()),"resume from home");
                ui.a.onBackPressed();
                ui.a.onBackPressed();
                ui.click("俄语闯关");

            });
            
            capture("map");

            ui.main(() -> {
                ui.click("错题回练");
                ui.check(ui.find(ui.a.shell,"还没有错题") != null, "empty review stays in route");
            });
            press(1);
            ui.main(() -> ui.check(ui.find(ui.a.shell,"先通过第 1 关「见面」") != null,"locked route feedback"));
            capture("locked");
            ui.main(()->{ui.check(ui.find(ui.a.shell,"见面")!=null,"locked lesson stays on the map");});
            press(0);
            ui.main(() -> ui.check(ui.a.shell.findViewWithTag("trail.notice") == null,"no route feedback in exercise"));
            ui.main(() -> {
                ui.click("早上好！");ui.click("检查");
                ui.check(ui.find(ui.a.shell, "再试一次。") != null, "wrong attempt stays on question");
                ui.a.onBackPressed();
                ui.click("见面");
            });
            
            capture("question");
            capture("level-01");
            ui.main(()->ui.click("你好！"));
            capture("selected");
            solve(units.getJSONObject(0), 0);
            ui.main(() -> {
                ui.a.onBackPressed();
                ui.click("见面");
                ui.check("trail.question.1".equals(ui.a.body.getTag()), "resume saved question");
                ui.click("看听力原文");
                ui.check(ui.find(ui.a.shell, "Доброе утро!") != null, "audio transcript");
            });
            
            capture("listen");
            solve(units.getJSONObject(0), 1);
            
            capture("translate");
            solve(units.getJSONObject(0), 2);
            String stars = RussianTrail.PREFIX + "stars.0";
            ui.check(prefs.getInt(stars, 0) == 2, "first mistake survives leaving lesson");
            capture("stars");
            record("LEVEL 01 见面 3/3 PASS");
            ui.main(() -> {
                ui.click("错题回练");
                ui.click("你好！");ui.click("检查");
                ui.click("继续");
            });
            ui.check(prefs.getStringSet(RussianTrail.ERRORS, new HashSet<>()).isEmpty(), "review cleared");
            ui.check(prefs.getInt("course.completed",0) == 1, "review cannot unlock a new lesson");
            ui.main(() -> ui.check(ui.find(ui.a.shell,"错题已练完") != null,"review feedback on map"));
            capture("reviewed");
            ui.main(() -> ui.click("见面"));
            for (int n = 0; n < 3; n++) solve(units.getJSONObject(0), n);
            ui.check(prefs.getInt(stars, 0) == 3, "perfect replay upgrades best stars");
            for (int i = 1; i < units.length(); i++) {
                JSONObject unit = units.getJSONObject(i);
                String title = unit.getString("title");
                press(i);
                capture(String.format(java.util.Locale.ROOT, "level-%02d", i+1));
                int questions = i < 12 ? 3 : 4;
                for (int step = 0; step < questions; step++) {
                    if (i == 12 && step == 3) {capture("gap");}
                    solve(unit, step);
                }
                ui.check(prefs.getInt("course.completed",0) == i+1, "completed " + title);
                ui.check(prefs.getInt(RussianTrail.PREFIX + "stars." + i,0) == 3, "perfect " + title);
                record("LEVEL "+(i+1)+" "+title+" "+questions+"/"+questions+" PASS");
            }
            ui.check(audited==135,"132 core exercises plus 3 replayed");
            capture("final");
            ui.main(() -> {
                ui.click("第 1 章，起步一   见面与出行");
                ui.click("见面");
                ui.click("早上好！");ui.click("检查");
            });
            for (int n = 0; n < 3; n++) solve(units.getJSONObject(0), n);
            ui.check(prefs.getInt(stars, 0) == 3 && prefs.getInt("course.completed",0) == 36,
                    "lower replay score keeps stars and progress");
            String[] screens={"radio","puzzle","cases"};
            for(int k=0;k<screens.length;k++){
                String screen=screens[k];
                ui.main(()->{ui.a.show("desk");ui.click(StudyDesk.TITLES[StudyDesk.module(screen)]);});
                
                capture(screen);
            }
            if(checked>0)record("BOUNDS "+checked+" screens, first viewport all choices "+visibleAtOnce+", scroll to target "+scrolls+", all controls reachable");
            record("PASS 36 levels / 132 questions / 4 exercise types / 3 practice screens");
        } finally {
            reset(prefs, old);
            ui.main(() -> ui.a.finish());
        }
    }
}
