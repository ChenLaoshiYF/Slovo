package studio.tingye.reader;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The weekday is part of the meaning. Do not guess today's date or alter free text. */
final class CalendarPhrases {
    private static final String[] DAYS={"позавчера","вчера","сегодня","завтра","послезавтра"};
    private static final String[] WHEN={"前天","昨天","今天","明天","后天"};
    private static final String[] RU={"понедельник","вторник","среда","четверг","пятница","суббота","воскресенье"};
    private static final String ZH="一二三四五六日天";
    private static final Pattern CH=Pattern.compile("(前天|昨天|今天|明天|后天)?(不是|是)?(?:周|星期|礼拜)([一二三四五六日天几])([吗嗎]?)");
    private static final Pattern RS=Pattern.compile("(?:(позавчера|вчера|сегодня|завтра|послезавтра) )?(?:(был|была|было|будет) )?(не )?(понедельник|вторник|среда|четверг|пятница|суббота|воскресенье)");
    private static final Pattern Q=Pattern.compile("какой (позавчера|вчера|сегодня|завтра|послезавтра) (?:был |будет )?день недели");
    private static final Pattern NUMBERS=Pattern.compile("(?<![0-9])[0-9]+(?:[.,][0-9]+)?(?![0-9])");
    private CalendarPhrases(){}
    private static int index(String[] arr,String s){
        for(int i=0;i<arr.length;i++)if(arr[i].equals(s))return i;
        return -1;
    }
    private static String copula(int when,int day){
        if(when>=3)return "будет ";
        if(when<0||when==2)return "";
        return day==6?"было ":day==2||day==4||day==5?"была ":"был ";
    }
    private static String sentence(String text,String mark){
        return Character.toUpperCase(text.charAt(0))+text.substring(1)+mark;
    }
    static String translate(String raw){
        if(raw==null||raw.length()>96)return null;
        String s=raw.toLowerCase(Locale.ROOT).replace("\u0301","").replaceAll("\\s+"," ").trim();
        boolean question=s.endsWith("?")||s.endsWith("？");
        String core=s.replaceFirst("[。.!！?？]+$","").trim();
        Matcher ch=CH.matcher(core.replace(" ",""));
        if(ch.matches()){
            int when=index(WHEN,ch.group(1)),day=Math.min(6,ZH.indexOf(ch.group(3)));
            boolean no="不是".equals(ch.group(2));
            if(when<0&&(no||ch.group(2)!=null))return null;
            String relative=when>=0?DAYS[when]+" ":"";
            if(day<0){
                if(no||!ch.group(4).isEmpty())return null;
                return "Какой "+relative+copula(when,0)+"день недели?";
            }
            String word=RU[day];
            if(when<0&&!question&&ch.group(4).isEmpty())return word;
            return sentence(relative+copula(when,day)+(no?"не ":"")+word,
                    question||!ch.group(4).isEmpty()?"?":".");
        }
        Matcher rs=RS.matcher(core);
        if(rs.matches()){
            int when=index(DAYS,rs.group(1)),day=index(RU,rs.group(4));
            boolean no=rs.group(3)!=null;
            if(when<0&&(no||rs.group(2)!=null))return null;
            if(rs.group(2)!=null&&!rs.group(2).equals(copula(when,day).trim()))return null;
            if(when<0)return "星期"+ZH.charAt(day)+(question?"？":"");
            return WHEN[when]+(no?"不是":"是")+"星期"+ZH.charAt(day)+(question?"吗？":"。");
        }
        Matcher q=Q.matcher(core);
        if(q.matches())return WHEN[index(DAYS,q.group(1))]+"是星期几？";
        return null;
    }
    static java.util.Map<String,Integer> numbers(String text){
        java.util.Map<String,Integer> values=new java.util.TreeMap<>();
        Matcher m=NUMBERS.matcher(text);
        while(m.find()){
            String n=m.group().replace(',','.');
            if(n.indexOf('.')>=0)n=n.replaceFirst("0+$","").replaceFirst("\\.$","");
            values.put(n,values.getOrDefault(n,0)+1);
        }
        return values;
    }
    // A number written out in words is not evidence of a changed numeric value.
    static boolean changedDigits(String source,String result){
        java.util.Map<String,Integer> a=numbers(source),b=numbers(result);
        return !a.isEmpty()&&!b.isEmpty()&&!a.equals(b);
    }
}
