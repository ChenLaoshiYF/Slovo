package studio.tingye.reader;

import android.content.Context;
import java.io.IOException;
import java.util.*;
import java.util.regex.*;

/** Suggestions only. An approximate match never becomes a translation or a flashcard answer. */
final class ExampleSearch {
    private static final Pattern CH=Pattern.compile("[一-鿿]+");
    private static final Pattern NEG=Pattern.compile("没|别|无需|无法|不能|不(?!错)|(?:^| )(?:не|нет|нельзя|никогда|ничего)(?: |$)");
    private static final Set<String> STOP=new HashSet<>(Arrays.asList(
        "я","мы","ты","вы","он","она","они","мне","как","это","моя","мой","здесь","есть","меня","надо","хочу","можно",
        "我想","我要","我的","你们","我们","可以","这里","这个","一下","请问","能不","时候","今天","什么","我在","想要"));
    private static final String[][] ANCHORS={
        {"莫斯科","москв"},{"圣彼得堡","彼得堡","петербург"},{"喀山","казан"},{"北京","пекин"},
        {"上海","шанха"},{"机场","аэропорт"},{"站台","火车站","车站","вокзал","станци","остановк"},
        {"图书馆","библиотек"},{"医院","大夫","医生","看病","就医","врач","больниц","доктор"},
        {"药房","药店","аптек"},{"票","билет"},{"银行","банк"},{"换钱","兑换","换汇","обменя","поменять деньги"},
        {"书","阅读","книг","чита"},{"地铁","метро"},{"餐厅","餐馆","饭店","ресторан"},{"火车","поезд ","поезд."},
        {"下雨","雨伞","дожд","зонт"},{"考试","口试","экзамен"},{"学校","校园","大学","университет","школ"},
        {"实验","лаборатор","эксперимент"},{"课表","课程表","расписани"},{"朋友","друг ","друз","подруг"},
        {"喝水","口渴","喝点水","水。","水吗","水 ","воды","воду","вода ","питьев","хочу пить"},{"宿舍","общежити"},{"俄罗斯","росси"},
        {"飞机","航班","самолет","рейс"},{"护照","паспорт"},{"行李","багаж","чемодан"},{"手机","电话","телефон"},
        {"汇率","курс юан","курс рубл"},{"超市","商店","магазин"},{"价格","多少钱","多贵","стоимость","сколько стоит","цен"},
        {"咖啡","кофе"},{"时间","время","времени"},{"地址","адрес"},{"作业","домашн","сдать работу"},
        {"重音","ударени"},{"同学","одногруппник","одноклассник"},{"取款","取钱","банкомат","снять наличные"},
        {"火车票","билет на поезд"},{"辣","остр"},{"过敏","аллерги"},{"快递","包裹","посылк"},
        {"机票","авиабилет","билет на самолет"},{"车票","билет на автобус","билет на поезд","билет на электричку"},
        {"刷卡","用卡","银行卡","картой","банковск"},{"付款","买单","оплат","заплат","расплат"},
        {"弄丢","丢了","遗失","落在","потеря","забыл","остался в","осталась в"},
        {"座位","座号","место у окна"},{"咖啡","кофе"},{"吃饭","吃东西","хочу есть","поесть"},
        {"快要","马上","很快","скоро"},{"出发","发车","отправл","отправя"},
        {"打印","复印","распечат","напечат","принтер"},{"航站楼","терминал"},
        {"起飞","几点飞","出发时间","вылет","взлет"},{"翻译员","翻译人员","口译","翻译","переводчик"},
        {"换乘","转车","转乘","пересес","пересад"},{"开会","会议","视频会","онлайн","совещан","собрани"},
        {"双人","两个人","二人","两人","двух человек","на двоих"},{"取钱","取款","取现","снять деньг","снять налич","банкомат"},
        {"院系","系办","教务处","деканат"},{"茶","чай ","чаю ","чая ","чаем "},
        {"词典","字典","словар"},{"口语","口试","устн"},{"笔试","写作","письменн","сочинени"},
        {"选课","选这门课","записаться на курс","записаться на этот курс"},{"作息","课程表","课表","расписан"},
        {"暖气","供暖","отоплен"},{"空调","кондиционер"},{"无线网","беспроводн","wi-fi","вай-фай"},
        {"充电","зарядить","зарядка"},{"没电","разрядил"},{"学费","плата за обучен"},
        {"借书","借这本","取书","взять книгу","взять эту книгу"},{"还书","还这本","вернуть книг"},
        {"发票","счет-фактур"},{"咖啡馆","咖啡店","кафе "},{"收据","付款凭证","квитанц"},
        {"换票","改签","поменять билет"},{"退票","退火车票","возврат билета","вернуть билет"},
        {"过关","海关","таможн"},{"签证","виза ","визу ","визы "},{"收件","取快递","取包裹","получить посылк"},
        {"寄件","寄包裹","寄一个包裹","寄快递","отправить посылк"},{"问卷","анкета"},
        {"约见","见面","встрет","встреч"},{"上班","工作","работа","работу"},
        {"老师","教师","преподава","учител"},{"晚点","延误","опаздыва","задержива"},
        {"发烧","体温","температур"},{"嗓子","喉咙","горл"},{"头疼","头痛","болит голов","головная боль"},
        {"救护车","скорую помощ","скорая помощ"},{"诊所","поликлиник"},
        {"生词","新单词","новое слово"},{"出租车","打车","такси"},
        {"自习室","阅览室","читальн"},{"教室","аудитори"},{"收银","款台","касс"},
        {"礼物","подарок","подарк"},{"超市","супермаркет"},{"图纸","чертеж"},{"仪器","прибор"},
        {"月租","房租","аренд"},{"旅馆","宾馆","酒店","гостиниц","отель","отеле"},
        {"住宿","住房","房间","комнат","прожива"},{"洗衣","洗衣服","постира","прачечн"},
        {"热水","горячая вода","горячей воды","горячую воду"},{"被取消","取消了","отменил","отменен"},{"注册","登记","值机","регистрац"}
    };
    private static final Set<String> STRICT=new HashSet<>(Arrays.asList("莫斯科","圣彼得堡","喀山","北京","上海",
        "机票","车票","刷卡","弄丢","打印","起飞","翻译员","换乘","开会","双人","取钱","院系",
        "茶","词典","口语","笔试","暖气","无线网","充电","没电","咖啡","签证","晚点","嗓子","救护车","自习室","热水"));
    private static boolean has(String text,int group){
        for(String phrase:ANCHORS[group])if(text.contains(phrase))return true;
        return false;
    }
    private static int[] anchors(String value){
        int[] ids=new int[ANCHORS.length];int n=0;
        for(int i=0;i<ANCHORS.length;i++)if(has(value,i))ids[n++]=i;
        return Arrays.copyOf(ids,n);
    }
    private static Set<String> significant(String s){
        Set<String> keys=new HashSet<>();
        Matcher words=RuIndex.TOKEN.matcher(s);
        while(words.find()){
            String w=words.group();
            if(w.length()>2&&!STOP.contains(w))keys.add(w.substring(0,Math.min(5,w.length())));
        }
        Matcher ch=CH.matcher(s);
        while(ch.find()){
            String phrase=ch.group();
            for(int i=0;i+1<phrase.length();i++){
                String bigram=phrase.substring(i,i+2);
                if(!STOP.contains(bigram))keys.add(bigram);
            }
        }
        return keys;
    }
    static final class Hit {
        final int pos;
        final double score;
        final RuIndex.Pair pair;
        Hit(int p,double s,RuIndex.Pair v){pos=p;score=s;pair=v;}
    }
    private static final class Intent {
        final String q;
        final Set<String> keys;
        final boolean neg;
        final int[] groups;
        final int days;
        Intent(String query){
            q=ScenarioPhrases.key(query);
            keys=significant(q);
            neg=NEG.matcher(q).find();
            groups=anchors(q+" ");
            days=TranslationAgreement.weekdays(q,true)|TranslationAgreement.weekdays(q,false);
        }
        double evaluate(RuIndex.Pair pair,float cosine,boolean scenario){
            String ru=ScenarioPhrases.key(pair.ru),zh=ScenarioPhrases.key(pair.zh);
            if(q.equals(ru)||q.equals(zh))return 2;
            String joined=ru+' '+zh+' ';
            int common=0;
            for(String t:keys)if(joined.contains(t))common++;
            int overlap=0;boolean subject=false;
            for(int group:groups){
                if(has(joined,group)){overlap++;subject|=STRICT.contains(ANCHORS[group][0]);}
                else if(STRICT.contains(ANCHORS[group][0]))return -1;
            }
            if(groups.length>0&&overlap==0)return -1;
            if(groups.length>=2&&overlap*2<groups.length)return -1;
            if(keys.size()>=6&&common*10<keys.size()*3&&cosine<.71&&!(subject&&overlap==groups.length&&groups.length<=2))return -1;
            if(neg!=NEG.matcher(joined).find())return -1;
            if(days!=0&&TranslationAgreement.weekdays(ru,true)!=days)return -1;
            if(CalendarPhrases.changedDigits(q,joined))return -1;
            boolean exact=q.length()>=2&&(ru.contains(q)||zh.contains(q));
            if(!exact&&common==0&&overlap==0&&cosine<.81)return -1;
            if(!exact&&cosine<.39f&&overlap==0)return -1;
            if(!exact&&cosine<.24f&&common==0&&overlap<2&&!subject)return -1;
            double cover=keys.isEmpty()?0:(double)common/keys.size();
            double place=groups.length==0?0:(double)overlap/groups.length;
            double value=cosine*.67+cover*.33+place*.38+(exact?.16:0)+(scenario?.035:0);
            // A short, curated example sharing the explicit object can be useful
            // even when the rest of the learner's sentence uses unseen words.
            if(subject&&scenario&&place>=.5&&keys.size()<=8)value=Math.max(.52,value);
            return value;
        }
    }

    static List<RuIndex.Pair> find(Context context,RuIndex db,String input,List<RuIndex.Pair> excluded,int limit)throws IOException{
        if(limit<1||input==null||input.trim().length()<2||input.length()>190)return Collections.emptyList();
        Intent query=new Intent(input);
        if(query.q.length()<2||query.q.matches("[a-zA-Z0-9\\s]+"))return Collections.emptyList();
        ExampleModel model=ExampleModel.get(context);
        float[] x=model.encode(input);
        float energy=0;for(float v:x)energy+=v*v;
        if(energy<.5f)return Collections.emptyList();
        float[] scores=ExampleAcceleration.score(context,model,x);
        PriorityQueue<Hit> top=new PriorityQueue<>(Comparator.comparingDouble(hit->hit.score));
        for(int i=0;i<model.original;i++){
            float score=scores[i];
            if(!Float.isFinite(score)||score<.32f)continue;
            if(top.size()<36||score>top.peek().score){
                if(top.size()>=36)top.poll();
                top.add(new Hit(i,score,null));
            }
        }
        for(int i=model.original;i<model.count;i++)top.add(new Hit(i,scores[i],null));
        List<Hit> ranked=new ArrayList<>();
        Set<String> ru=new HashSet<>(),zh=new HashSet<>();
        for(RuIndex.Pair p:excluded){ru.add(ScenarioPhrases.key(p.ru));zh.add(ScenarioPhrases.key(p.zh));}
        for(Hit hit:top){
            if(Thread.currentThread().isInterrupted())return Collections.emptyList();
            RuIndex.Pair p=model.pair(context,db,hit.pos);
            if(p==null||p.ru.length()>145||p.zh.length()>80)continue;
            double score=query.evaluate(p,(float)hit.score,hit.pos>=model.original);
            if(score>.51)ranked.add(new Hit(hit.pos,score,p));
        }
        ranked.sort((a,b)->{int diff=Double.compare(b.score,a.score);return diff!=0?diff:Integer.compare(a.pos,b.pos);});
        List<RuIndex.Pair> result=new ArrayList<>();
        for(Hit h:ranked){
            String r=ScenarioPhrases.key(h.pair.ru),z=ScenarioPhrases.key(h.pair.zh);
            if(ru.contains(r)||zh.contains(z))continue;
            if(!result.isEmpty()&&h.score<.60)break;
            ru.add(r);zh.add(z);result.add(h.pair);
            if(result.size()>=Math.min(5,limit))break;
        }
        return result;
    }
    private ExampleSearch(){}
}
