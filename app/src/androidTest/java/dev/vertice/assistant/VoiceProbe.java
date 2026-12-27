package dev.vertice.assistant;

import android.app.Instrumentation;
import android.os.Bundle;
import org.vosk.Model;
import org.vosk.Recognizer;
import java.io.*;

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
        finish(android.app.Activity.RESULT_OK,b);
    }
}
