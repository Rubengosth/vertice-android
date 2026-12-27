package dev.vertice.assistant;
import android.app.Instrumentation;
import android.os.Bundle;
import java.util.concurrent.*;
public final class ResearchProbe extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle b=new Bundle();CountDownLatch completed=new CountDownLatch(1);
        try{
            boolean started=PublicResearch.start("Cusco",(answer,ok)->{b.putBoolean("research_live",ok&&answer.contains("https://es.wikipedia.org/?curid="));b.putString("research_answer",answer);completed.countDown();});
            if(!started||!completed.await(35,TimeUnit.SECONDS))b.putBoolean("research_live",false);
        }catch(Exception e){b.putBoolean("research_live",false);b.putString("research_error",e.toString());}
        finish(android.app.Activity.RESULT_OK,b);
    }
}
