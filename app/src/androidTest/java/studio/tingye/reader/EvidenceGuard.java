package studio.tingye.reader;
import android.content.*;
import android.database.*;
import android.database.sqlite.SQLiteDatabase;
import java.util.*;

/** Instrumentation runs in a disposable emulator. Never let its exercise answers become portrait evidence. */
final class EvidenceGuard implements AutoCloseable {
    private final WordActivity a;
    private final ArrayList<ContentValues> trials=new ArrayList<>();
    private final ArrayList<ContentValues> privateTime=new ArrayList<>();
    private final HashMap<String,Boolean> preferences=new HashMap<>();
    private final int scene;
    EvidenceGuard(WordActivity host){
        a=host;
        keep("recall_trial",trials);keep("portrait_private",privateTime);
        SharedPreferences p=a.getPreferences(0);
        scene=p.getInt(FrostPane.LAST_SCENE,0);
        for(String key:new String[]{ParticlePortrait.HIGH_QUALITY,Atelier.STILL,RecallLens.PAUSE,FrostPane.KEY,"glass.simple","topic.onlySelected","topic.selected.exam","topic.selected.grammar"})
            preferences.put(key,p.contains(key)?p.getBoolean(key,false):null);
    }
    private void keep(String table,List<ContentValues> out){
        try(Cursor c=a.data.getReadableDatabase().rawQuery("select * from "+table,null)){
            while(c.moveToNext()){ContentValues row=new ContentValues();DatabaseUtils.cursorRowToContentValues(c,row);out.add(row);}
        }
    }
    private void put(SQLiteDatabase db,String name,List<ContentValues> saved){
        db.delete(name,null,null);
        for(ContentValues row:saved)db.insertOrThrow(name,null,row);
    }
    public void close(){
        SQLiteDatabase db=a.data.getWritableDatabase();
        db.beginTransaction();
        try{put(db,"recall_trial",trials);put(db,"portrait_private",privateTime);db.setTransactionSuccessful();}
        finally{db.endTransaction();}
        SharedPreferences.Editor e=a.getPreferences(0).edit();
        for(String key:preferences.keySet()){
            Boolean value=preferences.get(key);if(value==null)e.remove(key);else e.putBoolean(key,value);
        }
        e.putInt(FrostPane.LAST_SCENE,scene);
        if(!e.commit())throw new AssertionError("Test prefs were not restored");
        a.data.invalidatePortrait();
    }
}
