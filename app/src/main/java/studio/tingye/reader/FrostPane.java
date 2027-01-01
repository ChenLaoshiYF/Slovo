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
    private ImageView plane,under;
    private android.widget.FrameLayout horizon;
    private final java.util.WeakHashMap<GlassKey,Boolean> live=new java.util.WeakHashMap<>();
    void track(GlassKey key,boolean watching){if(watching)live.put(key,true);else live.remove(key);}
    private void refresh(PaperActivity host){
        if(host.nav instanceof LiquidDock)((LiquidDock)host.nav).refresh();
        for(GlassKey key:live.keySet())key.refresh();
    }
    GlassMask sheets;
    private boolean optical;
    static final String LAST_SCENE="journal.scene.index";
    static final String SCENE_SEED="journal.scene.shuffle";
    private int page,veil;
    private long seed;
    private boolean waiting;
    private final android.graphics.drawable.ColorDrawable mist=new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);
    String activePhoto;
    private void luminosity(int alpha){
        if(veil==alpha)return;
        veil=alpha;mist.setColor((alpha<<24)|0x00fffdf7);
    }
    private String[] views;
    static ImageView makeLayer(Context c){
        ImageView v=new ImageView(c);v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;
    }
    private Future<?> request;
    private int ticket;
    private boolean ready;

    View attach(PaperActivity c){
        horizon=new android.widget.FrameLayout(c);
        under=makeLayer(c);plane=makeLayer(c);
        horizon.addView(under,-1,-1);horizon.addView(plane,-1,-1);
        plane.setTag("glass.plane");
        sheets=new GlassMask(c);
        horizon.addView(sheets,-1,-1);
        android.content.SharedPreferences pref=c.getPreferences(0);
        page=Math.max(0,pref.getInt(LAST_SCENE,0));
        seed=pref.getLong(SCENE_SEED,new java.util.Random().nextLong());
        horizon.setForeground(mist);
        horizon.setBackgroundColor(Atelier.MILK);
        horizon.setVisibility(View.GONE);return horizon;
    }
    // A burst of tab taps has one destination. Leave the displayed photo in place
    // while the new crop and its matching glass plane are decoded off-thread.
    private Runnable pageTurn;
    void pageChanged(PaperActivity host){
        if(pageTurn!=null)horizon.removeCallbacks(pageTurn);
        if(!host.frosted||!Atelier.motion(host))return;
        pageTurn=()->{
            pageTurn=null;
            if(!host.isFinishing()&&!host.isDestroyed())rotate(host);
        };
        horizon.postDelayed(pageTurn,105);
    }
    void rotate(PaperActivity host){
        if(pageTurn!=null){horizon.removeCallbacks(pageTurn);pageTurn=null;}
        if(!host.frosted||!Atelier.motion(host))return;
        if(request!=null||!ready||plane.getAlpha()<.999f){waiting=true;return;}
        page=page==Integer.MAX_VALUE?0:page+1;ready=false;show(host,true);
    }
    private void finished(PaperActivity host){
        if(waiting&&ready&&host.frosted&&!host.isDestroyed()&&!host.isFinishing()){
            waiting=false;
            rotate(host);
        }
    }
    void show(PaperActivity host,boolean enabled){
        horizon.setVisibility(enabled?View.VISIBLE:View.GONE);
        if(!enabled){
            if(!enabled(host))close();
            return;
        }
        boolean full=!host.getPreferences(0).getBoolean("glass.simple",false);
        if(optical!=full&&sheets!=null){
            optical=full;
            if(Build.VERSION.SDK_INT<31){
                // A change of quality must never carry the old, prepared picture over to the new mode.
                if(ready||request!=null){
                    ticket++;
                    if(request!=null)request.cancel(false);
                    request=null;ready=false;
                    plane.animate().cancel();under.setImageDrawable(null);plane.setAlpha(1f);
                    sheets.clear();
                }
            }else if(ready){
                hardwareBlur(plane,full?2.3f:7f);
                if(full){sheets.over.setImageDrawable(plane.getDrawable());hardwareBlur(sheets.over,15f);}
                else sheets.clear();
            }
            sheets.setVisibility(full?View.VISIBLE:View.GONE);
        }
        if(ready||request!=null)return;
        int token=++ticket;
        Context app=host.getApplicationContext();

        int number=page;
        boolean depth=optical;
        request=worker.submit(()->{
            try{
                Bitmap raw;
                if(views==null){
                    String[] entries=app.getAssets().list("scenery");
                    if(entries==null||entries.length==0)throw new java.io.IOException("scenery");
                    views=entries;
                }
                String id=SceneryDeck.at(views,seed,number);
                try(InputStream in=app.getAssets().open("scenery/"+id+"/photo.webp")){
                    BitmapFactory.Options how=new BitmapFactory.Options();
                    how.inMutable=Build.VERSION.SDK_INT<31;
                    how.inPreferredConfig=Bitmap.Config.ARGB_8888;
                    raw=BitmapFactory.decodeStream(in,null,how);
                }
                if(raw==null)throw new java.io.IOException("Missing scenery");
                int exposure=SceneryDeck.veil(raw);
                LakeLayers pair;
                if(Build.VERSION.SDK_INT>=31)pair=new LakeLayers(raw,raw);
                else{
                    try{pair=LakeLayers.prepare(app,raw,depth);}
                    catch(OutOfMemoryError low){
                        // If the second surface cannot be made, keep the full-size first surface.
                        pair=new LakeLayers(raw,raw);
                    }
                }
                Bitmap result=pair.far,blurred=pair.near;
                new android.os.Handler(app.getMainLooper()).post(()->{
                    if(ticket!=token){result.recycle();if(blurred!=result)blurred.recycle();return;}
                    if(Build.VERSION.SDK_INT>=31){
                        hardwareBlur(plane,optical?2.3f:7f);
                        hardwareBlur(under,optical?2.3f:7f);
                        if(optical){
                            hardwareBlur(sheets.over,15f);hardwareBlur(sheets.under,15f);
                        }
                    }
                    plane.animate().cancel();
                    activePhoto=id;
                    host.getPreferences(0).edit().putInt(LAST_SCENE,number).putLong(SCENE_SEED,seed).apply();
                    int before=veil;
                    boolean blending=plane.getDrawable()!=null&&Atelier.motion(host);
                    if(blending){
                        under.setImageDrawable(plane.getDrawable());
                        if(optical){
                            sheets.under.setImageDrawable(sheets.over.getDrawable()!=null?sheets.over.getDrawable():plane.getDrawable());
                            sheets.over.setAlpha(0f);
                            sheets.over.setImageBitmap(blurred);
                        }
                        plane.setAlpha(0f);plane.setImageBitmap(result);
                        plane.animate().alpha(1f).setDuration(630)
                            .setInterpolator(new android.view.animation.PathInterpolator(.35f,0f,.22f,1f)).setUpdateListener(v->{
                            luminosity(before+Math.round((exposure-before)*plane.getAlpha()));
                            if(optical)sheets.over.setAlpha(plane.getAlpha());
                            refresh(host);
                        }).withEndAction(()->{
                            under.setImageDrawable(null);
                            if(sheets!=null){sheets.under.setImageDrawable(null);sheets.over.setAlpha(1f);}
                            luminosity(exposure);finished(host);
                        }).start();
                    }else{
                        luminosity(exposure);
                        plane.setAlpha(1f);plane.setImageBitmap(result);under.setImageDrawable(null);
                        if(optical){sheets.clear();sheets.over.setAlpha(1f);sheets.over.setImageBitmap(blurred);}
                    }
                    request=null;ready=true;
                    refresh(host);
                    if(!blending)finished(host);
                });
            }catch(Exception | OutOfMemoryError unavailable){
                new android.os.Handler(app.getMainLooper()).post(()->{
                    if(ticket!=token)return;
                    request=null;ready=plane.getDrawable()!=null;
                    if(!ready)horizon.setVisibility(View.GONE);
                });
            }
        });
    }
    @android.annotation.TargetApi(31)
    private static void hardwareBlur(ImageView v,float dp){
        float radius=dp*v.getResources().getDisplayMetrics().density;
        v.setRenderEffect(RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP));
    }
    // Local coordinates of the same center-cropped scenery under a floating control.
    private final int[] origin=new int[2],location=new int[2];
    private final Paint glassSample=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds=new RectF();
    boolean behindGlass(Canvas c,View target){
        if(Build.VERSION.SDK_INT>=31||!optical||sheets.over.getDrawable()==null)return false;
        if(plane.getAlpha()<1f)drawLayer(c,target,sheets.under,1f);
        drawLayer(c,target,sheets.over,plane.getAlpha());
        if(veil>0)c.drawColor(mist.getColor());
        return true;
    }
    void sample(Canvas c,View target){
        c.drawColor(Atelier.MILK);
        if(plane.getWidth()==0)return;
        if(plane.getAlpha()<1f)drawLayer(c,target,under,1f);
        drawLayer(c,target,plane,plane.getAlpha());
        if(veil>0)c.drawColor(mist.getColor());
    }
    private void drawLayer(Canvas c,View target,ImageView layer,float alpha){
        if(!(layer.getDrawable() instanceof android.graphics.drawable.BitmapDrawable))return;
        Bitmap b=((android.graphics.drawable.BitmapDrawable)layer.getDrawable()).getBitmap();
        if(b==null||b.isRecycled())return;
        glassSample.setAlpha(Math.round(255*alpha));
        float scale=Math.max((float)plane.getWidth()/b.getWidth(),(float)plane.getHeight()/b.getHeight());
        plane.getLocationInWindow(origin);target.getLocationInWindow(location);
        float x=origin[0]-location[0]+(plane.getWidth()-b.getWidth()*scale)*.5f;
        float y=origin[1]-location[1]+(plane.getHeight()-b.getHeight()*scale)*.5f;
        bounds.set(x,y,x+b.getWidth()*scale,y+b.getHeight()*scale);
        c.drawBitmap(b,null,bounds,glassSample);
    }
    void close(){
        if(pageTurn!=null){horizon.removeCallbacks(pageTurn);pageTurn=null;}
        ticket++;
        if(request!=null)request.cancel(false);
        if(plane!=null){plane.animate().cancel();plane.setImageDrawable(null);under.setImageDrawable(null);}
        if(sheets!=null)sheets.clear();
        live.clear();ready=false;waiting=false;request=null;
    }
}
