package dev.vertice.assistant;

import java.util.regex.*;

final class ExtraCommands {
    private static final Pattern CREATE=Pattern.compile("(?iu)^(?:(?:por favor|quiero que|puedes|podr[ií]as)\\s+)?(?:crea(?:me)?|crear|genera|haz)\\s+(?:una\\s+)?carpeta\\s+(?:(?:con\\s+(?:el\\s+)?nombre(?:\\s+de)?|llamada|de\\s+nombre|que\\s+se\\s+llame)\\s+)?(.+)$");
    private static final Pattern REMOVE=Pattern.compile("(?iu)^(?:elimina|borra|quita)\\s+(?:la\\s+)?carpeta\\s+(?:(?:llamada|de\\s+nombre|con\\s+nombre)\\s+)?(.+)$");
    private static final Pattern RESEARCH=Pattern.compile("(?iu)^(?:por favor\\s+)?(?:busca(?:me)?(?:\\s+informaci[oó]n)?(?:\\s+en\\s+(?:internet|la\\s+red))?|investiga|consulta\\s+en\\s+internet|dame\\s+informaci[oó]n|quiero\\s+informaci[oó]n|encuentra\\s+informaci[oó]n|h[aá]blame)\\s+(?:(?:sobre|acerca\\s+de|de)\\s+)?(.+)$");
    private static final Pattern MEMORY=Pattern.compile("(?iu)^(?:busca(?:me)?\\s+en\\s+(?:mi\\s+)?memoria|consulta\\s+mis\\s+archivos|qu[eé]\\s+sabes\\s+de\\s+mis\\s+archivos)\\s+(?:(?:sobre|de)\\s+)?(.+)$");
    static String createFolder(String q){return match(CREATE,q);}
    static String removeFolder(String q){return match(REMOVE,q);}
    static String research(String q){
        if(memory(q)!=null)return null;
        String found=match(RESEARCH,q);return found==null||found.length()>180?null:found;
    }
    static String memory(String q){return match(MEMORY,q);}
    static boolean listFolders(String q){return Router.normalize(q).matches("(?:(?:lista|muestrame|dime)(?: mis| las)? carpetas|que carpetas tengo|mis carpetas|carpetas disponibles|lista de carpetas)");}
    private static String match(Pattern p,String q){
        Matcher m=p.matcher(Router.stripWake(q));if(!m.matches())return null;
        String name=m.group(1).strip();
        if(name.matches("(?s).*[\\r\\n].*"))return null;
        if(name.startsWith("\"")&&name.endsWith("\"")&&name.length()>2)name=name.substring(1,name.length()-1).strip();
        return name.isBlank()?null:name;
    }
}
