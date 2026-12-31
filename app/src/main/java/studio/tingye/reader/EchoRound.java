package studio.tingye.reader;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;
import static studio.tingye.reader.PaperActivity.*;

/** A three-question retrieval round. Reporting confidence always precedes seeing the alternatives. */
final class EchoRound {
    private static final String[] SEED={"город","улица","метро","билет","вокзал","площадь","мост","музей","карта","поезд",
        "автобус","такси","машина","паспорт","день","книга","яблоко","вода","слово","окно","стол","море","друг","чай","дом"};
    private final WordActivity a;
    private final ArrayList<String> keys=new ArrayList<>();
    private final ArrayList<Integer> modes=new ArrayList<>();
    private final ArrayList<String> picks=new ArrayList<>();
    private final ArrayList<String> missed=new ArrayList<>();
    private int cursor,belief=-1,choice=-1,correct,usedHints;
    private long seed;
    private boolean hint,spoken;
    private String origin="desk";
    private String reason="";
    EchoRound(WordActivity a){this.a=a;}
    String origin(){return origin;}
    void save(Bundle b){
        if(!"echo".equals(a.screen))return;
        b.putStringArrayList("echo.keys",keys);b.putIntegerArrayList("echo.modes",modes);
        b.putStringArrayList("echo.options",picks);b.putStringArrayList("echo.missed",missed);
        b.putIntArray("echo.state",new int[]{cursor,belief,choice,correct,usedHints,hint?1:0,spoken?1:0});
        b.putLong("echo.seed",seed);b.putString("echo.origin",origin);b.putString("echo.reason",reason);
    }
    void restore(Bundle b){
        int[] s=b.getIntArray("echo.state");if(s==null||s.length!=7)return;
        keys.addAll(b.getStringArrayList("echo.keys"));modes.addAll(b.getIntegerArrayList("echo.modes"));
        picks.addAll(b.getStringArrayList("echo.options"));missed.addAll(b.getStringArrayList("echo.missed"));
        cursor=s[0];belief=s[1];choice=s[2];correct=s[3];usedHints=s[4];hint=s[5]!=0;spoken=s[6]!=0;
        seed=b.getLong("echo.seed");origin=b.getString("echo.origin","desk");reason=b.getString("echo.reason","");
    }
    void open(String focus){
        if(!"echo".equals(a.screen))origin=a.screen;
        cursor=correct=usedHints=0;keys.clear();modes.clear();missed.clear();seed=System.nanoTime();
        RecallLens lens=a.data.portrait();
        long now=System.currentTimeMillis();
        LinkedHashSet<String> pool=new LinkedHashSet<>();
        if(focus!=null)pool.add(focus);
        ArrayList<StudyStore.Card> studied=new ArrayList<>();
        for(StudyStore.Card c:a.data.cards.values())if(c.seen>0)studied.add(c);
        studied.sort(Comparator.<StudyStore.Card>comparingDouble(c->MemoryForecast.probability(c,now)-lens.boost(c.k,now)).thenComparingLong(c->c.due));
        for(String key:lens.failed.keySet())if(lens.boost(key,now)>0)pool.add(key);
        for(StudyStore.Card c:studied)if(c.due<=now&&pool.size()<22)pool.add(c.k);
        if(!lens.paused){
            Map<String,Double> spoken=a.data.interests();
            spoken.keySet().stream().sorted(Comparator.<String>comparingDouble(spoken::get).reversed()).limit(5).forEach(pool::add);
        }
        for(StudyStore.Card c:studied)if(pool.size()<32)pool.add(c.k);else break;
        ArrayList<String> mix=new ArrayList<>(Arrays.asList(SEED));
        Collections.shuffle(mix,new Random(seed));
        for(String k:a.lex.book(a.data.plan).words){if(pool.size()>52)break;pool.add(k);}
        pool.addAll(mix);
        int recommended=lens.recommend();
        int[] sequence={recommended,RecallLens.EAR,RecallLens.CLOZE,RecallLens.PRODUCE,RecallLens.MEANING};
        for(int mode:sequence){
            if(modes.contains(mode))continue;
            if(keys.size()>=3)break;
            List<String> candidates=new ArrayList<>(pool);
            // A deliberately requested word may be practised immediately, but never inflates a delayed score.
            for(int pass=0;pass<2;pass++){
                String best=null;double rank=-1e8;int pos=0;
                for(String k:candidates){
                    pos++;
                    if(keys.contains(k)||k.startsWith("#"))continue;
                    if(focus!=null&&keys.isEmpty()&&!k.equals(focus))continue;
                    RecallLens.State prior=lens.fit.last.get(k);
                    if(pass==0&&prior!=null&&now-prior.last<RecallLens.DELAY&&!k.equals(focus))continue;
                    Lexicon.Word w=a.data.word(k);
                    if(!safe(w)||(mode==RecallLens.CLOZE&&line(w)==null))continue;
                    StudyStore.Card c=a.data.cards.get(k);
                    double score=(c!=null&&c.seen>0?1:0)+(c!=null&&c.due<=now?2:0)+4*lens.boost(k,now)
                            +.52*lens.fit.weakness(mode,k,now)-.035*pos;
                    if(score>rank){best=k;rank=score;}
                }
                if(best!=null){keys.add(best);modes.add(mode);break;}
            }
        }
        if(keys.isEmpty()&&focus!=null){a.tip("这个词暂时没有适合的小测，先看释义和例句。");return;}
        reason=focus!=null?"从刚查的词开始":lens.fit.count<4?"换个问法，再想一次":lens.advice();
        if(keys.isEmpty()){a.tip("词库还没准备好，稍后再试。");return;}
        reset();a.show("echo");
    }
    static boolean safe(Lexicon.Word w){
        if(w==null||w.zh==null||w.ru==null||w.zh.isEmpty()||w.ru.isEmpty()||w.zh.length()>130)return false;
        return w.ru.matches("[А-Яа-яЁё́ -]{2,30}")&&w.zh.matches("(?s).*\\p{IsHan}.*");
    }
    private JSONArray line(Lexicon.Word w){
        JSONObject item=a.lex.reviewEvidence.optJSONObject(w.k);
        if(item==null||item.optBoolean("machine"))return null;
        JSONArray pair=item.optJSONArray("line");if(pair==null||pair.length()<2||pair.optString(1).isEmpty())return null;
        String text=pair.optString(0);
        if(text.length()>106||text.length()<9)return null;
        Matcher m=wordPattern(w).matcher(text);
        if(!m.find()||m.find())return null;
        return pair;
    }
    private Pattern wordPattern(Lexicon.Word w){
        return Pattern.compile("(?iu)(?<![а-яё-])"+Pattern.quote(w.ru.replace("́",""))+"(?![а-яё-])");
    }
    private String gloss(Lexicon.Word w){
        String s=w.zh.replace('\n',' ').trim();
        if(s.length()<=29)return s;
        String part=s.split("[。；;]")[0];return part.length()<33?part:part.substring(0,30)+"…";
    }
    private void reset(){
        belief=choice=-1;hint=spoken=false;picks.clear();
        if(cursor>=keys.size())return;
        String key=keys.get(cursor);picks.add(key);Random rng=new Random(seed+cursor);
        List<String> distractors=new ArrayList<>(Arrays.asList(SEED));
        Collections.shuffle(distractors,rng);
        Lexicon.Word target=a.data.word(key);
        for(String d:distractors){
            Lexicon.Word other=a.data.word(d);
            if(!safe(other)||key.equals(d)||Lexicon.key(target.ru).equals(Lexicon.key(other.ru)))continue;
            if(gloss(target).contains(gloss(other))||gloss(other).contains(gloss(target)))continue;
            picks.add(d);if(picks.size()==3)break;
        }
        Collections.shuffle(picks,rng);
    }
    private void choose(String expected,int i){
        if(choice!=-1||cursor>=keys.size()||!expected.equals(keys.get(cursor))||belief<0||i<0||i>=picks.size())return;
        choice=i;boolean ok=expected.equals(picks.get(i));if(ok)correct++;else missed.add(expected);
        if(hint)usedHints++;
        RecallLens.record(a,modes.get(cursor),expected,ok,belief,hint);
        a.show("echo");
    }
    private void act(LinearLayout host,String id,String text,int glyph,boolean emphasis,Runnable tap){
        View b=a.action(text,glyph,emphasis,tap);b.setTag("echo."+id);a.add(host,b,-2);a.gap(host,8);
    }
    private void note(LinearLayout p,String text){a.add(p,a.txt(text,14,muted,false),-2);a.gap(p,8);}
    private void cue(LinearLayout p,Lexicon.Word w,int mode){
        String[] prompts={"这个词是什么意思？","听到的词是什么意思？","哪个词能放回原句？","用俄语怎么说？"};
        a.add(p,a.txt(prompts[mode],16,ink,true),-2);a.gap(p,10);
        if(mode==RecallLens.CLOZE&&line(w)!=null){
            JSONArray pair=line(w);
            a.add(p,a.serif(wordPattern(w).matcher(pair.optString(0)).replaceFirst("______"),23,ink),-2);
            a.add(p,a.txt(pair.optString(1),15,muted,false),-2);
        }else if(mode==RecallLens.EAR){
            act(p,"play","听一遍",R.drawable.s_audio,true,()->a.voice.play(w.ru));
            act(p,"slow","慢速读音",R.drawable.s_audio,false,()->a.voice.playSlow(w.ru));
            if(!spoken){
                spoken=true;int active=cursor;
                p.post(()->{if(p.isAttachedToWindow()&&cursor==active&&"echo".equals(a.screen)&&choice<0)a.voice.play(w.ru);});
            }
        }else if(mode==RecallLens.PRODUCE)a.add(p,a.txt(gloss(w),22,ink,true),-2);
        else a.add(p,a.serif(w.ru,30,ink),-2);
    }
    void show(){
        if(keys.isEmpty()){open(null);return;}
        if(cursor>=keys.size()){summary();return;}
        String key=keys.get(cursor);int mode=modes.get(cursor);
        Lexicon.Word w=a.data.word(key);if(w==null||picks.size()<2){open(null);return;}
        LinearLayout left=a.body,right=a.secondary();
        a.section(left,RecallLens.MODES[mode],(cursor+1)+" / "+keys.size());
        LinearLayout card=a.frosted?Journal.page(a,left):left;
        cue(card,w,mode);
        if(belief<0){
            a.section(right,"先想一遍，有几分把握？","");
            LinearLayout choices=a.frosted?a.box(false):right;
            if(a.frosted){choices.setGravity(Gravity.TOP);choices.setBaselineAligned(false);}
            for(int i=0;i<3;i++){
                int level=i;
                Runnable commit=()->{
                    if(belief>=0||cursor>=keys.size()||!key.equals(keys.get(cursor)))return;
                    belief=level;a.show("echo");
                };
                if(!a.frosted){act(right,"belief."+i,RecallLens.LABELS[i],0,false,commit);continue;}
                LinearLayout button=a.box(true);
                button.setTag("echo.belief."+i);button.setContentDescription(RecallLens.LABELS[i]);
                button.setGravity(Gravity.CENTER);button.setMinimumHeight(a.dp(94));
                a.glass(button,false,commit);
                a.pad(button,4,10,4,10);
                button.addView(Atelier.image(a,new int[]{Atelier.HELP,Atelier.LAMP,Atelier.STAR}[i]),a.dp(39),a.dp(39));
                a.gap(button,7);TextView text=a.txt(RecallLens.LABELS[i],14,ink,true);
                text.setGravity(Gravity.CENTER);button.addView(text);
                if(i>0)a.gap(choices,7);
                a.wide(choices,button);
            }
            if(a.frosted){a.add(right,choices,-2);choices.post(()->{if(choices.isShown())choices.requestRectangleOnScreen(new android.graphics.Rect(0,0,choices.getWidth(),choices.getHeight()),!Atelier.motion(a));});}
            a.gap(right,14);note(right,reason);
        }else if(choice<0){
            a.section(right,"选出答案","刚才选了「"+RecallLens.LABELS[belief]+"」");
            for(int i=0;i<picks.size();i++){
                int position=i;Lexicon.Word candidate=a.data.word(picks.get(i));
                String text=mode==RecallLens.CLOZE||mode==RecallLens.PRODUCE?candidate.ru:gloss(candidate);
                if(!a.frosted)act(right,"pick."+i,text,R.drawable.s_book,false,()->choose(key,position));
                else{
                    LinearLayout answer=a.box(false);answer.setMinimumHeight(a.dp(56));
                    answer.setTag("echo.pick."+i);answer.setContentDescription(text);
                    a.glass(answer,false,()->choose(key,position));
                    a.pad(answer,12,7,14,7);
                    TextView letter=a.txt(String.valueOf((char)('A'+i)),15,blue,true);
                    letter.setGravity(Gravity.CENTER);letter.setBackground(Atelier.paper(a,0xaae2f4eb,0x74ffffff,14));
                    answer.addView(letter,a.dp(32),a.dp(32));a.gap(answer,12);
                    a.wide(answer,text.equals(candidate.ru)?a.serif(text,20,ink):a.txt(text,16,ink,false));
                    answer.addView(Atelier.image(a,Atelier.NEXT),a.dp(17),a.dp(17));
                    a.add(right,answer,-2);a.gap(right,8);
                }
            }
            a.gap(right,5);
            if(!hint)act(right,"hint","给个提示",R.drawable.s_orb,false,()->{hint=true;a.show("echo");});
            else{
                String hintText=mode==RecallLens.EAR?w.ru:(mode==RecallLens.MEANING?gloss(w).substring(0,1)+"…":w.ru.substring(0,1)+"…");
                note(right,"提示  "+hintText+"    本题不计入独立命中率。");
            }
        }else{
            boolean ok=key.equals(picks.get(choice));
            a.section(right,ok?"答对了":"再看一遍","作答前 · "+RecallLens.LABELS[belief]);
            if(!ok){
                Lexicon.Word other=a.data.word(picks.get(choice));note(right,"你选的是 "+other.ru+"  ·  "+gloss(other));
            }
            a.add(right,a.serif(w.ru,24,blue),-2);a.add(right,a.txt(gloss(w),17,ink,true),-2);a.gap(right,9);
            JSONArray line=line(w);
            if(line!=null){
                a.add(right,a.serif(line.optString(0),18,ink),-2);note(right,line.optString(1));
            }
            note(right,hint?"这次用过提示，过一会儿再试一次。":!ok&&belief==2?"刚才很确定却看错了。把它和你选的词放在一起，各说一次。":ok&&belief==0?"猜对了。再把答案遮住，试着完整说一遍。":"换成自己的例句再说一次。");
            act(right,"listen",line==null?"听发音":"听例句",R.drawable.s_audio,false,()->{
                if(line==null)a.voice.play(w.ru);else a.voice.playExtracted(line.optString(0));
            });
            LinearLayout dock=a.box(false);
            View more=a.action(cursor+1==keys.size()?"本轮回顾":"下一题",R.drawable.s_arrow,true,()->{
                if(choice<0||cursor>=keys.size()||!key.equals(keys.get(cursor)))return;cursor++;reset();a.show("echo");
            });
            more.setTag("echo.next");a.wide(dock,more);a.dock(dock);
        }
    }
    private void summary(){
        a.section("本轮回顾",correct+" / "+keys.size()+" 题答对");
        note(a.body,usedHints>0?usedHints+" 题用过提示，已单独标记。":"本轮没有用提示。");
        for(String key:keys){
            Lexicon.Word w=a.data.word(key);if(w!=null)a.row(a.body,w.ru,gloss(w),missed.contains(key)?R.drawable.s_clock:R.drawable.s_check,()->a.voice.play(w.ru));
        }
        LinearLayout side=a.secondary();
        a.section(side,"下一次","");
        note(side,a.data.portrait().advice());
        if(RecallLens.allowed(a))act(side,"portrait","看看粒子像",R.drawable.s_orb,true,()->a.show("portrait"));
        act(side,"again","再来三题",R.drawable.s_options,false,()->open(null));
        act(side,"back","返回",R.drawable.s_back,false,a::onBackPressed);
    }
}
