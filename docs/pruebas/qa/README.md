# Pruebas de QA de punta a punta

Scripts usados para el informe de calidad y seguridad. Corren contra una instancia **local** con una base de
datos de QA aparte; nunca contra producción.

1. Base de QA: `docker compose up -d` y luego
   `docker exec phishguard-peru-db-1 psql -U phishguard -d phishguard -c "CREATE DATABASE phishguard_qa;"`
2. Credenciales del administrador de prueba en `docs/pruebas/qa/credenciales-qa.env` (git lo ignora):
   `PANEL_ADMIN_USUARIO=qa_admin` y `PANEL_ADMIN_PASSWORD=<una clave de prueba que cumpla la política>`.
3. Simulador de la Graph API de Meta: `echo {} > medios.json && python graph_mock.py 9099`
4. La aplicación apuntando al simulador (en otra terminal, desde la raíz del proyecto):

   ```bash
   set -a && . docs/pruebas/qa/credenciales-qa.env && set +a
   DB_URL=jdbc:postgresql://localhost:5433/phishguard_qa WHATSAPP_APP_SECRET=qa-secret-local \
   WHATSAPP_ACCESS_TOKEN=qa-token-local WHATSAPP_PHONE_NUMBER_ID=100000000000001 \
   WHATSAPP_GRAPH_HOST=http://localhost:9099 WHATSAPP_VERIFY_TOKEN=qa-verify WHATSAPP_TEST_RECIPIENTS= \
   ./mvnw spring-boot:run
   ```

5. Pruebas:
   - Bot: `java docs/pruebas/GenerarCasosPrueba.java docs/pruebas/casos` y luego
     `python docs/pruebas/qa/e2e_bot.py docs/pruebas` (`QA_SOLO_IMG=1` repite solo las imágenes, una por una).
   - Panel: `python sesion_qa.py` (activa el 2FA del administrador de QA) y luego `python panel_qa.py`.
   - Inyección SQL: `bash sqlmap_run.sh` (requiere `pip install sqlmap` y haber corrido `sesion_qa.py`).

El OCR es el real (OCR.space): si responde `E571` está saturado; espera unos minutos y repite.
