#!/usr/bin/env bash
# Publica FAME prueba en Cloud Run (el servidor del plan Blaze de Firebase). Se ejecuta en Google Cloud Shell, que ya trae todo.
set -euo pipefail
cd "$(dirname "$0")"
# Siempre en un proyecto propio: nunca toca otros que ya tengas. Se recuerda para que repetir el comando actualice el mismo.
M="$HOME/.fame-proyecto"
if [ -s "$M" ]; then P=$(cat "$M"); else
  P="fame-prueba-$(od -An -N3 -tx1 /dev/urandom | tr -d ' \n')"
  echo "Creo el proyecto $P…"; gcloud projects create "$P" --name="FAME prueba" --quiet
  echo "$P" > "$M"
fi
gcloud config set project "$P" --quiet 2>/dev/null
if [ "$(gcloud billing projects describe "$P" --format='value(billingEnabled)' 2>/dev/null)" != "True" ]; then
  C=$(gcloud billing accounts list --filter=open=true --format='value(name)' 2>/dev/null | head -1)
  if [ -z "$C" ]; then
    echo; echo "Falta activar la prueba gratuita de Google Cloud (pide una tarjeta para comprobar quién eres)."
    echo "Ábrela aquí, y luego vuelve a ejecutar este mismo comando:  https://console.cloud.google.com/freetrial"; exit 1
  fi
  gcloud billing projects link "$P" --billing-account="${C#billingAccounts/}" --quiet >/dev/null
fi
echo "Proyecto: $P. Activo los servicios (1 o 2 minutos)…"
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com iam.googleapis.com --quiet
N=$(gcloud projects describe "$P" --format='value(projectNumber)')
SA="fame-servidor@$P.iam.gserviceaccount.com"  # cuenta sin ningún permiso: si alguien entrara al servidor, no llega a nada más
gcloud iam service-accounts describe "$SA" >/dev/null 2>&1 || gcloud iam service-accounts create fame-servidor --display-name="FAME servidor" --quiet
for i in 1 2 3 4 5 6; do  # la cuenta de construcción tarda en aparecer en un proyecto nuevo
  gcloud projects add-iam-policy-binding "$P" --member="serviceAccount:$N-compute@developer.gserviceaccount.com" --role=roles/run.builder --condition=None --quiet >/dev/null 2>&1 && break
  [ "$i" = 6 ] && { echo "Google todavía no termina de crear el proyecto. Espera 2 minutos y ejecuta otra vez este comando."; exit 1; }
  sleep 10
done
F="$HOME/.fame-codigo"; [ -s "$F" ] || (umask 077; od -An -N18 -tx1 /dev/urandom | tr -d ' \n' > "$F")
H=$(printf %s "$(cat "$F")" | sha256sum | cut -d' ' -f1)
echo "Construyo y publico (unos minutos)…"
publicar() {
  gcloud run deploy fame-prueba --source . --region="$R" --quiet --allow-unauthenticated --service-account="$SA" --cpu="$1" --memory=16Gi --concurrency=20 \
    --min-instances=0 --max-instances=1 --timeout=300 --cpu-boost --cpu-throttling --execution-environment=gen2 --set-env-vars="CODIGO_SHA256=$H,HILOS=$1"
}
R=${REGION:-us-central1}
publicar 8 || { echo "No se pudo con 8 procesadores (algunas cuentas nuevas tienen límite). Pruebo con 4…"; publicar 4; }
U=$(gcloud run services describe fame-prueba --region="$R" --format='value(status.url)')
echo; echo "LISTO. Copia esta línea completa y pégala en la app (o ábrela en el navegador). No la publiques: quien la tenga usa tu servidor."
echo; echo "$U/#$(cat "$F")"; echo
echo "Para borrarlo todo:  gcloud projects delete $P && rm ~/.fame-proyecto"
