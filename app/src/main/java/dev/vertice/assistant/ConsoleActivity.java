package dev.vertice.assistant;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

public final class ConsoleActivity extends Activity {
    private static final int BG=0xff0a111d,CARD=0xff132333,LINE=0xff264353,WHITE=0xffedf7f6,MUTED=0xff9bb6c3,ACCENT=0xff7ceacf,WARM=0xffffce91;
    private static final int REQUEST_MIC=71,REQUEST_ALERTS=72,IMPORT=73,WORKSPACE=74,STUDY=75;
    private RoutineStore routines;private MemoryVault memory;private LocalMind mind;private ToolRunner tools;private Speaker speaker;private FolderWorkspace workspace;private KnowledgeVault knowledge;
    private LinearLayout transcript;private ScrollView chat;private EditText input;
    private TextView modelStatus,voiceStatus,batteryStatus,statusLine;private Button mic,hands,send;
    private Halo halo;private boolean visible,waiting,fromVoice,lowWarned,offeredModel,autoAttempted,firstResume=true;private String operation="";private String pendingVoiceMode;
    private boolean awaitingModel;private int modelTicket,launchTicket;
    private boolean leftForLaunch;private Button launchHint;private String pendingAppName;private long pendingAppUntil;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService localActions=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final VoiceSession.Listener listener=new VoiceSession.Listener(){
        public void heard(String text){if(visible&&!isFinishing()){fromVoice=true;submit(text);}}
        public void status(String text,boolean active){if(voiceStatus!=null){voiceStatus.setText(text);refreshVoice();}}
        public void backgroundReply(String q,String a){if(visible&&!isFinishing()){bubble(q,true);bubble(a,false);}}
    };
    private final Runnable pulse=new Runnable(){public void run(){if(!visible)return;refresh();main.postDelayed(this,3000);}};
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int edge,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(edge!=0)d.setStroke(dp(1),edge);return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));return t;}
    private Button button(String s,boolean primary){
        Button b=new Button(this);b.setText(s);b.setTextColor(primary?BG:WHITE);b.setAllCaps(false);b.setTextSize(13);b.setMinHeight(dp(44));b.setMinimumHeight(dp(44));b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackground(shape(primary?ACCENT:CARD,primary?0:LINE,13));return b;
    }
    private void add(LinearLayout parent,View child,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(child,p);
    }
    private void fill(LinearLayout row,View child,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);p.leftMargin=dp(margin);row.addView(child,p);
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);routines=new RoutineStore(this);memory=MemoryVault.get(this);mind=LocalMind.get(this);tools=new ToolRunner(this);speaker=Speaker.get(this);workspace=new FolderWorkspace(this);knowledge=KnowledgeVault.get(this);
        ReminderReceiver.channel(this);VoiceSession.channel(this);
        LinearLayout root=column();root.setPadding(dp(17),dp(12),dp(17),dp(12));root.setBackgroundColor(BG);setContentView(root);
        LinearLayout header=row();
        LinearLayout logo=column();logo.addView(text("VÉRTICE",24,WHITE,true));logo.addView(text("Asistente personal",12,MUTED,false));
        header.addView(logo,new LinearLayout.LayoutParams(0,-2,1));
        Button menu=button("Ajustes",false);menu.setOnClickListener(v->settings());header.addView(menu,new LinearLayout.LayoutParams(dp(88),dp(44)));root.addView(header);
        LinearLayout status=row();modelStatus=text("Motor local",11,ACCENT,true);status.addView(modelStatus,new LinearLayout.LayoutParams(0,-2,1));
        batteryStatus=text("",11,MUTED,false);status.addView(batteryStatus);add(root,status,9);
        // Distinct visual identity, no copied fictional UI: a triangular signal halo.
        LinearLayout control=row();control.setPadding(dp(12),dp(7),dp(12),dp(7));control.setBackground(shape(CARD,LINE,16));
        halo=new Halo(this);control.addView(halo,new LinearLayout.LayoutParams(dp(78),dp(78)));
        LinearLayout info=column();LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(0,-2,1);ip.leftMargin=dp(12);control.addView(info,ip);
        statusLine=text("LISTO",16,WHITE,true);info.addView(statusLine);
        voiceStatus=text("Micrófono apagado",12,MUTED,false);add(info,voiceStatus,3);
        add(root,control,10);
        LinearLayout voice=row();mic=button("Hablar",true);hands=button("Manos libres",false);
        fill(voice,mic,0);fill(voice,hands,8);add(root,voice,8);
        mic.setOnClickListener(v->{if(VoiceSession.running()&&!VoiceSession.handsFree()){stopService(new Intent(this,VoiceSession.class));return;}startVoice(VoiceSession.SINGLE);});
        hands.setOnClickListener(v->{if(VoiceSession.handsFree()){memory.voiceWanted(false);stopService(new Intent(this,VoiceSession.class));}else{memory.voiceWanted(true);startVoice(VoiceSession.HANDS_FREE);}});
        LinearLayout shortcut=row();Button overview=button("Archivos",false),vault=button("Memoria",false),mindButton=button("Inteligencia",false);
        fill(shortcut,overview,0);fill(shortcut,vault,6);fill(shortcut,mindButton,6);add(root,shortcut,7);
        overview.setOnClickListener(v->workspaceMenu());
        vault.setOnClickListener(v->memoryMenu());mindButton.setOnClickListener(v->modelMenu());
        chat=new ScrollView(this);chat.setFillViewport(false);chat.setClipToPadding(false);chat.setPadding(0,dp(8),0,dp(8));
        transcript=column();chat.addView(transcript);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,0,1);cp.topMargin=dp(8);root.addView(chat,cp);
        List<MemoryVault.Turn> saved=memory.history();
        if(saved.isEmpty())bubble("Sistema listo. Tras autorizar el micrófono y las notificaciones, di «Oye, Vértice». Puedes crear carpetas, consultar información pública y compartir archivos con tu memoria local.",false);
        else for(MemoryVault.Turn turn:saved){bubble(turn.user(),true);bubble(turn.reply(),false);}
        LinearLayout compose=row();input=new EditText(this);input.setTextColor(WHITE);input.setHintTextColor(MUTED);input.setTextSize(15);input.setHint("¿Qué necesitas?");input.setMinHeight(dp(48));input.setMaxLines(3);
        input.setPadding(dp(13),dp(10),dp(13),dp(10));input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);input.setBackground(shape(CARD,LINE,13));
        compose.addView(input,new LinearLayout.LayoutParams(0,-2,1));send=button("Enviar",true);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(78),dp(48));sp.leftMargin=dp(7);compose.addView(send,sp);add(root,compose,6);
        send.setOnClickListener(v->{String q=input.getText().toString().strip();if(!q.isEmpty()){input.setText("");input.clearFocus();getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);fromVoice=false;submit(q);}});
        for(MemoryVault.Entry e:memory.pending())ReminderReceiver.schedule(this,e.id(),e.due());
        refresh();receive(getIntent());
    }
    private void bubble(String message,boolean user){
        TextView view=text(message,15,WHITE,false);view.setTextIsSelectable(true);if(!user)android.text.util.Linkify.addLinks(view,android.text.util.Linkify.WEB_URLS);view.setPadding(dp(13),dp(10),dp(13),dp(10));
        view.setBackground(shape(user?0xff25474a:CARD,user?0xff365f5d:LINE,14));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);if(user)p.leftMargin=dp(28);else p.rightMargin=dp(12);transcript.addView(view,p);
        while(transcript.getChildCount()>50)transcript.removeViewAt(0);
        chat.post(()->chat.fullScroll(View.FOCUS_DOWN));
    }
    private void reply(String user,String result,boolean remember){
        if(isFinishing()||isDestroyed())return;
        waiting=false;operation="";send.setEnabled(true);bubble(result,false);
        if(remember)memory.record(user,result);
        boolean follow=fromVoice;fromVoice=false;
        speaker.speak(result,memory.spoken(),follow);refresh();
    }
    private void announce(String text){reply("",text,false);}
    private void submit(String raw){
        String q=Router.stripWake(raw);
        if(q.isBlank()){if(fromVoice&&ConversationLearning.wakeOnly(raw))reply("","Te escucho.",false);return;}
        if(q.length()>600){announce("Divide la instrucción en partes de hasta 600 caracteres.");return;}
        if(waiting){bubble("Estoy completando una operación breve. Intenta de nuevo en unos segundos.",false);fromVoice=false;return;}
        if(awaitingModel){awaitingModel=false;modelTicket++;bubble("Consulta anterior descartada. Atiendo la nueva instrucción.",false);}
        if(launchHint!=null){transcript.removeView(launchHint);launchHint=null;}launchTicket++;
        bubble(q,true);String normalized=Router.normalize(q);
        if(fromVoice&&ConversationLearning.wakeOnly(raw)){reply(q,"Te escucho. ¿Qué necesitas?",false);return;}
        RoutineStore.Draft taught=RoutineStore.parse(q);
        if(taught!=null){
            fromVoice=false;
            new AlertDialog.Builder(this).setTitle("Enseñar rutina: "+taught.name()).setMessage(taught.plan().description()).setNegativeButton("Cancelar",(d,w)->reply(q,"No guardé la rutina.",false))
                .setPositiveButton("Guardar",(d,w)->reply(q,routines.save(taught)?"Rutina aprendida. Di «"+taught.name()+"» para utilizarla.":"No pude guardar la rutina.",false)).show();return;
        }
        if(RoutineStore.requested(q)){reply(q,"Puedes enseñar una rutina con acciones locales. Ejemplo: crea rutina modo estudio: volumen 30 y luego dime la batería.",false);return;}
        RoutineStore.Draft known=routines.get(q);
        if(known!=null){reviewOrRun(q,known.plan());return;}
        if(normalized.matches("(?:mis rutinas|lista de rutinas|que rutinas tengo)")){routineMenu();fromVoice=false;return;}
        if(normalized.matches("(?:vincular pc|vincula mi pc|conectar pc)")){pcMenu();fromVoice=false;return;}
        if(normalized.matches("(?:estado de mi pc|estado de la pc|historial de la pc|historial de mi pc)")||normalized.matches("^(?:pregunta a mi pc|pregunta a la pc|consulta en mi pc) .+")){
            pcRequest(q);return;
        }
        CityBrief.Query city=CityBrief.parse(q);
        if(city!=null){cityRequest(q,city);return;}
        if(ConversationLearning.recall(q)){reply(q,memory.learnedSummary(),false);return;}
        ConversationLearning.Fact fact=ConversationLearning.learn(q);
        if(fact!=null){
            if(!memory.remember()){reply(q,"Entendido. La memoria está desactivada, así que no guardaré esa preferencia.",false);return;}
            boolean saved=memory.learn(fact);
            reply(q,saved?(fact.key().equals("estilo")||fact.key().equals("tono")?"Entendido. Tendré en cuenta cómo prefieres que te responda.":"Lo tendré en cuenta en próximas conversaciones."):"No pude guardar esa preferencia. Revisa Memoria.",false);return;
        }
        if(ConversationLearning.aliasRequest(q)){
            ConversationLearning.Alias alias=ConversationLearning.alias(q);
            if(alias==null){reply(q,"Dime el nombre alternativo y la aplicación a la que te refieres.",false);return;}
            teachAlias(q,alias);return;
        }
        if(pendingAppName!=null&&SystemClock.elapsedRealtime()<pendingAppUntil){
            String correction=ConversationLearning.correction(q);
            List<AppDirectory.Item> matched=correction==null?List.of():AppDirectory.match(correction,AppDirectory.scan(this));
            if(matched.size()==1){
                pendingAppName=null;
                reviewOrRun(q,new Plan(List.of(new Plan.Step(Plan.Tool.OPEN_APP,matched.get(0).label(),0)),false));return;
            }
            // Never treat an unrelated next instruction as a correction.
            pendingAppName=null;
        }else pendingAppName=null;
        if(normalized.matches("(?:hola|buenos dias|buenas tardes|buenas noches)")){reply(q,"¿En qué puedo ayudarte?",true);return;}
        if(normalized.matches("(?:estado|estado del sistema|diagnostico|resumen)")){reply(q,tools.ground()+" Motor: "+mind.state()+".",true);return;}
        if(normalized.matches("(?:que puedes hacer|ayuda|capacidades)")){reply(q,"Puedo conversar sin conexión, abrir aplicaciones por nombre, verificar cálculos, consultar fecha y batería, gestionar notas y recordatorios, consultar Wikipedia y combinar pasos. Por ejemplo: investiga la fotosíntesis y guarda un resumen en una nota. Puedo listar aplicaciones, recordar la última que abrí y resolver nombres parecidos con tu elección. Activa el modelo local para conversación natural.",true);return;}
        if(ConversationBrain.repeat(q)){
            String last=memory.lastReply();reply(q,last.isBlank()?"Todavía no tengo una respuesta anterior guardada.":last,true);return;
        }
        if(ConversationBrain.lastAppQuestion(q)){
            String app=memory.lastApp();reply(q,app.isBlank()?"No tengo una aplicación anterior registrada.":"La última aplicación que solicité abrir fue "+app+".",true);return;
        }
        if(ConversationBrain.reopen(q)){
            String app=memory.lastApp();
            if(app.isBlank()){reply(q,"¿Qué aplicación quieres abrir?",true);return;}
            Plan again=new Plan(List.of(new Plan.Step(Plan.Tool.OPEN_APP,app,0)),false);
            new AlertDialog.Builder(this).setTitle("¿Volver a abrir "+app+"?").setNegativeButton("Cancelar",(d,w)->reply(q,"Operación cancelada.",false)).setPositiveButton("Abrir",(d,w)->reviewOrRun(q,again)).show();return;
        }
        String memoryQuery=ExtraCommands.memory(q);
        if(memoryQuery!=null){reply(q,knowledge.search(memoryQuery),false);return;}
        String folder=ExtraCommands.createFolder(q);
        if(folder!=null&&!FolderRules.valid(folder)){reply(q,"Usa un nombre de carpeta simple, sin rutas ni caracteres especiales.",false);return;}
        HybridPlanner.Decision hybrid=HybridPlanner.decide(q,memory.lastPublicTopic());
        if(hybrid!=null){
            if(hybrid.plan()==null)reply(q,hybrid.clarification(),false);
            else reviewOrRun(q,hybrid.plan());
            return;
        }
        Plan plan;
        try{plan=Router.plan(q);}catch(IllegalArgumentException e){plan=null;}
        if(plan!=null){reviewOrRun(q,plan);return;}
        if(AppSearch.requested(q)){reply(q,"No pude interpretar una búsqueda pública válida en YouTube. Indica únicamente el tema que deseas buscar.",false);return;}
        if(Router.explicitAppAction(q)){reply(q,"No pude identificar una acción disponible. Indica el nombre de una aplicación; por ejemplo «abre Calendario» o «busca fotosíntesis en YouTube».",false);return;}
        if(mind.busy()){reply(q,"El motor conversacional aún está ocupado. Las órdenes directas de aplicaciones, carpetas y batería siguen disponibles.",false);return;}
        if(!mind.ready()){
            fromVoice=false;reply(q,"El modo básico no interpretó esa petición. Con el motor conversacional local puedo razonar sobre instrucciones más naturales.",true);
            if(!offeredModel){offeredModel=true;offerModel();}
            return;
        }
        Set<Plan.Tool> allowed=ConversationBrain.tools(q,List.of());
        String prompt=ConversationBrain.prompt(q,tools.ground(),memory.relevantContext(q)+knowledge.context(q),allowed,List.of());
        awaitingModel=true;final int ticket=++modelTicket;final boolean spokenRequest=fromVoice;
        refresh();
        main.postDelayed(()->{
            if(isDestroyed()||isFinishing()||ticket!=modelTicket||!awaitingModel)return;
            awaitingModel=false;modelTicket++;fromVoice=spokenRequest;
            reply(q,"Estoy tardando más de lo esperado. ¿Probamos con otra pregunta?",false);
        },25000);
        if(!mind.infer(prompt,(answer,ok)->runOnUiThread(()->{
            if(isDestroyed()||isFinishing()||ticket!=modelTicket||!awaitingModel)return;
            awaitingModel=false;fromVoice=spokenRequest;
            if(!ok){reply(q,answer,false);return;}
            ConversationBrain.Decision decision=ConversationBrain.parse(answer,allowed);
            if(decision==null){reply(q,"No logré entenderlo bien. ¿Puedes explicármelo de otra forma?",false);return;}
            if(decision.plan()==null){reply(q,decision.reply(),true);return;}
            if(!visible){reply(q,"El plan está preparado. Vuelve a solicitarlo con VÉRTICE abierto para revisarlo.",false);return;}
            if(decision.plan().online()&&!HybridPlanner.authorized(decision.plan(),q)){reply(q,"¿Qué tema público quieres consultar?",false);return;}
            reviewOrRun(q,decision.plan());
        }))){awaitingModel=false;modelTicket++;reply(q,"El motor está ocupado.",false);}
    }
    private void cityRequest(String q,CityBrief.Query city){
        waiting=true;operation="CONSULTANDO";send.setEnabled(false);refresh();bubble("Consultando el clima de "+city.city()+"…",false);
        localActions.execute(()->{CityBrief.Result r=CityBrief.fetch(city);String answer=r.text();
            if(city.brief())answer="Hoy: "+ToolRunner.date(System.currentTimeMillis())+". "+tools.ground()+"\n"+answer;
            final String ready=answer;runOnUiThread(()->reply(q,ready,r.ok()));});
    }
    private void routineMenu(){
        List<RoutineStore.Draft> list=routines.all();
        if(list.isEmpty()){announce("Todavía no hay rutinas. Di «crea rutina modo estudio: volumen 30 y luego dime la batería».");return;}
        new AlertDialog.Builder(this).setTitle("Rutinas enseñadas").setItems(list.stream().map(RoutineStore.Draft::name).toArray(String[]::new),(d,w)->{
            RoutineStore.Draft item=list.get(w);new AlertDialog.Builder(this).setTitle(item.name()).setMessage(item.plan().description()).setNegativeButton("Cerrar",null)
                .setNeutralButton("Eliminar",(x,y)->announce(routines.remove(item.name())?"Rutina eliminada.":"No pude eliminarla."))
                .setPositiveButton("Ejecutar",(x,y)->reviewOrRun(item.name(),item.plan())).show();
        }).setNegativeButton("Cerrar",null).show();
    }
    private void pcMenu(){
        if(waiting)return;
        PcLink linked=PcLink.active();
        if(linked!=null){new AlertDialog.Builder(this).setTitle("PC vinculada").setMessage("Red privada · "+linked.ip+"\nSolo comparte consultas enviadas explícitamente. El historial de la PC es de esta sesión.").setPositiveButton("Cerrar",null)
            .setNegativeButton("Desvincular",(d,w)->{PcLink.disconnect();announce("PC desvinculada. Continúo localmente.");}).show();return;}
        EditText code=new EditText(this);code.setSingleLine(true);code.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        code.setHint("Código VERTICE8 de tu PC");
        new AlertDialog.Builder(this).setTitle("Vincular PC").setMessage("Abre VINCULAR_PC.bat en tu computadora y copia aquí su código privado. No se envía tu historial del teléfono.")
            .setView(code).setNegativeButton("Cancelar",null).setPositiveButton("Vincular",(d,w)->{
                String raw=code.getText().toString();code.setText("");waiting=true;operation="VINCULANDO";send.setEnabled(false);refresh();
                localActions.execute(()->{String answer;try{PcLink candidate=PcLink.parse(raw);JSONObject status=candidate.request("/link/status",new JSONObject().put("hello",true));if(!status.optBoolean("ok"))throw new java.io.IOException();
                    PcLink.connect(candidate);answer="PC vinculada: "+status.optString("model","motor local")+". Puedes decir «pregunta a mi PC: explícame la fotosíntesis».";}
                    catch(Exception e){answer="No pude verificar la PC. Comprueba el código, que ambos estén en la misma red y que la consola siga abierta.";}
                    final String result=answer;runOnUiThread(()->reply("",result,false));});
            }).show();
    }
    private void pcRequest(String q){
        PcLink link=PcLink.active();if(link==null){reply(q,"La PC no está vinculada. Puedes vincularla desde Ajustes o seguir usando la IA del teléfono.",false);return;}
        String n=Router.normalize(q),path=n.startsWith("estado")?"/link/status":n.startsWith("historial")?"/link/history":"/link/chat";
        String question=q.replaceFirst("(?iu)^(?:pregunta a mi pc|pregunta a la pc|consulta en mi pc)\\s*:?\\s*","");
        if(path.equals("/link/chat")&&(PrivacyRules.sensitive(question)||question.isBlank())){reply(q,"No envié datos sensibles a la PC.",false);return;}
        waiting=true;operation="PC";send.setEnabled(false);refresh();bubble("Consultando tu PC…",false);
        localActions.execute(()->{String answer;boolean ok=false;
            try{JSONObject body=path.equals("/link/chat")?new JSONObject().put("message",question):new JSONObject().put("hello",true);
                JSONObject r=link.request(path,body);ok=r.optBoolean("ok");
                if(path.equals("/link/status"))answer="PC conectada. Modelo: "+r.optString("model")+".";
                else if(path.equals("/link/history")){org.json.JSONArray turns=r.optJSONArray("turns");StringBuilder summary=new StringBuilder();if(turns!=null)for(int i=Math.max(0,turns.length()-6);i<turns.length();i++){JSONObject turn=turns.optJSONObject(i);if(turn!=null)summary.append(turn.optString("role").equals("user")?"Tú: ":"VÉRTICE: ").append(ConversationLearning.bound(turn.optString("content"),400)).append("\n");}answer=summary.length()==0?"No hay conversaciones en la PC.":summary.toString();}
                else answer=r.optString("reply","La PC no devolvió una respuesta.");
            }catch(Exception ex){answer="No pude conectar con tu PC. VÉRTICE sigue operativo localmente.";}
            final String result=answer;final boolean success=ok;runOnUiThread(()->reply(q,result,success&&path.equals("/link/chat")));});
    }
    private void hybridRun(String q,Plan plan,boolean approved){
        waiting=true;operation="CONSULTANDO";send.setEnabled(false);refresh();
        final boolean spoken=fromVoice;
        if(!HybridAgent.start(this,plan,approved,message->runOnUiThread(()->{
            if(isDestroyed()||isFinishing())return;
            bubble(message,false);
            if(spoken&&message.startsWith("Consultando"))speaker.speak("Consultando fuentes públicas.",memory.spoken(),false);
        }),result->runOnUiThread(()->reply(q,result.text(),result.success()))))
            reply(q,"Ya estoy completando otra consulta.",false);
    }
    private void workspaceMenu(){
        String[] options={"Ver carpetas","Elegir carpeta de trabajo","Usar espacio privado","Aprender de un archivo o foto"};
        new AlertDialog.Builder(this).setTitle(workspace.location()).setItems(options,(d,w)->{
            if(w==0)submit("mis carpetas");
            else if(w==1){
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                try{startActivityForResult(pick,WORKSPACE);}catch(RuntimeException e){announce("No pude abrir el selector de carpetas.");}
            }else if(w==2){workspace.disconnect();announce("Se usará el espacio privado de VÉRTICE. No se borró ningún archivo.");}
            else pickStudy();
        }).setNegativeButton("Cerrar",null).show();
    }
    private void pickStudy(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/*","image/*","application/pdf"});
        try{startActivityForResult(pick,STUDY);}catch(RuntimeException e){announce("No pude abrir el selector de archivos.");}
    }
    private void study(android.net.Uri uri){
        waiting=true;operation="ANALIZANDO";send.setEnabled(false);bubble("Analizando localmente el archivo seleccionado…",false);refresh();
        DocumentStudy.importSelected(this,uri,(material,error)->runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            waiting=false;operation="";send.setEnabled(true);refresh();
            if(error!=null){announce(error);return;}
            new AlertDialog.Builder(this).setTitle("Vista previa · "+material.title()).setMessage(material.body())
                .setNegativeButton("Descartar",(d,w)->announce("Archivo descartado. No se guardó el contenido."))
                .setPositiveButton("Guardar en memoria",(d,w)->announce(knowledge.save(material.title(),material.body())?"Material guardado localmente. Puedes preguntar por su contenido.":"No se guardó el contenido por seguridad.")).show();
        }));
    }
    private void knowledgeMenu(){
        List<KnowledgeVault.Entry> records=knowledge.entries();
        if(records.isEmpty()){new AlertDialog.Builder(this).setTitle("Material aprendido").setMessage("No tienes documentos o fotos guardados.").setPositiveButton("Compartir archivo",(d,w)->pickStudy()).setNegativeButton("Cerrar",null).show();return;}
        String[] labels=records.stream().map(KnowledgeVault.Entry::title).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Material aprendido").setItems(labels,(d,w)->{
            KnowledgeVault.Entry e=records.get(w);
            new AlertDialog.Builder(this).setTitle(e.title()).setMessage(e.body()).setPositiveButton("Cerrar",null)
                .setNegativeButton("Olvidar",(x,y)->{knowledge.delete(e.id());announce("Material eliminado de la memoria local.");}).show();
        }).setNegativeButton("Cerrar",null).show();
    }
    private void offerModel(){
        new AlertDialog.Builder(this).setTitle("Activar inteligencia conversacional")
            .setMessage("Descarga única de 547 MB. Podrás conversar sin Internet ni claves, además de las herramientas básicas. Puedes cancelar y seguir usando VÉRTICE.")
            .setNegativeButton("Ahora no",null)
            .setPositiveButton("Activar",(d,w)->{if(mind.download(LocalMind.Model.BASIC,this::modelResult))announce("Descargando el motor local. Puedes seguir usando las herramientas básicas cuando termine.");}).show();
    }
    private void teachAlias(String q,ConversationLearning.Alias alias){
        if(!memory.remember()){reply(q,"Necesitas activar la memoria de conversación para guardar ese nombre.",false);return;}
        List<AppDirectory.Item> catalog=AppDirectory.scan(this);
        List<AppDirectory.Item> target=AppDirectory.match(alias.app(),catalog);
        if(target.size()!=1){reply(q,"¿Cuál es el nombre exacto de la aplicación? No guardaré una asociación incorrecta.",false);return;}
        if(!AppDirectory.match(alias.name(),catalog).isEmpty()){reply(q,"Ese nombre ya corresponde a una aplicación instalada. Elige otro para evitar confusiones.",false);return;}
        boolean saved=memory.teachAlias(alias.name(),target.get(0));
        reply(q,saved?"Entendido. Cuando digas «abre "+alias.name()+"», abriré "+target.get(0).label()+".":"No pude guardar ese nombre.",false);
    }
    private void reviewOrRun(String q,Plan plan){
        for(Plan.Step step:plan.steps){
            if(step.tool()!=Plan.Tool.OPEN_APP)continue;
            List<AppDirectory.Item> catalog=AppDirectory.scan(this),exact=AppDirectory.match(step.value(),catalog);
            if(exact.size()>1){reply(q,"Hay varias aplicaciones con ese nombre. Indica un nombre único o abre la que deseas manualmente.",true);return;}
            if(exact.isEmpty()){
                AppDirectory.Item learned=memory.resolveAlias(step.value(),catalog);
                if(learned!=null){
                    List<Plan.Step> resolved=new ArrayList<>();
                    for(Plan.Step current:plan.steps)resolved.add(current==step?new Plan.Step(Plan.Tool.OPEN_APP,learned.label(),0):current);
                    reviewOrRun(q,new Plan(resolved,plan.modelProposed));return;
                }
                // A possible typo is never an automatic launch. Select an exact installed label.
                List<AppDirectory.Item> choices=new ArrayList<>();
                for(AppDirectory.Item item:AppDirectory.suggestions(step.value(),catalog))
                    if(AppDirectory.match(item.label(),catalog).size()==1)choices.add(item);
                if(choices.isEmpty()){
                    if(plan.steps.size()==1){pendingAppName=step.value();pendingAppUntil=SystemClock.elapsedRealtime()+45000;reply(q,"No entendí qué aplicación querías abrir. ¿Cuál era?",false);}
                    else reply(q,"No pude identificar una de las aplicaciones.",false);
                    return;
                }
                String[] labels=choices.stream().map(AppDirectory.Item::label).toArray(String[]::new);
                fromVoice=false;
                new AlertDialog.Builder(this).setTitle("¿Qué aplicación quieres abrir?").setItems(labels,(d,w)->{
                    List<Plan.Step> corrected=new ArrayList<>();
                    for(Plan.Step current:plan.steps)corrected.add(current==step?new Plan.Step(Plan.Tool.OPEN_APP,labels[w],0):current);
                    // Selecting the exact name is an explicit action approval. Other changes still require review.
                    reviewOrRun(q,new Plan(corrected,false));
                }).setNegativeButton("Cancelar",(d,w)->reply(q,"Operación cancelada.",false)).show();return;
            }
        }
        if(plan.needsReview()){
            fromVoice=false;
            new AlertDialog.Builder(this).setTitle("Revisar tareas").setMessage(plan.description())
                .setNegativeButton("Cancelar",(d,w)->reply(q,"Operación cancelada.",false))
                .setPositiveButton("Ejecutar",(d,w)->run(q,plan,true)).show();
        }else run(q,plan,false);
    }
    private void run(String q,Plan plan,boolean approved){
        if(plan.online()){hybridRun(q,plan,approved);return;}
        boolean folders=plan.steps.stream().anyMatch(s->s.tool()==Plan.Tool.CREATE_FOLDER||s.tool()==Plan.Tool.LIST_FOLDERS||s.tool()==Plan.Tool.REMOVE_FOLDER);
        if(folders&&plan.steps.stream().noneMatch(Plan.Step::external)){
            waiting=true;operation="GESTIONANDO";send.setEnabled(false);refresh();
            localActions.execute(()->{String result=tools.execute(plan,q,approved);runOnUiThread(()->reply(q,result,true));});return;
        }
        Plan.Step external=plan.steps.stream().filter(Plan.Step::external).findFirst().orElse(null);
        if(external!=null){
            if(!visible){reply(q,"Abre VÉRTICE para completar esa acción.",false);return;}
            leftForLaunch=false;
        }
        ToolRunner.Result outcome=tools.executeDetailed(plan,q,approved);
        String result=outcome.text();
        if(external!=null){
            // Stop the open mic follow-up after external actions. A fresh wake word is required.
            fromVoice=false;
            if(outcome.launchRequested()){
                memory.lastApp(outcome.app());
                int attempt=++launchTicket;
                main.postDelayed(()->{
                    if(isDestroyed()||!visible||leftForLaunch||attempt!=launchTicket)return;
                    bubble("Parece que no se abrió. ¿Quieres que lo intente otra vez?",false);
                    Button retry=button("Reintentar apertura",true);launchHint=retry;
                    transcript.addView(retry);retry.setOnClickListener(v->{transcript.removeView(retry);launchHint=null;launchTicket++;run(q,new Plan(List.of(external),false),false);});
                    chat.post(()->chat.fullScroll(View.FOCUS_DOWN));
                },2200);
            }
        }
        reply(q,result,true);
        if(plan.steps.stream().anyMatch(s->s.tool()==Plan.Tool.REMIND)&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},REQUEST_ALERTS);
    }
    private void startVoice(String mode){
        if(waiting)return;
        speaker.stop();pendingVoiceMode=mode;
        if(VoiceSession.running()&&VoiceSession.handsFree()&&mode.equals(VoiceSession.SINGLE)){VoiceSession.requestSpeech();return;}
        List<String> missing=new ArrayList<>();
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.RECORD_AUDIO);
        if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!missing.isEmpty()){requestPermissions(missing.toArray(new String[0]),REQUEST_MIC);return;}
        beginVoice(mode);
    }
    private void beginVoice(String mode){
        NotificationManager n=getSystemService(NotificationManager.class);
        if(!n.areNotificationsEnabled()||n.getNotificationChannel(VoiceSession.CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){announce("Activa las notificaciones de VÉRTICE para usar el micrófono visible.");return;}
        try{startForegroundService(new Intent(this,VoiceSession.class).setAction(mode));voiceStatus.setText("Preparando voz…");}
        catch(RuntimeException e){announce("No se pudo iniciar el micrófono. Intenta con VÉRTICE abierto.");}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==REQUEST_MIC){
            boolean ok=grants.length>0;for(int g:grants)ok&=g==PackageManager.PERMISSION_GRANTED;
            if(ok&&pendingVoiceMode!=null){if(visible)beginVoice(pendingVoiceMode);else autoAttempted=false;}else{memory.voiceWanted(false);announce("Permisos no concedidos. Puedes usar el teclado.");}
        }else if(code==REQUEST_ALERTS){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)for(MemoryVault.Entry e:memory.pending())ReminderReceiver.schedule(this,e.id(),e.due());}
    }
    private void modelMenu(){
        if(mind.downloading()){new AlertDialog.Builder(this).setTitle("Descargando modelo").setMessage(mind.state()).setNegativeButton("Cerrar",null).setPositiveButton("Cancelar descarga",(d,w)->mind.cancel()).show();return;}
        if(mind.busy()){announce("El motor está ocupado.");return;}
        String[] options=mind.ready()?new String[]{"Descargar ligero (547 MB)","Descargar avanzado (1.6 GB)","Importar modelo verificado","Eliminar modelo"}:new String[]{"Descargar ligero (547 MB)","Descargar avanzado (1.6 GB)","Importar modelo verificado"};
        new AlertDialog.Builder(this).setTitle("Inteligencia local").setItems(options,(d,i)->{
            if(i==2){Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(pick,IMPORT);}
            else if(i==3)new AlertDialog.Builder(this).setTitle("Eliminar el modelo").setMessage("No borra tus notas ni memoria.").setNegativeButton("Cancelar",null).setPositiveButton("Eliminar",(x,y)->mind.remove(this::modelResult)).show();
            else{
                LocalMind.Model model=i==0?LocalMind.Model.BASIC:LocalMind.Model.ADVANCED;
                new AlertDialog.Builder(this).setTitle("Activar "+model.label).setMessage("Descarga única desde el servidor de modelos, con verificación SHA-256. No se envían tus conversaciones. Después puedes usarlo sin Internet.")
                    .setNegativeButton("Cancelar",null).setPositiveButton("Descargar",(x,y)->{if(mind.download(model,this::modelResult))announce("Descargando el modelo local. Consulta el progreso en Inteligencia.");}).show();
            }
        }).setNegativeButton("Cerrar",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(request==IMPORT)mind.importFile(data.getData(),this::modelResult);
        else if(request==WORKSPACE){try{workspace.select(data.getData(),data.getFlags());announce("Carpeta de trabajo autorizada. Las próximas creaciones se realizarán allí.");}catch(RuntimeException e){announce("No se concedió acceso de escritura a la carpeta seleccionada.");}}
        else if(request==STUDY)study(data.getData());
    }
    private void modelResult(String s,boolean ok){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())announce(s);});}
    private void learnedMenu(){
        List<MemoryVault.Learned> items=memory.learned();
        if(items.isEmpty()){new AlertDialog.Builder(this).setTitle("Lo que recuerdo").setMessage(memory.learnedSummary()).setPositiveButton("Cerrar",null).show();return;}
        String[] labels=items.stream().map(MemoryVault.Learned::label).toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle("Lo que recuerdo").setItems(labels,(d,i)->new AlertDialog.Builder(this)
            .setTitle("Olvidar este aprendizaje").setMessage(labels[i]).setNegativeButton("Conservar",null)
            .setPositiveButton("Olvidar",(x,y)->announce(memory.forgetLearned(items.get(i).key())?"Lo he olvidado.":"No pude eliminarlo.")).show())
            .setNegativeButton("Cerrar",null).show();
    }
    private void memoryMenu(){
        new AlertDialog.Builder(this).setTitle("Memoria privada").setItems(new String[]{"Notas","Recordatorios","Borrar conversación","Aprender de archivo o foto","Material aprendido","Lo que recuerda de ti"},(d,w)->{
            if(w==0)entries(false);else if(w==1)entries(true);else if(w==3)pickStudy();else if(w==4)knowledgeMenu();else if(w==5)learnedMenu();else new AlertDialog.Builder(this).setTitle("Borrar conversación").setMessage("Se borrarán las conversaciones, preferencias y nombres de apps aprendidos; no afecta notas, documentos ni recordatorios.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Borrar",(x,y)->{memory.clearTurns();transcript.removeAllViews();announce("Contexto eliminado.");}).show();
        }).setNegativeButton("Cerrar",null).show();
    }
    private void entries(boolean reminders){
        List<MemoryVault.Entry> rows=reminders?memory.reminders():memory.notes();
        if(rows.isEmpty()){new AlertDialog.Builder(this).setTitle(reminders?"Recordatorios":"Notas").setMessage("No hay registros.").setPositiveButton("Cerrar",null).show();return;}
        String[] values=new String[rows.size()];for(int i=0;i<values.length;i++){MemoryVault.Entry r=rows.get(i);values[i]=(reminders?ToolRunner.date(r.due())+" · ":"")+r.text();}
        new AlertDialog.Builder(this).setTitle(reminders?"Recordatorios":"Notas").setItems(values,(d,w)->new AlertDialog.Builder(this).setTitle("Eliminar registro").setMessage(values[w]).setNegativeButton("Cancelar",null).setPositiveButton("Eliminar",(x,y)->{
            MemoryVault.Entry e=rows.get(w);if(reminders){ReminderReceiver.cancel(this,e.id());memory.deleteReminder(e.id());}else memory.deleteNote(e.id());announce("Registro eliminado.");
        }).show()).setNegativeButton("Cerrar",null).show();
    }
    private void settings(){
        String[] labels={"Respuesta hablada (si hay voz española local)","Recordar conversaciones y preferencias en este dispositivo","Avisos de batería baja"};
        boolean[] enabled={memory.spoken(),memory.remember(),memory.alerts()};
        new AlertDialog.Builder(this).setTitle("Ajustes locales").setMultiChoiceItems(labels,enabled,(d,w,on)->{if(w==0){memory.spoken(on);if(!on)speaker.stop();}else if(w==1)memory.remember(on);else memory.alerts(on);})
            .setNeutralButton("Vincular PC",(d,w)->pcMenu()).setNegativeButton("Rutinas",(d,w)->routineMenu()).setPositiveButton("Listo",null).show();
    }
    private void refreshVoice(){if(mic==null)return;mic.setText(VoiceSession.running()&&!VoiceSession.handsFree()?"Detener":"Hablar");hands.setText(VoiceSession.handsFree()?"Detener manos libres":"Manos libres");halo.active=VoiceSession.running();halo.invalidate();}
    private void refresh(){
        if(modelStatus==null)return;modelStatus.setText(mind.state()+(PcLink.active()!=null?" · PC":""));int v=tools.battery();batteryStatus.setText(v>=0&&v<=100?"Batería "+v+" %":"Batería —");
        statusLine.setText(waiting?(operation.isEmpty()?"RAZONANDO":operation):awaitingModel?"RAZONANDO":VoiceSession.running()?"VOZ ACTIVA":"LISTO");refreshVoice();
        if(v>20)lowWarned=false;
        if(memory.alerts()&&v>=0&&v<=15&&!lowWarned&&visible&&!waiting&&!VoiceSession.running()&&!mind.busy()){lowWarned=true;bubble("Aviso: queda "+v+" % de batería.",false);}
    }
    private void receive(Intent intent){String q=VoiceSession.consume(intent==null?null:intent.getStringExtra(VoiceSession.TOKEN));if(q!=null)main.post(()->{if(visible&&!isFinishing()){fromVoice=true;submit(q);}else bubble("Abre VÉRTICE y repite la instrucción.",false);});}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receive(intent);}
    @Override protected void onResume(){super.onResume();visible=true;VoiceSession.attach(listener);refresh();main.post(pulse);
        for(VoiceSession.BackgroundReply result:VoiceSession.takeReplies()){
            boolean already=firstResume&&memory.history().stream().anyMatch(t->t.user().equals(result.question())&&t.reply().equals(result.answer()));
            if(!already){bubble(result.question(),true);bubble(result.answer(),false);}
        }
        firstResume=false;
        if(!autoAttempted&&memory.voiceWanted()&&!VoiceSession.running()){autoAttempted=true;main.postDelayed(()->{if(visible&&!VoiceSession.running()&&memory.voiceWanted())startVoice(VoiceSession.HANDS_FREE);},350);}}
    @Override protected void onPause(){leftForLaunch=true;visible=false;VoiceSession.detach(listener);main.removeCallbacks(pulse);super.onPause();}
    @Override protected void onDestroy(){main.removeCallbacksAndMessages(null);localActions.shutdown();super.onDestroy();}
    private final class Halo extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);boolean active;
        Halo(Context c){super(c);setContentDescription("Estado del motor de voz");}
        @Override protected void onDraw(Canvas c){
            float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.82f;
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(active?ACCENT:LINE);
            c.drawCircle(x,y,r,p);c.drawCircle(x,y,r*.82f,p);
            p.setStrokeWidth(dp(2));p.setColor(ACCENT);c.drawArc(x-r,y-r,x+r,y+r,-90,active?280:95,false,p);
            Path v=new Path();v.moveTo(x-r*.44f,y-r*.36f);v.lineTo(x,y+r*.52f);v.lineTo(x+r*.44f,y-r*.36f);
            p.setStrokeWidth(dp(4));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);c.drawPath(v,p);
        }
    }
}
