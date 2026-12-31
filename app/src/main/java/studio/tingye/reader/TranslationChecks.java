package studio.tingye.reader;

import java.util.*;
import java.util.regex.Pattern;

/** Conservative checks on a generated sentence. These do not score fluency or assert correctness. */
final class TranslationChecks {
    static final String[] ZH={"前天","昨天","今天","明天","后天","昨晚","今晚","明晚"};
    static final String[] RU={"позавчера","вчера","сегодня","завтра","послезавтра"};
    private static final Pattern STUDY=Pattern.compile(
        "(?:周|礼拜|星期)[一二三四五六日天几]|(前天|昨天|今天|明天|后天|下周|上周|俄语课|考试|航班|图书馆|学生证|火车票|课程表|词典|几节课)"
       +"|(?<![а-яё])(?:позавчера|вчера|сегодня|завтра|послезавтра|заняти[яхейм]|экзамен[а-я]*|студенческ[а-я]* билет[а-я]*|словар[а-я]*|библиотек[а-я]*|расписани[а-я]*|билет[а-я]*|аудитори[а-я]*)(?![а-яё])");
    private static final Pattern HAN=Pattern.compile("[一-鿿]");
    private static final Pattern CYR=Pattern.compile("[а-яё]");
    private static final Pattern REL=Pattern.compile("(?<![а-яё])(?:позавчера|вчера|сегодня|завтра|послезавтра)(?![а-яё])");
    private static final Pattern STRONG_NEG=Pattern.compile("没有|没能|不想|不是|不能|不需要|不打算|并不");
    private static final Pattern RU_NEG=Pattern.compile("(?<![а-яё])(?:не|нет|ни|без|невозможно|нельзя|никто|никогда|отсутствует)(?![а-яё])");
    private static final Pattern WORD_NEG=Pattern.compile("(?<![а-яё])(?:не хочу|не хочет|не хотим|не могут|нет времени|не могу|не надо|не нужно|не будем|не будет|не был[аои]?)(?![а-яё])");
    private static final Pattern CN_NEG=Pattern.compile("未|无|别|莫|不|没|无需|禁止|无法");
    private static final Pattern[] NAMES=new Pattern[CourseGrammar.PLACES.length];
    static{
        for(int i=0;i<NAMES.length;i++){
            String[] p=CourseGrammar.PLACES[i];
            NAMES[i]=Pattern.compile("(?<![а-яё-])("+String.join("|",Arrays.copyOfRange(p,1,p.length)).toLowerCase(Locale.ROOT)+")(?![а-яё-])");
        }
    }
    static String plain(String s){return s.toLowerCase(Locale.ROOT).replace("\u0301","");}
    static int places(String str,boolean russian){
        int mask=0;
        for(int k=0;k<NAMES.length;k++){
            String zh=CourseGrammar.PLACES[k][0];
            if(russian?NAMES[k].matcher(str).find():str.contains(zh))mask|=1<<k;
        }
        // Санкт-Петербург contains Петербург. Keep only the longer Chinese match.
        if((mask&2)!=0)mask&=~4;
        return mask;
    }
    static int dates(String s,boolean russian){
        int mask=0;
        if(russian){
            java.util.regex.Matcher m=REL.matcher(s);
            while(m.find())for(int k=0;k<RU.length;k++)if(m.group().equals(RU[k]))mask|=1<<k;
        }else{
            for(int k=0;k<ZH.length;k++)if(s.contains(ZH[k]))mask|=1<<(k<5?k:k-4);
        }
        return mask;
    }
    static boolean classroom(String input){
        if(input.length()>68)return false;
        String s=plain(input);
        return STUDY.matcher(s).find()||TranslationAgreement.weekdays(s,true)!=0||places(s,!HAN.matcher(s).find())!=0;
    }
    static String check(String input,String output,boolean toRussian){
        String a=plain(input),b=plain(output.trim());
        if(b.isEmpty()||b.equals(a)||b.contains("<|")||b.contains("\ufffd")||
            !(toRussian?CYR:HAN).matcher(b).find())return "没有生成目标语言的译文";
        if(toRussian&&!CYR.matcher(a).find()&&HAN.matcher(b).find())return "译文还夹有未译的中文";
        if(!toRussian&&!HAN.matcher(a).find()&&CYR.matcher(b).find()&&!a.contains("«")&&!a.contains("\""))
            return "译文还夹有未译的俄语";
        if(CalendarPhrases.changedDigits(a,b))return "数字不一致";
        if(TranslationAgreement.weekdays(a,!toRussian)!=TranslationAgreement.weekdays(b,toRussian))return "星期不一致";
        int sa=dates(a,!toRussian),sb=dates(b,toRussian);
        if(sa!=sb && (sa!=0||!a.matches(".*(?:завтрашн|сегодняшн|вчерашн|明日|今日|昨日).*")))return "相对日期不一致";
        int ca=places(a,!toRussian),cb=places(b,toRussian);
        if(ca!=cb&&ca!=0)return "地名未能核对";
        if(toRussian&&STRONG_NEG.matcher(a).find()&&!RU_NEG.matcher(b).find())return "可能漏译了否定词";
        if(!toRussian&&WORD_NEG.matcher(a).find()&&!CN_NEG.matcher(b).find())return "可能漏译了否定词";
        return "";
    }
    static String hints(String input,boolean toRussian){
        String a=plain(input);
        int date=dates(a,!toRussian),where=places(a,!toRussian);
        List<String> list=new ArrayList<>();
        for(int k=0;k<RU.length;k++)if((date&(1<<k))!=0)list.add(ZH[k]+" — "+RU[k]);
        for(int k=0;k<NAMES.length;k++)if((where&(1<<k))!=0)list.add(CourseGrammar.PLACES[k][0]+" — "+CourseGrammar.PLACES[k][4]);
        return list.isEmpty()?"":" 参考词形并按句子变格："+String.join("，",list)+"。";
    }
    private TranslationChecks(){}
}
