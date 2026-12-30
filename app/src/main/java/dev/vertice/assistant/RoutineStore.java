package dev.vertice.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import java.util.regex.*;

/** Explicitly taught, reusable local plans; no gesture recording, arbitrary scripts or background surveillance. */
final class RoutineStore {
    record Draft(String name,String instruction,Plan plan){}
    private static final Pattern TEACH=Pattern.compile("(?iu)^(?:crea (?:una )?rutina(?: llamada)?|cuando(?: te)? diga)\\s+(.{3,45}?)\\s*[:,]\\s*(.{2,440})$");
    private final SharedPreferences prefs;
    RoutineStore(Context c){prefs=c.getSharedPreferences("vertice_routines",Context.MODE_PRIVATE);}
    static Draft parse(String input){
        Matcher m=TEACH.matcher(Router.stripWake(input));
        if(!m.matches())return null;
        String name=m.group(1).strip(),command=m.group(2).strip();
        if(!ConversationLearning.safePhrase(name,45)||!Router.normalize(name).matches(".* .*")||Router.plan(name)!=null||ConversationLearning.wakeOnly(name)||PrivacyRules.sensitive(command))return null;
        String normalized=command.replaceAll("(?iu)\\s*,\\s*"," y luego ").replaceAll("(?iu)\\s+y\\s+(?=(?:dime|muestra|consulta|calcula|abre|volumen|ajusta|pon|crea|inicia|alarma|temporizador)\\b)"," y luego ");
        Plan plan=Router.plan(normalized);
        if(!allowed(plan))return null;
        return new Draft(name,normalized,plan);
    }
    static boolean requested(String q){String n=Router.normalize(q);return n.startsWith("crea rutina ")||n.startsWith("crea una rutina ")||TEACH.matcher(Router.stripWake(q)).matches()&&!ConversationLearning.aliasRequest(q)||TEACH.matcher(Router.stripWake(q)).matches()&&ConversationLearning.alias(q)==null;}
    static boolean allowed(Plan plan){return plan!=null&&!plan.modelProposed&&!plan.online()&&plan.steps.stream().allMatch(s->Set.of(Plan.Tool.TIME,Plan.Tool.BATTERY,Plan.Tool.CALCULATE,Plan.Tool.VOLUME,Plan.Tool.OPEN_APP,Plan.Tool.ALARM,Plan.Tool.TIMER).contains(s.tool()));}
    synchronized boolean save(Draft d){
        if(d==null||!allowed(d.plan())||prefs.getAll().size()>=32&&!prefs.contains(Router.normalize(d.name())))return false;
        try{return prefs.edit().putString(Router.normalize(d.name()),new JSONObject().put("name",d.name()).put("instruction",d.instruction()).toString()).commit();}catch(Exception e){return false;}
    }
    synchronized Draft get(String input){
        String n=Router.normalize(input).replaceFirst("^ejecuta (?:la )?rutina ","");
        try{String data=prefs.getString(n,null);if(data==null)return null;JSONObject o=new JSONObject(data);String name=o.getString("name"),instruction=o.getString("instruction");Plan plan=Router.plan(instruction);return allowed(plan)?new Draft(name,instruction,plan):null;}catch(Exception e){return null;}
    }
    synchronized List<Draft> all(){List<Draft> out=new ArrayList<>();for(String key:prefs.getAll().keySet()){Draft d=get(key);if(d!=null)out.add(d);}out.sort(Comparator.comparing(Draft::name));return out;}
    synchronized boolean remove(String name){return prefs.edit().remove(Router.normalize(name)).commit();}
}
