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
    void run(String suite)throws Exception{
        a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<250&&a.data==null;i++)Thread.sleep(80);
        check(a.data!=null,"database ready");
        if(suite.equals("packs")){models();return;}
        if(suite.equals("feed")){feed();return;}
        if(suite.equals("ask")){ask();return;}
        if(suite.equals("path")){wholePath();return;}
        SharedPreferences prefs=a.getPreferences(0);
        int done=prefs.getInt("course.completed",0),step=prefs.getInt("course.step",0);
        int cases=prefs.getInt("desk.cursor.cases",0),puzzle=prefs.getInt("desk.cursor.puzzle",0),radio=prefs.getInt("desk.cursor.radio",0);
        try{
            prefs.edit().putInt("course.completed",0).putInt("course.step",0).putInt("desk.cursor.cases",0).putInt("desk.cursor.radio",0).putInt("desk.cursor.puzzle",0).apply();
            main(()->{
                a.show("desk");click("展开查询书框");edit(a.body).setText("город");click("查单词");
                check(a.screen.equals("search")&&a.query.equals("город"),"book search keeps query");
                a.show("desk");click("中文学俄语");click("介绍自己");check(find(a.body,"见面")!=null,"locked lesson stays on path");
                click("见面");click("早上好！");check(find(a.shell,"再试一次。")!=null,"wrong answer can retry");
                click("你好！");click("继续");a.onBackPressed();click("见面");check(find(a.body,"见面  ·  2/3")!=null,"resume exact question");
                click("看听力原文");check(find(a.body,"Доброе утро!")!=null,"listening transcript");click("早上好！");click("继续");
                click("До завтра!");click("继续");check(prefs.getInt("course.completed",0)==1,"first lesson unlocks second");
                click("介绍自己");check(find(a.body,"介绍自己  ·  1/3")!=null,"next lesson entered");
                a.show("desk");click("听力电台");click("查看原文");click("第三站台");click("继续");
                check(find(a.body,"下一站")!=null,"listening advances");
                a.show("desk");click("拼句台");click("Лена.");click("撤回一词");click("Меня");click("зовут");click("Лена.");click("核对");
                check(find(a.body,"拼对了。")!=null,"tile composition");click("下一句");
                a.show("desk");click("格的用法");click("врача");click("врачу");click("继续");
                check(find(a.body,"Мы живём в ___ .")!=null,"case explanation and advance");
                a.show("desk");click("城市读本");click("看译文和用法");check(find(a.body,"我们站在地铁入口。从这儿可以步行到河岸。")!=null,"built-in reading");
                a.show("desk");click("俄语对话");check(edit(a.shell)!=null,"role conversation reachable");
            });
        }finally{prefs.edit().putInt("course.completed",done).putInt("course.step",step).putInt("desk.cursor.cases",cases).putInt("desk.cursor.radio",radio).putInt("desk.cursor.puzzle",puzzle).apply();}
    }
    void wholePath()throws Exception{
        SharedPreferences p=a.getPreferences(0);int old=p.getInt("course.completed",0),index=p.getInt("course.step",0);
        java.util.Scanner reader=new java.util.Scanner(a.getAssets().open("course-desk.json"),"UTF-8").useDelimiter("\\A");
        org.json.JSONArray units=new org.json.JSONObject(reader.next()).getJSONArray("units");reader.close();
        p.edit().putInt("course.completed",0).putInt("course.step",0).commit();
        try{
            main(()->{a.show("desk");click("中文学俄语");});
            for(int i=0;i<units.length();i++){
                org.json.JSONObject unit=units.getJSONObject(i);String title=unit.getString("title");
                main(()->click(title));
                for(int q=0;q<3;q++){
                    String correct=unit.getJSONArray("items").getJSONArray(q).getString(q==2?0:1);main(()->{click(correct);click("继续");});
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
            main(()->{a.show("desk");if(find(a.body,"展开查询书框")!=null)click("展开查询书框");edit(a.body).setText(q);click("问 AI");check(a.screen.equals("role_chat")&&find(a.body,q)!=null,"typed question sent to tutor");});
            java.lang.reflect.Field f=RoleChat.class.getDeclaredField("generating");f.setAccessible(true);
            java.lang.reflect.Field chat=WordActivity.class.getDeclaredField("roleChat");chat.setAccessible(true);
            for(int i=0;i<1000&&f.getBoolean(chat.get(a));i++)Thread.sleep(120);
            check(!f.getBoolean(chat.get(a)),"tutor finished generation");
            main(()->check(find(a.body,"重试")==null,"tutor did not show failure"));
        }finally{p.edit().putBoolean(LocalLanguageModel.ENABLED,enabled).putBoolean("roleChatCloud",cloud).putString("desk.model",old).commit();}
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
