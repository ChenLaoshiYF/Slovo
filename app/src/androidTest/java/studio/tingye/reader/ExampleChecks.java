package studio.tingye.reader;

import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import java.util.*;
import org.json.JSONObject;

/** On-device parity test. This asserts native execution and never infers a hardware win from enumeration. */
final class ExampleChecks {
    static int checks;
    private static void yes(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checks++;
    }
    static String run(Instrumentation i)throws Exception{
        Context c=i.getTargetContext();
        checks=0;
        JSONObject result=new JSONObject();
        ServiceInfo si=c.getPackageManager().getServiceInfo(new ComponentName(c,ExampleService.class),0);
        yes(!si.exported && si.processName.endsWith(":slovo_examples"),"isolated service");
        Random rng=new Random(13355);
        yes(VectorCpu.nativeLoaded(),"native int8 not loaded");
        for(int k=0;k<100;k++){
            byte[] rows=new byte[(k*3+1)*VectorCpu.D],q=new byte[VectorCpu.D];
            rng.nextBytes(rows);rng.nextBytes(q);
            if(k==0){Arrays.fill(rows,(byte)-128);Arrays.fill(q,(byte)-128);}
            if(k==1){Arrays.fill(rows,(byte)127);Arrays.fill(q,(byte)-128);}
            yes(Arrays.equals(VectorCpu.javaDot(rows,q),VectorCpu.dot(rows,q)),"JNI parity "+k);
        }
        yes(VectorCpu.dot(new byte[2],new byte[96])==null,"shape");
        yes(!ExampleAcceleration.close(new float[]{1,0},new float[]{0,1}),"wrong result");
        yes(!ExampleAcceleration.close(new float[]{1,0},new float[]{1,Float.NaN}),"NaN");
        yes(!ExampleAcceleration.close(new float[]{1,0},null),"null");
        yes(ExampleAcceleration.close(new float[]{1,0},new float[]{.999f,.001f}),"precision");
        long start=System.nanoTime();
        ExampleModel m=ExampleModel.get(c);
        result.put("loadMs",(System.nanoTime()-start)/1000000);
        yes(m.original==13355 && m.count==13611,"size "+m.original+"/"+m.count);
        ScenarioPhrases bank=ScenarioPhrases.of(c);
        yes(bank.list.size()==256,"scenarios");
        for(RuIndex.Pair p:bank.list){
            yes(bank.find(p.ru)==p&&bank.find(p.zh)==p,"ambiguous "+p.ru);
        }
        ExampleAcceleration.disable(c);
        String[][] queries={{"想坐火车去莫斯科","莫斯科"},{"想去银行换钱","银行|换钱"},{"怎么去火车站","火车站|车站"}};
        try(RuIndex db=new RuIndex(c)){
            for(String[] q:queries){
                List<RuIndex.Pair> pairs=ExampleSearch.find(c,db,q[0],Collections.emptyList(),3);
                yes(pairs.size()>0&&pairs.size()<=3&&pairs.get(0).zh.matches(".*("+q[1]+").*"),q[0]);
                for(RuIndex.Pair p:ExampleSearch.find(c,db,q[0],pairs,3))
                    for(RuIndex.Pair old:pairs)yes(!p.zh.equals(old.zh)&&!p.ru.equals(old.ru),"exclude exact pairs");
            }
            for(String s:new String[]{"0","!","x","--","123456","abcdef","",null})
                yes(ExampleSearch.find(c,db,s,Collections.emptyList(),3).isEmpty(),"noise");
        }
        String report;
        if(EnginePolicy.gpuBuild()&&ExampleAcceleration.reason(c).isEmpty()){
            PrivateLink probe=new PrivateLink(ExampleService.class,500);
            try{
                Bundle got=probe.call(c,new Bundle(),ExampleService.PROBE,10000);
                yes(got!=null&&got.containsKey("count"),"dedicated driver enumeration");
                result.put("accelerators",got.getInt("count"));
            }finally{probe.disconnect();}
        }
        report=ExampleAcceleration.calibrate(c);
        yes(report!=null&&!report.trim().isEmpty(),"calibration");
        result.put("calibration",report);
        float[] q=m.encode("Где ближайшая аптека?");
        float[] ref=m.cpu(q);
        yes(ExampleAcceleration.close(ref,ExampleAcceleration.score(c,m,q)),"runtime");
        ExampleAcceleration.disable(c);
        yes(Arrays.equals(ref,ExampleAcceleration.score(c,m,q)),"user disabled");
        long[] times=new long[41];
        for(int k=-5;k<times.length;k++){
            start=System.nanoTime();float[] current=m.cpu(q);
            long elapsed=System.nanoTime()-start;
            if(k>=0)times[k]=elapsed;
            yes(Arrays.equals(ref,current),"determinism");
        }
        Arrays.sort(times);
        result.put("cpuMedianUs",times[20]/1000).put("cpuP95Us",times[38]/1000)
                .put("n",m.count).put("native",true).put("checks",checks);
        ExampleModel.trim();
        yes(Arrays.equals(ref,ExampleModel.get(c).cpu(q)),"reload");
        return result.toString();
    }
}
