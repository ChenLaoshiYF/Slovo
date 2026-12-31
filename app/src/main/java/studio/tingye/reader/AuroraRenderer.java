package studio.tingye.reader;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.*;
import android.util.Log;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static android.opengl.EGL14.*;
import static android.opengl.GLES20.*;

/** One EGL owner per visible portrait. Static attributes stay on the GPU, uniforms carry the data. */
final class AuroraRenderer extends Thread {
    private final Context app;
    private final SurfaceTexture surface;
    private final float[] metrics;
    private final boolean dense,still;
    private final int budget;
    private int width,height;
    private volatile boolean visible=true,stopRequested;
    private boolean changed=true,releaseSurface,finished;
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLContext context=EGL_NO_CONTEXT;
    private EGLSurface window=EGL_NO_SURFACE;
    private int points,sky,buffer,n;
    private int[] light,space;
    private final Runnable failed;
    volatile int frames;
    volatile long took;
    AuroraRenderer(Context app,SurfaceTexture texture,int w,int h,float[] traits,boolean dense,boolean still,Runnable failed){
        super("Slovo-Aurora");this.app=app.getApplicationContext();surface=texture;metrics=traits;
        this.dense=dense;this.still=still;this.failed=failed;
        budget=dense?108000:44000;
        resize(w,h);
    }
    synchronized void resize(int w,int h){width=w;height=h;changed=true;notifyAll();}
    synchronized void visible(boolean shown){visible=shown;notifyAll();}
    synchronized boolean stopWindow(){
        if(finished)return true;
        stopRequested=true;releaseSurface=true;notifyAll();return false;
    }
    private static void require(boolean works,String name){if(!works)throw new IllegalStateException(name);}
    public void run(){
        try{
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY+2);
            init();
            long elapsed=0,mark=0;
            int interval=dense?17:33;
            while(!stopRequested){
                int w,h;
                synchronized(this){
                    while(!stopRequested&&(!visible||width<2||height<2||(still&&!changed))){mark=0;wait();}
                    if(stopRequested)break;
                    w=width;h=height;changed=false;
                }
                long now=SystemClock.elapsedRealtime();
                if(mark!=0)elapsed+=Math.min(90,now-mark);
                mark=now;frame(w,h,still?0:elapsed*.001f);
                if(stopRequested)break;
                require(eglSwapBuffers(display,window),"swap");
                int ms=(int)(SystemClock.elapsedRealtime()-now);frames++;took+=ms;
                if(frames==1)Log.i("SlovoAurora","EGL ready "+n+" points "+w+"x"+h);
                if(frames==45&&took/frames>28)interval=42;
                synchronized(this){if(!stopRequested&&!changed)wait(Math.max(1,interval-ms));}
            }
        }catch(Throwable e){
            if(!stopRequested){
                Log.w("SlovoAurora","Static portrait",e);new Handler(Looper.getMainLooper()).post(failed);
            }
        }finally{
            if(display!=EGL_NO_DISPLAY){
                if(window!=EGL_NO_SURFACE&&context!=EGL_NO_CONTEXT){
                    if(points!=0)glDeleteProgram(points);if(sky!=0)glDeleteProgram(sky);
                    if(buffer!=0)glDeleteBuffers(1,new int[]{buffer},0);
                }
                eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
                if(window!=EGL_NO_SURFACE)eglDestroySurface(display,window);
                if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
                eglReleaseThread();eglTerminate(display);
            }
            synchronized(this){finished=true;if(releaseSurface)surface.release();}
        }
    }
    private void init() throws IOException{
        display=eglGetDisplay(EGL_DEFAULT_DISPLAY);int[] num=new int[2];
        require(display!=EGL_NO_DISPLAY&&eglInitialize(display,num,0,num,1),"display");
        int[] attr={EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
        EGLConfig[] cfg=new EGLConfig[1];require(eglChooseConfig(display,attr,0,cfg,0,1,num,0)&&num[0]>0,"rgba8888");
        context=eglCreateContext(display,cfg[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
        require(context!=EGL_NO_CONTEXT,"context");
        window=eglCreateWindowSurface(display,cfg[0],surface,new int[]{EGL_NONE},0);
        require(window!=EGL_NO_SURFACE&&eglMakeCurrent(display,window,window,context),"surface");
        eglSwapInterval(display,1);
        points=program(read(R.raw.aurora_vertex),read(R.raw.aurora_point));
        sky=program("attribute vec4 aPoint; varying mediump vec2 uv; void main(){uv=aPoint.xy;gl_Position=vec4(uv,0.,1.);}",read(R.raw.aurora_sky));
        light=fetch(points);space=fetch(sky);
        n=budget;
        FloatBuffer vertices=ByteBuffer.allocateDirect((n+3)*16).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vertices.put(new float[]{-1,-1,0,1,3,-1,0,1,-1,3,0,1});
        Random random=new Random(28657L);
        int lines=dense?145:94;
        for(int i=0;i<n;i++){
            float group=random.nextFloat();
            float u=random.nextFloat(),v=random.nextFloat(),j=random.nextFloat();
            if(group<.72f)v=(float)((Math.floor(v*lines)+.5+(j-.5)*.11)/lines);
            vertices.put(u).put(v).put(group).put(j);
        }
        vertices.flip();
        glGenBuffers(1,num,0);buffer=num[0];
        glBindBuffer(GL_ARRAY_BUFFER,buffer);glBufferData(GL_ARRAY_BUFFER,vertices.remaining()*4,vertices,GL_STATIC_DRAW);
        glVertexAttribPointer(0,4,GL_FLOAT,false,16,0);glEnableVertexAttribArray(0);
        glDisable(GL_DEPTH_TEST);glDisable(GL_CULL_FACE);
    }
    private int[] fetch(int id){return new int[]{glGetUniformLocation(id,"uScreen"),glGetUniformLocation(id,"uCycle"),
        glGetUniformLocation(id,"uMind"),glGetUniformLocation(id,"uVoice")};}
    private void uniforms(int[] slots,int w,int h,float t){
        float s=Math.min(w,h);
        glUniform4f(slots[0],s/w,s/h,Math.max(1.2f,s/(dense?442f:328f)),dense?1.32f:1.58f);
        glUniform4f(slots[1],t,metrics[8],0,0);
        if(slots[2]>=0)glUniform4fv(slots[2],1,metrics,0);
        if(slots[3]>=0)glUniform4fv(slots[3],1,metrics,4);
    }
    private void frame(int w,int h,float t){
        glViewport(0,0,w,h);glDisable(GL_BLEND);
        glUseProgram(sky);uniforms(space,w,h,t);glDrawArrays(GL_TRIANGLES,0,3);
        glEnable(GL_BLEND);glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE,GL_ZERO,GL_ONE);
        glUseProgram(points);uniforms(light,w,h,t);glDrawArrays(GL_POINTS,3,n);
        if(frames==0)require(glGetError()==GL_NO_ERROR,"draw");
    }
    private String read(int id)throws IOException{
        try(InputStream in=app.getResources().openRawResource(id);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] block=new byte[2048];for(int k;(k=in.read(block))!=-1;)out.write(block,0,k);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
    private static int shader(int type,String src){
        int id=glCreateShader(type);glShaderSource(id,src);glCompileShader(id);
        int[] ok=new int[1];glGetShaderiv(id,GL_COMPILE_STATUS,ok,0);require(ok[0]==1,glGetShaderInfoLog(id));return id;
    }
    private static int program(String vs,String fs){
        int v=shader(GL_VERTEX_SHADER,vs),f=shader(GL_FRAGMENT_SHADER,fs);
        int program=glCreateProgram();glAttachShader(program,v);glAttachShader(program,f);
        glBindAttribLocation(program,0,"aPoint");glLinkProgram(program);
        int[] ok=new int[1];glGetProgramiv(program,GL_LINK_STATUS,ok,0);require(ok[0]==1,glGetProgramInfoLog(program));
        glDeleteShader(v);glDeleteShader(f);return program;
    }
}
