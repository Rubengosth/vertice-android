package dev.vertice.assistant;
import android.app.Instrumentation;
import android.os.Bundle;
import org.json.JSONObject;
public final class PcProbe extends Instrumentation {
    private String code;
    @Override public void onCreate(Bundle args){super.onCreate(args);code=args.getString("code");start();}
    @Override public void onStart(){
        Bundle b=new Bundle();
        try{
            PcLink link=PcLink.parse(code);
            boolean status=link.request("/link/status",new JSONObject().put("hello",true)).optBoolean("ok");
            JSONObject chat=link.request("/link/chat",new JSONObject().put("message","Explica la fotosíntesis"));
            boolean history=link.request("/link/history",new JSONObject().put("hello",true)).getJSONArray("turns").length()==2;
            String[] parts=code.split("\\|");parts[3]="0".repeat(64);boolean badPin=false;
            try{PcLink.parse(String.join("|",parts)).request("/link/status",new JSONObject().put("hello",true));}catch(Exception expected){badPin=true;}
            b.putBoolean("pc_link_pass",status&&chat.optBoolean("ok")&&chat.optString("reply").contains("fotosíntesis")&&history&&badPin);
        }catch(Exception e){b.putBoolean("pc_link_pass",false);b.putString("pc_error",e.getClass().getSimpleName());}
        finish(android.app.Activity.RESULT_OK,b);
    }
}
