package dev.vertice.assistant;

import android.content.Context;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Explicitly selected text or image only; offline OCR; no camera, gallery sweep, or biometric analysis. */
final class DocumentStudy {
    record Material(String title,String body){}
    interface Callback{void result(Material material,String error);}
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    static void importSelected(Context c,Uri uri,Callback callback){
        Context app=c.getApplicationContext();WORKER.execute(()->{
            try{
                String type=app.getContentResolver().getType(uri);
                String title="Archivo compartido";
                try(Cursor cursor=app.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)title=cursor.getString(0);
                }
                String body;
                if(type!=null&&type.startsWith("image/")){
                    Bitmap image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.getContentResolver(),uri),(decoder,info,source)->{
                        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                        float factor=Math.min(1f,1600f/Math.max(w,h));
                        decoder.setTargetSize(Math.max(1,(int)(w*factor)),Math.max(1,(int)(h*factor)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                    try{body=readImage(image);}finally{image.recycle();}
                }else if(type!=null&&type.startsWith("text/")){
                    try(InputStream in=app.getContentResolver().openInputStream(uri)){
                        if(in==null)throw new IOException("No pude leer el archivo.");
                        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                        while(bytes.size()<32000&&(n=in.read(buffer))!=-1)bytes.write(buffer,0,Math.min(n,32000-bytes.size()));
                        body=bytes.toString(StandardCharsets.UTF_8.name());
                    }
                }else{callback.result(null,"Formato no compatible. Selecciona una foto con texto o un archivo de texto.");return;}
                if(body==null||body.isBlank()){callback.result(null,"No encontré texto legible.");return;}
                if(PrivacyRules.sensitive(title+" "+body)){callback.result(null,"Detecté posibles datos sensibles. No se conservará este material.");return;}
                body=body.strip();if(body.length()>4000)body=body.substring(0,4000);
                callback.result(new Material(title,body),null);
            }catch(Exception e){callback.result(null,"No pude analizar ese archivo. Comprueba que sea una imagen o un texto legible.");}
        });
    }
    static String readImage(Bitmap image)throws Exception{
        TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try{return Tasks.await(recognizer.process(InputImage.fromBitmap(image,0)),25,TimeUnit.SECONDS).getText();}
        finally{recognizer.close();}
    }
}
