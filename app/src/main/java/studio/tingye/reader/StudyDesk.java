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
    private void open(int i){
        clear();if(i==0){trail.open();return;}practice=prefs().getInt("desk.cursor."+MODULES[i],0);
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
    private void courseBanner(LinearLayout host,int next,JSONObject unit,boolean wide)throws Exception{
        String sample=pair(unit.getJSONArray("items"),0)[0];
        LinearLayout clip=a.box(true,14);
        LinearLayout copy=a.box(true);
        FrameLayout frame=new FrameLayout(a){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                // Size the spread to its text; a photograph's intrinsic height can be thousands of pixels.
                copy.measure(widthSpec,MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(copy.getMeasuredHeight(),MeasureSpec.EXACTLY));
            }
        };
        android.widget.ImageView image=new android.widget.ImageView(a);
        image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        image.setImageBitmap(FieldArt.bitmap(a.getResources(),R.drawable.desk_baikal));
        frame.addView(image,-1,-1);
        View shade=new View(a);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xed112d3c,0xc025434f,0x30213b43}));
        frame.addView(shade,-1,-1);

        int inset=wide?24:17;
        a.pad(copy,inset,12,inset,12);
        copy.setGravity(Gravity.BOTTOM);
        copy.setMinimumHeight(a.dp(wide?198:120));
        text(copy,unit.getString("level")+"  ·  第 "+(next+1)+" 关",13,0xffd8e8e8);
        a.gap(copy,7);
        a.add(copy,a.serif(sample,wide?32:(sample.length()>26?22:25),0xfffafdf8),-2);
        a.gap(copy,6);
        LinearLayout foot=a.box(false);
        a.wide(foot,a.txt(unit.getString("title"),15,0xfff2f6f1,true));
        foot.addView(a.txt(completed()>next?"重练  →":"继续闯关  →",13,0xfff3f6df,true));
        a.add(copy,foot,-2);
        frame.addView(copy,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        // Let the text measure the picture so large system type can grow the card.
        clip.addView(frame,-1,-2);
        clip.setFocusable(true);clip.setContentDescription("进入本课："+unit.getString("title"));
        a.touchAction(clip,()->trail.start(next));a.add(host,clip,-2);
    }

    private void deskTile(PracticeGrid list,String title,String detail,int icon,int color,Runnable go){
        LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);
        a.click(row,0x00ffffff,10,0,go);row.setContentDescription(title);
        a.pad(row,6,3,2,3);row.setMinimumHeight(a.dp(48));
        a.sym(row,icon,color,20);a.gap(row,9);
        LinearLayout labels=a.box(true);
        a.add(labels,a.txt(title,15,PaperActivity.ink,true),-2);
        a.gap(labels,2);text(labels,detail,12,PaperActivity.muted);
        a.wide(row,labels);list.addView(row);
    }

    private void shortcuts(LinearLayout host,boolean compact){
        boolean iconsOnly=!compact && a.getResources().getConfiguration().screenWidthDp<500;
        LinearLayout row=null;
        for(int i=1;i<MODULES.length;i++){
            if(i==1 || compact && i==3){row=a.box(false);a.add(host,row,-2);}
            final int n=i;
            LinearLayout item=a.box(iconsOnly);item.setGravity(compact?Gravity.CENTER_VERTICAL:Gravity.CENTER);
            a.click(item,0x00ffffff,8,0,()->open(n));item.setContentDescription(TITLES[i]);
            item.setMinimumHeight(a.dp(iconsOnly?58:48));a.pad(item,compact?9:1,3,compact?5:1,3);
            android.widget.ImageView icon=a.icon(GLYPHS[i],COLORS[i]);
            icon.setBackground(a.surface(TINTS[i],7,0));a.pad(icon,4,4,4,4);
            item.addView(icon,a.dp(24),a.dp(24));a.gap(item,4);
            item.addView(a.txt(TITLES[i],compact?14:12,COLORS[i],true));
            a.wide(row,item);
        }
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
        LinearLayout frame=a.box(true,14);
        frame.setBackground(a.surface(0xeffbfcf6,14,0x758ca69c));
        a.add(host,frame,-2);
        LinearLayout search=a.box(false);
        search.setGravity(Gravity.CENTER_VERTICAL);
        a.pad(search,13,0,1,0);
        search.setMinimumHeight(a.dp(48));
        a.sym(search,R.drawable.s_search,COLORS[0],18);a.gap(search,9);
        TextView hint=a.txt("查俄语、中文或问老师",15,PaperActivity.muted,false);
        a.wide(search,hint);
        search.setContentDescription("展开查询书框");
        search.setFocusable(true);a.touchAction(search,()->focus(search));
        search.addView(a.iconButton(R.drawable.s_camera,"拍照查词",a::photoMenu),a.dp(48),a.dp(48));
        a.add(frame,search,-2);
    }

    private void openReading(int n){reading=n;open(4);}
    void home(){
        try{
            android.content.res.Configuration config=a.getResources().getConfiguration();
            boolean wide=config.screenWidthDp>=760 && config.screenWidthDp/Math.max(1f,config.fontScale)>=660;
            boolean compact=config.screenWidthDp/Math.max(1f,config.fontScale)<335;
            LinearLayout course=a.body, practicePane=a.body;
            if(wide){
                a.pad(a.body,20,12,20,18);
                LinearLayout columns=a.box(false);columns.setGravity(Gravity.TOP);
                course=a.box(true);practicePane=a.box(true);
                columns.addView(course,new LinearLayout.LayoutParams(0,-2,1.36f));a.gap(columns,22);
                columns.addView(practicePane,new LinearLayout.LayoutParams(0,-2,1));a.add(a.body,columns,-2);
            }else a.gap(a.body,4);
            search(course);
            if(!wide)shortcuts(course,compact);
            JSONArray units=trail.units();int next=Math.min(completed(),units.length()-1);
            LinearLayout courseHeading=a.box(false);courseHeading.setMinimumHeight(a.dp(48));
            a.click(courseHeading,0x00ffffff,8,0,()->open(0));courseHeading.setContentDescription("中文学俄语");
            a.wide(courseHeading,a.txt("中文学俄语",16,PaperActivity.ink,true));
            courseHeading.addView(a.txt("闯关地图  ·  "+Math.min(completed(),units.length())+"/"+units.length()+"  ›",13,COLORS[0],true));
            a.add(course,courseHeading,-2);
            courseBanner(course,next,units.getJSONObject(next),wide);

            a.gap(practicePane,wide?0:3);
            TextView label=a.txt("今日练习",16,PaperActivity.ink,true);
            label.setMinimumHeight(a.dp(wide?48:32));a.add(practicePane,label,-2);
            PracticeGrid list=new PracticeGrid(a,true);
            list.setBackground(a.surface(0xbffafbf6,14,0));a.pad(list,5,4,5,4);a.add(practicePane,list,-2);
            int due=a.data.due();
            deskTile(list,"今日斩词",due>0?due+" 词待复习":"可学 "+a.data.newRemaining()+" 个新词",R.drawable.s_home,COLORS[0],()->a.show("home"));
            deskTile(list,"在俄生活","120 个场景",R.drawable.desk_read,COLORS[1],()->a.show("life"));
            deskTile(list,"俄语对话","情景陪练",R.drawable.s_book,COLORS[4],()->a.show("role_chat"));
            deskTile(list,"发音入门","重音与音标",R.drawable.s_audio,COLORS[3],a::openPronunciation);
            deskTile(list,"易错辨析","100 组正误对比",R.drawable.s_check,COLORS[2],()->a.show("errors"));
            deskTile(list,"专业词汇","26 个专业",R.drawable.s_shelf,COLORS[0],a.topics::professionalDesk);
            if(wide){
                a.gap(practicePane,16);a.add(practicePane,a.txt("专项练习",17,PaperActivity.ink,true),-2);
                a.gap(practicePane,3);shortcuts(practicePane,true);
                JSONArray local=data().getJSONArray("local");int day=Math.floorMod(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR),local.length());
                JSONObject story=local.getJSONObject(day);a.gap(course,15);
                LinearLayout storyLink=a.box(true);a.click(storyLink,0x00ffffff,8,0,()->openReading(day));
                storyLink.setContentDescription("读这篇："+story.getString("title"));a.pad(storyLink,2,5,3,7);
                LinearLayout header=a.box(false);a.wide(header,a.txt(story.getString("title"),16,PaperActivity.ink,true));
                header.addView(a.txt("城市读本  ›",13,COLORS[4],true));a.add(storyLink,header,-2);
                a.gap(storyLink,10);
                String original=story.getString("ru");
                a.add(storyLink,a.serif(original,21,PaperActivity.ink),-2);
                a.add(course,storyLink,-2);
                LinearLayout actions=a.box(false);
                actions.addView(a.iconButton(R.drawable.s_audio,"听今日短文",()->a.voice.playExtracted(original)),a.dp(48),a.dp(48));
                TextView toggle=a.txt("看译文",14,COLORS[4],true);
                TextView meaning=a.txt(story.getString("zh")+"\\n"+story.getString("note"),15,PaperActivity.ink,false);
                meaning.setVisibility(View.GONE);a.pad(meaning,4,2,5,9);
                a.touchAction(toggle,()->{
                    boolean hide=meaning.getVisibility()==View.VISIBLE;
                    meaning.setVisibility(hide?View.GONE:View.VISIBLE);
                    toggle.setText(hide?"看译文":"收起译文");
                });
                a.pad(toggle,9,0,12,0);actions.addView(toggle,-2,a.dp(48));a.add(course,actions,-2);
                a.add(course,meaning,-2);
                soundCheck(practicePane);
            }
        }catch(Exception e){a.fail(e);}
    }
    private void soundCheck(LinearLayout host){
        List<PronunciationExercises.Item> tasks=new ArrayList<>(PronunciationExercises.items.values());
        int day=java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        PronunciationExercises.Item item=tasks.get(day%tasks.size());
        a.gap(host,16);a.rule(host);
        LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);
        a.wide(row,a.txt("听音辨一辨",16,PaperActivity.ink,true));
        row.addView(a.serif(item.word,19,PaperActivity.blue));
        row.addView(a.iconButton(R.drawable.s_audio,"听辨单词",()->a.voice.play(item.word)),a.dp(48),a.dp(48));a.add(host,row,-2);
        text(host,item.prompt,14,PaperActivity.muted);a.gap(host,6);
        TextView answer=a.txt("",14,PaperActivity.blue,false);
        LinearLayout options=a.box(false);
        List<String> choices=java.util.Arrays.asList(item.answer,item.other,item.third);
        Collections.shuffle(choices,new Random(day));
        for(String option:choices){
            if(options.getChildCount()>0)a.gap(options,8);
            TextView b=a.txt(option,17,PaperActivity.ink,true);b.setGravity(Gravity.CENTER);b.setMinHeight(a.dp(48));
            a.click(b,0xd7ffffff,12,0,()->{
                boolean ok=option.equals(item.answer);
                b.setBackground(a.surface(ok?0xffcde9de:0xfff5ded3,12,0));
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
            a.gap(a.body,8);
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
                choice.setBackground(a.surface(0xfff5e4d8,14,0xffbf8774));
                choice.setContentDescription(options[index]+"，刚才选错了");
            }
            if(endings!=null)endings.addView(choice);
            else {a.gap(choices,6);a.add(choices,choice,-2);}
        }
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
            for(String sentence:line.split("(?<=[.!?])\\s+")){
                LinearLayout segment=a.box(false);segment.setGravity(Gravity.CENTER_VERTICAL);
                TextView script=a.serif(sentence,20,PaperActivity.ink);
                a.selectableWords(script,"radio");a.wide(segment,script);
                segment.addView(a.iconButton(R.drawable.s_audio,"朗读 "+sentence,()->a.voice.playExtracted(sentence)),a.dp(48),a.dp(48));
                a.add(a.body,segment,-2);
            }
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
        if (!BuildConfig.OPPO_OFFLINE)
            a.row(episodes,"去官网读场景短文","城市读本可联网获取新篇目",R.drawable.s_book,
                ()->a.openSite("stories.html"));
    }
    private void cases()throws Exception{
        JSONArray list=data().getJSONArray("cases");JSONArray row=list.getJSONArray(Math.floorMod(practice,list.length()));
        text(a.body,"填词　·　第 "+(Math.floorMod(practice,list.length())+1)+" / "+list.length()+" 题",13,PaperActivity.muted);
        a.gap(a.body,10);a.add(a.body,a.serif(row.getString(0).replace(" .","."),22,PaperActivity.ink),-2);a.gap(a.body,8);
        if(answered){
            String sentence=row.getString(0).replace("___",row.getString(1)).replace(" .",".");
            button(a.body,"听完整句子",false,()->a.voice.playExtracted(sentence));
        }
        answers(new String[]{row.getString(1),row.getString(2),row.getString(3)},0,practice,row.getString(4),()->next("cases",list.length()));
        LinearLayout guide=a.secondary();
        a.gap(guide,14);a.rule(guide);a.gap(guide,8);
        a.add(guide,a.txt("六格速查",15,PaperActivity.ink,true),-2);
        PracticeGrid grid=new PracticeGrid(a,true);
        JSONArray notes=data().getJSONArray("caseGuide");
        for(int i=0;i<notes.length();i++){
            JSONArray note=notes.getJSONArray(i);
            String name=note.getString(0);
            int number=i+1;
            LinearLayout cell=a.box(true);
            a.click(cell,0x00ffffff,8,0,()->caseNote(number,note,list));
            cell.setContentDescription(name+"，查看例句");a.pad(cell,4,3,6,0);
            LinearLayout line=a.box(false);line.setGravity(Gravity.CENTER_VERTICAL);
            String[] names=name.split(" · ",2);
            line.addView(a.txt(names[0],12,COLORS[0],true));a.gap(line,7);
            a.wide(line,a.txt(names[1],14,PaperActivity.ink,true));
            a.sym(line,R.drawable.s_arrow,PaperActivity.muted,12);
            a.add(cell,line,-2);a.add(cell,a.serif(note.getString(1),14,PaperActivity.muted),-2);
            a.gap(cell,3);a.rule(cell);cell.setMinimumHeight(a.dp(48));
            grid.addView(cell);
        }
        a.add(guide,grid,-2);
    }
    private void caseNote(int number,JSONArray note,JSONArray exercises){
        String line=note.optString(3),target=note.optString(5);
        LinearLayout content=a.box(true);a.pad(content,22,5,22,9);
        text(content,note.optString(1)+"　"+note.optString(2),16,PaperActivity.muted);
        a.gap(content,13);
        android.text.SpannableString marked=new android.text.SpannableString(line);
        int start=line.toLowerCase(java.util.Locale.ROOT).indexOf(target);
        if(start>=0)marked.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                start,start+target.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView example=a.serif(line,22,PaperActivity.ink);example.setText(marked);a.add(content,example,-2);
        text(content,note.optString(4),15,PaperActivity.muted);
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
        String[] pair=pair(units.getJSONObject(1+index/3).getJSONArray("items"),index%3);
        String[] words=pair[0].split(" +");heading(a.body,"把这句中文拼成俄语");text(a.body,pair[1],20,PaperActivity.ink);
        List<String> assembled=new ArrayList<>();for(int n:tiles)if(n>=0&&n<words.length)assembled.add(words[n]);
        a.gap(a.body,12);
        LinearLayout sheet=a.box(true);
        sheet.setBackground(a.surface(0xffedf2e9,16,0xffbfcec0));a.pad(sheet,14,10,14,10);a.add(a.body,sheet,-2);
        if(assembled.isEmpty()){
            text(sheet,"按顺序点下面的词",16,PaperActivity.muted);sheet.setMinimumHeight(a.dp(64));sheet.setGravity(Gravity.CENTER_VERTICAL);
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
    }
    private View token(String label,boolean chosen,String description,Runnable open){
        TextView word=a.serif(label,19,chosen?0xffffffff:PaperActivity.ink);
        a.click(word,chosen?0xff325d54:0xfffaf8ee,12,chosen?0xff325d54:0xffb7c6b8,open);
        a.pad(word,14,7,14,7);word.setMinimumWidth(a.dp(48));word.setMinimumHeight(a.dp(48));
        word.setGravity(Gravity.CENTER);word.setContentDescription(description);return word;
    }
    private void readings()throws Exception{
        LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
        for(JSONArray list:new JSONArray[]{data().getJSONArray("local"),new JSONArray(prefs().getString("desk.feed","[]"))})
            for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);rows.putIfAbsent(item.getString("id"),item);}
        List<JSONObject> articles=new ArrayList<>(rows.values());reading=Math.floorMod(reading,articles.size());
        JSONObject item=articles.get(reading);heading(a.body,item.getString("title"));String ru=item.getString("ru");
        TextView original=a.serif(ru,23,PaperActivity.ink);a.selectableWords(original,"readings");a.add(a.body,original,-2);
        PracticeGrid actions=new PracticeGrid(a,true);a.gap(a.body,8);
        actions.addView(a.action("听原文",R.drawable.s_audio,false,()->a.voice.playExtracted(ru)));
        actions.addView(a.action(showAnswer?"收起译文":"看译文和用法",0,false,()->{showAnswer=!showAnswer;redraw();}));
        a.add(a.body,actions,-2);
        if(showAnswer){text(a.body,item.getString("zh"),18,PaperActivity.ink);a.gap(a.body,7);text(a.body,item.getString("note"),16,PaperActivity.muted);}
        LinearLayout list=a.secondary();heading(list,"选一篇");
        for(int i=0;i<articles.size();i++){final int n=i;a.row(list,articles.get(i).getString("title"),i==reading?"正在读":"",R.drawable.s_book,()->{reading=n;showAnswer=false;redraw();});}
        if (BuildConfig.OPPO_OFFLINE) return;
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
        if(BuildConfig.OPPO_OFFLINE || fetching)return;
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
