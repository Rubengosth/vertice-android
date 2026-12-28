import pathlib, subprocess, time, re, xml.etree.ElementTree as ET, json
OUT=pathlib.Path("test-results");OUT.mkdir(exist_ok=True)
PKG="dev.vertice.assistant"
ACT=PKG+"/.ConsoleActivity"
def adb(*args, check=True, timeout=30):
    p=subprocess.run(["adb",*args],capture_output=True,timeout=timeout)
    text=(p.stdout+p.stderr).decode("utf-8","replace")
    if check and p.returncode:raise RuntimeError(text)
    return text
def root(name):
    adb("shell","uiautomator","dump","/sdcard/vertice.xml",check=False)
    s=adb("shell","cat","/sdcard/vertice.xml",check=False);(OUT/(name+".xml")).write_text(s)
    return ET.fromstring(s)
def texts(x):return [n.attrib.get("text","") for n in x.iter("node") if n.attrib.get("text")]
def tap(n):
    x1,y1,x2,y2=map(int,re.findall(r"\d+",n.attrib["bounds"]))
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2));time.sleep(.35)
def click(x,s):
    for n in x.iter("node"):
        if n.attrib.get("text","").casefold()==s.casefold():tap(n);return True
    return False
def launch():
    adb("shell","am","start","-W","-f","0x14000000","-n",ACT,timeout=60);time.sleep(1)
def send(text):
    x=root("before")
    n=next(n for n in x.iter("node") if n.attrib.get("class")=="android.widget.EditText")
    tap(n);adb("shell","input","text",text.replace(" ","%s"));time.sleep(.3)
    x=root("input")
    if not click(x,"Enviar"):
        adb("shell","input","keyevent","4")
        assert click(root("input-after-back"),"Enviar")
    time.sleep(.5);return root("sent")
results={}
try:
    adb("shell","wm","size","1080x2400");adb("shell","wm","density","300")
    adb("shell","pm","grant",PKG,"android.permission.RECORD_AUDIO",check=False)
    adb("shell","pm","grant",PKG,"android.permission.POST_NOTIFICATIONS",check=False)
    launch()
    results["launch"]="VÉRTICE" in texts(root("initial"))
    for _ in range(10):
        if "isForeground=true" in adb("shell","dumpsys","activity","services",PKG,check=False):break
        time.sleep(.8)
    results["auto_voice"]="isForeground=true" in adb("shell","dumpsys","activity","services",PKG,check=False)
    screenshot=subprocess.run(["adb","exec-out","screencap","-p"],capture_output=True,check=True,timeout=15).stdout
    (OUT/"console.png").write_bytes(screenshot)
    results["math"]=any("Resultado: 4" in t for t in texts(send("calcula 2 mas 2")))
    results["compound"]=any("Batería:" in t and "Ahora son" in t for t in texts(send("Dime la hora y la bateria")))
    modal=send("guarda nota: prueba local");results["review"]=click(modal,"Ejecutar")
    time.sleep(.6);results["note"]=any("Nota guardada" in t for t in texts(root("note")))
    modal=send("guarda nota: no guardar");results["cancel"]=click(modal,"Cancelar")
    adb("shell","am","force-stop",PKG);launch()
    results["persistent"]=any("prueba local" in t for t in texts(send("mis notas")))
    page=send("quiero usar Atlas Prueba");opened=any("Atlas Prueba abierto" in t for t in texts(page))
    for i in range(4):
        if opened:break
        time.sleep(.7);opened=any("Atlas Prueba abierto" in t for t in texts(root("atlas")))
    results["dynamic_app"]=opened;launch()
    page=send("vertiz abre Sierra Prueba")
    for i in range(5):
        if any("Sierra Prueba abierto" in t for t in texts(page)):break
        time.sleep(.6);page=root("sierra")
    results["asr_alias_second_app"]=any("Sierra Prueba abierto" in t for t in texts(page));launch()
    page=send("abre Atlas Prueba")
    for i in range(5):
        if any("Atlas Prueba abierto" in t for t in texts(page)):break
        time.sleep(.6);page=root("atlas-again")
    results["app_switch_again"]=any("Atlas Prueba abierto" in t for t in texts(page));launch()
    results["app_inventory"]=any("Atlas Prueba" in t and "aplicaciones disponibles" in t for t in texts(send("que aplicaciones tengo")))
    results["context_last_app"]=any("La última aplicación que solicité abrir fue Atlas Prueba" in t for t in texts(send("que aplicacion abriste")))
    results["context_battery"]=any("Batería:" in t for t in texts(send("y la bateria")))
    modal=send("abre Atls Prueba");results["suggestion"]=click(modal,"Atlas Prueba")
    results["suggestion_launch"]=any("Atlas Prueba abierto" in t for t in texts(root("suggestion-open")));launch()
    modal=send("vuelve a abrirla");results["context_reopen"]=click(modal,"Abrir")
    results["context_reopen_launch"]=any("Atlas Prueba abierto" in t for t in texts(root("reopen-open")));launch()
    # Test the exact failing search request, without a live YouTube account or network.
    page=send("Abre YouTube y busca feid")
    time.sleep(1)
    launch();page=root("youtube-search-return")
    items=texts(page)
    results["search_no_model"]=any("Buscando «feid» en YouTube" in t or "No encontré una aplicación para abrir esa búsqueda de YouTube." in t for t in items)
    results["immediate_following_action"]=any("Batería:" in t for t in texts(send("dime la bateria")))
    # Explicit preferences and aliases persist through a process restart, without the local model.
    results["learn_style"]=any("Tendré en cuenta" in t for t in texts(send("Prefiero respuestas cortas")))
    results["teach_alias"]=any("abriré Atlas Prueba" in t for t in texts(send("Cuando diga bitacora me refiero a Atlas Prueba")))
    adb("shell","am","force-stop",PKG);launch()
    results["learned_recall"]=any("Respuestas breves y directas" in t and "bitacora" in t for t in texts(send("que recuerdas de mi")))
    page=send("abre bitacora")
    for i in range(4):
        if any("Atlas Prueba abierto" in t for t in texts(page)):break
        time.sleep(.6);page=root("learned-launch")
    results["learned_alias_launch"]=any("Atlas Prueba abierto" in t for t in texts(page));launch()
    results["clarification"]=any("Que aplicacion" in t or "Qué aplicación" in t or "qué aplicación" in t for t in texts(send("abre xylophon99")))
    page=send("me referia a Sierra Prueba")
    for i in range(4):
        if any("Sierra Prueba abierto" in t for t in texts(page)):break
        time.sleep(.6);page=root("corrected-launch")
    results["contextual_correction"]=any("Sierra Prueba abierto" in t for t in texts(page));launch()
    # The initial voice session starts automatically. Create and list a real private directory.
    results["folder_create"]=any("Carpeta creada: Proyecto Azul" in t for t in texts(send("crea una carpeta con nombre Proyecto Azul")))
    results["folder_list"]=any("Proyecto Azul" in t and "Espacio privado" in t for t in texts(send("mis carpetas")))
    modal=send("elimina carpeta Proyecto Azul");results["folder_confirm"]=click(modal,"Ejecutar")
    results["folder_remove"]=any("Carpeta vacía eliminada" in t for t in texts(root("folder-removed")))
    if click(root("before-hands"),"Detener manos libres"):time.sleep(1.2)
    results["hands_button"]=click(root("after-stop"),"Manos libres")
    time.sleep(3)
    active=False
    for _ in range(8):
        s=adb("shell","dumpsys","activity","services",PKG,check=False)
        if "VoiceSession" in s and "isForeground=true" in s:active=True;break
        time.sleep(1)
    results["hands_active"]=active
    adb("shell","input","keyevent","3");time.sleep(2)
    results["background_service"]="isForeground=true" in adb("shell","dumpsys","activity","services",PKG,check=False)
    launch();results["stop_button"]=click(root("hands"),"Detener manos libres");time.sleep(1)
    results["hands_stopped"]="isForeground=true" not in adb("shell","dumpsys","activity","services",PKG,check=False)
except Exception as exc:
    results["error"]=repr(exc)
finally:
    (OUT/"smoke.json").write_text(json.dumps(results,indent=2,ensure_ascii=False))
    print(json.dumps(results,indent=2,ensure_ascii=False),flush=True)
    (OUT/"logcat.txt").write_text(adb("logcat","-d","-t","1500",check=False))
if not results or "error" in results or not all(results.values()):raise SystemExit(1)
