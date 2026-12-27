import pathlib, subprocess, time, re, xml.etree.ElementTree as ET, json
OUT=pathlib.Path("exact-results");OUT.mkdir(exist_ok=True)
PKG="dev.vertice.assistant"
def adb(*args,check=True,timeout=30):
    p=subprocess.run(["adb",*args],capture_output=True,timeout=timeout)
    if check and p.returncode:raise RuntimeError((p.stdout+p.stderr).decode("utf-8","replace"))
    return p.stdout.decode("utf-8","replace")
def root():
    adb("shell","uiautomator","dump","/sdcard/verify.xml",check=False)
    return ET.fromstring(adb("shell","cat","/sdcard/verify.xml"))
def txt():
    return "\n".join(n.attrib.get("text","") for n in root().iter("node"))
def tap(n):
    a,b,c,d=map(int,re.findall(r"\d+",n.attrib["bounds"]))
    adb("shell","input","tap",str((a+c)//2),str((b+d)//2));time.sleep(.3)
def click(s):
    for n in root().iter("node"):
        if n.attrib.get("text","").casefold()==s.casefold():tap(n);return True
    return False
def send(q):
    n=next(n for n in root().iter("node") if n.attrib.get("class")=="android.widget.EditText")
    tap(n);adb("shell","input","text",q.replace(" ","%s"))
    if not click("Enviar"):
        adb("shell","input","keyevent","4")
        assert click("Enviar")
def poll(check,seconds,interval=4):
    deadline=time.monotonic()+seconds;last=""
    while time.monotonic()<deadline:
        try:
            last=txt(); result=check(last)
            if result is not None:return result,last
        except (ET.ParseError,RuntimeError,subprocess.TimeoutExpired):pass
        time.sleep(interval)
    return False,last
result={}
try:
    adb("shell","wm","size","1080x2400");adb("shell","wm","density","300")
    adb("shell","am","start","-W","-n",PKG+"/.ConsoleActivity")
    time.sleep(3)
    click("Detener manos libres")
    send("dame informacion de Cusco")
    def web(s):
        if "https://es.wikipedia.org/?curid=" in s:return True
        if "No pude obtener fuentes" in s or "No encontré coincidencias" in s or "no un extracto adecuado" in s:return False
    result["real_public_search"],t=poll(web,40)
    (OUT/"web.txt").write_text(t)
    print("PUBLIC SEARCH",result["real_public_search"],flush=True)
    assert click("Inteligencia")
    assert click("Descargar ligero (547 MB)")
    assert click("Descargar")
    def model(s):
        if "Ligero · 547 MB · local" in s:return True
        if "No pude obtener el modelo" in s or "No pude verificar" in s or "No hay espacio suficiente" in s or "SHA-256" in s and "no coincide" in s:return False
    result["model_download"],t=poll(model,210,7)
    (OUT/"download.txt").write_text(t)
    print("MODEL DOWNLOAD",result["model_download"],flush=True)
    if result["model_download"]:
        adb("shell","svc","wifi","disable");adb("shell","svc","data","disable")
        send("Explica que es una galaxia")
        def infer(s):
            if any(x in s for x in ["No logré interpretar","No pude iniciar el modelo","El motor está ocupado"]):return False
            if "RAZONANDO" not in s and "Procesando localmente" not in s and "galaxia" in s.lower() and any(x in s.lower() for x in ["estrellas","gravedad","universo","galaxias"]):return True
        result["real_offline_inference"],t=poll(infer,200,6)
        (OUT/"inference.txt").write_text(t)
        print("MODEL INFERENCE",result["real_offline_inference"],flush=True)
except Exception as exc:result["error"]=repr(exc)
finally:
    (OUT/"result.json").write_text(json.dumps(result,indent=2,ensure_ascii=False));print(json.dumps(result,indent=2,ensure_ascii=False))
    (OUT/"logcat.txt").write_text(adb("logcat","-d","-t","1500",check=False))
if not result or "error" in result or not all(result.values()):raise SystemExit(1)
