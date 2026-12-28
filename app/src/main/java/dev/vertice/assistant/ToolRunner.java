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
    String execute(Plan plan,String user,boolean approved){
        if(plan.needsReview()&&!approved)return "La operación necesita revisión.";
        if(!(context instanceof Activity)&&(!plan.backgroundSafe()||(plan.steps.stream().anyMatch(s->s.tool()==Plan.Tool.CREATE_FOLDER)&&context.getSystemService(android.app.KeyguardManager.class).isDeviceLocked())))return "Abre VÉRTICE para realizar esta operación.";
        Map<Plan.Step,AppDirectory.Item> resolved=new HashMap<>();
        for(Plan.Step s:plan.steps)if(s.tool()==Plan.Tool.OPEN_APP){
            List<AppDirectory.Item> matches=AppDirectory.match(s.value(),AppDirectory.scan(context));
            if(matches.isEmpty())return "No encontré «"+s.value()+"» entre tus aplicaciones disponibles.";
            if(matches.size()!=1)return "Hay varias aplicaciones con ese nombre. Abre la que necesitas manualmente o indica su nombre exacto.";
            if(plan.modelProposed&&!AppDirectory.userNamed(user,matches.get(0).label()))return "No puedo abrir una aplicación que no nombraste.";
            resolved.put(s,matches.get(0));
        }
        List<String> result=new ArrayList<>();
        for(Plan.Step s:plan.steps){
            try{
                switch(s.tool()){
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
                        if(AppDirectory.launch((Activity)context,app)){result.add("Solicitud enviada a Android: abrir "+app.label()+".");}
                        else result.add("Android no permitió abrir "+app.label()+".");break;
                    case SEARCH_YOUTUBE:result.add(AppDirectory.searchYouTube((Activity)context,s.value()));break;
                }
            }catch(RuntimeException e){result.add("No pude completar el siguiente paso: "+s.tool().name()+".");break;}
        }
        return String.join("\n",result);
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
