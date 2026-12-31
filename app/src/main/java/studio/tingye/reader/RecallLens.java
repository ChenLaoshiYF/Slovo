package studio.tingye.reader;

import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/**
 * A small on-device prediction model. All updates replay in commit order, never with the
 * current answer as a feature. No names, utterances, camera data, or diagnostic categories.
 * The previous card half-life model still schedules cards. The two models have different labels.
 */
final class RecallLens {
    static final int MEANING=0,EAR=1,CLOZE=2,PRODUCE=3;
    static final String PAUSE="aurora.pause",CUTOFF="aurora.start";
    static final long DAY=86400000L,DELAY=600000L;
    static final int MAX=1536;
    static final String[] MODES={"看词辨义","听音辨义","放回句子","中文找俄语"};
    static final String[] AXES={"隔天回想","主动提取","把握判断","纠错保持","听音辨义","语境迁移"};
    static final String[] VISUAL={"星核的厚度","内环的展开","金色星带的聚拢","外层的回旋","青色波纹","紫色光翼"};
    static final String[] BASIS={
        "相隔至少 24 小时、不看备选词义时，你自评记得的比例。模糊按一半计。",
        "斩词时，在看选项之前先独立回想的比例。这里记录做法，不推断记忆强弱。",
        "只统计先报把握、再独立作答的练习。按各档把握与实际答对率的差距计算，越接近越高。",
        "某个词或题答错后，至少隔 10 分钟再做，第一次不看提示就答对的比例。",
        "听俄语选词义时，没看原文也没用提示，首次答对的比例。",
        "在短句里选对词或词形的比例。看过答案后立刻重试的题不计。"
    };
    static final int[] COLORS={0xff62eafa,0xff8bafff,0xffffba65,0xffff7fbb,0xff41f0bc,0xffbc95ff};
    static final double[] LEVELS={.35,.65,.90};
    static final String[] LABELS={"靠猜","有点把握","很确定"};
    static final class Score {
        int n;
        double sum;
        void add(double x){n++;sum+=x;}
        double value(){return n==0?.5:sum/n;}
        double signal(){return (sum+2)/(n+4);}
        String show(){return n==0?"待积累":Math.round(100*value())+"%";}
    }
    static final class State {
        int trials,hits;
        boolean missed;
        long last;
    }
    /** Independent of Android APIs so a fixed history can be replayed on a laptop, too. */
    static final class Online {
        final HashMap<String,State> last=new HashMap<>();
        final double[] weights=new double[11];
        final Score[] accuracy={new Score(),new Score(),new Score(),new Score()};
        int count,scored,correct;
        double error,control;
        private double[] features(int type,String key,long now){
            State s=last.get(key);
            double[] x=new double[weights.length];x[0]=1;x[type+1]=1;
            x[5]=Math.min(1,key.length()/14d);
            x[6]=key.startsWith("#")?1:0;
            if(s!=null){
                x[7]=Math.min(1,Math.log1p(s.hits)/2);
                x[8]=s.missed?1:0;
                x[9]=Math.min(1,Math.log1p(Math.max(0,now-s.last)/(double)DAY)/3);
                x[10]=now>=s.last&&now-s.last<DELAY?1:0;
            }
            return x;
        }
        private double predict(double[] x){
            double logit=.405465; // Neutral, provisional 60% for a three-choice task.
            for(int i=0;i<x.length;i++)logit+=weights[i]*x[i];
            return 1/(1+Math.exp(-Math.max(-3,Math.min(3,logit))));
        }
        double prediction(int mode,String id,long now){return predict(features(mode,id,now));}
        double observe(int type,String key,long now,boolean ok){
            double[] x=features(type,key,now);
            double p=predict(x),y=ok?1:0;
            if(count>=12){
                double mean=(correct+3d)/(count+5d);
                error+=(p-y)*(p-y);control+=(mean-y)*(mean-y);scored++;
            }
            double rate=.165/Math.sqrt(1+count/120d);
            for(int i=0;i<x.length;i++)weights[i]=Math.max(-1.7,Math.min(1.7,weights[i]*.9985+rate*(y-p)*x[i]));
            count++;if(ok)correct++;
            accuracy[type].add(y);
            State s=last.computeIfAbsent(key,k->new State());
            s.last=now;s.missed=!ok;s.trials++;if(ok)s.hits++;return p;
        }
        boolean useful(){return scored>=16&&error+1e-6<control;}
        double weakness(int mode,String key,long now){
            double empirical=accuracy[mode].signal();
            double trust=useful()?Math.min(.7,scored/90d):0;
            double predicted=empirical*(1-trust)+trust*prediction(mode,key,now);
            return 1-predicted;
        }
    }
    final Online fit=new Online();
    final Score[] axes={new Score(),new Score(),new Score(),new Score(),new Score(),new Score()};
    final Score[] bets={new Score(),new Score(),new Score()};
    final HashMap<String,Long> lapses=new HashMap<>();
    final Map<String,Integer> failed=new HashMap<>();
    final Set<Long> days=new HashSet<>();
    final List<String> kernels=new ArrayList<>();
    long latest;
    private double variety;
    private final TreeMap<Long,String> recent=new TreeMap<>();
    // A bounded running mean. A single answer cannot replace the whole visual identity.
    float orientation(){
        return (float)(1.45+variety/(20+exposures)*1.7+Math.min(1.2,Math.log1p(days.size())*.24));
    }
    int exposures,assisted,fastRepeat,chatDays,tasks,chatCount;
    boolean paused;
    private void add(long at,String id,int type,double value){
        // Prompt mix, outcome and lexical complexity, with a neutral prior for a new learner.
        variety+=.50*(Math.min(14,id.length())/7d-1)+.30*(value*2-1)
            +.2*(type==8?0:type/1.5-1);
        days.add((at+TimeZone.getDefault().getOffset(at))/DAY);
        latest=Math.max(latest,at);exposures++;
        if(!id.startsWith("#")){
            recent.put(at,id);
            if(recent.size()>96)recent.pollFirstEntry();
        }
    }
    static void create(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS recall_trial(id INTEGER PRIMARY KEY,at INTEGER NOT NULL,kind INTEGER NOT NULL,k TEXT NOT NULL,ok INTEGER NOT NULL,confidence INTEGER NOT NULL,assisted INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS trial_time ON recall_trial(at)");
        db.execSQL("CREATE TABLE IF NOT EXISTS portrait_private(started INTEGER PRIMARY KEY,ended INTEGER)");
    }
    static void pause(WordActivity a,boolean pause){
        SQLiteDatabase db=a.data.getWritableDatabase();
        long at=System.currentTimeMillis();
        if(pause)db.execSQL("insert or ignore into portrait_private(started) values(?)",new Object[]{at});
        else db.execSQL("update portrait_private set ended=? where ended is null",new Object[]{at});
        a.data.invalidatePortrait();
    }
    private static final String VISIBLE=" and not exists(select 1 from portrait_private p where at>=p.started and (p.ended is null or at<=p.ended)) ";
    static boolean allowed(WordActivity a){return !a.getPreferences(0).getBoolean(PAUSE,false);}
    static void record(WordActivity a,int mode,String key,boolean correct,int confidence,boolean hint){
        if(a.data==null||!allowed(a)||key==null||key.isEmpty()||mode<0||mode>=4)return;
        try{
            SQLiteDatabase d=a.data.getWritableDatabase();
            d.beginTransaction();
            try{
                d.execSQL("insert into recall_trial(at,kind,k,ok,confidence,assisted) values(?,?,?,?,?,?)",
                    new Object[]{System.currentTimeMillis(),mode,key,correct?1:0,confidence,hint?1:0});
                d.execSQL("delete from recall_trial where id<=(select max(id)-"+MAX+" from recall_trial)");
                d.setTransactionSuccessful();
            }finally{d.endTransaction();}
            a.data.invalidatePortrait();
        }catch(android.database.SQLException err){android.util.Log.w("Slovo","Additional practice unavailable");}
    }
    static RecallLens load(StudyStore data,SharedPreferences prefs,long now){
        RecallLens p=new RecallLens();
        p.paused=prefs.getBoolean(PAUSE,false);if(p.paused)return p;
        long lower=Math.max(now-90*DAY,prefs.getLong(CUTOFF,0));
        String[] range={Long.toString(lower),Long.toString(now)};
        SQLiteDatabase db=data.getReadableDatabase();
        HashMap<String,Long> previous=new HashMap<>();
        // The old schema lacks reveal order for legacy reviews. They are never treated as objective hits.
        try(Cursor c=db.rawQuery("select k,at,grade,source,calibrated from (select id,k,at,grade,source,calibrated from review_log where at between ? and ? "+VISIBLE+" order by id desc limit 2048) order by id",range)){
            while(c.moveToNext()){
                String key=c.getString(0);long at=c.getLong(1);int grade=c.getInt(2);
                Long prior=previous.put(key,at);String source=c.getString(3);
                if(source==null||grade<0||grade>2)continue;
                boolean independent="SELF_REPORT".equals(source)||"DIRECT".equals(source);
                p.add(at,key,8,grade*.5);
                if(prior==null||at-prior>=DELAY)p.axes[1].add(independent?1:0);
                if(independent&&prior!=null&&at-prior>=DAY&&c.getInt(4)>0)p.axes[0].add(grade*.5);
            }
        }
        // A hint or a quick retry still exposes the answer. Restart the waiting period
        // even when that attempt cannot itself be scored.
        HashMap<String,Long> seen=new HashMap<>();
        try(Cursor c=db.rawQuery("select at,kind,k,ok,confidence,assisted from recall_trial where at between ? and ? order by id",range)){
            while(c.moveToNext()){
                int type=c.getInt(1);String key=c.getString(2);
                if(type<0||type>=4||key==null)continue;
                boolean ok=c.getInt(3)>0;long at=c.getLong(0);
                p.add(at,key,type,ok?1:0);
                Long lastAttempt=seen.put(key,at);
                if(c.getInt(5)>0){p.assisted++;continue;}
                if(lastAttempt!=null&&at-lastAttempt<DELAY){p.fastRepeat++;continue;}
                if(p.lapses.containsKey(key)&&at-p.lapses.get(key)>=DELAY){
                    p.axes[3].add(ok?1:0);p.lapses.remove(key);
                }
                if(!ok){p.lapses.put(key,at);p.failed.put(key,type);}else p.failed.remove(key);
                int level=c.getInt(4);
                if(level>=0&&level<3)p.bets[level].add(ok?1:0);
                if(type==EAR)p.axes[4].add(ok?1:0);
                if(type==CLOZE)p.axes[5].add(ok?1:0);
                p.fit.observe(type,key,at,ok);
            }
        }
        for(String id:p.recent.descendingMap().values())if(!p.kernels.contains(id)){
            p.kernels.add(id);if(p.kernels.size()==8)break;
        }
        p.recent.clear();
        for(int k=0;k<p.bets.length;k++){
            Score bucket=p.bets[k];
            p.axes[2].n+=bucket.n;
            p.axes[2].sum+=bucket.n*(1-Math.abs(bucket.value()-LEVELS[k]));
        }
        try(Cursor c=db.rawQuery("select count(distinct task),count(*),count(distinct date(at/1000,'unixepoch','localtime')) from chat_practice where at between ? and ? "+VISIBLE,range)){
            if(c.moveToFirst()){p.tasks=c.getInt(0);p.chatCount=c.getInt(1);p.chatDays=c.getInt(2);}
        }
        return p;
    }
    int recommend(){
        double best=-1;int choice=MEANING;
        for(int k=0;k<4;k++){
            double novelty=.18/Math.sqrt(1+fit.accuracy[k].n);
            double score=fit.weakness(k,"",System.currentTimeMillis())+novelty;
            if(score>best){choice=k;best=score;}
        }return choice;
    }
    double boost(String key,long now){
        State state=fit.last.get(key);
        if(state==null||now<state.last||now-state.last<DELAY)return 0;
        double recent=Math.exp(-(now-state.last)/(14d*DAY));
        return recent*(state.missed?.24+.10*fit.weakness(failed.getOrDefault(key,0),key,now):0);
    }
    // Pass the tutor an instructional preference only. Never include a score, word, or chat excerpt.
    String tutorHint(){
        if(paused||fit.count<6)return "";
        if(bets[2].n>=4&&bets[2].value()<.70)return "\n给一句能自己检查的小问题，等对方回答后再给答案。";
        int pick=-1;
        for(int k=0;k<4;k++){
            Score s=fit.accuracy[k];
            if(s.n>=3&&s.signal()<.65&&(pick<0||s.signal()<fit.accuracy[pick].signal()))pick=k;
        }
        if(pick<0)return "";
        return "\n回答当前问题后，如果合适，"+new String[]{
            "用一个短例句说明这个词的意思。","用短句示范，标出一个关键词的重音。",
            "用一个自然的俄语短句示范搭配。","邀请对方用俄语说出刚才的意思。"}[pick];
    }
    String advice(){
        if(paused)return "画像已暂停，仍然可以随手练三题。";
        if(failed.keySet().stream().anyMatch(k->k.startsWith("#")))return "闯关里有没答对的题。隔一会儿，去错题本再试试。";
        if(bets[2].n>=3&&bets[2].value()<.7)return "很确定时也有几次答错。先把答案说出口，再看选项。";
        if(axes[0].n>=4&&axes[0].value()<.6)return "隔天再想有点难。先回想昨天的词，今天少添几个新词。";
        if(exposures==0)return "先试三道小题。每次先猜自己有几分把握，再对答案。";
        if(fit.count<4)return "先在心里说出答案，再看选项。听不清的地方，可以多听几遍。";
        int mode=recommend();Score s=fit.accuracy[mode];
        if(s.n<3)return "「"+MODES[mode]+"」练得比较少，今天从这里开始。";
        return "「"+MODES[mode]+"」独立答对 "+Math.round(s.sum)+" / "+s.n+" 题。"+new String[]{
            "先说中文，再选释义。","先听一遍，再看文字。","先读完整句话，再填空。","看中文先说俄语，再核对。"}[mode];
    }
    static void reset(WordActivity a){
        long mark=System.currentTimeMillis()+1;
        a.data.getWritableDatabase().delete("recall_trial",null,null);
        a.getPreferences(0).edit().putLong(CUTOFF,mark).remove("portraitIdentity")
            .remove("portrait_explore").remove("portrait_immerse").remove("portrait_pace").apply();
        a.data.invalidatePortrait();
    }
}
