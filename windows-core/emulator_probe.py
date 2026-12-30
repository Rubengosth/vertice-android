"""Test-only server. Emulator reaches host loopback as 10.0.2.2; no cloud or real personal data."""
import sys
from pathlib import Path
from pc_link import LinkServer
from vertice_pc import Conversation
store=Conversation(fetch=lambda messages,budget:"Referencia de prueba: "+messages[-1]["content"])
s=LinkServer("127.0.0.1",0,store,lambda st,q,_:st.ask(q),testing="emulator")
try:
    Path(sys.argv[1]).write_text(s.code.replace("127.0.0.1","10.0.2.2",1))
    s.serve_forever()
finally:s.server_close()
