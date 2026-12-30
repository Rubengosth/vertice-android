package dev.vertice.assistant;

import android.app.Instrumentation;
import android.os.Bundle;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;
import android.graphics.*;

public final class VoiceProbe extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private String recognize(Model model,String name,String grammar)throws Exception{
        try(Recognizer recognizer=grammar==null?new Recognizer(model,16000):new Recognizer(model,16000,grammar);
            InputStream in=getContext().getAssets().open(name)){
            byte[] bytes=new byte[3200];int n;String text="";
            while((n=in.read(bytes))!=-1)if(recognizer.acceptWaveForm(bytes,n)){
                String piece=SpeechAssets.text(recognizer.getResult(),"text");
                if(!piece.isEmpty())text+=" "+piece;
            }
            text+=" "+SpeechAssets.text(recognizer.getFinalResult(),"text");return text.strip();
        }
    }
    @Override public void onStart(){
        Bundle b=new Bundle();
        try(Model model=new Model(SpeechAssets.model(getTargetContext()).getAbsolutePath())){
            String words=recognize(model,"speech.pcm",null);
            String wake=recognize(model,"wake.pcm",SpeechAssets.GRAMMAR);
            b.putString("words",words);b.putString("wake",wake);
            b.putBoolean("voice_pass",Router.normalize(words).contains("buenos dias"));
            b.putBoolean("wake_pass",Router.wake(wake));
            String silence=recognize(model,"silence.pcm",SpeechAssets.GRAMMAR);b.putBoolean("silence_pass",!Router.wake(silence));
        }catch(Exception|LinkageError e){b.putString("error",e.toString());b.putBoolean("voice_pass",false);b.putBoolean("wake_pass",false);}
        try{
            FolderWorkspace workspace=new FolderWorkspace(getTargetContext());
            String created=workspace.create("Prueba Vertice CI");
            b.putBoolean("folder_pass",created.contains("Carpeta creada")&&workspace.list().contains("Prueba Vertice CI")&&workspace.removePrivateEmpty("Prueba Vertice CI").contains("eliminada")&&!workspace.create("../escape").contains("Carpeta creada"));
            KnowledgeVault knowledge=KnowledgeVault.get(getTargetContext());
            boolean saved=knowledge.save("Prueba", "proyecto eclipse arquitectura");
            b.putBoolean("knowledge_pass",saved&&knowledge.search("eclipse").contains("proyecto eclipse")&&!knowledge.save("privado","mi contraseña"));
            for(KnowledgeVault.Entry e:knowledge.entries())if(e.title().equals("Prueba"))knowledge.delete(e.id());
            Bitmap image=Bitmap.createBitmap(900,250,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(image);canvas.drawColor(Color.WHITE);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setTextSize(72);canvas.drawText("VERTICE PRUEBA",32,130,paint);
            String ocr=DocumentStudy.readImage(image);image.recycle();
            b.putString("ocr_text",ocr);b.putBoolean("ocr_pass",Router.normalize(ocr).contains("vertice prueba"));
        }catch(Exception|LinkageError e){b.putString("local_tools_error",e.toString());}
        try{
            android.content.Intent request=AppDirectory.youtubeSearchIntent("Feid & música");
            android.net.Uri uri=request.getData();
            b.putBoolean("search_intent_pass",android.content.Intent.ACTION_VIEW.equals(request.getAction())&&"www.youtube.com".equals(uri.getHost())&&"/results".equals(uri.getPath())&&"Feid & música".equals(uri.getQueryParameter("search_query")));
        }catch(Exception e){b.putBoolean("search_intent_pass",false);}
        try{
            MemoryVault memory=MemoryVault.get(getTargetContext());
            memory.clearTurns();memory.remember(true);
            boolean stored=memory.learn(ConversationLearning.learn("Prefiero respuestas cortas"))&&memory.learn(ConversationLearning.learn("Me interesa la astronomía"));
            boolean recall=memory.learnedSummary().contains("astronomía")&&memory.relevantContext("astronomía").contains("Respuestas breves y directas");
            memory.record("Proyecto telescopio","Construcción de un telescopio básico.");
            for(int i=0;i<4;i++)memory.record("Consulta de prueba "+i,"Respuesta de prueba "+i);
            boolean context=memory.relevantContext("telescopio").contains("Proyecto telescopio");
            java.util.List<AppDirectory.Item> catalog=AppDirectory.scan(getTargetContext());
            java.util.List<AppDirectory.Item> target=AppDirectory.match("Atlas Prueba",catalog);
            boolean alias=target.size()==1&&memory.teachAlias("bitacora",target.get(0))&&memory.resolveAlias("bitacora",catalog)!=null&&memory.resolveAlias("bitacora",java.util.List.of())==null;
            boolean forgotten=memory.forgetLearned("alias:bitacora")&&memory.resolveAlias("bitacora",catalog)==null;
            memory.clearTurns();
            b.putBoolean("learning_pass",stored&&recall&&context&&alias&&forgotten&&memory.learned().isEmpty());
        }catch(Exception e){b.putString("learning_error",e.toString());b.putBoolean("learning_pass",false);}
        try{
            MemoryVault memory=MemoryVault.get(getTargetContext());
            Plan task=HybridPlanner.decide("Investiga astronomía y guarda un resumen en una nota","").plan();
            int count=memory.notes().size();
            boolean rejected=!HybridAgent.execute(getTargetContext(),task,false,t->new PublicResearch.Outcome("no debe salir",true),m->{}).success();
            boolean failed=!HybridAgent.execute(getTargetContext(),task,true,t->new PublicResearch.Outcome("sin conexión",false),m->{}).success()&&memory.notes().size()==count;
            HybridAgent.Result result=HybridAgent.execute(getTargetContext(),task,true,t->new PublicResearch.Outcome("Referencia de prueba · Fuente de prueba",true),m->{});
            boolean saved=result.success()&&memory.notes().size()==count+1&&memory.notes().get(0).text().contains("Fuente de prueba")&&memory.lastPublicTopic().equals("astronomía");
            if(saved)memory.deleteNote(memory.notes().get(0).id());
            memory.clearTurns();
            b.putBoolean("agent_pass",rejected&&failed&&saved&&memory.lastPublicTopic().isEmpty());
        }catch(Exception e){b.putString("agent_error",e.toString());b.putBoolean("agent_pass",false);}
        try{
            RoutineStore r=new RoutineStore(getTargetContext());
            RoutineStore.Draft d=RoutineStore.parse("crea rutina modo prueba: dime la batería y luego calcula 2+2");
            boolean saved=d!=null&&r.save(d)&&r.get("modo prueba")!=null;
            String actual=saved?new ToolRunner(getTargetContext()).execute(r.get("modo prueba").plan(),"modo prueba",false):"";
            boolean erased=r.remove("modo prueba")&&r.get("modo prueba")==null;
            android.media.AudioManager audio=getTargetContext().getSystemService(android.media.AudioManager.class);
            int previous=audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
            boolean volume;
            try{String result=new ToolRunner(getTargetContext()).execute(Router.plan("volumen 30"),"volumen 30",false);
                volume=result.contains("Volumen multimedia:")&&audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)==Math.round(audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)*.3f);
            }finally{audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,previous,0);}
            b.putBoolean("fusion_pass",saved&&actual.contains("Batería:")&&actual.contains("Resultado: 4")&&erased&&volume);
        }catch(Exception e){b.putString("fusion_error",e.toString());b.putBoolean("fusion_pass",false);}
        finish(android.app.Activity.RESULT_OK,b);
    }
}
