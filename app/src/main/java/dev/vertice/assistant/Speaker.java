package dev.vertice.assistant;
import android.content.Context;
import android.os.SystemClock;
import android.speech.tts.*;
import java.util.*;

final class Speaker {
    private static Speaker instance;static synchronized Speaker get(Context c){if(instance==null)instance=new Speaker(c.getApplicationContext());return instance;}
    private TextToSpeech engine;private volatile boolean ready;private volatile long muteUntil;private volatile String active;private volatile boolean follow;
    private Speaker(Context context){
        engine=new TextToSpeech(context,result->{
            if(result!=TextToSpeech.SUCCESS||engine==null)return;
            Set<Voice> voices=engine.getVoices();Voice chosen=null;
            if(voices!=null)for(Voice voice:voices)if("es".equals(voice.getLocale().getLanguage())&&!voice.isNetworkConnectionRequired()){
                if(chosen==null||"PE".equals(voice.getLocale().getCountry()))chosen=voice;
            }
            if(chosen==null)return;
            ready=engine.setVoice(chosen)==TextToSpeech.SUCCESS;engine.setSpeechRate(.94f);
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String id){}
                public void onDone(String id){finished(id);}
                public void onError(String id){finished(id);}
                @Override public void onStop(String id,boolean interrupted){finished(id);}
            });
        });
    }
    private void finished(String id){if(id!=null&&id.equals(active)){active=null;muteUntil=SystemClock.elapsedRealtime()+350;if(follow)VoiceSession.followUp();follow=false;}}
    boolean muted(){return SystemClock.elapsedRealtime()<muteUntil||(engine!=null&&engine.isSpeaking());}
    void speak(String text,boolean enabled,boolean continueVoice){
        if(!ready||!enabled||engine==null){if(continueVoice)VoiceSession.followUp();return;}
        text=text.replaceAll("https?://[^\\s]+","").replace("Fuente: Wikipedia en español","Fuente: Wikipedia");
        String id=UUID.randomUUID().toString();active=id;follow=continueVoice;
        muteUntil=SystemClock.elapsedRealtime()+Math.max(1500,Math.min(90000,text.length()*90L+1000));
        if(engine.speak(text,TextToSpeech.QUEUE_FLUSH,null,id)!=TextToSpeech.SUCCESS){muteUntil=0;if(continueVoice)VoiceSession.followUp();}
    }
    void stop(){active=null;follow=false;muteUntil=0;if(engine!=null)engine.stop();}
}
