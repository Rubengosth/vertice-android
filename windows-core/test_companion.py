import json, ssl, threading, unittest, http.client, hashlib
from vertice_pc import Conversation, safe
from pc_link import LinkServer
class CompanionTest(unittest.TestCase):
    def setUp(self):
        self.store=Conversation(fetch=lambda messages,budget:f"Respuesta local al tema: {messages[-1]['content']}.")
        self.server=LinkServer("127.0.0.1",0,self.store,lambda s,q,_:s.ask(q),testing=True)
        self.thread=threading.Thread(target=self.server.serve_forever,daemon=True);self.thread.start()
    def tearDown(self):
        self.server.shutdown();self.server.server_close();self.thread.join()
    def send(self,path,payload,token=None):
        # Trust the ephemeral certificate only from the test server; independently check its pin.
        context=ssl.create_default_context(cafile=str(self.server.temp.name+"/link.pem"))
        con=http.client.HTTPSConnection("127.0.0.1",self.server.server_port,context=context,timeout=5)
        try:
            con.connect()
            self.assertEqual(hashlib.sha256(con.sock.getpeercert(binary_form=True)).hexdigest(),self.server.pin)
            con.request("POST",path,json.dumps(payload),{"Authorization":"Bearer "+(token or self.server.token),"Content-Type":"application/json"})
            r=con.getresponse();return r.status,json.loads(r.read())
        finally:con.close()
    def test_tls_round_trip_and_shared_history(self):
        status,data=self.send("/link/status",{"hello":True});self.assertEqual(status,200);self.assertTrue(data["ok"])
        status,data=self.send("/link/chat",{"message":"Explícame la fotosíntesis"});self.assertTrue(data["ok"]);self.assertIn("fotosíntesis",data["reply"])
        self.assertEqual(len(self.send("/link/history",{"hello":True})[1]["turns"]),2)
        self.store.clear();self.assertEqual(self.send("/link/history",{"hello":True})[1]["turns"],[])
    def test_denials_and_secret_filter(self):
        self.assertEqual(self.send("/link/status",{}, "invalid")[0],401)
        self.assertEqual(self.send("/link/execute",{"command":"echo test"})[0],404)
        self.assertFalse(self.send("/link/chat",{"message":"mi contraseña 1234"})[1]["ok"])
        self.assertEqual(self.store.history(),[])
    def test_model_error_does_not_fake_response(self):
        def fail(*a):raise OSError("offline")
        store=Conversation(fetch=fail);r=store.ask("Explícame el sistema solar");self.assertFalse(r["ok"]);self.assertEqual(store.history(),[])
if __name__=="__main__":unittest.main()
