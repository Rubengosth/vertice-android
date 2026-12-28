package dev.vertice.assistant;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;
import org.json.*;

final class MemoryVault extends SQLiteOpenHelper {
    record Entry(long id,String text,long due){}
    record Turn(String user,String reply){}
    record Learned(String key,String label){}
    private static final String FACTS="learned_facts_v1",ALIASES="learned_app_aliases_v1";
    private JSONObject object(String key){try{return new JSONObject(options.getString(key,"{}"));}catch(Exception e){return new JSONObject();}}
    private boolean persist(String key,JSONObject object){return options.edit().putString(key,object.toString()).commit();}
    synchronized boolean learn(ConversationLearning.Fact fact){
        if(!remember()||fact==null||!ConversationLearning.safePhrase(fact.value(),120))return false;
        JSONObject facts=object(FACTS);
        if(!facts.has(fact.key())&&facts.length()>=32)return false;
        try{facts.put(fact.key(),fact.value());return persist(FACTS,facts);}catch(Exception e){return false;}
    }
    synchronized String preference(String key){return remember()?object(FACTS).optString(key,""):"";}
    synchronized List<Learned> learned(){
        List<Learned> out=new ArrayList<>();if(!remember())return out;
        JSONObject facts=object(FACTS);for(Iterator<String> i=facts.keys();i.hasNext();){String k=i.next();out.add(new Learned("fact:"+k,facts.optString(k)));}
        JSONObject aliases=object(ALIASES);for(Iterator<String> i=aliases.keys();i.hasNext();){
            String k=i.next();JSONObject a=aliases.optJSONObject(k);if(a!=null)out.add(new Learned("alias:"+k,"«"+a.optString("name")+"» = "+a.optString("label")));
        }
        return out;
    }
    synchronized boolean forgetLearned(String key){
        if(key.startsWith("fact:")){JSONObject o=object(FACTS);o.remove(key.substring(5));return persist(FACTS,o);}
        if(key.startsWith("alias:")){JSONObject o=object(ALIASES);o.remove(key.substring(6));return persist(ALIASES,o);}
        return false;
    }
    synchronized String learnedSummary(){
        if(!remember())return "La memoria de conversación está desactivada.";
        List<Learned> rows=learned();
        if(rows.isEmpty())return "Aún no tengo preferencias ni nombres aprendidos. Puedo recordarlos cuando me los cuentes.";
        List<String> out=new ArrayList<>();for(Learned l:rows.subList(0,Math.min(8,rows.size())))out.add("• "+l.label());
        return "Esto es lo que recuerdo:\n"+String.join("\n",out)+(rows.size()>8?"\nPuedes ver el resto en Memoria.":"");
    }
    synchronized boolean teachAlias(String alias,AppDirectory.Item app){
        if(!remember()||!ConversationLearning.safePhrase(alias,45)||app==null)return false;
        JSONObject aliases=object(ALIASES);String key=ConversationLearning.key(alias);
        if(key.isBlank()||(!aliases.has(key)&&aliases.length()>=32))return false;
        try{aliases.put(key,new JSONObject().put("name",alias).put("label",app.label()).put("component",app.component().flattenToString()));return persist(ALIASES,aliases);}catch(Exception e){return false;}
    }
    synchronized AppDirectory.Item resolveAlias(String alias,List<AppDirectory.Item> catalog){
        if(!remember()||!AppDirectory.match(alias,catalog).isEmpty())return null;
        JSONObject a=object(ALIASES).optJSONObject(ConversationLearning.key(alias));if(a==null)return null;
        String component=a.optString("component"),label=a.optString("label");
        for(AppDirectory.Item item:catalog)
            if(component.equals(item.component().flattenToString())&&label.equals(item.label())&&AppDirectory.match(label,catalog).size()==1)return item;
        return null;
    }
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
        if(!remember()||user==null||reply==null||user.length()>600||reply.length()>2500||PrivacyRules.sensitive(user)||PrivacyRules.sensitive(reply))return;
        String both=Router.normalize(user+" "+reply);
        if(both.matches(".*\\b(?:contrasena|password|token|pin|clave|tarjeta|pasaporte|dni)\\b.*"))return;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            ContentValues v=new ContentValues();v.put("user",user);v.put("reply",reply);db.insertOrThrow("turns",null,v);
            db.execSQL("DELETE FROM turns WHERE id NOT IN (SELECT id FROM turns ORDER BY id DESC LIMIT 48)");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    synchronized List<Turn> history(){
        List<Turn> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT user,reply FROM turns ORDER BY id DESC LIMIT 48",null)){while(c.moveToNext())rows.add(new Turn(c.getString(0),c.getString(1)));}
        Collections.reverse(rows);return rows;
    }
    synchronized void clearTurns(){getWritableDatabase().delete("turns",null,null);options.edit().remove("last_app").remove("last_public_topic").remove(FACTS).remove(ALIASES).apply();}
    void lastApp(String name){if(remember()&&name!=null&&!name.isBlank())options.edit().putString("last_app",name).apply();}
    void lastPublicTopic(String topic){if(remember()&&HybridPlanner.safeTopic(topic))options.edit().putString("last_public_topic",topic).apply();}
    String lastPublicTopic(){return remember()?options.getString("last_public_topic",""):"";}
    String lastApp(){return remember()?options.getString("last_app",""):"";}
    String lastReply(){List<Turn> list=history();return list.isEmpty()?"":list.get(list.size()-1).reply();}
    String recentContext(){return relevantContext("");}
    String relevantContext(String question){
        if(!remember())return "";
        StringBuilder b=new StringBuilder();
        JSONObject facts=object(FACTS);
        for(String key:List.of("estilo","tono")){String v=facts.optString(key);if(!v.isBlank())b.append(v).append(". ");}
        List<Learned> relevant=new ArrayList<>(learned());
        relevant.removeIf(l->!l.key().startsWith("fact:")||l.key().equals("fact:estilo")||l.key().equals("fact:tono")||ConversationLearning.relevance(question,l.label())==0);
        relevant.sort(Comparator.comparingInt((Learned l)->ConversationLearning.relevance(question,l.label())).reversed());
        for(Learned item:relevant.subList(0,Math.min(2,relevant.size())))b.append(bound(item.label(),110)).append(". ");
        List<Turn> rows=history();
        int recentStart=Math.max(0,rows.size()-3);
        List<Turn> older=new ArrayList<>(rows.subList(0,recentStart));
        older.removeIf(t->PrivacyRules.sensitive(t.user())||PrivacyRules.sensitive(t.reply())||ConversationLearning.relevance(question,t.user()+" "+t.reply())==0);
        older.sort(Comparator.comparingInt((Turn t)->ConversationLearning.relevance(question,t.user()+" "+t.reply())).reversed());
        for(Turn t:older.subList(0,Math.min(2,older.size()))){if(b.length()>460)break;appendTurn(b,t,90,110);}
        for(int i=recentStart;i<rows.size();i++){Turn t=rows.get(i);if(!PrivacyRules.sensitive(t.user())&&!PrivacyRules.sensitive(t.reply()))appendTurn(b,t,85,100);}
        for(Entry note:notes())if(b.length()<900&&!PrivacyRules.sensitive(note.text())&&ConversationLearning.relevance(question,note.text())>0){b.append("Nota: ").append(bound(note.text(),100)).append("\n");break;}
        return bound(b.toString(),1250);
    }
    private static void appendTurn(StringBuilder b,Turn t,int userLimit,int replyLimit){
        b.append("\nUsuario: ").append(bound(t.user(),userLimit)).append("\nVÉRTICE: ").append(bound(t.reply(),replyLimit)).append("\n");
    }
    private static String bound(String s,int max){return s.length()<=max?s:s.substring(0,max);}
}
