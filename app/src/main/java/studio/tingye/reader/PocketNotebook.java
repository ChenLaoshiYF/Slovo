package studio.tingye.reader;

import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import org.json.*;

/** Local reading history, bilingual keepsakes and scenery choices. */
final class PocketNotebook {
  private final WordActivity a;
  PocketNotebook(WordActivity activity) { a = activity; }

  private SharedPreferences prefs() { return a.getPreferences(0); }

  private JSONArray list(String key) {
    try { return new JSONArray(prefs().getString(key, "[]")); }
    catch (JSONException invalid) { return new JSONArray(); }
  }

  private boolean contains(String key, String ru) {
    JSONArray all = list(key);
    for (int i=0; i<all.length(); i++) if (all.optJSONArray(i).optString(0).equals(ru)) return true;
    return false;
  }

  private void update(String key, JSONArray item, boolean add, int limit) {
    JSONArray previous = list(key), result = new JSONArray();
    if (add) result.put(item);
    for (int i=0; i<previous.length() && result.length()<limit; i++) {
      JSONArray row = previous.optJSONArray(i);
      if (row != null && !row.optString(0).equals(item.optString(0))) result.put(row);
    }
    prefs().edit().putString(key, result.toString()).apply();
  }

  void remember(Lexicon.Word w) {
    update("recentWords", new JSONArray().put(w.ru).put(w.zh).put(w.k).put(w.pos), true, 8);
  }

  void recent(LinearLayout host) {
    JSONArray all = list("recentWords");
    if (all.length()==0) return;
    if(a.frosted){a.gap(host,10);host=Journal.page(a,host);}
    a.subhead(host, "最近查过");
    for (int i=0; i<all.length(); i++) {
      JSONArray r = all.optJSONArray(i);
      Lexicon.Word w = new Lexicon.Word(r.optString(2), r.optString(0), r.optString(1), r.optString(3));
      a.row(host,w.ru,a.brief(w.zh),R.drawable.s_search,()->a.open(w,"search"));
    }
    a.add(host, a.action("清空查词记录",0,false,()->new FeedbackDialog(a)
        .setTitle("清空最近查过的词？").setMessage("已加入词库的词会保留。")
        .setNegativeButton("保留",null).setPositiveButton("清空",(d,i)->{
          prefs().edit().remove("recentWords").apply(); a.lookup();
        }).show()),-2);
  }

  void postcardActions(LinearLayout panel, String[] entry, int location) {
    JSONArray item = new JSONArray().put(entry[0]).put(entry[1]).put(entry[2]).put(location);
    a.gap(panel,14);
    LinearLayout controls = a.box(false);
    a.add(panel,controls,-2);
    drawPostcardActions(controls,item);
    a.row(panel,"收藏的明信片","",R.drawable.s_book,()->a.show("keepsakes"));
  }

  private void drawPostcardActions(LinearLayout controls, JSONArray item) {
    controls.removeAllViews();
    String ru = item.optString(0);
    boolean saved = contains("postcards",ru);
    a.wide(controls,a.action("听俄语原句",R.drawable.s_audio,false,()->a.voice.play(ru)));
    a.gap(controls,8);
    a.wide(controls,a.action(saved ? "取消收藏" : "收藏这句", saved ? R.drawable.s_check : R.drawable.s_plus,false,()->{
      update("postcards",item,!saved,Integer.MAX_VALUE);
      drawPostcardActions(controls,item);
    }));
  }

  void collection() {
    JSONArray saved = list("postcards");
    a.section("我的摘句", saved.length()+" 句");
    if (saved.length()==0) {
      a.feedback.inline(a.body,"empty","在明信片上点「收藏这句」，就能在这里重读。","去读明信片",()->a.show("quotes"));
    }
    for (int i=0;i<saved.length();i++) {
      JSONArray r=saved.optJSONArray(i);
      a.add(a.body,a.serif(r.optString(0),22,a.ink),-2);
      a.gap(a.body,6); a.add(a.body,a.txt(r.optString(1),16,a.ink,false),-2);
      a.gap(a.body,6); a.add(a.body,a.txt(r.optString(2),14,a.muted,false),-2);
      a.gap(a.body,10);
      LinearLayout controls=a.box(false);
      a.wide(controls,a.action("听这句",R.drawable.s_audio,false,()->a.voice.play(r.optString(0))));
      a.gap(controls,8);
      a.wide(controls,a.action("移出收藏",0,false,()->{
        update("postcards",r,false,Integer.MAX_VALUE); a.show("keepsakes");
      }));
      a.add(a.body,controls,-2); a.gap(a.body,16); a.rule(a.body); a.gap(a.body,12);
    }
  }

}
