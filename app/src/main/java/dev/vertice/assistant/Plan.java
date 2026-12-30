package dev.vertice.assistant;

import org.json.*;
import java.util.*;

/** The model may propose these typed operations. It is never an execution engine. */
final class Plan {
    enum Tool { TIME, BATTERY, CALCULATE, LIST_NOTES, LIST_REMINDERS, LIST_APPS, CREATE_FOLDER, LIST_FOLDERS, REMOVE_FOLDER, OPEN_APP, SEARCH_YOUTUBE, WRITE_NOTE, REMIND, PUBLIC_RESEARCH, SAVE_RESEARCH_NOTE, VOLUME, TIMER, ALARM }
    record Step(Tool tool, String value, long seconds) {
        Step { if (value == null) value = ""; }
        boolean external() { return tool == Tool.OPEN_APP || tool == Tool.SEARCH_YOUTUBE || tool == Tool.TIMER || tool == Tool.ALARM; }
        boolean mutation() { return tool == Tool.VOLUME || tool == Tool.SAVE_RESEARCH_NOTE || tool == Tool.WRITE_NOTE || tool == Tool.REMIND || tool == Tool.CREATE_FOLDER || tool == Tool.REMOVE_FOLDER; }
    }
    final List<Step> steps;
    final boolean modelProposed;
    Plan(List<Step> steps,boolean modelProposed){
        if(steps.isEmpty()||steps.size()>4)throw new IllegalArgumentException("Número de pasos inválido");
        int apps=0; boolean researching=false;
        for(int i=0;i<steps.size();i++){
            Step step=steps.get(i);
            if(!valid(step)||(modelProposed&&Set.of(Tool.SEARCH_YOUTUBE,Tool.VOLUME,Tool.TIMER,Tool.ALARM).contains(step.tool())))throw new IllegalArgumentException("Paso inválido");
            if(step.tool()==Tool.PUBLIC_RESEARCH){if(researching)throw new IllegalArgumentException("Solo una consulta pública por plan");researching=true;}
            if(step.tool()==Tool.SAVE_RESEARCH_NOTE&&(!researching||modelProposed||i!=steps.size()-1))throw new IllegalArgumentException("La nota requiere una búsqueda previa");
            if(step.external()&&(++apps>1||i!=steps.size()-1))throw new IllegalArgumentException("Abre una aplicación como último paso");
        }
        if(researching&&steps.stream().anyMatch(s->!Set.of(Tool.PUBLIC_RESEARCH,Tool.SAVE_RESEARCH_NOTE,Tool.TIME,Tool.BATTERY,Tool.CALCULATE).contains(s.tool())))throw new IllegalArgumentException("Combinación no disponible");
        this.steps=List.copyOf(steps);this.modelProposed=modelProposed;
    }
    boolean online(){return steps.stream().anyMatch(s->s.tool()==Tool.PUBLIC_RESEARCH);}
    boolean needsReview(){
        for(Step s:steps)if((s.mutation()&&((s.tool()!=Tool.CREATE_FOLDER&&s.tool()!=Tool.VOLUME)||modelProposed))||(modelProposed&&s.tool()==Tool.OPEN_APP))return true;
        return false;
    }
    boolean readOnly(){return steps.stream().allMatch(s->!s.external()&&!s.mutation());}
    boolean backgroundSafe(){return steps.stream().allMatch(s->s.tool()==Tool.TIME||s.tool()==Tool.BATTERY||s.tool()==Tool.CALCULATE||(!modelProposed&&(s.tool()==Tool.CREATE_FOLDER||s.tool()==Tool.VOLUME)));}
    static boolean valid(Step s){
        if(s.value().length()>400||s.value().matches("(?s).*[\\p{Cntrl}&&[^\\n\\t]].*"))return false;
        switch(s.tool()){
            case TIME:case BATTERY:case LIST_NOTES:case LIST_REMINDERS:case LIST_APPS:case LIST_FOLDERS:return s.value().isEmpty()&&s.seconds()==0;
            case CALCULATE:return !s.value().isBlank()&&s.seconds()==0&&Arithmetic.compute(s.value())!=null;
            case OPEN_APP:return !s.value().isBlank()&&s.seconds()==0&&s.value().length()<=80&&!s.value().matches("(?s).*[<>;\\n\\r].*");
            case SEARCH_YOUTUBE:return s.seconds()==0&&AppSearch.valid(s.value());
            case CREATE_FOLDER:case REMOVE_FOLDER:return FolderRules.valid(s.value())&&s.seconds()==0;
            case PUBLIC_RESEARCH:return s.seconds()==0&&HybridPlanner.safeTopic(s.value());
            case SAVE_RESEARCH_NOTE:return s.seconds()==0&&s.value().isEmpty();
            case VOLUME:return s.seconds()==0&&s.value().matches("[0-9]{1,3}")&&Integer.parseInt(s.value())<=100;
            case TIMER:return s.value().isEmpty()&&s.seconds()>=1&&s.seconds()<=86400;
            case ALARM:return s.seconds()==0&&s.value().matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]");
            case WRITE_NOTE:return !s.value().isBlank()&&s.seconds()==0;
            case REMIND:return !s.value().isBlank()&&s.seconds()>=1&&s.seconds()<=2592000;
            default:return false;
        }
    }
    /** Strict response shape; unknown keys, unsupported operations, coercions and extra output fail closed. */
    static Plan parseModel(String reply,Set<Tool> allowed){
        if(reply==null||reply.length()>2600)return null;
        try{
            JSONTokener tokener=new JSONTokener(reply.trim());
            Object raw=tokener.nextValue();
            if(!(raw instanceof JSONObject)||tokener.nextClean()!=0)return null;
            JSONObject obj=(JSONObject)raw;
            if(obj.length()!=1||!obj.has("steps"))return null;
            JSONArray arr=obj.getJSONArray("steps");
            if(arr.length()<1||arr.length()>4)return null;
            List<Step> steps=new ArrayList<>();
            for(int i=0;i<arr.length();i++){
                JSONObject x=arr.getJSONObject(i);
                if(x.length()!=3||!(x.get("tool") instanceof String)||!(x.get("value") instanceof String))return null;
                Object number=x.get("seconds");if(!(number instanceof Integer||number instanceof Long))return null;
                Tool t=Tool.valueOf(x.getString("tool"));
                if(!allowed.contains(t))return null;
                steps.add(new Step(t,x.getString("value"),((Number)number).longValue()));
            }
            return new Plan(steps,true);
        }catch(Exception e){return null;}
    }
    String description(){
        List<String> lines=new ArrayList<>();
        for(Step s:steps){
            switch(s.tool()){
                case TIME:lines.add("Consultar fecha y hora");break;
                case BATTERY:lines.add("Consultar batería");break;
                case CALCULATE:lines.add("Calcular: "+s.value());break;
                case LIST_NOTES:lines.add("Consultar notas");break;
                case LIST_REMINDERS:lines.add("Consultar recordatorios");break;
                case LIST_APPS:lines.add("Consultar aplicaciones disponibles");break;
                case CREATE_FOLDER:lines.add("Crear carpeta: "+s.value());break;
                case LIST_FOLDERS:lines.add("Consultar carpetas");break;
                case REMOVE_FOLDER:lines.add("Eliminar carpeta privada vacía: "+s.value());break;
                case OPEN_APP:lines.add("Abrir: "+s.value());break;
                case SEARCH_YOUTUBE:lines.add("Buscar en YouTube: "+s.value());break;
                case PUBLIC_RESEARCH:lines.add("Consultar fuentes públicas: "+s.value());break;
                case SAVE_RESEARCH_NOTE:lines.add("Guardar el resultado con sus fuentes en una nota");break;
                case VOLUME:lines.add("Ajustar volumen multimedia al "+s.value()+" %");break;
                case TIMER:lines.add("Preparar temporizador de "+s.seconds()+" segundos");break;
                case ALARM:lines.add("Preparar alarma a las "+s.value());break;
                case WRITE_NOTE:lines.add("Guardar nota: "+s.value());break;
                case REMIND:lines.add("Recordar en "+s.seconds()+" segundos: "+s.value());break;
            }
        }
        return String.join("\n",lines);
    }
}
