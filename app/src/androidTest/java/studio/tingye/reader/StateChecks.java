package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

/** Instrumented Android windows, no test entry points in the production manifest. */
final class StateChecks {
    final Instrumentation test;
    final DeskChecks ui;
    WordActivity a;
    final String[] routes={"desk","life","errors","course","radio","puzzle","cases","readings","role_chat","home","shelf","search","atlas","portrait","memory","lab","bookwords","detail","settings","quotes","keepsakes","recent","reminder_settings","assistant","ai_translate","ai_settings","updates","credits","library"};
    StateChecks(Instrumentation test){this.test=test;ui=new DeskChecks(test);}
    void snap(String name)throws Exception{
        test.waitForIdleSync();
        Thread.sleep(105);
        Bitmap b=test.getUiAutomation().takeScreenshot();
        ui.check(b!=null,"screenshot "+name);
        int dark=0;
        for(int y=b.getHeight()/12;y<b.getHeight()/2;y+=3)
            for(int x=0;x<b.getWidth();x+=3)if(android.graphics.Color.green(b.getPixel(x,y))<160)dark++;
        ui.check(dark>26,"blank screenshot "+name);
        try(FileOutputStream f=new FileOutputStream(new File(test.getTargetContext().getExternalFilesDir(null),"s9-"+name+".png"))){
            ui.check(b.compress(Bitmap.CompressFormat.PNG,100,f),"write "+name);
        }finally{b.recycle();}
    }
    void open(String id)throws Exception{
        ui.main(()->{
            if(id.equals("detail"))a.open(a.data.word(a.lex.books.get(0).words.get(0)),"search");
            else if(id.equals("memory"))a.memoryChart();
            else if(id.equals("lab"))a.openLab("atlas");
            else if(id.equals("library"))a.topics.professionalDesk();
            else a.show(id);
        });
        test.waitForIdleSync();
        ui.main(()->ui.check(a.screen.equals(id),"open "+id+" got "+a.screen));
    }
    void bars()throws Exception{
        open("desk");
        ui.main(()->{
            a.tip("词条已保存");a.tip("已加入复习");
            ui.check(ui.find(a.shell,"词条已保存")==null,"old notice removed");
        });
        snap("notice");
        ui.main(()->{if(!a.docked())ui.click("目录");else a.shell.findViewWithTag("toggle.tree").performClick();});
        snap("collapse");
        ui.main(()->{
            if(a.docked()){
                a.shell.findViewWithTag("toggle.tree").performClick();
                a.shell.findViewWithTag("toggle.properties").performClick();
                ui.check(a.sideScroll.getVisibility()==View.GONE,"properties hidden");
            }else{
                ui.check(a.shell.getDescendantFocusability()==ViewGroup.FOCUS_BLOCK_DESCENDANTS,"modal drawer");
                a.onBackPressed();
                ui.check(a.shell.getDescendantFocusability()!=ViewGroup.FOCUS_BLOCK_DESCENDANTS,"drawer restored");
            }
        });
        snap("properties");
        ui.main(()->{
            if(a.docked()){
                a.shell.findViewWithTag("toggle.properties").performClick();
                ui.check(a.sideScroll.getVisibility()==View.VISIBLE,"properties back");
            }
            a.tip("临时提示");ui.click("设置");
            ui.check("settings".equals(a.screen) && a.shell.findViewWithTag("workbench.notice")==null,"switch clears notice");
            a.onBackPressed();
        });
        open("search");
        ui.main(()->{ui.edit(a.body).setText("qqqqqqqqqqqqqqxx");});
        Thread.sleep(900);
        Thread.sleep(800);
        ui.main(()->ui.check(a.shell.findViewWithTag("state.empty")!=null,"empty search"));
        snap("nohit");
        ui.main(()->{a.query="";a.show("role_chat");});
        test.waitForIdleSync();
        ui.main(()->{
            View send=ui.find(a.shell,"发送");
            ui.check(send!=null&&!send.isEnabled(),"no empty send");
        });
        snap("disabled");
        open("recent");snap("recent-real");
        open("keepsakes");snap("keepsakes-real");
        open("ai_translate");
        ui.main(()->ui.click("用手机翻译"));snap("missing-input");
    }
    String js(ReaderActivity r,String code)throws Exception{
        BlockingQueue<String> q=new LinkedBlockingQueue<>();
        test.runOnMainSync(()->r.web.evaluateJavascript(code,q::offer));
        return q.poll(5,TimeUnit.SECONDS);
    }
    void classroom(boolean offline)throws Exception{
        ReaderActivity r=(ReaderActivity)test.startActivitySync(new Intent(test.getTargetContext(),ReaderActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            for(int i=0;i<100 && !"true".equals(js(r,"!!document.querySelector('.cue-link')"));i++)Thread.sleep(90);
            ui.check("true".equals(js(r,"!!document.querySelector('.cue-link')")),"reader ready");
            for(String mode:offline?new String[]{"offline"}:new String[]{"empty","loading","error"}){
                if(!offline)js(r,"classroomState('"+mode+"')");
                CountDownLatch frame=new CountDownLatch(1);
                test.runOnMainSync(()->r.web.postVisualStateCallback(1,new android.webkit.WebView.VisualStateCallback(){
                    public void onComplete(long id){frame.countDown();}
                }));
                ui.check(frame.await(5,TimeUnit.SECONDS),"reader frame");
                Thread.sleep(offline?1900:480);
                if(offline)ui.check("true".equals(js(r,"document.querySelector('#status').innerText.includes('离线')")),"reader offline flag");
                snap("reader-"+mode);
            }
        }finally{test.runOnMainSync(r::finish);}
    }
    void run(String suite)throws Exception{
        boolean offline=suite.equals("offline9");
        a=ui.a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<250 && a.data==null;i++)Thread.sleep(80);
        ui.check(a.data!=null,"ready");
        try{
            if(suite.equals("bars9")){bars();return;}
            if(offline)ui.check(a.feedback.offline(),"network must be down");
            for(String route:routes){
                open(route);
                if(offline){
                    ui.main(()->{
                        ui.check(a.shell.findViewWithTag("workbench.offline").isShown(),"offline "+route);
                        for(String tag:new String[]{"updates.download","updates.notes","readings.fetch"}){
                            View cmd=a.shell.findViewWithTag(tag);
                            if(cmd!=null)ui.check(!cmd.isEnabled()&&!cmd.isFocusable(),"offline disabled "+tag);
                        }
                    });
                    snap(route+"-offline");
                }else{
                    for(String kind:new String[]{"empty","loading","error"}){
                        ui.main(()->{
                            a.feedback.showState(kind);
                        });
                        snap(route+"-"+kind);
                        ui.main(()->{
                            View state=a.shell.findViewWithTag("state.page").findViewWithTag("state."+kind);
                            ui.check(state!=null&&state.isShown()&&state.getWidth()>0,"visible "+route+" "+kind);
                            if(kind.equals("error"))state.findViewWithTag("state.action").performClick();
                            else a.feedback.restore();
                            ui.check(a.shell.findViewWithTag("state.page")==null,"restored "+route);
                        });
                    }
                }
                android.util.Log.i("StateAudit",suite+" "+route+" PASS");
            }
            classroom(offline);
        }finally{test.runOnMainSync(a::finish);}
    }
}
