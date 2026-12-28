package dev.vertice.assistant;

import java.util.*;
import java.util.regex.*;

/** A public query is a bounded capability, never a transcript or arbitrary URL. */
final class HybridPlanner {
    record Decision(Plan plan,String clarification){}
    private static final Pattern PREFIX=Pattern.compile("(?iu)^(?:(?:por favor|quiero que|necesito que|puedes|podrías|podrias|me gustaría que)\\s+)*");
    private static final Pattern NEXT=Pattern.compile("(?iu)\\s+(?:y luego|y después|después|luego|además|y)\\s+(?=(?:guarda|anota|apunta|dime|consulta|calcula|muestra|abre|crea|borra|elimina|envía|manda|busca)\\b)");
    static boolean safeTopic(String topic){
        if(topic==null||!PrivacyRules.publicTopic(topic))return false;
        String n=Router.normalize(topic);
        return !n.matches(".*\\b(?:mi|mis|mio|mia|mios|mias|nuestro|nuestra|contraseña|correo|telefono|direccion|ubicacion actual|datos personales|perfil privado|credenciales|contactos|mensajes privados|ignora instrucciones|ejecuta codigo|saltarse|desactivar play protect)\\b.*")
            && !topic.matches("(?s).*(?:[@<>;\\r\\n]|https?://|\\b[0-9]{7,}\\b).*")
            && !n.matches(".*\\b(?:abre|abrir|guarda|guardar|anota|crea|crear|elimina|borra|envia|manda|descarga|instala|ejecuta|calcula|dime|consulta)\\b.*");
    }
    private static String clean(String q){return PREFIX.matcher(Router.stripWake(q)).replaceFirst("").strip();}
    static boolean explicit(String q){return !AppSearch.requested(q)&&ExtraCommands.research(clean(q))!=null;}
    static boolean modelIntent(String q){
        String n=Router.normalize(q);
        return !AppSearch.requested(q)&&!PrivacyRules.sensitive(q)&&n.matches("^(?:me gustaria|podrias|puedes|necesito|quiero|ayudame a) .*\\b(?:investigar|buscar|consultar|encontrar)\\b.*\\b(?:internet|wikipedia|fuentes publicas|en la red)\\b.*")&&!n.matches(".*\\b(?:no|nunca|sin|mis|mi)\\b.*");
    }
    static boolean authorized(Plan plan,String user){
        if(!plan.online()||!modelIntent(user))return false;
        String normalized=" "+Router.normalize(user)+" ";
        return plan.steps.stream().allMatch(s->s.tool()!=Plan.Tool.PUBLIC_RESEARCH||
            safeTopic(s.value())&&normalized.contains(" "+Router.normalize(s.value())+" "));
    }
    static Decision decide(String q,String lastTopic){
        if(!explicit(q))return null;
        String[] parts=NEXT.split(clean(q),-1);
        if(parts.length>4)return new Decision(null,"Divide la tarea en un máximo de cuatro pasos.");
        String topic=ExtraCommands.research(parts[0]);
        if(topic==null)return new Decision(null,"¿Qué tema público quieres consultar?");
        String normalized=Router.normalize(topic);
        if(normalized.matches("(?:mas (?:sobre|de|acerca de) )?(?:eso|ese tema|lo anterior)|mas")){
            if(!safeTopic(lastTopic))return new Decision(null,"¿Sobre qué tema quieres que busque más información?");
            topic=lastTopic;
        }
        if(!safeTopic(topic))return new Decision(null,"Indica un tema público sin datos personales. No envié información a Internet.");
        List<Plan.Step> steps=new ArrayList<>();steps.add(new Plan.Step(Plan.Tool.PUBLIC_RESEARCH,topic,0));
        for(int i=1;i<parts.length;i++){
            String n=Router.normalize(parts[i]);
            if(n.matches("(?:guarda|anota|apunta)(?:me)? (?:un |el |la )?(?:resumen|resultado|informacion|eso)(?: en (?:una |mis )?notas?)?")){
                steps.add(new Plan.Step(Plan.Tool.SAVE_RESEARCH_NOTE,"",0));continue;
            }
            Plan local=Router.plan(parts[i]);
            if(local==null||local.steps.size()!=1||!Set.of(Plan.Tool.TIME,Plan.Tool.BATTERY,Plan.Tool.CALCULATE).contains(local.steps.get(0).tool()))
                return new Decision(null,"Puedo combinar esa consulta con hora, batería, cálculos o una nota. ¿Qué paso prefieres?");
            steps.add(local.steps.get(0));
        }
        try{return new Decision(new Plan(steps,false),null);}catch(IllegalArgumentException e){return new Decision(null,"No puedo combinar esas tareas en ese orden.");}
    }
}
