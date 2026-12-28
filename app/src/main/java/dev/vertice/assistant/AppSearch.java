package dev.vertice.assistant;

import java.util.regex.*;

/** Explicit app-search grammar. The model cannot turn a conversation into an outbound search. */
final class AppSearch {
    record Query(String text){}
    private static final String YT="you\\s*tube";
    private static final String PREFIX="(?:(?:por favor|quiero que|puedes|podr[ií]as)\\s+)?";
    private static final String FIND="(?:busca(?:me)?|buscar|encuentra)";
    private static final Pattern[] FORMS={
        Pattern.compile("(?iu)^"+PREFIX+"(?:abre(?:me)?|abrir|inicia|entra en|entra a)\\s+(?:la\\s+app\\s+de\\s+)?"+YT+"\\s+(?:y\\s+(?:luego\\s+)?|para\\s+)"+FIND+"\\s+(.+)$"),
        Pattern.compile("(?iu)^"+PREFIX+FIND+"\\s+en\\s+"+YT+"\\s+(.+)$"),
        Pattern.compile("(?iu)^"+PREFIX+FIND+"\\s+(.+?)\\s+en\\s+"+YT+"$")
    };
    static Query parse(String input){
        String raw=Router.stripWake(input);
        if(raw.matches("(?s).*[\\r\\n;<>].*"))return null;
        for(Pattern pattern:FORMS){
            Matcher m=pattern.matcher(raw);
            if(m.matches()){
                String text=m.group(1).strip().replaceFirst("(?iu)\\s+(?:por favor|porfa|gracias)$","").strip();
                return valid(text)?new Query(text):null;
            }
        }
        return null;
    }
    static boolean requested(String input){
        String n=Router.normalize(Router.stripWake(input));
        return n.matches("^(?:(?:por favor|quiero que|puedes|podrias) )?(?:abre|abreme|abrir|inicia|entra|busca|buscame|buscar|encuentra)\\b.*\\b(?:you ?tube)\\b.*")
            &&n.matches(".*\\b(?:busca|buscame|buscar|encuentra)\\b.*");
    }
    static boolean valid(String text){
        if(text==null||text.length()>180||text.matches("(?s).*[\\p{Cntrl};<>].*")||!PrivacyRules.publicTopic(text))return false;
        String n=Router.normalize(text);
        return !n.matches(".*\\b(?:y luego|y despues|y abre|y elimina|y descarga|y compra|y envia|y reproduce|desactiva controles)\\b.*");
    }
}
