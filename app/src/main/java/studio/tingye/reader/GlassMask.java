package studio.tingye.reader;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.*;

/**
 * Only the scenery is behind a sheet. Blur that scenery once, in window coordinates.
 * Moving a panel moves its aperture, never a cut-out of the image. No readback from the GPU.
 */
final class GlassMask extends FrameLayout {
    final ImageView under,over;
    private final PaperActivity a;
    private final Path cut=new Path(),part=new Path(),viewport=new Path();
    private final ViewTreeObserver.OnScrollChangedListener scroll=this::invalidate;
    private final ViewTreeObserver.OnGlobalLayoutListener layout=this::invalidate;
    int apertures;
    GlassMask(PaperActivity host){
        super(host);a=host;
        under=FrostPane.makeLayer(host);over=FrostPane.makeLayer(host);
        addView(under,-1,-1);addView(over,-1,-1);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(scroll);
        getViewTreeObserver().addOnGlobalLayoutListener(layout);
    }
    protected void onDetachedFromWindow(){
        ViewTreeObserver tree=getViewTreeObserver();
        if(tree.isAlive()){
            tree.removeOnScrollChangedListener(scroll);
            tree.removeOnGlobalLayoutListener(layout);
        }
        super.onDetachedFromWindow();
    }
    private int radius(Drawable bg){
        if(bg==null)return -1;
        if(bg instanceof StateListDrawable)bg=bg.getCurrent();
        if(bg instanceof RippleDrawable&&((RippleDrawable)bg).getNumberOfLayers()>0)
            bg=((RippleDrawable)bg).getDrawable(0);
        return Atelier.glassRadius(bg);
    }
    private void aperture(View v,float x,float y,float top,float bottom){
        if(v.getVisibility()!=VISIBLE||v.getAlpha()<=0)return;
        float w=v.getWidth(),h=v.getHeight();
        if(y>=bottom||y+h<=top||x>=getWidth()||x+w<=0||w<=0||h<=0)return;
        int rad=v==a.bar?0:radius(v.getBackground());
        if(rad>=0){
            Atelier.perimeter(part,x,y,w,h,rad);
            if(y<top||y+h>bottom){
                viewport.rewind();
                viewport.addRect(x,top,x+w,bottom,Path.Direction.CW);
                part.op(viewport,Path.Op.INTERSECT);
                if(part.isEmpty())return;
                // Path.op may change winding. This portion never overlaps a sibling viewport.
            }
            cut.addPath(part);apertures++;return;
        }
        if(!(v instanceof ViewGroup))return;
        ViewGroup box=(ViewGroup)v;
        top=Math.max(top,y);bottom=Math.min(bottom,y+h);
        x-=box.getScrollX();y-=box.getScrollY();
        for(int i=0;i<box.getChildCount();i++){
            View child=box.getChildAt(i);
            if(!(child instanceof LiquidDock))aperture(child,x+child.getX(),y+child.getY(),top,bottom);
        }
    }
    protected void dispatchDraw(Canvas c){
        if(a.shell==null||over.getDrawable()==null||!a.frosted)return;
        cut.rewind();apertures=0;
        aperture(a.shell,a.shell.getX(),a.shell.getY(),0,getHeight());
        if(apertures==0)return;
        int k=c.save();
        c.clipPath(cut);super.dispatchDraw(c);c.restoreToCount(k);
    }
    void clear(){
        under.setImageDrawable(null);over.setImageDrawable(null);
    }
}
