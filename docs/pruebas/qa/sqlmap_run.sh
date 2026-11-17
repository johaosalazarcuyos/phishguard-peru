#!/usr/bin/env bash
# Inyección SQL con sqlmap contra la instancia LOCAL (http://localhost:8080). Nivel 3, riesgo 2.
QA="$(cd "$(dirname "$0")" && pwd)"
OUT="$QA/sec/sqlmap"; mkdir -p "$OUT"
APP=http://localhost:8080
COOKIE="JSESSIONID=$(cat "$QA/cookie.txt")"
COMUN=(--batch --level=3 --risk=2 --threads=4 --output-dir="$OUT" --flush-session --disable-coloring)

run() {  # nombre, args...
  local n=$1; shift
  echo "=== $n" ; sqlmap "${COMUN[@]}" "$@" < /dev/null > "$OUT/$n.log" 2>&1
  grep -E "is vulnerable|injectable|all tested parameters do not appear|not injectable|WARNING.*heuristic|CRITICAL" "$OUT/$n.log" | sort -u | head -12
}

run historial  -u "$APP/panel/historial?q=yape&tipo=COMPROBANTE&nivel=ALTO&desde=2026-11-01&hasta=2026-11-06&pagina=0" --cookie="$COOKIE"
run listablanca -u "$APP/panel/lista-blanca?q=sunat&estado=ACTIVOS&probar=sunat.gob.pe" --cookie="$COOKIE"
run auditoria  -u "$APP/panel/auditoria?categoria=USUARIOS&pagina=0" --cookie="$COOKIE"
run detalle    -u "$APP/panel/historial/comprobantes/1*" --cookie="$COOKIE"
run webhook    -u "$APP/webhook/whatsapp?hub.mode=subscribe&hub.verify_token=x&hub.challenge=123"
run login      -u "$APP/panel/login" --data="usuario=qa_prueba&password=Clave-Prueba-123&_csrf=x" \
               --csrf-token=_csrf --csrf-url="$APP/panel/login" -p "usuario,password"
run recuperar  -u "$APP/panel/recuperar" --data="usuario=qa_prueba&_csrf=x" \
               --csrf-token=_csrf --csrf-url="$APP/panel/recuperar" -p usuario
echo FIN
