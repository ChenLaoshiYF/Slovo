package studio.tingye.reader;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.regex.*;

/** 96-dimensional joint Chinese/Russian encoder. Loaded lazily off the UI thread. */
final class ExampleModel {
    static final int D=VectorCpu.D;
    static final String ID="608b2e1d63201b97432ac27d57f8494353b997cafe297fc90ca68814219de5f0";
    private static final String SOURCE="9d5710788309c9c2eb610ab26ef472e8a8eb99382fc75175eafb6dd2edb7b669";
    private static final Pattern RU=Pattern.compile("[а-я]+"),ZH=Pattern.compile("[一-鿿]+");
    private static volatile ExampleModel instance;
    private final int[] table=new int[65536];
    private final String[] features;
    private final byte[] vectors;
    private final float[] weights;
    private final Map<Character,Character> simplified=new HashMap<>();
    final int[] ids;
    final byte[] rows;
    final float[] norm;
    final int count;
    final int original;

    static ExampleModel get(Context c)throws IOException{
        ExampleModel m=instance;
        if(m==null)synchronized(ExampleModel.class){
            if(instance==null)instance=new ExampleModel(c.getApplicationContext());
            m=instance;
        }
        return m;
    }
    static void trim(){instance=null;}
    private static String hex(byte[] data){
        StringBuilder s=new StringBuilder();
        for(byte b:data)s.append(Character.forDigit((b&255)>>>4,16)).append(Character.forDigit(b&15,16));
        return s.toString();
    }
    private ExampleModel(Context c)throws IOException{
        List<RuIndex.Pair> extra=ScenarioPhrases.of(c).list;
        MessageDigest md;
        try{md=MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new IOException(e);}
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new DigestInputStream(
                c.getAssets().open("example-model.bin"),md),64*1024))){
            if(in.readInt()!=0x53564d31||in.readInt()!=D)throw new IOException("example index version");
            int size=in.readInt();original=in.readInt();int mappings=in.readInt();
            if(size<100||size>50000||original<1||original>30000||mappings<0||mappings>25000)throw new IOException("example header");
            byte[] ref=new byte[32];in.readFully(ref);
            if(!SOURCE.equals(hex(ref)))throw new IOException("wrong reference");
            count=original+extra.size();
            features=new String[size];vectors=new byte[size*D];weights=new float[size];
            for(int i=0;i<mappings;i++)simplified.put(in.readChar(),in.readChar());
            byte[] raw=new byte[256];
            for(int i=0;i<size;i++){
                int n=in.readUnsignedByte();in.readFully(raw,0,n);
                String key=new String(raw,0,n,StandardCharsets.UTF_8);
                int slot=slot(key);
                if(table[slot]!=0)throw new IOException("duplicate token");
                features[i]=key;table[slot]=i+1;
                weights[i]=in.readFloat();in.readFully(vectors,i*D,D);
            }
            ids=new int[count];norm=new float[count];rows=new byte[count*D];
            for(int i=0;i<original;i++){
                ids[i]=in.readInt();norm[i]=in.readFloat();
                if(ids[i]<0||!(norm[i]>0&&norm[i]<=1))throw new IOException("example row");
            }
            in.readFully(rows,0,original*D);
            if(in.read()!=-1||!ID.equals(hex(md.digest())))throw new IOException("example checksum");
        }
        for(int i=original;i<count;i++){
            RuIndex.Pair p=extra.get(i-original);
            ids[i]=-(i-original+1);
            float[] vector=encode(p.ru),other=encode(p.zh);
            for(int j=0;j<D;j++)vector[j]+=other[j];
            norm[i]=pack(vector,rows,i*D);
            if(norm[i]<=0)norm[i]=1;
        }
    }
    private int slot(String key){
        int hash=key.hashCode()*0x9e3779b9, i=(hash^(hash>>>16))&65535;
        while(table[i]!=0&&!features[table[i]-1].equals(key))i=(i+1)&65535;
        return i;
    }
    private void add(Set<Integer> bag,String key){
        int i=table[slot(key)];
        if(i!=0&&bag.size()<256)bag.add(i-1);
    }
    float[] encode(String raw){
        String input=raw.toLowerCase(Locale.ROOT).replace("\u0301","").replace('ё','е');
        if(!simplified.isEmpty()){
            StringBuilder s=new StringBuilder(input);
            for(int i=0;i<s.length();i++)s.setCharAt(i,simplified.getOrDefault(s.charAt(i),s.charAt(i)));
            input=s.toString();
        }
        Set<Integer> bag=new LinkedHashSet<>();
        Matcher words=RU.matcher(input);
        while(words.find()&&bag.size()<256){
            String word=words.group();add(bag,"w"+word);
            if(word.length()>2){
                String padded="^"+word+"$";
                for(int i=0;i+2<padded.length();i++)add(bag,"r"+padded.substring(i,i+3));
                if(word.length()>4)add(bag,"p"+word.substring(0,4));
            }
        }
        Matcher chinese=ZH.matcher(input);
        while(chinese.find()&&bag.size()<256){
            String word=chinese.group();
            for(int i=0;i<word.length();i++)add(bag,word.substring(i,i+1));
            for(int i=0;i+1<word.length();i++)add(bag,word.substring(i,i+2));
        }
        float[] out=new float[D];
        for(int k:bag){
            int start=k*D;
            float gain=weights[k];
            for(int i=0;i<D;i++)out[i]+=vectors[start+i]*gain;
        }
        double sum=0;
        for(float v:out)sum+=v*v;
        if(sum>0){
            float inv=(float)(1/Math.sqrt(sum));
            for(int i=0;i<D;i++)out[i]*=inv;
        }
        return out;
    }
    static float pack(float[] x,byte[] out,int offset){
        float highest=0;
        for(float v:x)highest=Math.max(highest,Math.abs(v));
        if(!(highest>0))return 0;
        int sum=0;
        for(int i=0;i<D;i++){
            int q=Math.max(-127,Math.min(127,Math.round(x[i]*(127f/highest))));
            out[offset+i]=(byte)q;sum+=q*q;
        }
        return (float)(1/Math.sqrt(sum));
    }
    float[] cpu(float[] input){
        byte[] q=new byte[D];
        float factor=pack(input,q,0);
        float[] result=new float[count];
        if(factor==0)return result;
        int[] scores=VectorCpu.compute(rows,q);
        for(int i=0;i<count;i++)result[i]=scores[i]*norm[i]*factor;
        return result;
    }
    RuIndex.Pair pair(Context c,RuIndex index,int pos){
        int id=ids[pos];
        return id>=0?index.pair(id):ScenarioPhrases.of(c).list.get(-id-1);
    }
}
