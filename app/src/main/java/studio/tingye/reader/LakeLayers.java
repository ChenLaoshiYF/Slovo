package studio.tingye.reader;

import android.content.Context;
import android.graphics.Bitmap;
import android.renderscript.Allocation;
import android.renderscript.Element;
import android.renderscript.RenderScript;
import android.renderscript.ScriptIntrinsicBlur;

/** Full resolution scenery, off the UI thread. One preparation per photo, never per scroll. */
@SuppressWarnings("deprecation")
final class LakeLayers {
    final Bitmap far,near;
    LakeLayers(Bitmap scene,Bitmap sheet){far=scene;near=sheet;}
    static LakeLayers prepare(Context context,Bitmap raw,boolean depth){
        try{return accelerated(context,raw,depth);}
        catch(RuntimeException unavailable){
            // Some vendor images omit the RenderScript service. The second path is local too.
            android.util.Log.w("SlovoGlass","Using separable software blur");
            return fallback(raw,depth);
        }
    }
    private static LakeLayers accelerated(Context context,Bitmap raw,boolean depth){
        RenderScript rs=RenderScript.create(context);
        Allocation src=null,dst=null;
        ScriptIntrinsicBlur op=null;
        try{
            src=Allocation.createFromBitmap(rs,raw,Allocation.MipmapControl.MIPMAP_NONE,Allocation.USAGE_SCRIPT);
            dst=Allocation.createTyped(rs,src.getType());
            op=ScriptIntrinsicBlur.create(rs,Element.U8_4(rs));
            op.setRadius(depth?8f:23f);
            op.setInput(src);op.forEach(dst);
            dst.copyTo(raw);
            if(!depth)return new LakeLayers(raw,raw);
            op.setRadius(25f);
            op.setInput(dst);op.forEach(src);
            op.setInput(src);op.forEach(dst);
            Bitmap sheet=Bitmap.createBitmap(raw.getWidth(),raw.getHeight(),Bitmap.Config.ARGB_8888);
            dst.copyTo(sheet);
            return new LakeLayers(raw,sheet);
        }finally{
            if(op!=null)op.destroy();
            if(src!=null)src.destroy();
            if(dst!=null)dst.destroy();
            rs.destroy();
        }
    }
    // Approximate the Gaussian by convolving three uniform kernels on each axis.
    // Clamp the border, never rescale, and reuse row buffers. Scenery is opaque.
    static LakeLayers fallback(Bitmap raw,boolean depth){
        int w=raw.getWidth(),h=raw.getHeight();
        int[] image=new int[w*h], row=new int[Math.max(w,h)];
        raw.getPixels(image,0,w,0,0,w,h);
        filter(image,row,w,h,depth?4:12);
        raw.setPixels(image,0,w,0,0,w,h);
        if(!depth)return new LakeLayers(raw,raw);
        filter(image,row,w,h,17);
        return new LakeLayers(raw,Bitmap.createBitmap(image,w,h,Bitmap.Config.ARGB_8888));
    }
    private static void filter(int[] p,int[] row,int w,int h,int r){
        for(int pass=0;pass<3;pass++){
            for(int y=0;y<h;y++)line(p,row,y*w,1,w,r);
            for(int x=0;x<w;x++)line(p,row,x,w,h,r);
        }
    }
    private static void line(int[] p,int[] row,int base,int step,int n,int r){
        int red=0,green=0,blue=0,length=r*2+1;
        for(int i=-r;i<=r;i++){
            int c=p[base+Math.max(0,Math.min(n-1,i))*step];
            red+=(c>>>16)&255;green+=(c>>>8)&255;blue+=c&255;
        }
        for(int i=0;i<n;i++){
            row[i]=0xff000000|((red+r)/length<<16)|((green+r)/length<<8)|(blue+r)/length;
            int prev=p[base+Math.max(0,i-r)*step],next=p[base+Math.min(n-1,i+r+1)*step];
            red+=((next>>>16)&255)-((prev>>>16)&255);
            green+=((next>>>8)&255)-((prev>>>8)&255);
            blue+=(next&255)-(prev&255);
        }
        for(int i=0;i<n;i++)p[base+i*step]=row[i];
    }
}
