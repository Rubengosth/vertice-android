package dev.vertice.assistant;

import android.app.Instrumentation;
import android.os.Bundle;
import java.util.*;
import java.util.concurrent.*;
/** A real local model smoke probe; network needed only for the verified model download. */
public final class ModelProbe extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle b=new Bundle();LocalMind mind=LocalMind.get(getTargetContext());
        try{
            if(!mind.ready()){
                CountDownLatch download=new CountDownLatch(1);
                boolean started=mind.download(LocalMind.Model.BASIC,(message,ok)->{b.putString("model_download_message",message);b.putBoolean("model_download_pass",ok);download.countDown();});
                if(!started||!download.await(165,TimeUnit.SECONDS)){mind.cancel();b.putBoolean("model_download_pass",false);finish(android.app.Activity.RESULT_OK,b);return;}
            }else b.putBoolean("model_download_pass",true);
            if(!mind.ready()){b.putBoolean("model_inference_pass",false);finish(android.app.Activity.RESULT_OK,b);return;}
            CountDownLatch inference=new CountDownLatch(1);
            Set<Plan.Tool> allowed=Set.of(Plan.Tool.TIME);
            String prompt=ConversationBrain.prompt("¿Qué hora es?", "Hora local: 15:30.", "",allowed,List.of());
            if(!mind.infer(prompt,(answer,ok)->{
                ConversationBrain.Decision d=ok?ConversationBrain.parse(answer,allowed):null;
                b.putString("model_response",answer);
                b.putBoolean("model_inference_pass",d!=null&&(d.plan()!=null||d.reply()!=null&&d.reply().contains("15:30")));
                inference.countDown();
            })||!inference.await(80,TimeUnit.SECONDS))b.putBoolean("model_inference_pass",false);
        }catch(Exception|LinkageError e){b.putBoolean("model_inference_pass",false);b.putString("model_error",e.toString());}
        finish(android.app.Activity.RESULT_OK,b);
    }
}
