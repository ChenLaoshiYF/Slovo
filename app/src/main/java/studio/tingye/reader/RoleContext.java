package studio.tingye.reader;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Builds each prompt exclusively from the active practice room. */
final class RoleContext {
  static String instruction(String role,List<String> turns){
    String persona;
    switch(role){
      case "EXAM":persona="Вы экзаменатор ТРКИ. Дайте одно задание уровня A2–B1. После ответа исправьте только одну ошибку и дайте пример.";break;
      case "HOTEL":persona="Вы администратор гостиницы. Уточните дату, число гостей и тип номера. Не придумывайте подтверждений.";break;
      case "GUIDE":persona="Вы гид по Петербургу. Учите спрашивать дорогу и объясняйте падежи в коротких примерах.";break;
      case "EDITOR":persona="Вы редактор. Сначала покажите исправленную русскую фразу. Сохраните имена, числа и смысл, объясните одну правку по-китайски.";break;
      case "CAFE":persona="Вы бариста. Примите заказ и уточните предпочтения.";break;
      case "STATION":persona="Вы кассир на вокзале. Помогите выбрать маршрут, дату и билет.";break;
      case "STUDENT":persona="Ты российский однокурсник. Поговори с собеседником о его интересах.";break;
      default:persona="Вы преподаватель русского языка. Объясните вопрос ученика на простом примере.";
    }
    StringBuilder prompt=new StringBuilder(persona)
        .append(" Ответь на последнее сообщение по-русски, даже если оно на китайском. ")
        .append("Продолжи тему, а затем задай один короткий вопрос. Не начинай диалог заново. ");
    // Older learner utterances supply details that fall outside the raw three-pair window.
    LinkedHashSet<String> older=new LinkedHashSet<>();
    for(int i=turns.size()-8;i>=0 && older.size()<3;i-=2){
      String line=turns.get(i).trim();
      if(!line.isEmpty())older.add(line.substring(0,line.offsetByCodePoints(0,Math.min(60,line.codePointCount(0,line.length())))));
    }
    if(!older.isEmpty()){
      List<String> chronological=new ArrayList<>(older);
      java.util.Collections.reverse(chronological);
      prompt.append("\n这个角色较早收到的用户原话：").append(String.join(" / ",chronological));
    }
    return prompt.append(" /no_think").toString();
  }

  // Narrow, whole-utterance matches. Keep contrast questions and longer requests for the model.
  static String dialogue(String role,List<String> turns,String input){
    String s=input.toLowerCase(Locale.ROOT).replaceAll("[\\s？！。！?!.，,：:́]","");
    String last=turns.isEmpty()?"":turns.get(turns.size()-1);
    // Full-turn patterns only. Preserve negation, named destinations and follow-up context.
    if(s.matches("(?:我)?(?:不知道|想知道|想学|还不会|不会|不太会)?(?:用)?(?:俄文|俄语)?(?:怎样|怎么|如何)?(?:用)?(?:俄语|俄文)?(?:做个?|作个?)?(?:自我介绍|介绍(?:一下)?自己)(?:呢|啊|呀)?")){
      switch(role){
        case "STATION":return "Здравствуйте! Меня зовут Анна. Я заказывала билет на поезд.\n在车站取预订的车票时，可以报名字。男生把 заказывала 换成 заказывал。\nКуда вы едете?";
        case "CAFE":return "Здравствуйте! Меня зовут Анна. У меня заказ с собой.\n取外带餐时可以报名字。现场点单直接说 Мне, пожалуйста, … 就行。\nЧто вы заказывали?";
        case "HOTEL":return "Здравствуйте! Меня зовут Анна. У меня бронь на две ночи.\n入住时，先报名字，再说订了几晚。把 Анна 换成自己的名字。\nНа чьё имя бронь?";
        case "EXAM":return "Меня зовут Анна. Я из Китая. Сейчас я учусь в университете.\n口试时先说姓名、来自哪里和现在做什么。换成自己的信息试试。\nА что вы изучаете?";
        case "GUIDE":return "Здравствуйте! Я Анна, я из Китая. Я здесь впервые.\n初次见到向导，可以介绍自己，再说这是第一次来。\nЧто вы хотите посмотреть?";
        case "STUDENT":return "Привет! Я Анна. Я учусь на первом курсе.\n同学之间可以直接说名字和年级。换成自己的信息试试。\nА на каком курсе ты учишься?";
        case "EDITOR":return "Меня зовут Анна, я из Китая. Сейчас я изучаю русский язык.\n写自我介绍时，用 изучаю 接第四格，说明自己在学什么。试着写两句。";
        default:return "Меня зовут Анна. Я из Китая. Я учу русский язык.\n我叫安娜，来自中国，正在学俄语。试着换成自己的信息。\nА как вас зовут?";
      }
    }
    if(!last.isEmpty()&&s.matches("менязовут[а-яё-]{2,28}(?:яиз(?:китая|россии))?")){
      if(role.equals("TUTOR")&&last.contains("как вас зовут"))
        return s.contains("яиз")?"Очень приятно! А где вы сейчас живёте?\n认识你很高兴！你现在住在哪儿？可以用 Я живу в … 回答。"
            :"Очень приятно! А откуда вы?\n认识你很高兴！你来自哪里？可以说 Я из Китая。";
      if(role.equals("HOTEL")&&last.contains("имя"))
        return "Спасибо! Покажите, пожалуйста, паспорт.\n前台请你出示护照。你可以说 Вот мой паспорт。";
    }
    if(role.equals("TUTOR")&&last.contains("А откуда вы")&&s.matches("яиз(?:китая|россии)|(?:我)?来自中国|中国"))
      return "А в каком городе вы живёте?\n接着可以说自己住在哪座城市，比如 Я живу в Пекине。";
    if(role.equals("STUDENT")&&s.matches("我(?:在|是)?(?:学|学习|读)?电子(?:科学(?:与技术)?|学|工程)?(?:专业)?(?:我)?(?:还|现在)?(?:不太会|不会|不太懂)(?:说)?俄语"))
      return "Я изучаю электронику и пока плохо говорю по-русски.\n我学电子学，俄语还说得不太好。пока 表示「目前还」。\nДавай поговорим о твоей учёбе?";
    if(role.equals("CAFE")&&s.matches("(?:我)?(?:想要|想喝|要|来|请给我)?(?:一杯)?(?:不加糖|无糖)的?(?:红茶|绿茶|茶)")){
      String tea=s.endsWith("绿茶")?"зелёного чая":s.endsWith("红茶")?"чёрного чая":"чая";
      return "Мне, пожалуйста, чашку "+tea+" без сахара.\n点茶时用 чашку чая，без сахара 表示不加糖。\nЗдесь или с собой?";
    }
    if(role.equals("TUTOR")){
      if((last.contains("погода")||last.contains("погоду"))&&s.matches("(?:那|ну)?(?:明天|завтра)(?:呢|的呢)?"))
        return "Какая погода будет завтра?\n明天天气怎么样？问将来要加 будет。\nКак думаешь, завтра будет дождь?";
      if(s.matches("(?:先别教俄语了)?(?:我们|陪我|我想)?(?:聊聊|讨论|说说|聊一下)?(?:今天的?)?天气(?:怎么说|怎么样)?"))
        return "Какая сегодня погода?\n今天天气怎么样？可以用 Сегодня тепло 或 Сегодня холодно 回答。\nА как у тебя на улице?";
      if(s.matches("(?:ястуденти)?я(?:учиться|учусь)русскийязык"))
        return (s.startsWith("ястудент")?"Я студент, и я учу русский язык.":"Я учу русский язык.")+"\n学习具体内容用 учу 加第四格。换成 учусь，后面接第三格 русскому языку。\nГде ты учишься?";

      if(last.contains("Утром") && last.contains("Доброе утро") && s.matches("晚上呢|那晚上呢|晚上|вечером|авечером"))
        return "Добрый вечер!\n晚上见面说这句。睡前道晚安用 Спокойной ночи!";
      if(last.contains("Здравствуйте") && last.contains("Привет")){
        if(s.matches("老师|对老师呢|和老师呢|老师呢|见到老师|здравствуйте"))
          return "Здравствуйте, Анна Ивановна!\n对老师用正式问候，后面可加名字和父称。";
        if(s.matches("朋友|对朋友呢|朋友呢|同学|привет"))
          return "Привет, Лена! Как дела?\n和熟人打招呼，再问一句「最近怎么样？」";
        if(s.matches("早上呢|那早上呢|早上|утром|аутром"))
          return "Утром говорят «Доброе утро!»\n早上好。白天还可以说 Добрый день!";
      }
      if(s.matches("(?:请|请你)?(?:教我|我想学|请问)?(?:如何|怎么|怎样)?(?:用)?(?:俄语|俄文)?(?:怎么|怎样|如何)?(?:说你好|问好|打招呼|问候|道声好)(?:呢|呀|啊)?|你好(?:用)?(?:俄语|俄文)(?:怎么说|如何说)|какпоздороваться(?:порусски|по-русски)?|你好|您好|привет|здравствуйте"))
        return "Здравствуйте!  /  Привет!\n对老师或陌生人说前一句，朋友之间用后一句。\nА как вы поздороваетесь с учителем?";
      if(s.matches("(?:教我|请问)?(?:怎么|如何|怎样)?(?:用)?(?:俄语|俄文)?(?:怎么|如何|怎样)?(?:说再见|道别)|再见(?:用)?俄语怎么说"))
        return "До свидания!  /  Пока!\n前一句正式，后一句适合和朋友告别。\nДо завтра! — 明天见！";
      if(s.matches("(?:请问|教我)?(?:如何|怎样|怎么)?(?:用)?(?:俄语|俄文)?(?:怎么|如何|怎样)?(?:说谢谢|道谢|表示感谢)|谢谢(?:用)?俄语怎么说"))
        return "Спасибо за помощь!\n谢谢你的帮助。回答别人道谢时，可以说 Пожалуйста!";
      if(s.matches("(?:怎么|如何|怎样)?(?:用)?(?:俄文|俄语)?(?:怎么|如何|怎样)?(?:做)?自我介绍|介绍一下自己"))
        return "Меня зовут Анна. Я из Китая. Я учу русский язык.\n我叫安娜，来自中国，正在学俄语。试着换成自己的名字。\nА как вас зовут?";
    }
    if(role.equals("HOTEL") && s.matches("有|有的|我有预订|我预订了|我订了|да|даесть|дауменяестьбронь"))
      return "На чьё имя бронь?\n请问预订人叫什么名字？可以答 На имя …";
    if(role.equals("EDITOR") && s.equals("яживувмосква"))
      return "Я живу в Москве.\n回答「住在哪里」时，в 后接第六格，Москва 变成 Москве。";
    if(role.equals("EXAM") && s.equals("яучусьрусскийязык"))
      return "Я учу русский язык. Или: Я учусь русскому языку.\nучить 接第四格，учиться 接第三格。\nКак часто вы занимаетесь?";
    return "";
  }

  static String lesson(String role,List<String> turns,String message){
    String text=message.trim().toLowerCase(Locale.ROOT);
    // A short answer such as “明天” only has meaning in the context of the preceding question.
    if(role.equals("TUTOR") && text.matches("(?:讲讲|解释一下|什么是|教我|我(?:总是|老是|经常|还是)?(?:弄混|搞不懂|分不清|不会用|不理解))?(?:俄语的?)?(?:过去时|прошедшее время)(?:怎么用|的用法)?[？?。!！]?"))
      return "В прошедшем времени важно, кто выполнял действие: он читал, она читала, они читали. Попробуй закончить: «Вчера Анна … книгу».\n俄语过去时单数看性，复数统一用 -ли。";
    if(!turns.isEmpty()){
      String previous=turns.get(turns.size()-1);
      if(role.equals("TUTOR")&&previous.contains("Вчера Анна")&&text.matches("(?:вчера анна )?читал[аи]?(?: книгу)?[.!。！]?"))
        return text.contains("читала")?"Верно! Вчера Анна читала книгу. А если Анна и Маша?":"Вчера Анна читала книгу.\n安娜是女性，过去时单数用 читала。";
      if(role.equals("STATION") && previous.contains("дату") && text.matches("(明天|明天的|завтра)[。.!！]?")){
        if(previous.contains("Москвы"))return "Хорошо, билет до Москвы на завтра. В одну сторону или туда и обратно?";
        return "Хорошо, на завтра. В одну сторону или туда и обратно?";
      }
      if(role.equals("STATION") && previous.contains("обратно") && text.matches("(单程|往返|往返票|单程票)[。！!]?"))
        return text.startsWith("单程")?"В одну сторону. Сколько билетов вам нужно?":"Туда и обратно. На какую дату нужен обратный билет?";
      if(role.equals("CAFE") && (previous.contains("собой") || previous.contains("здесь"))){
        if(text.matches("(带走|打包|带走吧|打包带走)[。！!]?"))return "С собой, хорошо. Что-нибудь ещё?";
        if(text.matches("(在这喝|在店里喝|在这里喝|堂食)[。！!]?"))return "Хорошо, здесь. Хотите что-нибудь к напитку?";
      }
      return "";
    }
    if(text.contains("天气") || text.contains("喜欢") || text.contains("不加糖") && text.contains("茶"))return "";
    if(role.equals("EXAM") || role.equals("HOTEL") || role.equals("EDITOR") || role.equals("GUIDE"))return "";
    return TutorGuide.answer(role,message);
  }

  /** Ground short statements of interest in an attested nominative, including pluralia tantum.
      No substring fallback: a compound request, verbal complement or comparison goes to the tutor. */
  static String interest(RuIndex idx,String role,List<String> turns,String input){
    if(!role.equals("STUDENT")&&!role.equals("TUTOR"))return "";
    String q=input.trim().replaceFirst("[。！!？?]$","");
    String last=turns.isEmpty()?"":turns.get(turns.size()-1);
    boolean follow=last.matches("(?s)^Мне (?:не )?нрав(?:ится|ятся) .*");
    java.util.regex.Matcher m=java.util.regex.Pattern.compile("^我(不|很|特别|也|也不|非常)?喜欢([\\p{IsHan}]{1,10})$").matcher(q);
    String noun;boolean negative;
    if(m.matches()){
      noun=m.group(2);negative=m.group(1)!=null&&m.group(1).contains("不");
    }else if(follow&&q.matches("那?[\\p{IsHan}]{1,10}呢")){
      noun=q.substring(q.startsWith("那")?1:0,q.length()-1);negative=last.startsWith("Мне не ");
    }else return "";
    org.json.JSONArray keys=idx.rows("Z"+noun);
    for(int i=0;i<Math.min(5,keys.length());i++){
      String k=keys.optString(i);
      org.json.JSONArray d=idx.rows("D"+k);
      if(!d.optString(2).contains("名词")||!d.optString(1).equals(noun)||!k.matches("[а-яё-]+"))continue;
      for(RuIndex.Reading form:idx.forms(k)){
        if(!form.word.k.equals(k))continue;
        boolean one=form.label.contains("单数 · 主格");
        if(!one&&!form.label.contains("复数 · 主格"))continue;
        String verb=one?"нравится":"нравятся";
        String subject=d.optString(0).toLowerCase(Locale.ROOT);
        if(!Lexicon.key(subject).equals(k))continue;
        return "Мне "+(negative?"не ":"")+verb+" "+subject+".\n我"+(negative?"不":"")+"喜欢"+noun+"。这里 "+subject+" 是"+(one?"单":"复")+"数主语，所以用 "+verb+"。мне 是 я 的第三格。\n"+
            (negative?"А что тебе нравится?":"Почему тебе это нравится?");
      }
    }
    return "";
  }

  static String russianFirst(String raw){
    raw=LocalLanguageModel.cleanResult(raw);
    if(raw.contains("Возможный перевод реплики") || raw.contains("Подсказка для понимания")
        || raw.contains("/no_think") || raw.contains("<think>"))return "";
    List<String> russian=new ArrayList<>();
    String explanation="";
    for(String line:raw.trim().replace("**","").split("[\\r\n]+")){
      String clean=line.trim();
      long ru=clean.codePoints().filter(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.CYRILLIC).count();
      long han=clean.codePoints().filter(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN).count();
      if(ru>=3 && ru>han*2 && (han==0 || clean.matches("^[А-Яа-яЁё«„\\\"].*")))russian.add(clean);
      else if(han>0 && explanation.isEmpty() && clean.length()<=80)explanation=clean;
    }
    if(russian.isEmpty())return "";
    String answer=String.join("\n",russian);
    return explanation.isEmpty()?answer:answer+"\n"+explanation;
  }
}
