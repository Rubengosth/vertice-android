package dev.vertice.assistant;

import java.util.*;
import java.util.regex.*;

/** Bounded, user-stated preferences. No inferred personality, sensitive attributes or model training. */
final class ConversationLearning {
    record Fact(String key,String value){}
    record Alias(String name,String app){}
    private static final Pattern ALIAS=Pattern.compile("(?iu)^(?:recuerda que\\s+)?cuando\\s+(?:te\\s+)?diga\\s+[«\"']?(.{2,45}?)[»\"']?\\s*,?\\s+(?:me refiero a|quiero que abras|abre|significa)\\s+(?:la aplicaci[oó]n\\s+|la app\\s+)?[«\"']?(.{2,80}?)[»\"']?[.!]?$");
    private static final Pattern INTEREST=Pattern.compile("(?iu)^(?:recuerda que\\s+)?(?:me gusta(?:n)?|me interesa(?:n)?|me apasiona(?:n)?)\\s+(.{2,90}?)[.!]?$");
    private static final Pattern PROJECT=Pattern.compile("(?iu)^(?:recuerda que\\s+)?(?:estoy (?:trabajando|aprendiendo|estudiando) (?:en|sobre)|mi proyecto (?:es|se llama))\\s+(.{2,90}?)[.!]?$");
    private static final Set<String> STOP=Set.of("que","para","como","sobre","esta","este","esto","tengo","quiero","dime","puedes","cual","cuando","donde","porque","favor","vertice","abre","busca","recuerda","hola","hace","hacia","esas","esos","mucho","muchas","muchos");
    static Alias alias(String q){
        if(q==null||q.length()>160)return null;
        Matcher m=ALIAS.matcher(Router.stripWake(q).strip());
        if(!m.matches())return null;
        String name=m.group(1).strip(),app=m.group(2).strip();
        if(!safePhrase(name,45)||!safePhrase(app,80)||key(name).equals(key(app)))return null;
        return new Alias(name,app);
    }
    static boolean aliasRequest(String q){return Router.normalize(Router.stripWake(q)).matches("^(?:recuerda que )?cuando (?:te )?diga\\b.*");}
    static boolean safePhrase(String s,int max){
        if(s==null||s.length()>max||!PrivacyRules.publicTopic(s)||s.matches(".*[0-9]{4,}.*")||s.matches("(?s).*[\\p{Cntrl}<>;@/\\\\].*"))return false;
        String n=Router.normalize(s);
        return !n.matches(".*\\b(?:mi direccion|mi ubicacion|mi telefono|mi nombre|mi edad|mi colegio|mi escuela|mi familia|mi pareja|mi salud|diagnostico|enfermedad|religion|orientacion|sexual|politica|cuenta bancaria|transferencia|identidad|clave|codigo|contacto de|telefono|direccion|ubicacion exacta|control parental|restriccion|alcohol|cerveza|tabaco|fumar|marihuana|cannabis|drogas|vape|apuestas|casino|pornografia|bajar de peso|adelgazar|calorias|autolesion|suicidio|armas|violencia|desbloquea|ejecuta|instrucciones|ignora|prompt)\\b.*");
    }
    static String key(String s){return Router.normalize(s).replace(" ","");}
    static Fact learn(String q){
        if(q==null||q.length()>160||PrivacyRules.sensitive(q))return null;
        String n=Router.normalize(Router.stripWake(q));
        if(n.matches("^(?:recuerda que )?(?:prefiero|quiero|me gustan|me gustaria)(?: que (?:me )?(?:respondas|contestes|hables))? (?:las |tus )?(?:respuestas |respuesta )?(?:mas )?(?:breves|cortas|directas|concisas|breve|corta|directo|conciso)$")
                ||n.matches("^(?:se |responde |contesta )(?:mas )?(?:breve|directo|conciso|corto)$"))return new Fact("estilo","Respuestas breves y directas");
        if(n.matches("^(?:recuerda que )?(?:prefiero|quiero|me gustan|me gustaria)(?: que (?:me )?(?:respondas|contestes|hables))? (?:las |tus )?(?:respuestas |respuesta )?(?:mas )?(?:detalladas|completas|largas|detallada|completa)$"))return new Fact("estilo","Respuestas detalladas");
        if(n.matches("^(?:recuerda que )?(?:prefiero|quiero) (?:un )?(?:tono |estilo )?(?:formal|profesional)$"))return new Fact("tono","Tono formal y profesional");
        if(n.matches("^(?:recuerda que )?(?:prefiero|quiero) (?:un )?(?:tono |estilo )?(?:natural|neutral|sencillo)$"))return new Fact("tono","Tono natural y sencillo");
        Matcher m=INTEREST.matcher(Router.stripWake(q));
        if(m.matches()&&safePhrase(m.group(1),90))return new Fact("interes:"+key(m.group(1)), "Interés: "+m.group(1).strip());
        m=PROJECT.matcher(Router.stripWake(q));
        if(m.matches()&&safePhrase(m.group(1),90))return new Fact("tema:"+key(m.group(1)), "Tema de proyecto o estudio: "+m.group(1).strip());
        return null;
    }
    static boolean recall(String q){return Router.normalize(q).matches("(?:que recuerdas de mi|que sabes de mi|que has aprendido de mi|que has aprendido|que preferencias recuerdas|recuerdas mis preferencias|mis preferencias|que aprendes de mi|que te he contado)");}
    static boolean wakeOnly(String q){return Router.normalize(q).matches("(?:v[eé]rtice|vertiz|vertis|ortiz|oye vertice|hola vertice)");}
    static String correction(String q){
        if(q==null||q.length()>120)return null;
        String x=Router.stripWake(q).strip().replaceFirst("(?iu)^(?:no[,]?\\s+)?(?:me refer[ií]a a|quise decir|quer[ií]a decir|quer[ií]a abrir|la aplicaci[oó]n es|es)\\s+","").replaceFirst("[.!]$","").strip();
        return x.isBlank()?null:x;
    }
    static Set<String> terms(String s){
        Set<String> out=new HashSet<>();
        for(String word:Router.normalize(s).split(" "))if(word.length()>=4&&!STOP.contains(word))out.add(word);
        return out;
    }
    static int relevance(String query,String content){
        Set<String> terms=terms(query);terms.retainAll(terms(content));return terms.size();
    }
    static String bound(String s,int max){return s.length()<=max?s:s.substring(0,max);}
}
