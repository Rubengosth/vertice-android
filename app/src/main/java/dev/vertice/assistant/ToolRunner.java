package dev.vertice.assistant;
import android.app.Activity;
import android.content.Context;
import android.os.BatteryManager;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class ToolRunner {
    private final Context context;private final MemoryVault memory;
    ToolRunner(Context c){context=c;memory=MemoryVault.get(c);}
    static String date(long ms){return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm",new Locale("es","PE")));}
    int battery(){
        BatteryManager b=context.getSystemService(BatteryManager.class);
        return b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }
    /** Validates all app targets before any changes. Execution remains bounded to registered operations. */
    record Result(String text,boolean launchRequested,String app){}
    String execute(Plan plan,String user,boolean approved){return executeDetailed(plan,user,approved).text();}
    private static Result message(String text){return new Result(text,false,"");}
    Result executeDetailed(Plan plan,String user,boolean approved){
        if(plan.online())return message("Esta tarea necesita el agente híbrido.");
        if(plan.needsReview()&&!approved)return message("La operación necesita revisión.");
        if(!(context instanceof Activity)&&(!plan.backgroundSafe()||(plan.steps.stream().anyMatch(s->(s.tool()==Plan.Tool.CREATE_FOLDER||s.tool()==Plan.Tool.VOLUME))&&context.getSystemService(android.app.KeyguardManager.class).isDeviceLocked())))return message("Abre VÉRTICE para realizar esta operación.");
        Map<Plan.Step,AppDirectory.Item> resolved=new HashMap<>();
        for(Plan.Step s:plan.steps)if(s.tool()==Plan.Tool.OPEN_APP){
            List<AppDirectory.Item> matches=AppDirectory.match(s.value(),AppDirectory.scan(context));
            if(matches.isEmpty())return message("No encontré «"+s.value()+"». ¿Qué aplicación querías abrir?");
            if(matches.size()!=1)return message("Hay varias aplicaciones con ese nombre. ¿Cuál necesitas?");
            if(plan.modelProposed&&!AppDirectory.userNamed(user,matches.get(0).label()))return message("No puedo abrir una aplicación que no nombraste.");
            resolved.put(s,matches.get(0));
        }
        List<String> result=new ArrayList<>();boolean requested=false;String appName="";
        for(Plan.Step s:plan.steps){
            try{
                switch(s.tool()){
                    case VOLUME:
                        android.media.AudioManager audio=context.getSystemService(android.media.AudioManager.class);
                        if(audio==null||audio.isVolumeFixed())return message("El volumen multimedia no puede ajustarse en este dispositivo.");
                        int max=audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC),target=Math.round(max*Integer.parseInt(s.value())/100f);
                        if(max<=0)return message("No pude consultar el volumen multimedia.");
                        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,target,0);
                        int actual=audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
                        result.add("Volumen multimedia: "+Math.round(actual*100f/max)+" %."+(actual!=target?" Android limitó el ajuste.":""));if(actual!=target)return message(String.join("\n",result));break;
                    case TIMER:case ALARM:
                        android.content.Intent clock;
                        if(s.tool()==Plan.Tool.TIMER)clock=new android.content.Intent(android.provider.AlarmClock.ACTION_SET_TIMER).putExtra(android.provider.AlarmClock.EXTRA_LENGTH,(int)s.seconds());
                        else clock=new android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM).putExtra(android.provider.AlarmClock.EXTRA_HOUR,Integer.parseInt(s.value().substring(0,2))).putExtra(android.provider.AlarmClock.EXTRA_MINUTES,Integer.parseInt(s.value().substring(3)));
                        clock.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI,false);
                        try{((Activity)context).startActivity(clock);requested=true;appName="Reloj";result.add(s.tool()==Plan.Tool.TIMER?"Temporizador preparado. Confirma en Reloj.":"Alarma preparada para "+s.value()+". Confirma en Reloj.");}
                        catch(RuntimeException e){result.add("No encontré una aplicación de reloj compatible.");}
                        break;
                    case TIME:result.add("Ahora son las "+date(System.currentTimeMillis())+".");break;
                    case BATTERY:int v=battery();result.add(v>=0&&v<=100?"Batería: "+v+" %.":"No puedo consultar la batería.");break;
                    case CALCULATE:String number=Arithmetic.compute(s.value());result.add(number==null?"No pude calcularlo.":"Resultado: "+number+".");break;
                    case LIST_APPS:List<String> apps=AppDirectory.scan(context).stream().map(AppDirectory.Item::label).distinct().collect(java.util.stream.Collectors.toList());result.add(apps.isEmpty()?"No encontré aplicaciones disponibles.":apps.size()+" aplicaciones disponibles:\n"+String.join(" · ",apps.subList(0,Math.min(40,apps.size())))+(apps.size()>40?" …":""));break;
                    case CREATE_FOLDER:result.add(new FolderWorkspace(context).create(s.value()));break;
                    case LIST_FOLDERS:result.add(new FolderWorkspace(context).list());break;
                    case REMOVE_FOLDER:result.add(new FolderWorkspace(context).removePrivateEmpty(s.value()));break;
                    case LIST_NOTES:result.add(summary(memory.notes(),false));break;
                    case LIST_REMINDERS:result.add(summary(memory.pending(),true));break;
                    case WRITE_NOTE:memory.addNote(s.value());result.add("Nota guardada: "+s.value()+".");break;
                    case REMIND:long due=System.currentTimeMillis()+s.seconds()*1000;
                        long id=memory.addReminder(s.value(),due);ReminderReceiver.schedule(context,id,due);
                        result.add("Recordatorio guardado para "+date(due)+": "+s.value()+".");
                        if(!context.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled())result.add("Activa las notificaciones para recibir avisos.");break;
                    case OPEN_APP:AppDirectory.Item app=resolved.get(s);
                        if(AppDirectory.launch((Activity)context,app)){
                            requested=true;appName=app.label();
                            result.add(memory.preference("estilo").equals("Respuestas breves y directas")?"Abriendo "+app.label()+".":"Enseguida. Abriendo "+app.label()+".");
                        }else result.add("No pude abrir "+app.label()+".");break;
                    case SEARCH_YOUTUBE:AppDirectory.SearchResult search=AppDirectory.searchYouTube((Activity)context,s.value());result.add(search.text());requested=search.requested();if(requested)appName="YouTube";break;
                }
            }catch(RuntimeException e){result.add("No pude completar el siguiente paso: "+s.tool().name()+".");break;}
        }
        return new Result(String.join("\n",result),requested,appName);
    }
    private static String summary(List<MemoryVault.Entry> rows,boolean reminders){
        if(rows.isEmpty())return reminders?"No tienes recordatorios pendientes.":"No hay notas guardadas.";
        List<String> lines=new ArrayList<>();lines.add(rows.size()+(reminders?" recordatorio(s) pendiente(s):":" nota(s):"));
        for(int i=0;i<Math.min(5,rows.size());i++){MemoryVault.Entry e=rows.get(i);lines.add("• "+(reminders?date(e.due())+" · ":"")+e.text());}
        return String.join("\n",lines);
    }
    String ground(){
        int v=battery();return "Hora local: "+date(System.currentTimeMillis())+". Batería: "+(v>=0&&v<=100?v+" %":"desconocida")+". Notas: "+memory.notes().size()+". Recordatorios pendientes: "+memory.pending().size()+".";
    }
}
