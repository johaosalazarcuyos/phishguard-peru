"""Simulador local de la Graph API de Meta para pruebas de punta a punta de PhishGuard.

- POST /<ver>/<phoneId>/messages  -> guarda el cuerpo en salientes.jsonl (no guarda cabeceras ni tokens)
- GET  /<ver>/<mediaId>           -> devuelve la URL local del archivo
- GET  /media/<mediaId>           -> sirve la imagen registrada en medios.json
"""
import json, os, sys, threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

BASE = os.path.dirname(os.path.abspath(__file__))
SALIDA = os.path.join(BASE, "salientes.jsonl")
MEDIOS = os.path.join(BASE, "medios.json")
PUERTO = int(sys.argv[1]) if len(sys.argv) > 1 else 9099
lock = threading.Lock()


def medios():
    with open(MEDIOS, encoding="utf-8") as f:
        return json.load(f)


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def _leer_cuerpo(self):
        if "chunked" in self.headers.get("Transfer-Encoding", "").lower():
            datos = b""
            while True:
                tam = int(self.rfile.readline().strip().split(b";")[0], 16)
                if tam == 0:
                    self.rfile.readline()
                    return datos
                datos += self.rfile.read(tam)
                self.rfile.readline()
        return self.rfile.read(int(self.headers.get("Content-Length", 0)))

    def log_message(self, *args):
        pass

    def _json(self, code, obj):
        data = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_POST(self):
        cuerpo = self._leer_cuerpo()
        if self.path.endswith("/messages"):
            with lock, open(SALIDA, "a", encoding="utf-8") as f:
                f.write(json.dumps(json.loads(cuerpo), ensure_ascii=False) + "\n")
            return self._json(200, {"messaging_product": "whatsapp", "messages": [{"id": "wamid.mock"}]})
        self._json(404, {})

    def do_GET(self):
        partes = self.path.strip("/").split("/")
        if partes[0] == "media" and len(partes) == 2:
            ruta = medios().get(partes[1])
            if not ruta:
                return self._json(404, {})
            with open(ruta, "rb") as f:
                data = f.read()
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            return self.wfile.write(data)
        if len(partes) == 2:
            ruta = medios().get(partes[1])
            if ruta:
                return self._json(200, {"url": f"http://localhost:{PUERTO}/media/{partes[1]}",
                                        "mime_type": "image/jpeg", "file_size": os.path.getsize(ruta)})
        self._json(404, {})


if __name__ == "__main__":
    print(f"Graph mock en http://localhost:{PUERTO}", flush=True)
    ThreadingHTTPServer(("127.0.0.1", PUERTO), Handler).serve_forever()
