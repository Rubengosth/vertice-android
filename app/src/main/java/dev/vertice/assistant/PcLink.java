package dev.vertice.assistant;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;
import java.util.Locale;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** Session-only PC link. TLS leaf pin, private IPv4, no redirects, no external services. */
final class PcLink {
    private static volatile PcLink linked;
    static PcLink active(){return linked;}
    static void connect(PcLink link){linked=link;}
    static void disconnect(){linked=null;}
    final String ip, token, pin; final int port;
    private final SSLContext context;
    private PcLink(String ip,int port,String pin,String token)throws Exception{
        this.ip=ip;this.port=port;this.pin=pin;this.token=token;
        context=SSLContext.getInstance("TLS");
        context.init(null,new TrustManager[]{new X509TrustManager(){
            @Override public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            @Override public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("No client certificates");}
            @Override public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
                if(chain==null||chain.length!=1)throw new CertificateException("Invalid PC certificate");
                chain[0].checkValidity();
                try{
                    byte[] hash=MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded());
                    StringBuilder b=new StringBuilder();for(byte x:hash)b.append(String.format(Locale.ROOT,"%02x",x&255));
                    if(!MessageDigest.isEqual(b.toString().getBytes(StandardCharsets.US_ASCII),pin.getBytes(StandardCharsets.US_ASCII)))throw new CertificateException("PC certificate changed");
                }catch(CertificateException e){throw e;}catch(Exception e){throw new CertificateException(e);}
            }
        }},null);
    }
    static boolean privateIp(String ip){
        String[] a=ip.split("\\.",-1);
        if(a.length!=4)return false;
        int[] v=new int[4];
        for(int i=0;i<4;i++){if(!a[i].matches("0|[1-9][0-9]{0,2}"))return false;v[i]=Integer.parseInt(a[i]);if(v[i]>255)return false;}
        return v[0]==10||(v[0]==192&&v[1]==168)||(v[0]==172&&v[1]>=16&&v[1]<=31);
    }
    static PcLink parse(String raw)throws Exception{
        String[] a=raw.trim().split("\\|",-1);
        if(a.length!=5||!a[0].equals("VERTICE8")||!privateIp(a[1])||!a[2].matches("[0-9]{1,5}")||!a[3].matches("[0-9a-f]{64}")||!a[4].matches("[A-Za-z0-9_-]{43}"))throw new IllegalArgumentException("Código incorrecto");
        int port=Integer.parseInt(a[2]);if(port<1024||port>65535)throw new IllegalArgumentException("Puerto incorrecto");
        return new PcLink(a[1],port,a[3],a[4]);
    }
    JSONObject request(String path,JSONObject data)throws Exception{
        if(!path.equals("/link/status")&&!path.equals("/link/chat")&&!path.equals("/link/history"))throw new IllegalArgumentException();
        HttpsURLConnection c=(HttpsURLConnection)new URL("https://"+ip+":"+port+path).openConnection(Proxy.NO_PROXY);
        c.setSSLSocketFactory(context.getSocketFactory()); // platform hostname verifier still checks IP SAN
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(path.equals("/link/chat")?65000:7000);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Content-Type","application/json");
        byte[] body=data.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(body.length);
        try{
            try(java.io.OutputStream os=c.getOutputStream()){os.write(body);}
            int code=c.getResponseCode();
            if(code!=200)throw new java.io.IOException("PC no disponible ("+code+")");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n>65536)throw new java.io.IOException("Respuesta demasiado grande");out.write(buffer,0,n);}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{c.disconnect();}
    }
}
