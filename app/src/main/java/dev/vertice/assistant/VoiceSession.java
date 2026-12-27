package dev.vertice.assistant;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;
import org.vosk.*;
import java.util.UUID;
import java.util.concurrent.*;

/** Explicit visible microphone session: wake grammar outside commands; no audio retention. */
public final class VoiceSession extends Service {
    static final String SINGLE="dev.vertice.SINGLE",HANDS_FREE="dev.vertice.HANDS_FREE",STOP="dev.vertice.STOP",TOKEN="dev.vertice.TOKEN";
    static final String CHANNEL="vertice_microphone";
    private static final int NOTIFICATION=4301,PENDING=4302;
    private static volatile VoiceSession active;
    private static volatile Listener listener;
    private static String pendingToken,pendingText;private static long expiry;
    interface Listener {void heard(String text);void status(String text,boolean active);}
    static void attach(Listener value){listener=value;}
    static void detach(Listener value){if(listener==value)listener=null;}
    static boolean running(){return active!=null&&!active.stopped;}
    static boolean handsFree(){return running()&&active.resident;}
    static void requestSpeech(){VoiceSession a=active;if(a!=null&&!a.stopped)a.manual=true;}
    static void followUp(){VoiceSession a=active;if(a!=null&&!a.stopped&&a.resident)a.follow=true;}
    static synchronized String consume(String token){
        if(token==null||!token.equals(pendingToken)||SystemClock.elapsedRealtime()>expiry)return null;
        String text=pendingText;clearPending();return text;
    }
    private static synchronized void clearPending(){pendingToken=null;pendingText=null;expiry=0;}
    private static synchronized String queue(String text){pendingToken=UUID.randomUUID().toString();pendingText=text;expiry=SystemClock.elapsedRealtime()+60000;return pendingToken;}
    private static synchronized boolean expire(String token){if(!token.equals(pendingToken))return false;clearPending();return true;}
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean stopped,resident,manual,follow;
    private volatile AudioRecord microphone;
    private NotificationManager notifications;private Speaker speaker;
    private final BroadcastReceiver batteryReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            if(!resident||stopped||!MemoryVault.get(c).alerts()||!notifications.areNotificationsEnabled())return;
            if(Intent.ACTION_BATTERY_LOW.equals(intent.getAction())){
                Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("VÉRTICE · Batería baja").setContentText("Conviene conectar el cargador.")
                    .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build();
                notifications.notify(4303,n);
            }else if(Intent.ACTION_BATTERY_OKAY.equals(intent.getAction()))notifications.cancel(4303);
        }
    };
    static void channel(Context c){
        NotificationChannel ch=new NotificationChannel(CHANNEL,"VÉRTICE · Micrófono",NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Sesión local activa; puedes detenerla desde la notificación.");
        ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }
    @Override public void onCreate(){super.onCreate();notifications=getSystemService(NotificationManager.class);speaker=Speaker.get(this);channel(this);
        IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_LOW);filter.addAction(Intent.ACTION_BATTERY_OKAY);
        registerReceiver(batteryReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null||STOP.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED||!notifications.areNotificationsEnabled()||notifications.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){stopSelf();return START_NOT_STICKY;}
        if(active==this&&!stopped){
            if(SINGLE.equals(i.getAction()))manual=true;else resident=true;
            return START_NOT_STICKY;
        }
        resident=HANDS_FREE.equals(i.getAction());manual=!resident;stopped=false;
        try{startForeground(NOTIFICATION,notification("Preparando voz local"),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);}
        catch(RuntimeException e){stopSelf();return START_NOT_STICKY;}
        active=this;worker.execute(this::listen);return START_NOT_STICKY;
    }
    private Notification notification(String message){
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,VoiceSession.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,ConsoleActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("VÉRTICE · Voz local")
                .setContentText(message).setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Detener",stop).build()).build();
    }
    private void status(String text){main.post(()->{if(stopped)return;notifications.notify(NOTIFICATION,notification(text));Listener l=listener;if(l!=null)l.status(text,true);});}
    private void deliver(String text){
        String command=Router.stripWake(text);
        if(command.isEmpty())return;
        if(Router.normalize(command).matches("(?:fin|descansa|termina|cancelar)"))return;
        if(Router.normalize(command).matches("(?:deja de escuchar|deten el microfono|desactiva manos libres)")){stopSelf();return;}
        main.post(()->{
            if(stopped)return;Listener l=listener;
            if(l!=null)l.heard(command);
            else background(command);
            if(!resident)stopSelf();
        });
    }
    private void background(String command){
        Plan plan=Router.plan(command);
        if(plan!=null&&plan.backgroundSafe()){
            String result=new ToolRunner(this).execute(plan,command,false);MemoryVault memory=MemoryVault.get(this);memory.record(command,result);
            speaker.speak(result,memory.spoken(),resident);return;
        }
        String token=queue(command);
        Intent open=new Intent(this,ConsoleActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(TOKEN,token);
        PendingIntent press=PendingIntent.getActivity(this,4302,open,PendingIntent.FLAG_CANCEL_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("VÉRTICE · Orden recibida")
                .setContentText("Toca para continuar con tu instrucción.").setContentIntent(press).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true).setTimeoutAfter(60000).build();
        notifications.notify(PENDING,n);main.postDelayed(()->{if(expire(token))notifications.cancel(PENDING);},60000);
        speaker.speak("Instrucción recibida. Toca la notificación para continuar.",MemoryVault.get(this).spoken(),false);
    }
    @SuppressLint("MissingPermission")
    private void listen(){
        AudioRecord record=null;
        Recognizer command=null;
        try(Model model=new Model(SpeechAssets.model(this).getAbsolutePath());Recognizer wake=new Recognizer(model,SpeechAssets.RATE,SpeechAssets.GRAMMAR)){
            if(stopped)return;
            int minimum=AudioRecord.getMinBufferSize(SpeechAssets.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if(minimum<=0)throw new IllegalStateException();
            record=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,SpeechAssets.RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(minimum,12800));
            microphone=record;if(stopped)return;
            if(record.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException();
            record.startRecording();if(record.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException();
            status(resident?"En espera de «VÉRTICE»":"Escuchando tu instrucción");
            short[] buffer=new short[1600];long deadline=0,partialAt=0;boolean wasMuted=false;
            while(!stopped){
                int n=record.read(buffer,0,buffer.length,AudioRecord.READ_BLOCKING);
                if(n<0){if(stopped)break;throw new IllegalStateException();}
                if(n==0){SystemClock.sleep(10);continue;}
                long now=SystemClock.elapsedRealtime();
                if(speaker.muted()){
                    if(!wasMuted){wake.reset();if(command!=null){command.close();command=null;}wasMuted=true;}
                    continue;
                }
                if(wasMuted){wasMuted=false;wake.reset();}
                if(command==null){
                    boolean start=manual||follow;manual=follow=false;
                    if(!start&&resident){
                        if(wake.acceptWaveForm(buffer,n))start=Router.wake(SpeechAssets.text(wake.getResult(),"text"));
                        else if(now-partialAt>=120){partialAt=now;start=Router.wake(SpeechAssets.text(wake.getPartialResult(),"partial"));}
                    }
                    if(start){wake.reset();command=new Recognizer(model,SpeechAssets.RATE);deadline=now+12000;command.acceptWaveForm(buffer,n);status("Escuchando tu instrucción");}
                    continue;
                }
                String words="";
                if(command.acceptWaveForm(buffer,n))words=Router.stripWake(SpeechAssets.text(command.getResult(),"text"));
                if(now>=deadline&&words.isEmpty())words=Router.stripWake(SpeechAssets.text(command.getFinalResult(),"text"));
                if(!words.isEmpty()||now>=deadline){
                    command.close();command=null;wake.reset();status(resident?"En espera de «VÉRTICE»":"Dictado finalizado");
                    if(!words.isEmpty())deliver(words);
                    else if(!resident)main.post(this::stopSelf);
                    if(!resident)break;
                }
            }
        }catch(Exception|LinkageError e){
            if(!stopped)main.post(()->{Listener l=listener;if(l!=null)l.status("No se pudo iniciar la voz local. Revisa el micrófono.",false);stopSelf();});
        }finally{if(command!=null)command.close();microphone=null;if(record!=null){try{record.stop();}catch(RuntimeException ignored){}record.release();}}
    }
    @Override public void onDestroy(){
        unregisterReceiver(batteryReceiver);stopped=true;resident=false;if(active==this)active=null;
        AudioRecord r=microphone;if(r!=null)try{r.stop();}catch(RuntimeException ignored){}
        worker.shutdownNow();stopForeground(STOP_FOREGROUND_REMOVE);
        Listener l=listener;if(l!=null)l.status("Micrófono apagado",false);
        super.onDestroy();
    }
}
