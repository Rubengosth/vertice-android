package dev.vertice.assistant;
public final class AtlasFixture extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);android.widget.TextView t=new android.widget.TextView(this);t.setText("Atlas Prueba abierto");setContentView(t);
    }
}
