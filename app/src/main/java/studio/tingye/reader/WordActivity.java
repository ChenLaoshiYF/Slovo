package studio.tingye.reader;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class WordActivity extends PaperActivity {
  final ExecutorService io = Executors.newSingleThreadExecutor();
  final Handler ui = new Handler(Looper.getMainLooper());
  final WorkspaceState feedback=new WorkspaceState(this);
  Lexicon lex;
  StudyStore data;
  Voice voice;
  private final DictionaryDetails details=new DictionaryDetails(this);
  private final AppUpdates updates=new AppUpdates(this);
  final TopicLibrary topics=new TopicLibrary(this);
  final StudyText texts=new StudyText(this);
  final ReferencePanel referencePanel=new ReferencePanel(this);
  private boolean translateReturn;
  private final java.util.ArrayDeque<Lexicon.Word> nested=new java.util.ArrayDeque<>();
  final StudyDesk desk=new StudyDesk(this);
  final Journey journey=new Journey();
  final EchoRound echo=new EchoRound(this);
  final LifeGuide life=new LifeGuide(this);
  final CommonErrors contrasts=new CommonErrors(this);
  String screen = "desk", query = "", detailFrom = "search", attachKey = "";
  String quoteFrom = "home";
  String labFrom = "home", restoredQuiz = "", bookQuery = "";
  int restoredAnswer = -1, detailScroll, bookFilter;
  private StudyLab lab;
  private MemoryPage memory;
  private final StudyAssistant assistant=new StudyAssistant(this);
  private final AiPanel ai=new AiPanel(this);
  private final RoleChat roleChat=new RoleChat(this);
  private String assistantFrom="home";
  private final PocketNotebook notebook = new PocketNotebook(this);
  Lexicon.Word shown;
  int answer = -1, searchGeneration;
  private int recentPage;
  private static final int RECENT_PAGE_SIZE = 24;
  private long lastDirectGrade;
  private int historyOffset=-1;
  private boolean maySwipeHistory;
  private float historyX,historyY;
  String quizKey = "";
  List<String> choices = new ArrayList<>();
  List<String> scanned = new ArrayList<>();
  private PhotoText photoText = new PhotoText("");
  private String photoNotice = "";
  final OfflineTranslation translations=new OfflineTranslation(this);
  private final PhotoTranslator photoTranslator = new PhotoTranslator(this);
  private int photoWordLimit = 32;
  LinearLayout matches, photoTools, photoFooter;
  EditText searchBox;
  boolean scanning;
  private ViewTreeObserver.OnGlobalLayoutListener keyboardListener;
  int searchTitleCount;
  private int resolvingGeneration = -1;
  final LinkedHashSet<String> checked = new LinkedHashSet<>();
  static final int CAMERA = 61, PHOTO = 62, MEMO = 63;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    layout("词汐", false, null, null);
    if (BuildConfig.OPPO_STORE && !getPreferences(0).getBoolean("oppoPrivacyAccepted", false)) {
      requestPrivacyConsent(state);
    } else {
      startStudy(state);
    }
  }

  private void requestPrivacyConsent(Bundle state) {
    android.app.AlertDialog prompt = new FeedbackDialog(this)
        .setTitle("词汐隐私政策")
        .setMessage("词汐可离线查词、学习和播放发音。学习记录保存在本机。拍照或选图时仅处理你选中的图片。" + (BuildConfig.OPPO_OFFLINE ? "识图、查词和翻译均在本机完成。" : "主动使用联网翻译或云端模型时，相关文本会发给你选择的服务。") + "请阅读完整政策后选择是否继续。")
        .setNeutralButton("查看完整政策", (dialog, action) -> showPrivacyPolicy(() -> requestPrivacyConsent(state)))
        .setNegativeButton("退出", (dialog, action) -> finish())
        .setPositiveButton("同意并继续", (dialog, action) -> {
          getPreferences(0).edit().putBoolean("oppoPrivacyAccepted", true).apply();
          startStudy(state);
        })
        .create();
    prompt.setCancelable(false);
    prompt.show();
  }

  private void showPrivacyPolicy(Runnable onClose) {
    android.webkit.WebView page = new android.webkit.WebView(this);
    page.getSettings().setBlockNetworkLoads(true);
    page.getSettings().setAllowFileAccess(false);
    page.loadUrl("file:///android_asset/oppo-privacy.html");
    android.app.AlertDialog dialog = new FeedbackDialog(this)
        .setView(page).setPositiveButton("返回", null).create();
    dialog.setOnDismissListener(ignored -> {
      page.destroy();
      if (!isFinishing() && !isDestroyed()) onClose.run();
    });
    dialog.show();
  }

  private void startStudy(Bundle state) {
    feedback.replace("loading","正在打开本机词库和学习记录。",null);
    if (state != null) {
      journey.load(state);echo.restore(state);
      texts.restore(state);translateReturn=state.getBoolean("txTranslate");desk.restore(state);life.restore(state);contrasts.restore(state);
      topics.restore(state);
      roleChat.restore(state);
      quoteFrom = state.getString("quoteFrom", "home");
      labFrom = state.getString("labFrom", "home");
      assistantFrom = state.getString("assistantFrom","home");
      restoredQuiz = state.getString("quizKey", "");
      restoredAnswer = state.getInt("answer", -1);
      detailScroll = state.getInt("detailScroll");
      recentPage = state.getInt("recentPage");
      bookQuery = state.getString("bookQuery", "");
      bookFilter = state.getInt("bookFilter");
      query = state.getString("q", "");
      attachKey = state.getString("attach", "");
      screen = state.getString("screen", "home");
      detailFrom = state.getString("detailFrom", "search");
      listBook = state.getString("listBook", "mine");
      listLimit = state.getInt("listLimit", 30);
      photoText = new PhotoText(state.getString("photoText", ""), state.getBoolean("photoFromImage", false));
      photoNotice = state.getString("photoNotice", "");
      scanned = photoText.russianWords;
      photoWordLimit = state.getInt("photoWordLimit", 32);
      ArrayList<String> ticks = state.getStringArrayList("ticks");
      if (ticks != null) checked.addAll(ticks);
    }
    io.execute(
        () -> {
          try {
            Lexicon l = new Lexicon(this);
            StudyStore s = new StudyStore(this, l);
            ui.post(
                () -> {
                  if (isDestroyed()) {
                    s.close();
                    l.close();
                    return;
                  }
                  lex = l;
                  data = s;
                  voice = new Voice(this, l, io);
                  if (state!=null && (screen.equals("detail")||state.containsKey("word"))) {
                    shown = data.word(state.getString("word", ""));
                    if (shown == null && state.containsKey("ru"))
                      shown =
                          new Lexicon.Word(
                              state.getString("word"),
                              state.getString("ru"),
                              state.getString("zh", ""),
                              state.getString("pos", ""));
                    if (shown == null && screen.equals("detail")) screen = "search";
                  }
                  if (screen.equals("quiz") && !data.resumable()) screen = "home";
                  show(screen);
                  if(state==null)texts.intercept(getIntent());
                  shell.postOnAnimation(
                      () ->
                          shell.postOnAnimation(
                              () -> {
                                if (!isDestroyed()) {
                                  reportFullyDrawn();
                                  android.util.Log.i("Slovo", "STUDY_READY");
                                }
                              }));
                });
          } catch (Exception e) {
            ui.post(() -> fail(e));
          }
        });
  }

  @Override
  public void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    journey.save(b);echo.save(b);
    texts.save(b);b.putBoolean("txTranslate",translateReturn);desk.save(b);life.save(b);contrasts.save(b);
    topics.save(b);
    roleChat.save(b);
    b.putString("screen", screen);
    b.putInt("recentPage",recentPage);
    b.putString("quoteFrom", quoteFrom);
    b.putString("labFrom", labFrom);
    b.putString("assistantFrom",assistantFrom);
    b.putString("quizKey", quizKey);
    b.putInt("answer", answer);
    b.putInt("detailScroll", detailScroll);
    b.putString("bookQuery", bookQuery);
    b.putInt("bookFilter", bookFilter);
    b.putString("q", query);
    b.putString("attach", attachKey);
    b.putString("photoText", photoText.text);
    b.putBoolean("photoFromImage", photoText.fromImage);
    b.putString("photoNotice", photoNotice);
    b.putInt("photoWordLimit", photoWordLimit);
    b.putStringArrayList("ticks", new ArrayList<>(checked));
    b.putString("detailFrom", detailFrom);
    b.putString("listBook", listBook);
    b.putInt("listLimit", listLimit);
    if (shown != null) {
      b.putString("word", shown.k);
      b.putString("ru", shown.ru);
      b.putString("zh", shown.zh);
      b.putString("pos", shown.pos);
    }
  }

  void fail(Throwable e) {
    if(isDestroyed()||isFinishing())return;
    android.util.Log.e("Slovo","Operation failed",e);
    if(data==null){
      feedback.replace("error","本机词库未打开。请确认设备有可用空间后重试。",this::recreate);
    }else if(body.getChildCount()==0){
      feedback.showState("error");
    }else{
      feedback.notice("操作未完成，请重试。");
    }
  }

  void tip(String s) {feedback.notice(s);}
  @Override void onContentAction(){feedback.clearNotice();}

  private boolean switchingTab;
  private long pageDrawnAt;

  private void navigateTab(String id) {
    switchingTab = true;
    try { show(id); } finally { switchingTab = false; }
  }
  @Override
  public void onBackPressed() {
    if(closeDirectory())return;
    if(data==null){finish();return;}
    if(screen.equals("home") && historyOffset>=0) {
      backToCurrent();
      return;
    }
    returnToParent();
  }

  void translateFromText(String text){
    ai.prefill(text);show("ai_translate");
  }
  private void returnToParent() {
    if(screen.equals(StudyText.PAGE)){texts.back();return;}
    if(screen.equals("ai_translate")&&translateReturn){show(StudyText.PAGE);return;}
    if(screen.equals("detail")&&!nested.isEmpty()){shown=nested.pop();show("detail");return;}
    if(screen.equals("library")){topics.back();return;}
    if(screen.equals("life")){if(!life.back())show(frosted?journey.back(screen):"desk");return;}
    if(screen.equals("errors")){if(!contrasts.back())show(frosted?journey.back(screen):"desk");return;}
    if(desk.back())return;
    if(frosted && !screen.equals("desk")&&!screen.equals("detail")&&!screen.equals("lab")
        &&!screen.equals("memory")&&!screen.equals("ai_settings")&&!screen.equals("quotes")
        &&!screen.equals("assistant")){
      show(journey.back(screen));return;
    }
    if(StudyDesk.module(screen)>=0 || screen.equals("role_chat")){show("desk");return;}
    if(screen.equals("desk")){super.onBackPressed();return;}
    if(screen.equals("echo")){show(echo.origin());return;}
    if (screen.equals("detail")) {
      int y = detailScroll;
      show(detailFrom);
      ScrollView destination = scroll;
      if (y > 0 && !detailFrom.equals("memory") && !detailFrom.equals("lab"))
        destination.post(() -> destination.scrollTo(0, y));
    }
    else if (screen.equals("updates")) show("settings");
    else if (screen.equals("reminder_settings")) show("settings");
    else if (screen.equals("keepsakes")) show("quotes");
    else if (screen.equals("lab")) { if (!lab.back()) show(labFrom); }
    else if (screen.equals("assistant")) show(assistantFrom);
    else if (screen.equals("ai_translate")) show("assistant");
    else if (screen.equals("search")) show("desk");
    else if (screen.equals("ai_settings")) ai.back();
    else if (screen.equals("memory")) { if (!memory.back()) show(frosted?journey.back(screen):"atlas"); }
    else if (screen.equals("settings") || screen.equals("portrait") || screen.equals("recent")) show("atlas");
    else if (screen.equals("quotes")) show(quoteFrom);
    else if (screen.equals("credits")) show("settings");
    else if (screen.equals("bookwords")) show("shelf");
    else if (!screen.equals("home")) show("home");
    else super.onBackPressed();
  }

  void hideKeys() {
    View v = getCurrentFocus();
    if (v != null)
      ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
          .hideSoftInputFromWindow(v.getWindowToken(), 0);
  }

  void show(String next) {
    if (data == null) return;
    feedback.reset();
    next=Journey.normalize(next);
    journey.enter(this,screen,next,switchingTab);
    String from = screen;
    if(from.equals(StudyText.PAGE)&&!next.equals(from))texts.leave();
    if(!next.equals(from))translateReturn=next.equals("ai_translate")&&from.equals(StudyText.PAGE);
    if(from.equals("desk"))desk.remember();
    if (from.equals("role_chat") && !from.equals(next)) roleChat.leave();
    if (!next.equals("home") && !next.equals("quiz") && !next.equals("done")) historyOffset=-1;
    if (from.startsWith("ai_") && !from.equals(next)) ai.leave();
    boolean hadPage = nav != null;
    if (!switchingTab) onContentAction();
    if (getCurrentFocus() instanceof EditText) hideKeys();
    if (keyboardListener != null) {
      shell.getViewTreeObserver().removeOnGlobalLayoutListener(keyboardListener);
      keyboardListener = null;
    }
    if (voice != null) voice.stop();
    searchGeneration++;

    pageDrawnAt = SystemClock.elapsedRealtime();
    screen = next;
    place = Math.floorMod(Calendar.getInstance().get(Calendar.DAY_OF_YEAR), 6);
    if (screen.equals("portrait") || screen.equals("atlas")) place = 4;
    boolean sub=!Journey.routes.get(next).root();
    String name=journey.title(this,next);
    photoFooter = null;
    answerPanel = answerDock = null; wordFace = null;
    layout(name, sub, this::onBackPressed, next.equals("search") ? this::photoMenu : null);

    if (next.equals("home")) {
      TextView daily = txt(data.goal==0?"只复习":data.goal+" 词/日",14,blue,true);
      daily.setGravity(Gravity.CENTER);
      daily.setContentDescription("调整每日新词");
      click(daily,paper,9,0,this::openGoal);
      pad(daily,9,0,9,0);
      bar.addView(daily,-2,dp(frosted?46:32));gap(bar,8);
      TextView change = txt("换词库", 14, blue, true);
      change.setGravity(Gravity.CENTER);
      click(change, paper, 9, 0, () -> show("shelf"));
      pad(change, 10, 0, 10, 0);
      bar.addView(change, -2, dp(frosted?46:32));
    }
    switch (next) {
      case StudyText.PAGE: texts.render();break;
      case "desk": desk.home(); break;
      case "echo": echo.show();break;
      case "life": life.render();break;
      case "errors": contrasts.render();break;
      case "course": case "radio": case "puzzle": case "cases": case "readings": desk.render(StudyDesk.module(next)); break;
      case "updates": updates.render(); break;
      case "recent": recentWords(); break;
      case "lab":
        if (lab == null) lab = new StudyLab(this);
        lab.render(); break;
      case "memory":
        if (memory == null) memory = new MemoryPage(this);
        memory.render(); break;
      case "assistant": assistant.render(); break;
      case "reminder_settings": assistant.settings(); break;
      case "ai_settings": ai.settings(); break;
      case "ai_translate": ai.translation(); break;
      case "role_chat": roleChat.render(); break;
      case "keepsakes": notebook.collection(); break;
      case "library": topics.render(); break;
      case "shelf":
        shelf();
        break;
      case "search":
        search();
        break;
      case "portrait":
        portrait();
        break;
      case "quotes":
        postcards();
        break;
      case "credits":
        credits();
        break;
      case "atlas":
        atlas();
        break;
      case "detail":
        detail();
        break;
      case "settings":
        settings();
        break;
      case "bookwords":
        bookWords();
        break;
      default:
        home();
    }
    tabs(next, this::navigateTab);
    finishTheme(next);
    feedback.refresh();
    if (next.equals("desk")) desk.resumeSearch();
    journey.restorePosition(this,next);
    LinearLayout owner=body;
    owner.post(()->{
      if(body==owner && owner.getChildCount()==0 && shell.findViewWithTag("state.page")==null
          && !isDestroyed() && owner.isShown())feedback.showState("empty");
    });
  }

  String listBook = "mine";
  int listLimit = 30;

  void home() {
    try {
      if(historyOffset>=0) {
        StudyStore.PreviousReview previous=data.previous(historyOffset);
        if(previous!=null) {
          reviewHistory(previous);
          return;
        }
        historyOffset=-1;
      }
      if (!data.resumable()
          && !(StudyStore.today().equals(data.session.day)
              && !data.session.active()
              && data.due() == 0
              && data.todayNew() >= data.goal)) data.start();
      if (data.session.active()) quiz(false);
      else done();
    } catch (Exception e) {
      fail(e);
    }
  }

  private View previousButton() {
    View button=iconButton(R.drawable.s_back,"上一词",this::previousWord);
    button.setEnabled(data.previous(historyOffset+1)!=null);
    button.setAlpha(button.isEnabled()?1f:.36f);
    return button;
  }

  private void previousWord() {
    int next=historyOffset+1;
    if(data.previous(next)==null) {
      tip("今天还没有更早的词");
      return;
    }
    historyOffset=next;
    show("home");
  }

  private void backToCurrent() {
    historyOffset=-1;
    show("home");
  }

  @Override public boolean dispatchTouchEvent(MotionEvent event) {
    if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
      Rect frame=new Rect();
      maySwipeHistory=screen.equals("home") && scroll!=null && scroll.getGlobalVisibleRect(frame)
          && frame.contains((int)event.getX(),(int)event.getY()) && event.getX()>dp(24);
      historyX=event.getX();
      historyY=event.getY();
    } else if(event.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN
        || event.getActionMasked()==MotionEvent.ACTION_CANCEL) maySwipeHistory=false;
    else if(event.getActionMasked()==MotionEvent.ACTION_UP && maySwipeHistory && screen.equals("home")) {
      maySwipeHistory=false;
      float dx=event.getX()-historyX,dy=event.getY()-historyY;
      if(Math.abs(dx)>dp(66) && Math.abs(dx)>1.65f*Math.abs(dy)
          && (dx>0 || historyOffset>=0)) {
        MotionEvent cancel=MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        if(dx>0) previousWord(); else backToCurrent();
        return true;
      }
    }
    return super.dispatchTouchEvent(event);
  }

  boolean reviewingPrevious(){return historyOffset>=0;}

  private void reviewHistory(StudyStore.PreviousReview review) {
    LinearLayout top=box(false);
    top.addView(previousButton(),dp(frosted?46:36),dp(frosted?46:36));
    gap(top,10);
    wide(top,txt("刚才练过的词",16,muted,true));
    LinearLayout page=frosted?Journal.page(this,body):body;
    add(page,top,-2);
    gap(page,8);
    JSONObject hint=lex.usage.optJSONObject(review.word.k);
    add(page,serif(hint==null?review.word.ru:hint.optString("stress",review.word.ru),34,ink),-2);
    phonetics(page,review.word.k,muted);
    gap(page,10);
    add(page,txt(review.word.zh,22,ink,true),-2);
    gap(page,10);
    String[] grades={"忘记","模糊","我认识"};
    if(review.grade>=0 && review.grade<grades.length)
      add(page,txt("这次作答 · "+grades[review.grade],15,muted,false),-2);
    gap(page,14);
    add(page,action("听发音",R.drawable.s_audio,false,()->voice.play(review.word.ru)),-2);
    if(docked()){
      LinearLayout info=frosted?Journal.page(this,secondary()):secondary();
      Workbench.band(this,info,"回看记录","第 "+(historyOffset+1)+" 个");
      StudyStore.Card card=data.cards.get(review.word.k);
      if(card!=null)Workbench.lineItem(this,info,0,"预计熟练度",
          MemoryForecast.familiarity(card,System.currentTimeMillis()),null);
      usage(info,review.word,hint);
    }else usage(page,review.word,hint);
    gap(body,14);
    add(body,action("返回当前词",R.drawable.s_arrow,true,this::backToCurrent),-2);
  }

  void settings() {
    LinearLayout product=box(false);
    product.setMinimumHeight(dp(48));pad(product,4,4,8,4);
    if(frosted){product.setBackground(Atelier.paper(this,Atelier.GLAZE,0xc8ffffff,22));pad(product,12,10,12,10);}else product.setBackgroundColor(panel);
    ImageView mark=new ImageView(this);
    mark.setImageResource(R.drawable.slovo_icon);
    mark.setOutlineProvider(new ViewOutlineProvider(){
      public void getOutline(View view,Outline outline){outline.setRoundRect(0,0,view.getWidth(),view.getHeight(),dp(12));}
    });mark.setClipToOutline(true);
    mark.setTag("settings.logo");
    mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    product.addView(mark,dp(frosted?48:40),dp(frosted?48:40));gap(product,8);
    wide(product,txt("词汐  /  俄语学习",14,ink,true));
    product.addView(Workbench.cell(this,BuildConfig.VERSION_NAME,12,muted,false));
    add(body,product,-2);rule(body);
    section("学习", "");
    row(
        body,
        "每日新词",
        DailyGoal.label(data.goal) + " · " + lex.book(data.plan).title,
        R.drawable.s_options,
        this::openGoal);
    row(body,"学习提醒",assistant.sourceLabel(),R.drawable.s_orb,()->show("reminder_settings"));
    section("学习记录与显示","");
    settingSwitch("工程灰阶","切换到紧凑工具布局，关闭后恢复插画与毛玻璃",FrostPane.KEY);
    if(frosted)settingSwitch("轻量玻璃","保留透明底栏，关闭实时折射，适合省电时使用","glass.simple");
    settingSwitch("减少动态效果","固定风景，停用透镜滑动与粒子流动",Atelier.STILL);
    settingSwitch("暂停对话学习记录","只在本机保留每轮练习的词和任务，用来调整荐词和粒子像","pauseChatLearning");
    row(body,"清空对话学习记录","保留原有背词进度",R.drawable.s_book,()->new FeedbackDialog(this).setTitle("清空对话学习记录？")
      .setNegativeButton("取消",null).setPositiveButton("清空",(d,i)->{io.execute(()->{data.clearChat();ui.post(()->tip("已清空"));});}).show());
    settingSwitch("暂停学习画像","暂停后不绘制画像，期间的答题不会补记到画像。斩词和间隔复习照常使用。",RecallLens.PAUSE);
    row(body,"重新积累画像","保留词库、复习、闯关和对话记录",R.drawable.s_orb,()->
        new FeedbackDialog(this).setTitle("让粒子像重新开始？").setMessage("删除本机的回想小测记录，从下一次练习开始绘制。已有词卡和闯关进度都会保留。")
        .setNegativeButton("取消",null).setPositiveButton("重新积累",(d,i)->{RecallLens.reset(this);tip("已从本次练习重新开始。");}).show());
    settingSwitch("粒子高画质","支持时绘制 10.8 万个粒子，省电时自动静止",ParticlePortrait.HIGH_QUALITY);
    section("扩展", "");
    row(body,"AI 与翻译",BuildConfig.OPPO_OFFLINE?"手机模型与本地翻译":"手机模型与自带密钥",R.drawable.s_gear,()->openAiSettings("settings"));
    row(
        body,
        "课堂听读",
        "录音、译文和讲义",
        R.drawable.s_book,
        () -> startActivity(new Intent(this, ReaderActivity.class)));
    section("关于", "");
    if (!BuildConfig.OPPO_OFFLINE) row(body,"词汐官网","网页试学与产品介绍",R.drawable.s_image,()->updates.browse(StudyDesk.SITE));
    if (!BuildConfig.OPPO_STORE) {
      row(body,"下载与更新","在词汐官网下载新版",R.drawable.s_arrow,()->show("updates"));
    } else {
      row(body,"隐私政策","查看词汐如何处理数据",R.drawable.s_book,()->showPrivacyPolicy(()->{}));
    }
    add(body,txt("开发者",15,blue,true),-2);
    gap(body,5);
    add(body,txt("小陈同学 · 小余同学",16,ink,false),-2);
    gap(body,10);
    row(body,"开源许可","语音、词典、模型与素材来源",R.drawable.s_book,this::licenses);
    row(body, "摄影与书目", "风景地点、拍摄者与参考书", R.drawable.s_image, () -> show("credits"));
    row(
        body,
        "词典与发音",
        "",
        R.drawable.s_book,
        () ->
            new FeedbackDialog(this)
                .setTitle("词典与发音")
                .setMessage(
                    "每册由主题词和分级拓展词组成。中文释义来自中文维基词典贡献者与 Kaikki（CC BY-SA 4.0）。"
                        + "重音参考 OpenRussian，常用度参考 wordfreq。词形参考"
                        + " OpenCorpora。重音与词形取自 OpenRussian（CC BY-SA 4.0）。所有俄语词形与整句可用内置 Denis 离线语音，语音引擎为 sherpa-onnx。详细变化表来自 OpenRussian，双语例句来自 Tatoeba。")
                .setPositiveButton("关闭", null)
                .show());
    row(
        body,
        "复习间隔",
        "已校准 " + data.adjustments + " 次",
        R.drawable.s_orb,
        () ->
            new FeedbackDialog(this)
                .setTitle("复习间隔")
                .setMessage("容易忘的词会早点回来。隔一段时间再答一次，软件会用这次结果调整你的复习间隔。")
                .setPositiveButton("关闭", null)
                .show());
  }

  private void licenses() {
    try {
      String[] files=getAssets().list("notices");
      new FeedbackDialog(this).setTitle("许可与来源").setItems(files,(dialog,index)->io.execute(()->{
        try(InputStream input=getAssets().open("notices/"+files[index]);ByteArrayOutputStream output=new ByteArrayOutputStream()) {
          byte[] buffer=new byte[8192];for(int n;(n=input.read(buffer))!=-1;)output.write(buffer,0,n);
          String text=new String(output.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
          ui.post(()->{if(!isDestroyed())new FeedbackDialog(this).setTitle(files[index]).setMessage(text).setPositiveButton("关闭",null).show();});
        } catch(IOException error) { ui.post(()->tip("没有打开这份说明")); }
      })).setNegativeButton("返回",null).show();
    } catch(IOException error) { tip("没有打开许可列表"); }
  }

  String dictionaryAnswer(String message){
    String query=message.trim();
    java.util.regex.Matcher token=java.util.regex.Pattern.compile("[А-Яа-яЁё́]+(?:-[А-Яа-яЁё́]+)*").matcher(query);
    if(!token.find())return "";
    String word=token.group();
    if(token.find())return "";
    String request=query.replace(word,"").replaceAll("[\\s，。？！、,.!?：:「」《》“”]+","");
    if(!request.matches("(?:请问|请教我|帮我查|解释一下|查一下|查词|请解释|解释)?(?:这个词|这个单词|的)?(?:是什么意思|什么意思|的意思|含义|词义|意思|读音|怎么读|重音|音标|原形|原型|什么格|第几格|变格|过去时|用法|意思和用法并给一句简单俄语例句)?"))return "";
    try{
      JSONObject result=details.resolve(word);
      if(result==null)return "";
      JSONObject entry=result.getJSONObject("entry");
      String lemma=entry.optString("stress",entry.optString("word",word));
      StringBuilder answer=new StringBuilder(lemma);
      if(result.has("form"))answer.insert(0,result.optString("form",word)+" → ");
      String ipa=result.optString("ipa","");
      if(ipa.isEmpty() && !result.has("form"))ipa=entry.optString("ipa");
      if(!ipa.isEmpty())answer.append("  ").append(ipa);
      if(!result.optString("formLabel").isEmpty())answer.append("\n").append(result.optString("formLabel"));
      JSONArray senses=entry.optJSONArray("senses");
      if(senses!=null)for(int i=0;i<Math.min(3,senses.length());i++)
        answer.append("\n").append(senses.optString(i));
      if(request.contains("变格")||request.contains("过去时")){
        JSONArray forms=entry.optJSONArray("forms");
        int count=0;
        if(forms!=null)for(int i=0;i<forms.length();i++){
          JSONArray pair=forms.optJSONArray(i);
          if(pair==null)continue;
          String label=pair.optString(0);
          if(request.contains("过去时")?!label.contains("过去"):!label.contains("格"))continue;
          answer.append("\n").append(label).append("  ").append(pair.optString(1));count++;
        }
        if(count==0)return "";
      }
      JSONArray examples=entry.optJSONArray("examples");
      JSONArray line=examples==null?null:examples.optJSONArray(0);
      if(line!=null)answer.append("\n\n").append(line.optString(0)).append("\n").append(line.optString(1));
      else if(request.contains("例句")||request.contains("用法"))return "";
      if(senses==null && line==null && !result.has("form") && ipa.isEmpty())return "";
      return answer.append("\n\n词汐离线词典").toString();
    }catch(Exception error){
      android.util.Log.w("Slovo","Dictionary fallback unavailable",error);
      return "";
    }
  }

  String dictionaryContext(String message) {
    if(!message.matches("[А-Яа-яЁё́-]{3,40}") && !message.matches("(?s).*(意思|用法|怎么|教我|解释).*"))return "";
    java.util.regex.Matcher token=java.util.regex.Pattern.compile("[А-Яа-яЁё́-]{3,40}").matcher(message);
    if(!token.find())return "";
    try {
      JSONObject result=details.resolve(token.group());
      if(result==null)return "";
      JSONObject entry=result.getJSONObject("entry");
      String context="\n词典参考（围绕这些已收录资料教学，不要添加无依据的词义）："+entry.optString("word")+"，"+entry.optString("aspect")+"。";
      JSONArray senses=entry.optJSONArray("senses");
      if(senses!=null)for(int i=0;i<Math.min(3,senses.length());i++)context+=senses.optString(i)+"；";
      String notes=entry.optString("notes");
      if(!notes.isEmpty())context+=notes;
      return context.length()>600?context.substring(0,600):context;
    } catch(Exception unavailable) { return ""; }
  }

  void learnFromChat(String task,String message,String reply) {
    if(getPreferences(0).getBoolean("pauseChatLearning",false))return;
    io.execute(()->{
      Set<String> own = chatLemmas(message,24);
      Set<String> context = chatLemmas(reply,24-own.size());
      context.removeAll(own);
      if(!isDestroyed() && !getPreferences(0).getBoolean("pauseChatLearning",false))
        data.recordChat(task,own,context);
    });
  }

  private Set<String> chatLemmas(String text,int limit) {
    Set<String> keys = new LinkedHashSet<>();
    for (String token : new PhotoText(text).russianWords) {
      if (keys.size() >= limit) break;
      String key=Lexicon.key(token);
      try {
        JSONObject found=details.resolve(key);
        if(found==null)continue;
        key=Lexicon.key(found.getJSONObject("entry").optString("word",key));
        if(key.length()>2)keys.add(key);
      } catch(Exception ignored) {}
    }
    return keys;
  }

  void rememberLookup(Lexicon.Word word){notebook.remember(word);}
  void askFromDesk(EditText source){roleChat.openFromDesk(source);}

  void openSite(String path){updates.browse(StudyDesk.SITE+path);}

  String chatStatus(){return roleChat.status();}
  void openTutor(String word) { roleChat.fromWord(word); }

  void openAiSettings(String from) { ai.open(from); }

  void settingSwitch(String name,String detail,String key) {
    LinearLayout row=box(false), text=box(true);
    pad(row,8,8,8,8);
    add(text,txt(name,16,ink,true),-2);
    gap(text,3);
    add(text,txt(detail,13,muted,false),-2);
    wide(row,text);
    Switch toggle=new Switch(this);
    toggle.setContentDescription(name);
    toggle.setMinHeight(dp(36));
    boolean grayscale=key.equals(FrostPane.KEY);
    toggle.setChecked(grayscale ? !FrostPane.enabled(this) : getPreferences(0).getBoolean(key,false));
    toggle.setOnCheckedChangeListener((button, checked)->{
      getPreferences(0).edit().putBoolean(key,grayscale ? !checked : checked).apply();
      if(key.equals(RecallLens.PAUSE))RecallLens.pause(this,checked);
      if(key.equals(LocalLanguageModel.ENABLED) && !checked) LocalLanguageModel.stop();
      if(key.equals(FrostPane.KEY)||key.equals("glass.simple")){
        int offset=scroll.getScrollY();
        show("settings");
        ScrollView active=scroll;
        active.post(()->{if(active==scroll)active.scrollTo(0,offset);});
      }
      if(button.isPressed())button.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    });
    gap(row,8);row.addView(toggle,dp(48),dp(frosted?48:40));
    touchAction(row,toggle::toggle);
    if(frosted){
      row.setBackground(Atelier.button(this,false,false));
      pad(row,13,10,9,10);gap(body,6);
    }
    add(body,row,-2);
    if(!frosted)rule(body);
  }

  void bookWords() {
    Lexicon.Book book = lex.book(listBook);
    gap(body, 12);
    LinearLayout bookHeader = box(false);
    sym(bookHeader,R.drawable.s_book,ink,16);gap(bookHeader,8);
    wide(bookHeader, txt(book.sub + "　·　" + book.words.size() + " 词", 15, ink, true));
    add(body, bookHeader, -2);
    gap(body, 9);
    rule(body);
    if (book.words.isEmpty()) {
      feedback.inline(body,"empty","搜词或拍照后，可把想学的词加入生词本。","去搜词",()->show("search"));
      return;
    }
    EditText filter = new EditText(this);
    filter.setHint("在这本词库中找词"); filter.setSingleLine(); filter.setTextSize(14);
    filter.setText(bookQuery); filter.setSelection(bookQuery.length());
    add(body,filter,36); gap(body,7);
    LinearLayout controls = box(false), list = box(true);
    String[] filters = {"全部","待复习","未学"};
    for (int i=0; i<filters.length; i++) {
      final int index=i;
      if (i>0) gap(controls,4);
      View choice=action(filters[i],0,bookFilter==i,()->{
        bookFilter=index; listLimit=30; show("bookwords");
      });
      choice.setSelected(bookFilter==i); wide(controls,choice);
    }
    add(body,controls,-2); add(body,list,-2);
    if (book.themeCount > 0 && book.themeCount < book.words.size()) {
      View topics=action("只看本册主题词 · "+book.themeCount,0,bookFilter==3,()->{
        bookFilter=bookFilter==3?0:3; listLimit=30; show("bookwords");
      });
      topics.setSelected(bookFilter==3);
      int index=body.indexOfChild(list);
      body.addView(topics,index,new LinearLayout.LayoutParams(-1,-2));
    }
    drawWordList(book,list);
    filter.addTextChangedListener(new TextWatcher() {
      public void beforeTextChanged(CharSequence s,int st,int n,int a) {}
      public void afterTextChanged(Editable e) {}
      public void onTextChanged(CharSequence s,int st,int b,int c) {
        bookQuery=s.toString(); listLimit=30; drawWordList(book,list);
      }
    });
  }

  private void drawWordList(Lexicon.Book book, LinearLayout list) {
    list.removeAllViews();
    String q = Lexicon.key(bookQuery); int count=0;
    long now=System.currentTimeMillis();
    int end = bookFilter==3 ? Math.min(book.themeCount,book.words.size()) : book.words.size();
    for (int i=0; i<end; i++) {
      String key=book.words.get(i);
      Lexicon.Word w=data.word(key);
      if (w==null || (!Lexicon.key(w.ru).contains(q) && !w.zh.contains(q))) continue;
      StudyStore.Card c=data.cards.get(key);
      if (bookFilter==1 && (c==null || c.seen==0 || c.due>now)) continue;
      if (bookFilter==2 && c!=null && c.seen>0) continue;
      count++;
      if(count<=listLimit) row(list,w.ru,brief(w.zh),R.drawable.s_arrow,()->open(w,"bookwords"));
    }
    if (count==0) add(list,txt("这本里没有符合条件的词。",15,muted,false),52);
    if (count>listLimit) {
      add(list,action("再看 "+Math.min(30,count-listLimit)+" 个词",0,false,()->{
        int y=scroll.getScrollY(); listLimit+=30; drawWordList(book,list);
        ScrollView view=scroll; view.post(()->view.scrollTo(0,y));
      }),-2);
    }
  }

  void metric(LinearLayout p, String label, int n) {
    LinearLayout v = box(true);
    v.setGravity(Gravity.CENTER);
    TextView number = txt("" + n, 23, blue, true), caption = txt(label, 13, muted, false);
    number.setGravity(Gravity.CENTER);
    caption.setGravity(Gravity.CENTER);
    v.addView(number);
    gap(v, 4);
    v.addView(caption);
    wide(p, v);
  }

  void shelf() {
    LinearLayout categories=secondary();
    Workbench.band(this,categories,"今日任务","");
    LinearLayout counts = box(false);
    counts.setBackground(surface(panel,2,line));
    pad(counts, 5, 12, 5, 12);
    metric(counts, "待复习", data.due());
    metric(counts, "待学新词", data.newRemaining());
    metric(counts, "已练过", data.todayCount());
    add(categories,counts,-2);
    LinearLayout booksPane=body;
    section(booksPane,"我的词库", (lex.books.size()-1) + " 册 · 分级词表");
    String[] groups = {"", "travel", "university", "modern", "school", "four", "six", "mine", "exam_practice"};
    String[] labels = {"全部系列", "走遍俄罗斯", "东方大学俄语", "新一代大学俄语", "中学与高考",
        "大学俄语四级", "大学俄语六级", "我的生词本", "中高考与俄语专八专项"};
    Spinner picker = new Spinner(this);
    picker.setContentDescription("按系列找书");
    if(frosted){
      ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels){
        @Override public View getView(int pos,View old,ViewGroup parent){
          TextView title=(TextView)super.getView(pos,old,parent);
          title.setTextSize(14);title.setTextColor(Atelier.INK);title.setGravity(Gravity.CENTER_VERTICAL);
          android.graphics.drawable.Drawable arrow=Atelier.image(WordActivity.this,Atelier.MENU).getDrawable();
          if(arrow!=null){arrow.setBounds(0,0,dp(21),dp(21));title.setCompoundDrawablesRelative(null,null,arrow,null);}
          pad(title,15,2,15,2);return title;
        }
      };
      picker.setAdapter(adapter);
    }else picker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
    picker.setSelection(shelfSeries);
    add(booksPane, picker, frosted?48:36);
    LinearLayout catalog = box(true);
    if(docked())row(categories,"继续斩词",lex.book(data.plan).title,R.drawable.s_book,()->show("home"));
    add(booksPane,catalog,-2);
    shelfBooks(catalog, groups[shelfSeries], groups, labels);
    picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
      @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
          int position, long id) {
        if (position == shelfSeries) return;
        shelfSeries = position;
        shelfBooks(catalog, groups[position], groups, labels);
      }
      @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
    });
    topics.shelf(categories);
  }

  private int shelfSeries;

  void openExamShelf() {
    shelfSeries=8;
    show("shelf");
  }

  private void shelfBooks(LinearLayout catalog, String series, String[] groups, String[] labels) {
    catalog.removeAllViews();
    String previous = "";
    for (Lexicon.Book b : lex.books) {
      if (!series.isEmpty() && !b.series.equals(series)) continue;
      if (!b.series.equals(previous)) {
        int index = java.util.Arrays.asList(groups).indexOf(b.series);
        if (index > 0) section(catalog, labels[index], "");
        previous=b.series;
      }
      int learned = 0;
      for (String k : b.words) {
        StudyStore.Card c = data.cards.get(k);
        if (c != null && c.seen > 0) learned++;
      }
      boolean current=data.plan.equals(b.k);
      if(frosted){
        Journal.book(this,catalog,b,current,learned);continue;
      }
      LinearLayout item=Workbench.lineItem(this,catalog,current?R.drawable.s_arrow:R.drawable.s_book,
          b.title,(current?"在学   ":"")+learned+" / "+b.words.size()+" 词",()->choose(b));
      item.setSelected(current);item.setBackground(TideControls.navigation(this,true));item.setTooltipText(b.sub);
    }
  }

  void choose(Lexicon.Book b) {
    LinearLayout wrap = box(true);
    pad(wrap, 16, 8, 16, 8);
    if (!b.k.equals("mine")) {
      add(wrap, txt("参考书 · " + b.reference, 14, ink, false), -2);
      gap(wrap, 5);
    }
    add(wrap, txt(b.sub + "  ·  " + b.words.size() + " 词", 14, muted, false), -2);
    if (b.themeCount > 0 && b.themeCount < b.words.size()) {
      gap(wrap,6);
      add(wrap,txt("本册主题 "+b.themeCount+" 词 · 分级拓展 "+(b.words.size()-b.themeCount)+" 词",
          13,muted,false),-2);
    }
    gap(wrap, 12);
    List<String> sample = new ArrayList<>();
    for (int i = 0; i < Math.min(3, b.words.size()); i++) sample.add(data.word(b.words.get(i)).ru);
    add(wrap, serif(android.text.TextUtils.join("   ·   ", sample), 17, ink), -2);
    gap(wrap, 14);
    DailyGoal.show(this,b.title,wrap,data.goal,true,goal->applyGoal(b.k,goal));
  }

  private void openGoal() {
    LinearLayout wrap=box(true);
    pad(wrap,16,8,16,8);
    DailyGoal.show(this,"调整学习目标",wrap,data.goal,false,goal->applyGoal(data.plan,goal));
  }

  private void applyGoal(String book,int goal) {
    try {
      data.plan(book,goal);
      quizKey = "";
      answer = -1;
      show("home");
    } catch (android.database.SQLException error) {
      fail(error);
    }
  }

  void start() {
    try {
      data.start();
      answer = -1;
      quizKey = "";
      show(data.session.active() ? "quiz" : "done");
    } catch (Exception e) {
      fail(e);
    }
  }

  List<String> options(Lexicon.Word w) {
    ArrayList<String> result = new ArrayList<>();
    result.add(w.zh);
    ArrayList<Lexicon.Word> words = new ArrayList<>(lex.core.values());
    Random random =
        new Random(w.k.hashCode() * 31L + data.session.index + data.session.day.hashCode());
    Collections.shuffle(words, random);
    List<String[]> meanings = new ArrayList<>();
    meanings.add(StudyLabEngine.senses(w.zh));
    for (Lexicon.Word x : words) {
      String[] candidate=StudyLabEngine.senses(x.zh);
      if (meanings.stream().noneMatch(m -> StudyLabEngine.overlappingMeanings(m,candidate))) {
        result.add(x.zh);
        meanings.add(candidate);
      }
      if (result.size() == 3) break;
    }
    Collections.shuffle(result, random);
    return result;
  }

  private LinearLayout answerPanel, answerDock;
  private View wordFace;

  void quiz(boolean advance) {
    if (!data.session.active()) {
      show("done");
      return;
    }
    Lexicon.Word w = data.word(data.session.queue.get(data.session.index));
    boolean entering = !w.k.equals(quizKey);
    if (entering) {
      quizKey = w.k;
      choices = options(w);
      answer = w.k.equals(restoredQuiz) && restoredAnswer >= -2 && restoredAnswer <= 5 ? restoredAnswer : -1;
      restoredQuiz = "";
    }
    int index = data.session.index, total = data.session.queue.size();
    boolean compactHeight = getResources().getConfiguration().screenHeightDp < 640;
    LinearLayout meta = box(false);
    if(frosted){
      meta.setBackground(Atelier.paper(this,0x99fffdf7,0x66ffffff,21));
      pad(meta,0,0,12,0);
      meta.setGravity(Gravity.CENTER_VERTICAL);
    }
    meta.addView(previousButton(),dp(frosted?48:36),dp(frosted?48:36));
    gap(meta,8);
    wide(meta, txt(lex.book(data.plan).title, 14, muted, true));
    meta.addView(txt((index + 1) + " / " + total, 14, blue, true));
    gap(body, compactHeight ? 6 : 12);
    add(body, meta, -2);
    gap(body, compactHeight ? 6 : 10);
    ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setMax(total);
    progress.setProgress(advance ? index : index + 1);
    if (advance) progress.setProgress(index+1);
    progress.setProgressTintList(android.content.res.ColorStateList.valueOf(frosted?Atelier.PINE:blue));
    add(body, progress, 5);
    gap(body, compactHeight ? 10 : 16);
    StudyStore.Card rec = data.cards.get(w.k);
    JSONObject hint = lex.usage.optJSONObject(w.k);
    String stressed = hint == null ? w.ru : hint.optString("stress", w.ru);
    LinearLayout card = box(true);
    scenicCard(card);
    boolean folio=Journal.tallPage(this);
    pad(card,folio?18:12,folio?17:frosted?10:4,folio?18:12,folio?29:frosted?16:8);
    LinearLayout head = box(false);
    String kind=rec==null||rec.seen==0?"新词":"复习";
    TextView part=txt(w.pos.isEmpty()?kind:kind+"  ·  "+w.pos,14,white,true);
    
    head.setGravity(Gravity.CENTER_VERTICAL);wide(head,part);
    ImageButton sound = new ImageButton(this);
    sound.setImageResource(R.drawable.s_audio);
    sound.setContentDescription("听发音");
    pad(sound,8,8,8,8);
    if(frosted)Atelier.set(sound,Atelier.SOUND);else sound.setColorFilter(ink);
    glass(sound, true, () -> voice.play(w.ru));
    if(frosted)sound.setBackground(Atelier.round(this,true));
    head.addView(sound, dp(frosted?48:36), dp(frosted?48:36));
    head.setTag("review.head");sound.setTag("review.sound");
    add(card, head, -2);
    rule(card);gap(card,folio?34:8);
    TextView word = serif(stressed, w.ru.length() > 14 ? 30 : w.ru.length() > 10 ? 36 : 46, white);
    word.setGravity((frosted?Gravity.CENTER:Gravity.START)|Gravity.CENTER_VERTICAL);
    word.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
    if(folio && w.ru.length()<=9 && getResources().getConfiguration().fontScale<=1.12f)word.setTextSize(42);
    word.setContentDescription(w.ru);word.setTag("review.word");
    add(card,word,-2);
    phonetics(card,w.k,white);
    card.getChildAt(card.getChildCount()-1).setTag("review.ipa");
    gap(card,folio?42:frosted?(compactHeight?15:26):compactHeight?9:16);
    card.getChildAt(card.getChildCount()-1).setTag("review.breath");
    TextView cue=txt("点词卡看释义",13,white,false);cue.setGravity((frosted?Gravity.CENTER:Gravity.START)|Gravity.CENTER_VERTICAL);
    cue.setTag("review.revealHint");add(card,cue,-2);
    
    add(body, card, -2);
    if (advance) arrive(card, 160);
    answerPanel = box(true);
    if(frosted&&!docked())gap(body,9);
    add(secondary(), answerPanel, -2);
    answerDock = box(false);
    dock(answerDock);
    wordFace = card;
    touchAction(card, () -> { if (answer == -1) reveal(4); });
    renderAnswer(w, rec, hint);
    reviewLedger(w);
  }

  private void reviewLedger(Lexicon.Word current) {
    gap(body,12);
    LinearLayout log=body;
    if(frosted){
      log=Journal.page(this,body);
      pad(log,11,8,11,8);
      LinearLayout counts=box(false);
      pad(counts,3,4,3,4);
      metric(counts,"今日新词",data.todayNew());
      metric(counts,"待复习",data.due());
      metric(counts,"待学新词",data.newRemaining());
      add(log,counts,-2);
    }else{
    Workbench.band(this,body,"今日进度","新词 "+data.todayNew()+" / "+data.goal);
    Workbench.lineItem(this,body,0,"待复习",data.due()+" 词",null);
    Workbench.lineItem(this,body,0,"待学新词",data.newRemaining()+" 词",null);
    }
    List<StudyStore.PreviousReview> history=data.reviewRows(0,5);
    boolean available=false;
    for(StudyStore.PreviousReview item:history)if(item!=null && !item.word.k.equals(current.k)){available=true;break;}
    if(!available)return;
    if(!frosted)gap(body,12);
    Workbench.band(this,log,"刚才练过的词","作答    /    隔天预估");
    long now=System.currentTimeMillis();
    String[] ratings={"忘记","模糊","认识"};
    for(int i=0;i<history.size();i++){
      StudyStore.PreviousReview item=history.get(i);
      if(item==null || item.word.k.equals(current.k))continue;
      StudyStore.Card card=data.cards.get(item.word.k);
      String score=card==null?"—":MemoryForecast.familiarity(card,now);
      int offset=i;
      String last=item.grade>=0&&item.grade<3?ratings[item.grade]:"—";
      Workbench.lineItem(this,log,R.drawable.s_clock,item.word.ru,last+"    /    "+score,
          ()->{historyOffset=offset;show("home");}).setTag("review.previous."+offset);
    }
  }

  private boolean compactReview(){
    android.content.res.Configuration c=getResources().getConfiguration();
    return !docked()&&(c.screenHeightDp<640||c.screenHeightDp<740&&c.fontScale>1.16f);
  }

  // Keep the word, its transcription and the working speaker together above the answers.
  private void condenseReview(){
    LinearLayout card=(LinearLayout)wordFace;
    if(card.findViewWithTag("review.compact")!=null)return;
    TextView word=card.findViewWithTag("review.word");
    TextView ipa=card.findViewWithTag("review.ipa");
    ImageButton sound=card.findViewWithTag("review.sound");
    ((ViewGroup)sound.getParent()).removeView(sound);
    card.removeAllViews();
    pad(card,14,6,9,6);
    LinearLayout lane=box(false);lane.setGravity(Gravity.CENTER_VERTICAL);lane.setTag("review.compact");
    LinearLayout text=box(true);
    word.setTextSize(word.length()>13?19:23);
    word.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
    ipa.setTextSize(13);ipa.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(ipa,0,1,0,0);
    add(text,word,-2);add(text,ipa,-2);
    wide(lane,text);gap(lane,6);lane.addView(sound,dp(48),dp(48));add(card,lane,-2);
  }

  private void renderAnswer(Lexicon.Word w, StudyStore.Card rec, JSONObject hint) {
    LinearLayout buttons = answerDock;
    if(frosted&&(answer!=-1||docked())){
      answerPanel.setBackground(Atelier.paper(this,0xc5fffef8,0xc8ffffff,24));
      pad(answerPanel,14,compactReview()?8:12,14,compactReview()?8:12);
    }
    wordFace.setClickable(answer == -1);
    if(answer!=-1&&frosted&&compactReview()){
      condenseReview();
    }else{
      wordFace.findViewWithTag("review.revealHint").setVisibility(answer==-1?View.VISIBLE:View.GONE);
      if(frosted)wordFace.findViewWithTag("review.breath").setVisibility(answer==-1?View.VISIBLE:View.GONE);
    }
    if (answer == -1) {
      if(getResources().getConfiguration().screenWidthDp>=840){
        Workbench.band(this,answerPanel,"练习工具","已练 "+data.todayCount()+" 词");
        row(answerPanel, "学习助手", "按可用时间安排今天的词", R.drawable.s_orb, () -> openAssistant("home"));
        row(answerPanel, "专项练习", "听音、拼写与词形", R.drawable.s_book, () -> openLab("home"));
        if(frosted){
          RecallLens lens=data.portrait();
          Workbench.band(this,answerPanel,"回想三题",RecallLens.MODES[lens.recommend()]);
          add(answerPanel,txt(lens.advice(),15,Atelier.FADE,false),-2);
          gap(answerPanel,12);
          View start=action("练三题",R.drawable.desk_puzzle,true,()->echo.open(null));
          start.setTag("review.echo");add(answerPanel,start,-2);
        }
      } else {
        LinearLayout shortcuts = box(false);
        wide(shortcuts, action("学习助手", R.drawable.s_orb, false, () -> openAssistant("home")));
        gap(shortcuts, 8);
        wide(shortcuts, action("专项练习", R.drawable.s_book, false, () -> openLab("home")));
        if(!frosted)gap(answerPanel, 8);
        add(answerPanel, shortcuts, -2);
      }
      wide(buttons, answerAction("看选项", false, () -> reveal(-2)));
      gap(buttons, 6);
      wide(buttons, answerAction("看释义", false, () -> reveal(4)));
      gap(buttons, 6);
      wide(buttons, answerAction("我认识", true, () -> {
        long now = SystemClock.elapsedRealtime();
        if (now - lastDirectGrade < 420) return;
        lastDirectGrade = now;
        grade(w.k, 2);
      }));
    } else if (answer == -2) {
      section(answerPanel, "选词义", "");
      for (int i = 0; i < choices.size(); i++) {
        final int n = i;
        if(!frosted)add(answerPanel, action(choices.get(i), 0, false, () -> reveal(n)), -2);
        else{
          LinearLayout option=box(false);option.setGravity(Gravity.CENTER_VERTICAL);
          option.setMinimumHeight(dp(48));option.setTag("review.choice."+n);
          option.setContentDescription(choices.get(i));glass(option,false,()->reveal(n));
          pad(option,10,6,14,6);
          TextView rank=txt(Character.toString((char)('A'+n)),15,Atelier.PINE,true);
          rank.setGravity(Gravity.CENTER);rank.setBackground(Atelier.paper(this,0xb5dbefea,0x74ffffff,15));
          option.addView(rank,dp(31),dp(31));gap(option,10);
          wide(option,txt(choices.get(i),16,Atelier.INK,false));
          gap(option,8);option.addView(Atelier.image(this,Atelier.NEXT),dp(15),dp(15));
          add(answerPanel,option,-2);
        }
        gap(answerPanel, 6);
      }
      wide(buttons, answerAction("看释义", false, () -> reveal(5)));
    } else {
      boolean tried = answer >= 0 && answer < 3;
      boolean correct = tried && choices.get(answer).equals(w.zh);
      if(frosted&&compactReview()){
        if(tried||answer==4)add(answerPanel,txt(tried?(correct?"答对了":"选错了"):"翻卡前想起来了吗？",13,Atelier.FADE,true),-2);
      }else section(answerPanel, tried ? (correct ? "答对了" : "选错了") : "词义",
          answer == 4 ? "翻卡前想起来了吗？" : "");
      add(answerPanel, txt(w.zh, 23, ink, true), -2);
      if (tried && !correct) {
        gap(answerPanel, 4);
        add(answerPanel, txt("刚才选了「" + choices.get(answer) + "」", 14, muted, false), -2);
      }
      MemoryCue.place(this,answerPanel,w,true);
      usage(answerPanel, w, hint);
      if (rec != null && !rec.note.isEmpty()) {
        section(answerPanel, "我的联想", "");
        add(answerPanel, txt(rec.note, 15, ink, false), -2);
      }
      wide(buttons, rating("没记住", w.k, 0));
      gap(buttons, 5);
      wide(buttons, rating("有点模糊", w.k, 1));
      if (!tried || correct) {
        gap(buttons, 5);
        wide(buttons, rating("记住了", w.k, 2));
      }
    }
    GlassKey.dress(this,buttons);
  }

  private View answerAction(String label, boolean primary, Runnable onTap) {
    View button = action(label, 0, primary, onTap);
    joinedGlass(button, primary);
    return button;
  }

  private StudyStore.AnswerSource answerSource(String key) {
    if (answer == -1) return StudyStore.AnswerSource.DIRECT;
    if (answer == 4) return StudyStore.AnswerSource.SELF_REPORT;
    if (answer >= 0 && answer < choices.size())
      return choices.get(answer).equals(data.word(key).zh)
          ? StudyStore.AnswerSource.CHOICE_CORRECT : StudyStore.AnswerSource.CHOICE_WRONG;
    return StudyStore.AnswerSource.AFTER_OPTIONS;
  }

  private View rating(String label, String key, int grade) {
    long now=System.currentTimeMillis();
    StudyStore.AnswerSource source = answerSource(key);
    long minutes=Math.max(1,Math.round((data.estimate(key,grade,source,now).card.due-now)/60000d));
    String later = data.repeatsThisRound(key, grade, source) ? "本轮再练"
        : minutes < 60 ? minutes + " 分钟后"
        : minutes < 1440 ? "约 " + Math.round(minutes / 60d) + " 小时后"
        : "约 " + Math.round(minutes / 1440d) + " 天后";
    LinearLayout button=box(true); button.setGravity(Gravity.CENTER);
    button.setMinimumHeight(dp(frosted?60:40)); pad(button,4,4,4,4);
    glass(button,grade==2,()->grade(key,grade));
    joinedGlass(button,grade==2);
    button.setContentDescription(label); button.setTooltipText(later);
    if(Build.VERSION.SDK_INT>=30) button.setStateDescription(later);
    TextView name=txt(label,16,grade==2?white:ink,true), time=txt(later,12,grade==2?white:muted,false);
    name.setGravity(Gravity.CENTER); time.setGravity(Gravity.CENTER);
    if(frosted){
      LinearLayout cap=box(false);cap.setGravity(Gravity.CENTER);
      if(getResources().getConfiguration().screenWidthDp>=360){
        cap.addView(Atelier.image(this,new int[]{Atelier.UNDO,Atelier.LAMP,Atelier.YES}[grade]),dp(17),dp(17));gap(cap,4);
      }
      name.setTextSize(14);cap.addView(name);add(button,cap,-2);gap(button,3);
    }else add(button,name,-2);
    add(button,time,-2);
    return button;
  }

  void dock(LinearLayout controls) {
    int edge=12;
    pad(controls, edge, 8, edge, 8);
    scenicDock(controls);
    LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-1,-2);
    if(!frosted && screen.equals("role_chat") && docked()){
      // The dock spans the full window. Inset its content, never its backing.
      controls.setPadding(dp(168+edge)+1,dp(8),dp(edge),dp(8));
    }
    if((controls==answerDock&&tablet())||(frosted&&docked())){
      int target=controls==answerDock?520:screen.equals("role_chat")?760:610;
      int gutter=dp(edge)+Math.max(dp(12),(getResources().getDisplayMetrics().widthPixels-dp(target))/2);
      controls.setPadding(gutter,dp(8),gutter,dp(8));
    }
    if(frosted){
      controls.setBackgroundColor(Color.TRANSPARENT);
      GlassKey.dress(this,controls);
    }
    View status=shell.findViewWithTag("workbench.status");
    int at=status==null?shell.getChildCount():shell.indexOfChild((View)status.getParent())-1;
    if(frosted && nav!=null && nav.getParent()==shell)at=shell.indexOfChild(nav);
    shell.addView(controls,at,size);
  }

  private void phonetics(LinearLayout host,String key,int color) {
    JSONObject entry=lex.reviewEvidence.optJSONObject(key);
    String reading=entry==null?"":entry.optString("ipa");
    boolean derived=entry!=null && entry.optBoolean("derived");
    if(reading.isEmpty() && "detail".equals(screen))return; // Full dictionary draws its own IPA.
    TextView ipa=txt(reading.isEmpty()?"":"IPA  "+reading+(derived?"  ·  按重音推导":""),16,color,false);
    if(color==white){ipa.setGravity((frosted?Gravity.CENTER:Gravity.START)|Gravity.CENTER_VERTICAL);if(frosted)ipa.setTextColor(Atelier.FADE);}
    pad(ipa,0,4,0,0);add(host,ipa,-2);
    if(!reading.isEmpty())return;
    ipa.setVisibility(View.GONE);
    io.execute(()->{
      try{
        JSONObject value=details.resolve(key);
        // A lemma's transcription cannot be used for the inflected word on the card.
        JSONObject exact=value==null?null:value.has("form")?value:value.optJSONObject("entry");
        String known=exact==null?"":exact.optString("ipa");
        String transcription=known.isEmpty()?lex.reference.entry(key).optString(1):known;
        if(!transcription.isEmpty())ui.post(()->{
          if(!ipa.isAttachedToWindow())return;
          ipa.setText("IPA  "+transcription);ipa.setVisibility(View.VISIBLE);
        });
      }catch(Exception error){android.util.Log.w("Slovo","Personal word pronunciation",error);}
    });
  }

  private void reviewSentence(LinearLayout host,String ru,String zh,boolean machine) {
    boolean concise=frosted&&compactReview();
    if(concise){gap(host,4);rule(host);gap(host,4);}
    else section(host,"例句","");
    LinearLayout row=box(false);
    TextView words=serif(ru,concise?17:19,ink);
    selectableWords(words,screen);
    wide(row,words);
    row.addView(iconButton(R.drawable.s_audio,"朗读例句",()->voice.playExtracted(ru)),dp(frosted?46:36),dp(frosted?46:36));
    add(host,row,-2);
    if(!zh.isEmpty()){
      TextView translation=txt((machine?"参考机译 · ":"")+zh,15,muted,false);
      translation.setTag("review.translation");
      add(host,translation,-2);
    }else {
      TextView translation=txt("翻译例句",15,blue,true);
      translation.setTag("review.translation");
      translation.setMinimumHeight(dp(36));translation.setGravity(Gravity.CENTER_VERTICAL);
      touchAction(translation,()->{
        if(!getPreferences(0).getBoolean(LocalLanguageModel.ENABLED,false)){
          new FeedbackDialog(this).setMessage("开启手机 AI 后，可以离线翻译这条例句。")
              .setNegativeButton("取消",null).setPositiveButton("开启并翻译",(dialog,id)->{
                getPreferences(0).edit().putBoolean(LocalLanguageModel.ENABLED,true).apply();
                translateExample(ru,translation);
              }).show();
        }else translateExample(ru,translation);
      });
      add(host,translation,-2);
    }
  }

  private void translateExample(String ru,TextView target) {
    target.setEnabled(false);target.setText("正在翻译…");
    io.execute(()->{
      String result;
      try{
        String cached=translations.find(ru);
        result=cached.isEmpty()?"参考机译 · "+translations.infer(ru):cached;
      }catch(Exception exception){result="重试翻译";}
      String text=result;
      ui.post(()->{
        if(!target.isAttachedToWindow())return;
        target.setText(text);target.setEnabled(text.equals("重试翻译"));
      });
    });
  }

  void usage(LinearLayout host,Lexicon.Word word,JSONObject hint) {
    String ru=hint==null?"":hint.optString("example");
    String zh=hint==null?"":hint.optString("translation");
    JSONObject evidence=lex.reviewEvidence.optJSONObject(word.k);
    JSONArray pair=evidence==null?null:evidence.optJSONArray("line");
    if(pair!=null && (ru.isEmpty() || evidence.has("meaning") || "词汐".equals(pair.optString(4))))
      reviewSentence(host,pair.optString(0),pair.optString(1),evidence.optBoolean("machine"));
    else if(!ru.isEmpty())reviewSentence(host,ru,zh,false);
    else {
      LinearLayout example=box(true);add(host,example,-2);
      io.execute(()->{
        JSONArray line=null;
        try {
          JSONObject result=details.resolve(word.k);
          JSONObject entry=result==null?null:result.optJSONObject("entry");
          JSONArray examples=entry==null?null:entry.optJSONArray("examples");
          if(examples!=null)line=examples.optJSONArray(0);
        } catch(Exception error){android.util.Log.w("Slovo","Review sentence lookup",error);}
        JSONArray found=line;
        ui.post(()->{
          if(!example.isAttachedToWindow())return;
          if(found!=null && !found.optString(0).isEmpty())
            reviewSentence(example,found.optString(0),found.optString(1),false);
          else add(example,action("请俄语老师举例",R.drawable.s_orb,false,()->roleChat.fromWord(word.ru)),-2);
        });
      });
    }
    String forms = hint==null?"":hint.optString("forms");
    if (!forms.isEmpty()) {
      section(host, "常见词形", "");
      add(host, txt(forms, 15, ink, false), -2);
    }
  }

  void reveal(int n) {
    if (answer >= 0 || (answer==-2 && n==-2)) return;
    answer = n;
    answerPanel.removeAllViews();
    answerDock.removeAllViews();
    Lexicon.Word w = data.word(quizKey);
    renderAnswer(w, data.cards.get(w.k), lex.usage.optJSONObject(w.k));
    finishTheme(screen);
    arrive(answerPanel,150);
    if(frosted&&compactReview()){
      final View anchor=wordFace;
      anchor.post(()->{
        if(anchor!=wordFace||!anchor.isShown()||answer!=n)return;
        Rect bounds = new Rect(0,0,anchor.getWidth(),anchor.getHeight());
        scroll.offsetDescendantRectToMyCoords(anchor,bounds);
        int y=Math.max(0,bounds.top-dp(6));
        if(Atelier.motion(this))scroll.smoothScrollTo(0,y);else scroll.scrollTo(0,y);
      });
      return;
    }
    if(n==-2&&frosted&&!docked()){
      final LinearLayout shown=answerPanel;
      shown.post(()->{
        if(shown.isShown()&&answer==-2){
          int usable=scroll.getHeight()-dp(5);
          shown.requestRectangleOnScreen(new Rect(0,0,shown.getWidth(),Math.min(usable,shown.getHeight()+dp(4))),!Atelier.motion(this));
        }
      });
    }
    if(n>=0){
      TextView translation=answerPanel.findViewWithTag("review.translation");
      if(translation!=null)translation.post(()->{
        if(!translation.isAttachedToWindow())return;
        Rect bounds=new Rect(0,0,translation.getWidth(),translation.getHeight()+dp(8));
        translation.requestRectangleOnScreen(bounds,!Atelier.motion(this));
      });
    }
  }

  void grade(String key, int grade) {
    try {
      if (!StudyStore.today().equals(data.session.day)) {
        quizKey = ""; answer = -1; show("home"); tip("新的一天，已更新今天的词卡"); return;
      }
      data.grade(key, grade, answerSource(key), System.currentTimeMillis());
      quizKey = "";
      answer = -1;
      voice.stop();
      scroll.scrollTo(0, 0);
      body.removeAllViews();
      if(sideBody!=null){sideScroll.scrollTo(0,0);sideBody.removeAllViews();}
      shell.removeView(answerDock);
      if (data.session.active()) {
        nextStudyScenery();
        quiz(true);
      }
      else done();
      finishTheme(screen);
    } catch (Exception e) {
      fail(e);
    }
  }

  void done() {
    Workbench.band(this,body,"本轮结果",lex.book(data.plan).title);
    add(body,previousButton(),48);
    boolean emptyBook=lex.book(data.plan).words.isEmpty();
    int remainingNew=data.newRemaining(), due=data.due();
    boolean more = due>0 || remainingNew>0;
    String heading=more ? "这一轮练完了" : emptyBook ? "这本还没有词"
        : data.goal==0 ? "到期复习已完成" : "今天的新词练完了";
    add(body, txt(heading, 29, ink, true), -2);
    gap(body, 14);
    add(body, txt("今天练过 " + data.todayCount() + " 个词", 16, muted, false), -2);
    gap(body, 22);
    if (more) {
      add(body,txt("待复习 "+due+" 词 · 待学 "+remainingNew+" 词",16,muted,false),-2);
      gap(body,9);
      add(body,action("继续下一轮",R.drawable.s_arrow,true,this::start),-2);
      gap(body,8);
    }
    int learned=0;
    for (StudyStore.Card c:data.cards.values()) if(c.seen>0) learned++;
    boolean canReview=learned>0;
    add(
        body,
        action(
            canReview ? "再练 "+Math.min(5,learned)+" 个词" : "去搜词",
            R.drawable.s_arrow,
            !more,
            () -> {
              if (!canReview) {
                show("search");
                return;
              }
              try {
                data.extraRound();
                quizKey = "";
                answer = -1;
                show("home");
              } catch (Exception e) {
                fail(e);
              }
            }),
        -2);
    gap(body, 9);
    add(body, action("换一本词库", R.drawable.s_shelf, false, () -> show("shelf")), -2);
    row(body,"学习助手","按可用时间安排今天的词",R.drawable.s_orb,()->openAssistant("home"));
    row(body, "专项练习", "自己挑一项练习", R.drawable.s_book, () -> openLab("home"));
  }

  void search() {
    searchTitleCount = body.getChildCount();
    LinearLayout field = box(false);
    field.setBackground(surface(white, 12, line));
    pad(field,12,0,0,0);
    sym(field, R.drawable.s_search, muted, 21);
    gap(field, 7);
    searchBox = new EditText(this);
    searchBox.setTextSize(14);
    searchBox.setTextColor(ink);
    searchBox.setHintTextColor(muted);
    searchBox.setHint("俄语、中文或拼读");
    searchBox.setBackground(null);
    searchBox.setSingleLine();
    searchBox.setMinimumHeight(dp(frosted?48:36));
    searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    searchBox.setText(query);
    searchBox.setSelection(query.length());
    wide(field, searchBox);
    if(frosted){searchBox.setBackground(null);searchBox.setPadding(0,0,0,0);}
    EditText currentField=searchBox;
    ImageButton clear=iconButton(R.drawable.s_close,"清空搜索",()->{
      currentField.setText("");
      currentField.requestFocus();
    });
    clear.setTag("lookup.clear");
    clear.setVisibility(currentField.length()==0?View.GONE:View.VISIBLE);
    if(frosted)pad(clear,13,13,13,13);
    field.addView(clear,dp(frosted?48:36),dp(frosted?48:36));
    add(body, field, -2);
    gap(body, 10);
    photoTools = box(false);
    wide(photoTools, action("拍照取词", R.drawable.s_camera, false, () -> takePhoto()));
    gap(photoTools, 8);
    wide(photoTools, action("从相册选", R.drawable.s_image, false, () -> pick(PHOTO)));
    add(body, photoTools, -2);
    if(getResources().getConfiguration().screenWidthDp>=840){
      gap(body,16);
      LinearLayout formsPanel=frosted?Journal.page(this,body):body;
      section(formsPanel,"按词形查","");
      String[][] forms={{"иду","我走 · 动词变位"},{"книгу","书 · 第四格"},{"друзья","朋友们 · 复数"}};
      for(String[] form:forms)row(formsPanel,form[0],form[1],R.drawable.s_search,()->{
        searchBox.setText(form[0]);searchBox.setSelection(searchBox.length());hideKeys();
      });
    }
    matches = box(true);
    if(frosted&&!docked())gap(body,8);
    add(secondary(), matches, -2);
    searchBox.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int st, int n, int a) {}

          public void onTextChanged(CharSequence s, int st, int b, int c) {
            if(currentField!=searchBox||!"search".equals(screen))return;
            clear.setVisibility(s.length()==0?View.GONE:View.VISIBLE);
            query = s.toString();
            lookup();
          }

          public void afterTextChanged(Editable e) {}
        });
    searchBox.setOnEditorActionListener(
        (v, id, event) -> {
          hideKeys();
          lookup();
          return true;
        });
    observeSearchKeyboard();
    lookup();
  }

  private void observeSearchKeyboard() {
    final LinearLayout page = shell;
    Rect frame = new Rect();
    keyboardListener = () -> {
      page.getWindowVisibleDisplayFrame(frame);
      boolean ime = page.getRootView().getHeight() - frame.bottom > dp(140);
      showTabs(!ime);
    };
    page.getViewTreeObserver().addOnGlobalLayoutListener(keyboardListener);
  }

  void lookup() {
    referencePanel.cancel();
    int seq = ++searchGeneration;
    String q = query.trim();
    matches.removeAllViews();
    if(frosted){
      boolean reading=!q.isEmpty()||!photoText.text.isEmpty();
      matches.setBackground(reading?Atelier.paper(this,0xc1fffdf6,0xc6ffffff,23):null);
      int pad=reading?12:0;pad(matches,pad,pad,pad,pad);
    }
    if (photoFooter != null) {
      shell.removeView(photoFooter);
      photoFooter = null;
    }
    for (int i = 0; i < searchTitleCount; i++)
      body.getChildAt(i).setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
    photoTools.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
    if (q.isEmpty()) {
      if (scanning) { feedback.inline(matches,"loading","正在识别图片中的文字…",null,null); return; }
      if (!photoText.text.isEmpty()) {
        renderPhotoResult();
      } else {
        if (!photoNotice.isEmpty()) {
          TextView notice = txt(photoNotice,15,muted,false);
          pad(notice,0,8,0,4);
          add(matches,notice,-2);
        }
        referencePanel.links(matches,"search");
        notebook.recent(matches);
        subhead(matches, "词库里的词");
        LinearLayout suggestions=frosted?Journal.page(this,matches):matches;
        if(frosted)pad(suggestions,10,4,10,4);
        Lexicon.Book b = lex.book(data.plan);
        for (int i = 0; i < Math.min(3, b.words.size()); i++) {
          Lexicon.Word v = data.word(b.words.get(i));
          row(suggestions, v.ru, v.zh, R.drawable.s_book, () -> open(v, "search"));
        }
      }
      return;
    }
    feedback.inline(matches,"loading","正在查找本机词典…",null,null);
    ui.postDelayed(
        () -> {
          if (seq != searchGeneration || !screen.equals("search")) return;
          io.execute(
              () -> {
                try {
                  List<Lexicon.Word> found = lex.search(q, false);
                  if(!found.isEmpty() && !topics.isPrepared()) {
                    List<Lexicon.Word> first=new ArrayList<>(found);
                    ui.post(()->{
                      if(seq!=searchGeneration || !screen.equals("search") || isDestroyed())return;
                      matches.removeAllViews();subhead(matches,"搜索结果");
                      for(Lexicon.Word item:first)row(matches,item.ru,brief(item.zh),R.drawable.s_book,()->open(item,"search"));
                    });
                  }
                  final ReferencePanel.Result info=referencePanel.load(q);
                  try { topics.extendSearch(q,found); }
                  catch(IOException e){if(found.isEmpty())throw e; android.util.Log.w("Slovo","Additional vocabulary",e);}
                  final List<Lexicon.Word> nearby=found.isEmpty()&&info.samples.isEmpty()?lex.closeSpellings(q):Collections.emptyList();
                  ui.post(
                      () -> {
                        if (seq != searchGeneration || !screen.equals("search") || isDestroyed())
                          return;
                        StudyStore.Card personal = data.cards.get(Lexicon.key(q));
                        if (personal != null
                            && found.stream().noneMatch(x -> x.k.equals(personal.k)))
                          found.add(0, personal.word());
                        String normalized = Lexicon.key(q);
                        HashSet<String> keys = new HashSet<>();
                        for (Lexicon.Word result : found) keys.add(result.k);
                        for (StudyStore.Card saved : data.cards.values()) {
                          if (found.size() >= 36) break;
                          if ((saved.k.startsWith(normalized) || saved.zh.contains(q))
                              && keys.add(saved.k)) found.add(saved.word());
                        }
                        matches.removeAllViews();
                        referencePanel.heading(matches,info);
                        if(!found.isEmpty())subhead(matches,"搜索结果");
                        boolean unmatched=found.isEmpty()&&!info.phrase&&info.forms.isEmpty()&&info.layout.isEmpty()
                            &&info.samples.isEmpty()&&nearby.isEmpty()&&info.meaning.isEmpty();
                        if (found.isEmpty()) {

                          if (!nearby.isEmpty()) {
                            subhead(matches,"你是不是想查");
                            for (Lexicon.Word near : nearby)
                              row(matches,near.ru,brief(near.zh),R.drawable.s_search,()->open(near,"search"));
                          }
                        }
                        if (found.isEmpty() && q.matches("[А-Яа-яЁё -]{1,48}")) {
                          row(matches, q, "听发音 · 补释义", R.drawable.s_plus,
                              () -> saveWords(Collections.emptyList(), Collections.singletonList(q)));
                        }
                        if(!found.isEmpty())referencePanel.word(matches,found.get(0));
                        referencePanel.samples(matches,info.samples,"search",q);
                        referencePanel.related(matches,info,seq,unmatched);
                        if(found.size()>1)resultPage(found, 1);
                        finishTheme("search");
                      });
                } catch (Exception e) {
                  ui.post(
                      () -> {
                        if(seq==searchGeneration && screen.equals("search") && !isDestroyed()){
                          matches.removeAllViews();
                          feedback.inline(matches,"error","未能读取词典。搜索内容已保留。","重新查词",this::lookup);
                        }
                      });
                }
              });
        },
        140);
  }

  private void photoTranscript() {
    subhead(matches, "识别原文");
    if(RuIndex.TOKEN.matcher(photoText.text).find())
      add(matches,action("逐句精读",R.drawable.desk_read,false,()->texts.open("search",photoText.text)),-2);
    LinkedHashMap<String,List<TextView>> translations = new LinkedHashMap<>();
    TextView status = txt("", 13, blue, true);
    status.setVisibility(View.GONE);
    status.setMinHeight(dp(36));
    status.setGravity(Gravity.CENTER_VERTICAL);
    touchAction(status, this::photoTranslationOptions);
    add(matches,status,-2);
    for (String sentence : photoText.sentences) {
      TextView line = txt(sentence, 17, ink, false);
      selectableWords(line,"search");
      add(matches,line,-2);
      String russian = PhotoText.russianSource(sentence);
      if (!russian.isEmpty()) {
        TextView translation = txt("译文准备中…",15,muted,false);
        pad(translation, 0, 3, 0, 0);
        translation.setTextIsSelectable(true);
        add(matches,translation,-2);
        List<TextView> occurrences = translations.get(russian);
        if (occurrences == null) {
          occurrences = new ArrayList<>();
          translations.put(russian, occurrences);
        }
        occurrences.add(translation);
      }
      gap(matches,9);
    }
    photoTranslator.observe(translations.keySet(), (source,value)->{
      List<TextView> views = translations.get(source);
      if (views != null) for (TextView view : views) view.setText(value);
    }, message->{
      status.setText(message);
      status.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
      status.setClickable(PhotoTranslator.OPTIONS.equals(message));
    });
    LinearLayout controls = box(false);
    wide(controls, flatPhotoAction("复制原文", () -> {
      android.content.ClipboardManager clipboard =
          (android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
      clipboard.setPrimaryClip(ClipData.newPlainText("拍照识别原文",photoText.text));
      if (Build.VERSION.SDK_INT < 33) tip("原文已复制");
    }));
    wide(controls,flatPhotoAction("校对原文",this::editPhotoText));
    wide(controls,flatPhotoAction("清除结果",()->{
      checked.clear();
      setPhotoText(new PhotoText(""));
      photoTranslator.observe(Collections.emptyList(),(source,value)->{},value->{});
      show("search");
    }));
    add(matches,controls,-2);
  }

  private void renderPhotoResult() {
    photoTranscript();
    if (!scanned.isEmpty()) photoRows();
    if (photoText.englishPhrases.isEmpty() && photoText.englishWords.isEmpty()) return;
    gap(matches,10);
    rule(matches);
    if (!photoText.englishPhrases.isEmpty()) {
      subhead(matches,"英文短语 · "+photoText.englishPhrases.size());
      TextView phrases = txt(String.join("\n",photoText.englishPhrases),16,ink,false);
      selectableWords(phrases,"search");
      add(matches,phrases,-2);
    }
    if (!photoText.englishWords.isEmpty()) {
      subhead(matches,"英文单词 · "+photoText.englishWords.size());
      TextView words = txt(String.join("  ·  ",photoText.englishWords),16,ink,false);
      selectableWords(words,"search");
      add(matches,words,-2);
    }
  }

  void selectableWords(TextView line,String from) {
    line.setTextIsSelectable(true);
    line.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
      @Override public boolean onCreateActionMode(ActionMode mode,Menu menu) {
        menu.add(0,1,0,"听读音").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        menu.add(0,2,1,"查词").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        return true;
      }
      @Override public boolean onPrepareActionMode(ActionMode mode,Menu menu) { return false; }
      @Override public void onDestroyActionMode(ActionMode mode) {}
      @Override public boolean onActionItemClicked(ActionMode mode,MenuItem item) {
        if(item.getItemId()!=1 && item.getItemId()!=2)return false;
        int start=Math.min(line.getSelectionStart(),line.getSelectionEnd());
        int end=Math.max(line.getSelectionStart(),line.getSelectionEnd());
        if(start<0 || end<=start || end>line.length())return false;
        String selected=line.getText().subSequence(start,Math.min(end,start+220)).toString().trim();
        mode.finish();
        if(item.getItemId()==1) speakSelection(selected);
        else lookupSelection(selected,from);
        return true;
      }
    });
  }

  private void speakSelection(String text) {
    String russian=PhotoText.russianSource(text);
    if(!russian.isEmpty() || text.matches("[А-Яа-яЁё]")) {
      voice.playExtracted(russian.isEmpty()?text:russian);
    } else if(text.matches("(?s).*\\p{IsHan}.*")) {
      voice.playInLanguage(text,Locale.SIMPLIFIED_CHINESE);
    } else {
      voice.playInLanguage(text,Locale.US);
    }
  }

  void lookupSelection(String text,String from) {
    if(text.isEmpty())return;
    String term=text.replaceAll("^[^\\p{L}]+|[^\\p{L}]+$","");
    if(term.isEmpty()) {
      tip("选中文字后再查");
      return;
    }
    io.execute(()->{
      try {
        List<Lexicon.Word> found=lex.search(term,true);
        topics.extendExact(term,found);
        if(found.isEmpty() && term.matches("(?s).*\\p{IsHan}.*"))found=lex.search(term,false);
        List<Lexicon.Word> results=found;
        ui.post(()->{
          if(isDestroyed() || !screen.equals(from))return;
          if(results.size()==1)open(results.get(0),from);
          else if(results.isEmpty()) {
            new FeedbackDialog(this).setTitle(term).setMessage("本机俄汉词典没有找到这个词条。")
                .setNegativeButton("返回",null)
                .setPositiveButton("听读音",(dialog,which)->speakSelection(term)).show();
          } else {
            String[] labels=results.stream().map(w->w.ru+"   "+brief(w.zh)).toArray(String[]::new);
            new FeedbackDialog(this).setTitle(term).setItems(labels,(dialog,position)->open(results.get(position),from))
                .setNegativeButton("返回",null).show();
          }
        });
      } catch(IOException error) {
        ui.post(()->{ if(!isDestroyed() && screen.equals(from))fail(error); });
      }
    });
  }

  private void photoTranslationOptions() {
    if (!photoTranslator.canTranslate()) return;
    boolean phone=LocalLanguageModel.enabled(getPreferences(0));
    if (BuildConfig.OPPO_OFFLINE) {
      if (phone) photoTranslator.translateOnPhone();
      else new FeedbackDialog(this).setTitle("开启手机翻译")
          .setMessage("整句翻译使用内置的中俄模型。")
          .setNegativeButton("返回",null)
          .setPositiveButton("开启",(dialog,which)->{
            getPreferences(0).edit().putBoolean(LocalLanguageModel.ENABLED,true).apply();
            photoTranslator.translateOnPhone();
          }).show();
      return;
    }
    new FeedbackDialog(this)
        .setTitle("翻译俄语句子")
        .setMessage("每次处理最多三句。手机翻译在本机完成。联网翻译会把俄语句子发给 MyMemory，图片仍留在手机。")
        .setNegativeButton("返回",null)
        .setNeutralButton(phone?"手机翻译":"开启手机 AI",(dialog,which)->{
          if(phone)photoTranslator.translateOnPhone();
          else openAiSettings("search");
        })
        .setPositiveButton("联网翻译",(dialog,which)->photoTranslator.translateOnline()).show();
  }

  private TextView flatPhotoAction(String label, Runnable action) {
    TextView view = txt(label,14,blue,true);
    view.setMinHeight(dp(36));
    view.setGravity(Gravity.CENTER);
    touchAction(view, action);
    return view;
  }

  private void setPhotoText(PhotoText value) {
    photoText = value;
    scanned = value.russianWords;
    photoWordLimit = 32;
  }

  private void editPhotoText() {
    EditText editor = new EditText(this);
    editor.setContentDescription("识别原文编辑框");
    editor.setGravity(Gravity.TOP);
    editor.setTextSize(16);
    editor.setText(photoText.text);
    editor.setMinLines(4);
    editor.setMaxLines(7);
    AlertDialog dialog = new FeedbackDialog(this).setTitle("校对原文").setView(editor)
        .setNegativeButton("取消", null).setPositiveButton("更新", (d,which)->{
          setPhotoText(new PhotoText(editor.getText().toString()));
          checked.retainAll(scanned);
          lookup();
        }).create();
    dialog.setCanceledOnTouchOutside(false);
    dialog.show();
  }

  void photoRows() {
    LinearLayout heading=box(false);
    wide(heading,txt("俄语取词 · "+scanned.size(),16,ink,true));
    boolean every = checked.size() == scanned.size();
    TextView selection = flatPhotoAction(every ? "取消全选" : "全选俄语词",()->{
      if (checked.size()==scanned.size()) checked.clear(); else checked.addAll(scanned);
      int y=scroll.getScrollY();
      lookup();
      scroll.post(()->scroll.scrollTo(0,y));
    });
    pad(selection,8,0,8,0);
    heading.addView(selection,-2,dp(36));
    gap(matches,5);
    rule(matches);
    add(matches,heading,-2);
    LinearLayout tools = box(false);
    TextView save = txt("", 15, white, true);
    save.setGravity(Gravity.CENTER);
    save.setMinimumHeight(dp(40));
    pad(save, 8, 6, 8, 6);
    glass(save, true, this::resolveSelected);
    wide(tools, save);
    gap(tools, 7);
    wide(
        tools,
        action(
            "取消选择",
            0,
            false,
            () -> {
              int y=scroll.getScrollY();
              checked.clear();
              lookup();
              scroll.post(()->scroll.scrollTo(0,y));
            }));
    photoFooter = tools;
    dock(tools);
    Runnable refresh =
        () -> {
          selection.setText(checked.size()==scanned.size()?"取消全选":"全选俄语词");
          boolean enabled = !checked.isEmpty();
          save.setText(enabled ? "加入词库（" + checked.size() + "）" : "加入词库");
          tools.setVisibility(enabled ? View.VISIBLE : View.GONE);
        };
    refresh.run();
    for (int i=0; i<Math.min(photoWordLimit,scanned.size()); i++) {
      String token = scanned.get(i);
      LinearLayout r = box(false);
      r.setGravity(Gravity.CENTER_VERTICAL);
      CheckBox cb = new CheckBox(this);
      cb.setContentDescription("选择 " + token);
      cb.setChecked(checked.contains(token));
      r.addView(cb, dp(frosted?48:36), dp(frosted?48:36));
      cb.setOnCheckedChangeListener(
          (v, on) -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (on) checked.add(token);
            else checked.remove(token);
            refresh.run();
            if(on)r.post(()->r.requestRectangleOnScreen(new Rect(0,0,r.getWidth(),r.getHeight()),false));
          });
      TextView word = serif(token, 18, ink);
      word.setMinHeight(dp(frosted?48:36));
      word.setGravity((frosted?Gravity.CENTER:Gravity.START)|Gravity.CENTER_VERTICAL);
      word.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
      touchAction(word, () -> lookupSelection(token,"search"));
      wide(r, word);
      ImageView read = icon(R.drawable.s_audio, blue);
      pad(read,8,8,8,8);
      read.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
      read.setContentDescription("朗读 " + token);
      touchAction(read, () -> voice.playExtracted(token));
      r.addView(read, dp(frosted?48:36), dp(frosted?48:36));
      add(matches, r, -2);
      rule(matches);
    }
    if (photoWordLimit<scanned.size())
      add(matches,flatPhotoAction("展开更多俄语词",()->{
        photoWordLimit+=32;
        lookup();
      }),-2);
  }

  void resolveSelected() {
    List<String> selected = new ArrayList<>(checked);
    if (selected.isEmpty()) return;
    int view = searchGeneration;
    if (resolvingGeneration == view) return;
    resolvingGeneration = view;
    io.execute(
        () -> {
          try {
            LinkedHashMap<String, Lexicon.Word> found = new LinkedHashMap<>();
            ArrayList<String> unknown = new ArrayList<>();
            for (String token : selected) {
              List<Lexicon.Word> options = lex.search(token, true);
              topics.extendExact(token,options);
              if (options.isEmpty()) unknown.add(token);
              else {
                Lexicon.Word w = options.get(0);
                found.put(w.k, w);
              }
            }
            ui.post(
                () -> {
                  if (!isDestroyed() && screen.equals("search") && view == searchGeneration)
                    saveWords(found.values(), unknown);
                  if (resolvingGeneration == view) resolvingGeneration = -1;
                });
          } catch (Exception e) {
            ui.post(() -> {
              if (resolvingGeneration == view) resolvingGeneration = -1;
              if (!isDestroyed() && screen.equals("search") && view == searchGeneration) fail(e);
            });
          }
        });
  }

  void saveWords(Collection<Lexicon.Word> found, List<String> unknown) {
    LinkedHashMap<String, Lexicon.Word> picked = new LinkedHashMap<>();
    for (Lexicon.Word w : found) picked.put(w.k, w);
    LinearLayout pane = box(true);
    pad(pane, 20, 6, 20, 10);
    add(pane, txt("存到", 14, muted, false), -2);
    List<Lexicon.Book> books = new ArrayList<>(lex.books);
    Collections.rotate(books, 1);
    ArrayList<String> labels = new ArrayList<>();
    for (Lexicon.Book b : books) labels.add(b.title);
    Spinner dest = new Spinner(this);
    ArrayAdapter<String> adapter =
        new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels);
    dest.setAdapter(adapter);
    dest.setContentDescription("目标词库");
    add(pane, dest, 52);
    LinearLayout forms = box(true);
    boolean singleUnknown = picked.isEmpty() && unknown.size() == 1;
    Map<String, EditText> fields = new LinkedHashMap<>();
    if (!picked.isEmpty()) {
      StringBuilder list = new StringBuilder();
      for (Lexicon.Word w : picked.values()) {
        if (list.length() > 0) list.append(" · ");
        list.append(w.ru);
      }
      add(forms, txt(list.toString(), 14, muted, false), -2);
    }
    for (String word : unknown) {
      gap(forms, 7);
      add(forms, serif(word, 18, ink), -2);
      if (singleUnknown)
        add(forms, action("听发音", R.drawable.s_audio, false, () -> voice.play(word)), -2);
      EditText e = new EditText(this);
      e.setSingleLine();
      e.setHint(singleUnknown ? "填写中文释义" : "补个释义，留空跳过");
      e.setContentDescription("中文释义：" + word);
      e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(180)});
      fields.put(word, e);
      add(forms, e, 50);
    }
    ScrollView contents = new ScrollView(this);
    contents.addView(forms);
    add(pane, contents, unknown.size() > 2 || picked.size() > 12 ? 159 : -2);
    AlertDialog dialog =
        new FeedbackDialog(this)
            .setTitle("加入词库")
            .setView(pane)
            .setNegativeButton("取消", null)
            .setPositiveButton("加入", null)
            .create();
    if (!fields.isEmpty()) dialog.setCanceledOnTouchOutside(false);
    dialog.setOnShowListener(
        x ->
            dialog
                .getButton(-1)
                .setOnClickListener(
                    v -> {
                      LinkedHashMap<String, Lexicon.Word> all = new LinkedHashMap<>(picked);
                      for (Map.Entry<String, EditText> pair : fields.entrySet()) {
                        String z = pair.getValue().getText().toString().trim();
                        if (!z.isEmpty()) {
                          String k = Lexicon.key(pair.getKey());
                          all.put(k, new Lexicon.Word(k, pair.getKey(), z, "自录词"));
                        }
                      }
                      if (all.isEmpty()) {
                        if (!fields.isEmpty()) WorkspaceState.invalid(fields.values().iterator().next(),"先填一个释义");
                        return;
                      }
                      Lexicon.Book b = books.get(dest.getSelectedItemPosition());
                      try {
                        int added = data.addToBook(b.k, all.values());
                        dialog.dismiss();
                        checked.clear();
                        show(screen);
                        tip(added == 0 ? "这些词已在词库里" : "已加入「" + b.title + "」");
                      } catch (Exception e) {
                        fail(e);
                      }
                    }));
    dialog.show();
  }

  void resultPage(List<Lexicon.Word> found, int start) {
    int end = Math.min(start + 9, found.size());
    for (int i = start; i < end; i++) {
      Lexicon.Word v = found.get(i);
      referencePanel.word(matches,v);
    }
    if (end < found.size()) {
      final View[] more = new View[1];
      more[0] =
          action(
              "更多词条",
              0,
              false,
              () -> {
                matches.removeView(more[0]);
                resultPage(found, end);
              });
      add(matches, more[0], -2);
    }
  }

  String brief(String v) {
    return v.length() > 54 ? v.substring(0, 54) + "…" : v;
  }

  void subhead(LinearLayout p, String name) {
    if(frosted){Journal.band(this,p,name,"");return;}
    gap(p, 17);
    add(p, txt(name, 17, ink, true), -2);
    gap(p, 8);
  }

  void open(Lexicon.Word w, String from) {
    if ("detail".equals(from)) {
      if(shown!=null&&!shown.k.equals(w.k)){if(nested.size()>=12)nested.removeLast();nested.push(shown);}
    } else {
      nested.clear();detailScroll=scroll==null?0:scroll.getScrollY();
      detailFrom=from;
    }
    if ("search".equals(from)||"detail".equals(from)||StudyText.PAGE.equals(from)) notebook.remember(w);
    shown = w;
    show("detail");
  }

  void photoStrip(LinearLayout host,int location,int height) {rule(host);}

  void photoStrip(int location, int height) {
    photoStrip(body, location, height);
  }

  void openQuotes(String from) {
    quoteFrom = from;
    show("quotes");
  }

  void openLab(String from) {
    labFrom = from;
    lab = new StudyLab(this);
    show("lab");
  }

  void openPronunciation() {
    openLab("desk");
    lab.openPronunciation();
  }

  int quoteIndex() {
    return Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        + getPreferences(0).getInt("postcardVariation", 0);
  }

  void quoteTeaser(LinearLayout host) {
    boolean personal = getPreferences(0).getBoolean("postcardPersonal", false);
    String[] q = Postcards.entry(personal, quoteIndex(), data);
    LinearLayout note = box(true);
    note.setBackground(surface(PaperActivity.panel,2,line));
    touchAction(note, () -> openQuotes("atlas"));
    pad(note, 8, 8, 8, 8);
    LinearLayout top = box(false);
    wide(top, txt("俄语明信片", 14, blue, true));
    sym(top, R.drawable.s_arrow, blue, 16);
    add(note, top, -2);
    gap(note, 6);
    TextView excerpt = serif(getPreferences(0).getString("quoteText",q[0]), 19, ink);
    excerpt.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
    add(note, excerpt, -2);
    add(host, note, -2);
  }

  void postcards() {
    boolean personal = getPreferences(0).getBoolean("postcardPersonal", false);
    int index = quoteIndex();
    int location =
        personal
            ? Math.floorMod(index, 6)
            : Postcards.VERSE_PLACE[Math.floorMod(index, Postcards.VERSE.length)];
    place = location;
    LinearLayout modes = box(false);
    for (String title : new String[] {"读一句诗", "写给自己"}) {
      boolean selectPersonal = title.equals("写给自己");
      View choice =
          action(
              title,
              0,
              selectPersonal == personal,
              () -> {
                getPreferences(0).edit().putBoolean("postcardPersonal", selectPersonal).apply();
                show("quotes");
              });
      choice.setSelected(selectPersonal == personal);
      wide(modes, choice);
      if (!selectPersonal) gap(modes, 8);
    }
    add(body, modes, -2);
    LinearLayout panel = box(true);
    add(body, panel, -2);
    fillPostcard(panel, personal, index, location);
    LinearLayout buttons = box(false);
    wide(
        buttons,
        action(
            "换一句",
            0,
            true,
            () -> {
              getPreferences(0)
                  .edit()
                  .remove("quoteText").putInt("postcardVariation", getPreferences(0).getInt("postcardVariation", 0) + 1)
                  .apply();
              int next = quoteIndex();
              int land = personal ? Math.floorMod(next, 6)
                  : Postcards.VERSE_PLACE[Math.floorMod(next, Postcards.VERSE.length)];
              fillPostcard(panel, personal, next, land);
              arrive(panel, 160);
            }));
    gap(buttons,8);
    wide(buttons,action("编辑文字",0,false,()->{
      EditText field=new EditText(this);
      field.setMaxLines(4);
      field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(240)});
      field.setText(getPreferences(0).getString("quoteText",Postcards.entry(personal,quoteIndex(),data)[0]));
      new FeedbackDialog(this).setTitle("我的明信片").setView(field).setNegativeButton("取消",null)
        .setPositiveButton("保存",(d,v)->{
          String text=field.getText().toString().trim();
          if(text.isEmpty())getPreferences(0).edit().remove("quoteText").apply();
          else getPreferences(0).edit().putString("quoteText",text).apply();
          show("quotes");
        }).show();
    }));
    gap(body,8);add(body,buttons,-2);
  }

  private void fillPostcard(LinearLayout panel, boolean personal, int index, int location) {
    panel.removeAllViews();
    location=getPreferences(0).getInt("quotePlace",location);
    gap(panel,8);
    String[] entry = Postcards.entry(personal, index, data);
    if(getPreferences(0).contains("quoteText")) entry=new String[]{getPreferences(0).getString("quoteText",""),"","我的明信片"};
    Workbench.band(this,panel,entry[2],"");
    TextView excerpt=txt(entry[0],14,ink,false);pad(excerpt,8,8,8,8);
    selectableWords(excerpt,"quotes");add(panel,excerpt,-2);rule(panel);
    if(!entry[1].isEmpty()){
      TextView translation=txt(entry[1],13,muted,false);pad(translation,8,8,8,8);
      add(panel,translation,-2);rule(panel);
    }
    if(docked()){
      sideBody.removeAllViews();panel=secondary();
      Workbench.band(this,panel,"摘句操作",personal?"个人":"诗歌");
    }
    notebook.postcardActions(panel, entry, location);
  }

  void portrait() {new PortraitScreen(this).show();}

  void credits() {
    try (java.io.BufferedReader reader =
        new java.io.BufferedReader(
            new java.io.InputStreamReader(
                getAssets().open("photography.json"), java.nio.charset.StandardCharsets.UTF_8))) {
      JSONObject meta = new JSONObject(reader.readLine());
      JSONArray works = meta.getJSONArray("scenes"), books = meta.getJSONArray("books");
      section("分类词库来源","");
      credit("俄语词形补充","OpenCorpora 贡献者 · CC BY-SA 3.0","https://opencorpora.org/");
      credit("双语例句","Tatoeba 贡献者 · CC BY 2.0 FR","https://tatoeba.org/");
      credit("俄语维基词典","Wiktionary 贡献者 · Kaikki / CC BY-SA 4.0","https://kaikki.org/ruwiktionary/");
      credit("考试分级词表","OpenRussian · CC BY-SA","https://en.openrussian.org/dictionary-data");
      section("风景摄影", "裁切、缩放与模糊处理");
      for (int i = 0; i < works.length(); i++) {
        JSONObject item = works.getJSONObject(i);
        credit(
            item.getString("title"),
            item.getString("author") + " · " + item.getString("license"),
            item.getString("url"));
      }
      section("参考书封面", "词库由词汐自编");
      for (int i = 0; i < books.length(); i++) {
        JSONObject item = books.getJSONObject(i);
        credit(item.getString("title"), item.optString("author", "书目与封面来源"), item.getString("url"));
      }
      section("诗句", "");
      credit("普希金 · 诗选", "普希金博物馆藏诗集", "https://www.pushkinland.ru/2018/pushkin/poems.php");
      credit(
          "丘特切夫 · 诗选", "俄罗斯文化门户", "https://www.culture.ru/literature/poems/author-fedor-tyutchev");
    } catch (Exception e) {
      fail(e);
    }
  }

  void credit(String title, String author, String url) {
    row(
        body,
        title,
        author,
        R.drawable.s_book,
        () -> {
          try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
          } catch (ActivityNotFoundException e) {
            tip("此设备没有可用的浏览器");
          }
        });
  }

  void memoryChart() {
    memory = new MemoryPage(this);
    show("memory");
  }

  private void openAssistant(String from) {
    assistantFrom=from;
    show("assistant");
  }

  void atlas() {
    gap(body, 9);
    assistant.addReminder(()->openAssistant("atlas"));
    gap(body, 13);
    new PortraitScreen(this).link(body);
    LinearLayout journal=secondary();
    if(frosted&&!docked())gap(journal,12);
    quoteTeaser(journal);
    Map<String,Double> interests=data.interests();
    if(!interests.isEmpty()){
      gap(journal,14);
      LinearLayout topics=frosted?Journal.page(this,journal):journal;
      add(topics,txt("最近聊到的词",16,blue,true),-2);
      List<String> ranked=new ArrayList<>(interests.keySet());
      ranked.sort(Comparator.<String>comparingDouble(interests::get).reversed().thenComparing(k->k));
      for(String key:ranked.subList(0,Math.min(5,ranked.size()))){
        Workbench.lineItem(this,topics,0,key,"",()->lookupSelection(key,"atlas"));
      }
    }
    if(frosted)gap(body,12);
    LinearLayout choices=frosted?Journal.page(this,body):body;
    if(frosted)pad(choices,10,5,10,5);
    row(choices, "俄语对话", "用离线模型练真实场景", R.drawable.s_chat, () -> show("role_chat"));
    row(choices, "记忆曲线", "预测、复习计划与练习记录", R.drawable.s_curve, this::memoryChart);
    row(choices, "最近练过", "查看词表和熟练度", R.drawable.s_clock, () -> {
      recentPage=0;
      show("recent");
    });
    row(choices, "专项练习", "听音、拼写与词形", R.drawable.s_book, () -> openLab("atlas"));
  }

  private void recentWords() {
    ArrayList<StudyStore.Card> list = new ArrayList<>();
    for (StudyStore.Card card : data.cards.values()) if (card.seen>0) list.add(card);
    list.sort(Comparator.<StudyStore.Card>comparingLong(c->c.last).reversed().thenComparing(c->c.k));
    section("练习记录",list.size()+" 个词");
    if (list.isEmpty()) {
      feedback.inline(body,"empty","练过的词会收在这里。","去斩词",this::start);
      return;
    }
    add(body,txt("刚练过的词先等复测。数字是再过一天，预计还能想起词义的概率。",14,muted,false),-2);
    gap(body,8);
    int pages=(list.size()+RECENT_PAGE_SIZE-1)/RECENT_PAGE_SIZE;
    recentPage=Math.max(0,Math.min(recentPage,pages-1));
    long now=System.currentTimeMillis();
    int end=Math.min(list.size(),(recentPage+1)*RECENT_PAGE_SIZE);
    for (int i=recentPage*RECENT_PAGE_SIZE;i<end;i++) {
      StudyStore.Card c = list.get(i);
      LinearLayout r = box(false);
      click(r, paper, 12, 0, () -> open(data.word(c.k), "recent"));
      r.setGravity(Gravity.CENTER_VERTICAL);
      r.setMinimumHeight(dp(40));
      pad(r,12,8,12,8);
      LinearLayout words = box(true);
      add(words, serif(c.ru, 18, ink), -2);
      gap(words, 3);
      add(words, txt(brief(c.zh), 13, muted, false), -2);
      wide(r, words);
      gap(r,8);
      LinearLayout maturity=box(false);
      maturity.setGravity(Gravity.CENTER_VERTICAL);
      String value=MemoryForecast.familiarity(c,now);
      sym(maturity,R.drawable.s_clock,blue,18);
      gap(maturity,4);
      TextView percent=txt(value,15,blue,true);
      percent.setContentDescription("熟练度 "+value);
      maturity.addView(percent);
      r.addView(maturity);
      add(body, r, -2);
      gap(body, 6);
    }
    if (pages>1) {
      LinearLayout nav=box(false);
      if(recentPage>0)wide(nav,action("上一页",R.drawable.s_back,false,()->{recentPage--;show("recent");}));
      if(recentPage+1<pages)wide(nav,action("下一页",R.drawable.s_arrow,false,()->{recentPage++;show("recent");}));
      add(body,nav,-2);
    }
  }

  void detail() {
    if (shown == null) {
      show("search");
      return;
    }
    Lexicon.Word w = shown;
    StudyStore.Card c = data.cards.get(w.k);
    gap(body, 8);
    add(body, txt(w.pos.isEmpty() ? "俄语词条" : w.pos, 13, blue, true), -2);
    gap(body, 7);
    JSONObject usage = lex.usage.optJSONObject(w.k);
    add(
        body,
        serif(
            usage == null ? w.ru : usage.optString("stress", w.ru),
            w.ru.length() > 14 ? 30 : 37,
            ink),
        -2);
    phonetics(body,w.k,muted);
    gap(body, 14);
    TextView definition = txt(w.zh, 19, ink, false);
    definition.setTextIsSelectable(true);
    definition.setBackground(surface(panel,2,line));
    pad(definition, 8, 8, 8, 8);
    add(body, definition, -2);
    MemoryCue.place(this,body,w,false);
    gap(body, 8);
    LinearLayout listening = box(false);
    wide(listening, action("听发音", R.drawable.s_audio, true, () -> voice.play(w.ru)));
    gap(listening,8);
    wide(listening, action("慢速读音", 0, false, () -> voice.playSlow(w.ru)));
    add(body,listening,-2); 
    if(EchoRound.safe(data.word(w.k))){
      gap(body,8);
      View round=action("从这个词开始练",R.drawable.desk_puzzle,false,()->echo.open(w.k));
      round.setTag("echo.word");add(body,round,-2);
    }
    gap(body, 8);
    if (c == null) {
      add(
          body,
          action(
              "加入词库",
              R.drawable.s_plus,
              true,
              () -> {
                saveWords(Collections.singletonList(w), Collections.emptyList());
              }),
          -2);
    } else {
      section("我的联想", "");
      Bitmap bitmap = c.image.isEmpty() ? null :
          BitmapFactory.decodeFile(new File(getFilesDir(), c.image).getPath());
      if (bitmap != null) {
        ImageView image = new ImageView(this);
        image.setImageBitmap(bitmap);
        image.setContentDescription("这个词的个人联想图片");
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        add(body, image, 157);
        gap(body, 8);
      }
      if (!c.note.isEmpty()) {
        add(body, txt(c.note, 17, ink, false), -2);
        gap(body, 9);
      }
      LinearLayout r = box(false);
      wide(r, action("写联想", 0, false, () -> memo(c)));
      gap(r, 8);
      wide(
          r,
          action(
              "配图片",
              R.drawable.s_image,
              false,
              () -> {
                attachKey = c.k;
                pick(MEMO);
              }));
      add(body, r, -2);
      section("复习记录", "");
      String when =
          c.seen == 0
              ? "已加入下次新词计划"
              : new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(c.due));
      add(body, txt("已练 " + c.seen + " 次  ·  斩下 " + c.hits + " 次", 15, ink, false), -2);
      gap(body, 5);
      add(body, txt(c.seen == 0 ? when : "下次复习  " + when, 14, muted, false), -2);
      if(c.seen>0) {
        gap(body,6);
        add(body,txt("记住 "+c.hits+" 次　模糊 "+Math.max(0,c.seen-c.hits-c.miss)+" 次　忘记 "+c.miss+" 次",14,muted,false),-2);
      }
    }
    if (c != null) {
      gap(body, 12);
      add(
          body,
          action(
              "存到其他词库",
              R.drawable.s_shelf,
              false,
              () -> saveWords(Collections.singletonList(w), Collections.emptyList())),
          -2);
    }
    topics.dictionaryNote(w,body);
    details.render(w);
    if (!lex.core.containsKey(w.k) && !w.pos.equals("自录词")) {
      gap(body, 22);
      add(body, txt("词汐学习词表 · 含中俄维基词典贡献者数据（经 Kaikki 整理，CC BY-SA 4.0）。详见数据说明。", 12, muted, false), -2);
    }
  }

  void memo(StudyStore.Card c) {
    EditText ed = new EditText(this);
    ed.setText(c.note);
    ed.setMaxLines(4);
    ed.setFilters(new InputFilter[] {new InputFilter.LengthFilter(240)});
    ed.setHint("这个词让你想到什么？");
    ed.setContentDescription("个人联想");
    AlertDialog dialog = new FeedbackDialog(this)
        .setTitle("我的联想")
        .setView(ed)
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "保存",
            (d, w) -> {
              try {
                StudyStore.Card updated = data.cards.get(c.k).copy();
                updated.note = ed.getText().toString().trim();
                data.save(updated);
                show("detail");
              } catch (android.database.SQLException e) {
                fail(e);
              }
            })
        .create();
    dialog.setCanceledOnTouchOutside(false);
    dialog.show();
  }

  void photoMenu() {
    new FeedbackDialog(this)
        .setTitle("识别照片文字")
        .setItems(
            new String[] {"拍照识别", "从相册选图"},
            (d, w) -> {
              if (w == 0) takePhoto();
              else pick(PHOTO);
            })
        .show();
  }

  void pick(int code) {
    if (code == PHOTO && scanning) return;
    try {
      startActivityForResult(
          new Intent(Intent.ACTION_OPEN_DOCUMENT)
              .addCategory(Intent.CATEGORY_OPENABLE)
              .setType("image/*"),
          code);
    } catch (ActivityNotFoundException e) {
      tip("当前设备没有可用的图片选择器");
    }
  }

  void takePhoto() {
    if (scanning) return;
    try {
      Uri u = CameraFile.uri(this);
      Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, u);
      i.setClipData(ClipData.newRawUri("拍照识字", u));
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      startActivityForResult(i, CAMERA);
    } catch (ActivityNotFoundException | SecurityException e) {
      tip("当前无法打开相机，可以从相册选图");
    }
  }

  @Override
  protected void onActivityResult(int req, int res, Intent intent) {
    super.onActivityResult(req, res, intent);
    if (res != RESULT_OK) {
      if (req == CAMERA) {
        CameraFile.file(this).delete();
        revokeUriPermission(CameraFile.uri(this), Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
      }
      return;
    }
    Uri uri = req == CAMERA ? CameraFile.uri(this) : intent == null ? null : intent.getData();
    if (uri == null) return;
    if (data == null) {
      ui.postDelayed(
          () -> {
            if (!isDestroyed()) onActivityResult(req, res, intent);
          },
          150);
      return;
    }
    if(req==StudyText.READ_FILE||req==StudyText.EXPORT){texts.file(req,uri);return;}
    if(req==CourseModels.IMPORT){CourseModels.importFile(this,uri);return;}
    if (req == MEMO) {
      String key = attachKey;
      io.execute(
          () -> {
            String name = "memopics/" + UUID.randomUUID() + ".jpg";
            File image = new File(getFilesDir(), name);
            try {
              Bitmap b = PhotoWords.bitmap(this, uri, 720);
              File dir = new File(getFilesDir(), "memopics");
              dir.mkdirs();
              try (OutputStream out = new FileOutputStream(image)) {
                if (!b.compress(Bitmap.CompressFormat.JPEG, 83, out))
                  throw new IOException("图片保存失败");
              } finally {
                b.recycle();
              }
              ui.post(
                  () -> {
                    StudyStore.Card previous = isDestroyed() ? null : data.cards.get(key);
                    if (previous == null) {
                      image.delete();
                      return;
                    }
                    StudyStore.Card updated = previous.copy();
                    updated.image = name;
                    try {
                      data.save(updated);
                    } catch (android.database.SQLException e) {
                      image.delete();
                      fail(e);
                      return;
                    }
                    if (!previous.image.isEmpty()) new File(getFilesDir(), previous.image).delete();
                    if (screen.equals("detail") && shown != null && key.equals(shown.k)) show("detail");
                  });
            } catch (Exception e) {
              image.delete();
              ui.post(() -> fail(e));
            }
          });
      return;
    }
    if (req != PHOTO && req != CAMERA || scanning) return;
    scanning = true;
    photoNotice = "";
    query = "";
    setPhotoText(new PhotoText(""));
    checked.clear();
    show("search");
    io.execute(
        () -> {
          try {
            PhotoText result = PhotoWords.scan(this, uri);
            ui.post(
                () -> {
                  if (isDestroyed()) return;
                  scanning = false;
                  setPhotoText(result);
                  photoNotice = result.text.isEmpty() ? "没有读到文字。对焦后再拍一张。" : "";
                  if (screen.equals("search")) show("search");
                });
          } catch (Throwable e) {
            ui.post(
                () -> {
                  scanning = false;
                  if (!isDestroyed()) {
                    photoNotice = "没能读完这张照片。可以重拍或从相册选一张。";
                    android.util.Log.w("Slovo","Photo recognition failed",e);
                    if (screen.equals("search")) show("search");
                  }
                });
          } finally {
            if (req == CAMERA) {
              CameraFile.file(this).delete();
              revokeUriPermission(
                  uri,
                  Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            }
          }
        });
  }

  @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
    super.onConfigurationChanged(configuration);
    if(data==null)return;
    int position=scroll==null?0:scroll.getScrollY();
    if(screen.equals(StudyText.PAGE))texts.remember();
    if(screen.equals("role_chat"))roleChat.leave();
    if(searchBox!=null && screen.equals("search"))query=searchBox.getText().toString();
    onContentAction();
    show(screen);
    ScrollView destination=scroll;
    destination.post(()->destination.scrollTo(0,position));
  }

  private final Runnable modelDownloads=new Runnable(){
    @Override public void run(){
      if(CourseModels.reconcile(WordActivity.this))ui.postDelayed(this,2500);
    }
  };
  void watchModelDownload(){ui.removeCallbacks(modelDownloads);ui.post(modelDownloads);}
  @Override protected void onStart(){
    super.onStart();feedback.start();watchModelDownload();
  }
  @Override
  protected void onStop() {
    referencePanel.cancel();
    ui.removeCallbacks(modelDownloads);
    feedback.stop();
    onContentAction();
    super.onStop();
    if (voice != null) voice.stop();
  }

  @Override
  public void onTrimMemory(int level){
    super.onTrimMemory(level);
    if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW){
      ExampleModel.trim();
      ExampleAcceleration.stop();
    }
  }

  @Override
  protected void onDestroy() {
    referencePanel.close();
    ExampleAcceleration.stop();
    desk.close();
    updates.close();
    roleChat.close();
    ai.close();
    assistant.close();
    LocalLanguageModel.stop();
    photoTranslator.close();

    if (voice != null) voice.close();
    io.execute(
        () -> {
          topics.close();
          details.close();
          if (lex != null) lex.close();
          if (data != null) data.close();
        });
    io.shutdown();
    super.onDestroy();
  }
}

