package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.FutureTask;

/** Check the actual Android layout tree at the current window size and font scale. */
final class InterfaceAudit {
  private final Instrumentation test;
  private WordActivity a;
  private int controls;
  private final StringBuilder centers=new StringBuilder("page,index,dxPx,dyPx,widthPx,heightPx\n");
  InterfaceAudit(Instrumentation test){this.test=test;}
  private void main(Runnable task) throws Exception {
    FutureTask<Void> result=new FutureTask<>(task,null);
    test.runOnMainSync(result);
    result.get();
  }
  void keyboardOnly() throws Exception {
    a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    for(int i=0;i<250 && a.data==null;i++)Thread.sleep(80);
    keyboard();
  }
  void run() throws Exception {
    a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    for(int i=0;i<100 && a.data==null;i++)Thread.sleep(100);
    for(String page:new String[]{"desk","life","errors","course","radio","puzzle","cases","readings","role_chat","home","shelf","search","atlas","portrait","memory","lab","bookwords","detail",
        "settings","quotes","keepsakes","recent","reminder_settings","assistant","ai_translate","ai_settings","updates","credits"}){
      main(()->{
        switch(page){
          case "detail":a.open(a.data.word(a.lex.books.get(0).words.get(0)),"search");break;
          case "memory":a.memoryChart();break;
          case "lab":a.openLab("atlas");break;
          default:a.show(page);
        }
      });
      test.waitForIdleSync();Thread.sleep(350);
      main(()->{if(!page.equals(a.screen))throw new AssertionError("expected "+page+" got "+a.screen);
        inspect(a.shell,page);if(a.nav.isShown())inspect(a.nav,page);});
      if(page.equals("shelf"))capture("shelf");
      if(page.equals("home")){
        main(()->{
          View reveal=described(a.shell,"看释义");
          if(reveal==null)throw new AssertionError("review card did not open");
          reveal.performClick();
        });
        test.waitForIdleSync();Thread.sleep(650);
        main(()->{
          if(described(a.shell,"朗读例句")==null || !containsText(a.shell,"IPA  "))
            throw new AssertionError("missing pronunciation or example on revealed card "+a.quizKey);
          View meaning=a.shell.findViewWithTag("review.translation");Rect visible=new Rect();
          if(meaning==null || !meaning.getGlobalVisibleRect(visible) || visible.height()<meaning.getHeight()-2)
            throw new AssertionError("example translation is below the fold");
          inspect(a.shell,"revealed review");
        });
        capture("review");
        boolean[] personal={false};
        main(()->{
          android.database.sqlite.SQLiteDatabase db=a.data.getWritableDatabase();db.beginTransaction();
          try {
            String previous=a.quizKey;a.grade(previous,2);
            if(a.data.session.active()){
              if(previous.equals(a.quizKey) || described(a.shell,"朗读例句")!=null)
                throw new AssertionError("stale example on next card");
              a.reveal(4);
              personal[0]=!a.lex.reviewEvidence.has(a.quizKey);
              if(!personal[0]&&described(a.shell,"朗读例句")==null)throw new AssertionError("missing built-in example "+a.quizKey);
            }
          }finally{db.endTransaction();}
        });
        if(personal[0]){
          boolean[] ready={false};
          for(int tries=0;tries<60&&!ready[0];tries++){Thread.sleep(80);main(()->ready[0]=described(a.shell,"朗读例句")!=null||described(a.shell,"请俄语老师举例")!=null);}
          if(!ready[0])throw new AssertionError("personal word has no example or tutor action");
        }
      }
    }
    try(java.io.FileWriter writer=new java.io.FileWriter(new java.io.File(a.getExternalFilesDir(null),"centers.csv"))){
      writer.write(centers.toString());
    }
    android.util.Log.i("SlovoChecks","LAYOUT tested 28 screens, "+controls+" measured buttons");
    roles();
    keyboard();
  }
  // The professional desk opens through a controller and the reader uses a WebView.
  // Neither is a simple show(route) destination in the primary native panel pass.
  void secondaryPanels() throws Exception {
    a=(WordActivity)test.startActivitySync(new Intent(test.getTargetContext(),WordActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    for(int i=0;i<200 && a.data==null;i++)Thread.sleep(90);
    main(()->a.topics.professionalDesk());
    test.waitForIdleSync();Thread.sleep(1800);
    main(()->{
      if(!"library".equals(a.screen))throw new AssertionError("professional page missing");
      inspect(a.shell,"library");
      if(a.nav.isShown())inspect(a.nav,"library");
    });
    if(controls==0)throw new AssertionError("unmeasured professional controls");
    StateChecks readerChecks=new StateChecks(test);
    ReaderActivity reader=(ReaderActivity)test.startActivitySync(new Intent(test.getTargetContext(),ReaderActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    try {
      boolean ready=false;
      for(int i=0;i<100;i++){
        if("true".equals(readerChecks.js(reader,"!!document.querySelector('.cue-link')"))){ready=true;break;}
        Thread.sleep(100);
      }
      if(!ready)throw new AssertionError("reader not ready");
      Thread.sleep(700);
      String json=readerChecks.js(reader,
        "(()=>{let d=devicePixelRatio,r=[],n=0;for(let el of document.querySelectorAll('button')){"
        +"let b=el.getBoundingClientRect();if(!b.width||!b.height)continue;n++;"
        +"if(el.scrollWidth>el.clientWidth+1||el.scrollHeight>el.clientHeight+1||b.left<-1||b.right>innerWidth+1)throw Error('overflow '+el.innerText);"
        +"if(!el.closest('#nav'))continue;let a=el.querySelector('svg').getBoundingClientRect(),"
        +"q=document.createRange();q.selectNodeContents(el.lastChild);let t=q.getBoundingClientRect(),s=getComputedStyle(el);"
        +"let dx=(Math.min(a.left,t.left)+Math.max(a.right,t.right)-b.left-b.right)*d/2,"
        +"dy=(a.top+a.bottom-b.top-b.bottom-parseFloat(s.borderTopWidth)+parseFloat(s.borderBottomWidth))*d/2;"
        +"r.push([el.innerText.trim(),Number(dx.toFixed(3)),Number(dy.toFixed(3)),Math.round(b.width*d),Math.round(b.height*d)])}"
        +"return {count:n,nav:r,overflow:document.documentElement.scrollWidth>innerWidth+1}})()");
      org.json.JSONObject obj=new org.json.JSONObject(json);
      org.json.JSONArray nav=obj.getJSONArray("nav");
      if(nav.length()!=3||obj.getInt("count")<8||obj.getBoolean("overflow"))throw new AssertionError("reader geometry "+json);
      for(int i=0;i<3;i++){
        org.json.JSONArray row=nav.getJSONArray(i);
        double dx=Math.abs(row.getDouble(1)),dy=Math.abs(row.getDouble(2));
        if(!(dx<=2 && dy<=2))throw new AssertionError("reader nav "+row);
        centers.append("reader,").append(++controls).append(',').append(dx).append(',').append(dy)
          .append(',').append(row.getInt(3)).append(',').append(row.getInt(4)).append('\n');
      }
      try(java.io.FileWriter w=new java.io.FileWriter(new java.io.File(a.getExternalFilesDir(null),"additional.csv"))){w.write(centers.toString());}
      android.util.Log.i("SlovoChecks","SECONDARY "+json);
    } finally {main(reader::finish);}
  }

  private boolean containsText(View root,String prefix){
    if(root instanceof TextView && ((TextView)root).getText().toString().startsWith(prefix))return true;
    if(root instanceof ViewGroup){
      ViewGroup group=(ViewGroup)root;
      for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),prefix))return true;
    }
    return false;
  }

  private void capture(String name) throws Exception {
    android.graphics.Bitmap image=test.getUiAutomation().takeScreenshot();
    if(image==null)throw new AssertionError("screenshot "+name);
    // Export emulator evidence through the shared gallery on scoped-storage devices.
    if(android.os.Build.VERSION.SDK_INT<29){image.recycle();return;}
    android.content.ContentValues values=new android.content.ContentValues();
    values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"slovo-"+name+".png");
    values.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/png");
    values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,"Pictures/SlovoQA");
    android.content.ContentResolver resolver=a.getContentResolver();
    android.net.Uri uri=resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
    if(uri==null)throw new AssertionError("missing gallery entry");
    try(java.io.OutputStream out=resolver.openOutputStream(uri)){
      if(!image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))throw new AssertionError("PNG export");
    }finally{image.recycle();}
  }

  private View described(View root,String label){
    if(label.contentEquals(root.getContentDescription()==null?"":root.getContentDescription()))return root;
    if(root instanceof ViewGroup){
      ViewGroup g=(ViewGroup)root;
      for(int i=0;i<g.getChildCount();i++){
        View match=described(g.getChildAt(i),label);
        if(match!=null)return match;
      }
    }
    return null;
  }

  private void keyboard() throws Exception {
    main(()->a.show("role_chat"));test.waitForIdleSync();Thread.sleep(320);
    EditText input=(EditText)described(a.shell,"对话输入");
    int[] before=new int[2],after=new int[2];
    main(()->{
      described(a.shell,"发送").getLocationOnScreen(before);
    });
    Rect hit=new Rect();main(()->input.getGlobalVisibleRect(hit));
    long now=android.os.SystemClock.uptimeMillis();
    for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
      android.view.MotionEvent e=android.view.MotionEvent.obtain(now,android.os.SystemClock.uptimeMillis(),action,hit.centerX(),hit.centerY(),0);
      e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);test.sendPointerSync(e);e.recycle();
    }
    if(android.os.Build.VERSION.SDK_INT>=30){boolean[] visible={false};
      for(int i=0;i<60&&!visible[0];i++){Thread.sleep(100);main(()->visible[0]=input.getRootWindowInsets().isVisible(android.view.WindowInsets.Type.ime()));}
    }else Thread.sleep(900);
    // API 30 reports IME visibility at the start of the window animation. A visible
    // keyboard is not proof that adjustResize has delivered its new viewport yet.
    int stable=0;
    int[] measured=new int[2],last={-1,-1};
    for(int n=0;n<60&&stable<3;n++){
      Thread.sleep(50);
      main(()->described(a.shell,"发送").getLocationOnScreen(measured));
      if(measured[1]<before[1] && Arrays.equals(measured,last))stable++;else stable=0;
      System.arraycopy(measured,0,last,0,2);
    }
    if(stable<3)throw new AssertionError("keyboard did not settle above its previous baseline");
    int[] typed=new int[2];
    main(()->{
      if(android.os.Build.VERSION.SDK_INT>=30 && !input.getRootWindowInsets().isVisible(android.view.WindowInsets.Type.ime()))
        throw new AssertionError("keyboard did not appear");
      described(a.shell,"发送").getLocationOnScreen(after);
      input.setText("可以再说一遍吗");input.setSelection(input.length());
    });
    Thread.sleep(400);
    main(()->{
      described(a.shell,"发送").getLocationOnScreen(typed);
      String positions=Arrays.toString(before)+" "+Arrays.toString(after)+" "+Arrays.toString(typed);
      android.util.Log.i("SlovoChecks","Keyboard positions "+positions);
      if(before[0]!=after[0] || !Arrays.equals(after,typed))throw new AssertionError("send button drifted "+positions);
      a.hideKeys();
    });
    Thread.sleep(700);
    main(()->{
      described(a.shell,"发送").getLocationOnScreen(typed);
      if(!Arrays.equals(before,typed))throw new AssertionError("send button shifted after hiding keyboard");
    });
  }

  private void inspect(View view,String page){
    if(!view.isShown() || !(view instanceof ViewGroup))return;
    ViewGroup group=(ViewGroup)view;
    if("compact.action".equals(group.getTag()) && group instanceof LinearLayout
        && ((LinearLayout)group).getGravity()!=Gravity.CENTER)
      throw new AssertionError(page+" compact action lost center gravity");
    if(group instanceof LinearLayout && group.isClickable() && ((LinearLayout)group).getGravity()==Gravity.CENTER
        && group.getChildCount()>0 && group.getWidth()>0){
      Rect bounds=new Rect(Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MIN_VALUE,Integer.MIN_VALUE);
      for(int i=0;i<group.getChildCount();i++){
        View v=group.getChildAt(i);
        if(v.getVisibility()!=View.VISIBLE || v.getWidth()==0 || v.getHeight()==0)continue;
        bounds.left=Math.min(bounds.left,v.getLeft());bounds.top=Math.min(bounds.top,v.getTop());
        bounds.right=Math.max(bounds.right,v.getRight());bounds.bottom=Math.max(bounds.bottom,v.getBottom());
      }
      if(bounds.right>=bounds.left){
        int dx=Math.abs(bounds.left+bounds.right-group.getWidth()-group.getPaddingLeft()+group.getPaddingRight());
        int dy=Math.abs(bounds.top+bounds.bottom-group.getHeight()-group.getPaddingTop()+group.getPaddingBottom());
          if(dx>4 || dy>4 || bounds.left<0 || bounds.right>group.getWidth()+1
              || bounds.top<0 || bounds.bottom>group.getHeight()+1)
          throw new AssertionError(page+" "+group.getContentDescription()+" content "+bounds+" in "+group.getWidth()+"x"+group.getHeight());
        controls++;
          centers.append(page).append(',').append(controls).append(',').append(dx/2f)
              .append(',').append(dy/2f).append(',').append(group.getWidth())
              .append(',').append(group.getHeight()).append('\n');
      }
    }
    for(int i=0;i<group.getChildCount();i++)inspect(group.getChildAt(i),page);
  }
  private void roles() throws Exception {
    Field field=WordActivity.class.getDeclaredField("roleChat");field.setAccessible(true);
    RoleChat chat=(RoleChat)field.get(a);
    Class<?> roleType=Class.forName("studio.tingye.reader.RoleChat$Role");
    // Route through the actual composer and per-role rooms, including switching away and back.
    Method select=RoleChat.class.getDeclaredMethod("selectRole",roleType);select.setAccessible(true);
    android.content.SharedPreferences prefs=a.getPreferences(0);
    boolean local=prefs.getBoolean(LocalLanguageModel.ENABLED,false),cloud=prefs.getBoolean("roleChatCloud",false);
    prefs.edit().putBoolean(LocalLanguageModel.ENABLED,true).putBoolean("roleChatCloud",false).commit();
    try {
      main(()->a.show("role_chat"));test.waitForIdleSync();Thread.sleep(320);
      Field generating=RoleChat.class.getDeclaredField("generating");generating.setAccessible(true);
      for(String[] turn:new String[][]{{"STATION","我想去莫斯科","москв"},{"CAFE","我想要一杯不加糖的咖啡","кофе"},
          {"STATION","明天","москв"},{"CAFE","打包","собой"},{"STATION","往返票","обратный"},
          {"STUDENT","我喜欢天文学","астро"},{"TUTOR","我总是弄混俄语的过去时","читала"}}){
        main(()->{
          try{select.invoke(chat,Enum.valueOf((Class)roleType,turn[0]));}
          catch(Exception e){throw new RuntimeException(e);}
          EditText input=(EditText)described(a.shell,"对话输入");
          input.setText(turn[1]);described(a.shell,"发送").performClick();
        });
        long deadline=android.os.SystemClock.uptimeMillis()+120000;
        boolean[] done={false};
        while(!done[0] && android.os.SystemClock.uptimeMillis()<deadline){
          Thread.sleep(150);
          main(()->{
            try{done[0]=!generating.getBoolean(chat);}
            catch(IllegalAccessException ex){throw new AssertionError(ex);}
          });
        }
        if(!done[0])throw new AssertionError("reply timed out");
        android.os.Bundle snapshot=new android.os.Bundle();
        main(()->{
          chat.save(snapshot);
          if(described(a.shell,"发送").isEnabled())throw new AssertionError("empty composer allowed to resend");
        });
        ArrayList<String> turns=snapshot.getStringArrayList("chat_"+turn[0]);
        if(turns.size()<2 || !turns.get(turns.size()-2).equals(turn[1]))throw new AssertionError("message was not saved");
        if(turn[1].equals("我想去莫斯科")){
          test.waitForIdleSync();Thread.sleep(240);
          android.graphics.Bitmap b=test.getUiAutomation().takeScreenshot();
          try(java.io.FileOutputStream f=new java.io.FileOutputStream(new java.io.File(a.getExternalFilesDir(null),
                a.docked()?"tablet-reply.png":"phone-reply.png"))){
            if(!b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,f))throw new AssertionError("reply capture");
          }finally{b.recycle();}
        }
        String result=turns.get(turns.size()-1);
        android.util.Log.i("SlovoChecks","UIROLE "+turn[0]+" "+turn[1]+" => "+result);
        if(!result.split("\n")[0].matches(".*[А-Яа-яЁё]{2,}.*") || !result.toLowerCase(Locale.ROOT).contains(turn[2]))
          throw new AssertionError(turn[1]+": "+result);
        if(turn[0].equals("CAFE") && turns.toString().contains("Москв"))throw new AssertionError("rooms mixed");
      }
    } finally {prefs.edit().putBoolean(LocalLanguageModel.ENABLED,local).putBoolean("roleChatCloud",cloud).commit();}

  }
}
