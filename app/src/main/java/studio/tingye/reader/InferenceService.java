package studio.tingye.reader;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The process is private to the app and created on demand. No text is written
 * to disk or to logcat. A vendor driver failure cannot take down the UI.
 */
public final class InferenceService extends Service {
    static final int GENERATE=1, CANCEL=2, PROBE=3;
    private final HandlerThread thread=new HandlerThread("slovo-vulkan");
    private final AtomicInteger cancelled=new AtomicInteger(-1);
    private Handler worker;
    private Messenger mailbox;
    private String current="", device;
    private volatile int running=-1;

    @Override public void onCreate(){
        super.onCreate();
        thread.start();
        worker=new Handler(thread.getLooper());
        mailbox=new Messenger(new Handler(Looper.getMainLooper(),m->{
            if(m.sendingUid!=android.os.Process.myUid())return true;
            if(m.what==CANCEL){
                cancelled.set(m.arg1);
                if(running==m.arg1)interruptNative();
            }else if((m.what==GENERATE||m.what==PROBE)&&m.replyTo!=null){
                final int action=m.what,id=m.arg1;
                final Bundle args=m.getData();
                final Messenger to=m.replyTo;
                worker.post(()->dispatch(action,id,args,to));
            }
            return true;
        }));
    }

    @Override public IBinder onBind(Intent intent){return mailbox.getBinder();}

    private String checkedFile(String file) throws IOException {
        if(file==null||file.length()>96||!file.matches("[A-Za-z0-9_.-]+\\.gguf"))throw new IOException();
        File model=new File(getNoBackupFilesDir(),file);
        if(!model.isFile() || !model.getCanonicalFile().getParentFile().equals(getNoBackupFilesDir().getCanonicalFile()))throw new IOException();
        return model.getAbsolutePath();
    }

    private void dispatch(int action,int id,Bundle args,Messenger reply){
        Bundle out=new Bundle();
        try{
            if(cancelled.get()==id)return;
            if(device==null)device=VulkanEngine.device();
            if(device==null||device.isEmpty())throw new IOException();
            out.putString("device",device);
            if(action==GENERATE){
                byte[] prompt=args.getByteArray("text");
                int count=args.getInt("count");
                if(prompt==null||prompt.length>32768||count<1||count>512)throw new IOException();
                String file=checkedFile(args.getString("file"));
                String weights=args.getString("adapter");
                byte[] adapter=weights==null?null:checkedFile(weights).getBytes(StandardCharsets.UTF_8);
                if(!current.equals(file)){
                    if(!current.isEmpty())VulkanEngine.release();
                    current=file;
                }
                running=id;
                if(cancelled.get()==id)return;
                byte[] result=VulkanEngine.infer(file.getBytes(StandardCharsets.UTF_8),prompt,
                        Math.max(1,Math.min(5,args.getInt("threads",2))),count,adapter,args.getBoolean("greedy"));
                if(result!=null&&result.length>0&&VulkanEngine.layers()>0&&cancelled.get()!=id){
                    out.putByteArray("result",result);
                    out.putInt("layers",VulkanEngine.layers());
                }
            }
        }catch(LinkageError | IOException | RuntimeException | OutOfMemoryError ex){
            out.clear();
        }finally{
            running=-1;
            Message response=Message.obtain(null,action,id,0);
            response.setData(out);
            try{reply.send(response);}catch(RemoteException ignored){}
        }
    }

    private void interruptNative(){
        try{VulkanEngine.interrupt();}catch(LinkageError ignored){}
    }
    @Override public void onDestroy(){
        if(running>=0){cancelled.set(running);interruptNative();}
        worker.post(()->{
            if(!current.isEmpty())try{VulkanEngine.release();}catch(LinkageError ignored){}
            thread.quitSafely();
        });
        super.onDestroy();
    }
}
