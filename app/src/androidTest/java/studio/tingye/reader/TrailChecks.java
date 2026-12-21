package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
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
        try (FileOutputStream out = new FileOutputStream(new File(ui.a.getCacheDir(), "trail-" + name + ".jpg"))) {
            ui.check(picture.compress(Bitmap.CompressFormat.JPEG, 93, out), "save trail screenshot");
        } finally {
            picture.recycle();
        }
    }

    private void reset(SharedPreferences prefs, Map<String, ?> values) {
        SharedPreferences.Editor editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith("course.")) editor.remove(key);
        }
        for (String key : values.keySet()) {
            if (!key.startsWith("course.")) continue;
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

    private void solve(JSONObject unit, int step) throws Exception {
        String answer = step == 3 ? unit.getJSONObject("gap").getJSONArray("answers").getString(0)
                : unit.getJSONArray("items").getJSONArray(step).getString(step == 2 ? 0 : 1);
        ui.main(() -> {
            ui.click(answer);ui.click("检查");
            ui.click("继续");
        });
    }

    void run() throws Exception {
        ui.a = (WordActivity)test.startActivitySync(new Intent(test.getTargetContext(), WordActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for (int i = 0; i < 250 && ui.a.data == null; i++) Thread.sleep(80);
        ui.check(ui.a.data != null, "main app is ready");
        SharedPreferences prefs = ui.a.getPreferences(0);
        Map<String, ?> old = new HashMap<>(prefs.getAll());
        try {
            reset(prefs, new HashMap<>());
            JSONArray units = new RussianTrail(ui.a).units();
            ui.check(units.length() == 36, "six stages of six lessons");
            ui.main(() -> {
                ui.a.show("desk");
                ui.click("中文学俄语");

            });
            capture("map");
            capture("map-motion");
            ui.main(()->{ui.click("介绍自己");ui.check(ui.find(ui.a.shell,"见面")!=null,"locked lesson stays on the map");});
            ui.main(() -> {
                ui.click("见面");
                ui.click("早上好！");ui.click("检查");
                ui.check(ui.find(ui.a.shell, "再试一次。") != null, "wrong attempt stays on question");
                ui.a.onBackPressed();
                ui.click("见面");
            });
            capture("question");
            ui.main(()->ui.click("你好！"));
            capture("selected");
            solve(units.getJSONObject(0), 0);
            ui.main(() -> {
                ui.a.onBackPressed();
                ui.click("见面");
                ui.check(ui.find(ui.a.shell, "见面  ·  2/3") != null, "resume saved question");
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
            ui.main(() -> {
                ui.click("错题回练");
                ui.click("你好！");ui.click("检查");
                ui.click("继续");
            });
            ui.check(prefs.getStringSet(RussianTrail.ERRORS, new HashSet<>()).isEmpty(), "review cleared");
            ui.check(prefs.getInt("course.completed",0) == 1, "review cannot unlock a new lesson");
            ui.main(() -> ui.click("见面"));
            for (int n = 0; n < 3; n++) solve(units.getJSONObject(0), n);
            ui.check(prefs.getInt(stars, 0) == 3, "perfect replay upgrades best stars");
            for (int i = 1; i < units.length(); i++) {
                JSONObject unit = units.getJSONObject(i);
                String title = unit.getString("title");
                ui.main(() -> ui.click(title));
                int questions = i < 12 ? 3 : 4;
                for (int step = 0; step < questions; step++) {
                    if (i == 12 && step == 3) capture("gap");
                    solve(unit, step);
                }
                ui.check(prefs.getInt("course.completed",0) == i+1, "completed " + title);
                ui.check(prefs.getInt(RussianTrail.PREFIX + "stars." + i,0) == 3, "perfect " + title);
            }
            capture("final");
            ui.main(() -> {
                ui.click("第 1 章，起步一   见面与出行");
                ui.click("见面");
                ui.click("早上好！");ui.click("检查");
            });
            for (int n = 0; n < 3; n++) solve(units.getJSONObject(0), n);
            ui.check(prefs.getInt(stars, 0) == 3 && prefs.getInt("course.completed",0) == 36,
                    "lower replay score keeps stars and progress");
        } finally {
            reset(prefs, old);
            ui.main(() -> ui.a.finish());
        }
    }
}
