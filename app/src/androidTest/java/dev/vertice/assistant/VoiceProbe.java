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
        finish(android.app.Activity.RESULT_OK,b);
    }
}
