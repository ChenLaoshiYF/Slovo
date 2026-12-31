package studio.tingye.reader;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

/** Private, short-lived driver process. Only normalized numeric queries cross IPC. */
public final class ExampleService extends Service {
    static final int SCORE=1,PROBE=3;
    private final AtomicInteger cancelled=new AtomicInteger(-1);
    private final HandlerThread thread=new HandlerThread("slovo-example-scoring");
    private Handler worker;
    private Messenger messenger;
    private boolean probed;
    private String device;
    @Override public void onCreate(){
        super.onCreate();
        thread.start();
        worker=new Handler(thread.getLooper());
        messenger=new Messenger(new Handler(Looper.getMainLooper(),m->{
            if(m.sendingUid!=android.os.Process.myUid())return true;
            int id=m.arg1,action=m.what;
            if(action==InferenceService.CANCEL){cancelled.set(id);return true;}
            if((action==PROBE||action==SCORE)&&m.replyTo!=null){
                Messenger reply=m.replyTo;
                float[] query=action==SCORE?m.getData().getFloatArray("q"):null;
                worker.post(()->respond(action,id,query,reply));
            }
            return true;
        }));
    }
    @Override public IBinder onBind(Intent ignored){return messenger.getBinder();}
    private void respond(int action,int id,float[] query,Messenger reply){
        Bundle value=new Bundle();
        try{
            if(cancelled.get()==id)return;
            int count=ExampleDriver.count();
            probed=true;
            value.putInt("count",count);
            if(action==SCORE&&count>0&&query!=null&&query.length==ExampleModel.D){
                if(device==null){
                    ExampleModel m=ExampleModel.get(this);
                    device=ExampleDriver.prepare(m.rows,m.norm);
                    ExampleModel.trim();
                }
                if(device!=null&&cancelled.get()!=id){
                    float[] vector=ExampleDriver.scores(query);
                    if(vector!=null){
                        value.putString("device",device);
                        value.putFloatArray("scores",vector);
                    }
                }
            }
        }catch(LinkageError|IOException|RuntimeException|OutOfMemoryError e){value.clear();}
        finally{
            Message m=Message.obtain(null,action,id,0);
            m.setData(value);
            try{reply.send(m);}catch(RemoteException|RuntimeException ignored){}
        }
    }
    @Override public void onDestroy(){
        worker.post(()->{
            if(probed)try{ExampleDriver.close();}catch(LinkageError ignored){}
            ExampleModel.trim();thread.quitSafely();
        });
        super.onDestroy();
    }
}
