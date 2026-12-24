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
    private android.graphics.Rect checkBounds;
    private int labels,controls;
    private final java.util.Set<String> issues=new java.util.LinkedHashSet<>();
    private void measure(View v,String page){
        if(!v.isShown()||v.getVisibility()!=View.VISIBLE)return;
        if(v.isClickable())controls++;
        if(v instanceof android.widget.TextView && !(v instanceof android.widget.EditText)){
            android.widget.TextView label=(android.widget.TextView)v;
            android.text.Layout text=label.getLayout();
            if(text==null||label.length()==0)return;
            labels++;
            int h=v.getHeight()-label.getCompoundPaddingTop()-label.getCompoundPaddingBottom();
            int w=v.getWidth()-label.getCompoundPaddingLeft()-label.getCompoundPaddingRight();
            String error="";
            if(text.getHeight()>h+2)error+=" height "+text.getHeight()+"/"+h;
            for(int i=0;i<text.getLineCount();i++){
                if(text.getEllipsisCount(i)>0)error+=" ellipsis";
                if(text.getLineWidth(i)>w+3 && text.getLineMax(i)>w+3)error+=" width "+Math.round(text.getLineMax(i))+"/"+w;
            }
            if(v.getParent() instanceof android.widget.LinearLayout){
                ViewGroup parent=(ViewGroup)v.getParent();
                if(v.getRight()>parent.getWidth()+1||v.getLeft()<0||v.getBottom()>parent.getHeight()+1||v.getTop()<0)error+=" outside parent";
            }
            if(!error.isEmpty())issues.add(page+error+" "+label.getText().toString().replace('\n',' ').substring(0,Math.min(42,label.length())));
        }
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int n=0;n<g.getChildCount();n++)measure(g.getChildAt(n),page);
        }
    }
    private void picture(String id)throws Exception{
        test.waitForIdleSync();Thread.sleep(360);
        ui.main(()->{
            if(!id.equals("reader"))measure(ui.a.stage,id);
            if(id.equals("quiz")||id.equals("selected")||id.equals("retry")){
                View check=ui.find(ui.a.shell,"检查");
                android.graphics.Rect bounds=new android.graphics.Rect();
                ui.check(check!=null && check.getGlobalVisibleRect(bounds),"visible check");
                if(checkBounds!=null)ui.check(checkBounds.equals(bounds),"check moved "+checkBounds+" -> "+bounds);
                checkBounds=bounds;
                ui.check(check.isEnabled()==id.equals("selected"),"check enabled "+id);
                android.util.Log.i("WorkbenchAudit",id+" "+bounds+" enabled="+check.isEnabled());
            }
            if(id.equals("previous"))ui.check(ui.find(ui.a.shell,"回看已练词")!=null,"history status");
            ui.check(ui.a.bar.getHeight()<=ui.a.dp(44),"toolbar height");
            ui.check(ui.a.shell.findViewWithTag("workbench.status")!=null,"status");
            ui.check(ui.a.scroll.getWidth()>ui.a.dp(200),"main workspace width");
        });
        Bitmap bmp=test.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(ui.a.getExternalFilesDir(null),"eda-"+id+".png"))){
            ui.check(bmp.compress(Bitmap.CompressFormat.PNG,100,out),"screenshot");
        }finally{bmp.recycle();}
    }
    private String js(ReaderActivity reader,String script)throws Exception{
        java.util.concurrent.ArrayBlockingQueue<String> q=new java.util.concurrent.ArrayBlockingQueue<>(1);
        test.runOnMainSync(()->reader.web.evaluateJavascript(script,q::offer));
        return q.poll(5,java.util.concurrent.TimeUnit.SECONDS);
    }
    void classroom()throws Exception{
        ReaderActivity reader=(ReaderActivity)test.startActivitySync(new Intent(test.getTargetContext(),ReaderActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            for(int i=0;i<70;i++){
                if("true".equals(js(reader,"!!document.querySelector('.cue-link')")))break;
                Thread.sleep(100);
            }
            String valid="document.querySelector('#app').scrollWidth<=document.querySelector('#app').clientWidth+1";
            ui.check("true".equals(js(reader,valid+" && document.querySelector('.cue-name').getBoundingClientRect().left-document.querySelector('.cue-number').getBoundingClientRect().right>=7")),"chapter width or number gap");
            for(String id:new String[]{"reader","lesson"}){
                if(id.equals("lesson")){
                    js(reader,"document.querySelectorAll('.cue-link')[2].click()");
                    Thread.sleep(480);
                    ui.check("true".equals(js(reader,valid+" && document.querySelector('#cue2').classList.contains('current-cue') && document.querySelector('#cue2').getBoundingClientRect().top<document.querySelector('#status').getBoundingClientRect().top")),"jump to 03");
                }
                java.util.concurrent.CountDownLatch frame=new java.util.concurrent.CountDownLatch(1);
                test.runOnMainSync(()->reader.web.postVisualStateCallback(1,new android.webkit.WebView.VisualStateCallback(){
                    @Override public void onComplete(long requestId){frame.countDown();}
                }));
                ui.check(frame.await(5,java.util.concurrent.TimeUnit.SECONDS),"render timed out");
                test.waitForIdleSync();Thread.sleep(id.equals("reader")?2000:400);
                Bitmap image=test.getUiAutomation().takeScreenshot();
                int ink=0;
                for(int y=image.getHeight()/8;y<image.getHeight()*2/3;y+=3)
                    for(int x=0;x<image.getWidth();x+=3)if(android.graphics.Color.green(image.getPixel(x,y))<150)ink++;
                ui.check(ink>60,"empty classroom image "+id);
                try(FileOutputStream file=new FileOutputStream(new File(reader.getExternalFilesDir(null),"classroom-"+id+".png"))){
                    ui.check(image.compress(Bitmap.CompressFormat.PNG,100,file),"capture");
                }finally{image.recycle();}
            }
        }finally{test.runOnMainSync(reader::finish);}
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
        ui.main(()->{
            ui.click("你好！");
            ui.check(ui.find(ui.a.shell,"再试一次。")==null,"obsolete retry message");
        });picture("selected");
        ui.main(()->ui.click("检查"));picture("answer");
        for(String page:new String[]{"home","shelf","search","atlas","settings","cases","radio","puzzle","readings","memory","role_chat","portrait","life","library"}){
            ui.main(()->{if(page.equals("library"))ui.a.topics.professionalDesk();else ui.a.show(page);});
            if(page.equals("library"))Thread.sleep(1800);
            picture(page);
            if(page.equals("role_chat")){
                ui.main(()->{
                    ui.check(!ui.find(ui.a.shell,"发送").isEnabled(),"empty send");
                    ui.click("放入输入框");ui.click("放入输入框");
                    ui.check(ui.edit(ui.a.shell).getText().toString().equals("Я учу русский язык."),"single example");
                    ui.check(ui.find(ui.a.shell,"发送").isEnabled(),"send enabled");
                    ui.a.shell.findViewWithTag("chat.role.CAFE").performClick();
                    ui.check(ui.edit(ui.a.shell).length()==0,"draft leaked to cafe");
                    ui.check(ui.a.chatStatus().startsWith("咖啡店店员"),"cafe status");
                });
                picture("role_alt");
                ui.main(()->{
                    ui.a.shell.findViewWithTag("chat.role.TUTOR").performClick();
                    ui.check(ui.edit(ui.a.shell).getText().toString().equals("Я учу русский язык."),"draft restore");
                    ui.edit(ui.a.shell).setText("");
                });
            }
            if(page.equals("readings")){
                ui.main(()->ui.click("看译文和用法"));picture("translated");
                ui.main(()->ui.click("收起译文"));
            }
            if(page.equals("radio")){
                ui.main(()->{
                    View option=ui.a.shell.findViewWithTag("desk.answer.0");
                    ui.check(option!=null && option.getWidth()>=ui.a.dp(220),"listening option width");
                });
            }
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
        ui.main(()->measure(ui.a.stage,"lookup"));
        Bitmap lookup=test.getUiAutomation().takeScreenshot();
        try(FileOutputStream o=new FileOutputStream(new File(ui.a.getExternalFilesDir(null),"eda-lookup.png"))){
            lookup.compress(Bitmap.CompressFormat.PNG,100,o);
        }finally{lookup.recycle();}
        ui.main(()->{ui.a.onBackPressed();ui.a.show("settings");ui.click("课堂听读");});Thread.sleep(2400);picture("reader");
        test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        try(java.io.PrintWriter log=new java.io.PrintWriter(new File(ui.a.getExternalFilesDir(null),"layout-audit.txt"),"UTF-8")){
            log.println("labels="+labels+" clickable="+controls+" warnings="+issues.size());
            for(String issue:issues)log.println(issue);
        }
        ui.main(()->ui.a.finish());
    }
}
