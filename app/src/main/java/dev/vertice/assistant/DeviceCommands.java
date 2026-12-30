package dev.vertice.assistant;
import java.util.*;
import java.util.regex.*;

/** Fast local tools inspired by OpenUltron's separation of instant commands and inference.
 * Independent Spanish grammar; actions are explicit typed Android operations. */
final class DeviceCommands {
    private static final Map<String,Integer> NUM=Map.ofEntries(Map.entry("cero",0),Map.entry("un",1),Map.entry("uno",1),Map.entry("una",1),Map.entry("dos",2),Map.entry("tres",3),Map.entry("cuatro",4),Map.entry("cinco",5),Map.entry("seis",6),Map.entry("siete",7),Map.entry("ocho",8),Map.entry("nueve",9),Map.entry("diez",10),Map.entry("quince",15),Map.entry("veinte",20),Map.entry("treinta",30),Map.entry("cuarenta",40),Map.entry("cincuenta",50),Map.entry("sesenta",60),Map.entry("setenta",70),Map.entry("ochenta",80),Map.entry("noventa",90),Map.entry("cien",100));
    static int number(String s){try{return NUM.getOrDefault(s,-1)>=0?NUM.get(s):Integer.parseInt(s);}catch(Exception e){return -1;}}
    static Plan.Step parse(String raw){
        String q=Router.normalize(raw);
        Matcher v=Pattern.compile("^(?:(?:ajusta|pon|sube|baja|cambia)(?: el)? )?volumen(?: multimedia)?(?: al?| en)? ([a-z]+|[0-9]{1,3})(?: por ciento)?$").matcher(q);
        if(v.matches()){int n=number(v.group(1));return n<0||n>100?null:new Plan.Step(Plan.Tool.VOLUME,""+n,0);}
        Matcher t=Pattern.compile("^(?:(?:pon|crea|activa|inicia|configura) (?:un )?)?(?:temporizador|timer) (?:de |por |en )?([a-z]+|[0-9]{1,5}) (segundos?|minutos?|horas?)$").matcher(q);
        if(t.matches()){long seconds=number(t.group(1))*(t.group(2).startsWith("hora")?3600L:t.group(2).startsWith("minuto")?60L:1L);return seconds<1||seconds>86400?null:new Plan.Step(Plan.Tool.TIMER,"",seconds);}
        Matcher a=Pattern.compile("(?iu)^(?:(?:pon|crea|activa|configura|programa) (?:una )?)?alarma (?:a las? |para las? |para )?([0-9]{1,2})(?::([0-9]{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)?\\s*$").matcher(Router.stripWake(raw));
        if(a.matches()){
            int h=Integer.parseInt(a.group(1)),m=a.group(2)==null?0:Integer.parseInt(a.group(2));
            if(a.group(3)!=null){if(h<1||h>12)return null;h=h%12+(a.group(3).toLowerCase(Locale.ROOT).startsWith("p")?12:0);}
            return h<0||h>23||m>59?null:new Plan.Step(Plan.Tool.ALARM,String.format(Locale.ROOT,"%02d:%02d",h,m),0);
        }
        return null;
    }
}
