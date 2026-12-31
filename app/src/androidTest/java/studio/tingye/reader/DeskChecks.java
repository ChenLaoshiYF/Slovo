package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.util.concurrent.FutureTask;

final class DeskChecks {
    final Instrumentation test;
    WordActivity a;
    DeskChecks(Instrumentation test){this.test=test;}
    void check(boolean ok,String label){if(!ok)throw new AssertionError(label);android.util.Log.i("DeskChecks",label);}
    void main(Runnable run)throws Exception{FutureTask<Void> task=new FutureTask<>(run,null);test.runOnMainSync(task);task.get();}
    View find(View v,String name){
        if(name.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()) ||
           v instanceof TextView&&name.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View child=find(group.getChildAt(i),name);if(child!=null)return child;}}
        return null;
    }
    void click(String name){
        View v=find(a.shell,name);if(v==null)v=find(a.nav,name);
        while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;
        if(v==null)throw new AssertionError("missing "+name);v.performClick();
    }
    EditText edit(View v){
        if(v instanceof EditText)return (EditText)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText e=edit(g.getChildAt(i));if(e!=null)return e;}}
        return null;
    }
    void waitFor(String label)throws Exception{
        for(int i=0;i<250;i++){
            java.util.concurrent.atomic.AtomicBoolean found=new java.util.concurrent.atomic.AtomicBoolean();
            main(()->found.set(find(a.shell,label)!=null));
            if(found.get())return;
            Thread.sleep(100);
        }
        throw new AssertionError("timed out: "+label);
    }
    void topicLibrary()throws Exception{
        main(()->{
            a.show("shelf");
            check(find(a.shell,"走遍俄罗斯 1")!=null && find(a.shell,"考试专区")!=null,
                "books and selectable topic covers load in the shelf");
            check(a.lex.book("prep_junior").words.size()==88 && a.lex.book("prep_gaokao").words.size()==72
                && a.lex.book("prep_major8").words.size()==70,"three bootstrapped exam practice shelves");
            android.widget.CheckBox checkBox=(android.widget.CheckBox)find(a.shell,"勾选考试专区");
            check(!checkBox.isChecked(),"exam cover starts unchecked");
            click("勾选考试专区");
            click("只看已勾选");
            check(find(a.shell,"考试专区")!=null && find(a.shell,"专业区")==null,"checkbox filters the covers");
            click("只看已勾选");
            click("勾选考试专区");
            click("考试专区");
        });
        waitFor("B2 分级词表");
        main(()->click("B2 分级词表"));waitFor("978 条");
        main(()->click("下一页"));waitFor("第 2 / 62 页");
        main(()->click("练习这一组"));waitFor("看释义");
        main(()->click("看释义"));waitFor("加入生词本");main(()->click("下一个"));waitFor("看释义");
        main(()->{a.onBackPressed();a.onBackPressed();a.onBackPressed();click("专业区");});
        waitFor("建筑与施工");main(()->click("建筑与施工"));waitFor("несущая стена");
        main(()->click("несущая стена"));check(a.shown.zh.contains("承重墙"),"architecture sense");
        main(()->{a.onBackPressed();a.onBackPressed();a.onBackPressed();click("语法句型");});
        waitFor("格与动词搭配");main(()->click("格与动词搭配"));waitFor("Я пишу карандашом.");
        main(()->click("Я пишу карандашом."));check(a.shown.zh.contains("第五格"),"case example");
        main(()->{a.onBackPressed();a.onBackPressed();a.onBackPressed();click("地方俚语区");});
        waitFor("西伯利亚");main(()->click("西伯利亚"));waitFor("мультифора");
        main(()->click("мультифора"));check(a.shown.zh.contains("文件保护袋"),"regional sense");
        main(()->{a.onBackPressed();a.onBackPressed();a.onBackPressed();click("大词典");});
        waitFor("名词");main(()->click("名词"));waitFor("练习这一组");main(()->a.onBackPressed());
        waitFor("俄语维基词典 · 完整词目");main(()->click("俄语维基词典 · 完整词目"));waitFor("474446 条");
        main(()->{edit(a.body).setText("архитект");click("在本组查找");});waitFor("архитектор");
        main(()->click("архитектор"));check(a.shown.zh.contains("俄释"),"offline Russian article");
        java.util.ArrayList<Lexicon.Word> entries=new java.util.ArrayList<>();
        a.topics.extendSearch("теплообменник",entries);
        check(!entries.isEmpty() && entries.get(0).k.equals("теплообменник"),"search exact first");
        main(()->a.finish());
    }

    void run(String suite)throws Exception{
        a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<250&&a.data==null;i++)Thread.sleep(80);
        check(a.data!=null,"database ready");
        if(suite.equals("topics")){topicLibrary();return;}
        if(suite.equals("packs")){models();return;}
        if(suite.equals("feed")){feed();return;}
        if(suite.equals("ask")){ask();return;}
        if(suite.equals("path")){wholePath();return;}
        if(suite.equals("polish")){polish();return;}
        if(suite.equals("extras")){extras();return;}
        if(suite.equals("workbook")){workbook();return;}
        SharedPreferences prefs=a.getPreferences(0);
        int done=prefs.getInt("course.completed",0),step=prefs.getInt("course.step",0);
        int cases=prefs.getInt("desk.cursor.cases",0),puzzle=prefs.getInt("desk.cursor.puzzle",0),radio=prefs.getInt("desk.cursor.radio",0);
        try{
            prefs.edit().putInt("course.completed",0).putInt("course.step",0).putInt("desk.cursor.cases",0).putInt("desk.cursor.radio",0).putInt("desk.cursor.puzzle",0).apply();
            main(()->{
                a.show("desk");click("展开查询书框");edit(a.body).setText("город");click("查单词");
                check(a.screen.equals("search")&&a.query.equals("город"),"book search keeps query");
                a.show("desk");click("俄语闯关");click("介绍自己");check(find(a.body,"见面")!=null,"locked lesson stays on path");
                click("见面");click("早上好！");click("检查");check(find(a.shell,"再试一次。")!=null,"wrong answer can retry");
                click("你好！");click("检查");click("继续");a.onBackPressed();click("见面");check("trail.question.1".equals(a.body.getTag()),"resume exact question");
                click("看听力原文");check(find(a.body,"Доброе утро!")!=null,"listening transcript");click("早上好！");click("检查");click("继续");
                click("До завтра!");click("检查");click("继续");check(prefs.getInt("course.completed",0)==1,"first lesson unlocks second");
                click("介绍自己");check("trail.question.4".equals(a.body.getTag())&&find(a.body,"第 2 关   ·   介绍自己")!=null&&find(a.bar,"题目  1 / 3")!=null,"next lesson entered");
                a.show("desk");click("听力电台");click("查看原文");click("第三站台");click("继续");
                check(find(a.body,"下一站")!=null,"listening advances");
                a.show("desk");click("拼句台");click("Лена.");click("撤回一词");click("Меня");click("зовут");click("Лена.");click("核对");
                check(find(a.body,"拼对了。")!=null,"tile composition");click("下一句");
                a.show("desk");click("格的用法");click("врача");click("врачу");click("继续");
                check(find(a.body,"Мы живём в ___.")!=null,"case explanation and advance");
                a.show("desk");click("城市读本");click("看译文和用法");check(find(a.body,"我们站在地铁入口。从这儿可以步行到河岸。")!=null,"built-in reading");
                a.show("desk");click("俄语对话");check(edit(a.shell)!=null,"role conversation reachable");
            });
        }finally{check(prefs.edit().putInt("course.completed",done).putInt("course.step",step).putInt("desk.cursor.cases",cases).putInt("desk.cursor.radio",radio).putInt("desk.cursor.puzzle",puzzle).commit(),"saved exercise cursors");}
    }
    private void screenshot(String label)throws Exception{
        test.waitForIdleSync();Thread.sleep(350);
        android.graphics.Bitmap image=test.getUiAutomation().takeScreenshot();
        check(image!=null,"capture "+label);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new File(a.getCacheDir(),"workbook-"+label+".jpg"))){
            check(image.compress(android.graphics.Bitmap.CompressFormat.JPEG,92,out),"write "+label);
        }finally{image.recycle();}
    }
    private void dialogButton(String title)throws Exception{
        for(int i=0;i<40;i++){
            android.view.accessibility.AccessibilityNodeInfo root=test.getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(android.view.accessibility.AccessibilityNodeInfo hit:root.findAccessibilityNodeInfosByText(title)){
                if(title.contentEquals(hit.getText())&&hit.isClickable()&&hit.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("dialog button "+title);
    }
    void extras()throws Exception{
        SharedPreferences state=a.getSharedPreferences("russian-contrasts",0);
        java.util.Map<String,?> previous=state.getAll();
        org.json.JSONArray rows;
        try(java.util.Scanner scan=new java.util.Scanner(a.getAssets().open("learning-pitfalls.json"),"UTF-8")){
            rows=new org.json.JSONArray(scan.useDelimiter("\\A").next());
        }
        check(rows.length()==100,"full contrast deck");
        try{
            state.edit().clear().commit();
            main(()->{a.show("desk");click("易错辨析");});
            screenshot("errors");
            java.util.Set<String> tested=new java.util.HashSet<>();
            for(int n=0;n<100;n++){
                org.json.JSONObject row=rows.getJSONObject(n);
                String group=row.getString("group"),correct=row.getString("ru"),bad=row.getString("wrong");
                String why=row.getString("why"),title=row.getString("title");
                check(!bad.equals(correct)&&tested.add(title),"unique prompt "+title);
                if(n%10==0)main(()->click(group));
                int id=n;
                main(()->{
                    check(find(a.shell,bad)!=null&&find(a.shell,correct)!=null,"both readings");
                    click(id==0?bad:correct);
                    check(find(a.shell,why)!=null,"specific feedback");
                });
                if(n==0)screenshot("contrast");
                main(()->click(id%10==9?"完成这组":"下一题"));
            }
            main(()->{click("回练错题  ·  1");click(rows.optJSONObject(0).optString("ru"));click("完成这组");
                check(find(a.shell,"辨对了 100 / 100 处")!=null,"complete recovery");
                a.onBackPressed();click("专业词汇");});
            waitFor("电子与通信");screenshot("fields");
            main(()->{edit(a.body).setText("相控阵");click("跨专业查找");});
            waitFor("фазированная антенная решётка");screenshot("radar");
            main(()->click("练习搜索结果"));waitFor("看释义");
            main(()->click("看释义"));waitFor("加入生词本");
            main(()->a.onBackPressed());waitFor("只看重点中俄词汇");
            main(()->a.onBackPressed());waitFor("447 个重点术语");
            main(()->{a.onBackPressed();check(a.screen.equals("desk"),"profession shortcut returns to home");
                a.open(a.data.word("город"),"desk");});
            waitFor("写联想");screenshot("cue");
            int hints=0;
            for(java.util.Iterator<String> it=a.lex.reviewEvidence.keys();it.hasNext();){
                String k=it.next();
                Lexicon.Word w=a.data.word(k);
                if(w!=null&&!MemoryCue.cue(w,a.lex.reviewEvidence.optJSONObject(k)).trim().isEmpty())hints++;
            }
            check(hints==a.lex.reviewEvidence.length(),"word cues generated "+hints);
        }finally{
            SharedPreferences.Editor restore=state.edit().clear();
            for(java.util.Map.Entry<String,?> item:previous.entrySet())if(item.getValue() instanceof Integer)
                restore.putInt(item.getKey(),(Integer)item.getValue());
            restore.commit();
        }
    }

    void workbook()throws Exception{
        SharedPreferences prefs=a.getPreferences(0);
        int old=prefs.getInt("desk.cursor.cases",0), puzzle=prefs.getInt("desk.cursor.puzzle",0);
        try {
            main(()->{prefs.edit().putInt("desk.cursor.cases",0).putInt("desk.cursor.puzzle",0).apply();a.show("desk");});
            screenshot("desk");
            main(()->click("展开查询书框"));
            Thread.sleep(430);screenshot("dropdown");
            main(()->{
                check(!a.nav.isShown()&&!a.bar.isShown(),"search hides both navigation bars");
                check(find(a.shell,"关键词提示")!=null && edit(a.body).hasFocus(),"focus search input");
                edit(a.body).setText("город");
            });
            waitFor("查阅 город");
            main(()->{
                int[] pos=new int[2], box=new int[2];
                find(a.shell,"查阅 город").getLocationInWindow(pos);
                edit(a.body).getLocationInWindow(box);
                check(pos[1]<box[1],"suggestions above the keyboard field");
            });
            screenshot("suggestions");
            main(()->{click("查阅 город");check(a.screen.equals("detail"),"open suggestion");a.onBackPressed();});
            main(()->check(edit(a.body).getText().toString().equals("город"),"restore searched word"));
            main(()->edit(a.body).setText("相控阵"));
            waitFor("查阅 фазированная антенная решётка");
            main(()->{edit(a.body).setText("");click("收起查询书框");});
            main(()->click("发音入门"));waitFor("发音入门");screenshot("sound");
            main(()->{a.show("desk");click("格的用法");});test.waitForIdleSync();
            main(()->{
                View first=find(a.shell,"一格 · 主格，查看例句"),second=find(a.shell,"二格 · 属格，查看例句");
                check(first!=null&&second!=null,"case reference entry");
                PracticeGrid grid=(PracticeGrid)first.getParent();check(grid.getChildCount()==6,"all six cases");
                boolean two=grid.getWidth()>=2*a.dp(Math.round(144*Math.max(1f,a.getResources().getConfiguration().fontScale)))+a.dp(8);
                check(two?first.getTop()==second.getTop()&&second.getLeft()>first.getLeft():second.getTop()>first.getTop(),"case grid fits pane");
                check(first.getHeight()>=a.dp(36),"case touch target");
            });
            screenshot("cases");main(()->click("一格 · 主格，查看例句"));screenshot("case-example");
            dialogButton("练这个格");waitFor("У окна стоит ___.");
            main(()->{click("лампу");check(!find(a.shell,"лампу，刚才选错了").isEnabled(),"miss is marked");click("лампа");click("继续");});
            main(()->{a.show("desk");click("拼句台");click("зовут");click("Меня");click("Лена.");click("核对");
                check(find(a.shell,"移回词库：Меня")!=null,"wrong order kept");
                click("移回词库：зовут");click("移回词库：Лена.");click("зовут");click("Лена.");});
            screenshot("puzzle");
            main(()->{click("核对");check(find(a.shell,"拼对了。")!=null,"repair a single word in the sequence");a.show("home");});
            screenshot("word");
            main(()->a.open(a.data.word("город"),"search"));waitFor("一格 · 主格");
            main(()->{
                View tag=find(a.shell,"一格 · 主格");
                check(find(a.shell,"六格 · 前置格")!=null && find(a.shell,"朗读 го́роду")!=null,"noun paradigm with speech");
                android.widget.ScrollView sc=a.sideScroll.getVisibility()==View.VISIBLE?a.sideScroll:a.scroll;
                android.graphics.Rect bounds=new android.graphics.Rect(0,0,tag.getWidth(),tag.getHeight());
                sc.offsetDescendantRectToMyCoords(tag,bounds);sc.scrollTo(0,Math.max(0,bounds.top-a.dp(100)));
            });
            screenshot("noun");
            main(()->a.open(new Lexicon.Word("занимать","занимать","占用","动词"),"search"));
            waitFor("查看其余 6 个词形");
            main(()->{click("查看其余 6 个词形");check(find(a.shell,"收起词形")!=null,"verb list expanded");
                click("收起词形");check(find(a.shell,"查看其余 6 个词形")!=null,"verb list folded");a.finish();});
        }finally{check(prefs.edit().putInt("desk.cursor.cases",old).putInt("desk.cursor.puzzle",puzzle).commit(),"saved workbook cursors");}
    }
    void wholePath()throws Exception{
        SharedPreferences p=a.getPreferences(0);int old=p.getInt("course.completed",0),index=p.getInt("course.step",0);
        java.util.Scanner reader=new java.util.Scanner(a.getAssets().open("course-desk.json"),"UTF-8").useDelimiter("\\A");
        org.json.JSONArray units=new org.json.JSONObject(reader.next()).getJSONArray("units");reader.close();
        p.edit().putInt("course.completed",0).putInt("course.step",0).commit();
        try{
            main(()->{a.show("desk");click("俄语闯关");});
            for(int i=0;i<units.length();i++){
                org.json.JSONObject unit=units.getJSONObject(i);String title=unit.getString("title");
                main(()->click(title));
                for(int q=0;q<3;q++){
                    String correct=unit.getJSONArray("items").getJSONArray(q).getString(q==2?0:1);main(()->{click(correct);click("检查");click("继续");});
                }
                check(p.getInt("course.completed",0)==i+1,"passed "+title);
            }
        }finally{p.edit().putInt("course.completed",old).putInt("course.step",index).commit();}
    }
    void feed()throws Exception{
        main(()->{a.show("readings");click("从词汐网站取新篇目");});
        boolean found=false;
        for(int i=0;i<350;i++){
            if(a.getPreferences(0).getString("desk.feed","").contains("点一杯外带咖啡")){found=true;break;}
            Thread.sleep(120);
        }
        check(found,"published site articles cached on Android");
        main(()->{a.show("readings");click("点一杯外带咖啡");click("看译文和用法");check(find(a.shell,"请给我一杯外带咖啡。不用加糖。")!=null,"cached online article opens");});
    }
    void ask()throws Exception{
        SharedPreferences p=a.getPreferences(0);boolean enabled=p.getBoolean(LocalLanguageModel.ENABLED,false),cloud=p.getBoolean("roleChatCloud",false);
        String old=p.getString("desk.model","auto"),q="教我怎样用俄语问好";
        p.edit().putBoolean(LocalLanguageModel.ENABLED,true).putBoolean("roleChatCloud",false).putString("desk.model","standard").commit();
        try{
            main(()->{
                a.show("desk");
                if(find(a.body,"展开查询书框")!=null)click("展开查询书框");
                edit(a.body).setText("");
            });
            test.waitForIdleSync();Thread.sleep(450);
            main(()->{
                click("问 AI");
                check(a.screen.equals("role_chat")&&find(a.shell,"对话输入")!=null,"empty search opens tutor");
            });
            Thread.sleep(480);
            main(()->{
                View composer=find(a.shell,"对话输入");
                check(composer.hasFocus()&&composer.getTranslationY()==0f,"composer settles and receives focus");
                a.onBackPressed();
                if(find(a.body,"展开查询书框")!=null)click("展开查询书框");
                edit(a.body).setText(q);
                click("问 AI");
                EditText draft=(EditText)find(a.shell,"对话输入");
                check(a.screen.equals("role_chat")&&draft.getText().toString().equals(q)&&find(a.body,q)==null,
                    "typed question stays as an unsent draft");
                click("发送");
                check(find(a.body,q)!=null,"draft can be sent from the tutor");
            });
            java.lang.reflect.Field f=RoleChat.class.getDeclaredField("generating");f.setAccessible(true);
            java.lang.reflect.Field chat=WordActivity.class.getDeclaredField("roleChat");chat.setAccessible(true);
            for(int i=0;i<1000&&f.getBoolean(chat.get(a));i++)Thread.sleep(120);
            check(!f.getBoolean(chat.get(a)),"tutor finished generation");
            main(()->check(find(a.body,"重试")==null && find(a.body,"这句没有生成，输入已保留。可以重试或切换模型。")==null,"tutor did not show failure"));
            check(a.dictionaryAnswer("город是什么意思？").contains("город") || a.dictionaryAnswer("город是什么意思？").contains("го́род"),"dictionary answer");
            check(a.dictionaryAnswer("город的变格").contains("го́роду"),"declensions match the dictionary");
            check(a.dictionaryAnswer("город и село 有什么区别").isEmpty(),"multiword question stays with the tutor");
            check(RoleContext.lesson("TUTOR",java.util.Collections.emptyList(),"идти 的过去时").isEmpty(),"specific tense question avoids generic template");
            String example=RoleContext.dialogue("TUTOR",java.util.Collections.emptyList(),q);
            check(example.contains("Здравствуйте")&&example.contains("Привет"),"contrast formal and casual greetings");
            main(()->check(find(a.body,example)!=null,"correct example displayed in the conversation"));
            check(RoleContext.dialogue("TUTOR",java.util.Arrays.asList(q,example),"老师呢？").contains("Ивановна"),"follow-up uses previous turn");
            check(RoleContext.dialogue("STATION",java.util.Collections.emptyList(),q).isEmpty(),"roles do not share replies");
            check(RoleContext.dialogue("TUTOR",java.util.Collections.emptyList(),"问好以后如何介绍我喜欢的书").isEmpty(),"longer request stays intact");
            check(RoleContext.russianFirst("Возможный перевод реплики ученика: Привет!").isEmpty(),"reject prompt echo");
            screenshot("chat");
        }finally{p.edit().putBoolean(LocalLanguageModel.ENABLED,enabled).putBoolean("roleChatCloud",cloud).putString("desk.model",old).commit();}
    }

    void polish()throws Exception{
        main(()->{
            a.show("settings");
            check(find(a.body,"词汐官网")!=null,"settings has the public site");
            click("下载与更新");
            check(find(a.body,"前往官网下载")!=null && find(a.body,"下载加速服务")==null
                && find(a.body,"下载线路")==null,"download screen links to the public site");
            a.show("atlas");
            click("最近练过");
            check(a.screen.equals("recent")&&find(a.body,"练习记录")!=null,"recent words use a separate screen");
            a.onBackPressed();
            check(a.screen.equals("atlas"),"recent words returns to my page");
            a.show("radio");
            check(find(a.body,"慢速重听")!=null,"radio offers slow playback");
            click("查看原文");
            check(find(a.body,"收起原文")!=null,"radio transcript opens");
            check(find(a.shell,"节目单")!=null && find(a.shell,"去官网读场景短文")!=null,"radio offers episode choices and linked reading");
            a.finish();
        });
    }
    void models()throws Exception{
        String old=CourseModels.prefs(a).getString("desk.model","auto");
        try{
            try{CourseModels.install(a,new java.io.ByteArrayInputStream(new byte[]{1,2,3}),null);throw new AssertionError("invalid pack accepted");}
            catch(java.io.IOException expected){check(true,"rejected corrupt input");}
            for(CourseModels.Pack p:CourseModels.Pack.values()){
                if(!p.installed(a)){
                    File src=new File(a.getExternalFilesDir("models"),p.id+".download");
                    try(FileInputStream in=new FileInputStream(src)){check(CourseModels.install(a,in,p)==p,"validated "+p.id);}
                }
                CourseModels.prefs(a).edit().putString("desk.model",p.id).apply();
                check(CourseModels.active(a)==p,"selected "+p.id);
                long start=System.currentTimeMillis();
                String result=LocalLanguageModel.complete(a,"只用俄语回答。","请用俄语说：我今天去学校。",32);
                check(result.matches("(?s).*[А-Яа-яЁё].*"),p.id+" generated "+result+" in "+(System.currentTimeMillis()-start)+" ms");
            }
            CourseModels.prefs(a).edit().putString("desk.model","standard").apply();
            String result=LocalLanguageModel.complete(a,"Ответь по-русски.","Как поздороваться утром?",30);
            check(result.matches("(?s).*[А-Яа-яЁё].*"),"standard works after both packs");
        }finally{CourseModels.prefs(a).edit().putString("desk.model",old).apply();LocalLanguageModel.stop();}
    }
}
