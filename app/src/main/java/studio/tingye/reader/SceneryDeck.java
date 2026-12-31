package studio.tingye.reader;
import java.util.*;

/** Stable across rotation/relaunch. A new order each cycle, without a conspicuous restart. */
final class SceneryDeck {
    private static String[] order(String[] source,long seed,int epoch){
        String[] items=source.clone();
        Arrays.sort(items);
        List<String> bag=Arrays.asList(items);
        Collections.shuffle(bag,new Random(seed+0x9e3779b97f4a7c15L*epoch));
        if(epoch==0&&bag.contains("altai_autumn"))Collections.swap(bag,0,bag.indexOf("altai_autumn"));
        return items;
    }
    static String at(String[] source,long seed,int index){
        if(source==null||source.length==0)throw new IllegalArgumentException("No local scenery");
        index=Math.max(0,index);
        int count=source.length,epoch=index/count,offset=index%count;
        String[] items=order(source,seed,epoch);
        int window=Math.min(8,count/3);
        if(count==2)return order(source,seed,0)[offset];
        if(epoch>0&&offset<2*window){
            String[] prev=order(source,seed,epoch-1);
            Set<String> recent=new HashSet<>(Arrays.asList(prev).subList(count-window,count));
            int k=window;
            for(int i=0;i<window;i++)if(recent.contains(items[i])){
                while(recent.contains(items[k]))k++;
                String swap=items[k];items[k++]=items[i];items[i]=swap;
            }
        }
        return items[offset];
    }
    static int veil(android.graphics.Bitmap bitmap){
        // Correct dark exposures once per source, never as the page scrolls.
        float sum=0;
        for(int x=1;x<32;x+=2)for(int y=1;y<48;y+=2){
            int pixel=bitmap.getPixel(x*bitmap.getWidth()/32,y*bitmap.getHeight()/48);
            sum+=.22f*((pixel>>16)&255)+.70f*((pixel>>8)&255)+.08f*(pixel&255);
        }
        return Math.max(0,Math.min(125,Math.round((113f-sum/(16*24))*1.78f)));
    }
}
