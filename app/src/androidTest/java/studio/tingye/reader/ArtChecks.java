package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.*;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Screenshot and behaviour tests for the leisure theme. Only exercise an isolated AVD. */
final class ArtChecks {
    final Instrumentation test;
    final StateChecks states;
    final DeskChecks ui;
    private WordActivity a;
    final StringBuilder record=new StringBuilder();
    private final HashSet<String> errors=new LinkedHashSet<>();
    private int actions,labels,images;
    ArtChecks(Instrumentation t){test=t;states=new StateChecks(test);ui=states.ui;}
    void log(String msg){record.append(msg).append('\n');android.util.Log.i("ArtChecks",msg);}
    void ok(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private void settle()throws Exception{test.waitForIdleSync();Thread.sleep(310);test.waitForIdleSync();}
    private void click(String tag)throws Exception{
        ui.main(()->{
            View v=a.shell.findViewWithTag(tag);
            ok(v!=null&&v.isEnabled()&&v.isClickable()&&v.isShown(),"not actionable "+tag+" on "+a.screen);
            ok(v.getWidth()>0&&v.getHeight()>0,"collapsed target "+tag);
            v.performClick();
        });settle();
    }
    private void info(View v,String name){
        if(v.getVisibility()!=View.VISIBLE||v.getAlpha()<.1f)return;
        if(v.isEnabled()&&v.isClickable()&&v.isShown()){
            if(v.getWidth()<=1||v.getHeight()<=1)errors.add(name+" zero area "+v.getContentDescription()+" "+v.getTag());
            if(String.valueOf(v.getTag()).startsWith("echo.belief."))
                ok(v.getWidth()>=a.dp(48)&&v.getHeight()>=a.dp(88),"confidence key "+v.getContentDescription()+" "+v.getHeight());
        }
        if(v.isClickable()&&v.isEnabled()&&v.isShown()&&v.getWidth()>0){
            actions++;
            if(v.getBackground() instanceof GlassKey){
                ok(v.getWidth()>=a.dp(44)&&v.getHeight()>=a.dp(44),"key target "+v.getContentDescription());
                ok(v.getParent() instanceof LinearLayout,"key mounted");
            }
        }
        if(v instanceof TextView&&!(v instanceof EditText)){
            TextView t=(TextView)v;
            android.text.Layout l=t.getLayout();String text=t.getText().toString();
            if(l!=null&&text.length()>0&&t.getWidth()>0&&t.getHeight()>0){
                labels++;
                if(text.length()>30)text=text.substring(0,30);
                int available=t.getWidth()-t.getCompoundPaddingLeft()-t.getCompoundPaddingRight();
                for(int line=0;line<l.getLineCount();line++){
                    if(l.getEllipsisCount(line)>0)errors.add(name+" ellipsis ["+text+"]");
                    else if(l.getLineMax(line)>available+a.dp(2))errors.add(name+" width ["+text+"] delta="+Math.round(l.getLineMax(line)-available));
                }
                if(t.getMaxLines()>0&&t.getLineCount()>t.getMaxLines()||l.getHeight()>t.getHeight()-t.getCompoundPaddingTop()-t.getCompoundPaddingBottom()+a.dp(3))
                    errors.add(name+" height ["+text+"]");
            }
        }
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            if("compact.action".equals(g.getTag())&&g.getChildCount()>0&&g.getWidth()>0){
                int left=Integer.MAX_VALUE,right=0;
                for(int k=0;k<g.getChildCount();k++){
                    View c=g.getChildAt(k);if(c.getVisibility()!=View.VISIBLE||c.getWidth()==0)continue;
                    left=Math.min(left,c.getLeft());right=Math.max(right,c.getRight());
                }
                if(right!=0&&Math.abs(g.getWidth()-left-right)>a.dp(3))
                    errors.add(name+" action centre ["+g.getContentDescription()+"] delta="+Math.abs(g.getWidth()-left-right));
            }
            for(int k=0;k<g.getChildCount();k++)info(g.getChildAt(k),name);
        }
    }
    private void snap(String name)throws Exception{
        settle();
        ui.main(()->{
            ok(a.shell.findViewWithTag("state.error")==null,"Unexpected page error "+name);
            info(a.shell,name);
        });
        Bitmap b=test.getUiAutomation().takeScreenshot();
        ok(b!=null,"capture "+name);
        try(FileOutputStream f=new FileOutputStream(new File(a.getExternalFilesDir(null),"art16-"+name+".png"))){
            ok(b.compress(Bitmap.CompressFormat.PNG,100,f),"png "+name);images++;
        }finally{b.recycle();}
    }
    private void pages()throws Exception{
        log("VIEWPORT "+a.getResources().getConfiguration().screenWidthDp+"x"+a.getResources().getConfiguration().screenHeightDp+"dp");
        for(String route:states.routes){
            states.open(route);
            if("updates".equals(route)||"detail".equals(route))Thread.sleep(500);
            snap(route);log("WINDOW "+route+" OK");
            if(route.equals("desk")&&a.docked())ui.main(()->{
                android.graphics.Rect nav=new android.graphics.Rect(),panel=new android.graphics.Rect();
                ok(a.nav.getGlobalVisibleRect(nav)&&a.workspace.getGlobalVisibleRect(panel)&&nav.top>=panel.bottom,"tablet tabs outside both scroll areas");
                for(int k:new int[]{0,2,4}){
                    View v=a.shell.findViewWithTag("soundcheck."+k);
                    ok(v!=null&&v.getHeight()>=a.dp(48),"phoneme target");
                }
                log("Wide: both scroll areas clear of the dock, three phoneme keys >=48dp");
            });
            if(route.equals("settings"))states.checkMark();
            if(route.equals("desk")||route.equals("settings")||route.equals("shelf")||route.equals("portrait")||route.equals("detail")){
                ui.main(()->{a.scroll.fullScroll(View.FOCUS_DOWN);if(a.sideScroll.isShown())a.sideScroll.fullScroll(View.FOCUS_DOWN);});
                snap(route+"-end");
            }
        }
        ui.main(()->a.show("desk"));
        click("echo.start");snap("echo");
        ui.main(()->{a.show("home");if(ui.find(a.shell,"看选项")!=null) ui.click("看选项");});
        snap("options");
        ui.main(()->{if(ui.find(a.shell,"看释义")!=null)ui.click("看释义");});snap("definition");
        ui.main(()->{View prev=ui.find(a.shell,"上一词");if(prev!=null&&prev.isEnabled())ui.click("上一词");});snap("previous");
        ui.main(()->{a.show("search");a.searchBox.setText("занимает");});
        Thread.sleep(950);snap("lookup");
        ui.main(()->{a.show("desk");a.texts.open("desk","Мы читаем книгу. Она живёт в Москве.");});
        Thread.sleep(450);snap("reader");
    }
    private void statistical(){
        SQLiteDatabase db=a.data.getWritableDatabase();
        long base=System.currentTimeMillis()-4*RecallLens.DAY;
        long now=System.currentTimeMillis();
        SharedPreferences prefs=a.getPreferences(0);
        db.beginTransaction();
        try{
            db.delete("review_log",null,null);db.delete("recall_trial",null,null);
            db.delete("chat_practice",null,null);db.delete("portrait_private",null,null);
            RecallLens empty=RecallLens.load(a.data,prefs,now);
            ok(empty.exposures==0&&empty.fit.count==0&&empty.axes[0].n==0,"no virtual samples");
            String insert="insert into review_log(k,at,grade,half,next_due,book,source,calibrated) values(?,?,?,1,?,'fixture',?,1)";
            db.execSQL(insert,new Object[]{"город",base,0,base,"DIRECT"});
            db.execSQL(insert,new Object[]{"город",base+RecallLens.DAY,2,base,"DIRECT"});
            db.execSQL(insert,new Object[]{"метро",base+3,1,base,"CHOICE"});
            db.execSQL("insert into portrait_private(started,ended) values(?,?)",new Object[]{base+25,base+1000});
            db.execSQL(insert,new Object[]{"улица",base+200,1,base,"DIRECT"});
            db.execSQL("insert into chat_practice(task,words,at) values('phrase','[]',?),('grammar','[]',?)",new Object[]{base+80,base+2000});
            String trial="insert into recall_trial(at,kind,k,ok,confidence,assisted) values(?,?,?,?,?,?)";
            db.execSQL(trial,new Object[]{base+1,1,"окно",0,2,0});
            db.execSQL(trial,new Object[]{base+10,1,"окно",1,2,0});
            db.execSQL(trial,new Object[]{base+50000,1,"вода",1,2,1});
            db.execSQL(trial,new Object[]{base+RecallLens.DELAY+1000,1,"окно",1,0,0});
            db.execSQL(trial,new Object[]{base+1001,2,"дом",1,1,0});
            RecallLens p=RecallLens.load(a.data,prefs,now);
            ok(p.exposures==8&&p.chatCount==1&&p.chatDays==1,"excluded private interval");
            ok(p.axes[0].n==1&&p.axes[0].value()==1d&&p.axes[1].n==3,"independent recall");
            ok(p.axes[2].n==3&&p.axes[3].n==1&&p.axes[3].value()==1d,"confidence and recovery");
            ok(p.axes[4].n==2&&p.axes[4].value()==.5&&p.axes[5].n==1,"objective responses");
            ok(p.fit.count==3&&p.fastRepeat==1&&p.assisted==1&&!p.fit.useful(),"no leakage");
            db.execSQL(trial,new Object[]{base+51000,1,"вода",1,2,0});
            RecallLens hinted=RecallLens.load(a.data,prefs,now);
            ok(hinted.fit.count==3&&hinted.fastRepeat==2,"immediate answer after hint excluded");
            ok(hinted.tutorHint().isEmpty(),"no preference on sparse data");
            for(int z=0;z<6;z++)db.execSQL(trial,new Object[]{base+52000+z,2,"#fixture"+z,0,1,0});
            RecallLens coached=RecallLens.load(a.data,prefs,now);
            ok(coached.tutorHint().contains("搭配")&&!coached.tutorHint().contains("#"),"aggregate prompt only");
            coached.paused=true;
            ok(coached.tutorHint().isEmpty(),"no coaching in private mode");
            db.delete("recall_trial","k like '#fixture%'",null);
            ok(!p.kernels.contains("улица")&&p.kernels.get(0).equals("город"),"latest visible review first");
            float[] before=ParticlePortrait.encode(p);
            db.execSQL(trial,new Object[]{now-500,0,"письмо",0,0,0});
            RecallLens next=RecallLens.load(a.data,prefs,now);
            ok(next.boost("письмо",now)==0&&next.boost("письмо",now+RecallLens.DELAY)>.2,"recovery cooldown");
            ok(Math.abs(before[8]-ParticlePortrait.encode(next)[8])<.21,"continuous portrait");
            ok(Arrays.equals(ParticlePortrait.encode(next),ParticlePortrait.encode(RecallLens.load(a.data,prefs,now))),"repeatability");
            RecallLens.Online fit=new RecallLens.Online(),mean=new RecallLens.Online();
            for(int i=0;i<240;i++){
                String id="задание"+i;
                double prior=fit.prediction(i%4,id,base+i);
                ok(prior==fit.observe(i%4,id,base+i,i%4>1),"prediction precedes outcome");
                mean.observe(0,"дом"+(i+1000),base+i*700000L,i%2==0);
            }
            ok(fit.useful()&&!mean.useful(),"error gate differentiates fixtures");
            log("FIXTURE six axes, pause interval, cooldown, no leakage, prior prediction, model gate OK");
            log(String.format(Locale.US,"Synthetic only. Patterned Brier %.4f baseline %.4f. Alternating %.4f baseline %.4f.",fit.error/fit.scored,fit.control/fit.scored,mean.error/mean.scored,mean.control/mean.scored));
        }finally{db.endTransaction();a.data.invalidatePortrait();}
    }

    @SuppressWarnings({"unchecked","rawtypes"})
    private void teacher()throws Exception{
        RoleChat chat=new RoleChat(a);
        try{
            Class kind=Class.forName("studio.tingye.reader.RoleChat$Role");
            java.lang.reflect.Method method=RoleChat.class.getDeclaredMethod("reply",kind,boolean.class,CloudAi.Provider.class,List.class,String.class);
            method.setAccessible(true);
            String intro="我不知道怎么用俄语介绍自己";
            Map<String,ArrayList<String>> turns=new HashMap<>();
            for(String[] item:new String[][]{
                {"HOTEL",intro,"бронь"},{"GUIDE",intro,"впервые"},{"STATION",intro,"билет"},
                {"CAFE",intro,"заказ"},{"STUDENT",intro,"курсе"},{"EXAM",intro,"университете"},
                {"EDITOR",intro,"изучаю"},{"TUTOR",intro,"Меня зовут"},{"TUTOR","Меня зовут Борис.","откуда"},
                {"TUTOR","Я из Китая.","городе"},{"TUTOR","Я студент и я учиться русский язык.","учу"},
                {"TUTOR","聊聊天气","погода"},{"TUTOR","那明天呢？","завтра"},
                {"HOTEL","Меня зовут Борис.","паспорт"}}){
                ArrayList<String> history=turns.computeIfAbsent(item[0],k->new ArrayList<>());
                String s=(String)method.invoke(chat,Enum.valueOf(kind,item[0]),false,null,history,item[1]);
                log(item[0]+" · "+item[1]+" → "+s.replace('\n',' '));
                ok(s.matches("(?s)^[А-Яа-яЁё].*")&&s.contains(item[2]),item[0]+" "+item[1]+" answer "+s);
                history.add(item[1]);history.add(s);
            }
        }finally{chat.close();}
        log("14 bundled role-route checks OK (includes guided responses)");
    }
    private ParticlePortrait portrait()throws Exception{
        final ParticlePortrait[] ref=new ParticlePortrait[1];
        ui.main(()->{
            a.scroll.scrollTo(0,0);
            ParticlePortrait v=a.shell.findViewWithTag("portrait.field");
            ok(v!=null,"missing particle rendering");
            for(int i=0;i<6;i++)ok(a.shell.findViewWithTag("portrait.axis."+i)!=null,"axis "+i);
            ref[0]=v;
        });
        for(int k=0;k<50&&ref[0].activeFrames()<1;k++)Thread.sleep(90);
        return ref[0];
    }
    private void animated(String name,ParticlePortrait v,boolean paused)throws Exception{
        settle();
        AuroraRenderer gl=v.renderer;
        ok(gl!=null&&gl.isAlive()&&gl.frames>0,name+" GL");
        long start=SystemClock.elapsedRealtime();
        int f=gl.frames;Thread.sleep(1350);
        long elapsed=SystemClock.elapsedRealtime()-start;
        int delta=gl.frames-f;
        if(paused)ok(delta==0,name+" held");else ok(delta>=5,name+" motion");
        log(name+" actual swaps="+delta+" in "+elapsed+"ms thread="+gl.getName());
        snap(name);
    }
    private long count(){return DatabaseUtils.queryNumEntries(a.data.getReadableDatabase(),"recall_trial");}
    private long touchStart;
    private void touch(float index,float offset,int action)throws Exception{
        ui.main(()->{
            LiquidDock rail=(LiquidDock)a.nav;
            float y=rail.getHeight()*.5f+offset;
            float x=rail.getPaddingLeft()+(rail.getWidth()-rail.getPaddingLeft()-rail.getPaddingRight())*(index+.5f)/5;
            long now=SystemClock.uptimeMillis();
            if(action==MotionEvent.ACTION_DOWN)touchStart=now;
            MotionEvent m=MotionEvent.obtain(touchStart,now,action,x,y,0);
            try{rail.dispatchTouchEvent(m);}finally{m.recycle();}
        });
    }
    private void slideTest()throws Exception{
        snap("dock-top");
        touch(0,0,MotionEvent.ACTION_DOWN);touch(2.42f,0,MotionEvent.ACTION_MOVE);
        ok(Math.abs(((LiquidDock)a.nav).positionNow()-2.42f)<.03,"follows drag");
        ok(((LiquidDock)a.nav).litTab()==2&&a.screen.equals("desk"),"live colour without navigation");
        snap("dock-finger");
        touch(2.42f,0,MotionEvent.ACTION_CANCEL);settle();
        ok(a.screen.equals("desk")&&((LiquidDock)a.nav).positionNow()==0&&((LiquidDock)a.nav).litTab()==0,"cancel stays");
        touch(3,0,MotionEvent.ACTION_DOWN);
        ok(((LiquidDock)a.nav).litTab()==3&&a.screen.equals("desk"),"light under finger");
        touch(3,0,MotionEvent.ACTION_CANCEL);settle();
        ok(((LiquidDock)a.nav).litTab()==0&&a.screen.equals("desk"),"cancel preview");
        touch(0,0,MotionEvent.ACTION_DOWN);touch(.04f,-a.dp(36),MotionEvent.ACTION_MOVE);touch(2,0,MotionEvent.ACTION_UP);settle();
        ok(a.screen.equals("desk"),"vertical excursion stays");
        touch(0,0,MotionEvent.ACTION_DOWN);touch(1.5f,0,MotionEvent.ACTION_MOVE);touch(2,0,MotionEvent.ACTION_MOVE);
        touch(2,0,MotionEvent.ACTION_UP);
        ok(a.screen.equals("shelf")&&Math.abs(((LiquidDock)a.nav).positionNow()-2)<.03,"hand-off does not replay");
        settle();click("tab.desk");
        ui.main(()->a.scroll.fullScroll(View.FOCUS_DOWN));snap("dock-scroll");
        click("tab.desk");ok(a.scroll.getScrollY()==0,"reselect top");
        log("Liquid dock drag, hand-off, vertical escape, cancellation and reselect passed");
    }
    private void scenes()throws Exception{
        android.graphics.Bitmap testImage=android.graphics.Bitmap.createBitmap(192,96,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas field=new android.graphics.Canvas(testImage);
        field.drawColor(0xff132e38);
        android.graphics.Paint testBrush=new android.graphics.Paint();testBrush.setColor(0xffefede1);
        field.drawRect(96,0,192,96,testBrush);
        LakeLayers control=LakeLayers.fallback(testImage,true);
        int far=control.far.getPixel(84,48)&255, near=control.near.getPixel(84,48)&255;
        ok((control.far.getPixel(10,48)&255)==56&&far>=56&&near>far&&near<200,"software Gaussian transition");
        ok(control.near.getPixel(190,48)==0xffefede1&&control.near.getWidth()==192,"no edge tint or resize");
        control.near.recycle();control.far.recycle();
        log("CPU fallback checks passed (clamped edges, two different blur depths and native resolution)");
        String[] photos=a.getAssets().list("scenery");
        int n=photos.length;
        ok(n>=51,"landscapes");
        for(long seed=7;seed<12;seed++){
            ArrayDeque<String> last=new ArrayDeque<>();Set<String> seen=new HashSet<>();
            String[] reverse=photos.clone();Collections.reverse(Arrays.asList(reverse));
            for(int k=0;k<4*n;k++){
                if(k%n==0)seen.clear();
                String id=SceneryDeck.at(photos,seed,k);
                ok(seen.add(id)&&!last.contains(id),"no repeated image in cycle or near boundary");
                ok(id.equals(SceneryDeck.at(reverse,seed,k)),"state survives directory reorder");
                if(last.size()>=8)last.removeFirst();last.addLast(id);
            }
        }
        for(String id:photos){
            BitmapFactory.Options probe=new BitmapFactory.Options();probe.inJustDecodeBounds=true;
            try(InputStream stream=a.getAssets().open("scenery/"+id+"/photo.webp")){BitmapFactory.decodeStream(stream,null,probe);}
            ok(probe.outWidth>=1080&&probe.outHeight>=2160,"scenery resolution");
        }
        log(n+" full-resolution sources, 5 seeds, 4 complete cycles, boundary and restore PASS");
        SharedPreferences prefs=a.getPreferences(0);
        int start=prefs.getInt(FrostPane.LAST_SCENE,0);
        String id=a.frost.activePhoto;
        ui.main(()->a.show("home"));settle();
        ui.main(()->{a.nextStudyScenery();a.nextStudyScenery();});
        for(int k=0;k<130&&prefs.getInt(FrostPane.LAST_SCENE,0)<start+2;k++)Thread.sleep(80);
        Thread.sleep(770);
        ok(prefs.getInt(FrostPane.LAST_SCENE,0)==start+2&&!Objects.equals(id,a.frost.activePhoto),"deferred turn");
        snap("next-landscape");
        ui.main(()->{a.scroll.fullScroll(View.FOCUS_DOWN);});snap("lake-scroll");
        ui.main(()->{
            prefs.edit().putBoolean(Atelier.STILL,true).apply();a.nextStudyScenery();
        });
        Thread.sleep(600);ok(prefs.getInt(FrostPane.LAST_SCENE,0)==start+2,"motion setting");
        log("Rapid double change, stable scroll, still mode PASS");
    }
    private void controls()throws Exception{
        SharedPreferences prefs=a.getPreferences(0);
        prefs.edit().putBoolean("topic.onlySelected",false).putBoolean("topic.selected.exam",false).putBoolean("topic.selected.grammar",false).apply();
        ui.main(()->a.show("shelf"));settle();
        ui.main(()->{
            CheckBox choice=(CheckBox)ui.find(a.shell,"勾选考试专区");
            ok(choice!=null&&!choice.isChecked(),"topic check");
            ok(choice.getWidth()>=a.dp(48)&&choice.getHeight()>=a.dp(48),"checkbox hit area");
            choice.performClick();
            ok(choice.isChecked()&&prefs.getBoolean("topic.selected.exam",false),"saved topic");
            a.scroll.fullScroll(View.FOCUS_DOWN);
            if(a.sideScroll.isShown())a.sideScroll.fullScroll(View.FOCUS_DOWN);
        });snap("marked");
        ui.main(()->{
            ui.click("只看已勾选");
            ok(ui.find(a.shell,"勾选考试专区")!=null&&ui.find(a.shell,"勾选语法句型")==null,"filters");
            ui.click("勾选考试专区");
            ok(ui.find(a.shell,"勾选考试专区")==null,"unmarked");
            ui.click("只看已勾选");
            a.show("settings");
        });settle();
        ui.main(()->{
            View title=ui.find(a.shell,"暂停学习画像");
            ViewGroup row=(ViewGroup)title.getParent().getParent();
            Switch s=(Switch)row.getChildAt(row.getChildCount()-1);
            ok(!s.isChecked()&&s.getWidth()>=a.dp(48)&&s.getHeight()>=a.dp(48),"setting hit area");
            ok(s.getTrackDrawable().getIntrinsicWidth()>=a.dp(46),"visible switch track");
            s.performClick();ok(s.isChecked()&&!RecallLens.allowed(a),"pause on");
            row.performClick();ok(!s.isChecked()&&RecallLens.allowed(a),"resume by row");
            ui.click("减少动态效果");
        });settle();
        ui.main(()->{
            View label=ui.find(a.shell,"减少动态效果");
            ViewGroup row=(ViewGroup)label.getParent().getParent();
            Switch toggle=(Switch)row.getChildAt(row.getChildCount()-1);
            ok(toggle.isChecked(),"reduce motion on");
            row.requestRectangleOnScreen(new Rect(0,0,row.getWidth(),row.getHeight()),true);
        });settle();
        ui.main(()->{
            View label=ui.find(a.shell,"减少动态效果");Rect r=new Rect();
            ok(label.getGlobalVisibleRect(r)&&r.height()>=label.getHeight()-1,"toggle visible");
        });snap("switch");
        ui.main(()->ui.click("减少动态效果"));
        log("Native checkbox, 48dp hit areas, filter add/remove, switch thumb and row PASS");
        ui.main(()->{a.query="";a.show("search");});settle();
        ui.main(()->{
            View clear=a.shell.findViewWithTag("lookup.clear");
            ok(clear!=null&&clear.getVisibility()==View.GONE,"empty query must have no delete control");
            ok(a.searchBox.getHeight()>=a.dp(48),"lookup entry hit area");
            a.searchBox.setText("занимает");
        });settle();
        ui.main(()->{
            View clear=a.shell.findViewWithTag("lookup.clear");
            ok(clear.isShown()&&clear.getWidth()>=a.dp(48)&&clear.getHeight()>=a.dp(48),"lookup clear hit area");
            clear.performClick();
            ok(clear.getVisibility()==View.GONE&&a.searchBox.length()==0&&a.query.isEmpty(),"remove query and hide control");
            a.hideKeys();
        });
        log("Empty/filled/cleared lookup states and touch targets PASS");
    }
    private void interact()throws Exception{
        ui.main(()->statistical());
        states.open("desk");settle();
        ui.main(()->{
            ok(a.frosted&&a.nav instanceof LiquidDock,"liquid navigation");
            ok(a.frost.sheets!=null&&a.frost.sheets.apertures>0,"geometry clipping");
            if(Build.VERSION.SDK_INT<31){
                android.graphics.drawable.BitmapDrawable far=(android.graphics.drawable.BitmapDrawable)((android.widget.ImageView)a.findViewById(android.R.id.content).findViewWithTag("glass.plane")).getDrawable();
                android.graphics.drawable.BitmapDrawable near=(android.graphics.drawable.BitmapDrawable)a.frost.sheets.over.getDrawable();
                ok(a.frost.activePhoto!=null&&far!=null&&near!=null&&near.getBitmap()!=far.getBitmap(),"legacy optical layer");
                ok(far.getBitmap().getHeight()==2160&&near.getBitmap().getHeight()==2160,"source-size blurs");
                log("Legacy viewport shooting through separate 2160px planes OK");
            }
            ok(a.nav.getChildCount()==5,"five tabs");
            int width=a.nav.getChildAt(0).getWidth();
            for(int i=0;i<5;i++){
                View target=a.nav.getChildAt(i);
                ok(target.getHeight()>=a.dp(48)&&Math.abs(target.getWidth()-width)<=1,"even dock touch targets");
            }
        });
        click("tab.home");
        ui.main(()->{
            for(String label:new String[]{"看选项","看释义","我认识"}){
                View button=ui.find(a.shell,label);
                ok(button!=null&&button.getBackground() instanceof GlassKey,"glass key "+label);
            }
        });
        click("tab.atlas");click("portrait.link");
        ParticlePortrait v=portrait();
        animated("normal-motion",v,false);
        AuroraRenderer renderer=v.renderer;
        ui.main(()->{a.scroll.fullScroll(View.FOCUS_DOWN);});
        settle();
        if(!v.getLocalVisibleRect(new Rect())){
            int prior=renderer.frames;
            Thread.sleep(330);ok(renderer.frames==prior,"hidden portrait still");
            ui.main(()->a.scroll.scrollTo(0,0));settle();ok(renderer.frames>prior,"resume");
            log("offscreen still and resume PASS");
        }
        ui.main(()->{a.show("settings");ui.click("粒子高画质");a.show("portrait");});
        v=portrait();renderer.join(1800);ok(!renderer.isAlive(),"previous EGL exited");
        animated("detail-motion",v,false);
        ui.main(()->{
            a.getPreferences(0).edit().putBoolean(Atelier.STILL,true).apply();
            a.show("portrait");
        });
        v=portrait();animated("reduce-motion",v,true);
        for(int i=0;i<6;i++){
            final int index=i;
            ui.main(()->{
                View cell=a.shell.findViewWithTag("portrait.axis."+index);
                cell.requestRectangleOnScreen(new Rect(0,0,cell.getWidth(),cell.getHeight()),true);
                cell.performClick();
            });
            settle();
            ok(!a.getWindow().getDecorView().hasWindowFocus(),"opened axis "+i);
            if(i==2)snap("confidence-note");
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            settle();
            ok(a.screen.equals("portrait")&&a.getWindow().getDecorView().hasWindowFocus(),"closed axis "+i);
        }
        long start=count();
        click("portrait.echo");
        for(int i=0;i<3;i++){
            if(i==0)snap("belief");
            click("echo.belief."+i);
            if(i==1){click("echo.hint");snap("hint");}
            final int pos=i;
            ui.main(()->{
                View option=a.shell.findViewWithTag("echo.pick."+pos);
                ok(option!=null&&option.isEnabled()&&option.isClickable(),"pick");
                option.performClick();option.performClick();
                ok(count()==start+pos+1,"duplicate response prevented");
            });
            if(i==0)snap("echo-result");
            click("echo.next");
        }
        snap("echo-summary");click("echo.portrait");portrait();snap("updated");
        ui.main(()->{
            a.show("settings");ui.click("暂停学习画像");
            ok(!RecallLens.allowed(a),"pause");
            RecallLens.record(a,1,"задача",true,2,false);
            ok(count()==start+3,"pause prevents write");
            a.show("portrait");ok(a.shell.findViewWithTag("portrait.field")==null,"private");
        });
        snap("paused");
        ui.main(()->{
            a.show("settings");ui.click("暂停学习画像");ok(RecallLens.allowed(a),"resume");
            ui.click("轻量玻璃");a.show("desk");
        });
        snap("simple");
        ui.main(()->{a.show("settings");ui.click("工程灰阶");a.show("desk");ok(!a.frosted,"reader theme");});
        snap("reader-mode");
        ui.main(()->{a.show("settings");ui.click("工程灰阶");a.show("desk");ok(a.frosted,"back to glass");});
        log("EGL shutdown, 6 axis dialogs, 3 questions, hint, repeat tap, pause, glass and compact switches PASS");
    }
    String run(String suite)throws Exception{
        a=ui.a=states.a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for(int i=0;i<220&&a.data==null;i++)Thread.sleep(80);
        ok(a.data!=null,"Ready");
        try(EvidenceGuard guard=new EvidenceGuard(a)){
            ui.main(()->{
                a.getPreferences(0).edit().putBoolean(FrostPane.KEY,true).putBoolean(RecallLens.PAUSE,false).putBoolean(ParticlePortrait.HIGH_QUALITY,false)
                    .putBoolean(Atelier.STILL,false).putBoolean("glass.simple",false).apply();
                a.show("desk");
            });
            for(int i=0;i<80&&!states.planeReady();i++)Thread.sleep(110);
            if("art16-pages".equals(suite))pages();
            else if("art16-teacher".equals(suite))teacher();
            else if("art16-dock".equals(suite))slideTest();
            else if("art16-scenes".equals(suite))scenes();
            else if("art16-controls".equals(suite))controls();
            else interact();
            log("SCANNED images="+images+" action nodes="+actions+" text nodes="+labels+" findings="+errors.size());
            for(String error:errors)log("REVIEW "+error);
            ok(errors.isEmpty(),"Layout findings "+errors);
            return record.toString();
        }finally{ui.main(()->a.finish());}
    }
}
