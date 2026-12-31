package studio.tingye.reader;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import java.io.InterruptedIOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Single-flight Messenger client. Calls are made on a background thread. */
final class PrivateLink {
    final Class<? extends android.app.Service> endpoint;
    final int idleMillis;
    PrivateLink(Class<? extends android.app.Service> cls,int idle){
        endpoint=cls;idleMillis=idle;
    }
    private final Object LOCK=new Object();
    private static final AtomicInteger SEQ=new AtomicInteger();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private Endpoint connection;
    private Request pending;

    private static final class Request {
        final int id=SEQ.incrementAndGet();
        final CountDownLatch done=new CountDownLatch(1);
        volatile Bundle result;
        volatile boolean cancelled;
    }
    private final Messenger REPLY=new Messenger(new Handler(Looper.getMainLooper(),message->{
        synchronized(LOCK){
            if(pending!=null && pending.id==message.arg1 && message.sendingUid==android.os.Process.myUid()){
                pending.result=message.getData();
                pending.done.countDown();
            }
        }
        return true;
    }));
    private final class Endpoint implements ServiceConnection {
        final Context app;
        final CountDownLatch ready=new CountDownLatch(1);
        volatile Messenger service;
        boolean bound;
        Endpoint(Context c){app=c.getApplicationContext();}
        @Override public void onServiceConnected(ComponentName name,IBinder b){
            service=new Messenger(b);ready.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName n){lost();}
        @Override public void onBindingDied(ComponentName n){lost();}
        @Override public void onNullBinding(ComponentName n){lost();}
        private void lost(){
            synchronized(LOCK){
                service=null;ready.countDown();
                if(connection!=this)return;
                if(pending!=null)pending.done.countDown();
                unbind();
            }
        }
        void unbind(){
            if(bound){
                bound=false;
                try{app.unbindService(this);}catch(IllegalArgumentException ignored){}
            }
            if(connection==this)connection=null;
        }
    }

    private final Runnable IDLE=()->{
        synchronized(LOCK){if(connection!=null&&pending==null)connection.unbind();}
    };
    private void signalCancel(Endpoint ep,int id){
        if(ep==null||ep.service==null)return;
        try{ep.service.send(Message.obtain(null,InferenceService.CANCEL,id,0));}
        catch(RemoteException | RuntimeException ignored){}
    }
    void cancel(){
        synchronized(LOCK){
            if(pending==null)return;
            pending.cancelled=true;pending.done.countDown();
            signalCancel(connection,pending.id);
        }
    }
    void disconnect(){
        cancel();
        synchronized(LOCK){if(connection!=null)connection.unbind();}
    }
    synchronized Bundle call(Context context,Bundle args,int code,int ms)
            throws InterruptedIOException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("已取消");
        if(Looper.getMainLooper()==Looper.myLooper())throw new IllegalStateException("Worker thread required");
        Request req=new Request();
        Endpoint ep;
        synchronized(LOCK){
            MAIN.removeCallbacks(IDLE);
            if(connection==null){
                ep=new Endpoint(context);
                try{
                    ep.bound=ep.app.bindService(new Intent(ep.app,endpoint),ep,Context.BIND_AUTO_CREATE);
                }catch(RuntimeException denied){return null;}
                if(!ep.bound)return null;
                connection=ep;
            }else ep=connection;
            pending=req;
        }
        try{
            if(!ep.ready.await(Math.min(6000,ms),TimeUnit.MILLISECONDS)||ep.service==null||req.cancelled)return null;
            Message m=Message.obtain(null,code,req.id,0);
            m.replyTo=REPLY;m.setData(args);
            ep.service.send(m);
            if(!req.done.await(ms,TimeUnit.MILLISECONDS)){
                signalCancel(ep,req.id);return null;
            }
            return req.result;
        }catch(InterruptedException interrupted){
            Thread.currentThread().interrupt();signalCancel(ep,req.id);
            throw new InterruptedIOException("已取消");
        }catch(RemoteException | RuntimeException denied){
            return null;
        }finally{
            synchronized(LOCK){
                if(pending==req)pending=null;
                if(req.result==null||req.cancelled)ep.unbind();
                else MAIN.postDelayed(IDLE,idleMillis);
            }
            if(req.cancelled)throw new InterruptedIOException("已取消");
        }
    }
}
