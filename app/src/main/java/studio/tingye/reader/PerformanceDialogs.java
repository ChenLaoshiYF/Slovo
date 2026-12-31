package studio.tingye.reader;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import java.util.concurrent.ExecutorService;

/** Keeps the hardware menus separate from provider credentials. */
final class PerformanceDialogs {
    private final WordActivity a;
    private final ExecutorService requests;
    private int generation;
    PerformanceDialogs(WordActivity screen,ExecutorService queue){a=screen;requests=queue;}
    private SharedPreferences prefs(){return CourseModels.prefs(a);}
    void leave(){generation++;}
    void rows(){
        CourseModels.Pack pack=LocalLanguageModel.translationPack(a);
        String label=pack==null?"内置模型":pack.label;
        a.row(a.body,"整句翻译",prefs().getBoolean(LocalLanguageModel.LARGE_TRANSLATION,true)?"按性能选择 · "+label:"只用内置模型",
                R.drawable.s_gear,this::translationMenu);
        a.row(a.body,"本机推理",EnginePolicy.status(a),R.drawable.s_gear,this::performanceMenu);
        a.row(a.body,"相近表达",prefs().getBoolean("examples.enabled",true)?ExampleAcceleration.status(a):"已关闭",
                R.drawable.s_search,this::exampleMenu);
    }
    private void translationMenu(){
        boolean active=prefs().getBoolean(LocalLanguageModel.LARGE_TRANSLATION,true);
        new FeedbackDialog(a).setTitle("整句翻译")
            .setMessage("先查本机词典和句型。其他句子可跟随对话档位，用已安装的千问 3（1.7B 或 4B）。内存紧张、设备升温或省电时用内置模型。此选项不会下载文件。")
            .setPositiveButton(active?"只用内置模型":"按性能选择",(d,index)->{
                prefs().edit().putBoolean(LocalLanguageModel.LARGE_TRANSLATION,!active).apply();
                a.show("ai_settings");
            }).setNegativeButton("返回",null).show();
    }
    private void performanceMenu(){
        new FeedbackDialog(a).setTitle("本机推理")
            .setSingleChoiceItems(EnginePolicy.TITLES,EnginePolicy.position(a),(d,i)->{
                if(i<0||i>=EnginePolicy.MODES.length)return;
                d.dismiss();
                prefs().edit().putString(EnginePolicy.MODE,EnginePolicy.MODES[i]).apply();
                LocalLanguageModel.stop();
                a.show("ai_settings");
            }).setNeutralButton("性能与测速",(d,i)->readyToMeasure())
              .setNegativeButton("关闭",null).show();
    }
    private void readyToMeasure(){
        String why=EnginePolicy.reason(a,396705472L);
        boolean enabled=LocalLanguageModel.enabled(prefs());
        String message=EnginePolicy.details(a);
        if(!enabled)message+="\n请先启用手机 AI。";
        else if(why.isEmpty())message+="\n首次准备模型可能需要约 400 MB 存储空间。";
        FeedbackDialog dialog=new FeedbackDialog(a);
        dialog.setTitle("设备性能").setMessage(message).setNegativeButton("返回",null);
        if(enabled&&why.isEmpty())dialog.setPositiveButton("开始测速",(d,i)->measure(false));
        dialog.show();
    }
    private void exampleMenu(){
        boolean enabled=prefs().getBoolean("examples.enabled",true);
        String last=ExampleAcceleration.report(a);
        String why=ExampleAcceleration.reason(a);
        FeedbackDialog d=new FeedbackDialog(a);
        String text="在本机查找意思相近的例句，支持听读、摘录和精读。关闭后仍可查看词典例句。";
        if(enabled)text+="\n\n"+(!last.isEmpty()?last+"\n":"")+
            (why.isEmpty()?"专用加速器的结果通过核对且快至少 10% 时才启用。":why);
        d.setTitle("相近表达").setMessage(text).setNegativeButton("返回",null);
        d.setNeutralButton(enabled?"关闭联想":"启用联想",(dialog,index)->{
            prefs().edit().putBoolean("examples.enabled",!enabled).apply();
            if(enabled){ExampleModel.trim();ExampleAcceleration.stop();}
            a.show("ai_settings");
        });
        if(enabled&&why.isEmpty())d.setPositiveButton("检测性能",(dialog,index)->measure(true));
        d.show();
    }
    private void measure(boolean examples){
        int id=++generation;
        int ticket=EnginePerformance.ticket();
        AlertDialog dialog=new FeedbackDialog(a).setTitle("本机测速")
              .setMessage(examples?"正在核对检索结果和耗时…":"准备内置模型…")
              .setNegativeButton("停止",(d,i)->d.cancel()).create();
        dialog.setOnCancelListener(d->{
            if(id==generation){
                generation++;
                if(examples)ExampleAcceleration.stop();else LocalLanguageModel.cancel();
            }
        });
        dialog.show();
        requests.execute(()->{
            String text;
            try{
                text=examples?ExampleAcceleration.calibrate(a.getApplicationContext()):
                     EnginePerformance.calibrate(a.getApplicationContext(),ticket,s->a.runOnUiThread(()->{
                        if(id==generation&&dialog.isShowing())dialog.setMessage(s);
                     }));
            }catch(java.io.IOException|RuntimeException|LinkageError|OutOfMemoryError e){
                if(examples)ExampleAcceleration.disable(a);else EnginePolicy.failed(a);
                text="测速未完成，已使用 CPU。";
            }
            final String value=text;
            a.runOnUiThread(()->{
                if(dialog.isShowing())dialog.dismiss();
                if(id!=generation||a.isDestroyed()||a.isFinishing()||!a.screen.equals("ai_settings"))return;
                a.show("ai_settings");
                FeedbackDialog d=new FeedbackDialog(a);
                d.setTitle(examples?"例句检索":"测速结果").setMessage(value);
                if(examples&&!ExampleAcceleration.status(a).startsWith("CPU"))
                    d.setNeutralButton("只用 CPU",(dlg,i)->{ExampleAcceleration.disable(a);a.show("ai_settings");});
                d.setPositiveButton("完成",null).show();
            });
        });
    }
}
