package studio.tingye.reader;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** High precision, reversible grammar frames for beginner utterances. Always match the whole sentence.
 * A frame which cannot preserve the time, subject, case or polarity declines the input. */
final class CourseGrammar {
    static final class Pair {
        final String ru,zh,tip;
        final boolean targetRu;
        Pair(String ru,String zh,String tip,boolean targetRu,boolean question) {
            this.ru=Character.toUpperCase(ru.charAt(0))+ru.substring(1)+(question?"?":".");
            this.zh=zh.endsWith("？")?zh:zh+(question?"吗？":"。");
            this.tip=tip;
            this.targetRu=targetRu;
        }
        String translation(){return targetRu?ru:zh;}
    }
    // Chinese, nominative, index into verb paradigms, dative, genitive after у.
    private static final String[][] PEOPLE={
        {"我们的老师","наш преподаватель","2","нашему преподавателю","нашего преподавателя"},
        {"我的朋友们","мои друзья","5","моим друзьям","моих друзей"},
        {"我的朋友","мой друг","2","моему другу","моего друга"},
        {"我的哥哥","мой старший брат","2","моему старшему брату","моего старшего брата"},
        {"我的姐姐","моя старшая сестра","2","моей старшей сестре","моей старшей сестры"},
        {"我哥哥","мой старший брат","2","моему старшему брату","моего старшего брата"},
        {"我妹妹","моя младшая сестра","2","моей младшей сестре","моей младшей сестры"},
        {"我姐姐","моя старшая сестра","2","моей старшей сестре","моей старшей сестры"},
        {"我弟弟","мой младший брат","2","моему младшему брату","моего младшего брата"},
        {"安娜","Анна","2","Анне","Анны"},{"玛莎","Маша","2","Маше","Маши"},
        {"伊万","Иван","2","Ивану","Ивана"},{"学生们","студенты","5","студентам","студентов"},
        {"我们","мы","3","нам","нас"},{"你们","вы","4","вам","вас"},
        {"他们","они","5","им","них"},{"她们","они","5","им","них"},
        {"我","я","0","мне","меня"},{"你","ты","1","тебе","тебя"},
        {"他","он","2","ему","него"},{"她","она","2","ей","неё"},{"您","вы","4","вам","вас"}
    };
    // Chinese, prepositional, accusative, genitive (из), canonical name.
    static final String[][] PLACES={
        {"莫斯科","Москве","Москву","Москвы","Москва"},
        {"圣彼得堡","Санкт-Петербурге","Санкт-Петербург","Санкт-Петербурга","Санкт-Петербург"},
        {"彼得堡","Петербурге","Петербург","Петербурга","Петербург"},
        {"喀山","Казани","Казань","Казани","Казань"},
        {"新西伯利亚","Новосибирске","Новосибирск","Новосибирска","Новосибирск"},
        {"叶卡捷琳堡","Екатеринбурге","Екатеринбург","Екатеринбурга","Екатеринбург"},
        {"萨马拉","Самаре","Самару","Самары","Самара"},
        {"鄂木斯克","Омске","Омск","Омска","Омск"},
        {"索契","Сочи","Сочи","Сочи","Сочи"},
        {"明斯克","Минске","Минск","Минска","Минск"},
        {"北京","Пекине","Пекин","Пекина","Пекин"},
        {"上海","Шанхае","Шанхай","Шанхая","Шанхай"},
        {"西安","Сиане","Сиань","Сианя","Сиань"},
        {"广州","Гуанчжоу","Гуанчжоу","Гуанчжоу","Гуанчжоу"},
        {"深圳","Шэньчжэне","Шэньчжэнь","Шэньчжэня","Шэньчжэнь"},
        {"哈尔滨","Харбине","Харбин","Харбина","Харбин"},
        {"中国","Китае","Китай","Китая","Китай"},{"俄罗斯","России","Россию","России","Россия"}
    };
    private static final String[][] VERBS={
        {"живу","живёшь","живёт","живём","живёте","живут"},
        {"учусь","учишься","учится","учимся","учитесь","учатся"},
        {"работаю","работаешь","работает","работаем","работаете","работают"},
        {"еду","едешь","едет","едем","едете","едут"},
        {"хочу","хочешь","хочет","хотим","хотите","хотят"},
        {"люблю","любишь","любит","любим","любите","любят"},
        {"изучаю","изучаешь","изучает","изучаем","изучаете","изучают"},
        {"говорю","говоришь","говорит","говорим","говорите","говорят"},
        {"встречаюсь","встречаешься","встречается","встречаемся","встречаетесь","встречаются"},
        {"лечу","летишь","летит","летим","летите","летят"},
        {"слушаю","слушаешь","слушает","слушаем","слушаете","слушают"}
    };
    private static final String[] RIDE={"езжу","ездишь","ездит","ездим","ездите","ездят"};
    private static final String[] FLY={"летаю","летаешь","летает","летаем","летаете","летают"};
    private static final String[][] OBJECTS={
        {"读书","читать"},{"看书","читать книги"},{"读俄语书","читать книги на русском языке"},
        {"听音乐","слушать музыку"},{"喝茶","пить чай"},{"喝咖啡","пить кофе"},
        {"旅行","путешествовать"},{"做饭","готовить"},{"游泳","плавать"},{"画画","рисовать"},
        {"说俄语","говорить по-русски"},{"说汉语","говорить по-китайски"},
        {"学习俄语","изучать русский язык"},{"学习汉语","изучать китайский язык"}
    };
    private static final String[][] WANT={
        {"买票","купить билет"},{"买书","купить книгу"},{"喝水","попить воды"},
        {"喝点水","выпить воды"},{"喝点凉水","выпить холодной воды"},{"喝点茶","выпить чаю"},
        {"点咖啡","заказать кофе"},{"休息","отдохнуть"},{"睡觉","спать"},{"回家","вернуться домой"}
    };
    private static final String[][] LOVE={{"音乐","музыку"},{"文学","литературу"},{"茶","чай"},{"咖啡","кофе"},{"历史","историю"},{"数学","математику"}};
    private static final String[][] LANGUAGE={
        {"俄语","русский язык","по-русски"},{"汉语","китайский язык","по-китайски"},
        {"英语","английский язык","по-английски"},{"法语","французский язык","по-французски"},
        {"德语","немецкий язык","по-немецки"},{"中文","китайский язык","по-китайски"}
    };
    private static final String[][] POSSESS={
        {"时间","время","времени"},{"空闲时间","свободное время","свободного времени"},
        {"问题","вопрос","вопросов"},{"票","билет","билета"},{"火车票","билет на поезд","билета на поезд"},
        {"钱","деньги","денег"},{"书","книга","книги"},{"词典","словарь","словаря"},
        {"俄汉词典","русско-китайский словарь","русско-китайского словаря"},
        {"课","занятия","занятий"},{"考试","экзамен","экзамена"},{"作业","домашнее задание","домашнего задания"},
        {"护照","паспорт","паспорта"},{"学生证","студенческий билет","студенческого билета"}
    };
    private static final String[] WEEK={"понедельник","вторник","среду","четверг","пятницу","субботу","воскресенье"};
    private static final String[] RECUR={"понедельникам","вторникам","средам","четвергам","пятницам","субботам","воскресеньям"};
    private static final String[] LABEL={"一","二","三","四","五","六","日"};
    // Empty values represent an unspecified time. A leading weekly expression is an adverb.
    private static final List<String[]> TIMES=new ArrayList<>();
    static {
        TIMES.addAll(Arrays.asList(new String[][]{
           {"今天晚上","сегодня вечером"},{"明天早上","завтра утром"},{"明天晚上","завтра вечером"},
           {"今天","сегодня"},{"明天","завтра"},{"后天","послезавтра"},{"现在","сейчас"},
           {"如今","теперь"},{"每天","каждый день"},{"周末","на выходных"},{"今晚","сегодня вечером"}
        }));
        for(int k=0;k<7;k++){
            String d="星期"+LABEL[k];
            TIMES.add(new String[]{"每"+d,"по "+RECUR[k]});
            String adj=(k==2||k==4||k==5)?"следующую":k==6?"следующее":"следующий";
            TIMES.add(new String[]{"下"+d,"в "+adj+" "+WEEK[k]});
            TIMES.add(new String[]{d,(k==1?"во ":"в ")+WEEK[k]});
        }
        TIMES.add(new String[]{"下周","на следующей неделе"});
    }
    private static final String[] EMPTY={"",""};
    private static final Pattern HAN=Pattern.compile("[一-鿿]");
    private static final Pattern CYR=Pattern.compile("[а-яё]");
    private static final Pattern COUNT=Pattern.compile("(有|需要|想买|想订)([1-9][0-9]{0,2}|[一二两三四五六七八九十])([本张节支个间])(.+)");
    private static final String[][] OBJECT_N={
        {"本书","книга","книги","книг","f","книгу"},{"本词典","словарь","словаря","словарей","m","словарь"},
        {"张票","билет","билета","билетов","m","билет"},{"张火车票","билет на поезд","билета на поезд","билетов на поезд","m","билет на поезд"},
        {"节课","занятие","занятия","занятий","n","занятие"},{"支笔","ручка","ручки","ручек","f","ручку"},
        {"个问题","вопрос","вопроса","вопросов","m","вопрос"},{"间房","комната","комнаты","комнат","f","комнату"},
        {"间房间","комната","комнаты","комнат","f","комнату"}
    };
    private static final String[] SIMPLE={"","один","два","три","четыре","пять","шесть","семь","восемь","девять","десять"};
    private static String plain(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е').replace("\u0301","");}
    private static String join(String... words){StringBuilder b=new StringBuilder();for(String w:words)if(!w.isEmpty()){if(b.length()>0)b.append(' ');b.append(w);}return b.toString();}
    static int group(int n){int last=n%10;return n%100>=11&&n%100<=14?3:last==1?1:last>=2&&last<=4?2:3;}
    private static String numeral(int n,String gender,boolean object,boolean digits){
        if(digits)return Integer.toString(n);
        if(n==2&&gender.equals("f"))return "две";
        if(n!=1)return SIMPLE[n];
        switch(gender){case "f":return object?"одну":"одна";case "n":return "одно";default:return "один";}
    }
    private static String count(String h,String[] who,int ix,String time){
        Matcher m=COUNT.matcher(h);
        if(!m.matches())return null;
        String kind=m.group(1),raw=m.group(2),name=m.group(3)+m.group(4);
        boolean obj=kind.startsWith("想"),book=kind.equals("想订");
        for(String[] item:OBJECT_N){
            if(!item[0].equals(name))continue;
            if(obj&&(name.equals("节课")||name.equals("个问题")||book&&!(name.startsWith("张")||name.startsWith("间"))))continue;
            boolean numeric=Character.isDigit(raw.charAt(0));
            int n=numeric?Integer.parseInt(raw):"零一二三四五六七八九十".indexOf(raw.replace('两','二'));
            if(n<=0||n>999)return null;
            int type=group(n);
            String prefix;
            if(obj)prefix=join(who[1],VERBS[4][ix],book?"забронировать":"купить");
            else if(kind.equals("需要"))prefix=join(who[3],type!=1?"нужны":item[4].equals("f")?"нужна":item[4].equals("n")?"нужно":"нужен");
            else prefix=join("у",who[4]);
            return join(time,prefix,numeral(n,item[4],obj,numeric),item[type==1&&obj?5:type]);
        }
        return null;
    }
    // Destination, genitive after до, dative after к. Do not guess the case of a new name.
    static final String[][] DESTINATIONS={
        {"火车站","вокзала","вокзалу"},{"机场","аэропорта","аэропорту"},
        {"汽车站","автовокзала","автовокзалу"},{"地铁站","станции метро","станции метро"},
        {"公交车站","автобусной остановки","автобусной остановке"},
        {"图书馆","библиотеки","библиотеке"},{"大学","университета","университету"},
        {"宿舍","общежития","общежитию"},{"学校","школы","школе"},
        {"教学楼","учебного корпуса","учебному корпусу"},{"食堂","столовой","столовой"},
        {"博物馆","музея","музею"},{"商店","магазина","магазину"},
        {"超市","супермаркета","супермаркету"},{"药店","аптеки","аптеке"},
        {"医院","больницы","больнице"},{"银行","банка","банку"},
        {"邮局","почты","почте"},{"酒店","гостиницы","гостинице"},
        {"公园","парка","парку"},{"剧院","театра","театру"},
        {"电影院","кинотеатра","кинотеатру"},{"市场","рынка","рынку"},
        {"市中心","центра города","центру города"},{"红场","Красной площади","Красной площади"},
        {"大使馆","посольства","посольству"},{"出口","выхода","выходу"},
        {"登机口","выхода на посадку","выходу на посадку"},{"售票处","кассы","кассе"},
        {"体育馆","спортивного зала","спортивному залу"}
    };
    private static Pair directions(String text,boolean zh){
        if(zh){
            if(!(text.contains("怎么")||text.contains("如何")))return null;
            text=text.replaceFirst("^(?:请问|麻烦问一下)[，,]?","");
        }else{
            if(!text.startsWith("как ")&&!text.startsWith("подскажите"))return null;
            text=text.replaceFirst("^подскажите,? (?:пожалуйста,? )?","");
        }
        for(String[] item:DESTINATIONS){
            String to=item[0], gen=item[1], dat=item[2];
            if(zh?(text.equals("怎么去"+to)||text.equals("如何去"+to)||text.equals("怎么到"+to)
                    ||text.equals("如何到达"+to)||text.equals("我怎么去"+to))
                    :text.equals("как добраться до "+plain(gen))||text.equals("как мне добраться до "+plain(gen))){
                boolean me=text.startsWith("我")||text.startsWith("как мне ");
                return new Pair((me?"как мне добраться до ":"как добраться до ")+gen,
                        (me?"我":"")+"怎么去"+to+"？","问路线用 как добраться до …，до 后接二格，这里用 "+gen+"。",zh,true);
            }
            if(zh?(text.equals(to+"怎么走")||text.equals("去"+to+"怎么走")||text.equals("怎么走到"+to))
                    :text.equals("как пройти к "+plain(dat))){
                return new Pair("как пройти к "+dat,"去"+to+"怎么走？","问步行路线用 как пройти к …，к 后接三格，这里用 "+dat+"。",zh,true);
            }
            if(zh?text.equals("怎么坐车去"+to):text.equals("как доехать до "+plain(gen))){
                return new Pair("как доехать до "+gen,"怎么坐车去"+to+"？","乘车到达用 доехать до …，до 后接二格，这里用 "+gen+"。",zh,true);
            }
            for(String[] mode:TRANSPORT){
                if(zh?(text.equals("坐"+mode[0]+"怎么去"+to)||text.equals("怎么坐"+mode[0]+"去"+to))
                        :text.equals("как доехать до "+plain(gen)+" на "+mode[1])){
                    return new Pair("как доехать до "+gen+" на "+mode[1],"坐"+mode[0]+"怎么去"+to+"？",
                            "目的地用 до + 二格。交通工具用 на + 六格，这里是 на "+mode[1]+"。",zh,true);
                }
            }
        }
        return null;
    }
    private static final String[][] TRANSPORT={{"地铁","метро"},{"公交车","автобусе"},{"出租车","такси"},{"有轨电车","трамвае"}};
    static Pair parse(String input){
        if(input==null||input.length()>114)return null;
        String s=input.trim().replaceAll("\\s+"," ");
        if(s.length()<3)return null;
        boolean zh=HAN.matcher(s).find();
        if(zh==CYR.matcher(plain(s)).find())return null;
        boolean ask=s.endsWith("?")||s.endsWith("？");
        s=s.replaceFirst("[。.!！?？]+$","").trim();
        if(zh){
            Pair route=directions(s.replace(" ",""),true);
            if(route!=null)return route;
            if(s.endsWith("吗")){ask=true;s=s.substring(0,s.length()-1);}
            s=s.replace(" ","").replace("礼拜","星期").replace("每周","每星期").replace("每个周","每星期").replace("每个星期","每星期").replace("星期天","星期日")
               .replaceAll("周([一二三四五六日天])","星期$1").replace("星期天","星期日");
        } else {
            s=plain(s);
            Pair route=directions(s,false);
            if(route!=null)return route;
        }
        String original=s;
        String[] tm=EMPTY;
        for(String[] time:TIMES){
            String part=zh?time[0]:plain(time[1])+" ";
            if(s.startsWith(part)){tm=time;s=s.substring(part.length());break;}
        }
        for(String[] who:PEOPLE){
            String head=zh?who[0]:plain(who[1])+" ";
            String at=zh?"":"у "+plain(who[4])+" ";
            if(!s.startsWith(head)&&(zh||!s.startsWith(at)))continue;
            String[] when=tm;
            boolean possess=!zh&&s.startsWith(at);
            String rest=s.substring(possess?at.length():head.length());
            if(when==EMPTY)for(String[] time:TIMES){
                String part=zh?time[0]:plain(time[1])+" ";
                if(rest.startsWith(part)){when=time;rest=rest.substring(part.length());break;}
                if(!zh && rest.endsWith(" "+plain(time[1]))){when=time;rest=rest.substring(0,rest.length()-time[1].length()-1);break;}
            }
            if(zh&&when[0].startsWith("每")&&rest.startsWith("都"))rest=rest.substring(1);
            int ix=Integer.parseInt(who[2]);
            if(zh){
                String numbered=count(rest,who,ix,when[1]);
                if(numbered!=null)return new Pair(numbered,original,"数量看末两位。11–14 后用复数第二格，其他数再看个位。",true,ask);
            }
            boolean no=zh?(rest.startsWith("不")||rest.startsWith("没")):
                rest.startsWith("не ")||possess&&rest.startsWith("нет ");
            String stem=rest;
            if(no)stem=zh?rest.substring(1):rest.substring(possess?4:3);
            if(zh||possess){
                String target=zh?(no&&rest.startsWith("没")?stem.replaceFirst("^有",""):rest.startsWith("有")?rest.substring(1):""):
                    no?stem:rest.startsWith("есть ")?rest.substring(5):"";
                for(String[] obj:POSSESS)if(target.equals(zh?obj[0]:plain(obj[no?2:1]))){
                    if(when[0].startsWith("明")||when[0].startsWith("后")||when[0].startsWith("下")){
                        // Avoid present tense for a future state unless an event is being scheduled.
                        if(!obj[0].equals("课")&&!obj[0].equals("考试"))continue;
                    }
                    String ru=join("у",who[4],when[1],no?"нет":"есть",obj[no?2:1]);
                    String cn=who[0]+when[0]+(no?"没有":"有")+obj[0];
                    return new Pair(ru,cn,no?"нет 后的名词用第二格。":"у 加第二格表示谁有某物。",zh,ask);
                }
                if(possess||rest.startsWith("没"))continue;
            }
            String minus=no?"не ":"";
            String base=who[0]+when[0]+(no?"不":"");
            String ruHead=join(when[1],who[1]);
            String note="动词要和主语的人称、单复数一致。";
            String[] zacts={"住在","学习","工作","去","想去","坐飞机去"};
            int[] vids={0,1,2,3,4,9};
            for(String[] loc:PLACES){
                for(int k=0;k<vids.length;k++){
                    boolean there=k<3;
                    boolean recurring=when[0].startsWith("每");
                    String verb=VERBS[vids[k]][ix]+(k==4?(stem.startsWith("想乘车")?" ехать":" поехать"):"");
                    if(recurring&&k==3)verb=RIDE[ix];
                    if(recurring&&k==5)verb=FLY[ix];
                    String dest=loc[there?1:2];
                    String expr=join(verb,"в",dest);
                    String cn=k==1||k==2?"在"+loc[0]+zacts[k]:zacts[k]+loc[0];
                    if(zh?(stem.equals(cn)||k==1&&stem.equals("在"+loc[0]+"上学")||
                          k==0&&stem.equals("在"+loc[0]+"住")||k==3&&stem.equals("乘车去"+loc[0])||
                          k==4&&stem.equals("想乘车去"+loc[0])):stem.equals(plain(expr))||k==4&&stem.equals(plain(VERBS[4][ix]+" ехать в "+dest))){
                        String tip=there?"где? 在哪里，в 后接第六格。":"куда? 去哪里，в 后接第四格。";
                        return new Pair(join(ruHead,minus+expr),base+cn,tip,zh,ask);
                    }
                }
                if(!zh&&!no&&stem.equals(plain("в "+loc[1]+" "+VERBS[2][ix])))
                    return new Pair(join(ruHead,minus+VERBS[2][ix],"в",loc[1]),base+"在"+loc[0]+"工作","в 加第六格表示地点。",false,ask);
            }
            for(int verb:new int[]{4,5})for(String[][] table:new String[][][]{OBJECTS,WANT,LOVE}){
                if(verb==5&&table==WANT||verb==4&&table==LOVE)continue;
                for(String[] obj:table){
                    String cn=(verb==4?"想":"喜欢")+obj[0],expr=join(VERBS[verb][ix],obj[1]);
                    if(stem.equals(zh?cn:plain(expr)))return new Pair(join(ruHead,minus+expr),base+cn,note,zh,ask);
                }
            }
            for(String[] item:LANGUAGE){
                for(int verb:new int[]{6,7}){
                    String cn=(verb==6?"学习":"说")+item[0],expr=join(VERBS[verb][ix],item[verb-5]);
                    if(stem.equals(zh?cn:plain(expr))||zh&&verb==6&&stem.equals("学"+item[0]))
                        return new Pair(join(ruHead,minus+expr),base+cn,
                            verb==6?"изучать 后接第四格，表示学习的对象。":"говорить 后可接 по-русски 这类副词。",zh,ask);
                }
            }
            String[] simple={"上班","工作","上学","见面","听音乐"};
            for(int k=0;k<simple.length;k++){
                if(k==3&&ix<3)continue;
                String expr=VERBS[new int[]{2,2,1,8,10}[k]][ix]+(k==4?" музыку":"");
                if(stem.equals(zh?simple[k]:plain(expr)))return new Pair(join(ruHead,minus+expr),base+simple[k],note,zh,ask);
            }
        }
        return null;
    }
    private CourseGrammar(){}
}
