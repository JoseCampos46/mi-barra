import http.server,json,base64
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(s):
        b=json.loads(s.rfile.read(int(s.headers["Content-Length"]))); ps=b["contents"][0]["parts"]; f=[p for p in ps if "inline_data" in p]
        ok=bool(f) and base64.b64decode(f[0]["inline_data"]["data"])[:2]==b"\xff\xd8"; t=b["systemInstruction"]["parts"][0]["text"]
        open("resultado/gemini.txt","a").write("%s foto=%s llave=%s temp=%s\n"%(s.path,ok,s.headers.get("x-goog-api-key"),b["generationConfig"]))
        r='```json\n[{"t":"Alcoba 1","c":[270,250,300,390],"d":false},{"t":"Sala","c":[400,590,425,660],"d":false},{"t":"7.20 m","c":[112,420,140,525],"d":true}]\n```' if "JSON" in t else "Lista de materiales\n5 tubos de [[38 x 38]]\n2 galones de pintura café\n[[Bisagras]] 6"
        o=json.dumps({"candidates":[{"content":{"parts":[{"text":r}]}}]}).encode(); s.send_response(200); s.send_header("Content-Length",str(len(o))); s.end_headers(); s.wfile.write(o)
http.server.ThreadingHTTPServer(("0.0.0.0",8899),H).serve_forever()
