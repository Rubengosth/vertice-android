package dev.vertice.assistant;

import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;
import java.util.concurrent.*;

/** Explicit encyclopedic requests only. No conversation or private memory leaves the device. */
final class PublicResearch {
    record Outcome(String text,boolean success){}
    interface Callback {void done(String answer,boolean ok);}
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static boolean busy;
    static synchronized boolean busy(){return busy;}
    static synchronized boolean start(String topic,Callback callback){
        if(busy)return false;
        if(!PrivacyRules.publicTopic(topic)){callback.done("Esta búsqueda no es adecuada para el motor de referencia pública. No envié ningún dato.",false);return true;}
        busy=true;
        WORKER.execute(()->{String answer;boolean ok=false;
            Outcome result=obtain(topic);answer=result.text();ok=result.success();
            synchronized(PublicResearch.class){busy=false;}
            callback.done(answer,ok);
        });return true;
    }
    static Outcome obtain(String topic){
        if(!HybridPlanner.safeTopic(topic))return new Outcome("No envié la consulta: necesito un tema público sin datos privados.",false);
        try{return fetch(topic);}catch(Exception e){return new Outcome("No pude obtener fuentes públicas ahora. Comprueba la conexión o intenta otra vez.",false);}
    }
    private static Outcome fetch(String topic)throws Exception{
        URL url=new URL("https://es.wikipedia.org/w/api.php?action=query&generator=search&gsrnamespace=0&gsrlimit=3&gsrsearch="+URLEncoder.encode(topic,StandardCharsets.UTF_8.name())+"&prop=extracts&exintro=1&explaintext=1&exchars=550&exlimit=3&format=json&formatversion=2");
        HttpsURLConnection connection=(HttpsURLConnection)url.openConnection();
        connection.setConnectTimeout(7000);connection.setReadTimeout(9000);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent","VerticeAndroid/0.7 (https://github.com/Rubengosth/vertice-android; reference search)");
        connection.setRequestProperty("Accept","application/json");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("HTTP "+connection.getResponseCode());
            try(InputStream input=connection.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int size;
                while((size=input.read(buffer))!=-1){if(bytes.size()+size>262144)throw new IOException("Respuesta demasiado grande");bytes.write(buffer,0,size);}
                return parseOutcome(bytes.toString(StandardCharsets.UTF_8.name()));
            }
        }finally{connection.disconnect();}
    }
    static String parse(String raw)throws JSONException{return parseOutcome(raw).text();}
    static Outcome parseOutcome(String raw)throws JSONException{
        JSONObject obj=new JSONObject(raw);if(obj.has("error"))throw new JSONException("Servicio devolvió error");
        JSONObject query=obj.optJSONObject("query");JSONArray pages=query==null?null:query.optJSONArray("pages");
        if(pages==null||pages.length()==0)return new Outcome("No encontré coincidencias en Wikipedia. Intenta con un tema más específico.",false);
        List<JSONObject> ranked=new ArrayList<>();for(int i=0;i<pages.length();i++){JSONObject p=pages.optJSONObject(i);if(p!=null)ranked.add(p);}
        ranked.sort(Comparator.comparingInt(p->p.optInt("index",Integer.MAX_VALUE)));
        List<String> matches=new ArrayList<>();
        for(JSONObject p:ranked){
            int id=p.optInt("pageid",-1);String title=p.optString("title","").strip(),excerpt=p.optString("extract","").replaceAll("\\s+"," ").strip();
            if(id<=0||title.isEmpty()||excerpt.isEmpty())continue;
            // Short attributed extracts, not full articles; avoid unrelated or inappropriate results.
            if(title.length()>160||!PrivacyRules.publicTopic(title)||PrivacyRules.sensitive(excerpt))continue;
            String[] words=excerpt.split(" ");if(words.length>25)excerpt=String.join(" ",Arrays.copyOf(words,25))+"…";
            if(!PrivacyRules.publicTopic(excerpt.substring(0,Math.min(175,excerpt.length()))))continue;
            matches.add(title+": "+excerpt+"\nFuente: Wikipedia en español · https://es.wikipedia.org/?curid="+id);
            if(matches.size()>=2)break;
        }
        if(matches.isEmpty())return new Outcome("Encontré resultados, pero no un extracto adecuado para mostrar. Reformula el tema.",false);
        return new Outcome("Encontré "+matches.size()+" referencia(s) pública(s).\n\n"+String.join("\n\n",matches)+"\n\nExtractos de Wikipedia (CC BY-SA); verifica la fuente si necesitas datos actuales.",true);
    }
}
