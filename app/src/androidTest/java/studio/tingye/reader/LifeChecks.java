package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import java.io.File;
import java.io.FileOutputStream;

/** Exercises the same controls the learner uses, preserving existing bookmarks and scores. */
final class LifeChecks {
    private final Instrumentation test;
    private final DeskChecks ui;
    private WordActivity a;

    LifeChecks(Instrumentation test) {
        this.test = test;
        ui = new DeskChecks(test);
    }

    private void check(boolean ok, String description) { ui.check(ok, description); }
    private void main(Runnable block) throws Exception { ui.main(block); }
    private void click(String text) { ui.click(text); }
    private android.view.View find(android.view.View root, String name) { return ui.find(root, name); }
    private android.widget.EditText edit(android.view.View root) { return ui.edit(root); }
    private void waitFor(String label) throws Exception { ui.waitFor(label); }

    void run() throws Exception {
        a = (WordActivity) test.startActivitySync(new Intent(test.getTargetContext(), WordActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ui.a = a;
        for (int i = 0; i < 250 && a.data == null; i++) Thread.sleep(80);
        check(a.data != null, "database ready");
        SharedPreferences prefs = a.getSharedPreferences("life-guide", 0);
        String key = "housing.问押金";
        String saved = "saved." + key, done = "done." + key;
        boolean hadSave = prefs.contains(saved), wasSaved = prefs.getBoolean(saved, false);
        boolean hadDone = prefs.contains(done), wasDone = prefs.getBoolean(done, false);
        try {
            prefs.edit().remove(saved).remove(done).apply();
            main(() -> a.show("life"));
            waitFor("找国际处");
            capture("list");
            main(() -> {
                click("下一页");
                check(find(a.shell, "初次自我介绍") != null, "next category");
                click("上一页");
                edit(a.body).setText("ЗАЛОГ");
                check(find(a.shell, "问押金") != null && find(a.shell, "找国际处") == null, "Russian search");
                click("问押金");
                check(find(a.shell, "В размере месячной платы.") != null, "dialogue reply");
                check(find(a.shell, "朗读 Какой залог нужно внести при заселении?") != null, "audio action");
                click("收藏此场景");
                check(prefs.getBoolean(saved, false), "saved across rerender");
            });
            capture("dialogue");
            main(() -> click("练这句"));
            waitFor("听一句，选意思");
            capture("quiz");
            main(() -> {
                click("入住时要交多少押金？");
                check(find(a.shell, "答对了") != null && prefs.getBoolean(done, false), "comprehension scored");
                click("结束练习");
                a.onBackPressed();
                click("清空");
                click("收藏");
                check(find(a.shell, "问押金") != null, "saved filter");
                click("问押金");
                click("取消收藏");
                check(!prefs.getBoolean(saved, false), "bookmark removed");
                click("全部");
                edit(a.body).setText("验证码");
                check(find(a.shell, "收不到验证码") != null, "last group searchable");
                click("清空");
                click("预约就诊");
                check(find(a.shell, "挂号后找诊室") != null && find(a.shell, "问押金") == null, "topic filter");
                a.onBackPressed();
                check(find(a.shell, "找国际处") != null, "back resets filter");
                a.onBackPressed();
                check("desk".equals(a.screen), "back to desk");
            });
        } finally {
            SharedPreferences.Editor restore = prefs.edit();
            if (hadSave) restore.putBoolean(saved, wasSaved); else restore.remove(saved);
            if (hadDone) restore.putBoolean(done, wasDone); else restore.remove(done);
            restore.apply();
            main(() -> a.finish());
        }
    }

    private void capture(String name) throws Exception {
        test.waitForIdleSync();
        Thread.sleep(300);
        Bitmap shot = test.getUiAutomation().takeScreenshot();
        check(shot != null, "capture " + name);
        try (FileOutputStream stream = new FileOutputStream(new File(a.getCacheDir(), "life-" + name + ".jpg"))) {
            check(shot.compress(Bitmap.CompressFormat.JPEG, 92, stream), "write " + name);
        } finally { shot.recycle(); }
    }
}
