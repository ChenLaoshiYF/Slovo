package studio.tingye.reader;

import java.util.Locale;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repair direct numeral + inanimate noun pairs commonly encountered in beginner exercises. */
final class TranslationAgreement {
  private static final String[][] NOUNS={
      {"два","билета","билет","билеты"}, {"две","книги","книга","книги"},
      {"два","словаря","словарь","словари"}, {"два","места","место","места"},
      {"две","комнаты","комната","комнаты"}, {"два","рубля","рубль","рубли"},
      {"два","часа","час","часы"}, {"две","минуты","минута","минуты"}
  };
  private static final Pattern PAIR=Pattern.compile("(?iu)(?<![а-яё])(два|две|три|четыре)( +)([а-яё]+)(?![а-яё])");
  private static final Pattern TRAVEL=Pattern.compile("(我|我们)(想|不想|打算|计划)(明天|今天|下周)?去(莫斯科|圣彼得堡|俄罗斯|北京|上海)[。.!！]?");
  private static final Pattern CHINESE_DAY = Pattern.compile("(?:星期|礼拜|周)([一二三四五六日天])");
  private static final String[] RUSSIAN_DAYS = {
      "понедельник(?:а|у|ом|е|и|ам|ам[и])?", "вторник(?:а|у|ом|е|и|ам|ами)?",
      "среду|по\\s+средам|среда(?=\\s*[,!.?]|$)", "четверг(?:а|у|ом|е|и|ам|ами)?",
      "пятниц(?:а|ы|у|ей|е|ам|ами)", "суббот(?:а|ы|у|ой|е|ам|ами)",
      "воскресень(?:е|я|ю|ем|ям|ями)"
  };
  private static final Pattern[] RUSSIAN_DAY_PATTERNS = new Pattern[RUSSIAN_DAYS.length];
  private static final String[] DAY_NAMES = {
      "понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье"
  };
  static {
    for (int i = 0; i < RUSSIAN_DAYS.length; i++)
      RUSSIAN_DAY_PATTERNS[i] = Pattern.compile("\\b(?:" + RUSSIAN_DAYS[i] + ")\\b",
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  }

  static int weekdays(String text, boolean russian) {
    int days = 0;
    if (russian) {
      String plain = text.replace("\u0301", "");
      for (int i = 0; i < RUSSIAN_DAY_PATTERNS.length; i++)
        if (RUSSIAN_DAY_PATTERNS[i].matcher(plain).find()) days |= 1 << i;
    } else {
      Matcher matching = CHINESE_DAY.matcher(text);
      while (matching.find()) days |= 1 << Math.min(6, "一二三四五六日天".indexOf(matching.group(1)));
    }
    return days;
  }

  static String weekdayInstruction(int days, boolean toRussian) {
    StringJoiner terms = new StringJoiner("、");
    for (int i = 0; i < DAY_NAMES.length; i++) {
      if ((days & (1 << i)) != 0)
        terms.add(toRussian ? DAY_NAMES[i] : "星期" + "一二三四五六日".charAt(i));
    }
    return " 译文须保留原句中的星期：" + terms + "。按原句时态和语法写，不增添日期。";
  }
  static String travel(String text){
    Matcher m=TRAVEL.matcher(text.trim());
    if(!m.matches())return null;
    boolean plural=m.group(1).equals("我们");
    String verb=m.group(2).contains("想")?(plural?"хотим":"хочу"):(plural?"планируем":"планирую");
    String city;
    switch(m.group(4)){
      case "莫斯科":city="Москву";break;
      case "圣彼得堡":city="Санкт-Петербург";break;
      case "俄罗斯":city="Россию";break;
      case "北京":city="Пекин";break;
      default:city="Шанхай";
    }
    String day=m.group(3);
    return (plural?"Мы ":"Я ")+(m.group(2).equals("不想")?"не ":"")+verb+" поехать в "+city+
        (day==null?"":day.equals("今天")?" сегодня":day.equals("明天")?" завтра":" на следующей неделе")+".";
  }

  static String correct(String text) {
    Matcher m=PAIR.matcher(text);
    StringBuffer out=new StringBuffer();
    while(m.find()){
      String noun=m.group(3).toLowerCase(Locale.ROOT);
      for(String[] row:NOUNS){
        if(!(noun.equals(row[1]) || noun.equals(row[2]) || noun.equals(row[3])))continue;
        String n=m.group(1).toLowerCase(Locale.ROOT);
        if(n.equals("два") || n.equals("две"))n=row[0];
        if(Character.isUpperCase(m.group(1).charAt(0)))n=Character.toUpperCase(n.charAt(0))+n.substring(1);
        m.appendReplacement(out,Matcher.quoteReplacement(n+m.group(2)+row[1]));
        break;
      }
    }
    return m.appendTail(out).toString();
  }
}
