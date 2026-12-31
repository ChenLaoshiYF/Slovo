package studio.tingye.reader;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

final class StudyStore extends SQLiteOpenHelper {
  static final int MAX_NEW_WORDS = 9999;
  private static final int NEW_PER_ROUND = 100;
  private static final int REVIEWS_PER_ROUND = 25;
  static final class Card {
    String k, ru, zh, pos, note = "", image = "";
    int seen, hits, miss;
    double half = 2;
    long first, last, due;

    Card(Lexicon.Word w) {
      k = w.k;
      ru = w.ru;
      zh = w.zh;
      pos = w.pos;
    }

    Lexicon.Word word() {
      return new Lexicon.Word(k, ru, zh, pos);
    }
    Card copy() {
      Card c = new Card(word());
      c.note = note; c.image = image; c.seen = seen; c.hits = hits; c.miss = miss;
      c.half = half; c.first = first; c.last = last; c.due = due;
      return c;
    }
  }

  static final class Session {
    final ArrayList<String> queue = new ArrayList<>();
    final HashSet<String> retry = new HashSet<>();
    String day;
    int index, right;

    boolean active() {
      return index < queue.size();
    }
    Session copy() {
      Session s = new Session();
      s.queue.addAll(queue); s.retry.addAll(retry);
      s.day = day; s.index = index; s.right = right;
      return s;
    }

    JSONObject json() throws JSONException {
      return new JSONObject()
          .put("q", new JSONArray(queue))
          .put("r", new JSONArray(retry))
          .put("i", index)
          .put("ok", right)
          .put("d", day);
    }
  }

  final LinkedHashMap<String, Card> cards = new LinkedHashMap<>();
  final double[] weights = MemoryModel.PRIOR.clone();
  Session session = new Session();
  String plan = "";
  int goal = 10, adjustments = 0;
  final Lexicon lex;

  private final SharedPreferences switches;
  private volatile RecallLens reading;
  private volatile long rebuildAt;
  void invalidatePortrait(){reading=null;}
  synchronized RecallLens portrait(){
    long now=System.currentTimeMillis();
    RecallLens value=reading;
    if(value==null||now>=rebuildAt||now+60000L<rebuildAt||value.paused!=switches.getBoolean(RecallLens.PAUSE,false)){
      value=RecallLens.load(this,switches,now);rebuildAt=now+60000L;reading=value;
    }
    return value;
  }

  StudyStore(Context c, Lexicon lex) throws JSONException {
    super(c, "slovo-study.db", null, 6);
    switches=c instanceof WordActivity?((WordActivity)c).getPreferences(0):c.getSharedPreferences("WordActivity",0);
    this.lex = lex;
    setWriteAheadLoggingEnabled(true);
    try (Cursor cur =
        getReadableDatabase().rawQuery("select * from cards order by last desc", null)) {
      while (cur.moveToNext()) {
        Card card =
            new Card(
                new Lexicon.Word(
                    cur.getString(0), cur.getString(1), cur.getString(2), cur.getString(3)));
        card.seen = cur.getInt(4);
        card.hits = cur.getInt(5);
        card.miss = cur.getInt(6);
        card.half = cur.getDouble(7);
        card.first = cur.getLong(8);
        card.last = cur.getLong(9);
        card.due = cur.getLong(10);
        card.note = cur.getString(11);
        card.image = cur.getString(12);
        Lexicon.Word current = lex.publishedWord(card.k);
        if (current != null && !"自录词".equals(card.pos)) card.pos = current.pos;
        cards.put(card.k, card);
      }
    }
    try (Cursor cur =
        getReadableDatabase().rawQuery("select book,k from shelf_words order by rowid", null)) {
      while (cur.moveToNext()) {
        Lexicon.Book b = lex.book(cur.getString(0));
        String k = cur.getString(1);
        if (!b.words.contains(k)) b.words.add(k);
      }
    }
    plan = get("plan", "travel");
    if (plan.isEmpty()) plan = "travel";
    try { goal = Math.max(0, Math.min(MAX_NEW_WORDS,Integer.parseInt(get("goal", "10")))); }
    catch (NumberFormatException ignored) { goal = 10; }
    adjustments = Integer.parseInt(get("adjustments", "0"));
    JSONArray model = new JSONArray(get("theta", "[]"));
    for (int i = 0; i < weights.length && i < model.length(); i++)
      weights[i] = MemoryModel.boundedWeight(i, model.optDouble(i, MemoryModel.PRIOR[i]));
    JSONObject j = new JSONObject(get("session", "{}"));
    if (today().equals(j.optString("d"))) {
      session.day = today();
      session.index = j.optInt("i");
      session.right = j.optInt("ok");
      JSONArray q = j.getJSONArray("q"), r = j.getJSONArray("r");
      for (int i = 0; i < q.length(); i++) session.queue.add(q.getString(i));
      for (int i = 0; i < r.length(); i++) session.retry.add(r.getString(i));
    }
  }

  @Override
  public void onCreate(SQLiteDatabase d) {
    d.execSQL(
        "create table cards(k text primary key,ru text,zh text,pos text,seen integer,hits"
            + " integer,miss integer,half real,first integer,last integer,due integer,note"
            + " text,image text)");
    d.execSQL("create table prefs(k text primary key,v text)");
    d.execSQL("create table activity(day text,k text,n integer,primary key(day,k))");
    createShelf(d);
    createLog(d);
    createChat(d);
    addEvidenceColumns(d);
    RecallLens.create(d);
  }

  @Override
  public void onUpgrade(SQLiteDatabase d, int a, int b) {
    if (a < 2) {
      createShelf(d);
      d.execSQL(
          "insert or ignore into shelf_words(book,k) select 'mine',k from cards where seen=0 or"
              + " note<>'' or image<>''");
    }
    if (a < 3) createLog(d);
    if (a < 4) createChat(d);
    if (a < 5) addEvidenceColumns(d);
    if (a < 6) RecallLens.create(d);
  }

  private static void addEvidenceColumns(SQLiteDatabase db) {
    // NULL preserves the unknown origin of historical grades and mixed chat vocabulary.
    db.execSQL("alter table review_log add column source text");
    db.execSQL("alter table review_log add column calibrated integer not null default 0");
    db.execSQL("alter table chat_practice add column reply_words text");
  }

  static void createChat(SQLiteDatabase db) {
    db.execSQL("create table chat_practice(id integer primary key, task text not null, words text not null, at integer not null)");
  }

  void clearChat() { getWritableDatabase().delete("chat_practice",null,null);invalidatePortrait(); }

  void recordChat(String task,Set<String> words,Set<String> replyWords) {
    SQLiteDatabase db=getWritableDatabase();
    db.beginTransaction();
    try {
      db.execSQL("insert into chat_practice(task,words,reply_words,at) values(?,?,?,?)",
          new Object[]{task,String.join(" ",words),String.join(" ",replyWords),System.currentTimeMillis()});
      db.execSQL("delete from chat_practice where id <= (select max(id)-256 from chat_practice)");
      db.setTransactionSuccessful();
    } finally { db.endTransaction(); }
    invalidatePortrait();
  }

  Map<String,Double> interests() {
    Map<String,Double> scores=new HashMap<>();
    long now=System.currentTimeMillis();
    try(Cursor c=getReadableDatabase().rawQuery("select words,at,reply_words from chat_practice",null)) {
      while(c.moveToNext()) {
        double weight=Math.pow(.5,Math.max(0,now-c.getLong(1))/(14.0*MemoryModel.DAY));
        boolean legacy = c.isNull(2);
        if (!legacy) {
          for (String token : c.getString(0).split(" "))
            if (!token.isEmpty()) scores.merge(token,weight,Double::sum);
        }
        String context = c.getString(legacy ? 0 : 2);
        if (!context.isEmpty()) {
          String[] tokens = context.split(" ");
          // A long explanation gets the same total interest weight as a short one.
          double share = .4 * weight / tokens.length;
          for (String token : tokens) scores.merge(token,share,Double::sum);
        }
      }
    }
    return scores;
  }

  int[] chatHabits() {
    try(Cursor c=getReadableDatabase().rawQuery("select count(distinct task),count(*),count(distinct date(at/1000,'unixepoch','localtime')) from chat_practice",null)) {
      c.moveToFirst();return new int[]{c.getInt(0),c.getInt(1),c.getInt(2)};
    }
  }

  static void createLog(SQLiteDatabase d) {
    d.execSQL("create table review_log(id integer primary key,k text not null,at integer not null,"
        + "grade integer not null,prior real,half real not null,next_due integer not null,book text not null)");
    d.execSQL("create index review_time on review_log(at)");
    d.execSQL("create index review_word_time on review_log(k,at)");
  }

  static void createShelf(SQLiteDatabase d) {
    d.execSQL("create table if not exists shelf_words(book text,k text,primary key(book,k))");
  }

  int addToBook(String bookKey, Collection<Lexicon.Word> words) throws JSONException {
    SQLiteDatabase db = getWritableDatabase();
    Lexicon.Book book = lex.book(bookKey);
    LinkedHashMap<String, Card> newCards = new LinkedHashMap<>();
    LinkedHashSet<String> added = new LinkedHashSet<>();
    boolean reset = false;
    db.beginTransaction();
    try {
      for (Lexicon.Word word : words) {
        if (book.words.contains(word.k) || !added.add(word.k)) continue;
        if (!cards.containsKey(word.k) && !newCards.containsKey(word.k)) {
          Card card = new Card(word);
          writeCard(card);
          newCards.put(word.k, card);
        }
        ContentValues values = new ContentValues();
        values.put("book", bookKey);
        values.put("k", word.k);
        db.insertOrThrow("shelf_words", null, values);
      }
      reset = !added.isEmpty() && bookKey.equals(plan) && session.index == 0;
      if (reset) put("session", "{}");
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
    cards.putAll(newCards);
    book.words.addAll(added);
    if (reset) session = new Session();
    return added.size();
  }

  static String today() {
    return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
  }

  static long midnight() {
    Calendar c = Calendar.getInstance();
    c.set(Calendar.HOUR_OF_DAY, 0);
    c.set(Calendar.MINUTE, 0);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
    return c.getTimeInMillis();
  }

  int todayCount() {
    try (Cursor c =
        getReadableDatabase()
            .rawQuery("select count(*) from activity where day=?", new String[] {today()})) {
      c.moveToFirst();
      return c.getInt(0);
    }
  }

  int todayNew() {
    long start = midnight();
    int n = 0;
    for (Card c : cards.values()) if (c.first >= start) n++;
    return n;
  }

  int newRemaining() {
    int limit = Math.max(0,goal-todayNew());
    if (limit == 0) return 0;
    int available = 0;
    for (String key : lex.book(plan).words) {
      Card card = cards.get(key);
      if ((card == null || card.seen == 0) && ++available == limit) return limit;
    }
    return available;
  }

  int due() {
    int n = 0;
    long now = System.currentTimeMillis();
    for (Card c : cards.values()) if (c.seen > 0 && c.due <= now) n++;
    return n;
  }

  static final class PreviousReview {
    final Lexicon.Word word;
    final int grade;
    PreviousReview(Lexicon.Word word,int grade) { this.word=word; this.grade=grade; }
  }

  PreviousReview previous(int offset) {
    java.util.List<PreviousReview> rows=reviewRows(offset,1);
    return rows.isEmpty()?null:rows.get(0);
  }

  java.util.List<PreviousReview> reviewRows(int offset,int count) {
    java.util.List<PreviousReview> result=new java.util.ArrayList<>(count);
    try(Cursor c=getReadableDatabase().rawQuery(
        "SELECT k,grade FROM review_log WHERE at>=? ORDER BY id DESC LIMIT ? OFFSET ?",
        new String[]{Long.toString(midnight()),Integer.toString(count),Integer.toString(offset)})) {
      while(c.moveToNext()) {
        Lexicon.Word w=word(c.getString(0));
        result.add(w==null?null:new PreviousReview(w,c.getInt(1)));
      }
    }
    return result;
  }

  String get(String key, String def) {
    try (Cursor c =
        getReadableDatabase().rawQuery("select v from prefs where k=?", new String[] {key})) {
      return c.moveToFirst() ? c.getString(0) : def;
    }
  }

  void put(String key, Object val) {
    getWritableDatabase()
        .execSQL(
            "insert or replace into prefs values(?,?)", new Object[] {key, String.valueOf(val)});
  }

  Lexicon.Word word(String k) {
    Card c = cards.get(k);
    if(c==null)return lex.publishedWord(k);
    org.json.JSONObject evidence=lex.reviewEvidence.optJSONObject(k);
    if(evidence!=null && evidence.has("meaning"))return lex.publishedWord(k);
    return c.word();
  }

  void save(Card c) {
    writeCard(c);
    cards.put(c.k, c);
  }

  void writeCard(Card c) {
    getWritableDatabase()
        .execSQL(
            "insert or replace into cards values(?,?,?,?,?,?,?,?,?,?,?,?,?)",
            new Object[] {
              c.k, c.ru, c.zh, c.pos, c.seen, c.hits, c.miss, c.half, c.first, c.last, c.due,
              c.note, c.image
            });
  }

  int practiceDays() {
    try (Cursor c = getReadableDatabase().rawQuery("select count(distinct day) from activity", null)) {
      c.moveToFirst();
      return c.getInt(0);
    }
  }

  Card pin(Lexicon.Word w) {
    Card c = cards.get(w.k);
    if (c == null) {
      c = new Card(w);
      save(c);
    }
    return c;
  }

  void plan(String chosen, int limit) {
    if (limit < 0 || limit > MAX_NEW_WORDS) throw new IllegalArgumentException("每日新词量超出范围");
    if (chosen.equals(plan) && limit == goal) return;
    SQLiteDatabase db = getWritableDatabase();
    db.beginTransaction();
    try {
      put("session", "{}"); put("plan", chosen); put("goal", limit);
      db.setTransactionSuccessful();
    } finally { db.endTransaction(); }
    session = new Session();
    plan = chosen;
    goal = limit;
  }

  boolean resumable() {
    return today().equals(session.day) && session.active();
  }

  void start() throws JSONException {
    if (resumable()) return;
    session = new Session();
    session.day = today();
    long now = System.currentTimeMillis();
    List<Card> dueCards = new ArrayList<>();
    List<Card> savedNew = new ArrayList<>();
    for (Card card : cards.values()) {
      if (card.seen == 0) savedNew.add(card);
      else if (card.due <= now) dueCards.add(card);
    }
    dueCards.sort(reviewOrder(now));
    for (int i = 0; i < Math.min(REVIEWS_PER_ROUND, dueCards.size()); i++)
      session.queue.add(dueCards.get(i).k);
    if (dueCards.size() > REVIEWS_PER_ROUND) {
      put("session", session.json());
      return;
    }
    int limit = Math.min(NEW_PER_ROUND,Math.max(0,goal-todayNew()));
    List<String> book = lex.book(plan).words;
    Set<String> keys = new HashSet<>(book);
    Map<String,Double> interests=interests();
    if(!interests.isEmpty()) {
      int interestSlots = (limit + 1) / 2;
      List<String> related=new ArrayList<>(interests.keySet());
      related.sort(Comparator.<String>comparingDouble(interests::get).reversed().thenComparing(k->k));
      for(String k:related) {
        if (interestSlots == 0) break;
        Card card=cards.get(k);
        if(limit>0 && keys.contains(k) && (card==null || card.seen==0)) {
          session.queue.add(k);limit--;interestSlots--;
        }
      }
    }
    savedNew.sort(Comparator.comparingLong(c -> c.due));
    for (Card c : savedNew)
      if (!session.queue.contains(c.k) && limit > 0 && keys.contains(c.k)) {
        session.queue.add(c.k);
        limit--;
      }
    for (String k : book) {
      if (limit == 0) break;
      if (!cards.containsKey(k) && !session.queue.contains(k)) {
        session.queue.add(k);
        limit--;
      }
    }
    put("session", session.json());
  }

  private Comparator<Card> reviewOrder(long now) {
    RecallLens view=portrait();
    // Recall falls as elapsed time grows relative to the card's memory half-life.
    return Comparator.<Card>comparingDouble(card -> {
          double half = Double.isFinite(card.half) && card.half > 0 ? card.half : 2;
          return Math.max(0d, (double) now - card.last) / (MemoryModel.DAY * half) + view.boost(card.k,now);
        })
        .reversed()
        .thenComparingLong(card -> card.due)
        .thenComparing(card -> card.k);
  }

  void extraRound() throws JSONException {
    session = new Session();
    session.day = today();
    List<Card> candidates = new ArrayList<>();
    for (Card card : cards.values()) if (card.seen > 0) candidates.add(card);
    candidates.sort(reviewOrder(System.currentTimeMillis()));
    for (Card c : candidates) {
      session.queue.add(c.k);
      if (session.queue.size() == 5) break;
    }
    put("session", session.json());
  }

  static final class Estimate {
    final Card card;
    final double[] weights;
    boolean calibrated;
    Double prior;
    Estimate(Card c, double[] w) { card=c; weights=w; }
  }

  enum AnswerSource {
    DIRECT, SELF_REPORT, CHOICE_CORRECT, CHOICE_WRONG, AFTER_OPTIONS;

    boolean unaided() { return this == DIRECT || this == SELF_REPORT; }

    int schedulingGrade(int grade) {
      if (this == CHOICE_WRONG) return 0;
      return unaided() ? grade : Math.min(grade, 1);
    }
  }

  Estimate estimate(String expected, int grade, AnswerSource source, long now) {
    int g = source.schedulingGrade(grade);
    Card old = cards.get(expected);
    Card c = old == null ? new Card(word(expected)) : old.copy();
    double[] learned = weights.clone();
    Estimate outcome = new Estimate(c,learned);
    boolean seen = c.seen > 0;
    long elapsed = Math.max(0L, now - c.last);
    boolean spaced = elapsed >= MemoryModel.MIN_SPACING_MS;
    if (seen) {
      double age = elapsed / MemoryModel.DAY;
      outcome.prior = MemoryModel.recall(age, c.half);
      if (spaced && source.unaided()) {
        MemoryModel.update(
            learned, MemoryModel.features(c.hits, c.miss, c.k.length()), age, g / 2.0, c.half);
        outcome.calibrated = true;
      }
    } else c.first = now;
    c.seen++;
    if (seen && !spaced && g == 2) {
      c.last = now;
      // Let an on-time eight-minute relearning step graduate without counting a long-term hit.
      if (c.due <= now) c.due = now + MemoryModel.delay(c.half, 2);
      return outcome;
    }
    if (g == 2) c.hits++;
    else if (g == 0 && (!seen || spaced)) c.miss++;
    double nextHalf = MemoryModel.half(learned, MemoryModel.features(c.hits, c.miss, c.k.length()))
        * (g == 0 ? .45 : g == 1 ? .72 : 1);
    c.half = seen && g < 2 ? Math.min(c.half, nextHalf) : nextHalf;
    c.last = now;
    c.due = now + MemoryModel.delay(c.half, g);
    if (seen && g < 2 && old.due > now) c.due = Math.min(c.due,old.due);
    return outcome;
  }

  boolean repeatsThisRound(String key, int grade, AnswerSource source) {
    return source.schedulingGrade(grade) < 2 && !session.retry.contains(key);
  }

  long grade(String expected, int g, AnswerSource source, long now) throws JSONException {
    if (g < 0 || g > 2) throw new IllegalArgumentException("请选择一个记忆程度");
    if (!session.active() || !session.queue.get(session.index).equals(expected))
      throw new IllegalStateException("词卡已提交");
    Estimate estimate = estimate(expected,g,source,now);
    Card c = estimate.card;
    double[] learned = estimate.weights;
    int updates = adjustments + (estimate.calibrated ? 1 : 0);
    Double prior = estimate.prior;
    Session upcoming = session.copy();
    if (repeatsThisRound(c.k, g, source)) {
      upcoming.retry.add(c.k);
      upcoming.queue.add(Math.min(upcoming.queue.size(), upcoming.index + 3), c.k);
    }
    if (g == 2 && source.unaided()) upcoming.right++;
    upcoming.index++;
    SQLiteDatabase d = getWritableDatabase();
    d.beginTransaction();
    try {
      writeCard(c);
      String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(now));
      d.execSQL("insert or ignore into activity values(?,?,0)", new Object[] {day, c.k});
      d.execSQL("update activity set n=n+1 where day=? and k=?", new Object[] {day, c.k});
      d.execSQL("insert into review_log(k,at,grade,prior,half,next_due,book,source,calibrated) values(?,?,?,?,?,?,?,?,?)",
          new Object[] {c.k, now, g, prior, c.half, c.due, plan, source.name(), estimate.calibrated ? 1 : 0});
      JSONArray a = new JSONArray();
      for (double v : learned) a.put(v);
      put("theta", a);
      put("adjustments", updates);
      put("session", upcoming.json());
      d.setTransactionSuccessful();
    } finally {
      d.endTransaction();
    }
    cards.put(c.k, c);
    System.arraycopy(learned, 0, weights, 0, learned.length);
    adjustments = updates;
    session = upcoming;
    invalidatePortrait();
    return c.due;
  }
}
