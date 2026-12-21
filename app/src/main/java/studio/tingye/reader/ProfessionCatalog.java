package studio.tingye.reader;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Small read-only index of discipline-specific senses. All work runs on the dictionary worker. */
final class ProfessionCatalog {
  static final String ALL = "pro.all";
  private final WordActivity activity;
  private SQLiteDatabase index;

  ProfessionCatalog(WordActivity activity) {
    this.activity = activity;
  }

  private synchronized SQLiteDatabase database() throws IOException {
    if (index == null) {
      index = TopicLibrary.openIndex(activity, "professions.bin", "professions-v1.sqlite");
    }
    return index;
  }

  synchronized void close() {
    if (index != null) index.close();
    index = null;
  }

  static final class Subject {
    final String id, section, title;
    final int total, core;

    Subject(Cursor row) {
      id = row.getString(0);
      section = row.getString(1);
      title = row.getString(2);
      total = row.getInt(3);
      core = row.getInt(4);
    }
  }

  List<Subject> subjects() throws IOException {
    List<Subject> result = new ArrayList<>();
    String sql = "SELECT s.id,s.section,s.title,count(*),sum(t.core) FROM subjects s "
        + "JOIN terms t ON s.id=t.g GROUP BY s.id ORDER BY s.ord";
    try (Cursor row = database().rawQuery(sql, null)) {
      while (row.moveToNext()) result.add(new Subject(row));
    }
    return result;
  }

  int previousPosition(String group, int oldIndex) throws IOException {
    try (Cursor row = database().rawQuery("SELECT rank FROM terms WHERE g=? AND previous=?",
        new String[]{group, String.valueOf(oldIndex)})) {
      return row.moveToFirst() ? row.getInt(0) : 0;
    }
  }

  TopicLibrary.Result browse(String group, String search, boolean coreOnly, int start, int limit)
      throws IOException {
    boolean across = ALL.equals(group);
    List<String> args = new ArrayList<>();
    String where = " FROM terms t JOIN subjects s ON s.id=t.g WHERE 1=1";
    if (!across) {
      where += " AND t.g=?";
      args.add(group);
    }
    if (coreOnly) where += " AND t.core=1";
    if (!search.isEmpty()) {
      // Search the headword and Chinese definitions, not unrelated words in a Russian gloss.
      where += search.matches(".*[一-鿿].*") ? " AND instr(t.zh,?)>0" : " AND instr(t.k,?)>0";
      args.add(search);
    }
    TopicLibrary.Result result = new TopicLibrary.Result();
    try (Cursor row = database().rawQuery("SELECT count(*)" + where, args.toArray(new String[0]))) {
      if (row.moveToFirst()) result.total = row.getInt(0);
    }
    String order = " ORDER BY ";
    if (!search.isEmpty()) {
      order += "CASE WHEN t.k=? OR t.zh=? THEN 0 WHEN instr(t.k,?)=1 OR instr(t.zh,?)=1 THEN 1 ELSE 2 END,";
      for (int i = 0; i < 4; i++) args.add(search);
    }
    order += across ? "t.core DESC,t.rank,s.ord" : "t.rank";
    String sql = "SELECT t.k,t.ru,t.zh,t.pos,s.title" + where + order + " LIMIT ? OFFSET ?";
    args.add(Integer.toString(limit));
    args.add(Integer.toString(start));
    try (Cursor row = database().rawQuery(sql, args.toArray(new String[0]))) {
      while (row.moveToNext()) {
        String meaning = row.getString(2);
        if (across) meaning += "\n所属专业 · " + row.getString(4);
        result.rows.add(new Lexicon.Word(row.getString(0), row.getString(1), meaning, row.getString(3)));
      }
    }
    return result;
  }

  /** Extend app-wide search with the edited bilingual terms; keep general dictionary entries intact. */
  void supplement(String query, List<Lexicon.Word> found, boolean exact) throws IOException {
    if (query.isEmpty() || query.length() > 100) return;
    boolean chinese = query.matches(".*[一-鿿].*");
    if (!chinese && !query.matches("[а-я].*")) return;
    String column = chinese ? "zh" : "k";
    String clause = exact ? column + "=?" : "instr(" + column + ",?)>0";
    String sql = "SELECT k,ru,zh,pos FROM terms WHERE core=1 AND " + clause
        + " ORDER BY (" + column + "=?) DESC, length(k),k LIMIT 16";
    Set<String> seen = new HashSet<>();
    for (Lexicon.Word word : found) seen.add(word.k);
    int insertion = 0;
    try (Cursor row = database().rawQuery(sql, new String[]{query,query})) {
      while (row.moveToNext()) {
        String key = row.getString(0);
        if (!seen.add(key)) continue;
        Lexicon.Word word = new Lexicon.Word(key, row.getString(1), row.getString(2), row.getString(3));
        if (key.equals(query) || word.zh.equals(query)) found.add(insertion++, word);
        else if (found.size() < 36) found.add(word);
      }
    }
  }
}
