package dev.vertice.assistant;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

final class MemoryVault extends SQLiteOpenHelper {
    record Entry(long id,String text,long due){}
    record Turn(String user,String reply){}
    private static MemoryVault instance;
    static synchronized MemoryVault get(Context context){if(instance==null)instance=new MemoryVault(context.getApplicationContext());return instance;}
    private final android.content.SharedPreferences options;
    private MemoryVault(Context c){super(c,"vertice_memory.db",null,1);options=c.getSharedPreferences("vertice_options",Context.MODE_PRIVATE);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, created INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE reminders(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, due INTEGER NOT NULL, fired INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE turns(id INTEGER PRIMARY KEY AUTOINCREMENT, user TEXT NOT NULL, reply TEXT NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Migración pendiente");}
    boolean remember(){return options.getBoolean("remember",true);}
    void remember(boolean value){options.edit().putBoolean("remember",value).apply();if(!value)clearTurns();}
    boolean voiceWanted(){return options.getBoolean("voice_wanted",true);}
    void voiceWanted(boolean enabled){options.edit().putBoolean("voice_wanted",enabled).apply();}
    boolean alerts(){return options.getBoolean("battery_alerts",true);}
    void alerts(boolean enabled){options.edit().putBoolean("battery_alerts",enabled).apply();}
    boolean spoken(){return options.getBoolean("spoken",true);}
    void spoken(boolean value){options.edit().putBoolean("spoken",value).apply();}
    synchronized long addNote(String text){
        ContentValues v=new ContentValues();v.put("text",text);v.put("created",System.currentTimeMillis());
        return getWritableDatabase().insertOrThrow("notes",null,v);
    }
    synchronized long addReminder(String text,long due){
        ContentValues v=new ContentValues();v.put("text",text);v.put("due",due);
        return getWritableDatabase().insertOrThrow("reminders",null,v);
    }
    synchronized List<Entry> notes(){
        return list("SELECT id,text,created FROM notes ORDER BY id DESC LIMIT 100");
    }
    synchronized List<Entry> reminders(){
        return list("SELECT id,text,due FROM reminders ORDER BY due ASC LIMIT 100");
    }
    synchronized List<Entry> pending(){
        return list("SELECT id,text,due FROM reminders WHERE fired=0 ORDER BY due ASC LIMIT 100");
    }
    private List<Entry> list(String sql){
        List<Entry> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery(sql,null)){while(c.moveToNext())rows.add(new Entry(c.getLong(0),c.getString(1),c.getLong(2)));}
        return rows;
    }
    synchronized Entry pending(long id){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,text,due FROM reminders WHERE id=? AND fired=0",new String[]{Long.toString(id)})){
            return c.moveToFirst()?new Entry(c.getLong(0),c.getString(1),c.getLong(2)):null;
        }
    }
    synchronized boolean fired(long id){ContentValues v=new ContentValues();v.put("fired",1);return getWritableDatabase().update("reminders",v,"id=? AND fired=0",new String[]{Long.toString(id)})==1;}
    synchronized void deleteNote(long id){getWritableDatabase().delete("notes","id=?",new String[]{Long.toString(id)});}
    synchronized void deleteReminder(long id){getWritableDatabase().delete("reminders","id=?",new String[]{Long.toString(id)});}
    synchronized void record(String user,String reply){
        if(!remember()||user==null||reply==null||user.length()>600||reply.length()>2500)return;
        String both=Router.normalize(user+" "+reply);
        if(both.matches(".*\\b(?:contrasena|password|token|pin|clave|tarjeta|pasaporte|dni)\\b.*"))return;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            ContentValues v=new ContentValues();v.put("user",user);v.put("reply",reply);db.insertOrThrow("turns",null,v);
            db.execSQL("DELETE FROM turns WHERE id NOT IN (SELECT id FROM turns ORDER BY id DESC LIMIT 24)");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized List<Turn> history(){
        List<Turn> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT user,reply FROM turns ORDER BY id DESC LIMIT 24",null)){while(c.moveToNext())rows.add(new Turn(c.getString(0),c.getString(1)));}
        Collections.reverse(rows);return rows;
    }
    synchronized void clearTurns(){getWritableDatabase().delete("turns",null,null);options.edit().remove("last_app").apply();}
    void lastApp(String name){if(remember()&&name!=null&&!name.isBlank())options.edit().putString("last_app",name).apply();}
    String lastApp(){return remember()?options.getString("last_app",""):"";}
    String lastReply(){List<Turn> list=history();return list.isEmpty()?"":list.get(list.size()-1).reply();}
    String recentContext(){
        if(!remember())return "";
        StringBuilder b=new StringBuilder();
        List<Turn> rows=history();
        for(int i=Math.max(0,rows.size()-2);i<rows.size();i++){
            Turn t=rows.get(i);b.append("Usuario: ").append(bound(t.user(),140)).append("\nVÉRTICE: ").append(bound(t.reply(),180)).append("\n");
        }
        return b.toString();
    }
    String relevantContext(String question){
        if(!remember())return "";
        StringBuilder b=new StringBuilder(recentContext());
        Set<String> tokens=new HashSet<>(Arrays.asList(Router.normalize(question).split(" ")));
        int n=0;for(Entry note:notes()){
            boolean relevant=Arrays.stream(Router.normalize(note.text()).split(" ")).anyMatch(x->x.length()>=4&&tokens.contains(x));
            if(relevant){b.append("Nota: ").append(bound(note.text(),120)).append("\n");if(++n==3)break;}
        }
        return b.toString();
    }
    private static String bound(String s,int max){return s.length()<=max?s:s.substring(0,max);}
}
