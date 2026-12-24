package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.*;
import java.io.*;

/** Capture the actual Android window, including system bars. No prerequisite course progress. */
final class WorkbenchChecks {
    private final Instrumentation test;
    private final DeskChecks ui;
    WorkbenchChecks(Instrumentation t){test=t;ui=new DeskChecks(t);}
    private void picture(String id)throws Exception{
        test.waitForIdleSync();Thread.sleep(360);
        ui.main(()->{
            ui.check(ui.a.bar.getHeight()<=ui.a.dp(44),"toolbar height");
            ui.check(ui.a.shell.findViewWithTag("workbench.status")!=null,"status");
            ui.check(ui.a.scroll.getWidth()>ui.a.dp(200),"main workspace width");
        });
        Bitmap bmp=test.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(ui.a.getExternalFilesDir(null),"eda-"+id+".png"))){
            ui.check(bmp.compress(Bitmap.CompressFormat.PNG,100,out),"screenshot");
        }finally{bmp.recycle();}
    }
    void run()throws Exception{
        ui.a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<250&&ui.a.data==null;i++)Thread.sleep(80);
        ui.check(ui.a.data!=null,"app started");
        ui.main(()->ui.a.show("desk"));picture("desk");
        if(!ui.a.docked()){
            ui.main(()->ui.click("目录"));picture("drawer");ui.main(()->ui.a.onBackPressed());
        }
        ui.main(()->ui.a.shell.findViewWithTag("desk.route").performClick());picture("course");
        ui.main(()->ui.click("第 1 章，起步一   见面与出行"));
        ui.main(()->ui.a.shell.findViewWithTag("trail.level.0").performClick());picture("quiz");
        ui.main(()->{ui.click("早上好！");ui.click("检查");});picture("retry");
        ui.main(()->ui.click("你好！"));picture("selected");
        ui.main(()->ui.click("检查"));picture("answer");
        for(String page:new String[]{"home","shelf","search","atlas","settings","cases","radio","puzzle","readings","memory","role_chat","portrait","life","library"}){
            ui.main(()->{if(page.equals("library"))ui.a.topics.professionalDesk();else ui.a.show(page);});
            if(page.equals("library"))Thread.sleep(1800);
            picture(page);
        }
        ui.main(()->ui.a.open(ui.a.data.word(ui.a.lex.books.get(0).words.get(0)),"search"));picture("detail");
        ui.main(()->{
            View cell=ui.find(ui.a.shell,"一格 · 主格");
            if(cell!=null){
                android.graphics.Rect rc=new android.graphics.Rect();
                cell.getDrawingRect(rc);
                if(!ui.a.docked()){
                    ui.a.body.offsetDescendantRectToMyCoords(cell,rc);
                    ui.a.scroll.scrollTo(0,Math.max(0,rc.top-ui.a.dp(64)));
                }
            }
        });picture("paradigm");
        ui.main(()->{ui.a.listBook=ui.a.lex.books.get(0).k;ui.a.show("bookwords");});picture("bookwords");
        ui.main(()->ui.a.show("home"));
        boolean[] hasPrevious={false};
        ui.main(()->{
            View last=ui.a.shell.findViewWithTag("review.previous.0");
            if(last!=null){last.performClick();hasPrevious[0]=true;}
        });
        if(hasPrevious[0]){
            picture("previous");
            ui.main(()->ui.click("返回当前词"));
        }
        ui.main(()->ui.click("看选项"));picture("options");
        ui.main(()->ui.click("看释义"));picture("definition");
        ui.main(()->{ui.a.show("cases");ui.click("一格 · 主格，查看例句");});picture("case-example");
        test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        test.waitForIdleSync();
        ui.main(()->{ui.a.show("radio");ui.click("查看原文");});picture("transcript");
        ui.main(()->{ui.a.show("settings");ui.click("每日新词");});picture("daily");
        test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);test.waitForIdleSync();
        ui.main(()->ui.a.show("quotes"));picture("quotes");
        ui.main(()->{ui.a.show("desk");ui.click("展开查询书框");ui.edit(ui.a.body).setText("город");});
        Thread.sleep(800);
        Bitmap lookup=test.getUiAutomation().takeScreenshot();
        try(FileOutputStream o=new FileOutputStream(new File(ui.a.getExternalFilesDir(null),"eda-lookup.png"))){
            lookup.compress(Bitmap.CompressFormat.PNG,100,o);
        }finally{lookup.recycle();}
        ui.main(()->{ui.a.onBackPressed();ui.a.show("settings");ui.click("课堂听读");});Thread.sleep(2400);picture("reader");
        test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        ui.main(()->ui.a.finish());
    }
}
