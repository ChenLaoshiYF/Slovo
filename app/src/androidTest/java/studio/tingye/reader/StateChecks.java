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
        if(!name.startsWith("reader-")){
            CountDownLatch commit=new CountDownLatch(1);
            ui.main(()->{
                View surface=a.getWindow().getDecorView();
                if(android.os.Build.VERSION.SDK_INT>=29 && surface.isHardwareAccelerated()){
                    surface.getViewTreeObserver().registerFrameCommitCallback(commit::countDown);
                }else{
                    surface.postOnAnimation(()->surface.postOnAnimation(commit::countDown));
                }
                surface.invalidate();
            });
            ui.check(commit.await(5,TimeUnit.SECONDS),"no frame "+name);
        }
        Thread.sleep(145);
        Bitmap b=null;
        // Under renderer load WebView may commit the DOM before its surface reaches the display.
        // Retry blank frames only, never a layout or pixel mismatch.
        long deadline=android.os.SystemClock.uptimeMillis()+(name.startsWith("reader-")?5000:0);
        do {
            b=test.getUiAutomation().takeScreenshot();
            ui.check(b!=null,"screenshot "+name);
            int dark=0;
            for(int y=b.getHeight()/12;y<b.getHeight()/2;y+=3)
                for(int x=0;x<b.getWidth();x+=3)if(android.graphics.Color.green(b.getPixel(x,y))<160)dark++;
            if(dark>26)break;
            b.recycle(); b=null;
            if(!name.startsWith("reader-"))break;
            android.util.Log.i("StateAudit","waiting for WebView surface "+name);
            Thread.sleep(180);
        }while(android.os.SystemClock.uptimeMillis()<deadline);
        ui.check(b!=null,"blank screenshot "+name);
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
        if(id.equals("detail"))ui.waitFor("继续学习");
        if(id.equals("library")){
            // The offline catalog is opened on a worker thread. A frame commit alone can still be the loading view.
            ui.waitFor("建筑与施工");
            test.waitForIdleSync();
            ui.main(()->ui.check(ui.find(a.shell,"正在读取")==null,"catalog not ready"));
            android.util.Log.i("StateAudit","library grid ready");
        }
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
        boolean[] empty={false};
        long searchLimit=android.os.SystemClock.uptimeMillis()+10000;
        do{
            ui.main(()->{
                View state=a.shell.findViewWithTag("state.empty");
                empty[0]=state!=null&&state.isShown()&&state.getWidth()>0;
            });
            if(!empty[0])Thread.sleep(120);
        }while(!empty[0] && android.os.SystemClock.uptimeMillis()<searchLimit);
        ui.check(empty[0],"empty search timed out");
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
    void classroom(boolean offline,boolean normal)throws Exception{
        ReaderActivity r=(ReaderActivity)test.startActivitySync(new Intent(test.getTargetContext(),ReaderActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            for(int i=0;i<100 && !"true".equals(js(r,"!!document.querySelector('.cue-link')"));i++)Thread.sleep(90);
            ui.check("true".equals(js(r,"!!document.querySelector('.cue-link')")),"reader ready");
            for(String mode:normal?new String[]{"normal"}:offline?new String[]{"offline"}:new String[]{"empty","loading","error"}){
                if(!offline && !normal){
                    String label=mode.equals("empty")?"暂无课程":mode.equals("error")?"课程未打开":"正在读取课程";
                    ui.check("true".equals(js(r,"classroomState('"+mode+"');document.body.innerText.includes('"+label+"')")),"reader "+mode);
                }
                CountDownLatch frame=new CountDownLatch(1);
                test.runOnMainSync(()->r.web.postVisualStateCallback(1,new android.webkit.WebView.VisualStateCallback(){
                    public void onComplete(long id){frame.countDown();}
                }));
                ui.check(frame.await(5,TimeUnit.SECONDS),"reader frame");
                Thread.sleep(offline||normal?1900:850);
                if(offline)ui.check("true".equals(js(r,"document.querySelector('#status').innerText.includes('离线')")),"reader offline flag");
                snap("reader-"+mode);
            }
        }finally{test.runOnMainSync(r::finish);}
    }
    void checkMark()throws Exception{
        ui.main(()->{
            View mark=a.shell.findViewWithTag("settings.logo");
            ui.check(mark!=null&&mark.isShown()&&mark.getWidth()>=a.dp(40)&&mark.getWidth()==mark.getHeight(),"settings brand size");
        });
        android.graphics.drawable.Drawable launcher=a.getPackageManager().getApplicationIcon(a.getApplicationInfo());
        for(int px:new int[]{36,48,96}){
            Bitmap b=Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888);
            launcher.setBounds(0,0,px,px);
            launcher.draw(new android.graphics.Canvas(b));
            android.graphics.Rect bounds=new android.graphics.Rect();
            for(int y=0;y<px;y++)for(int x=0;x<px;x++){
                int p=b.getPixel(x,y);
                if(android.graphics.Color.alpha(p)>160&&android.graphics.Color.red(p)>180&&android.graphics.Color.green(p)>165)bounds.union(x,y,x+1,y+1);
            }
            ui.check(bounds.width()>=px*.55 && bounds.height()>=px*.62 && bounds.width()<=px*.72 && bounds.height()<=px*.89 &&
                Math.abs(bounds.exactCenterX()-px/2f)<=px*.07 &&
                Math.abs(bounds.exactCenterY()-px/2f)<=px*.07,"launcher glyph "+px+" "+bounds);
            try(FileOutputStream f=new FileOutputStream(new File(a.getExternalFilesDir(null),"s9-icon"+px+".png"))){
                ui.check(b.compress(Bitmap.CompressFormat.PNG,100,f),"icon");
            }finally{b.recycle();}
        }
    }
    private void pages(boolean glass)throws Exception{
        if(glass){
            open("settings");
            ui.main(()->ui.click("工程灰阶"));
            for(int i=0;i<150 && !Boolean.TRUE.equals(planeReady());i++)Thread.sleep(100);
            ui.check(planeReady(),"glass not ready");
        }
        for(String route:routes){
            open(route);
            if(route.equals("settings")&&!glass)checkMark();
            ui.main(()->{
                boolean frosted=glass;
                View bg=a.findViewById(android.R.id.content).findViewWithTag("glass.plane");
                ui.check(bg!=null && bg.isShown()==frosted && a.frosted==frosted,"theme "+route);
                if(frosted)ui.check(a.bar.getHeight()<=a.dp(56)&&a.bar.isShown(),"glass title "+route);
                else ui.check(a.bar.getHeight()<=a.dp(44)&&a.shell.findViewWithTag("workbench.status").isShown(),"chrome "+route);
                ui.check(a.shell.findViewWithTag("state.error")==null,"error loading "+route);
            });
            snap(route+(glass?"-glass":"-normal"));
        }
        if(glass){
            open("settings");
            ui.main(()->ui.click("工程灰阶"));
            ui.check(!a.frosted,"reset theme");
            // The test runner immediately kills the process. Wait for pending apply() to drain.
            ui.check(a.getPreferences(0).edit().commit(),"theme disk flush");
            ui.check(!a.getPreferences(0).getBoolean(FrostPane.KEY,true),"persistent theme reset");
            test.waitForIdleSync();
        }else classroom(false,true);
    }
    boolean planeReady()throws Exception{
        boolean[] ok={false};
        ui.main(()->{
            ImageView v=a.findViewById(android.R.id.content).findViewWithTag("glass.plane");
            ok[0]=v!=null&&v.isShown()&&v.getDrawable()!=null;
        });
        return ok[0];
    }
    void run(String suite)throws Exception{
        boolean offline=suite.equals("offline9");
        a=ui.a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<250 && a.data==null;i++)Thread.sleep(80);
        ui.check(a.data!=null,"ready");
        try{
            if(suite.equals("pages10")||suite.equals("glass10")){pages(suite.equals("glass10"));return;}
            if(suite.equals("themeReset10")){
                ui.check(!FrostPane.enabled(a)&&!a.frosted,"theme reset in new process");
                return;
            }
            if(suite.equals("themeFirst10")||suite.equals("themeReturn10")||suite.equals("themeOn10")){
                boolean first=suite.equals("themeFirst10"), turnOn=suite.equals("themeOn10");
                ui.check(a.getPreferences(0).contains(FrostPane.KEY)!=first,"unexpected stored choice");
                open("desk");
                if(!turnOn){
                    for(int i=0;i<150&&!planeReady();i++)Thread.sleep(100);
                    ui.check(planeReady()&&a.frosted&&FrostPane.enabled(a),"missing glass on launch");
                    snap(first?"first-glass":"return-glass");
                }else ui.check(!a.frosted&&!FrostPane.enabled(a),"gray restart");
                open("settings");
                ui.main(()->ui.click("工程灰阶"));
                ui.check(a.getPreferences(0).edit().commit(),"flush choice");
                ui.check(a.frosted==turnOn&&FrostPane.enabled(a)==turnOn,"gray toggle");
                if(!turnOn)snap(first?"first-gray":"return-gray");
                return;
            }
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
                            Workbench.refresh(a);
                            TextView label=a.shell.findViewWithTag("workbench.status");
                            String expected=kind.equals("empty")?"暂无内容":kind.equals("loading")?"读取中":"读取失败";
                            ui.check(expected.contentEquals(label.getText()),"stale status "+route+"/"+kind);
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
            classroom(offline,false);
        }finally{test.runOnMainSync(a::finish);}
    }
}
