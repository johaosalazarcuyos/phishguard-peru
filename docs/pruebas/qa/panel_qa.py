"""Pruebas funcionales del panel LOCAL: navega como administrador y como auditor. Resultado en resultados_panel.json."""
import base64, hashlib, hmac, http.cookiejar, json, os, re, struct, time, urllib.error, urllib.parse, urllib.request

BASE = os.path.dirname(os.path.abspath(__file__))
APP = "http://localhost:8080"
cred = dict(l.strip().split("=", 1) for l in open(os.path.join(BASE, "credenciales-qa.env")) if "=" in l)
res = []


class NoRedir(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *a, **k):
        return None


def cliente():
    jar = http.cookiejar.CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


def req(op, path, data=None, html=None):
    if data is not None:
        data = dict(data)
        data["_csrf"] = re.search(r'name="_csrf" value="([^"]+)"', html).group(1)
        data = urllib.parse.urlencode(data).encode()
    try:
        with op.open(APP + path, data, timeout=20) as r:
            return r.status, r.geturl(), r.read().decode()
    except urllib.error.HTTPError as e:
        return e.code, path, ""


def totp(secreto, desfase=0):
    s = secreto.replace(" ", "").upper()
    clave = base64.b32decode(s + "=" * (-len(s) % 8))
    h = hmac.new(clave, struct.pack(">Q", int(time.time()) // 30 + desfase), hashlib.sha1).digest()
    o = h[-1] & 15
    return "%06d" % ((struct.unpack(">I", h[o:o + 4])[0] & 0x7FFFFFFF) % 1000000)


def caso(cid, hu, titulo, ok, detalle=""):
    res.append({"id": cid, "hu": hu, "titulo": titulo, "ok": bool(ok), "detalle": detalle})
    print(("PASA " if ok else "FALLA ") + cid + " " + titulo, detalle)


# --- Sin sesión
a = cliente()
st, url, html = req(a, "/panel/historial")
caso("P01", "HU-18", "Sin sesión, /panel redirige al login", url.endswith("/panel/login"), url)
st, url, html = req(a, "/panel/login")
st, url, html = req(a, "/panel/login", {"usuario": cred["PANEL_ADMIN_USUARIO"], "password": "Incorrecta-999"}, html)
caso("P02", "HU-18", "Contraseña incorrecta no entra", "/panel/login" in url and "error" in url, url)

# --- Administrador: contraseña + TOTP
st, url, html = req(a, "/panel/login")
st, url, html = req(a, "/panel/login", {"usuario": cred["PANEL_ADMIN_USUARIO"], "password": cred["PANEL_ADMIN_PASSWORD"]}, html)
caso("P03", "HU-18", "Contraseña correcta pide el segundo factor", url.endswith("/panel/2fa"), url)
st, url2, _ = req(a, "/panel/historial")
caso("P04", "HU-18", "Sin el código TOTP no se ve el historial", not url2.endswith("/panel/historial") or st != 200, url2)
st, url, html2 = req(a, "/panel/2fa", {"codigo": "000000"}, html)
caso("P05", "HU-18", "Código TOTP incorrecto rechazado", "incorrecto" in html2.lower() or url.endswith("/panel/2fa"), url)
secreto = open(os.path.join(BASE, "totp-qa.txt")).read().strip()
st, url, html = req(a, "/panel/2fa")
st, url, html = req(a, "/panel/2fa", {"codigo": totp(secreto, 1)}, html)  # siguiente ventana: el actual ya pudo usarse
if not url.endswith("/panel"):
    time.sleep(31)
    st, url, html = req(a, "/panel/2fa")
    st, url, html = req(a, "/panel/2fa", {"codigo": totp(secreto)}, html)
caso("P06", "HU-18", "Código TOTP correcto entra al panel", url.endswith("/panel"), url)

st, url, html = req(a, "/panel/historial")
n = len(re.findall(r"P[GM]-\d{6}", html))
caso("P07", "HU-11", "Historial lista lo recibido por el bot", st == 200 and n > 0, f"{n} códigos en la página")
st, url, html = req(a, "/panel/historial?tipo=COMPROBANTE")
caso("P08", "HU-11", "Filtro por tipo comprobante", st == 200 and "PG-" in html and "PM-" not in re.sub(r"<option.*?</option>", "", html), "")
st, url, html = req(a, "/panel/historial?q=PG-000001")
caso("P09", "HU-11", "Búsqueda por código", st == 200 and "PG-000001" in html, "")
pg = re.search(r'/panel/historial/comprobantes/(\d+)', req(a, "/panel/historial?tipo=COMPROBANTE")[2])
st, url, html = req(a, f"/panel/historial/comprobantes/{pg.group(1)}") if pg else (0, "", "")
caso("P10", "HU-12", "Detalle trazable de un comprobante", st == 200 and "PG-" in html, url)
st, url, html = req(a, "/panel/historial/comprobantes/999999")
caso("P11", "HU-12", "Detalle inexistente responde 404", st == 404, str(st))
st, url, html = req(a, "/panel/lista-blanca?probar=https://www.sunat.gob.pe/x")
caso("P12", "HU-13", "Probar un dominio contra la lista blanca", st == 200 and "SUNAT" in html, "")
st, url, html = req(a, "/panel/lista-blanca")
st, url, html = req(a, "/panel/lista-blanca", {"entidad": "Banco QA", "dominio": "bancoqa.com.pe", "palabrasClave": "bancoqa",
                                             "fuente": "https://bancoqa.com.pe/oficial"}, html)
caso("P13", "HU-13", "Registrar un dominio oficial", st == 200 and "bancoqa.com.pe" in html, url)
st, url, html = req(a, "/panel/usuarios")
st, url, html = req(a, "/panel/usuarios", {"usuario": "auditor_qa", "nombre": "Auditor QA", "telefono": "", "rol": "AUDITOR"}, html)
temporal = re.search(r'class="temporal">([^<]+)<', html)
caso("P14", "HU-18", "Crear usuario muestra la contraseña temporal una vez", st == 200 and temporal is not None, "")
st, url, html = req(a, "/panel/usuarios")
caso("P15", "HU-18", "La contraseña temporal no se vuelve a mostrar", temporal and temporal.group(1) not in html, "")
st, url, html = req(a, "/panel/auditoria?categoria=USUARIOS")
caso("P16", "HU-14", "La auditoría registra la creación del usuario", st == 200 and "auditor_qa" in html, "")

# --- Auditor: primer ingreso con contraseña temporal
b = cliente()
st, url, html = req(b, "/panel/login")
st, url, html = req(b, "/panel/login", {"usuario": "auditor_qa", "password": temporal.group(1)}, html)
caso("P17", "HU-18", "Con contraseña temporal pide cambiarla", url.endswith("/panel/2fa/contrasena"), url)
nueva = "Auditoria-Segura-" + str(int(time.time()))[-5:]
st, url, html = req(b, "/panel/2fa/contrasena", {"password": nueva, "confirmacion": nueva}, html)
caso("P18", "HU-18", "Tras cambiarla pide activar el 2FA", url.endswith("/panel/2fa/activar"), url)
sec = re.search(r'class="secreto">([^<]+)<', html).group(1)
st, url, html = req(b, "/panel/2fa/activar", {"codigo": totp(sec)}, html)
caso("P19", "HU-18", "Activa el 2FA y entra", url.endswith("/panel"), url)
st, url, html = req(b, "/panel/historial")
caso("P20", "HU-18", "El auditor puede consultar el historial", st == 200, str(st))
st, url, html = req(b, "/panel/usuarios")
caso("P21", "HU-18", "El auditor no puede gestionar usuarios (403)", st == 403, str(st))
st, url, html = req(b, "/panel/lista-blanca")
st2, _, _ = req(b, "/panel/lista-blanca", {"entidad": "X", "dominio": "x-qa.pe", "fuente": "https://x-qa.pe"}, html)
caso("P22", "HU-13", "El auditor no puede cambiar la lista blanca (403)", st2 == 403, str(st2))

# --- El administrador desactiva al auditor: su sesión se cierra al instante
st, url, html = req(a, "/panel/usuarios")
uid = re.search(r'/panel/usuarios/(\d+)/desactivar', html.split("auditor_qa", 1)[1]).group(1)
st, url, html = req(a, f"/panel/usuarios/{uid}/desactivar", {}, html)
st, url, html = req(b, "/panel/historial")
caso("P23", "HU-18", "Desactivar cierra la sesión abierta del usuario", "/panel/login" in url, url)

# --- CSRF
st, url, html = req(a, "/panel/usuarios")
try:
    with a.open(APP + "/panel/usuarios", urllib.parse.urlencode({"usuario": "sin_csrf", "nombre": "Sin CSRF", "rol": "AUDITOR"}).encode(), timeout=20) as r:
        st = r.status
except urllib.error.HTTPError as e:
    st = e.code
caso("P24", "HU-18", "Formulario sin token CSRF rechazado (403)", st == 403, str(st))

json.dump(res, open(os.path.join(BASE, "resultados_panel.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(sum(r["ok"] for r in res), "/", len(res), "casos del panel pasan")
