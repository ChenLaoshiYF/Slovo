package studio.tingye.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class StudyDesk {
    static final String SITE="https://chenlaoshiyf.github.io/Slovo/";
    static final String[] MODULES={"course","radio","puzzle","cases","readings"};
    static final String[] TITLES={"中文学俄语","听力电台","拼句台","格的用法","城市读本"};
    private static final int[] GLYPHS={R.drawable.desk_route,R.drawable.desk_radio,R.drawable.desk_puzzle,R.drawable.desk_cases,R.drawable.desk_read};
    private static final int[] COLORS={0xff245e53,0xff844037,0xff433e7c,0xff80541d,0xff345a77};
    private static final int[] TINTS={0xffdaeee2,0xfffbe3d7,0xffece7fa,0xfff7e6ba,0xffdcebf5};
    private final WordActivity a;
    private final java.util.concurrent.ExecutorService web=java.util.concurrent.Executors.newSingleThreadExecutor();
    void close(){web.shutdownNow();}
    private JSONObject content;
    private boolean expanded, answered, showAnswer, fetching;
    private int lesson=-1, step, practice, reading;
    private String draft="", feedback="", feedStatus="";
    private EditText field;
    private final List<Integer> tiles=new ArrayList<>();

    StudyDesk(WordActivity a){this.a=a;}
    static int module(String name){return java.util.Arrays.asList(MODULES).indexOf(name);}
    private SharedPreferences prefs(){return a.getPreferences(Context.MODE_PRIVATE);}
    private static String read(InputStream input,int limit)throws java.io.IOException{
        try(InputStream in=input; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1){if(out.size()+n>limit)throw new java.io.IOException("内容过大");out.write(buf,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private JSONObject data() throws Exception{
        if(content==null)content=new JSONObject(read(a.getAssets().open("course-desk.json"),100000));
        return content;
    }
    void save(Bundle b){
        remember();b.putString("deskDraft",draft);b.putBoolean("deskOpen",expanded);
        b.putInt("deskLesson",lesson);b.putInt("deskStep",step);b.putInt("deskPractice",practice);b.putInt("deskReading",reading);
        b.putBoolean("deskAnswered",answered);b.putBoolean("deskAnswerShown",showAnswer);
        b.putString("deskFeedback",feedback);b.putIntegerArrayList("deskTiles",new ArrayList<>(tiles));
    }
    void restore(Bundle b){
        draft=b.getString("deskDraft","");expanded=b.getBoolean("deskOpen");lesson=b.getInt("deskLesson",-1);
        step=b.getInt("deskStep");practice=b.getInt("deskPractice");reading=b.getInt("deskReading");
        answered=b.getBoolean("deskAnswered");showAnswer=b.getBoolean("deskAnswerShown");feedback=b.getString("deskFeedback","");
        List<Integer> old=b.getIntegerArrayList("deskTiles");if(old!=null)tiles.addAll(old);
    }
    void remember(){if(field!=null){draft=field.getText().toString();field=null;}}
    private int completed(){return prefs().getInt("course.completed",0);}
    private void clear(){answered=false;showAnswer=false;feedback="";tiles.clear();}
    private void open(int i){
        clear();lesson=-1;practice=prefs().getInt("desk.cursor."+MODULES[i],0);
        a.show(MODULES[i]);
    }
    private void redraw(){a.show(a.screen);}
    private void text(LinearLayout host,String s,int size,int color){a.add(host,a.txt(s,size,color,false),-2);}
    private void button(LinearLayout host,String label,boolean primary,Runnable action){
        a.gap(host,6);a.add(host,a.action(label,0,primary,action),-2);
    }
    private void heading(LinearLayout host,String s){
        a.gap(host,9);a.add(host,a.txt(s,22,PaperActivity.ink,true),-2);a.gap(host,6);
    }
    private void courseBanner(int next,JSONObject unit,boolean wide)throws Exception{
        LinearLayout clip=a.box(true,18);FrameLayout frame=new FrameLayout(a);clip.addView(frame,-1,-1);
        android.widget.ImageView image=new android.widget.ImageView(a);
        image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        image.setImageBitmap(FieldArt.bitmap(a.getResources(),R.drawable.desk_baikal));frame.addView(image,-1,-1);
        View shade=new View(a);shade.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xf1183544,0xa0243f47,0x1921363f}));
        frame.addView(shade,-1,-1);LinearLayout copy=a.box(true);copy.setGravity(Gravity.CENTER_VERTICAL);
        int inset=wide?32:18;a.pad(copy,inset,14,inset,14);
        String sample=pair(unit.getJSONArray("items"),0)[0];
        text(copy,unit.getString("level")+"    /    第 "+(next+1)+" 课",14,0xffd0e9de);
        a.gap(copy,5);TextView ru=a.serif(sample,wide?38:(sample.length()>30?21:29),0xffffffff);a.add(copy,ru,-2);
        text(copy,unit.getString("title"),17,0xffedf7f0);a.gap(copy,10);
        TextView go=a.txt(completed()==12?"重温这节课":"进入本课  ›",14,0xff193e3d,true);go.setGravity(Gravity.CENTER);
        go.setBackground(a.surface(0xffe8f4df,12,0));a.pad(go,15,4,15,4);copy.addView(go,-2,a.dp(34));
        frame.addView(copy,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
        if(wide){TextView credit=a.txt("贝加尔湖",13,0xffffffff,false);a.pad(credit,12,6,12,6);
            credit.setBackground(a.surface(0xaa183332,9,0));FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM);
            p.setMargins(0,0,a.dp(16),a.dp(12));frame.addView(credit,p);}
        clip.setFocusable(true);clip.setContentDescription("进入本课："+unit.getString("title"));a.touchAction(clip,()->start(next));
        int height=wide?Math.max(190,Math.min(300,a.getResources().getConfiguration().screenHeightDp/3)):180;
        height+=Math.round(45*Math.max(0,a.getResources().getConfiguration().fontScale-1));
        a.add(a.body,clip,height);
    }
    private void deskTile(LinearLayout row,String title,String detail,int icon,int shade,Runnable go){
        LinearLayout cell=a.box(false);cell.setGravity(Gravity.CENTER_VERTICAL);a.pad(cell,13,10,13,10);
        a.click(cell,shade,14,0x558baaa4,go);cell.setMinimumHeight(a.dp(70));cell.setContentDescription(title);
        a.sym(cell,icon,PaperActivity.blue,22);a.gap(cell,9);
        LinearLayout labels=a.box(true);a.add(labels,a.txt(title,16,PaperActivity.ink,true),-2);
        a.gap(labels,2);text(labels,detail,13,PaperActivity.muted);a.wide(cell,labels);
        row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
    }
    private void openReading(int n){reading=n;open(4);}
    void home(){
        try{
            if(a.tablet())a.pad(a.body,20,8,20,18);
            a.gap(a.body,9);
            LinearLayout search=a.box(false);search.setGravity(Gravity.CENTER_VERTICAL);
            a.click(search,0xffe8f0e8,17,0xffb7cabb,()->{remember();expanded=!expanded;a.show("desk");});
            search.setContentDescription(expanded?"收起查询书框":"展开查询书框");a.pad(search,13,6,12,6);
            a.sym(search,R.drawable.s_book,COLORS[0],23);a.gap(search,10);
            a.wide(search,a.txt(expanded?"查单词 · 问老师":"查单词，也可以问俄语老师",16,PaperActivity.ink,true));
            search.addView(a.txt(expanded?"收起":"展开",13,COLORS[0],false));a.add(a.body,search,54);
            if(expanded){
                LinearLayout panel=a.box(true);a.pad(panel,5,6,5,7);a.add(a.body,panel,-2);
                field=new EditText(a);field.setSingleLine();field.setHint("输入俄语、中文或一个问题");field.setText(draft);
                field.setSelection(field.length());field.setMinHeight(a.dp(50));field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
                field.setOnEditorActionListener((v,id,e)->{if(id!=EditorInfo.IME_ACTION_SEARCH)return false;submitSearch();return true;});a.add(panel,field,-2);
                LinearLayout actions=a.box(false);a.wide(actions,a.action("查单词",R.drawable.s_search,true,this::submitSearch));
                a.gap(actions,8);a.wide(actions,a.action("问 AI",0,false,()->a.askFromDesk(field)));a.add(panel,actions,-2);
                if(android.animation.ValueAnimator.areAnimatorsEnabled()){
                    panel.setTranslationY(-a.dp(8));panel.setAlpha(.55f);
                    panel.animate().translationY(0f).alpha(1f).setDuration(180).setInterpolator(PaperActivity.SETTLE).start();
                }
            }
            final boolean wide=a.getResources().getConfiguration().screenWidthDp>=700;
            a.gap(a.body,wide?12:10);LinearLayout shortcuts=a.box(false);
            for(int i=0;i<MODULES.length;i++){
                final int n=i;LinearLayout item=a.box(!wide);item.setGravity(Gravity.CENTER);
                a.click(item,wide?TINTS[i]:0x00ffffff,14,0,()->open(n));item.setContentDescription(TITLES[i]);item.setMinimumHeight(a.dp(wide?58:66));
                android.widget.ImageView symbol=a.icon(GLYPHS[i],COLORS[i]);
                if(!wide){symbol.setBackground(a.surface(TINTS[i],12,0));a.pad(symbol,8,8,8,8);}
                item.addView(symbol,a.dp(wide?25:38),a.dp(wide?25:38));a.gap(item,wide?9:4);
                TextView label=a.txt(i==0&&!wide?"闯关":TITLES[i],wide?16:13,COLORS[i],true);label.setGravity(Gravity.CENTER);item.addView(label);
                if(i>0&&wide)a.gap(shortcuts,10);a.wide(shortcuts,item);
            }
            a.add(a.body,shortcuts,-2);a.gap(a.body,wide?16:10);
            JSONArray units=data().getJSONArray("units");int next=Math.min(completed(),units.length()-1);
            courseBanner(next,units.getJSONObject(next),wide);
            a.gap(a.body,wide?14:10);LinearLayout row=a.box(false);
            deskTile(row,"今日斩词",a.data.due()+" 个到期词",R.drawable.s_home,0xffe5ede1,()->a.show("home"));
            a.gap(row,wide?14:8);
            deskTile(row,"俄语对话","选角色开口说",R.drawable.s_book,0xffe1eaf0,()->a.show("role_chat"));a.add(a.body,row,-2);
            if(wide){
                JSONArray local=data().getJSONArray("local");int day=Math.floorMod(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR),local.length());
                JSONObject story=local.getJSONObject(day);a.gap(a.body,15);
                LinearLayout strip=a.box(false);a.click(strip,0xfff3f1e7,12,0x558baaa4,()->{openReading(day);});
                a.pad(strip,18,10,18,10);strip.setMinimumHeight(a.dp(64));strip.setContentDescription("读这篇："+story.getString("title"));
                strip.addView(a.txt(story.getString("title"),17,PaperActivity.ink,true));a.gap(strip,18);
                a.wide(strip,a.serif(story.getString("ru"),17,PaperActivity.muted));a.gap(strip,10);
                strip.addView(a.txt("读这篇  ›",14,COLORS[4],true));a.add(a.body,strip,-2);
            }
        }catch(Exception e){a.fail(e);}
    }
    private void submitSearch(){
        String value=field.getText().toString().trim();
        if(value.isEmpty()){field.setError("先写一个词或问题");return;}
        a.query=value;
        a.show("search");
    }
    boolean back(){
        if(a.screen.equals("desk")&&expanded){remember();expanded=false;a.show("desk");return true;}
        if(a.screen.equals("course")&&lesson>=0){lesson=-1;clear();a.show("course");return true;}
        return false;
    }
    void render(int mod){
        try{
            a.gap(a.body,8);
            switch(mod){
                case 0:course();break;
                case 1:radio();break;
                case 2:puzzle();break;
                case 3:cases();break;
                default:readings();
            }
        }catch(Exception e){a.fail(e);}
    }
    private void start(int index){
        if(index>completed()){a.tip("先完成上一课");return;}
        lesson=index;
        step=index==completed()?Math.max(0,Math.min(2,prefs().getInt("course.step",0))):0;
        clear();a.show("course");
    }
    private void course()throws Exception{
        JSONArray units=data().getJSONArray("units");
        if(lesson<0||lesson>=units.length()){
            String level="";int done=completed(),section=-1;LinearLayout host=a.body,row=null;
            boolean grid=a.getResources().getConfiguration().screenWidthDp>=700;
            for(int i=0;i<units.length();i++){
                JSONObject u=units.getJSONObject(i);String name=u.getString("level");final int index=i;
                if(!level.equals(name)){
                    level=name;section++;
                    if(grid){
                        if(section%2==0){row=a.box(false);a.add(a.body,row,-2);a.gap(a.body,12);}else a.gap(row,12);
                        host=a.box(true);a.pad(host,16,10,16,10);host.setBackground(a.surface(TINTS[section%TINTS.length],14,0));
                        row.addView(host,new LinearLayout.LayoutParams(0,-2,1));
                    }
                    heading(host,name);
                }
                a.row(host,u.getString("title"),i<done?"已通过 · 可以重练":i==done?"从这里继续":"完成上一课后解锁",
                    i<done?R.drawable.s_check:R.drawable.s_book,()->start(index));
            }
            return;
        }
        JSONObject u=units.getJSONObject(lesson);JSONArray items=u.getJSONArray("items");
        String[] pair=pair(items,step);heading(a.body,u.getString("title")+"  ·  "+(step+1)+"/3");
        button(a.body,"先学这三句",false,()->preview(items));
        if(step==0)text(a.body,"这句俄语是什么意思？",16,PaperActivity.muted);
        if(step==1)text(a.body,"听一句俄语，选出它的意思。",16,PaperActivity.muted);
        if(step==2)text(a.body,"换成俄语，怎么说？",16,PaperActivity.muted);
        if(step!=1)text(a.body,step==2?pair[1]:pair[0],23,PaperActivity.ink);
        if(step!=2)button(a.body,"听这句话",false,()->a.voice.playExtracted(pair[0]));
        if(step==1){button(a.body,showAnswer?"收起原文":"看听力原文",false,()->{showAnswer=!showAnswer;redraw();});if(showAnswer)text(a.body,pair[0],18,PaperActivity.ink);}
        String[] choices=new String[3];for(int i=0;i<3;i++)choices[i]=pair(items,i)[step==2?0:1];
        answers(choices,step,lesson*3+step,pair[0]+"\n"+pair[1],()->{
            if(++step==items.length()){
                if(lesson==completed())prefs().edit().putInt("course.completed",lesson+1).putInt("course.step",0).apply();
                lesson=-1;step=0;a.tip("本课已完成");
            }else if(lesson==completed())prefs().edit().putInt("course.step",step).apply();
            clear();redraw();
        });
    }
    private void preview(JSONArray items){
        LinearLayout lines=a.box(true);a.pad(lines,18,8,18,4);
        try{for(int i=0;i<items.length();i++){String[] example=pair(items,i);
            button(lines,example[0],false,()->a.voice.playExtracted(example[0]));text(lines,example[1],15,PaperActivity.ink);}}
        catch(JSONException ex){a.fail(ex);return;}
        new FeedbackDialog(a).setTitle("本课三句话 · 点俄语听读音").setView(lines).setPositiveButton("去练习",null).show();
    }
    private static String[] pair(JSONArray items,int i)throws JSONException{
        JSONArray p=items.getJSONArray(i);return new String[]{p.getString(0),p.getString(1)};
    }
    private void answers(String[] options,int correct,int seed,String explanation,Runnable next){
        List<Integer> order=new ArrayList<>();for(int i=0;i<options.length;i++)order.add(i);
        Collections.shuffle(order,new Random(58L+seed*79L));
        LinearLayout choices=a.secondary();if(choices!=a.body)heading(choices,"选一个答案");
        if(!answered)for(int index:order)button(choices,options[index],false,()->{
            answered=index==correct;feedback=answered?"答对了。\n"+explanation:"再试一次。";redraw();
        });
        if(!feedback.isEmpty()){a.gap(choices,10);text(choices,feedback,17,answered?COLORS[0]:COLORS[1]);}
        if(answered)button(choices,"继续",true,next);
    }
    private void next(String mode,int count){
        practice=(practice+1)%count;prefs().edit().putInt("desk.cursor."+mode,practice).apply();clear();redraw();
    }
    private void radio()throws Exception{
        JSONArray list=data().getJSONArray("radio");JSONArray row=list.getJSONArray(Math.floorMod(practice,list.length()));
        int episode=Math.floorMod(practice,list.length());
        heading(a.body,row.getString(0));String line=row.getString(1);
        text(a.body,"第 "+(episode+1)+" / "+list.length()+" 期 · 听之前，先看要找什么信息。",14,PaperActivity.muted);
        heading(a.body,row.getString(2));
        LinearLayout playback=a.box(false);
        a.wide(playback,a.action("播放广播",R.drawable.s_audio,true,()->a.voice.playExtracted(line)));
        a.gap(playback,8);
        a.wide(playback,a.action("慢速重听",R.drawable.s_clock,false,()->a.voice.playSlow(line)));
        a.add(a.body,playback,-2);
        button(a.body,showAnswer?"收起原文":"查看原文",false,()->{showAnswer=!showAnswer;redraw();});
        if(showAnswer) {
            TextView script=a.serif(line,20,PaperActivity.ink);
            a.selectableWords(script,"radio");
            a.add(a.body,script,-2);
            for(String sentence:line.split("(?<=[.!?])\\s+"))
                button(a.body,"听 · "+sentence,false,()->a.voice.playExtracted(sentence));
        }
        answers(new String[]{row.getString(3),row.getString(4),row.getString(5)},0,practice,line+"\n"+row.getString(6),()->next("radio",list.length()));
        LinearLayout episodes=a.secondary();
        heading(episodes,"节目单");
        for(int i=0;i<list.length();i++) {
            final int target=i;
            a.row(episodes,list.getJSONArray(i).getString(0),i==episode?"正在听":"",R.drawable.s_audio,()->{
                practice=target;
                prefs().edit().putInt("desk.cursor.radio",target).apply();
                clear();
                redraw();
            });
        }
        a.row(episodes,"去官网读场景短文","城市读本可联网获取新篇目",R.drawable.s_book,
            ()->a.openSite("stories.html"));
    }
    private void cases()throws Exception{
        JSONArray list=data().getJSONArray("cases");JSONArray row=list.getJSONArray(Math.floorMod(practice,list.length()));
        heading(a.body,"把词放进句子");text(a.body,row.getString(0),24,PaperActivity.ink);
        answers(new String[]{row.getString(1),row.getString(2),row.getString(3)},0,practice,row.getString(4),()->next("cases",list.length()));
    }
    private void puzzle()throws Exception{
        JSONArray units=data().getJSONArray("units");int count=(units.length()-1)*3,index=Math.floorMod(practice,count);
        String[] pair=pair(units.getJSONObject(1+index/3).getJSONArray("items"),index%3);
        String[] words=pair[0].split(" +");heading(a.body,"把这句中文拼成俄语");text(a.body,pair[1],20,PaperActivity.ink);
        List<String> assembled=new ArrayList<>();for(int n:tiles)if(n>=0&&n<words.length)assembled.add(words[n]);
        heading(a.body,assembled.isEmpty()?"点词块开始":String.join(" ",assembled));
        List<Integer> order=new ArrayList<>();for(int i=0;i<words.length;i++)order.add(i);
        Collections.shuffle(order,new Random(index+83));if(words.length>1&&order.get(0)==0)Collections.rotate(order,1);
        if(!answered){
            for(int n:order)if(!tiles.contains(n))button(a.body,words[n],false,()->{feedback="";tiles.add(n);redraw();});
            if(!tiles.isEmpty())button(a.body,"撤回一词",false,()->{feedback="";tiles.remove(tiles.size()-1);redraw();});
            if(assembled.size()==words.length)button(a.body,"核对",true,()->{
                answered=String.join(" ",assembled).equals(pair[0]);feedback=answered?"拼对了。":"这和本课例句的语序不同，再试试。";if(!answered)tiles.clear();redraw();
            });
        }
        if(!feedback.isEmpty())text(a.body,feedback,17,PaperActivity.ink);
        if(answered){button(a.body,"听整句",false,()->a.voice.playExtracted(pair[0]));button(a.body,"下一句",true,()->next("puzzle",count));}
    }
    private void readings()throws Exception{
        LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
        for(JSONArray list:new JSONArray[]{data().getJSONArray("local"),new JSONArray(prefs().getString("desk.feed","[]"))})
            for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);rows.putIfAbsent(item.getString("id"),item);}
        List<JSONObject> articles=new ArrayList<>(rows.values());reading=Math.floorMod(reading,articles.size());
        JSONObject item=articles.get(reading);heading(a.body,item.getString("title"));String ru=item.getString("ru");
        TextView original=a.serif(ru,23,PaperActivity.ink);a.selectableWords(original,"readings");a.add(a.body,original,-2);
        button(a.body,"听原文",false,()->a.voice.playExtracted(ru));
        button(a.body,showAnswer?"收起译文":"看译文和用法",false,()->{showAnswer=!showAnswer;redraw();});
        if(showAnswer){text(a.body,item.getString("zh"),18,PaperActivity.ink);a.gap(a.body,7);text(a.body,item.getString("note"),16,PaperActivity.muted);}
        LinearLayout list=a.secondary();heading(list,"选一篇");
        for(int i=0;i<articles.size();i++){final int n=i;a.row(list,articles.get(i).getString("title"),i==reading?"正在读":"",R.drawable.s_book,()->{reading=n;showAnswer=false;redraw();});}
        button(list,fetching?"正在取新篇目…":"从词汐网站取新篇目",false,this::refresh);
        if(!feedStatus.isEmpty())text(list,feedStatus,14,PaperActivity.muted);
        if(!fetching && System.currentTimeMillis()-prefs().getLong("desk.feedAttempt",0)>86400000L)
            a.ui.post(()->{if(a.screen.equals("readings"))refresh();});
    }
    private JSONObject fetchReadings()throws Exception{
        Exception last=null;
        for(String source:new String[]{SITE+"readings.json","https://cdn.jsdelivr.net/gh/ChenLaoshiYF/Slovo@main/docs/readings.json","https://raw.githubusercontent.com/ChenLaoshiYF/Slovo/main/docs/readings.json"}){
            HttpURLConnection connection=null;
            try{
                connection=(HttpURLConnection)new URL(source).openConnection();connection.setConnectTimeout(3500);connection.setReadTimeout(4500);
                if(connection.getResponseCode()!=200)throw new java.io.IOException("HTTP "+connection.getResponseCode());
                return new JSONObject(read(connection.getInputStream(),65536));
            }catch(Exception e){last=e;android.util.Log.w("SlovoFeed",new URL(source).getHost()+" "+e);}
            finally{if(connection!=null)connection.disconnect();}
        }
        throw last;
    }
    private void refresh(){
        if(fetching)return;
        fetching=true;prefs().edit().putLong("desk.feedAttempt",System.currentTimeMillis()).apply();redraw();
        web.execute(()->{
            String status;
            try{
                JSONObject envelope=fetchReadings();JSONArray list=envelope.getJSONArray("items");
                if(envelope.getInt("version")!=1||list.length()>40)throw new JSONException("version");
                for(int i=0;i<list.length();i++)for(String k:new String[]{"id","title","ru","zh","note"}){
                    Object value=list.getJSONObject(i).get(k);if(!(value instanceof String)||((String)value).trim().isEmpty()||((String)value).length()>2000)throw new JSONException(k);
                }
                prefs().edit().putString("desk.feed",list.toString()).apply();status="已同步 "+list.length()+" 篇网站读本，可以离线读。";
            }catch(Exception ex){android.util.Log.w("SlovoFeed","Reading update unavailable",ex);status="暂时连不上网站，已保存的读本仍可阅读。";}
            String result=status;a.ui.post(()->{fetching=false;feedStatus=result;if(!a.isDestroyed()&&a.screen.equals("readings"))redraw();});
        });
    }
}
