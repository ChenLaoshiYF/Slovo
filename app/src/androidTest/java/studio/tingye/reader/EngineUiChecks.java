package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.graphics.Rect;

/** Uses real dialogs and the visible query field on a disposable emulator. */
final class EngineUiChecks {
    final Instrumentation test;
    final StateChecks capture;
    final DeskChecks ui;
    WordActivity a;
    EngineUiChecks(Instrumentation i){test=i;capture=new StateChecks(i);ui=capture.ui;}
    void waitNode(String label,boolean press)throws Exception{
        for(int n=0;n<120;n++){
            AccessibilityNodeInfo root=test.getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(AccessibilityNodeInfo hit:root.findAccessibilityNodeInfosByText(label)){
                if(!label.contentEquals(hit.getText())||!hit.isVisibleToUser())continue;
                if(!press)return;
                AccessibilityNodeInfo v=hit;
                for(int k=0;k<4&&v!=null;k++,v=v.getParent()){
                    if(v.isClickable()&&v.isEnabled()&&v.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                        Thread.sleep(380);return;
                    }
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("missing dialog control "+label);
    }
    void click(String name)throws Exception{ui.main(()->ui.click(name));Thread.sleep(350);}
    void snap(String id)throws Exception{Thread.sleep(420);capture.snap("engine-"+id);}
    void query(String q)throws Exception{
        ui.main(()->a.texts.intercept(new Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT,q)));
        ui.waitFor("相近表达");
        ui.main(()->{
            ui.check(ui.find(a.shell,"暂无内容")==null,"matched examples must replace empty state");
            View text=ui.find(a.shell,"相近表达");
            text.requestRectangleOnScreen(new Rect(0,0,text.getWidth(),a.dp(240)),true);
        });
    }
    String run()throws Exception{
        a=capture.a=ui.a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int k=0;k<250&&a.data==null;k++)Thread.sleep(100);
        ui.waitFor("文本精读");
        ui.main(()->a.show("ai_settings"));
        ui.waitFor("本机推理");
        snap("01-settings");
        click("整句翻译");waitNode("只用内置模型",true);
        ui.check(!a.getPreferences(0).getBoolean(LocalLanguageModel.LARGE_TRANSLATION,true),"base");
        click("整句翻译");waitNode("按性能选择",true);
        ui.check(a.getPreferences(0).getBoolean(LocalLanguageModel.LARGE_TRANSLATION,false),"larger");
        click("本机推理");waitNode("实测择优",false);snap("02-modes");
        waitNode("性能与测速",true);waitNode("设备性能",false);snap("03-info");waitNode("返回",true);
        click("本机推理");waitNode("只用 CPU",true);
        ui.check(EnginePolicy.mode(a).equals(EnginePolicy.CPU),"force CPU");
        click("本机推理");waitNode("实测择优",true);
        ui.check(EnginePolicy.mode(a).equals(EnginePolicy.AUTO),"auto");
        click("相近表达");waitNode("关闭联想",false);snap("04-example-control");
        waitNode("关闭联想",true);
        ui.check(!a.getPreferences(0).getBoolean("examples.enabled",true),"disable");
        click("相近表达");waitNode("启用联想",true);
        ui.check(a.getPreferences(0).getBoolean("examples.enabled",false),"enable");
        if(ExampleAcceleration.reason(a).isEmpty()){
            click("相近表达");waitNode("检测性能",true);waitNode("例句检索",false);
            snap("05-example-status");waitNode("完成",true);
        }
        ui.main(()->a.show("desk"));
        query("怎么去火车站");
        ui.waitFor("句型提示");
        ui.main(()->{
            View text=ui.find(a.shell,"句型提示");
            text.requestRectangleOnScreen(new Rect(0,0,text.getWidth(),a.dp(380)),true);
        });
        snap("06-example-zh");
        ui.main(()->{a.searchBox.setText("查错查错");a.searchBox.setText("想坐火车去莫斯科");});
        Thread.sleep(980);ui.waitFor("相近表达");
        ui.main(()->{
            View tag=ui.find(a.shell,"相近表达");
            tag.requestRectangleOnScreen(new Rect(0,0,tag.getWidth(),a.dp(260)),true);
        });
        snap("07-replaced");
        ui.main(()->{a.searchBox.setText("我想去银行");a.show("desk");});
        Thread.sleep(440);
        ui.main(()->ui.check(ui.find(a.shell,"相近表达")==null,"stale async results"));
        ui.main(()->a.finish());
        return "engine choices, hardware test, enable/disable, related results, generation guard";
    }
}
