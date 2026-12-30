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
import java.util.*;
import java.util.concurrent.*;

/** Explicit visible microphone session: wake grammar outside commands; no audio retention. */
public final class VoiceSession extends Service {
    static final String SINGLE="dev.vertice.SINGLE",HANDS_FREE="dev.vertice.HANDS_FREE",STOP="dev.vertice.STOP",TOKEN="dev.vertice.TOKEN";
    static final String CHANNEL="vertice_microphone";
    private static final int NOTIFICATION=4301,PENDING=4302;
    private static volatile VoiceSession active;
    private static volatile Listener listener;
    private static String pendingToken,pendingText;private static long expiry;
    record BackgroundReply(String question,String answer){}
    private static final ArrayDeque<BackgroundReply> replies=new ArrayDeque<>();
    interface Listener {void heard(String text);void status(String text,boolean active);void backgroundReply(String question,String answer);}
    static synchronized List<BackgroundReply> takeReplies(){List<BackgroundReply> copy=new ArrayList<>(replies);replies.clear();return copy;}
    private static synchronized void rememberReply(String q,String answer){while(replies.size()>=5)replies.removeFirst();replies.addLast(new BackgroundReply(q,answer));}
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
    private final ExecutorService actions=Executors.newSingleThreadExecutor();
    private volatile boolean stopped,resident,manual,follow,responding;
    private volatile AudioRecord microphone;
    private int backgroundModelTicket;private boolean awaitingBackgroundModel;
    private NotificationManager notifications;private Speaker speaker;private PendingIntent directPress;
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
        if(i==null||STOP.equals(i.getAction())){if(i!=null)MemoryVault.get(this).voiceWanted(false);stopSelf();return START_NOT_STICKY;}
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
        if(Router.normalize(command).matches("(?:deja de escuchar|deten el microfono|desactiva manos libres)")){MemoryVault.get(this).voiceWanted(false);stopSelf();return;}
        main.post(()->{
            if(stopped)return;Listener l=listener;
            if(l!=null)l.heard(command);
            else background(command);
            if(!resident)stopSelf();
        });
    }
    private void background(String command){
        if(responding||PublicResearch.busy()||HybridAgent.busy()){speaker.speak("Estoy trabajando en la solicitud anterior.",MemoryVault.get(this).spoken(),false);return;}
        if(awaitingBackgroundModel){awaitingBackgroundModel=false;backgroundModelTicket++;}
        boolean unlocked=!getSystemService(KeyguardManager.class).isDeviceLocked();
        if(directPress!=null){directPress.cancel();directPress=null;notifications.cancel(PENDING);}
        if(unlocked){
            MemoryVault memory=MemoryVault.get(this);
            RoutineStore store=new RoutineStore(this);
            if(RoutineStore.parse(command)!=null||RoutineStore.requested(command)){requestForeground(command);return;}
            RoutineStore.Draft routine=store.get(command);
            if(routine!=null){
                if(!routine.plan().backgroundSafe()){requestForeground(command);return;}
                responding=true;actions.execute(()->{
                    String result=new ToolRunner(this).execute(routine.plan(),command,false);
                    main.post(()->answerBackground(command,result,true));
                });return;
            }
            String n=Router.normalize(command);
            if(n.matches("(?:mis rutinas|lista de rutinas|que rutinas tengo|vincular pc|estado de mi pc|estado de la pc|historial de la pc|historial de mi pc)")||n.matches("^(?:pregunta a mi pc|pregunta a la pc|consulta en mi pc) .+")){requestForeground(command);return;}
            CityBrief.Query city=CityBrief.parse(command);
            if(city!=null){
                responding=true;status("Consultando el clima…");actions.execute(()->{
                    CityBrief.Result result=CityBrief.fetch(city);
                    String answer=city.brief()?new ToolRunner(this).ground()+"\n"+result.text():result.text();
                    main.post(()->answerBackground(command,answer,result.ok()));
                });return;
            }
            HybridPlanner.Decision hybrid=HybridPlanner.decide(command,memory.lastPublicTopic());
            if(hybrid!=null){
                if(hybrid.plan()==null){answerBackground(command,hybrid.clarification(),false);return;}
                if(hybrid.plan().needsReview()){requestForeground(command);return;}
                responding=true;status("Consultando fuentes públicas…");
                speaker.speak("Consultando fuentes públicas.",memory.spoken(),false);
                if(!HybridAgent.start(this,hybrid.plan(),false,message->status(message),
                    result->main.post(()->answerBackground(command,result.text(),result.success()))))
                    answerBackground(command,"Ya estoy completando otra consulta.",false);
                return;
            }
        }
        Plan parsed;
        try{parsed=Router.plan(command);}catch(IllegalArgumentException e){parsed=null;}
        final Plan plan=parsed;
        if(plan!=null&&plan.backgroundSafe()&&(unlocked||plan.steps.stream().noneMatch(step->step.tool()==Plan.Tool.CREATE_FOLDER||step.tool()==Plan.Tool.VOLUME))){
            responding=true;status(plan.steps.stream().anyMatch(step->step.tool()==Plan.Tool.CREATE_FOLDER||step.tool()==Plan.Tool.VOLUME)?"Creando carpeta…":"Consultando…");
            actions.execute(()->{
                String result=new ToolRunner(this).execute(plan,command,false);
                main.post(()->answerBackground(command,result,true));
            });return;
        }
        // The session never reads another app's screen; speaking can continue independently while unlocked.
        if(unlocked){
            MemoryVault memory=MemoryVault.get(this);
            if(ConversationLearning.wakeOnly(command)){answerBackground(command,"Te escucho. ¿Qué necesitas?",false);return;}
            if(ConversationLearning.recall(command)){answerBackground(command,memory.learnedSummary(),false);return;}
            ConversationLearning.Fact fact=ConversationLearning.learn(command);
            if(fact!=null){
                answerBackground(command,memory.learn(fact)?"Entendido. Lo tendré en cuenta.":"No guardé esa preferencia. Revisa la memoria.",false);return;
            }
            if(ConversationLearning.aliasRequest(command)){requestForeground(command);return;}
            if(plan!=null&&plan.steps.stream().anyMatch(Plan.Step::external)){if(!directNotification(plan))requestForeground(command);return;}
            if(AppSearch.requested(command)||Router.explicitAppAction(command)){requestForeground(command);return;}
            String folder=ExtraCommands.createFolder(command);
            if(folder!=null&&!FolderRules.valid(folder)){answerBackground(command,"Indica un nombre de carpeta sin rutas.",false);return;}
            LocalMind mind=LocalMind.get(this);
            if(plan==null&&mind.ready()&&mind.busy()&&ExtraCommands.memory(command)==null){answerBackground(command,"El motor conversacional sigue ocupado; las órdenes directas funcionan.",false);return;}
            if(plan==null&&mind.ready()&&!mind.busy()&&ExtraCommands.memory(command)==null){
                awaitingBackgroundModel=true;final int ticket=++backgroundModelTicket;status("Razonando localmente…");
                main.postDelayed(()->{
                    if(stopped||!awaitingBackgroundModel||ticket!=backgroundModelTicket)return;
                    awaitingBackgroundModel=false;backgroundModelTicket++;
                    answerBackground(command,"El modelo local tardó demasiado. Puedes seguir con las órdenes directas.",false);
                },25000);
                Set<Plan.Tool> allowed=Set.of(Plan.Tool.TIME,Plan.Tool.BATTERY,Plan.Tool.CALCULATE);
                String prompt=ConversationBrain.prompt(command,new ToolRunner(this).ground(),MemoryVault.get(this).relevantContext(command),allowed,List.of());
                if(!mind.infer(prompt,(raw,ok)->main.post(()->{
                    if(stopped||!awaitingBackgroundModel||ticket!=backgroundModelTicket)return;
                    awaitingBackgroundModel=false;
                    if(!ok){answerBackground(command,raw,false);return;}
                    ConversationBrain.Decision d=ConversationBrain.parse(raw,allowed);
                    if(d==null){answerBackground(command,"No pude interpretar la respuesta. Intenta reformularla.",false);return;}
                    if(d.plan()!=null){
                        if(!d.plan().backgroundSafe()){responding=false;requestForeground(command);return;}
                        answerBackground(command,new ToolRunner(this).execute(d.plan(),command,false),true);
                    }else answerBackground(command,d.reply(),true);
                }))){awaitingBackgroundModel=false;backgroundModelTicket++;answerBackground(command,"El motor local está ocupado.",false);}
                return;
            }
        }
        requestForeground(command);
    }
    private void answerBackground(String command,String result,boolean remember){
        responding=false;if(stopped)return;
        status("En espera de «VÉRTICE»");
        MemoryVault memory=MemoryVault.get(this);
        if(remember)memory.record(command,result);
        // On the lock screen do not speak private content or perform new file actions.
        if(getSystemService(KeyguardManager.class).isDeviceLocked()&&Router.plan(command)==null)return;
        Listener l=listener;
        if(l!=null)l.backgroundReply(command,result);
        else{
            rememberReply(command,result);
            PendingIntent open=PendingIntent.getActivity(this,4304,new Intent(this,ConsoleActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("VÉRTICE · Respuesta lista")
                .setContentText("Abre VÉRTICE para ver la respuesta.").setContentIntent(open).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build();
            notifications.notify(4304,n);
        }
        speaker.speak(result,memory.spoken(),resident);
    }
    /** Android's notification opens an exact launcher activity directly, not through ConsoleActivity. */
    private boolean directNotification(Plan plan){
        if(plan.modelProposed||plan.steps.size()!=1||plan.steps.get(0).tool()!=Plan.Tool.OPEN_APP||getSystemService(KeyguardManager.class).isDeviceLocked())return false;
        String label=plan.steps.get(0).value();
        List<AppDirectory.Item> catalog=AppDirectory.scan(this),matches=AppDirectory.match(label,catalog);
        AppDirectory.Item item=matches.size()==1?matches.get(0):matches.isEmpty()?MemoryVault.get(this).resolveAlias(label,catalog):null;
        if(item==null)return false;
        clearPending();
        Intent target=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(item.component()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        PendingIntent tap=PendingIntent.getActivity(this,4310,target,PendingIntent.FLAG_CANCEL_CURRENT|PendingIntent.FLAG_ONE_SHOT|PendingIntent.FLAG_IMMUTABLE);
        directPress=tap;
        Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Abrir "+item.label()).setContentText("Toca para abrir directamente.").setContentIntent(tap)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setTimeoutAfter(60000).build();
        notifications.notify(PENDING,n);
        main.postDelayed(()->{if(directPress==tap){tap.cancel();directPress=null;notifications.cancel(PENDING);}},60000);
        speaker.speak("Toca para abrir "+item.label()+".",MemoryVault.get(this).spoken(),false);
        return true;
    }
    private void requestForeground(String command){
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
            short[] buffer=new short[1600];WakeBuffer preRoll=new WakeBuffer(24000);long deadline=0,partialAt=0;boolean wasMuted=false,needsPrefix=false;
            while(!stopped){
                int n=record.read(buffer,0,buffer.length,AudioRecord.READ_BLOCKING);
                if(n<0){if(stopped)break;throw new IllegalStateException();}
                if(n==0){SystemClock.sleep(10);continue;}
                long now=SystemClock.elapsedRealtime();
                if(responding||speaker.muted()){
                    if(!wasMuted){wake.reset();preRoll.clear();if(command!=null){command.close();command=null;}wasMuted=true;}
                    continue;
                }
                if(wasMuted){wasMuted=false;wake.reset();}
                if(command==null){
                    boolean start=manual||follow;manual=follow=false;
                    boolean armed=false,ended=false;
                    if(!start&&resident){
                        preRoll.add(buffer,n);
                        if(wake.acceptWaveForm(buffer,n)){start=Router.wake(SpeechAssets.text(wake.getResult(),"text"));ended=start;}
                        else if(now-partialAt>=120){partialAt=now;start=Router.wake(SpeechAssets.text(wake.getPartialResult(),"partial"));}
                        armed=start&&!ended;
                    }
                    if(start){
                        wake.reset();command=new Recognizer(model,SpeechAssets.RATE);deadline=now+12000;needsPrefix=armed;
                        if(armed){
                            short[] audio=preRoll.snapshot();
                            if(command.acceptWaveForm(audio,audio.length)){
                                String phrase=SpeechAssets.text(command.getResult(),"text"),after=Router.afterWake(phrase);
                                if(after!=null){
                                    needsPrefix=false;
                                    if(!after.isEmpty()){command.close();command=null;preRoll.clear();deliver(after);continue;}
                                }
                            }
                        }else command.acceptWaveForm(buffer,n);
                        preRoll.clear();status("Escuchando tu instrucción");
                    }
                    continue;
                }
                String words="";
                if(command.acceptWaveForm(buffer,n)){
                    String utterance=SpeechAssets.text(command.getResult(),"text");
                    if(needsPrefix){String after=Router.afterWake(utterance);if(after!=null){needsPrefix=false;words=after;}else if(!utterance.isBlank()){needsPrefix=false;status("Activado. Repite tu instrucción.");}}
                    else words=Router.stripWake(utterance);
                }
                if(now>=deadline&&words.isEmpty()){
                    String utterance=SpeechAssets.text(command.getFinalResult(),"text");
                    String after=needsPrefix?Router.afterWake(utterance):Router.stripWake(utterance);
                    words=after==null?"":after;
                }
                if(!words.isEmpty()||now>=deadline){
                    command.close();command=null;wake.reset();preRoll.clear();status(resident?"En espera de «VÉRTICE»":"Dictado finalizado");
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
        unregisterReceiver(batteryReceiver);if(directPress!=null){directPress.cancel();directPress=null;}stopped=true;resident=false;if(active==this)active=null;
        AudioRecord r=microphone;if(r!=null)try{r.stop();}catch(RuntimeException ignored){}
        worker.shutdownNow();actions.shutdownNow();stopForeground(STOP_FOREGROUND_REMOVE);
        Listener l=listener;if(l!=null)l.status("Micrófono apagado",false);
        super.onDestroy();
    }
}
