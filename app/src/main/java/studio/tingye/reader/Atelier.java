package studio.tingye.reader;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Pigment, paper, and the original two sheets of painted objects. Text is never rasterised. */
final class Atelier {
    static final int INK=0xff12343b,FADE=0xff425e63,PINE=0xff045860,BRICK=0xffa13b29,
        MILK=0xfffff9ef,EDGE=0x26507671,GLAZE=0xaafffef9,MIST=0x99fffcf6;
    static final String STILL="reading.still";
    static final int HOUSE=0,CARDS=1,BOOKS=2,LOOK=3,SATURN=4,MAP=5,RADIO=6,PUZZLE=7,CASES=8,
        OPEN=9,TEA=10,CHAT=11,PENCILS=12,CAMERA=13,GEAR=14,SOUND=15,YES=16,UNDO=17,
        RIBBON=18,TIME=19,QUILL=20,SEND=21,SKY=22,STAR=23,LANDS=24,NEXT=25,BACK=26,
        CROSS=27,PLUS=28,MENU=29,PLAY=30,PAUSE=31,LOCK=32,KEY=33,SLOW=34,BIRD=35,
        LAMP=36,HEART=37,HELP=38,COMPASS=39,MAIL=40,PHOTO=41,CUT=42,CLIP=43,MIC=44,
        SNOW=45,REDO=46,IDEA=47,TRAIN=48,FLOWER=49;
    private static final int[][] BOUNDS={
        {27,29,264,267},{272,55,502,261},{535,31,734,263},{764,37,973,268},{990,50,1247,251},
        {5,285,260,526},{267,293,502,517},{507,289,747,534},{752,281,971,535},{977,302,1251,520},
        {10,543,250,753},{260,546,508,759},{516,543,733,763},{748,547,985,748},{1000,537,1244,762},
        {20,769,265,1000},{282,781,493,987},{521,775,732,996},{792,772,951,997},{998,767,1231,998},
        {32,1002,259,1241},{260,1018,495,1221},{496,1009,746,1233},{751,1016,976,1228},{979,1007,1252,1234},
        {24,45,253,235},{268,45,496,236},{519,31,730,245},{763,22,981,249},{1003,40,1233,238},
        {41,269,229,489},{291,282,460,482},{519,258,715,493},{751,281,989,463},{992,279,1248,480},
        {10,513,262,759},{289,500,482,757},{504,527,743,737},{750,507,990,742},{1000,496,1235,748},
        {19,792,254,979},{261,767,503,979},{518,765,739,984},{764,750,977,987},{1021,747,1198,990},
        {13,989,255,1243},{268,1002,491,1228},{528,993,716,1244},{731,991,994,1235},{995,991,1238,1242},
        {48,33,320,358},{376,20,699,360},{750,28,1054,362},{1112,26,1409,358},
        {13,369,352,722},{407,371,706,722},{731,367,1074,721},{1103,370,1438,722},
        {15,727,345,1075},{374,725,708,1078},{751,732,1074,1078},{1098,727,1442,1078}
    };
    private static final Bitmap[] sheets=new Bitmap[3];
    static boolean on(Context c){
        while(c instanceof ContextWrapper && !(c instanceof PaperActivity)){
            Context base=((ContextWrapper)c).getBaseContext();if(base==c)break;c=base;
        }
        return c instanceof PaperActivity && ((PaperActivity)c).frosted;
    }
    static boolean motion(PaperActivity a){return ValueAnimator.areAnimatorsEnabled()&&!a.getPreferences(0).getBoolean(STILL,false);}
    static int tone(int rgb){
        if(rgb==PaperActivity.ink||rgb==PaperActivity.white)return INK;
        if(rgb==PaperActivity.blue)return PINE;
        if(rgb==PaperActivity.muted||rgb==PaperActivity.line||rgb==PaperActivity.paper||rgb==PaperActivity.panel)return FADE;
        return rgb;
    }
    static int px(Context a,int n){return Math.round(a.getResources().getDisplayMetrics().density*n);}
    static synchronized Bitmap sheet(Context a,int which){
        if(sheets[which]==null){
            BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;o.inScaled=false;
            sheets[which]=BitmapFactory.decodeResource(a.getResources(),which==0?R.drawable.atlas_art:which==1?R.drawable.atlas_tools:R.drawable.atlas_cast,o);
            sheets[which].setHasMipMap(true);
        }
        return sheets[which];
    }
    private static final class ObjectIcon extends Drawable {
        private final Bitmap bitmap;
        private final Rect crop;
        private final RectF dst=new RectF();
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private final int size;
        ObjectIcon(Context a,int id,int dp){
            bitmap=sheet(a,id/25);
            int[] b=BOUNDS[id];
            crop=new Rect(b[0]/2,b[1]/2,b[2]/2,b[3]/2);
            size=px(a,dp);
        }
        protected void onBoundsChange(Rect b){
            float s=Math.min(b.width()/(float)crop.width(),b.height()/(float)crop.height());
            float w=crop.width()*s*.5f,h=crop.height()*s*.5f;
            dst.set(b.exactCenterX()-w,b.exactCenterY()-h,b.exactCenterX()+w,b.exactCenterY()+h);
        }
        public void draw(Canvas c){c.drawBitmap(bitmap,crop,dst,brush);}
        public void setAlpha(int alpha){brush.setAlpha(alpha);invalidateSelf();}
        public void setColorFilter(ColorFilter filter){}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        public int getIntrinsicWidth(){return size;}
        public int getIntrinsicHeight(){return size;}
    }
    static Drawable object(Context a,int id,int dp){return new ObjectIcon(a,id,dp);}
    static ImageView image(Context a,int id){
        ImageView v=new ImageView(a);v.setImageDrawable(object(a,id,32));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);return v;
    }
    static void set(ImageView v,int id){
        v.clearColorFilter();v.setImageDrawable(object(v.getContext(),id,30));
    }
    static int id(int glyph){
        if(glyph==R.drawable.s_arrow)return NEXT;if(glyph==R.drawable.s_back)return BACK;
        if(glyph==R.drawable.s_check)return YES;if(glyph==R.drawable.s_search)return LOOK;
        if(glyph==R.drawable.s_camera)return CAMERA;if(glyph==R.drawable.s_gear)return GEAR;
        if(glyph==R.drawable.s_book)return OPEN;if(glyph==R.drawable.s_home)return HOUSE;
        if(glyph==R.drawable.s_audio)return SOUND;if(glyph==R.drawable.s_image)return PHOTO;
        if(glyph==R.drawable.s_chat)return CHAT;if(glyph==R.drawable.s_shelf)return BOOKS;
        if(glyph==R.drawable.s_options)return CLIP;if(glyph==R.drawable.s_orb)return SATURN;
        if(glyph==R.drawable.s_plus)return PLUS;if(glyph==R.drawable.s_close)return CROSS;
        if(glyph==R.drawable.s_tree)return MENU;if(glyph==R.drawable.s_clock)return TIME;
        if(glyph==R.drawable.s_curve)return SKY;if(glyph==R.drawable.desk_route)return MAP;
        if(glyph==R.drawable.desk_radio)return RADIO;if(glyph==R.drawable.desk_puzzle)return PUZZLE;
        if(glyph==R.drawable.desk_cases)return CASES;if(glyph==R.drawable.desk_read)return OPEN;
        return QUILL;
    }
    static int symbol(String name,int glyph){
        if(name==null)name="";
        // A verb such as “查词” can also occur in the camera label. Use intent
        // before a substring match so the shortcut always carries the right image.
        if(glyph==R.drawable.s_camera||name.startsWith("拍照"))return CAMERA;
        if(glyph==R.drawable.s_close||name.startsWith("清空"))return CROSS;
        if(name.contains("慢速")||name.startsWith("慢读"))return SLOW;
        if(glyph==R.drawable.s_audio||name.startsWith("听原文"))return SOUND;
        if(name.startsWith("加入")||name.startsWith("添加"))return PLUS;
        if(name.startsWith("移除")||name.startsWith("删除"))return CROSS;
        if(name.contains("原形"))return OPEN;
        if(glyph==R.drawable.s_gear)return GEAR;
        if(name.contains("相册")||name.contains("配图"))return PHOTO;
        if(name.contains("生活"))return TEA;
        if(name.contains("听例句")||name.startsWith("听一")||name.startsWith("听写"))return SOUND;
        if(name.contains("放回句子")||name.contains("三题"))return PUZZLE;
        if(name.contains("原文"))return OPEN;
        if(name.contains("换一句")||name.startsWith("换"))return REDO;
        if(name.contains("发音")||name.contains("跟读"))return SOUND;
        if(name.contains("教学")||name.contains("练习记录"))return PENCILS;
        if(name.contains("分类")||name.contains("词库"))return BOOKS;
        if(name.contains("地图"))return MAP;
        if(name.contains("生词")||name.contains("查词"))return LOOK;
        if(name.contains("选择日期")||name.contains("每天"))return TIME;
        if(name.contains("来源")||name.contains("摄影"))return LANDS;
        if(name.contains("俄语老师"))return CHAT;
        if(name.contains("慢速")||name.equals("慢读"))return SLOW;
        if(name.contains("听发音")||name.startsWith("朗读")||name.startsWith("听原文"))return SOUND;
        if(name.contains("返回")||name.startsWith("上一"))return BACK;
        if(name.startsWith("下一")||name.equals("继续"))return NEXT;
        if(name.startsWith("再来")||name.contains("重试")||name.contains("重新")||name.startsWith("再练"))return REDO;
        if(name.startsWith("加入")||name.startsWith("添加")||name.startsWith("新建"))return PLUS;
        if(name.startsWith("移除")||name.startsWith("删除")||name.startsWith("清空")||name.equals("关闭"))return CROSS;
        if(name.equals("看选项"))return CARDS;
        if(name.equals("看释义")||name.contains("原形")||name.contains("词条"))return OPEN;
        if(name.equals("我认识")||name.startsWith("确认")||name.equals("完成")||name.equals("保存"))return YES;
        if(name.contains("粒子"))return SATURN;if(name.contains("记忆曲线"))return SKY;
        if(name.contains("单词本")||name.contains("摘句")||name.contains("收藏"))return RIBBON;
        if(name.contains("提醒"))return LAMP;if(name.contains("明信片"))return MAIL;
        if(name.contains("译文")||name.contains("翻译")||name.contains("精读"))return QUILL;
        if(name.contains("发送"))return SEND;if(name.contains("对话")||name.contains("AI")||name.contains("问老师"))return CHAT;
        if(name.contains("俄生活"))return TEA;if(name.contains("发音入门"))return MIC;
        if(name.contains("助手")||name.contains("提示")||name.contains("联想"))return IDEA;
        if(name.contains("专项练习"))return PENCILS;if(name.contains("易错"))return HELP;
        if(name.contains("暂停")||name.startsWith("停止"))return PAUSE;
        if(name.contains("官网下载")||name.contains("官网")||name.contains("更新"))return COMPASS;
        if(name.contains("播")||name.startsWith("开始"))return PLAY;
        if(name.startsWith("查看"))return LOOK;
        return glyph==0?QUILL:id(glyph);
    }
    // Continuous corners: a cubic taper between flat edges and the bend (cached per size).
    // Two cubic Béziers per corner. Both controls adjoining a straight edge lie on
    // that edge, so the corner starts and ends at zero curvature, even on short keys.
    static void perimeter(Path p,float x,float y,float w,float h,float rad){
        float t=Math.max(0,Math.min(rad,Math.min(w,h)*.5f));
        float r=x+w,b=y+h;
        p.rewind();
        if(t<.5f){p.addRect(x,y,r,b,Path.Direction.CW);return;}
        boolean key=t*2f>=.80f*Math.min(w,h);
        float i=(key?.267f:.239f)*t,j=2*i,k=(key?.837f:.754f)*t;
        p.moveTo(x+t,y);p.lineTo(r-t,y);
        p.cubicTo(r-k,y,r-j,y,r-i,y+i);p.cubicTo(r,y+j,r,y+k,r,y+t);
        p.lineTo(r,b-t);
        p.cubicTo(r,b-k,r,b-j,r-i,b-i);p.cubicTo(r-j,b,r-k,b,r-t,b);
        p.lineTo(x+t,b);
        p.cubicTo(x+k,b,x+j,b,x+i,b-i);p.cubicTo(x,b-j,x,b-k,x,b-t);
        p.lineTo(x,y+t);
        p.cubicTo(x,y+k,x,y+j,x+i,y+i);p.cubicTo(x+j,y,x+k,y,x+t,y);
        p.close();
    }
    private static final class Paper extends Drawable{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path p=new Path();final int fill,stroke,rad;int alpha=255;
        private Shader seam;
        Paper(Context a,int fill,int edge,int r){this.fill=fill;stroke=edge;rad=px(a,r);}
        protected void onBoundsChange(Rect b){
            perimeter(p,b.left+1,b.top+1,b.width()-2,b.height()-2,rad);
            if(stroke!=0&&Color.alpha(stroke)<250&&b.height()>2)seam=new LinearGradient(0,b.top,0,b.bottom,
                new int[]{0xffffffff,0x5effffff,0x10254a50,0xbfffffff},new float[]{0,.26f,.82f,1},Shader.TileMode.CLAMP);
        }
        public void draw(Canvas c){
            paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(fill);paint.setAlpha(Color.alpha(fill)*alpha/255);c.drawPath(p,paint);
            if(stroke!=0){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(stroke);
                paint.setAlpha(Color.alpha(stroke)*alpha/255);if(seam!=null){paint.setShader(seam);paint.setStrokeWidth(2);}c.drawPath(p,paint);}
        }
        public void setAlpha(int a){alpha=a;invalidateSelf();}
        public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static int glassRadius(Drawable v) {
        if(!(v instanceof Paper))return -1;
        Paper p=(Paper)v;int opacity=Color.alpha(p.fill);
        return opacity>36&&opacity<248?p.rad:-1;
    }
    static Drawable paper(Context c,int fill,int stroke,int radius){return new Paper(c,fill,stroke,radius);}
    static final class KeyState extends StateListDrawable {
        final boolean primary,flat;
        KeyState(boolean accent,boolean plain){primary=accent;flat=plain;}
    }
    static Drawable button(Context c,boolean primary,boolean flat) {
        int radius=flat?18:24;
        StateListDrawable s=new KeyState(primary,flat);
        s.addState(new int[]{-android.R.attr.state_enabled},paper(c,0xa9e3e6e1,0,radius));
        s.addState(new int[]{android.R.attr.state_pressed},paper(c,primary?0xff9fcfc3:0xbdd8e7dc,PINE,radius));
        s.addState(new int[]{android.R.attr.state_focused},paper(c,0xfffffbf2,PINE,radius));
        s.addState(new int[]{android.R.attr.state_selected},paper(c,0xffd1eee4,0xb109786b,radius));
        s.addState(new int[]{},paper(c,flat?0:primary?0xd3b7e7de:0xbafffff9,flat?0:primary?0xbcf5ffff:0xd9ffffff,radius));
        return s;
    }
    static Drawable round(Context a,boolean accent){
        StateListDrawable d=new StateListDrawable();
        int[] states={-android.R.attr.state_enabled,android.R.attr.state_pressed,android.R.attr.state_focused,android.R.attr.state_selected,0};
        int[] colors={0x70efefeb,0xffacd7c8,0xffd2eae6,0xffb3ded9,accent?0xffbee5d9:0xd4fffdfa};
        for(int i=0;i<states.length;i++){
            GradientDrawable v=new GradientDrawable();v.setShape(GradientDrawable.OVAL);
            v.setColor(colors[i]);v.setStroke(i==2?px(a,2):1,i==2?PINE:0xbfffffff);
            d.addState(i==4?new int[]{}:new int[]{states[i]},v);
        }return d;
    }
    static void show(View v){
        if(!(v.getContext() instanceof PaperActivity)||!motion((PaperActivity)v.getContext()))return;
        v.setAlpha(.5f);v.setTranslationY(px(v.getContext(),5));
        v.animate().alpha(1).translationY(0).setDuration(185).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }
    static void style(View v){
        if(v instanceof EditText){
            EditText field=(EditText)v;field.setTextColor(INK);field.setHintTextColor(FADE);
            field.setHighlightColor(0x665fcfbb);field.setBackground(button(v.getContext(),false,false));
            field.setMinHeight(px(v.getContext(),46));
        }
        if(v instanceof Switch)LakeControls.slider((Switch)v);
        if(v instanceof CheckBox)LakeControls.check((CheckBox)v);
        if(v instanceof SeekBar){SeekBar s=(SeekBar)v;s.setProgressTintList(android.content.res.ColorStateList.valueOf(PINE));
            s.setThumbTintList(android.content.res.ColorStateList.valueOf(PINE));}
        if(v instanceof Spinner){
            Spinner s=(Spinner)v;s.setBackground(button(v.getContext(),false,false));s.setPopupBackgroundDrawable(new ColorDrawable(MILK));
            s.setPadding(px(v.getContext(),10),0,px(v.getContext(),6),0);
        }
    }
}
