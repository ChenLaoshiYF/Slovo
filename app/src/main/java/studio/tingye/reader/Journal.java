package studio.tingye.reader;

import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.JSONObject;
import static studio.tingye.reader.Atelier.*;

/** A quiet shell for study. The same content lives in the optional compact reader. */
final class Journal {
    // Let the postcard and the active word breathe on a tall, two-column spread.
    static boolean tallPage(WordActivity a) {
        android.content.res.Configuration c=a.getResources().getConfiguration();
        return a.frosted && a.docked() && c.screenHeightDp>c.screenWidthDp*1.23f
            && c.screenHeightDp>=1080 && ("desk".equals(a.screen)||"home".equals(a.screen));
    }
    private static TextView title(WordActivity a,String text,int sp,int ink){
        TextView v=a.txt(text,sp,ink,true);v.setTextSize(sp);return v;
    }
    static void header(WordActivity a,String name,boolean back,Runnable fn,Runnable capture){
        boolean front="desk".equals(a.screen)&&a.data!=null&&!back;
        LinearLayout r=a.bar;
        a.pad(r,back?4:16,0,8,0);
        if(back)r.addView(a.iconButton(R.drawable.s_back,"返回",fn),a.dp(48),a.dp(48));
        if(front){
            Calendar cal=Calendar.getInstance();
            String month=new java.text.SimpleDateFormat("M月d日  EEEE",Locale.SIMPLIFIED_CHINESE).format(cal.getTime());
            TextView stamp=a.serif("Дневник",21,INK);
            stamp.setTypeface(Typeface.create("serif",Typeface.ITALIC));r.addView(stamp);
            a.gap(r,12);a.wide(r,a.txt(month,12,FADE,false));
        }else{
            TextView heading=title(a,name,back?17:19,INK);
            heading.setSingleLine();heading.setEllipsize(TextUtils.TruncateAt.END);
            if(a.getResources().getConfiguration().screenWidthDp<360&&a.screen.equals("home"))heading.setTextSize(15);
            a.wide(r,heading);
        }
        if(capture!=null)r.addView(a.iconButton(R.drawable.s_camera,"拍照取词",capture),a.dp(48),a.dp(48));
        if((front||a.screen.equals("atlas"))&&a.data!=null&&!back){
            r.addView(a.iconButton(R.drawable.s_gear,"设置",()->a.show("settings")),a.dp(44),a.dp(44));
        }
        a.add(a.shell,r,front?54:52);
    }
    static void tabs(WordActivity a,String current,Consumer<String> select){
        if(PaperActivity.tabIndex(current)<0){a.nav=a.box(false);return;}
        float before=a.nav instanceof LiquidDock?((LiquidDock)a.nav).positionNow():-1;
        LiquidDock rail=new LiquidDock(a,current,before,select);
        a.nav=rail;rail.mount();
    }
    static boolean exposed(WordActivity a,View v){
        while(v!=null&&v!=a.shell){
            if(v.getBackground()!=null){
                android.graphics.drawable.Drawable d=v.getBackground();
                if(!(d instanceof android.graphics.drawable.ColorDrawable)||d.getAlpha()>120)return false;
            }
            if(v==a.body||v==a.sideBody)break;
            v=v.getParent() instanceof View?(View)v.getParent():null;
        }
        return true;
    }
    static void band(WordActivity a,LinearLayout p,String text,String sub){
        if(p.getChildCount()!=0)a.gap(p,12);
        LinearLayout r=a.box(false);
        boolean open=exposed(a,p);
        if(open){
            r.setBackground(paper(a,0x9cfffdf6,0x65ffffff,15));
            r.setGravity(Gravity.CENTER_VERTICAL);
            a.pad(r,10,6,10,6);
        }else a.pad(r,3,6,3,9);
        a.wide(r,title(a,text,16,INK));
        if(sub!=null&&!sub.isEmpty()){
            a.gap(r,8);
            TextView note=a.txt(sub,12,FADE,false);
            note.setMaxWidth(a.dp(Math.min(290,(int)((a.docked()?.27:.46)*a.getResources().getConfiguration().screenWidthDp))));
            note.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);r.addView(note);
        }
        a.add(p,r,-2);
        if(open)a.gap(p,6);
    }
    static LinearLayout item(WordActivity a,LinearLayout p,int glyph,String name,String desc,Runnable action,boolean under){
        boolean clickable=action!=null;
        LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);
        boolean folio=tallPage(a);
        a.pad(row,6,7,6,7);row.setMinimumHeight(a.dp(clickable?(folio?64:52):36));
        if(glyph!=0&&glyph!=R.drawable.s_arrow){
            int d=a.dp(folio?34:under?32:27);
            row.addView(image(a,"今日斩词".equals(name)?CARDS:symbol(name,glyph)),d,d);a.gap(row,11);
        }
        LinearLayout stack=a.box(true);a.wide(row,stack);
        a.add(stack,a.txt(name,folio?15:14,INK,under),-2);
        if(desc!=null&&!desc.isEmpty()){
            TextView aside=a.txt(desc,folio?13:12,FADE,false);
            if(under||desc.length()>20){a.gap(stack,4);a.add(stack,aside,-2);}
            else{
                a.gap(row,8);aside.setMaxWidth(a.dp(a.docked()?198:Math.min(179,(int)(a.getResources().getConfiguration().screenWidthDp*.43))));
                aside.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);row.addView(aside);
            }
        }
        if(clickable){
            a.gap(row,9);ImageView arrow=image(a,NEXT);arrow.setAlpha(.64f);row.addView(arrow,a.dp(15),a.dp(15));
            row.setContentDescription(name);
            if(android.os.Build.VERSION.SDK_INT>=30&&desc!=null&&!desc.isEmpty())row.setStateDescription(desc);
            a.click(row,0,0,0,action);
        }
        a.add(p,row,-2);a.rule(p);return row;
    }
    static LinearLayout page(WordActivity a,LinearLayout host){
        LinearLayout block=a.box(true);a.pad(block,14,12,14,12);
        block.setBackground(paper(a,GLAZE,0xaaffffff,24));a.add(host,block,-2);return block;
    }
    private static void shortcut(WordActivity a,LinearLayout host,int asset,String label,Runnable run,boolean paired){
        LinearLayout v=a.box(!paired);v.setGravity(paired?Gravity.START|Gravity.CENTER_VERTICAL:Gravity.CENTER);
        v.setContentDescription(label);v.setMinimumHeight(a.dp(48));
        a.pad(v,paired?8:1,tallPage(a)?11:5,1,tallPage(a)?11:5);
        int side=a.dp(paired?28:tallPage(a)?48:a.getResources().getConfiguration().screenWidthDp<360?34:39);
        v.addView(image(a,asset),side,side);a.gap(v,paired?8:6);
        TextView text=a.txt(label,13,INK,false);text.setGravity(Gravity.CENTER);
        v.addView(text);a.click(v,0,0,0,run);a.wide(host,v);
    }
    static void discover(WordActivity a,LinearLayout host,Runnable sound,Runnable puzzle,Runnable cases,Runnable read){
        android.content.res.Configuration c=a.getResources().getConfiguration();
        boolean paired=c.screenWidthDp-32 < 4*(52*c.fontScale+11);
        LinearLayout row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);a.add(host,row,-2);
        shortcut(a,row,RADIO,"听力电台",sound,paired);shortcut(a,row,PUZZLE,"拼句台",puzzle,paired);
        if(paired){row=a.box(false);row.setGravity(Gravity.CENTER_VERTICAL);a.add(host,row,-2);}
        shortcut(a,row,CASES,"格的用法",cases,paired);shortcut(a,row,OPEN,"城市读本",read,paired);
    }
    private static Bitmap scene;
    static final class Postcard extends FrameLayout {
        final Path edge=new Path();final Paint ink=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
        final RectF frame=new RectF();final Paint veil=new Paint();final WordActivity a;
        Postcard(WordActivity a){
            super(a);this.a=a;setWillNotDraw(false);
            if(scene==null){
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=a.getResources().getDisplayMetrics().widthPixels<900?2:1;
                scene=BitmapFactory.decodeResource(a.getResources(),R.drawable.neva_evening,opt);
            }
        }
        protected void onSizeChanged(int w,int h,int oldW,int oldH){
            perimeter(edge,0,0,w,h,a.dp(26));
            float s=Math.max((float)w/scene.getWidth(),(float)h/scene.getHeight());
            float x=(w-scene.getWidth()*s)*.68f,y=(h-scene.getHeight()*s)*.56f;
            frame.set(x,y,x+scene.getWidth()*s,y+scene.getHeight()*s);
            if(w>0)veil.setShader(new LinearGradient(0,0,w*.65f,0,new int[]{0xffffefda,0xe5fff1df,0x00fff4e6},
                new float[]{0,.49f,1},Shader.TileMode.CLAMP));
        }
        protected void onDraw(Canvas c){
            int save=c.save();c.clipPath(edge);c.drawBitmap(scene,null,frame,ink);c.drawPaint(veil);c.restoreToCount(save);
        }
    }
    static void ride(WordActivity a,LinearLayout host,int stage,int n,int step,String name,Runnable map,Runnable go){
        Postcard cover=new Postcard(a);
        boolean tall=tallPage(a);
        LinearLayout left=a.box(true);a.pad(left,tall?24:17,15,12,16);
        cover.addView(left,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
        TextView route=a.txt("俄语闯关   /   "+Math.min(stage+1,n)+" · "+n,12,BRICK,true);
        a.add(left,route,-2);a.gap(left,7);
        TextView word=title(a,name,22,INK);
        word.setMaxWidth(a.dp(196));word.setMaxLines(2);
        left.addView(word);a.gap(left,16);
        LinearLayout launch=a.box(false);launch.setGravity(Gravity.CENTER);
        ImageView train=image(a,TRAIN);launch.addView(train,a.dp(22),a.dp(22));a.gap(launch,6);
        TextView caption=a.txt(stage>=n?"再练一遍":step>0?"继续第 "+(step+1)+" 题":"开始练习",14,INK,true);
        caption.setTextColor(Color.WHITE);launch.addView(caption);
        launch.setMinimumHeight(a.dp(48));a.pad(launch,13,0,15,0);
        launch.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x50ffffff),
            paper(a,0xff155956,0,28),paper(a,-1,0,28)));
        launch.setContentDescription("第 "+Math.min(stage+1,n)+" 关 "+name+" "+caption.getText());
        launch.setTag("desk.resume");a.touchAction(launch,go);left.addView(launch,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout index=a.box(false);a.pad(index,10,4,10,4);index.setGravity(Gravity.CENTER);
        index.addView(image(a,MAP),a.dp(21),a.dp(21));a.gap(index,5);
        index.addView(a.txt("关卡地图",12,INK,true));index.setTag("desk.route");index.setContentDescription("俄语闯关");
        index.setMinimumHeight(a.dp(48));a.touchAction(index,map);index.setBackground(button(a,false,false));
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.TOP);
        lp.rightMargin=a.dp(10);lp.topMargin=a.dp(10);cover.addView(index,lp);
        cover.setMinimumHeight(a.dp(tall?283:a.docked()?206:157));a.add(host,cover,-2);
    }
    static void book(WordActivity a,LinearLayout surface,Lexicon.Book b,boolean current,int learned){
        LinearLayout row=a.box(false);a.pad(row,10,9,12,9);row.setGravity(Gravity.CENTER_VERTICAL);
        int res=a.getResources().getIdentifier(b.cover,"drawable",a.getPackageName());
        ImageView cover=new ImageView(a);
        if(res!=0)cover.setImageResource(res);else set(cover,BOOKS);
        cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(cover,a.dp(50),a.dp(68));a.gap(row,13);
        LinearLayout info=a.box(true);a.wide(row,info);
        a.add(info,a.txt(b.title,16,INK,true),-2);a.gap(info,6);
        a.add(info,a.txt((current?"在学  ·  ":"")+learned+" / "+b.words.size()+" 词",13,current?PINE:FADE,false),-2);
        if(!b.words.isEmpty()){
            ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(b.words.size());bar.setProgress(learned);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(PINE));a.gap(info,7);a.add(info,bar,4);
        }
        a.gap(row,10);row.addView(image(a,current?YES:NEXT),a.dp(current?23:17),a.dp(current?23:17));
        row.setSelected(current);row.setContentDescription(b.title);row.setTooltipText(b.sub);
        if(android.os.Build.VERSION.SDK_INT>=30)row.setStateDescription((current?"在学，":"")+learned+" / "+b.words.size()+" 词");
        a.glass(row,false,()->a.choose(b));a.add(surface,row,-2);a.gap(surface,9);
    }
    static void story(WordActivity a,LinearLayout host,JSONObject story,Runnable read)throws Exception{
        String ru=story.getString("ru");
        band(a,host,"今日短文","城市读本");
        LinearLayout paper=page(a,host);
        LinearLayout title=a.box(false);
        a.wide(title,a.txt(story.getString("title"),15,INK,true));
        title.addView(image(a,NEXT),a.dp(18),a.dp(18));
        title.setContentDescription("读这篇："+story.getString("title"));a.click(title,0,0,0,read);
        title.setMinimumHeight(a.dp(42));a.add(paper,title,-2);
        TextView s=a.serif(ru,20,INK);s.setLineSpacing(a.dp(3),1.05f);
        a.add(paper,s,-2);a.selectableWords(s,"desk");a.gap(paper,10);
        TextView zh=a.txt(story.getString("zh")+"\n"+story.getString("note"),14,FADE,false);zh.setVisibility(View.GONE);
        LinearLayout r=a.box(false);
        View hear=a.action("听原文",R.drawable.s_audio,false,()->a.voice.playExtracted(ru));hear.setContentDescription("听今日短文");a.wide(r,hear);a.gap(r,8);
        LinearLayout translate=a.box(false);translate.setTag("compact.action");translate.setMinimumHeight(a.dp(48));
        translate.setContentDescription("看译文");translate.setGravity(Gravity.CENTER);
        translate.addView(image(a,QUILL),a.dp(20),a.dp(20));a.gap(translate,6);
        TextView more=a.txt("看译文",13,PINE,true);more.setGravity(Gravity.CENTER);translate.addView(more);
        a.glass(translate,false,()->{
            boolean fold=zh.getVisibility()==View.VISIBLE;zh.setVisibility(fold?View.GONE:View.VISIBLE);
            more.setText(fold?"看译文":"收起译文");translate.setContentDescription(more.getText());
            if(!fold){show(zh);zh.post(()->zh.requestRectangleOnScreen(new Rect(0,0,zh.getWidth(),zh.getHeight()),false));}
        });
        a.wide(r,translate);a.add(paper,r,-2);a.pad(zh,2,11,2,3);a.add(paper,zh,-2);
    }
}
