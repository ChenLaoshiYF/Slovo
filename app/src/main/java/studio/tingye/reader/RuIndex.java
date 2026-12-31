package studio.tingye.reader;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.util.LruCache;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.regex.*;
import java.util.zip.InflaterInputStream;
import org.json.*;

/** Read-only offline reference. One seek per 48K block. No installation copy or full DB scan. */
final class RuIndex implements Closeable {
  private final Context app;
  private AssetFileDescriptor file;
  private FileInputStream owner;
  private String[] first;
  private long[] offset;
  private boolean unavailable;
  private final LruCache<Integer,HashMap<String,String>> pages=new LruCache<>(18);
  static final Pattern TOKEN=Pattern.compile("[а-яА-ЯёЁ][а-яА-ЯёЁ́]*(?:[-‑‐][а-яА-ЯёЁ][а-яА-ЯёЁ́]*)*");
  private static final Pattern CYR=Pattern.compile("[а-яё-]+");
  RuIndex(Context c){app=c.getApplicationContext();}
  private void start()throws IOException{
    file=app.getAssets().openFd("ru-reference.bin");
    owner=new FileInputStream(file.getFileDescriptor());
    owner.getChannel().position(file.getStartOffset());
    DataInputStream in=new DataInputStream(new BufferedInputStream(owner,32768));
    if(in.readInt()!=0x534c5631)throw new IOException("reference signature");
    int n=in.readInt();
    if(n<1||n>40000)throw new IOException("reference directory");
    first=new String[n];offset=new long[n+1];long start=file.getStartOffset()+8;
    for(int i=0;i<n;i++){
      int len=in.readUnsignedShort(),size=in.readInt();
      if(len>2048||size<=0||size>524288)throw new IOException("reference bounds");
      byte[] bytes=new byte[len];in.readFully(bytes);
      first[i]=new String(bytes,StandardCharsets.UTF_8);offset[i+1]=offset[i]+size;start+=len+6;
    }
    for(int i=0;i<=n;i++)offset[i]+=start;
    if(offset[n]!=file.getStartOffset()+file.getLength())throw new IOException("reference length");
  }
  private synchronized String read(String k){
    if(unavailable||k.length()>512)return null;
    try{
      if(first==null)start();
      int i=Arrays.binarySearch(first,k);if(i<0)i=-i-2;if(i<0)return null;
      HashMap<String,String> map=pages.get(i);
      if(map==null){
        byte[] compressed=new byte[(int)(offset[i+1]-offset[i])];ByteBuffer buf=ByteBuffer.wrap(compressed);
        FileChannel ch=owner.getChannel();
        while(buf.hasRemaining())if(ch.read(buf,offset[i]+buf.position())<=0)throw new EOFException();
        map=new HashMap<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(
            new InflaterInputStream(new ByteArrayInputStream(compressed)),StandardCharsets.UTF_8))){
          for(String line;(line=in.readLine())!=null;){
            int idx=line.indexOf('\t');if(idx>0)map.put(line.substring(0,idx),line.substring(idx+1));
          }
        }
        pages.put(i,map);
      }
      return map.get(k);
    }catch(IOException|RuntimeException e){
      android.util.Log.w("Slovo","Reference unavailable",e);close();return null;
    }
  }
  public synchronized void close(){
    unavailable=true;pages.evictAll();
    if(owner!=null)try{owner.close();}catch(IOException ignored){}
    if(file!=null)try{file.close();}catch(IOException ignored){}
  }
  JSONArray rows(String k){
    String r=read(k);if(r!=null)try{return new JSONArray(r);}catch(JSONException ignored){}
    return new JSONArray();
  }
  JSONArray entry(String k){return rows("H"+k);}
  Lexicon.Word word(String k){
    JSONArray x=rows("D"+k);return x.length()<3?null:new Lexicon.Word(k,x.optString(0),x.optString(1),x.optString(2));
  }
  static String clean(String v){return Lexicon.key(v).replaceAll("^[«„““\\s\"(]+|[\\s».?!。！？…,:;”\")]+$","").trim().replaceAll("\\s+"," ");}
  static String fixLayout(String s){
    String from="qwertyuiop[]asdfghjkl;'zxcvbnm,.~\u0060",to="йцукенгшщзхъфывапролджэячсмитьбюёё";
    StringBuilder b=new StringBuilder();
    for(int i=0;i<s.length();i++){int idx=from.indexOf(s.charAt(i));if(idx<0)return "";b.append(to.charAt(idx));}return Lexicon.key(b.toString());
  }
  static final class Reading{
    final Lexicon.Word word;final String label;
    Reading(Lexicon.Word w,String s){word=w;label=s;}
  }
  List<Reading> forms(String raw){
    ArrayList<Reading> list=new ArrayList<>();String k=Lexicon.key(raw);
    if(!CYR.matcher(k).matches())return list;
    JSONArray arr=rows("F"+k);
    for(int i=0;i<arr.length();i++){
      JSONArray row=arr.optJSONArray(i);if(row==null)continue;
      Lexicon.Word w=word(row.optString(0));if(w==null)continue;
      String tag=row.optString(1);
      if(tag.matches("я|ты|он / она / оно|мы|вы|они"))tag="动词变位 · "+tag;
      list.add(new Reading(w,tag));
    }
    return list;
  }
  void enrich(String q,Map<String,Lexicon.Word> hit,boolean exact){
    if(CYR.matcher(q).matches()){
      Lexicon.Word w=word(q);
      if(w!=null)hit.putIfAbsent(q,w);
      for(Reading r:forms(q))if(!r.label.isEmpty()||w==null)hit.putIfAbsent(r.word.k,r.word);
    }else if(!exact){
      boolean lat=q.matches("[a-z'\\[\\];,.]{2,36}");
      JSONArray a=rows((lat?"L":"Z")+q);
      for(int i=0;i<a.length();i++){
        Lexicon.Word w=word(a.optString(i));if(w!=null)hit.putIfAbsent(w.k,w);
      }
      if(lat){
        String typed=fixLayout(q);Lexicon.Word w=word(typed);
        if(w!=null)hit.putIfAbsent(w.k,w);
        if(typed.length()>2)for(Reading r:forms(typed))hit.putIfAbsent(r.word.k,r.word);
      }
    }
  }
  List<Lexicon.Word> similar(String q){
    String k=Lexicon.key(q);LinkedHashSet<String> ids=new LinkedHashSet<>();
    if(!k.matches("[а-я-]{3,30}"))return new ArrayList<>();
    for(int i=-1;i<k.length();i++){
      String s=i<0?k:k.substring(0,i)+k.substring(i+1);
      JSONArray a=rows("Y"+s);for(int j=0;j<a.length();j++)ids.add(a.optString(j));
      if(i>=0)ids.add(s);
    }
    ArrayList<Lexicon.Word> results=new ArrayList<>();
    for(String id:ids)if(!id.equals(k)&&Lexicon.oneEdit(k,id)){
      Lexicon.Word w=word(id);if(w!=null)results.add(w);if(results.size()>=5)break;
    }
    return results;
  }
  JSONArray guide(String ru){
    JSONArray n=rows("N"+clean(ru));
    if(n.length()<5||ru.trim().endsWith("?")!=n.optString(0).endsWith("?"))return new JSONArray();
    return n;
  }
  static final class Pair{
    final String ru,zh,source;
    Pair(String ru,String zh,String source){this.ru=ru;this.zh=zh;this.source=source;}
    Pair(JSONArray v){ru=v.optString(0);zh=v.optString(1);source=v.optString(2);}
  }
  Pair pair(int id){JSONArray r=rows("S"+id);return r.length()>=3?new Pair(r):null;}
  Pair sentence(String q){
    if(q.length()>200)return null;
    boolean zh=q.matches("(?s).*[一-鿿].*");
    String v=read((zh?"U":"X")+Lexicon.key(q).replaceFirst("[.!！。?？ ]+$",""));
    if(v==null)return null;try{
      Pair p=pair(Integer.parseInt(v));
      if(p!=null && q.trim().matches("(?s).*[?？]$")!=(zh?p.zh:p.ru).trim().matches("(?s).*[?？]$"))return null;
      return p;
    }catch(NumberFormatException ignored){return null;}
  }
  List<Pair> examples(String query,int limit){
    String q=clean(query);ArrayList<Pair> result=new ArrayList<>();
    if(q.isEmpty()||q.length()>160)return result;
    boolean han=q.matches("[\\p{IsHan}]{2,}");
    if(!han&&!q.matches("[а-я-]+(?: [а-я-]+)*"))return result;
    String[] parts=q.split(" ");
    JSONArray best=null;Set<String> roots=new LinkedHashSet<>();
    if(han)best=rows("C"+q.substring(0,2));
    else for(String t:parts){
      JSONArray ids=rows("E"+t);
      if((best==null||best.length()>ids.length())&&ids.length()>0)best=ids;
      if(parts.length==1){
        for(Reading r:forms(t))if(!r.word.k.equals(t))roots.add(r.word.k);
      }
    }
    LinkedHashSet<Integer> candidates=new LinkedHashSet<>();
    if(best!=null)for(int i=0;i<best.length();i++)candidates.add(best.optInt(i));
    if(!han)for(String k:roots){
      JSONArray a=rows("E"+k);for(int i=0;i<a.length();i++)candidates.add(a.optInt(i));
    }
    int examined=0;
    for(int id:candidates){
      if(++examined>100||result.size()>=limit)break;
      Pair p=pair(id);if(p==null)continue;
      if(han&&!p.zh.contains(q))continue;
      if(parts.length>1&&!(' '+Lexicon.key(p.ru).replaceAll("[^а-я-]+"," ")+' ').contains(" "+q+" "))continue;
      result.add(p);
    }
    return result;
  }
}
