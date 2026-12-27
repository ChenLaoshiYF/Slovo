package studio.tingye.reader;

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.view.View;
import android.widget.ImageView;
import java.io.InputStream;
import java.util.concurrent.*;

/** One fixed, non-interactive plane behind the workbench. Never blurs glyphs or samples scroll offsets. */
final class FrostPane {
    static final String KEY="workbench.frost";
    // Preserve existing choices, including explicit false. Only an absent key means first use.
    static boolean enabled(android.app.Activity host){
        return host.getPreferences(0).getBoolean(KEY,true);
    }
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private ImageView plane;
    private Future<?> request;
    private int ticket;
    private boolean ready;

    ImageView attach(Context c){
        plane=new ImageView(c);
        plane.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // Keep the scenery neutral and avoid chromatic shifts behind body text.
        ColorMatrix neutral=new ColorMatrix();
        neutral.setSaturation(.14f);
        plane.setColorFilter(new ColorMatrixColorFilter(neutral));
        plane.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        plane.setVisibility(View.GONE);
        plane.setTag("glass.plane");
        return plane;
    }
    void show(PaperActivity host,boolean enabled){
        plane.setVisibility(enabled?View.VISIBLE:View.GONE);
        if(!enabled){
            if(!enabled(host))close();
            return;
        }
        if(ready||request!=null)return;
        int token=++ticket;
        Context app=host.getApplicationContext();
        boolean wide=host.getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        request=worker.submit(()->{
            try{
                Bitmap raw;
                if(wide)raw=BitmapFactory.decodeResource(app.getResources(),R.drawable.land_mountain);
                else try(InputStream in=app.getAssets().open("scenery/karelia_shore/photo.webp")){
                    raw=BitmapFactory.decodeStream(in);
                }
                if(raw==null)throw new java.io.IOException("Missing scenery");
                Bitmap result=Build.VERSION.SDK_INT>=31?raw:legacy(app,raw);
                if(result!=raw)raw.recycle();
                new android.os.Handler(app.getMainLooper()).post(()->{
                    if(ticket!=token){result.recycle();return;}
                    if(Build.VERSION.SDK_INT>=31)hardwareBlur(plane);
                    plane.setImageBitmap(result);
                    request=null;ready=true;
                });
            }catch(Exception | OutOfMemoryError unavailable){
                new android.os.Handler(app.getMainLooper()).post(()->{
                    if(ticket!=token)return;
                    request=null;plane.setVisibility(View.GONE);
                    if(host instanceof WordActivity && !host.isDestroyed()){
                        host.getPreferences(0).edit().putBoolean(KEY,false).apply();
                        WordActivity a=(WordActivity)host;
                        a.show(a.screen);a.tip("背景未能加载，已恢复纯色。");
                    }
                });
            }
        });
    }
    @android.annotation.TargetApi(31)
    private static void hardwareBlur(ImageView v){
        float radius=17*v.getResources().getDisplayMetrics().density;
        v.setRenderEffect(RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP));
    }
    @SuppressWarnings("deprecation")
    private static Bitmap legacy(Context c,Bitmap raw){
        // The intrinsic runs once at source resolution on API 26–30.
        android.renderscript.RenderScript rs=android.renderscript.RenderScript.create(c);
        android.renderscript.Allocation source=null,dest=null;
        android.renderscript.ScriptIntrinsicBlur blur=null;
        try{
            source=android.renderscript.Allocation.createFromBitmap(rs,raw);
            dest=android.renderscript.Allocation.createTyped(rs,source.getType());
            blur=android.renderscript.ScriptIntrinsicBlur.create(rs,android.renderscript.Element.U8_4(rs));
            blur.setRadius(25f);
            blur.setInput(source);blur.forEach(dest);
            if(raw.getHeight()>raw.getWidth()){
                blur.setInput(dest);blur.forEach(source);
                blur.setInput(source);blur.forEach(dest);
            }
            Bitmap b=Bitmap.createBitmap(raw.getWidth(),raw.getHeight(),Bitmap.Config.ARGB_8888);
            dest.copyTo(b);return b;
        }finally{
            if(blur!=null)blur.destroy();
            if(source!=null)source.destroy();
            if(dest!=null)dest.destroy();
            rs.destroy();
        }
    }
    void close(){
        ticket++;
        if(request!=null)request.cancel(false);
        if(plane!=null)plane.setImageDrawable(null);
        ready=false;request=null;
    }
}
