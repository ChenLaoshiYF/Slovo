package studio.tingye.reader;

import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Short, independent practice conversations powered by the bundled model. */
final class RoleChat {
  private enum Role {
    POLISH("俄文润色","", "Пришлите свой текст.","贴一段俄文，我帮你改顺，再解释一处修改。"),
    EXPAND("俄文扩写","", "О чём вы хотите написать?","给我一句俄文，把它扩成一个短段落。"),
    COMPOSE("中文题目写俄文","", "Что напишем сегодня?","用中文告诉我主题、写给谁，以及想表达什么。"),
    TRANSLATE("中俄互译","", "Что перевести?","发中文或俄文都可以。"),
    CAFE("咖啡店店员","a cafe server who takes orders and answers about drinks and prices",
        "Здравствуйте! Что будете заказывать?","您好！想点些什么？"),
    STATION("车站售票员","a railway ticket clerk who asks about destinations and dates",
        "Добрый день! Куда вы хотите поехать?","您好！您打算去哪里？"),
    STUDENT("俄罗斯同学","a friendly Russian classmate who talks about university and hobbies",
        "Привет! На каком факультете ты учишься?","你好！你在哪个院系学习？"),
    EXAM("口试考官","oral examiner","Расскажите о своём обычном дне.","说说你平常的一天。答完我会指出一处可以改进的地方。"),
    HOTEL("酒店前台","hotel receptionist","Добрый вечер! У вас есть бронь?","晚上好，您预订了吗？"),
    GUIDE("城市向导","city guide","Куда вы хотите пойти?","你想去哪儿？可以试着问路。"),
    EDITOR("写作教练","writing coach","Пришлите предложение, которое хотите исправить.","发一句俄语，我帮你改写并解释。"),
    TUTOR("俄语老师","a Russian tutor who can briefly explain mistakes in Chinese when asked",
        "Привет! Расскажи немного о себе.","你好！简单介绍一下自己吧。");

    final String title,persona,opening,meaning;
    Role(String title,String persona,String opening,String meaning) {
      this.title=title;
      this.persona=persona;
      this.opening=opening;
      this.meaning=meaning;
    }

    String instruction() {
      switch(this) {
        case POLISH:return "润色用户的俄文，保留所有事实和语气。先给修改后的俄文，再用一句中文解释格、体或搭配的修改。 /no_think";
        case EXPAND:return "将用户的俄文自然扩写为三句连贯俄文，保留原文视角和事实。不要翻译题目。 /no_think";
        case COMPOSE:return "按用户的中文要求写俄文成稿。写邮件时注意收件人、称呼、语气和落款。不要杜撰姓名日期。只在关键信息缺失时询问。 /no_think";
        case TRANSLATE:return LocalLanguageModel.TRANSLATION;
        default:break;
      }
      return "你是耐心的俄语老师，通过角色扮演教中国初学者。当前角色是 "+persona+"。"
          +"始终围绕俄语学习，无论用户用什么语言，都帮他用俄语表达意思。"
          +"使用简单的 A1-A2 俄语，必要时用一句中文解释。纠正明显语法错误。"
          +"每次至少给一句完整俄语，最后问一个符合当前场景的俄语问题。不要编造词义，不要夹用英文。 /no_think";

    }

    String practice() {
      switch(this) {
        case EXAM:return "Обычно я встаю в семь утра.";
        case HOTEL:return "Я забронировал номер на две ночи.";
        case GUIDE:return "Как пройти к Эрмитажу?";
        case EDITOR:return "Я живу в Москва.";
        case CAFE:return "Мне, пожалуйста, чай.\n请给我一杯茶。\nЧто вы хотите заказать?";
        case STATION:return "Мне нужен билет до Москвы.\n我需要一张去莫斯科的票。\nКогда вы хотите поехать?";
        case STUDENT:return "Я учусь в университете.\n我在大学读书。\nЧто ты изучаешь?";
        default:return "Я учу русский язык.\n我正在学俄语。\nКак тебя зовут?";
      }
    }
  }

  private static final class Room {
    final List<String> turns=new ArrayList<>();
    String pending="",failure="",draft="",stage="";
  }

  private final WordActivity a;
  private final ExecutorService engine=Executors.newSingleThreadExecutor();
  private final EnumMap<Role,Room> rooms=new EnumMap<>(Role.class);
  private Role role=Role.TUTOR;
  private LinearLayout messages;
  private EditText input;
  private Integer deskInputY;
  private View send;
  private boolean generating;
  private TextView pendingLabel;
  private boolean cloud() { return !BuildConfig.OPPO_OFFLINE && a.getPreferences(0).getBoolean("roleChatCloud",false); }

  RoleChat(WordActivity activity) {
    a=activity;
    for(Role option:Role.values())rooms.put(option,new Room());
  }

  void render() {
    Room room=rooms.get(role);
    LinearLayout actions=a.box(false);
    TextView picker=a.txt(role.title+"  ▾",16,PaperActivity.ink,true);
    picker.setBackground(TideControls.button(a,false,false));a.pad(picker,8,0,8,0);
    picker.setGravity(Gravity.CENTER_VERTICAL);picker.setMinimumHeight(a.dp(a.frosted?48:36));
    if(a.frosted){picker.setGravity(Gravity.CENTER);picker.setTextSize(14);picker.setMinWidth(0);}
    a.touchAction(picker,this::pickRole);
    a.wide(actions,picker);
    a.gap(actions,6);
    if (!BuildConfig.OPPO_OFFLINE) {
      actions.addView(a.action(cloud()?"我的 API":"手机 AI",0,false,this::pickEngine));
      a.gap(actions,6);
    }
    TextView restart=a.txt("重开",13,PaperActivity.muted,false);
    restart.setGravity(Gravity.CENTER);restart.setMinWidth(a.dp(36));restart.setMinHeight(a.dp(a.frosted?48:36));
    restart.setBackground(TideControls.button(a,false,false));a.pad(restart,8,0,8,0);
    a.touchAction(restart,this::reset);actions.addView(restart);
    a.add(a.body,actions,-2);
    if(cloud())a.add(a.body,a.txt("对话会发给你选择的 API 服务。",13,PaperActivity.muted,false),-2);
    a.gap(a.body,8);
    messages=a.box(true);
    a.add(a.body,messages,-2);
    drawMessages();

    input=null;
    send=null;
    LinearLayout dock=a.box(false);
    dock.setGravity(Gravity.CENTER_VERTICAL);
    input=new EditText(a);
    input.setHint("写下想说的话…");
    input.setSingleLine(true);
    input.setContentDescription("对话输入");
    input.setTextSize(16);
    input.setTextColor(PaperActivity.ink);
    input.setHintTextColor(PaperActivity.muted);
    input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(900)});
    input.setImeOptions(EditorInfo.IME_ACTION_SEND|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
    input.setOnEditorActionListener((v,id,event)->{
      if(id!=EditorInfo.IME_ACTION_SEND)return false;
      send();
      return true;
    });
    input.setText(room.draft);
    input.setSelection(input.length());
    input.setMinHeight(a.dp(36));
    input.setBackground(a.surface(PaperActivity.panel,2,PaperActivity.line));
    a.pad(input,8,4,8,4);
    a.wide(dock,input);
    a.gap(dock,8);
    send=a.action("发送",R.drawable.s_arrow,true,this::send);
    dock.addView(send);
    input.addTextChangedListener(new android.text.TextWatcher(){
      public void beforeTextChanged(CharSequence s,int start,int count,int after){}
      public void onTextChanged(CharSequence s,int start,int before,int count){}
      public void afterTextChanged(android.text.Editable s){updateSend();}
    });
    updateSend();
    a.dock(dock);
    if(deskInputY!=null) {
      int from=deskInputY;
      deskInputY=null;
      EditText destination=input;
      destination.setFocusableInTouchMode(true);
      destination.requestFocus();
      destination.post(()->{
        if(!destination.isAttachedToWindow())return;
        Runnable focus=()->{
          if(!destination.isAttachedToWindow()||!a.screen.equals("role_chat"))return;
          destination.requestFocus();
          android.view.inputmethod.InputMethodManager keyboard=
              (android.view.inputmethod.InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
          keyboard.showSoftInput(destination,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        };
        if(a.frosted&&Atelier.motion(a)&&from>0){
          int[] xy=new int[2];destination.getLocationInWindow(xy);
          destination.setTranslationY(from-xy[1]);
          destination.animate().translationY(0).setDuration(325).setInterpolator(new android.view.animation.PathInterpolator(.23f,.85f,.25f,1)).start();
        }
        focus.run();
      });
    }
    if(room.turns.isEmpty()&&room.pending.isEmpty()) {
      if(a.frosted)a.gap(messages,10);
      LinearLayout side=a.frosted?Journal.page(a,messages):messages;
      boolean correction=role==Role.POLISH||role==Role.EDITOR;
      Workbench.band(a,side,correction?"改错练习":"练习示例",correction?"含语法错误":"");
      String example;
      switch(role) {
        case POLISH: example="Я учиться в университете и изучаю русский язык."; break;
        case EXPAND: example="Осенью мы поехали на Байкал."; break;
        case COMPOSE: example="给老师写一封俄文邮件，问他周五下午是否方便见面。"; break;
        case TRANSLATE: example="我订了两张明天去莫斯科的车票。"; break;
        default: example=role.practice().split("\n")[0];
      }
      TextView line=a.txt(example,14,PaperActivity.ink,false);
      a.pad(line,8,8,8,8);a.add(side,line,-2);
      LinearLayout tools=a.box(false);
      a.wide(tools,a.action("放入输入框",0,false,()->{
          if(input.length()==0)input.setText(example);
          else if(input.getText().toString().contains(example)){input.requestFocus();return;}
          else {
              int pos=Math.max(0,input.getSelectionStart());
              input.getText().insert(pos,(pos>0?" ":"")+example+(pos<input.length()?" ":""));
          }
          input.setSelection(input.length());input.requestFocus();
      }));
      if(!correction&&!PhotoText.russianSource(example).isEmpty()){
          a.gap(tools,8);a.wide(tools,a.action("听示范",R.drawable.s_audio,false,()->a.voice.playExtracted(example)));
      }
      a.add(side,tools,-2);
      String[] hints=role.practice().split("\\n");
      if(hints.length>1 && example.equals(hints[0])){
        TextView translation=a.txt(hints[1],13,PaperActivity.muted,false);
        a.pad(translation,8,0,8,8);side.addView(translation,side.indexOfChild(tools),new LinearLayout.LayoutParams(-1,-2));
      }
    }
    if(a.docked() || (room.turns.isEmpty() && room.pending.isEmpty())){
      LinearLayout side=a.docked()?a.secondary():messages;
      if(!a.docked())a.gap(side,12);
      for(int first:new int[]{0,4}){
        if(first>0)a.gap(side,8);
        Workbench.band(a,side,first==0?"写作与翻译":"情景对话",first==0?"各自保留对话":"");
        int cols=side.getResources().getConfiguration().screenWidthDp<300 ||
            side.getResources().getConfiguration().fontScale>1.25f?1:2;
        LinearLayout row=null;
        for(int k=first;k<(first==0?4:Role.values().length);k++){
          final Role next=Role.values()[k];
          if((k-first)%cols==0){
            row=a.box(false);
            if(a.frosted){a.gap(side,7);a.add(side,row,-2);}else{a.add(side,row,36);a.rule(side);}
          }else if(a.frosted)a.gap(row,8);
          else {View line=new View(a);line.setBackgroundColor(PaperActivity.line);row.addView(line,1,-1);}
          TextView item=Workbench.cell(a,next.title,13,next==role?PaperActivity.blue:PaperActivity.ink,next==role);
          item.setTag("chat.role."+next.name());
          a.pad(item,8,0,8,0);a.touchAction(item,()->selectRole(next));
          item.setSelected(next==role);item.setBackground(TideControls.navigation(a,true));
          if(a.frosted){
            item.setSingleLine(false);item.setEllipsize(null);item.setGravity(Gravity.CENTER_VERTICAL);
            item.setCompoundDrawablesWithIntrinsicBounds(Atelier.object(a,50+k,a.getResources().getConfiguration().screenWidthDp<355?31:39),null,null,null);
            item.setCompoundDrawablePadding(a.dp(7));a.pad(item,9,5,6,5);
            item.setMinHeight(a.dp(56));item.setBackground(TideControls.button(a,false,false));a.wide(row,item);
          }else row.addView(item,new LinearLayout.LayoutParams(0,-1,1));
        }
      }
    }
    if(!room.turns.isEmpty() || !room.pending.isEmpty())scrollDown();
  }

  private void pickEngine() {
    new FeedbackDialog(a).setTitle("对话使用哪个模型？")
        .setSingleChoiceItems(new String[]{"手机 AI · 离线","我的 API · 联网"},cloud()?1:0,(d,index)->{
          d.dismiss();
          if(index==1 && !CloudAi.configured(a.getPreferences(0),CloudAi.selected(a.getPreferences(0)))) {
            a.openAiSettings("role_chat");return;
          }
          leave();
          a.getPreferences(0).edit().putBoolean("roleChatCloud",index==1)
              .putBoolean(LocalLanguageModel.ENABLED,true).apply();
          a.show("role_chat");
        }).setNegativeButton("取消",null).show();
  }

  void leave() {
    if(input!=null)rooms.get(role).draft=input.getText().toString();
    pendingLabel=null;messages=null;
    input=null;
    send=null;
  }

  private void pickRole() {
    String[] labels=new String[Role.values().length];
    for(Role option:Role.values())labels[option.ordinal()]=option.title;
    new FeedbackDialog(a).setTitle("想练什么？")
        .setSingleChoiceItems(labels,role.ordinal(),(dialog,index)->{
          dialog.dismiss();
          selectRole(Role.values()[index]);
        }).setNegativeButton("取消",null).show();
  }

  private void selectRole(Role next) {
    if(role==next)return;
    leave();
    role=next;
    a.show("role_chat");
  }

  private void reset() {
    Room room=rooms.get(role);
    if(!room.pending.isEmpty()) {
      a.tip("等这一句回完再重开");
      return;
    }
    if(room.turns.isEmpty() && room.failure.isEmpty())return;
    new FeedbackDialog(a).setTitle("重开这段对话？")
        .setNegativeButton("取消",null)
        .setPositiveButton("重开",(dialog,which)->{
          leave();
          room.turns.clear();
          room.failure="";
          a.show("role_chat");
        }).show();
  }

  String status(){
    Room r=rooms.get(role);
    return role.title+" · "+(r.pending.isEmpty()?r.turns.size()/2+" 轮":"回复中");
  }

  private void drawMessages() {
    if(messages==null)return;
    messages.removeAllViews();pendingLabel=null;
    Workbench.refresh(a);
    Room room=rooms.get(role);
    bubble(role.opening,false,role.meaning);
    for(int i=0;i<room.turns.size();i++)bubble(room.turns.get(i),i%2==0,"");
    if(!room.pending.isEmpty()) {
      bubble(room.pending,true,"");
      pendingLabel=a.txt(room.stage,13,PaperActivity.blue,false);
      a.pad(pendingLabel,8,4,8,4);a.add(messages,pendingLabel,-2);
    }
    if(!room.failure.isEmpty())a.add(messages,a.txt(room.failure,14,PaperActivity.muted,false),-2);
  }

  private void bubble(String text,boolean mine,String meaning) {
    LinearLayout bubble=a.box(true);
    if(a.frosted){
      bubble.setBackground(Atelier.paper(a,mine?0xf3ccebdd:0xe8fffdf8,0xcfffffff,24));
      a.pad(bubble,8,6,6,6);
    }else Workbench.band(a,bubble,mine?"我":role.title,"");
    LinearLayout line=a.box(false);
    line.setGravity(Gravity.CENTER_VERTICAL);
    TextView words=a.txt(text,14,PaperActivity.ink,false);
    words.setLineSpacing(a.dp(4),1f);
    if(!mine){
      android.text.SpannableString lines=new android.text.SpannableString(words.getText());
      int start=0;
      for(String part:text.split("\\n",-1)){
        if(start>0 && part.matches(".*[一-鿿].*")){
          lines.setSpan(new android.text.style.ForegroundColorSpan(PaperActivity.muted),start,start+part.length(),33);
          lines.setSpan(new android.text.style.RelativeSizeSpan(13f/14f),start,start+part.length(),33);
        }
        start+=part.length()+1;
      }
      words.setText(lines);
    }
    a.selectableWords(words,"role_chat");
    a.wide(line,words);a.gap(line,8);
    if(!mine && !PhotoText.russianSource(text).isEmpty()) {
      line.addView(a.iconButton(R.drawable.s_audio,"听这句",()->{
        a.voice.playExtracted(PhotoText.russianSource(text));
      }),a.dp(36),a.dp(36));
    }
    a.pad(line,8,4,4,4);line.setMinimumHeight(a.dp(40));a.add(bubble,line,-2);
    if(!meaning.isEmpty()){
      TextView translation=a.txt(meaning,13,PaperActivity.muted,false);a.pad(translation,8,0,8,8);
      a.add(bubble,translation,-2);
    }
    if(a.frosted){
      LinearLayout conversation=a.box(false);conversation.setGravity(Gravity.TOP);
      if(!mine){
        int d=a.dp(a.docked()?66:51);conversation.addView(Atelier.image(a,50+role.ordinal()),d,d);a.gap(conversation,8);
      }else a.gap(conversation,47);
      a.wide(conversation,bubble);a.add(messages,conversation,-2);
    }else{a.add(messages,bubble,-2);a.rule(messages);}
    a.gap(messages,8);
  }

  private void send() {
    if(generating || input==null)return;
    String message=input.getText().toString().trim();
    if(message.isEmpty())return;
    if(!cloud() && !LocalLanguageModel.enabled(a.getPreferences(0))) {
      rooms.get(role).draft=message;
      new FeedbackDialog(a).setTitle("开启手机 AI？").setMessage("模型会在手机上运行，断网也能用。")
          .setNegativeButton("取消",null).setPositiveButton("开启并发送",(d,i)->{
            a.getPreferences(0).edit().putBoolean(LocalLanguageModel.ENABLED,true).apply();send();
          }).show();
      return;
    }
    if(cloud() && a.feedback.offline()){
      a.tip("当前离线。切换到手机 AI 后可继续对话。");return;
    }
    Role chosen=role;
    boolean useCloud=cloud();
    CloudAi.Provider provider=CloudAi.selected(a.getPreferences(0));
    Room room=rooms.get(chosen);
    List<String> history=new ArrayList<>(room.turns);
    room.pending=message;room.stage="整理本轮对话…";
    room.failure="";
    room.draft="";
    input.setText("");
    generating=true;
    updateSend();
    drawMessages();
    scrollDown();
    engine.execute(()->{
      String result="";
      String failure="";
      try {
        result=reply(chosen,useCloud,provider,history,message);
      } catch(Exception error) {
        android.util.Log.w("Slovo","Role chat failed",error);
        failure="这句没有生成，输入已保留。可以重试或切换模型。";
      }
      String reply=result,problem=failure;
      a.ui.post(()->{
        if(a.isDestroyed())return;
        finish(chosen,message,reply,problem);
      });
    });
  }

  private void progress(Role chosen,String stage){
    a.ui.post(()->{
      Room room=rooms.get(chosen);
      if(a.isDestroyed() || room.pending.isEmpty())return;
      room.stage=stage;
      if(chosen==role && pendingLabel!=null)pendingLabel.setText(stage);
    });
  }

  private String reply(Role chosen,boolean useCloud,CloudAi.Provider provider,List<String> history,String message) throws Exception {
    String prompt=chosen.instruction();
    if(!useCloud&&(chosen==Role.TUTOR||chosen==Role.EDITOR||chosen==Role.POLISH||chosen==Role.EXAM)){
      String lesson=a.translations.reviewedCorrection(message);
      if(!lesson.isEmpty())return lesson;
    }
    if(chosen.persona.isEmpty()){
      progress(chosen,chosen==Role.TRANSLATE?"翻译原句…":"准备俄文稿…");
      if(!useCloud && chosen==Role.TRANSLATE)return a.translations.translate(message);
      String text=useCloud?CloudAi.chat(a.getPreferences(0),provider,prompt,history,message).text
          :WritingPractice.answer(a.getApplicationContext(),chosen.name(),prompt,history,message);
      if(text.trim().isEmpty())throw new IOException("没有可用回复");
      return text.trim();
    }
    if(!useCloud){
      String guided=RoleContext.dialogue(chosen.name(),history,message);
      if(!guided.isEmpty())return guided;
        String preference=RoleContext.interest(a.lex.reference,chosen.name(),history,message);
        if(!preference.isEmpty())return preference;
    }
    if(chosen==Role.TUTOR){
      progress(chosen,"核对词典和词形…");
      String citation=a.dictionaryAnswer(message);
      if(!citation.isEmpty())return citation;
    }
    String context=RoleContext.instruction(chosen.name(),history);
    String reviewed=useCloud?"":RoleContext.lesson(chosen.name(),history,message);
    if(!reviewed.isEmpty())return RoleContext.russianFirst(reviewed);
    if(!useCloud){
      context+=a.dictionaryContext(message);
      if(chosen==Role.TUTOR&&RecallLens.allowed(a))context+=a.data.portrait().tutorHint();
      if(message.matches("(?s).*\\p{IsHan}.*") && !message.matches("(?s).*[А-Яа-яЁё].*")){
        try {
          progress(chosen,"翻译这句话…");
          String translation=a.translations.translate(message);
          if(translation.matches("(?s).*[А-Яа-яЁё]{2,}.*"))
            context+="\nПодсказка для понимания, возможны ошибки. Не цитируйте подсказку. «"
                +translation.substring(0,Math.min(240,translation.length()))+"» /no_think";
        } catch(IOException error) {
          android.util.Log.w("Slovo","Using original learner input",error);
        }
      }
    }
    List<String> recent=history.subList(Math.max(0,history.size()-6),history.size());
    progress(chosen,useCloud?"等待所选服务回复…":"手机正在生成回复…");
    String text=generate(useCloud,provider,context,recent,message);
    progress(chosen,"检查回复语言…");
    String reply=RoleContext.russianFirst(text);
    if(!reply.isEmpty() && !reply.contains(chosen.opening))return reply;
    text=generate(useCloud,provider,context+" Ответь собеседнику только по-русски.",recent,message);
    reply=RoleContext.russianFirst(text);
    return reply.isEmpty()?"Я не совсем понимаю. Можете сказать это иначе?":reply;
  }

  private String generate(boolean cloud,CloudAi.Provider provider,String prompt,List<String> history,String message) throws Exception {
    return cloud?CloudAi.chat(a.getPreferences(0),provider,prompt,history,message).text
        :LocalLanguageModel.chat(a.getApplicationContext(),prompt,history,message);
  }

  private void finish(Role chosen,String message,String reply,String problem) {
    Room room=rooms.get(chosen);
    room.pending="";
    room.failure=problem;
    if(problem.isEmpty()) {
      a.learnFromChat(chosen.name(),message,reply);
      room.turns.add(message);
      room.turns.add(reply);
      if(room.turns.size()>48)room.turns.subList(0,2).clear();
    } else {
      room.draft=message;
      if(chosen==role && input!=null && input.length()==0)input.setText(message);
    }
    generating=false;
    updateSend();
    if(chosen==role && messages!=null) {
      drawMessages();
      scrollDown();
    }
  }

  private void updateSend() {
    if(send==null)return;
    boolean ok=!generating && input!=null && !input.getText().toString().trim().isEmpty();
    send.setEnabled(ok);
    send.setAlpha(ok?1f:.56f);
  }

  private void scrollDown() {
    if(messages==null)return;
    android.widget.ScrollView scroll=a.scroll;
    scroll.post(()->{ if(scroll==a.scroll && messages!=null)scroll.scrollTo(0,scroll.getChildAt(0).getHeight()); });
  }

  void openFromDesk(EditText source) {
    int[] origin = new int[2];
    source.getLocationInWindow(origin);
    String question=source.getText().toString().trim();
    leave();
    role=Role.TUTOR;
    rooms.get(role).draft=question;
    deskInputY=source.isLaidOut()?origin[1]:0;
    a.show("role_chat");
  }

  void fromWord(String word) {
    leave();role=Role.TUTOR;
    rooms.get(role).draft="请教我 "+word+" 的意思和用法，并给一句简单俄语例句。";
    a.show("role_chat");
  }

  void save(android.os.Bundle state) {
    if(input!=null)rooms.get(role).draft=input.getText().toString();
    state.putString("chatRole",role.name());
    for(Role option:Role.values()) {
      Room room=rooms.get(option);
      state.putStringArrayList("chat_"+option.name(),new ArrayList<>(room.turns));
      state.putString("chatDraft_"+option.name(),room.pending.isEmpty()?room.draft:room.pending);
    }
  }

  void restore(android.os.Bundle state) {
    try { role=Role.valueOf(state.getString("chatRole",Role.TUTOR.name())); }
    catch(IllegalArgumentException ignored) { role=Role.TUTOR; }
    for(Role option:Role.values()) {
      Room room=rooms.get(option);
      ArrayList<String> history=state.getStringArrayList("chat_"+option.name());
      if(history!=null && history.size()%2==0)room.turns.addAll(history);
      room.draft=state.getString("chatDraft_"+option.name(),"");
    }
  }

  void close() {
    engine.shutdownNow();
  }
}
