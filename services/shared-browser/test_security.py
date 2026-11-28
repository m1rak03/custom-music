import json
import socket
import threading
import unittest
import uuid
import http.client
from supervisor import Leases, BoundedServer, handler
from egress_proxy import allowed, resolve, hostname


class SecurityTests(unittest.TestCase):
    def test_lease_identity_roles_expiry_and_isolation(self):
        tables=[];clock=[0];isolated=[True]
        c=str(uuid.uuid4());lease=Leases(c,tables.append,lambda:isolated[0],lambda:clock[0])
        lease.expire();self.assertEqual(tables,[{}])
        doc={"computer":c,"tokens":{"a"*64:{"role":"viewer","slot":None,"mk_control":False}}}
        lease.replace(doc);self.assertEqual(len(tables[-1]),1)
        clock[0]=9;lease.expire();self.assertEqual(len(tables[-1]),1)
        clock[0]=11;lease.expire();self.assertEqual(tables[-1],{})
        doc["computer"]=str(uuid.uuid4())
        with self.assertRaises(PermissionError):lease.replace(doc)
        doc["computer"]=c;doc["tokens"]["a"*64]["mk_control"]=True
        with self.assertRaises(ValueError):lease.replace(doc)
        isolated[0]=False
        with self.assertRaises(PermissionError):lease.replace(doc)

    def test_supervisor_http_auth_and_no_filesystem_routes(self):
        c=str(uuid.uuid4());tables=[];secret="s"*64
        lease=Leases(c,tables.append,lambda:True)
        server=BoundedServer(("127.0.0.1",0),handler(lease,secret))
        thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
        try:
            def post(path,auth,body):
                conn=http.client.HTTPConnection(*server.server_address,timeout=3)
                conn.request("POST",path,json.dumps(body),{"Authorization":"Bearer "+auth,"Content-Type":"application/json"})
                r=conn.getresponse();status=r.status;r.read();conn.close();return status
            body={"computer":c,"tokens":{}}
            self.assertEqual(post("/tokens","wrong",body),403)
            self.assertEqual(post("/../../etc/passwd",secret,body),403)
            self.assertEqual(post("/tokens",secret,body),200)
            body["computer"]=str(uuid.uuid4());self.assertEqual(post("/tokens",secret,body),403)
        finally:
            server.shutdown();server.server_close();thread.join(2)

    def test_dns_pinning_blocks_private_rebinding_and_suffix_tricks(self):
        domains=("example.org",)
        self.assertTrue(allowed("video.example.org",domains))
        self.assertFalse(allowed("example.org.evil.test",domains))
        self.assertFalse(allowed("evilexample.org",domains))
        def lookup(ip):return lambda *a,**k:[(socket.AF_INET,socket.SOCK_STREAM,6,"",(ip,443))]
        for ip in ("127.0.0.1","10.0.0.1","169.254.169.254","172.30.11.20","192.168.1.1","224.0.0.1","0.0.0.0"):
            with self.assertRaises(PermissionError):resolve("example.org",443,domains,lookup(ip))
        records=resolve("example.org",443,domains,lookup("93.184.216.34"))
        self.assertEqual(records[0][4][0],"93.184.216.34")
        mixed=lambda *a,**k:lookup("93.184.216.34")()+lookup("127.0.0.1")()
        with self.assertRaises(PermissionError):resolve("example.org",443,domains,mixed)
        with self.assertRaises(PermissionError):resolve("example.org",22,domains,lookup("93.184.216.34"))
        with self.assertRaises(PermissionError):resolve("example.org",443,(),lookup("93.184.216.34"))
        for h in ("user@host","a\r\nx","host/other","a%00b"):
            with self.assertRaises(ValueError):hostname(h)


if __name__=="__main__":unittest.main()
