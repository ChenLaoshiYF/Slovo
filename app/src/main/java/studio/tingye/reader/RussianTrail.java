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
        wrong = b.getInt("trail.wrong", -1);
        answered = b.getBoolean("trail.answer");
        transcript = b.getBoolean("trail.transcript");
        review.clear();
        ArrayList<Integer> saved = b.getIntegerArrayList("trail.review");
        if (saved != null) review.addAll(saved);
        reviewIndex = b.getInt("trail.reviewIndex", 0);
    }

    private void resetQuestion() {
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
                map();
            } else question();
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

    private void map() throws JSONException {
        int done = completed();
        int stars = 0;
        for (int i = 0; i < done; i++) stars += prefs().getInt(PREFIX + "stars." + i, 0);
        LinearLayout route = a.body;
        LinearLayout menu = a.secondary();
        boolean wide = route != menu;
        LinearLayout line = a.box(false);
        a.wide(line, a.txt(done + " / " + lessons.length() + " 关    ★ " + stars, 15, PaperActivity.ink, true));
        int pending = errors().size();
        TextView retry = link("错题回练  " + pending, pending == 0 ? PaperActivity.muted : PaperActivity.hot, this::startReview);
        retry.setContentDescription("错题回练");
        line.addView(retry);
        a.add(menu, line, -2);
        if (wide) {
            a.gap(menu, 5);
            text(menu, "课程目录", 20, PaperActivity.ink, true);
            a.gap(menu, 12);
        }
        LinearLayout chapters = a.box(wide);
        for (int i = 0; i < stages.length(); i++) {
            final int index = i;
            JSONObject stage = stages.getJSONObject(i);
            boolean selected = chapter == i;
            String name = stage.getString("level") + "   " + stage.getString("title");
            TextView tab = link(wide ? name : String.valueOf(i + 1), selected ? PaperActivity.white : INKS[i], () -> {
                chapter = index;
                result = -1;
                repaint();
            });
            tab.setContentDescription("第 " + (i+1) + " 章，" + name);
            if (wide) {
                tab.setGravity(Gravity.CENTER_VERTICAL);
                a.pad(tab, 14, 6, 12, 6);
            }
            tab.setBackground(a.surface(selected ? INKS[i] : WASH[i], 12, 0));
            if (i > 0) a.gap(chapters, wide ? 7 : 4);
            if (wide) a.add(chapters, tab, -2); else a.wide(chapters, tab);
        }
        a.add(menu, chapters, -2);
        if (chapter != currentChapter()) {
            View resume = a.action("回到学习进度", R.drawable.s_arrow, false, () -> {
                chapter = currentChapter();
                result = -1;
                repaint();
            });
            a.add(menu, resume, -2);
        }
        if (result >= 0) {
            a.gap(route, 10);
            LinearLayout award = a.box(false);
            a.pad(award, 12, 9, 12, 9);
            award.setBackground(a.surface(0xfff6eacb, 12, 0));
            a.wide(award, a.txt(title(result) + "  ·  已通过", 14, PaperActivity.ink, true));
            award.addView(a.txt(stars(earned), 18, GOLD, true));
            a.add(route, award, -2);
        }
        JSONObject stage = stages.getJSONObject(chapter);
        a.gap(route, 14);
        LinearLayout bar = a.box(false);
        a.wide(bar, a.txt(stage.getString("title"), 20, PaperActivity.ink, true));
        int chapterDone = Math.max(0, Math.min(PER_STAGE, done - chapter * PER_STAGE));
        bar.addView(a.txt(stage.getString("level") + "   " + chapterDone + "/6", 13, INKS[chapter], true));
        a.add(route, bar, -2);
        a.gap(route, 5);
        text(route, stage.getString("caption"), 13, PaperActivity.muted, false);
        a.gap(route, 11);
        Route curve = new Route();
        int[] offsets = {3, 29, 46, 39, 16, 3};
        for (int j = 0; j < PER_STAGE; j++) {
            int index = chapter * PER_STAGE + j;
            boolean passed = index < done, active = index == done;
            int score = prefs().getInt(PREFIX + "stars." + index, 0);
            LinearLayout row = a.box(false);
            row.setMinimumHeight(a.dp(56));
            a.pad(row, offsets[j], 5, 8, 5);
            a.click(row, active ? WASH[chapter] : 0, 16, 0, () -> start(index));
            TextView number = a.txt(String.valueOf(index+1), 15,
                    passed || active ? PaperActivity.white : PaperActivity.muted, true);
            number.setGravity(Gravity.CENTER);
            number.setBackground(a.surface(active || passed ? INKS[chapter] : 0xffe5e8e2, 18, 0));
            row.addView(number, a.dp(36), a.dp(36));
            a.gap(row, 10);
            LinearLayout names = a.box(true);
            text(names, title(index), 16, passed || active ? PaperActivity.ink : PaperActivity.muted, active);
            if (passed && score > 0) text(names, stars(score), 12, GOLD, true);
            a.wide(row, names);
            a.gap(row, 4);
            String status = passed ? "重练" : active ? (prefs().getInt("course.step",0) > 0 ? "继续" : "开始") : "未解锁";
            row.addView(a.txt(status, 13, active || passed ? INKS[chapter] : PaperActivity.muted, active));
            row.setContentDescription("第 " + (index+1) + " 关，" + title(index) + "，" + status);
            a.add(curve, row, -2);
        }
        a.add(route, curve, -2);
    }

    /** Draw the path through the measured centers, including rows enlarged by the system font. */
    private final class Route extends LinearLayout {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final int color = INKS[chapter];
        final int passed = completed() - chapter * PER_STAGE;
        Route() {
            super(a);
            setOrientation(VERTICAL);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(a.dp(3));
            paint.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override protected void dispatchDraw(Canvas c) {
            float x = 0, y = 0;
            for (int i = 0; i < getChildCount(); i++) {
                LinearLayout row = (LinearLayout) getChildAt(i);
                View node = row.getChildAt(0);
                float endX = node.getLeft() + node.getWidth()/2f;
                float endY = row.getTop() + node.getTop() + node.getHeight()/2f;
                if (i > 0) {
                    float mid = (endY+y)/2f;
                    path.reset();
                    path.moveTo(x,y);
                    path.cubicTo(x,mid,endX,mid,endX,endY);
                    paint.setColor(i <= passed ? color : 0xffc4d2ca);
                    c.drawPath(path,paint);
                }
                x = endX;
                y = endY;
            }
            super.dispatchDraw(c);
        }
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
        text(prompt, title(lesson) + "  ·  " + (step+1) + "/" + count(lesson), 19, PaperActivity.ink, true);
        LinearLayout trail = a.box(false);
        for (int i = 0; i < count(lesson); i++) {
            if (i > 0) a.gap(trail, 5);
            View dash = new View(a);
            dash.setBackground(a.surface(i <= step ? INKS[lesson / PER_STAGE] : 0xffd9ded8, 2, 0));
            trail.addView(dash, new LinearLayout.LayoutParams(0, a.dp(4), 1));
        }
        a.gap(prompt, 12);
        a.add(prompt, trail, -2);
        a.gap(prompt, 17);

        boolean gap = step == 3;
        JSONObject fill = gap ? unit.getJSONObject("gap") : null;
        JSONArray pair = gap ? null : items.getJSONArray(step);
        String ru = gap ? fill.getString("prompt").replace("___", fill.getJSONArray("answers").getString(0))
                : pair.getString(0);
        String explanation = gap ? fill.getString("why") : pair.getString(1);
        String[] instructions = {"选出这句的意思", "听一句俄语，选出它的意思", "这句话用俄语怎么说？", "选一个词填进去"};
        text(prompt, instructions[step], 14, PaperActivity.muted, false);
        a.gap(prompt, 10);
        if (step == 2) text(prompt, explanation, 20, PaperActivity.ink, true);
        else if (step != 1 || transcript) {
            String sample = gap ? fill.getString("prompt") : ru;
            a.add(prompt, a.serif(sample, sample.length() > 33 ? 21 : 25, PaperActivity.ink), -2);
        }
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
        a.gap(options, 10);
        int correct = gap ? 0 : step;
        if (answered) {
            text(options, wrong < 0 ? "答对了" : "这次答对了", 15, PaperActivity.blue, true);
            a.gap(options, 8);
            if ((step != 0 && !(step == 1 && transcript)) || options != prompt) a.add(options, a.serif(ru, 21, PaperActivity.ink), -2);
            if (step != 2 || options != prompt) {
                a.gap(options, 6);
                text(options, explanation, 16, PaperActivity.ink, false);
            }
            a.gap(options, 12);
            PracticeGrid next = new PracticeGrid(a, false);
            next.addView(a.action("继续", R.drawable.s_arrow, true, this::advance));
            next.addView(a.action("再听一遍", R.drawable.s_audio, false, () -> a.voice.playExtracted(ru)));
            a.add(options, next, -2);
            return;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < 3; i++) order.add(i);
        Collections.shuffle(order, new Random(53L + questionId() * 137L + (reviewing ? 29 : 0)));
        for (int index : order) {
            String choice = gap ? fill.getJSONArray("answers").getString(index)
                    : items.getJSONArray(index).getString(step == 2 ? 0 : 1);
            TextView button = a.txt(choice, 16, index == wrong ? PaperActivity.hot : PaperActivity.ink, false);
            button.setMinimumHeight(a.dp(50));
            a.pad(button, 14, 11, 14, 11);
            a.click(button, index == wrong ? 0xfff9e5d9 : 0xdffdfcf7, 13,
                    index == wrong ? 0x89c27352 : 0x54819d94, () -> answer(index, correct));
            if (index == wrong) button.setEnabled(false);
            a.add(options, button, -2);
            a.gap(options, 7);
        }
        if (wrong >= 0) {
            text(options, "再试一次。", 14, PaperActivity.hot, true);
            if (gap) text(options, explanation, 14, PaperActivity.muted, false);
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
