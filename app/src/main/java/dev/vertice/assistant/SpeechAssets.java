package dev.vertice.assistant;
import android.content.Context;
import java.io.*;
import java.util.zip.*;

final class SpeechAssets {
    static final int RATE=16000;
    static final String GRAMMAR="[\"vértice\",\"oye vértice\",\"hola vértice\",\"[unk]\"]";
    static synchronized File model(Context c)throws IOException{
        File root=new File(c.getNoBackupFilesDir(),"speech"),ready=new File(root,"vosk-model-small-es-0.42");
        if(new File(ready,"am/final.mdl").isFile()&&new File(root,"ready").isFile())return ready;
        remove(root);if(!root.mkdirs())throw new IOException("No se pudo preparar el modelo");
        long size=0;int entries=0;String prefix=root.getCanonicalPath()+File.separator;
        try(ZipInputStream zip=new ZipInputStream(c.getAssets().open("voice-es.zip"))){
            ZipEntry entry;byte[] bytes=new byte[65536];
            while((entry=zip.getNextEntry())!=null){
                if(++entries>1000)throw new IOException("Modelo inválido");
                File out=new File(root,entry.getName());
                if(!out.getCanonicalPath().startsWith(prefix))throw new IOException("Ruta inválida");
                if(entry.isDirectory()){if(!out.isDirectory()&&!out.mkdirs())throw new IOException("Carpeta inválida");}
                else{
                    File parent=out.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Carpeta inválida");
                    try(FileOutputStream file=new FileOutputStream(out)){int n;while((n=zip.read(bytes))!=-1){size+=n;if(size>300_000_000L)throw new IOException("Modelo demasiado grande");file.write(bytes,0,n);}}
                }
                zip.closeEntry();
            }
        }catch(IOException ex){remove(root);throw ex;}
        if(!new File(ready,"am/final.mdl").isFile())throw new IOException("Modelo incompleto");
        new File(root,"ready").createNewFile();return ready;
    }
    private static void remove(File file){if(file.isDirectory()){File[] files=file.listFiles();if(files!=null)for(File child:files)remove(child);}file.delete();}
    static String text(String json,String key){try{return new org.json.JSONObject(json).optString(key,"").strip();}catch(Exception e){return "";}}
}
