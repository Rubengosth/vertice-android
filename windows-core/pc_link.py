"""Opt-in LAN bridge, TLS pinned by the mobile app, session-only access code."""
from datetime import datetime, timedelta, timezone
import hashlib, hmac, ipaddress, json, secrets, socket, ssl, tempfile, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

NETWORKS=tuple(ipaddress.ip_network(x) for x in ("192.168.0.0/16","10.0.0.0/8","172.16.0.0/12"))
def private_ip(ip):
    try:
        parsed=ipaddress.IPv4Address(ip)
        return any(parsed in n for n in NETWORKS)
    except ValueError:return False

def detect_ip():
    # Connect UDP only to choose the routing interface; no datagram is sent.
    try:
        with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as s:
            s.connect(("192.0.2.1",9))
            ip=s.getsockname()[0]
            if private_ip(ip):return ip
    except OSError:pass
    for ip in socket.gethostbyname_ex(socket.gethostname())[2]:
        if private_ip(ip):return ip
    raise ValueError("No se encontró IPv4 privada en la red local.")

def certificate(ip,folder):
    from cryptography import x509
    from cryptography.hazmat.primitives import hashes,serialization
    from cryptography.hazmat.primitives.asymmetric import ec
    from cryptography.x509.oid import NameOID
    key=ec.generate_private_key(ec.SECP256R1())
    name=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,"VÉRTICE PC")])
    now=datetime.now(timezone.utc)
    cert=(x509.CertificateBuilder().subject_name(name).issuer_name(name).public_key(key.public_key())
          .serial_number(x509.random_serial_number()).not_valid_before(now-timedelta(minutes=15))
          .not_valid_after(now+timedelta(days=2))
          .add_extension(x509.SubjectAlternativeName([x509.IPAddress(ipaddress.IPv4Address(ip))]),False)
          .add_extension(x509.BasicConstraints(ca=False,path_length=None),True).sign(key,hashes.SHA256()))
    certfile,keyfile=Path(folder)/"link.pem",Path(folder)/"link-key.pem"
    certfile.write_bytes(cert.public_bytes(serialization.Encoding.PEM))
    keyfile.touch(mode=0o600);keyfile.write_bytes(key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
    return certfile,keyfile,cert.fingerprint(hashes.SHA256()).hex()

class LinkServer(ThreadingHTTPServer):
    daemon_threads=True
    def __init__(self,ip,port,store,answer,testing=False):
        if not private_ip(ip) and not (testing and ip=="127.0.0.1"):raise ValueError("Solo se permite una dirección IPv4 privada.")
        self.store,self.answer=store,answer
        self.token=secrets.token_urlsafe(32)
        self.session="phone-"+secrets.token_hex(8)
        self.work=threading.BoundedSemaphore(2)
        self.temp=tempfile.TemporaryDirectory(prefix="vertice-link-")
        super().__init__((ip,port),LinkHandler)
        try:
            cert,key,self.pin=certificate("10.0.2.2" if testing=="emulator" else ip,self.temp.name)
            context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);context.minimum_version=ssl.TLSVersion.TLSv1_2
            context.load_cert_chain(cert,key)
            self.socket=context.wrap_socket(self.socket,server_side=True,do_handshake_on_connect=False)
        except BaseException:
            self.server_close();raise
    @property
    def code(self):return f"VERTICE8|{self.server_address[0]}|{self.server_port}|{self.pin}|{self.token}"
    def handle_error(self,request,client_address):
        # Rejected TLS handshakes and abandoned mobile connections are expected.
        pass
    def server_close(self):
        super().server_close()
        self.temp.cleanup()

class LinkHandler(BaseHTTPRequestHandler):
    def log_message(self,*_):pass
    def setup(self):
        super().setup();self.connection.settimeout(65)
    def send_json(self,status,data):
        raw=json.dumps(data,ensure_ascii=False).encode("utf-8")
        self.send_response(status);self.send_header("Content-Type","application/json; charset=utf-8")
        self.send_header("Content-Length",str(len(raw)));self.send_header("Cache-Control","no-store")
        self.send_header("X-Content-Type-Options","nosniff");self.end_headers();self.wfile.write(raw)
    def do_GET(self):self.send_json(405,{"error":"Usa la aplicación vinculada."})
    def do_POST(self):
        # No cookies, CORS or browser login on this API. The random token is checked
        # only after TLS; the phone verifies the ephemeral certificate fingerprint.
        expected=("Bearer "+self.server.token).encode()
        supplied=self.headers.get("Authorization","").encode()
        if not hmac.compare_digest(expected,supplied):return self.send_json(401,{"error":"Enlace no autorizado o caducado."})
        if self.headers.get("Origin") or self.headers.get("Sec-Fetch-Site"):return self.send_json(403,{"error":"Solo cliente nativo."})
        try:
            length=int(self.headers.get("Content-Length","0"))
            if not 1<=length<=8192 or self.headers.get_content_type()!="application/json":raise ValueError
            data=json.loads(self.rfile.read(length))
            if not isinstance(data,dict):raise ValueError
        except (ValueError,TypeError):return self.send_json(400,{"error":"Solicitud inválida."})
        if not self.server.work.acquire(blocking=False):return self.send_json(503,{"error":"PC ocupado."})
        try:
            store=self.server.store
            if self.path=="/link/status":
                return self.send_json(200,{"ok":True,"name":"VÉRTICE PC","model":store.model})
            if self.path=="/link/history":
                return self.send_json(200,{"ok":True,"turns":store.history()})
            if self.path=="/link/chat":
                message=data.get("message")
                if not isinstance(message,str) or not 1<=len(message.strip())<=600:return self.send_json(400,{"error":"Solicitud inválida."})
                return self.send_json(200,self.server.answer(store,message,self.server.session))
            return self.send_json(404,{"error":"Ruta no disponible."})
        finally:self.server.work.release()
