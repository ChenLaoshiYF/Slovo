package studio.tingye.reader;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static studio.tingye.reader.PaperActivity.*;

/** Reading the evidence is the only interaction with a trait. Display preferences live in Settings. */
final class PortraitScreen {
    private final WordActivity a;
    private final RecallLens p;
    PortraitScreen(WordActivity activity){a=activity;p=a.data.portrait();}
    private void add(LinearLayout host,String text,int size,int color,boolean strong){
        TextView v=a.txt(text,size,color,strong);v.setLineSpacing(a.dp(3),1f);a.add(host,v,-2);
    }
    private String sample(){
        if(p.paused)return "已暂停";
        if(p.exposures==0)return "还没有练习记录";
        return p.days.size()+" 天  ·  "+p.exposures+" 次练习";
    }
    void link(LinearLayout host){
        if(!a.frosted){a.row(host,"我的粒子像",sample(),R.drawable.s_orb,()->a.show("portrait"));return;}
        LinearLayout r=a.box(false);r.setTag("portrait.link");r.setContentDescription("我的粒子像");
        a.touchAction(r,()->a.show("portrait"));
        android.graphics.drawable.GradientDrawable ink=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            new int[]{0xed003a44,0xef15354e,0xef372d66});
        ink.setCornerRadius(a.dp(23));
        r.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x66d7fffa),ink,null));
        a.pad(r,16,15,13,15);r.setMinimumHeight(a.dp(108));
        LinearLayout copy=a.box(true);
        TextView title=a.txt("我的粒子像",19,Atelier.MILK,true);title.setTextSize(19);a.add(copy,title,-2);
        a.gap(copy,8);
        TextView line=a.txt(p.exposures==0&&!p.paused?"练过的词，会在这里发光。":sample(),13,0xffb7eee8,false);
        a.add(copy,line,-2);a.gap(copy,6);
        TextView inspect=a.txt(p.paused?"了解暂停   ›":"打开画像   ›",12,0xffffda9c,true);
        a.add(copy,inspect,-2);a.wide(r,copy);
        r.addView(Atelier.image(a,Atelier.SKY),a.dp(99),a.dp(78));a.add(host,r,-2);
    }
    void show(){
        if(p.paused){
            a.section("画像已暂停","");
            LinearLayout pause=a.frosted?Journal.page(a,a.body):a.body;
            add(pause,"你的斩词进度和闯关记录还在。暂停期间，练习不会计入画像。",15,ink,false);
            a.gap(a.body,12);a.add(a.body,a.action("去设置",R.drawable.s_gear,true,()->a.show("settings")),-2);return;
        }
        LinearLayout left=a.body,right=a.secondary();
        int height=Math.round(Math.min(a.getResources().getConfiguration().screenWidthDp*(a.docked()?.445f:.94f),
            a.getResources().getConfiguration().screenHeightDp*(a.docked()?.66f:.49f)));
        height=Math.max(239,Math.min(512,height));
        ParticlePortrait art=new ParticlePortrait(a,p);
        a.add(left,art,height);
        a.gap(left,10);
        LinearLayout meta=a.box(false);a.pad(meta,5,3,5,3);
        if(a.frosted){meta.setBackground(Atelier.paper(a,0xbefffdf7,0x6bffffff,16));a.pad(meta,10,7,10,7);}
        a.wide(meta,a.txt(p.exposures==0?"初始星图":p.exposures<10?"刚刚起笔":"近 90 天",14,ink,true));
        meta.addView(a.txt(sample(),13,muted,false));a.add(left,meta,-2);
        a.gap(left,9);
        LinearLayout coach=a.frosted?Journal.page(a,left):left;
        add(coach,p.advice(),15,ink,false);a.gap(coach,10);
        LinearLayout tools=a.box(false);
        View next=a.action("回想三题",R.drawable.desk_puzzle,true,()->a.echo.open(null));
        next.setTag("portrait.echo");a.wide(tools,next);a.gap(tools,8);
        a.wide(tools,a.action("记忆曲线",R.drawable.s_curve,false,a::memoryChart));
        a.add(coach,tools,-2);
        a.section(right,"画像里的变化","点开看依据");
        LinearLayout table=a.frosted?Journal.page(a,right):right;
        if(a.frosted)a.pad(table,10,5,10,5);
        for(int i=0;i<6;i++)axis(table,i);
        a.gap(right,9);
        LinearLayout how=a.frosted?Journal.page(a,right):right;
        add(how,"这是学习行为的变化，不评判性格。次数少时，图形会缓慢变化。",13,muted,false);
        a.gap(how,8);
        a.row(how,"本机如何选题",p.fit.count+" 次独立作答  ·  "+p.assisted+" 次借助提示",R.drawable.s_orb,this::explain);
        if(!p.kernels.isEmpty()){
            a.section(how,"参与画像的词","最近练过");
            for(String k:p.kernels.subList(0,Math.min(4,p.kernels.size()))){
                Lexicon.Word w=a.data.word(k);if(w==null)continue;
                a.row(how,w.ru,a.brief(w.zh),R.drawable.s_book,()->a.open(w,"portrait"));
            }
        }
    }
    private void axis(LinearLayout host,int i){
        RecallLens.Score s=p.axes[i];LinearLayout row=a.box(false);
        a.pad(row,5,8,5,8);row.setMinimumHeight(a.dp(55));
        int[] objects={Atelier.SATURN,Atelier.CARDS,Atelier.LAMP,Atelier.REDO,Atelier.SOUND,Atelier.OPEN};
        if(a.frosted){
            row.addView(Atelier.image(a,objects[i]),a.dp(28),a.dp(28));a.gap(row,10);
        }
        LinearLayout column=a.box(true);
        add(column,RecallLens.AXES[i],14,ink,true);a.gap(column,2);
        add(column,RecallLens.VISUAL[i],12,muted,false);a.wide(row,column);
        String count=s.n==0?"":s.n+" 次  ";
        row.addView(a.txt(count,12,muted,false));
        row.addView(a.txt(s.show(),14,blue,true));a.gap(row,7);a.sym(row,R.drawable.s_arrow,muted,14);
        row.setTag("portrait.axis."+i);row.setContentDescription(RecallLens.AXES[i]+"，"+count+s.show());
        a.click(row,0,0,0,()->{
            String sum=RecallLens.BASIS[i]+"\n\n"+(s.n==0?"还没有符合条件的记录。":"有 "+s.n+" 次符合条件，当前为 "+s.show()+"。")
                +"\n"+new String[]{"明天再想想今天练过的词。","看到词先在心里说出意思，再翻卡核对。","试做回想三题，先报把握再选。","答错后等一会儿，换个场景再想一次。","在闯关里听一句俄语，先不打开原文。","试一题短句填空。"}[i];
            if(i==2)for(int j=0;j<p.bets.length;j++)if(p.bets[j].n>0)
                sum+="\n"+RecallLens.LABELS[j]+"  "+Math.round(RecallLens.LEVELS[j]*100)+"% 把握，答对 "+Math.round(p.bets[j].sum)+"/"+p.bets[j].n;
            new FeedbackDialog(a).setTitle(RecallLens.AXES[i]+"  ·  "+RecallLens.VISUAL[i]).setMessage(sum)
                .setPositiveButton("知道了",null).show();
        });
        a.add(host,row,-2);if(i!=5)a.rule(host);
    }
    private void explain(){
        String text="斩词按间隔与回想结果调整复习时间。回想三题和闯关另用一个小模型，先预测，再用本次答案更新。十分钟内重复同一题、看过提示的练习不参与训练。"
            +"\n\n"+(p.fit.scored==0?"独立作答还少，先轮换不同练法。":
            String.format(Locale.CHINA,"最近 %d 次逐题预测，误差 %.3f，按历史答对率预测的误差 %.3f。越小越好。",p.fit.scored,p.fit.error/p.fit.scored,p.fit.control/p.fit.scored))
            +"\n"+(p.fit.useful()?"模型误差更低，已参与选题。":"暂按错题、练习次数和到期时间选题。")
            +"\n\n画像最多读取近 90 天的 2048 条斩词记录和 1536 条小测记录。对话只用练习类型、天数与轮数影响外圈，不读取聊天原文。"
            +"\n对话 "+p.chatCount+" 轮  ·  "+p.tasks+" 类任务  ·  "+p.chatDays+" 天";
        new FeedbackDialog(a).setTitle("本机如何选题").setMessage(text).setPositiveButton("知道了",null).show();
    }
}
