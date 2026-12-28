package dev.vertice.assistant;

import android.app.KeyguardManager;
import android.content.Context;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Execute a bounded multi-tool plan, validate every result and never save a failed lookup. */
final class HybridAgent {
    record Result(String text,boolean success){}
    interface Progress {void step(String message);}
    interface Callback {void done(Result result);}
    interface Search {PublicResearch.Outcome fetch(String topic);}
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    static boolean busy(){return BUSY.get();}
    static boolean start(Context context,Plan plan,boolean approved,Progress progress,Callback callback){
        if(!BUSY.compareAndSet(false,true))return false;
        Context app=context.getApplicationContext();
        WORKER.execute(()->{
            Result result;
            try{result=execute(app,plan,approved,PublicResearch::obtain,progress);}
            catch(RuntimeException e){result=new Result("No pude completar la tarea.",false);}
            finally{BUSY.set(false);}
            callback.done(result);
        });
        return true;
    }
    static Result execute(Context context,Plan plan,boolean approved,Search search,Progress progress){
        if(!plan.online()||(plan.needsReview()&&!approved))return new Result("Necesito revisar esa tarea antes de ejecutarla.",false);
        KeyguardManager lock=context.getSystemService(KeyguardManager.class);
        ToolRunner local=new ToolRunner(context);
        MemoryVault memory=MemoryVault.get(context);
        List<String> output=new ArrayList<>();
        PublicResearch.Outcome reference=null;
        for(Plan.Step step:plan.steps){
            if(lock!=null&&lock.isDeviceLocked())return failed(output,"Pausé la tarea porque el dispositivo está bloqueado.");
            switch(step.tool()){
                case PUBLIC_RESEARCH:
                    progress.step("Consultando fuentes públicas sobre «"+step.value()+"»…");
                    reference=search.fetch(step.value());
                    if(!reference.success())return failed(output,reference.text());
                    output.add(reference.text());
                    if(lock!=null&&lock.isDeviceLocked())return new Result("La consulta terminó. Desbloquea el dispositivo para continuar.",false);
                    memory.lastPublicTopic(step.value());
                    break;
                case SAVE_RESEARCH_NOTE:
                    if(reference==null||!reference.success()||!approved)return failed(output,"No guardé la nota: falta una consulta válida o tu aprobación.");
                    progress.step("Guardando el resultado con sus fuentes…");
                    String body=reference.text();
                    long id=memory.addNote(body);
                    if(id<=0||memory.notes().stream().noneMatch(e->e.id()==id&&e.text().equals(body)))return failed(output,"No pude verificar que se guardó la nota.");
                    output.add("Guardé el resultado y sus fuentes en una nota.");break;
                case TIME:output.add("Hora local: "+ToolRunner.date(System.currentTimeMillis())+".");break;
                case BATTERY:int v=local.battery();if(v<0||v>100)return failed(output,"No pude consultar la batería.");output.add("Batería: "+v+" %.");break;
                case CALCULATE:String value=Arithmetic.compute(step.value());if(value==null)return failed(output,"No pude verificar el cálculo.");output.add("Resultado: "+value+".");break;
                default:return failed(output,"Ese paso no está disponible en una tarea híbrida.");
            }
        }
        return new Result(String.join("\n\n",output),true);
    }
    private static Result failed(List<String> output,String message){
        List<String> lines=new ArrayList<>(output);lines.add(message);return new Result(String.join("\n\n",lines),false);
    }
}
