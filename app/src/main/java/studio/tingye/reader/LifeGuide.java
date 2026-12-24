package studio.tingye.reader;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import static studio.tingye.reader.PaperActivity.*;

final class LifeGuide {
    private static final int PAGE = 10;
    private final WordActivity a;
    private SharedPreferences prefs;
    private final List<Scene> scenes = new ArrayList<>(), matches = new ArrayList<>();
    private final List<String> groups = new ArrayList<>();
    private String query = "", group = "";
    private int opened = -1, page, scrollY;
    private boolean practising, revealed;
    private int[] options;
    private int mistake = -1;

    private static final class Scene {
        final int index;
        final String topic, title, ask, meaning, reply, translation, tip, search, id;
        Scene(int index, JSONObject section, JSONArray row) throws JSONException {
            this.index = index;
            topic = section.getString("name");
            tip = section.getString("tip");
            title = row.getString(0);
            ask = row.getString(1);
            meaning = row.getString(2);
            reply = row.getString(3);
            translation = row.getString(4);
            id = section.getString("id") + "." + title;
            search = Lexicon.key(topic + " " + title + " " + ask + " " + meaning + " " + reply + " " + translation);
        }
    }

    LifeGuide(WordActivity activity) {
        a = activity;
    }

    private void load() throws Exception {
        if (!scenes.isEmpty()) return;
        prefs = a.getSharedPreferences("life-guide", 0);
        StringBuilder source = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                a.getAssets().open("life-guide.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) source.append(line);
        }
        JSONArray data = new JSONArray(source.toString());
        List<Scene> loaded = new ArrayList<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject section = data.getJSONObject(i);
            JSONArray rows = section.getJSONArray("items");
            for (int j = 0; j < rows.length(); j++) {
                loaded.add(new Scene(loaded.size(), section, rows.getJSONArray(j)));
            }
        }
        scenes.addAll(loaded);
        groups.add("");
        groups.add("收藏");
        for (Scene scene : scenes) if (!groups.contains(scene.topic)) groups.add(scene.topic);
    }

    void save(Bundle b) {
        b.putString("life.query", query);
        b.putString("life.group", group);
        b.putInt("life.open", opened);
        b.putInt("life.page", page);
        b.putIntArray("life.options", options);
        b.putBoolean("life.practice", practising);
        b.putBoolean("life.answer", revealed);
        b.putInt("life.mistake", mistake);
    }

    void restore(Bundle b) {
        query = b.getString("life.query", "");
        group = b.getString("life.group", "");
        opened = b.getInt("life.open", -1);
        page = b.getInt("life.page", 0);
        options = b.getIntArray("life.options");
        practising = b.getBoolean("life.practice");
        revealed = b.getBoolean("life.answer");
        mistake = b.getInt("life.mistake", -1);
    }

    boolean back() {
        if (!"life".equals(a.screen)) return false;
        if (practising) practising = false;
        else if (opened >= 0) opened = -1;
        else if (!query.isEmpty() || !group.isEmpty()) {
            query = group = "";
            page = scrollY = 0;
        } else return false;
        a.show("life");
        return true;
    }

    private boolean saved(Scene scene) { return prefs.getBoolean("saved." + scene.id, false); }

    private void filter() {
        matches.clear();
        String token = Lexicon.key(query);
        for (Scene scene : scenes) {
            boolean chosen = group.isEmpty() || group.equals(scene.topic) || (group.equals("收藏") && saved(scene));
            if (chosen && scene.search.contains(token)) matches.add(scene);
        }
        page = Math.max(0, Math.min(page, (matches.size() - 1) / PAGE));
    }

    void render() {
        try {
            load();
        } catch (Exception e) {
            a.add(a.body, a.txt("生活手册读取失败，请重新打开。", 15, muted, false), -2);
            return;
        }
        filter();
        if (opened >= scenes.size()) opened = -1;
        LinearLayout side = a.secondary();
        if (side != a.body || opened < 0) {
            catalog(side == a.body ? null : side);
        } else {
            detail(a.body, scenes.get(opened));
        }
    }

    private TextView link(String text, Runnable action) {
        TextView v = a.txt(text, 14, blue, true);
        v.setGravity(Gravity.CENTER);
        a.click(v, 0, 8, 0, action);
        v.setMinimumHeight(a.dp(40));
        a.pad(v, 8, 5, 8, 5);
        return v;
    }

    private void catalog(LinearLayout side) {
        LinearLayout header = a.box(false);
        a.pad(header, 12, 0, 4, 0);
        header.setBackground(a.surface(PaperActivity.panel, 2, PaperActivity.line));
        a.sym(header, R.drawable.s_search, blue, 17);
        EditText input = new EditText(a);
        input.setHint("搜场景、中文或俄语");
        input.setContentDescription("搜索生活场景");
        input.setTextSize(15);
        input.setTextColor(ink);
        input.setHintTextColor(muted);
        input.setSingleLine();
        input.setBackground(null);
        input.setText(query);
        input.setSelection(input.length());
        input.setMinimumHeight(a.dp(40));
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v, id, event) -> { a.hideKeys(); return true; });
        a.pad(input, 8, 0, 4, 0);
        a.wide(header, input);
        TextView clear = link("清空", () -> input.setText(""));
        clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        header.addView(clear);
        a.add(a.body, header, -2);

        HorizontalScrollView strip = new HorizontalScrollView(a);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = a.box(false);
        strip.addView(chips, -2, -2);
        a.add(a.body, strip, -2);
        for (String name : groups) {
            TextView chip = link(name.isEmpty() ? "全部" : name, () -> {
                group = name;
                page = scrollY = 0;
                opened = -1;
                practising = false;
                a.show("life");
            });
            chips.addView(chip);
            if (group.equals(name)) {
                chip.setSelected(true);
                chip.setTextColor(hot);
                chip.post(() -> strip.scrollTo(Math.max(0, chip.getLeft() - a.dp(80)), 0));
            }
        }

        LinearLayout list = a.box(true);
        a.add(a.body, list, -2);
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void afterTextChanged(Editable s) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s.toString();
                clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                page = scrollY = 0;
                opened = -1;
                practising = false;
                filter();
                results(list, side);
            }
        });
        results(list, side);
        if (scrollY > 0) a.scroll.post(() -> a.scroll.scrollTo(0, scrollY));
    }

    private void results(LinearLayout list, LinearLayout side) {
        list.removeAllViews();
        if (side != null) side.removeAllViews();
        if (matches.isEmpty()) {
            a.add(list, a.txt(group.equals("收藏") && query.isEmpty() ? "点开一段对话，轻点「收藏」就能留在这里。"
                    : "没找到，试试其他说法或切换到全部。", 15, muted, false), -2);
            if (side != null && opened >= 0) detail(side, scenes.get(opened));
            return;
        }
        LinearLayout head = a.box(false);
        int done = 0;
        for (Scene scene : matches) if (prefs.getBoolean("done." + scene.id, false)) done++;
        a.wide(head, a.txt(matches.size() + " 个场景  ·  已练 " + done, 13, muted, false));
        head.addView(link("听力小测", () -> quiz(matches.get(page * PAGE))));
        a.add(list, head, -2);
        int first = page * PAGE;
        for (int i = first; i < Math.min(first + PAGE, matches.size()); i++) {
            Scene scene = matches.get(i);
            LinearLayout row = a.box(false);
            LinearLayout copy = a.box(true);
            boolean active = side != null && scene.index == (opened < 0 ? matches.get(first).index : opened);
            a.click(row, active ? PaperActivity.panel : 0, 10, 0, () -> {
                scrollY = a.scroll.getScrollY();
                opened = scene.index;
                practising = false;
                a.show("life");
            });
            a.pad(row,8,4,8,4);
            row.setSelected(active);row.setContentDescription(scene.title);
            row.setMinimumHeight(a.dp(40));
            LinearLayout title = a.box(false);
            a.wide(title, a.txt(scene.title, 15, ink, true));
            title.addView(a.txt(saved(scene) ? "已收藏" : scene.topic, 12, saved(scene) ? hot : muted, false));
            a.add(copy, title, -2);
            a.gap(copy, 3);
            TextView hint = a.serif(scene.ask, 14, muted);
            hint.setSingleLine();
            hint.setEllipsize(TextUtils.TruncateAt.END);
            a.add(copy, hint, -2);
            a.wide(row, copy);
            a.gap(row, 9);
            a.sym(row, R.drawable.s_arrow, blue, 12);
            a.rule(list);
            a.add(list, row, -2);
        }
        if (matches.size() > PAGE) {
            LinearLayout controls = a.box(false);
            if (page > 0) controls.addView(link("上一页", () -> changePage(-1)));
            TextView indicator = a.txt((page + 1) + " / " + ((matches.size() + PAGE - 1) / PAGE), 13, muted, false);
            indicator.setGravity(Gravity.CENTER);
            a.wide(controls, indicator);
            if (first + PAGE < matches.size()) controls.addView(link("下一页", () -> changePage(1)));
            a.add(list, controls, -2);
        }
        if (side != null) {
            detail(side, opened < 0 ? matches.get(first) : scenes.get(opened));
            a.sideScroll.scrollTo(0, 0);
        }
    }

    private void changePage(int delta) {
        page += delta;
        scrollY = 0;
        opened = -1;
        practising = false;
        a.show("life");
    }

    private void detail(LinearLayout host, Scene scene) {
        a.gap(host, 6);
        if (practising && !revealed) {
            question(host, scene);
            return;
        }
        if (practising) {
            a.add(host, a.txt(mistake < 0 ? "答对了" : "这次记住了", 14, blue, true), -2);
            a.gap(host, 4);
        }
        LinearLayout meta = a.box(false);
        a.wide(meta, a.txt(scene.topic, 13, muted, false));
        TextView bookmark = link(saved(scene) ? "取消收藏" : "收藏", () -> {
            boolean value = !saved(scene);
            prefs.edit().putBoolean("saved." + scene.id, value).apply();
            if (!value && group.equals("收藏")) {
                opened = -1;
                practising = false;
            }
            a.show("life");
        });
        bookmark.setContentDescription(saved(scene) ? "取消收藏此场景" : "收藏此场景");
        meta.addView(bookmark);
        a.add(host, meta, -2);
        a.add(host, a.txt(scene.title, 19, ink, true), -2);
        line(host, "你可以说", scene.ask, scene.meaning);
        a.rule(host);
        line(host, "对方可能会说", scene.reply, scene.translation);
        LinearLayout note = a.box(true);
        note.setBackground(a.surface(PaperActivity.panel, 2, 0));
        a.pad(note, 12, 10, 12, 10);
        a.add(note, a.txt(scene.tip, 14, blue, false), -2);
        a.add(host, note, -2);
        a.gap(host, 8);
        LinearLayout actions = a.box(false);
        if (practising) {
            actions.addView(link("结束练习", () -> { practising = false; a.show("life"); }));
        } else {
            actions.addView(link("练这句", () -> quiz(scene)));
        }
        if (matches.size() > 1) {
            int next = (matches.indexOf(scene) + 1) % matches.size();
            Scene target = matches.get(next);
            a.wide(actions, new View(a));
            actions.addView(a.action(practising ? "下一题" : "下个场景", 0, true, () -> {
                scrollY = 0;
                page = next / PAGE;
                if (practising) quiz(target);
                else { opened = target.index; a.show("life"); }
            }));
        }
        a.add(host, actions, -2);
    }

    private void line(LinearLayout host, String label, String ru, String zh) {
        LinearLayout tools = a.box(false);
        a.wide(tools, a.txt(label, 13, muted, true));
        tools.addView(link("慢速", () -> a.voice.playSlow(ru)));
        tools.addView(a.iconButton(R.drawable.s_audio, "朗读 " + ru, () -> a.voice.playExtracted(ru)), a.dp(36), a.dp(36));
        a.add(host, tools, -2);
        TextView words = a.serif(ru, 20, ink);
        words.setTextIsSelectable(true);
        a.add(host, words, -2);
        a.gap(host, 5);
        a.add(host, a.txt(zh, 15, muted, false), -2);
        a.gap(host, 13);
    }

    private void quiz(Scene scene) {
        List<Integer> nearby = new ArrayList<>();
        for (Scene other : scenes) if (scene.topic.equals(other.topic) && scene != other) nearby.add(other.index);
        Collections.shuffle(nearby);
        List<Integer> choice = new ArrayList<>(nearby.subList(0, 2));
        choice.add(scene.index);
        Collections.shuffle(choice);
        options = new int[] {choice.get(0), choice.get(1), choice.get(2)};
        opened = scene.index;
        practising = true;
        revealed = false;
        mistake = -1;
        a.show("life");
        a.voice.playExtracted(scene.ask);
    }

    private void question(LinearLayout host, Scene scene) {
        a.section(host, "听一句，选意思", scene.topic);
        LinearLayout play = a.box(false);
        a.wide(play, a.action("再听一次", R.drawable.s_audio, true, () -> a.voice.playExtracted(scene.ask)));
        a.gap(play, 8);
        a.wide(play, a.action("慢速", 0, false, () -> a.voice.playSlow(scene.ask)));
        a.add(host, play, -2);
        a.gap(host, 7);
        for (int index : options) {
            Scene option = scenes.get(index);
            TextView button = a.txt(option.meaning, 16, index == mistake ? hot : ink, false);
            a.pad(button, 12, 10, 12, 10);
            button.setMinimumHeight(a.dp(40));
            a.click(button, index == mistake ? PaperActivity.paper : PaperActivity.panel, 10, 0, () -> {
                if (scene == option) {
                    prefs.edit().putBoolean("done." + scene.id, true).apply();
                    revealed = true;
                } else mistake = index;
                a.show("life");
            });
            button.setEnabled(index != mistake);
            a.add(host, button, -2);
            a.gap(host, 8);
        }
        if (mistake >= 0) a.add(host, a.txt("再听一遍，注意关键词。", 14, hot, false), -2);
        host.addView(link("看原文", () -> { practising = false; a.show("life"); }));
    }
}
