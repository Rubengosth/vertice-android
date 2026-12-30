package dev.vertice.assistant;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

/** City-only weather reference. No location permission or device identifiers are sent. */
final class CityBrief {
    record Query(String city,boolean brief){}
    record Result(String text,boolean ok){}
    private static final Pattern REQUEST=Pattern.compile("(?iu)^(?:(?:dime|consulta|qué tal|que tal|cómo está|como esta)\\s+)?(?:el\\s+)?(clima|tiempo|temperatura|resumen diario)\\s+en\\s+(.{2,65})$");
    static Query parse(String input){
        Matcher m=REQUEST.matcher(Router.stripWake(input).replaceFirst("[?!.]+$","").strip());
        if(!m.matches())return null;
        String city=m.group(2).strip();
        if(!ConversationLearning.safePhrase(city,65)||!city.matches("[\\p{L} .,'-]+")||Router.normalize(city).matches(".*\\b(?:mi|mis|casa|colegio|escuela|direccion|ubicacion)\\b.*"))return null;
        return new Query(city,Router.normalize(m.group(1)).equals("resumen diario"));
    }
    private static JSONObject get(String url)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection(Proxy.NO_PROXY);
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(7000);c.setRequestProperty("Accept","application/json");
        try{if(c.getResponseCode()!=200)throw new IOException();try(InputStream in=c.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>65536)throw new IOException();bytes.write(b,0,n);}return new JSONObject(bytes.toString("UTF-8"));
        }}finally{c.disconnect();}
    }
    static JSONObject choose(JSONObject data,String city){
        JSONArray arr=data.optJSONArray("results");if(arr==null)return null;
        List<JSONObject> exact=new ArrayList<>();
        String[] name=city.split(",",2);
        for(int i=0;i<arr.length();i++){JSONObject p=arr.optJSONObject(i);if(p!=null&&Router.normalize(p.optString("name")).equals(Router.normalize(name[0]))&&(name.length==1||Router.normalize(p.optString("country")).equals(Router.normalize(name[1]))))exact.add(p);}
        return exact.size()==1?exact.get(0):null;
    }
    static String format(JSONObject current,String label){
        double temp=current.optDouble("temperature_2m",Double.NaN),rain=current.optDouble("precipitation",Double.NaN);
        String date=current.optString("time","");
        if(!Double.isFinite(temp)||!Double.isFinite(rain)||rain<0||date.isBlank())return null;
        return String.format(new Locale("es","PE"),"%s: %.1f °C; precipitación estimada %.1f mm. Actualización: %s. Fuente: Open-Meteo (https://open-meteo.com).",label,temp,rain,date.replace("T"," "));
    }
    static Result fetch(Query q){
        try{
            String cityEncoded=URLEncoder.encode(q.city().split(",",2)[0].strip(),"UTF-8");
            JSONObject data=get("https://geocoding-api.open-meteo.com/v1/search?name="+cityEncoded+"&count=5&language=es&format=json");
            JSONObject loc=choose(data,q.city());
            if(loc==null)return new Result("No identifiqué una ciudad única. Especifica ciudad y país, por ejemplo «Cusco, Perú».",false);
            double lat=loc.getDouble("latitude"),lon=loc.getDouble("longitude");
            if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)throw new IOException();
            JSONObject weather=get("https://api.open-meteo.com/v1/forecast?latitude="+lat+"&longitude="+lon+"&current=temperature_2m,precipitation&timezone=auto");
            JSONObject current=weather.getJSONObject("current");String label=loc.getString("name")+", "+loc.optString("country");
            String result=format(current,label);return result==null?new Result("La fuente no devolvió el estado del tiempo.",false):new Result(result,true);
        }catch(Exception ex){return new Result("No pude consultar el clima. Comprueba la conexión.",false);}
    }
}
