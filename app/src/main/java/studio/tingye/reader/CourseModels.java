package studio.tingye.reader;

import android.app.ActivityManager;
import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Process;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class CourseModels {
    static final int IMPORT=68;
    static final String BASE="standard", AUTO="auto";
    enum Pack {
        LITE("lite","轻量 · 0.5B","428.7 MB",428730208L,
            "7671c0c304e6ce5a7fc577bcb12aba01e2c155cc2efd29b2213c95b18edaf6ed"),
        PLUS("plus","增强 · 1.5B","986.0 MB",986048512L,
            "183715c435899236895da3869489cc30ac241476b4971a20285b1a462818a5b4"),
        Q17("q17","千问 3 · 1.7B","1.83 GB",1834426016L,
            "061b54daade076b5d3362dac252678d17da8c68f07560be70818cace6590cb1a"),
        Q4("q4","千问 3 · 4B","2.50 GB",2497280256L,
            "7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5");
        final String id,label,size,hash;final long bytes;
        Pack(String id,String label,String size,long bytes,String hash){
            this.id=id;this.label=label;this.size=size;this.bytes=bytes;this.hash=hash;
        }
        boolean qwen3(){return this==Q17 || this==Q4;}
        String adapterName(){return qwen3()?null:"course-"+id+"-v1.gguf";}
        File ready(Context c){return new File(c.getNoBackupFilesDir(),"base-"+hash+".gguf");}
        boolean installed(Context c){File f=ready(c);return f.isFile()&&f.length()==bytes;}
        String source(){
            if(this==Q17)return "https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q8_0.gguf";
            if(this==Q4)return "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf";
            return "https://github.com/ChenLaoshiYF/Slovo/releases/download/v0.11.0/Slovo-"+id+"-base.gguf";}
    }
    private static final ExecutorService CHECK=Executors.newSingleThreadExecutor();
    private static final java.util.Set<Pack> VERIFYING=java.util.Collections.synchronizedSet(java.util.EnumSet.noneOf(Pack.class));
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("WordActivity",Context.MODE_PRIVATE);}
    // Headroom includes KV cache, image buffers, and memory reserved by Android.
    private static boolean fits(Pack p, ActivityManager.MemoryInfo mem, boolean limited){
        if(p==Pack.LITE)return true;
        if(limited || mem.lowMemory)return false;
        long mib=1024L*1024;
        long reserve=Math.max(512*mib,mem.threshold);
        if(p==Pack.Q4)return mem.totalMem>=10500*mib && mem.availMem>=3400*mib+reserve;
        if(p==Pack.Q17)return mem.totalMem>=7000*mib && mem.availMem>=2450*mib+reserve;
        return mem.totalMem>=5000*mib && mem.availMem>=1450*mib+reserve;
    }
    private static String choose(Context c,boolean installedOnly){
        ActivityManager am=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        am.getMemoryInfo(m);
        boolean limited=!Process.is64Bit()||am.isLowRamDevice();
        String selection=installedOnly?prefs(c).getString("desk.model",AUTO):AUTO;
        if(BASE.equals(selection))return BASE;
        for(Pack pack:new Pack[]{Pack.Q4,Pack.Q17,Pack.PLUS,Pack.LITE}){
            if(!AUTO.equals(selection) && !selection.equals(pack.id))continue;
            if(pack==Pack.LITE && AUTO.equals(selection) && !limited && m.totalMem>=4096L*1024*1024)continue;
            if(fits(pack,m,limited) && (!installedOnly || pack.installed(c)))return pack.id;
        }
        return BASE;
    }
    static String recommended(Context c){return choose(c,false);}
    static Pack active(Context c){
        String choice=choose(c,true);
        for(Pack p:Pack.values())if(p.id.equals(choice))return p;
        return null;
    }
    static String title(String id){
        for(Pack p:Pack.values())if(p.id.equals(id))return p.label;
        return BASE.equals(id)?"标准 · 0.6B":"按设备自动选择";
    }
    static void menu(WordActivity a){
        java.util.ArrayList<String> choices=new java.util.ArrayList<>();
        choices.add(AUTO);choices.add(BASE);
        for(Pack p:Pack.values())if(!BuildConfig.OPPO_OFFLINE || p.installed(a))choices.add(p.id);
        String[] keys=choices.toArray(new String[0]);
        String choice=prefs(a).getString("desk.model",AUTO);
        String[] labels=new String[keys.length];
        for(int i=0;i<keys.length;i++)labels[i]=title(keys[i])+(keys[i].equals(AUTO)?"（推荐"+title(recommended(a))+"）":"");
        new FeedbackDialog(a).setTitle("离线模型").setSingleChoiceItems(labels,java.util.Arrays.asList(keys).indexOf(choice),(d,i)->{
            d.dismiss();String key=keys[i];prefs(a).edit().putString("desk.model",key).apply();
            String wanted=key.equals(AUTO)?recommended(a):key;
            a.show("ai_settings");
            if (!BuildConfig.OPPO_OFFLINE)
                for(Pack p:Pack.values())if(p.id.equals(wanted)&&!p.installed(a))offer(a,p);
        }).setNegativeButton("关闭",null).show();
    }
    static void row(WordActivity a,Pack p){
        boolean installed=p.installed(a);
        if (BuildConfig.OPPO_OFFLINE && !installed) return;
        String status=installed?"已就绪，可离线使用":status(a,p);
        a.row(a.body,p.label,status,R.drawable.s_arrow,()->{
            if(installed){prefs(a).edit().putString("desk.model",p.id).apply();a.show("ai_settings");}
            else offer(a,p);
        });
        if(!installed)a.body.getChildAt(a.body.getChildCount()-2).setTag("download."+p.id);
    }
    private static DownloadManager dm(Context c){return (DownloadManager)c.getSystemService(Context.DOWNLOAD_SERVICE);}
    private static String key(Pack p){return "desk.download."+p.id;}
    private static File temp(Context c,Pack p){return new File(c.getExternalFilesDir("models"),p.id+".download");}
    static boolean reconcile(WordActivity a){
        if (BuildConfig.OPPO_OFFLINE) return false;
        boolean pending=false;
        for(Pack p:Pack.values())if(prefs(a).contains(key(p))){status(a,p);pending=true;}
        return pending;
    }
    private static String status(WordActivity a,Pack p){
        long id=prefs(a).getLong(key(p),-1);
        if(id<0)return prefs(a).getString(key(p)+".error","可下载 · "+p.size);
        try(Cursor cursor=dm(a).query(new DownloadManager.Query().setFilterById(id))){
            if(cursor!=null&&cursor.moveToFirst()){
                int s=cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                if(s==DownloadManager.STATUS_SUCCESSFUL){
                    if(VERIFYING.add(p)){
                        Context app=a.getApplicationContext();
                        CHECK.execute(()->verify(a,app,p,id));
                    }
                    return "正在校验模型";
                }
                if(s!=DownloadManager.STATUS_FAILED){
                    long n=cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    return "下载中 · "+Math.max(0,n*100/p.bytes)+"%";
                }
            }
        }catch(RuntimeException ex){return "无法读取下载进度";}
        prefs(a).edit().remove(key(p)).apply();return "下载未完成 · 点此重试";
    }
    private static void offer(WordActivity a,Pack p){
        if(a.feedback.offline()){a.tip("下载模型需要联网，也可以从文件导入。");return;}
        String state=status(a,p);
        if(prefs(a).getLong(key(p),-1)>=0){a.tip(state);return;}
        new FeedbackDialog(a).setTitle("下载"+p.label+"？")
            .setMessage("需要 "+p.size+"。下载完成后会校验文件，以后可以离线使用。准备期间仍可用标准模型。")
            .setPositiveButton("下载",(d,i)->download(a,p,false))
            .setNeutralButton("打开官网",(d,i)->a.openSite("guide.html#install")).setNegativeButton("稍后",null).show();
    }
    private static void download(WordActivity a,Pack p,boolean relay){
        try{
            if(a.getExternalFilesDir("models")==null||a.getNoBackupFilesDir().getUsableSpace()<2*p.bytes+67108864L)
                throw new IOException("空间不足，请预留 "+String.format(Locale.ROOT,"%.1f GB",2*p.bytes/1e9+0.15));
            File file=temp(a,p);if(file.exists()&&!file.delete())throw new IOException("上次下载仍在使用");
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse((relay?"https://gh-proxy.org/":"")+p.source()));
            request.setTitle("词汐 · "+p.label);request.setDestinationInExternalFilesDir(a,"models",file.getName());
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
            long id=dm(a).enqueue(request);
            prefs(a).edit().putLong(key(p),id).remove(key(p)+".error").apply();a.watchModelDownload();a.show("ai_settings");
        }catch(Exception e){a.tip(e.getMessage()==null?"无法开始下载":e.getMessage());}
    }
    static void pick(WordActivity a){
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*");
        try{a.startActivityForResult(intent,IMPORT);}catch(android.content.ActivityNotFoundException error){a.tip("设备上没有文件选择器");}
    }
    static void importFile(WordActivity a,Uri uri){
        a.tip("正在校验模型文件");Context c=a.getApplicationContext();
        CHECK.execute(()->{String message;
            try(java.io.InputStream in=c.getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException();
                Pack p=install(c,in,null);prefs(c).edit().putString("desk.model",p.id).apply();message=p.label+"已就绪";
            }catch(Exception error){message="请核对型号、量化格式和可用空间。支持千问 3 的 1.7B Q8_0 和 4B Q4_K_M。";}
            String result=message;a.runOnUiThread(()->{if(!a.isDestroyed()){if(a.screen.equals("ai_settings"))a.show("ai_settings");a.tip(result);}});
        });
    }
    static synchronized Pack install(Context c,java.io.InputStream in,Pack expected)throws Exception{
        File part=new File(c.getNoBackupFilesDir(),"course-import.part");
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long written=0;
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(part)){
                byte[] buf=new byte[262144];int n;while((n=in.read(buf))!=-1){written+=n;if(written>Pack.Q4.bytes)throw new IOException("文件过大");out.write(buf,0,n);digest.update(buf,0,n);}
            }
            StringBuilder hash=new StringBuilder();for(byte v:digest.digest())hash.append(String.format(Locale.ROOT,"%02x",v&255));
            for(Pack p:Pack.values())if((expected==null||expected==p)&&written==p.bytes&&p.hash.contentEquals(hash)){
                if(!p.installed(c)&&!part.renameTo(p.ready(c)))throw new IOException();return p;
            }
            throw new IOException("模型校验失败");
        }finally{part.delete();}
    }
    private static void verify(WordActivity activity,Context c,Pack p,long id){
        try(FileInputStream in=new FileInputStream(temp(c,p))){
            install(c,in,p);
            prefs(c).edit().remove(key(p)+".error").apply();
        }catch(Exception e){prefs(c).edit().putString(key(p)+".error","校验或保存失败 · 点此重试").apply();}
        finally{
            prefs(c).edit().remove(key(p)).apply();
            try{dm(c).remove(id);}catch(RuntimeException ignored){}
            VERIFYING.remove(p);
            activity.runOnUiThread(()->{if(!activity.isDestroyed()&&activity.screen.equals("ai_settings"))activity.show("ai_settings");});
        }
    }
}
