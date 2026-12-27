package dev.vertice.assistant;

import android.content.Context;
import android.net.Uri;
import com.google.mediapipe.tasks.genai.llminference.LlmInference;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.*;

/** One local model and a single inference queue; no cloud chat, keys or arbitrary model execution. */
final class LocalMind {
    enum Model {
        BASIC("Ligero · 547 MB","qwen-0.5b.task","https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task","e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2",500_000_000L),
        ADVANCED("Avanzado · 1.6 GB","qwen-1.5b.task","https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task","8d867a7c93a6acf2892f08e0174e2f6f351ad256b7e3cfb6d6cd9c89794b42e0",1_400_000_000L);
        final String label,file,url,digest;final long min;
        Model(String label,String file,String url,String digest,long min){this.label=label;this.file=file;this.url=url;this.digest=digest;this.min=min;}
    }
    interface Callback{void done(String result,boolean ok);}
    private static LocalMind instance;
    static synchronized LocalMind get(Context c){if(instance==null)instance=new LocalMind(c.getApplicationContext());return instance;}
    private final Context context;private final File directory;
    private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
    private LlmInference inference;private Model loaded;private ScheduledFuture<?> releaseTask;
    private volatile boolean processing,downloading,cancel;private volatile long count,total;
    private static final long MAX=1_800_000_000L;
    private LocalMind(Context c){context=c;directory=c.getNoBackupFilesDir();}
    private File path(Model m){return new File(directory,m.file);}
    private Model installed(){
        for(Model m:new Model[]{Model.ADVANCED,Model.BASIC})if(path(m).isFile()&&path(m).length()>=m.min)return m;
        return null;
    }
    boolean ready(){return installed()!=null;}
    boolean busy(){return processing;}
    boolean downloading(){return downloading;}
    String state(){if(downloading)return "Descarga · "+count/1000000+" MB"+(total>0?" / "+total/1000000+" MB":"");if(processing)return "Procesando localmente";Model m=installed();return m==null?"Motor básico · IA opcional":m.label+" · local";}
    void cancel(){cancel=true;}
    private synchronized boolean reserve(){if(processing)return false;processing=true;if(releaseTask!=null)releaseTask.cancel(false);return true;}
    private void release(){if(inference!=null){try{inference.close();}catch(RuntimeException|LinkageError ignored){}inference=null;loaded=null;}}
    private synchronized void complete(Callback callback,String message,boolean ok){
        processing=false;downloading=false;releaseTask=worker.schedule(()->{synchronized(this){if(!processing)release();}},90,TimeUnit.SECONDS);
        callback.done(message,ok);
    }
    boolean infer(String prompt,Callback callback){
        if(!ready()||!reserve())return false;
        worker.execute(()->{
            String reply;boolean ok=false;
            try{
                Model current=installed();if(current==null)throw new IllegalStateException();
                if(inference==null||loaded!=current){release();inference=LlmInference.createFromOptions(context,LlmInference.LlmInferenceOptions.builder().setModelPath(path(current).getAbsolutePath()).setMaxTokens(1280).setPreferredBackend(LlmInference.Backend.CPU).build());loaded=current;}
                reply=inference.generateResponse(prompt);
                if(reply==null||reply.isBlank())throw new IllegalStateException();
                reply=reply.strip();if(reply.length()>2500)reply=reply.substring(0,2500);ok=true;
            }catch(RuntimeException|LinkageError e){release();reply="No pude iniciar el modelo en este teléfono. Puedes continuar con las herramientas básicas.";}
            complete(callback,reply,ok);
        });return true;
    }
    boolean download(Model model,Callback cb){
        if(!reserve())return false;
        downloading=true;cancel=false;count=0;total=0;
        worker.execute(()->{
            HttpsURLConnection connection=null;String reply;boolean ok=false;
            File part=new File(directory,"model.part");
            try{
                release();if(directory.getUsableSpace()<model.min+100_000_000L)throw new IOException("No hay espacio suficiente.");
                URL next=new URL(model.url);
                for(int i=0;;i++){
                    if(cancel)throw new IOException("Descarga cancelada.");
                    String host=next.getHost().toLowerCase(Locale.ROOT);
                    if(!next.getProtocol().equals("https")||!(host.equals("huggingface.co")||host.endsWith(".huggingface.co")||host.endsWith(".hf.co")))throw new IOException("Servidor de modelos no reconocido.");
                    connection=(HttpsURLConnection)next.openConnection();connection.setConnectTimeout(15000);connection.setReadTimeout(20000);connection.setInstanceFollowRedirects(false);connection.setRequestProperty("Accept-Encoding","identity");
                    int code=connection.getResponseCode();
                    if(code==200)break;
                    String location=connection.getHeaderField("Location");
                    connection.disconnect();connection=null;
                    if(code<300||code>=400||location==null||i>=7)throw new IOException("No pude obtener el modelo.");
                    next=new URL(next,location);
                }
                total=connection.getContentLengthLong();
                if(total>MAX||(total>0&&total<model.min))throw new IOException("Tamaño de archivo incompatible.");
                try(InputStream in=connection.getInputStream()){verifyAndStore(in,part,model);}
                reply="Modelo activado: "+model.label+". Puedes conversar sin conexión.";ok=true;
            }catch(Exception e){reply=e instanceof IOException?e.getMessage():"No pude verificar la descarga.";}
            finally{if(connection!=null)connection.disconnect();part.delete();}
            complete(cb,reply,ok);
        });return true;
    }
    boolean importFile(Uri uri,Callback cb){
        if(!reserve())return false;
        downloading=true;cancel=false;count=0;total=0;
        worker.execute(()->{
            File part=new File(directory,"model.part");String reply;boolean ok=false;
            try{
                release();try(InputStream in=context.getContentResolver().openInputStream(uri)){
                    if(in==null)throw new IOException("No se pudo leer el archivo.");
                    verifyAndStore(in,part,null);
                }
                reply="Modelo local verificado y activado.";ok=true;
            }catch(Exception e){reply=e instanceof IOException?e.getMessage():"Archivo incompatible.";}
            finally{part.delete();}
            complete(cb,reply,ok);
        });return true;
    }
    private void verifyAndStore(InputStream in,File part,Model expected)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");count=0;
        try(FileOutputStream out=new FileOutputStream(part,false)){
            byte[] buf=new byte[262144];int n;
            while((n=in.read(buf))!=-1){
                if(cancel)throw new IOException("Operación cancelada.");
                count+=n;if(count>MAX||directory.getUsableSpace()<80_000_000L)throw new IOException("Archivo demasiado grande o espacio insuficiente.");
                hash.update(buf,0,n);out.write(buf,0,n);
            }out.getFD().sync();
        }
        StringBuilder digest=new StringBuilder();for(byte b:hash.digest())digest.append(String.format(Locale.ROOT,"%02x",b&255));
        Model match=null;for(Model m:Model.values())if(m.digest.contentEquals(digest)&&count>=m.min)match=m;
        if(cancel)throw new IOException("Operación cancelada.");
        if(match==null||(expected!=null&&expected!=match))throw new IOException("El archivo no coincide con el SHA-256 del modelo compatible.");
        if(!part.renameTo(path(match)))throw new IOException("No pude guardar el modelo.");
        for(Model m:Model.values())if(m!=match)path(m).delete();
    }
    boolean remove(Callback cb){
        if(!reserve())return false;
        worker.execute(()->{release();boolean ok=true;for(Model m:Model.values())if(path(m).exists()&&!path(m).delete())ok=false;complete(cb,ok?"Modelo eliminado. La memoria se conserva.":"No pude eliminar todos los archivos.",ok);});
        return true;
    }
}
