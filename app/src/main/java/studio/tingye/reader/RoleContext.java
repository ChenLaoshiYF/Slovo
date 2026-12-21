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
    if(role.equals("TUTOR")){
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

  static String russianFirst(String raw){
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
