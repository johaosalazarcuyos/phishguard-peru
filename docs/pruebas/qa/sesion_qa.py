"""Inicia sesión en el panel LOCAL con el administrador de QA (contraseña + TOTP) y guarda la cookie de sesión
en cookie.txt para las herramientas de seguridad. Solo para http://localhost:8080."""
import base64, hashlib, hmac, http.cookiejar, os, re, struct, time, urllib.parse, urllib.request

BASE = os.path.dirname(os.path.abspath(__file__))
APP = "http://localhost:8080"
cred = dict(l.strip().split("=", 1) for l in open(os.path.join(BASE, "credenciales-qa.env")) if "=" in l)
jar = http.cookiejar.CookieJar()
op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


def get(path):
    with op.open(APP + path, timeout=20) as r:
        return r.geturl(), r.read().decode()


def post(path, data, html):
    data["_csrf"] = re.search(r'name="_csrf" value="([^"]+)"', html).group(1)
    with op.open(APP + path, urllib.parse.urlencode(data).encode(), timeout=20) as r:
        return r.geturl(), r.read().decode()


def totp(secreto):
    clave = base64.b32decode(secreto.replace(" ", "").upper() + "=" * (-len(secreto.replace(" ", "")) % 8))
    h = hmac.new(clave, struct.pack(">Q", int(time.time()) // 30), hashlib.sha1).digest()
    o = h[-1] & 15
    return "%06d" % ((struct.unpack(">I", h[o:o + 4])[0] & 0x7FFFFFFF) % 1000000)


_, html = get("/panel/login")
url, html = post("/panel/login", {"usuario": cred["PANEL_ADMIN_USUARIO"], "password": cred["PANEL_ADMIN_PASSWORD"]}, html)
ruta_secreto = os.path.join(BASE, "totp-qa.txt")
if url.endswith("/panel/2fa/activar"):
    secreto = re.search(r'class="secreto">([^<]+)<', html).group(1).strip()
    open(ruta_secreto, "w").write(secreto)
    url, html = post("/panel/2fa/activar", {"codigo": totp(secreto)}, html)
else:
    url, html = post("/panel/2fa", {"codigo": totp(open(ruta_secreto).read().strip())}, html)
sesion = next(c.value for c in jar if c.name == "JSESSIONID")
open(os.path.join(BASE, "cookie.txt"), "w").write(sesion)
print("Sesión iniciada:", url)
