package dev.vertice.assistant;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.File;
import java.util.*;

/** Private default or a single user-selected SAF directory. No broad storage access. */
final class FolderWorkspace {
    private final Context context;
    private final SharedPreferences prefs;
    FolderWorkspace(Context context){this.context=context.getApplicationContext();prefs=this.context.getSharedPreferences("vertice_workspace",Context.MODE_PRIVATE);}
    private File root(){File file=new File(context.getFilesDir(),"workspace");if(!file.isDirectory()&&!file.mkdirs())throw new IllegalStateException("No se pudo abrir el espacio privado.");return file;}
    private Uri tree(){String value=prefs.getString("tree","");return value.isEmpty()?null:Uri.parse(value);}
    String location(){return tree()==null?"Espacio privado VÉRTICE":"Carpeta de trabajo autorizada";}
    boolean external(){return tree()!=null;}
    void select(Uri uri,int flags){
        if(uri==null||!DocumentsContract.isTreeUri(uri))throw new IllegalArgumentException("Carpeta incompatible.");
        int grants=flags&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if(grants!=(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION))throw new SecurityException("Se requiere acceso de lectura y escritura a la carpeta.");
        context.getContentResolver().takePersistableUriPermission(uri,grants);
        Uri old=tree();prefs.edit().putString("tree",uri.toString()).apply();
        if(old!=null&&!old.equals(uri))try{context.getContentResolver().releasePersistableUriPermission(old,grants);}catch(RuntimeException ignored){}
    }
    void disconnect(){
        Uri old=tree();prefs.edit().remove("tree").apply();
        if(old!=null)try{context.getContentResolver().releasePersistableUriPermission(old,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(RuntimeException ignored){}
    }
    synchronized String create(String name){
        if(!FolderRules.valid(name))return "Nombre de carpeta inválido. Usa hasta 64 caracteres, sin rutas.";
        try{
            Uri uri=tree();
            if(uri==null){
                File file=new File(root(),name);
                if(file.isDirectory())return "La carpeta «"+name+"» ya existe en VÉRTICE.";
                if(file.exists()||!file.mkdir())return "No pude crear la carpeta.";
                return "Carpeta creada: "+name+" (espacio privado VÉRTICE).";
            }
            String id=DocumentsContract.getTreeDocumentId(uri);
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(uri,id);
            String[] columns={DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};
            try(Cursor c=context.getContentResolver().query(children,columns,null,null,null)){
                if(c==null)return "No pude verificar la carpeta autorizada.";
                while(c.moveToNext())if(name.equals(c.getString(0)))return "Ya existe un elemento llamado «"+name+"».";
            }
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(uri,id);
            Uri created=DocumentsContract.createDocument(context.getContentResolver(),parent,DocumentsContract.Document.MIME_TYPE_DIR,name);
            if(created==null)return "Android no permitió crear esa carpeta.";
            return "Carpeta creada: "+name+" (carpeta de trabajo autorizada).";
        }catch(Exception e){return "No pude crear la carpeta. Revisa el acceso a la carpeta de trabajo.";}
    }
    synchronized String list(){
        try{
            List<String> names=new ArrayList<>();Uri uri=tree();
            if(uri==null){File[] files=root().listFiles(File::isDirectory);if(files!=null)for(File f:files)names.add(f.getName());}
            else{
                Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(uri,DocumentsContract.getTreeDocumentId(uri));
                try(Cursor c=context.getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
                    if(c==null)return "No pude consultar la carpeta de trabajo.";
                    while(c.moveToNext()&&names.size()<100)if(DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(1)))names.add(c.getString(0));
                }
            }
            Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
            return names.isEmpty()?location()+": no hay carpetas.":location()+": "+String.join(" · ",names.subList(0,Math.min(50,names.size())));
        }catch(Exception e){return "No pude consultar la carpeta de trabajo.";}
    }
    synchronized String removePrivateEmpty(String name){
        if(!FolderRules.valid(name))return "Nombre de carpeta inválido.";
        if(tree()!=null)return "Eliminar carpetas externas requiere hacerlo desde Archivos. VÉRTICE no borra tus archivos compartidos.";
        File f=new File(root(),name);
        if(!f.isDirectory())return "No encontré esa carpeta privada.";
        String[] items=f.list();if(items==null||items.length!=0)return "La carpeta no está vacía. No eliminaré su contenido.";
        return f.delete()?"Carpeta vacía eliminada: "+name+".":"No pude eliminar la carpeta.";
    }
}
