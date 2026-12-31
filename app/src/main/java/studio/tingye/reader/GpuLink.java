package studio.tingye.reader;

import android.content.Context;
import android.os.Bundle;
import java.io.InterruptedIOException;

final class GpuLink {
    private static final PrivateLink LINK=new PrivateLink(InferenceService.class,60_000);
    static void cancel(){LINK.cancel();}
    static void disconnect(){LINK.disconnect();}
    static Bundle call(Context context,Bundle args,boolean probe,int seconds)throws InterruptedIOException{
        return LINK.call(context,args,probe?InferenceService.PROBE:InferenceService.GENERATE,seconds*1000);
    }
    private GpuLink(){}
}
