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
    static final String[] TITLES={"俄语闯关","听力电台","拼句台","格的用法","城市读本"};
    private static final int[] GLYPHS={R.drawable.desk_route,R.drawable.desk_radio,R.drawable.desk_puzzle,R.drawable.desk_cases,R.drawable.desk_read};
    private final WordActivity a;
    private final java.util.concurrent.ExecutorService web=java.util.concurrent.Executors.newSingleThreadExecutor();
    void close(){web.shutdownNow();}
    private JSONObject content;
    private boolean expanded, answered, showAnswer, fetching;
    private final RussianTrail trail;
    private int practice, reading, wrongOption=-1;
    private String draft="", feedback="", feedStatus="";
    private EditText field;
    private final List<Integer> tiles=new ArrayList<>();

    StudyDesk(WordActivity a){this.a=a;trail=new RussianTrail(a);}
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
        b.putString("deskDraft",field==null?draft:field.getText().toString());b.putBoolean("deskOpen",expanded);
        trail.save(b);b.putInt("deskPractice",practice);b.putInt("deskReading",reading);
        b.putBoolean("deskAnswered",answered);b.putBoolean("deskAnswerShown",showAnswer);
        b.putString("deskFeedback",feedback);b.putInt("deskWrongOption",wrongOption);b.putIntegerArrayList("deskTiles",new ArrayList<>(tiles));
    }
    void restore(Bundle b){
        draft=b.getString("deskDraft","");expanded=b.getBoolean("deskOpen");trail.restore(b);
        practice=b.getInt("deskPractice");reading=b.getInt("deskReading");
        answered=b.getBoolean("deskAnswered");showAnswer=b.getBoolean("deskAnswerShown");feedback=b.getString("deskFeedback","");wrongOption=b.getInt("deskWrongOption",-1);
        List<Integer> old=b.getIntegerArrayList("deskTiles");if(old!=null)tiles.addAll(old);
    }
    void remember(){if(field!=null){draft=field.getText().toString();field=null;}}
    private int completed(){return prefs().getInt("course.completed",0);}
    private void clear(){answered=false;showAnswer=false;feedback="";wrongOption=-1;tiles.clear();}
    void open(int i){
        clear();if(i==0){trail.open();return;}practice=prefs().getInt("desk.cursor."+MODULES[i],0);
        a.show(MODULES[i]);
    }
    private void redraw(){a.show(a.screen);}
    private void text(LinearLayout host,String s,int size,int color){a.add(host,a.txt(s,size,color,false),-2);}
    private void button(LinearLayout host,String label,boolean primary,Runnable action){
        a.gap(host,6);a.add(host,a.action(label,0,primary,action),-2);
    }
    private void heading(LinearLayout host,String s){
        if(host.getChildCount()>0)a.gap(host,8);Workbench.band(a,host,s,"");a.gap(host,4);
    }
    private void focus(View source){
        expanded=true;
        FocusedLookup lookup=new FocusedLookup(a,source,draft,a::onBackPressed,this::submitSearch);
        field=lookup.field;
        lookup.present();
    }
    void resumeSearch(){
        if(expanded && field==null)focus(a.body);
    }
    private void search(LinearLayout host){
        if(a.frosted){
            LinearLayout lane=a.box(false);lane.setGravity(Gravity.CENTER_VERTICAL);
            lane.setBackground(Atelier.paper(a,0xeafffdf9,0xccffffff,20));a.pad(lane,5,2,4,2);
            LinearLayout find=a.box(false);find.setGravity(Gravity.CENTER_VERTICAL);a.pad(find,10,0,4,0);
            find.setMinimumHeight(a.dp(48));find.setContentDescription("展开查询书框");
            find.addView(Atelier.image(a,Atelier.LOOK),a.dp(26),a.dp(26));a.gap(find,10);
            android.content.res.Configuration config=a.getResources().getConfiguration();
            boolean brief=config.screenWidthDp<360||config.fontScale>1.18f;
            a.wide(find,a.txt(brief?"查词或问 AI":"查俄语、中文，或问 AI",14,Atelier.FADE,false));
            a.click(find,0,0,0,()->focus(find));a.wide(lane,find);
            View line=new View(a);line.setBackgroundColor(Atelier.EDGE);lane.addView(line,1,a.dp(21));
            lane.addView(a.iconButton(R.drawable.s_camera,"拍照查词",a::photoMenu),a.dp(48),a.dp(48));
            a.add(host,lane,-2);return;
        }
        LinearLayout frame=a.box(true,14);
        frame.setBackground(a.surface(PaperActivity.white,2,PaperActivity.panel));
        a.add(host,frame,-2);
        LinearLayout search=a.box(false);
        search.setGravity(Gravity.CENTER_VERTICAL);
        a.pad(search,12,0,0,0);
        search.setMinimumHeight(a.dp(36));
        a.sym(search,R.drawable.s_search,PaperActivity.blue,18);a.gap(search,9);
        TextView hint=a.txt("查中俄单词，或问 AI",15,PaperActivity.muted,false);
        a.wide(search,hint);
        search.setContentDescription("展开查询书框");
        search.setFocusable(true);a.touchAction(search,()->focus(search));
        View divider=new View(a);divider.setBackgroundColor(PaperActivity.line);
        search.addView(divider,1,a.dp(20));
        android.widget.ImageView camera=a.icon(R.drawable.s_camera,PaperActivity.blue);
        a.pad(camera,8,8,8,8);
        camera.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        camera.setContentDescription("拍照查词");camera.setFocusable(true);
        a.touchAction(camera,a::photoMenu);
        search.addView(camera,a.dp(36),a.dp(36));
        a.add(frame,search,-2);
    }

    private void openReading(int n){reading=n;open(4);}
    private void journal()throws Exception{
        LinearLayout first=a.body,second=a.secondary();
        search(first);a.gap(first,12);
        Journal.discover(a,first,()->open(1),()->open(2),()->open(3),()->open(4));
        a.gap(first,14);
        JSONArray units=trail.units();int complete=Math.min(units.length(),Math.max(0,completed()));
        int next=Math.min(complete,units.length()-1);
        Journal.ride(a,first,complete,units.length(),Math.max(0,prefs().getInt("course.step",0)),
            units.getJSONObject(next).getString("title"),()->open(0),()->trail.start(next));
        Journal.band(a,second,"今天学什么",a.data.todayNew()+" / "+a.data.goal+"  新词");
        LinearLayout practice=Journal.page(a,second);a.pad(practice,9,3,9,3);
        int due=a.data.due(),unseen=a.data.newRemaining();
        String label=due>0?due+" 词待复习":a.data.resumable()?"继续上一次":unseen>0?unseen+" 个新词":"今天学完了";
        Workbench.lineItem(a,practice,R.drawable.s_home,"今日斩词",label,()->a.show("home"));
        Workbench.lineItem(a,practice,R.drawable.s_chat,"俄语对话","问老师或练口语",()->a.show("role_chat"));
        RecallLens lens=a.data.portrait();
        Workbench.lineItem(a,practice,R.drawable.desk_puzzle,"回想三题",RecallLens.MODES[lens.recommend()],()->a.echo.open(null)).setTag("echo.start");
        a.gap(second,10);a.referencePanel.links(second,"desk");
        JSONArray local=data().getJSONArray("local");
        int day=Math.floorMod(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR),local.length());
        Journal.story(a,first,local.getJSONObject(day),()->openReading(day));
        if(first!=second){
            a.gap(second,12);
            LinearLayout sound=Journal.page(a,second);
            a.pad(sound,14,8,14,8);
            soundCheck(sound);
        }
        Journal.band(a,second,"随手练一练","");
        LinearLayout tools=Journal.page(a,second);a.pad(tools,9,2,9,2);
        Workbench.lineItem(a,tools,R.drawable.s_audio,"发音入门","重音与音标",a::openPronunciation);
        Workbench.lineItem(a,tools,R.drawable.s_book,"在俄生活","120 个场景",()->a.show("life"));
        Workbench.lineItem(a,tools,R.drawable.s_check,"易错辨析","100 组例句",()->a.show("errors"));
        Workbench.lineItem(a,tools,R.drawable.s_shelf,"专业词汇","26 个专业",a.topics::professionalDesk);

    }
    void home(){
        try{
            if(a.frosted){journal();return;}
            boolean wide=a.docked();
            LinearLayout course=a.body;
            search(course);a.gap(course,8);a.referencePanel.links(course,"desk");a.gap(course,8);
            JSONArray units=trail.units();
            int next=Math.max(0,Math.min(completed(),units.length()-1));
            JSONObject unit=units.getJSONObject(next);
            LinearLayout route=Workbench.lineItem(a,course,R.drawable.desk_route,"俄语闯关",completed()+" / "+units.length()+"   关卡目录",()->open(0));
            route.setTag("desk.route");
            int step=prefs().getInt("course.step",0);
            LinearLayout lesson=Workbench.lineItem(a,course,0,"第 "+(next+1)+" 关   "+unit.getString("title"),completed()>next?"重练":step>0?"继续第 "+(step+1)+" 题":"开始练习",()->trail.start(next));
            lesson.setTag("desk.resume");
            a.gap(course,12);
            Workbench.band(a,course,"专项练习","训练内容");
            Workbench.lineItem(a,course,R.drawable.desk_puzzle,"回想三题","信心与结果",()->a.echo.open(null)).setTag("echo.start");
            String[] details={"","原速 / 慢速","俄语语序","名词六格","双语短文"};
            for(int i=1;i<MODULES.length;i++){
                int mod=i;
                Workbench.lineItem(a,course,GLYPHS[i],TITLES[i],details[i],()->open(mod));
            }
            LinearLayout practicePane=wide?a.secondary():course;
            if(!wide)a.gap(practicePane,12);
            Workbench.band(a,practicePane,"学习工具","说明");
            int due=a.data.due();
            Workbench.lineItem(a,practicePane,R.drawable.s_home,"今日斩词",due>0?due+" 词待复习":"可学 "+a.data.newRemaining()+" 个新词",()->a.show("home"));
            Workbench.lineItem(a,practicePane,R.drawable.s_book,"在俄生活","120 个场景",()->a.show("life"));
            Workbench.lineItem(a,practicePane,R.drawable.s_orb,"俄语对话","情景陪练",()->a.show("role_chat"));
            Workbench.lineItem(a,practicePane,R.drawable.s_audio,"发音入门","重音与音标",a::openPronunciation);
            Workbench.lineItem(a,practicePane,R.drawable.s_check,"易错辨析","100 组正误对比",()->a.show("errors"));
            Workbench.lineItem(a,practicePane,R.drawable.s_shelf,"专业词汇","26 个专业",a.topics::professionalDesk);
            {
                JSONArray local=data().getJSONArray("local");int day=Math.floorMod(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR),local.length());
                JSONObject story=local.getJSONObject(day);a.gap(course,12);Workbench.band(a,course,"今日短文","城市读本");
                LinearLayout storyLink=a.box(true);a.click(storyLink,0,0,0,()->openReading(day));
                storyLink.setContentDescription("读这篇："+story.getString("title"));a.pad(storyLink,8,4,8,8);
                LinearLayout header=a.box(false);a.wide(header,a.txt(story.getString("title"),16,PaperActivity.ink,true));
                a.sym(header,R.drawable.s_arrow,PaperActivity.muted,16);a.add(storyLink,header,-2);
                a.gap(storyLink,10);
                String original=story.getString("ru");
                a.add(storyLink,a.serif(original,21,PaperActivity.ink),-2);
                a.add(course,storyLink,-2);
                LinearLayout actions=a.box(false);
                actions.addView(player("听今日短文",()->a.voice.playExtracted(original)),a.dp(36),a.dp(36));
                TextView toggle=a.txt("看译文",14,PaperActivity.blue,true);
                TextView meaning=a.txt(story.getString("zh")+"\\n"+story.getString("note"),15,PaperActivity.ink,false);
                meaning.setVisibility(View.GONE);a.pad(meaning,4,2,5,9);
                a.touchAction(toggle,()->{
                    boolean hide=meaning.getVisibility()==View.VISIBLE;
                    meaning.setVisibility(hide?View.GONE:View.VISIBLE);
                    toggle.setText(hide?"看译文":"收起译文");
                });
                a.pad(toggle,9,0,12,0);actions.addView(toggle,-2,a.dp(36));a.add(course,actions,-2);
                a.add(course,meaning,-2);
                if(wide)soundCheck(practicePane);
            }
        }catch(Exception e){a.fail(e);}
    }
    private View player(String label,Runnable action){
        android.widget.ImageView play=a.icon(R.drawable.s_audio,PaperActivity.blue);
        play.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        play.setContentDescription(label);play.setFocusable(true);a.pad(play,8,8,8,8);
        a.click(play,PaperActivity.panel,15,0,action);
        return play;
    }
    private void soundCheck(LinearLayout host){
        List<PronunciationExercises.Item> tasks=new ArrayList<>(PronunciationExercises.items.values());
        int day=java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        PronunciationExercises.Item item=tasks.get(day%tasks.size());
        if(!a.frosted){a.gap(host,16);a.rule(host);a.gap(host,8);}
        LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);
        a.wide(row,a.txt("听音辨一辨",16,PaperActivity.ink,true));
        row.addView(a.serif(item.word,19,PaperActivity.blue));
        a.gap(row,8);row.addView(player("听辨单词",()->a.voice.play(item.word)),a.dp(a.frosted?48:36),a.dp(a.frosted?48:36));a.add(host,row,-2);
        text(host,item.prompt,14,PaperActivity.muted);a.gap(host,6);
        TextView answer=a.txt("",14,PaperActivity.blue,false);
        LinearLayout options=a.box(false);
        List<String> choices=java.util.Arrays.asList(item.answer,item.other,item.third);
        Collections.shuffle(choices,new Random(day));
        for(String option:choices){
            if(options.getChildCount()>0)a.gap(options,8);
            TextView b=a.txt(option,17,PaperActivity.ink,true);b.setGravity(Gravity.CENTER);b.setMinHeight(a.dp(a.frosted?48:36));
            b.setTag("soundcheck."+options.getChildCount());
            a.click(b,PaperActivity.white,12,0,()->{
                boolean ok=option.equals(item.answer);
                for(int i=0;i<options.getChildCount();i++){
                    View child=options.getChildAt(i);
                    if(child instanceof TextView){
                        child.setSelected(false);
                        ((TextView)child).setTextColor(a.frosted?Atelier.INK:PaperActivity.ink);
                        child.setBackground(TideControls.button(a,false,false));
                    }
                }
                if(a.frosted){
                    b.setSelected(true);
                    b.setTextColor(ok?Atelier.PINE:Atelier.BRICK);
                    b.setBackground(Atelier.paper(a,ok?0xe4c3eee1:0xf8ffe7d9,ok?Atelier.PINE:Atelier.BRICK,21));
                }else b.setBackground(TideControls.rect(a,ok?PaperActivity.white:PaperActivity.paper,ok?PaperActivity.blue:PaperActivity.ink,2));
                answer.setText(ok?item.explanation:"再听一遍，注意「"+item.word+"」的读音。");
                if(!ok)a.voice.playSlow(item.word);
            });a.wide(options,b);
        }
        a.add(host,options,-2);a.gap(host,6);a.add(host,answer,-2);
    }
    private void submitSearch(){
        String value=field.getText().toString().trim();
        if(value.isEmpty()){expanded=false;a.query="";a.show("search");return;}
        expanded=false;a.query=value;
        a.show("search");
    }
    boolean back(){
        if(a.screen.equals("desk")&&expanded){remember();expanded=false;a.show("desk");return true;}
        if(a.screen.equals("course"))return trail.back();
        return false;
    }
    void render(int mod){
        try{
            switch(mod){
                case 0:trail.render();break;
                case 1:radio();break;
                case 2:puzzle();break;
                case 3:cases();break;
                default:readings();
            }
        }catch(Exception e){a.fail(e);}
    }
    private static String[] pair(JSONArray items,int i)throws JSONException{
        JSONArray p=items.getJSONArray(i);return new String[]{p.getString(0),p.getString(1)};
    }
    private void guidedPrompt(String prompt,int role){
        LinearLayout line=a.box(false);
        line.setGravity(Gravity.CENTER_VERTICAL);
        a.wide(line,a.txt(prompt,19,PaperActivity.ink,true));
        a.add(a.body,line,-2);
    }
    private void answers(String[] options,int correct,int seed,String explanation,Runnable next){
        List<Integer> order=new ArrayList<>();for(int i=0;i<options.length;i++)order.add(i);
        Collections.shuffle(order,new Random(58L+seed*79L));
        LinearLayout choices=a.screen.equals("cases")?a.body:a.secondary();if(choices!=a.body)heading(choices,"选一个答案");
        PracticeGrid endings=null;
        if(!answered && a.screen.equals("cases")){
            if(choices==a.body)text(choices,"选一个词填进去",15,PaperActivity.muted);
            a.gap(choices,8);endings=new PracticeGrid(a,false);a.add(choices,endings,-2);
        }
        if(!answered)for(int index:order){
            boolean missed=index==wrongOption;
            Runnable select=()->{
                answered=index==correct;wrongOption=answered?-1:index;
                feedback=answered?"答对了。\n"+explanation:"再试一次。";redraw();
            };
            View choice=endings==null?a.action(options[index],0,false,select):
                    token(options[index],false,options[index],select);
            if(missed){
                choice.setEnabled(false);
                choice.setBackground(a.surface(PaperActivity.paper,2,PaperActivity.line));
                choice.setContentDescription(options[index]+"，刚才选错了");
            }
            if(endings!=null)endings.addView(choice);
            else {
                a.gap(choices,4);
                // Full-width row keeps the target independent of label length.
                choice.setTag("desk.answer."+index);
                choice.setMinimumHeight(a.dp(40));
                ((LinearLayout)choice).setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                a.pad(choice,12,4,12,4);a.add(choices,choice,-2);
            }
        }
        if(!feedback.isEmpty()){a.gap(choices,10);text(choices,feedback,17,answered?PaperActivity.blue:PaperActivity.ink);}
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
        guidedPrompt(row.getString(2),1);
        LinearLayout playback=a.box(false);
        a.wide(playback,a.action("播放广播",R.drawable.s_audio,true,()->a.voice.playExtracted(line)));
        a.gap(playback,8);
        a.wide(playback,a.action("慢速重听",R.drawable.s_clock,false,()->a.voice.playSlow(line)));
        a.add(a.body,playback,-2);
        button(a.body,showAnswer?"收起原文":"查看原文",false,()->{showAnswer=!showAnswer;redraw();});
        if(showAnswer) {
            for(String sentence:line.split("(?<=[.!?])\\s+")){
                LinearLayout segment=a.box(false);segment.setGravity(Gravity.CENTER_VERTICAL);
                TextView script=a.serif(sentence,20,PaperActivity.ink);
                a.selectableWords(script,"radio");a.wide(segment,script);
                segment.addView(a.iconButton(R.drawable.s_audio,"朗读 "+sentence,()->a.voice.playExtracted(sentence)),a.dp(36),a.dp(36));
                a.add(a.body,segment,-2);
            }
        }
        answers(new String[]{row.getString(3),row.getString(4),row.getString(5)},0,practice,line+"\n"+row.getString(6),()->next("radio",list.length()));
        LinearLayout episodes=a.body;
        a.gap(episodes,8);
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
        if (!BuildConfig.OPPO_OFFLINE)
            a.row(episodes,"去官网读场景短文","城市读本可联网获取新篇目",R.drawable.s_book,
                ()->a.openSite("stories.html"));
    }
    private void cases()throws Exception{
        JSONArray list=data().getJSONArray("cases");JSONArray row=list.getJSONArray(Math.floorMod(practice,list.length()));
        text(a.body,"填词　·　第 "+(Math.floorMod(practice,list.length())+1)+" / "+list.length()+" 题",13,PaperActivity.muted);
        a.gap(a.body,10);guidedPrompt(row.getString(0).replace(" .","."),3);a.gap(a.body,8);
        if(answered){
            String sentence=row.getString(0).replace("___",row.getString(1)).replace(" .",".");
            button(a.body,"听完整句子",false,()->a.voice.playExtracted(sentence));
        }
        answers(new String[]{row.getString(1),row.getString(2),row.getString(3)},0,practice,row.getString(4),()->next("cases",list.length()));
        LinearLayout guide=a.secondary();
        if(guide==a.body)a.gap(guide,12);
        Workbench.band(a,guide,"六格速查","点格名查看例句");a.gap(guide,8);
        PracticeGrid grid=new PracticeGrid(a,true);
        JSONArray notes=data().getJSONArray("caseGuide");
        for(int i=0;i<notes.length();i++){
            JSONArray note=notes.getJSONArray(i);
            String name=note.getString(0);
            int number=i+1;
            LinearLayout cell=a.box(true);
            a.click(cell,PaperActivity.white,2,PaperActivity.line,()->caseNote(number,note,list));
            cell.setContentDescription(name+"，查看例句");a.pad(cell,8,4,8,4);
            LinearLayout line=a.box(false);line.setGravity(Gravity.CENTER_VERTICAL);
            String[] names=name.split(" · ",2);
            line.addView(a.txt(names[0],12,PaperActivity.blue,true));a.gap(line,7);
            a.wide(line,a.txt(names[1],14,PaperActivity.ink,true));
            a.sym(line,R.drawable.s_arrow,PaperActivity.muted,12);
            a.add(cell,line,-2);a.add(cell,a.serif(note.getString(1),12,PaperActivity.muted),-2);
            cell.setMinimumHeight(a.dp(40));
            grid.addView(cell);
        }
        a.add(guide,grid,-2);
        a.gap(guide,12);
        Workbench.band(a,guide,"常用语境","例词");
        for(int i=0;i<notes.length();i++){
            JSONArray note=notes.getJSONArray(i);
            int number=i+1;
            Workbench.lineItem(a,guide,0,number+"    "+note.optString(2),note.optString(5),
                    ()->caseNote(number,note,list));
        }
    }
    private void caseNote(int number,JSONArray note,JSONArray exercises){
        String line=note.optString(3),target=note.optString(5);
        LinearLayout content=a.box(true);a.pad(content,16,8,16,8);
        text(content,note.optString(1)+"　"+note.optString(2),16,PaperActivity.muted);
        a.gap(content,8);
        android.text.SpannableString marked=new android.text.SpannableString(line);
        int start=line.toLowerCase(java.util.Locale.ROOT).indexOf(target);
        if(start>=0)marked.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                start,start+target.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView example=a.serif(line,22,PaperActivity.ink);example.setText(marked);a.add(content,example,-2);
        text(content,note.optString(4),15,PaperActivity.muted);
        a.gap(content,8);
        button(content,"听例句",false,()->a.voice.playExtracted(line.replace("\u0301","")));
        new FeedbackDialog(a).setTitle(note.optString(0)).setView(content)
                .setNegativeButton("返回",null).setPositiveButton("练这个格",(d,w)->{
                    for(int offset=1;offset<=exercises.length();offset++){
                        int index=Math.floorMod(practice+offset,exercises.length());
                        if(exercises.optJSONArray(index).optInt(5)==number){
                            practice=index;prefs().edit().putInt("desk.cursor.cases",index).apply();clear();redraw();break;
                        }
                    }
                }).show();
    }
    private void puzzle()throws Exception{
        JSONArray units=data().getJSONArray("units");int count=(units.length()-1)*3,index=Math.floorMod(practice,count);
        JSONObject unit=units.getJSONObject(1+index/3);
        JSONArray items=unit.getJSONArray("items");
        String[] pair=pair(items,index%3);
        Workbench.band(a,a.body,unit.getString("title"),"第 "+(index+1)+" / "+count+" 句");
        a.gap(a.body,8);
        String[] words=pair[0].split(" +");guidedPrompt("把这句中文拼成俄语",2);text(a.body,pair[1],20,PaperActivity.ink);
        List<String> assembled=new ArrayList<>();for(int n:tiles)if(n>=0&&n<words.length)assembled.add(words[n]);
        a.gap(a.body,12);
        LinearLayout sheet=a.box(true);
        sheet.setBackground(a.surface(PaperActivity.panel,2,PaperActivity.line));a.pad(sheet,12,8,12,8);a.add(a.body,sheet,-2);
        if(assembled.isEmpty()){
            text(sheet,"按顺序选词",16,PaperActivity.muted);sheet.setMinimumHeight(a.dp(40));sheet.setGravity(Gravity.CENTER_VERTICAL);
        }else if(answered){
            a.add(sheet,a.serif(String.join(" ",assembled),22,PaperActivity.ink),-2);
        }else{
            PracticeGrid selected=new PracticeGrid(a,false);
            for(int i=0;i<tiles.size();i++){
                final int position=i;
                String word=words[tiles.get(i)];
                selected.addView(token(word,true,"移回词库："+word,()->{tiles.remove(position);feedback="";redraw();}));
            }
            a.add(sheet,selected,-2);
        }
        List<Integer> order=new ArrayList<>();for(int i=0;i<words.length;i++)order.add(i);
        Collections.shuffle(order,new Random(index+83));if(words.length>1&&order.get(0)==0)Collections.rotate(order,1);
        LinearLayout tools=a.secondary();
        if(tools!=a.body)heading(tools,answered?"读一遍":assembled.size()==words.length?"核对句子":"可选的词");
        if(!answered){
            a.gap(tools,12);
            PracticeGrid bank=new PracticeGrid(a,false);
            for(int n:order)if(!tiles.contains(n))bank.addView(token(words[n],false,words[n],()->{feedback="";tiles.add(n);redraw();}));
            a.add(tools,bank,-2);
            PracticeGrid controls=new PracticeGrid(a,false);a.gap(tools,8);a.add(tools,controls,-2);
            if(!tiles.isEmpty())controls.addView(a.action("撤回一词",0,false,()->{feedback="";tiles.remove(tiles.size()-1);redraw();}));
            if(assembled.size()==words.length)controls.addView(a.action("核对",0,true,()->{
                answered=String.join(" ",assembled).equals(pair[0]);feedback=answered?"拼对了。":"和课文的语序有点不同。点上面的词，把它移回来再排。";redraw();
            }));
        }
        if(!feedback.isEmpty())text(a.body,feedback,17,PaperActivity.ink);
        if(answered){button(tools,"听整句",false,()->a.voice.playExtracted(pair[0]));button(tools,"下一句",true,()->next("puzzle",count));}
        LinearLayout sequence=a.body;
        a.gap(sequence,12);
        Workbench.band(a,sequence,"本组练习","中文提示");
        for(int i=0;i<items.length();i++){
            int target=index-index%3+i;
            boolean active=target==index;
            Workbench.lineItem(a,sequence,active?R.drawable.s_arrow:0,
                (target+1)+"    "+items.getJSONArray(i).getString(1),
                active?(answered?"已核对":"当前"):"",null);
        }
        a.gap(tools,12);
        Workbench.band(a,tools,"拼句进度",assembled.size()+" / "+words.length+" 词");
        for(int i=0;i<words.length;i++){
            boolean used=i<assembled.size();
            Workbench.lineItem(a,tools,0,(i+1)+"    "+(used?assembled.get(i):"—"),
                    answered?"已核对":used?"已选":i==assembled.size()?"待选":"",null);
        }
    }
    private View token(String label,boolean chosen,String description,Runnable open){
        TextView word=a.serif(label,19,chosen?PaperActivity.white:PaperActivity.ink);
        a.click(word,chosen?PaperActivity.blue:PaperActivity.white,2,PaperActivity.line,open);
        a.pad(word,14,7,14,7);word.setMinimumWidth(a.dp(36));word.setMinimumHeight(a.dp(36));
        word.setGravity(Gravity.CENTER);word.setContentDescription(description);return word;
    }
    private String readingLabel="城市读本";
    String taskLabel(String screen){
        if("course".equals(screen))return trail.taskLabel();
        if("readings".equals(screen))return readingLabel;
        JSONArray list=content==null?null:content.optJSONArray("puzzle".equals(screen)?"units":screen);
        int count=list==null?0:list.length();
        if("puzzle".equals(screen))count=(count-1)*3;
        return TITLES[module(screen)]+(count>0?"   "+(Math.floorMod(practice,count)+1)+"/"+count:"");
    }
    private void readings()throws Exception{
        LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
        for(JSONArray list:new JSONArray[]{data().getJSONArray("local"),new JSONArray(prefs().getString("desk.feed","[]"))})
            for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);rows.putIfAbsent(item.getString("id"),item);}
        List<JSONObject> articles=new ArrayList<>(rows.values());reading=Math.floorMod(reading,articles.size());
        JSONObject item=articles.get(reading);
        String ru=item.getString("ru").trim();
        String[] parts=ru.split("(?<=[.!?…])\\s+");
        readingLabel="短文 "+(reading+1)+"/"+articles.size()+" · "+parts.length+" 句";
        Workbench.band(a,a.body,item.getString("title"),parts.length+" 句");
        for(int i=0;i<parts.length;i++){
            final String phrase=parts[i];
            LinearLayout segment=a.box(false);a.pad(segment,8,4,4,4);
            segment.addView(Workbench.cell(a,String.format(java.util.Locale.ROOT,"%02d",i+1),12,PaperActivity.muted,false),a.dp(28),-2);
            TextView text=a.txt(phrase,14,PaperActivity.ink,false);text.setLineSpacing(a.dp(4),1);
            a.selectableWords(text,"readings");a.wide(segment,text);a.gap(segment,8);
            segment.addView(a.iconButton(R.drawable.s_audio,"朗读第 "+(i+1)+" 句",
                    ()->a.voice.playExtracted(phrase)),a.dp(36),a.dp(36));
            a.add(a.body,segment,-2);a.rule(a.body);
        }
        PracticeGrid actions=new PracticeGrid(a,true);a.gap(a.body,8);
        actions.addView(a.action("听原文",R.drawable.s_audio,false,()->a.voice.playExtracted(ru)));
        actions.addView(a.action(showAnswer?"收起译文":"看译文和用法",0,false,()->{showAnswer=!showAnswer;redraw();}));
        a.add(a.body,actions,-2);
        if(showAnswer){
            a.gap(a.body,12);Workbench.band(a,a.body,"译文与用法","");
            for(String value:new String[]{item.getString("zh"),item.getString("note")}){
                TextView row=a.txt(value,14,PaperActivity.ink,false);a.pad(row,8,8,8,8);
                a.add(a.body,row,-2);a.rule(a.body);
            }
        }
        java.util.Set<String> tokens=new java.util.LinkedHashSet<>();
        for(String word:ru.split("[^\\p{IsCyrillic}\\u0301-]+")){
            if(word.replace("\u0301","").length()>=3)tokens.add(word);
            if(tokens.size()==6)break;
        }
        if(!tokens.isEmpty()){
            a.gap(a.body,12);Workbench.band(a,a.body,"文中词语","点词查义");
            for(String word:tokens)Workbench.lineItem(a,a.body,R.drawable.s_search,word,"",
                    ()->a.lookupSelection(word,"readings"));
        }
        LinearLayout list=a.secondary();if(list==a.body)a.gap(list,12);
        Workbench.band(a,list,"篇目",(reading+1)+" / "+articles.size());
        for(int i=0;i<articles.size();i++){
            final int n=i;
            LinearLayout row=Workbench.lineItem(a,list,i==reading?R.drawable.s_arrow:R.drawable.s_book,
                articles.get(i).getString("title"),i==reading?"正在读":"",()->{reading=n;showAnswer=false;redraw();});
            row.setSelected(i==reading);row.setBackground(TideControls.navigation(a,true));
        }
        if (BuildConfig.OPPO_OFFLINE) return;
        TextView hint=a.txt("当前离线，可继续阅读本机篇目。",13,PaperActivity.muted,false);
        hint.setTag("network.note");a.add(list,hint,-2);
        button(list,fetching?"正在取新篇目…":"从词汐网站取新篇目",false,this::refresh);
        View fetch=list.getChildAt(list.getChildCount()-1);
        fetch.setTag("readings.fetch");fetch.setActivated(fetching);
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
        if(BuildConfig.OPPO_OFFLINE || fetching || a.feedback.offline())return;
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
