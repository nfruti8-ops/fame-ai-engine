#!/usr/bin/env bash
# Crea en Oracle Cloud la máquina gratuita de FAME: red, puerto 8085 y servidor. Se pega en Cloud Shell, que ya trae tu sesión. Guía: docs/ORACLE.md
# Se puede repetir: usa lo que ya exista y nunca borra nada. Solo pide lo que entra en «Always Free» (2 OCPU y 12 GB Ampere).
set -euo pipefail
export SUPPRESS_LABEL_WARNING=True OCI_CLI_SUPPRESS_FILE_PERMISSIONS_WARNING=True
T=${OCI_TENANCY:?Abre esto en Cloud Shell de Oracle} FORMA=VM.Standard.A1.Flex N=fame INTENTOS=${INTENTOS:-15} PAUSA=${PAUSA:-60}
uno() { local v; v=$(oci "$@" --raw-output 2> >(grep -v "empty result" >&2)) || return 1; [ "$v" = null ] && v=; printf %s "$v"; }  # vacío si no hay
fin() {
  local ip; for _ in $(seq 20); do ip=$(uno compute instance list-vnics --instance-id "$1" --query 'data[0]."public-ip"' || true); [ -n "$ip" ] && break; sleep "$((PAUSA / 10))"; done
  echo; [ -n "$ip" ] || { echo "El servidor existe, pero aún no tiene dirección. Vuelve a pegar el mismo renglón en un minuto."; exit 1; }
  echo "=============================="; echo "  LISTO. Mándale esto a Claude:"; echo "  $ip"; echo "=============================="
  echo "Se está instalando solo; tarda de 15 a 20 minutos. Ya puedes cerrar esta página."; exit 0
}
echo "1/4  Reviso qué hay en tu cuenta"
VIVAS="data[?\"lifecycle-state\"!='TERMINATED' && \"lifecycle-state\"!='TERMINATING']"
ya=$(uno compute instance list --compartment-id "$T" --all --query "$VIVAS | [?\"display-name\"=='$N'] | [0].id")
[ -z "$ya" ] || fin "$ya"
otras=$(uno compute instance list --compartment-id "$T" --all --query "$VIVAS | length([?shape=='$FORMA'])")
[ "${otras:-0}" = 0 ] || { echo "Ya tienes otra máquina Ampere. Con dos podrías pasarte de lo gratis, así que no creé nada."; exit 1; }

echo "2/4  Preparo la red"
red=$(uno network vcn list --compartment-id "$T" --all --query "data[?\"display-name\"=='$N' && \"lifecycle-state\"=='AVAILABLE'] | [0].id")
[ -n "$red" ] || red=$(uno network vcn create --compartment-id "$T" --display-name "$N" --cidr-block 10.0.0.0/16 --wait-for-state AVAILABLE --query data.id)
salida=$(uno network internet-gateway list --compartment-id "$T" --vcn-id "$red" --all --query 'data[0].id')
[ -n "$salida" ] || salida=$(uno network internet-gateway create --compartment-id "$T" --vcn-id "$red" --display-name "$N" --is-enabled true --wait-for-state AVAILABLE --query data.id)
rutas=$(uno network vcn get --vcn-id "$red" --query 'data."default-route-table-id"'); reglas=$(uno network vcn get --vcn-id "$red" --query 'data."default-security-list-id"')
oci network route-table update --rt-id "$rutas" --force --route-rules "[{\"destination\":\"0.0.0.0/0\",\"destinationType\":\"CIDR_BLOCK\",\"networkEntityId\":\"$salida\"}]" >/dev/null
# Solo entra el puerto del servidor; ni siquiera se deja abierto el de administración.
oci network security-list update --security-list-id "$reglas" --force --ingress-security-rules '[{"source":"0.0.0.0/0","protocol":"6","isStateless":false,"tcpOptions":{"destinationPortRange":{"min":8085,"max":8085}}}]' --egress-security-rules '[{"destination":"0.0.0.0/0","protocol":"all","isStateless":false}]' >/dev/null
sub=$(uno network subnet list --compartment-id "$T" --vcn-id "$red" --all --query "data[?\"lifecycle-state\"=='AVAILABLE'] | [0].id")
[ -n "$sub" ] || sub=$(uno network subnet create --compartment-id "$T" --vcn-id "$red" --display-name "$N" --cidr-block 10.0.0.0/24 --wait-for-state AVAILABLE --query data.id)

echo "3/4  Busco el sistema"
img=$(uno compute image list --compartment-id "$T" --operating-system "Canonical Ubuntu" --operating-system-version 24.04 --shape "$FORMA" --sort-by TIMECREATED --sort-order DESC --query 'data[0].id')
[ -n "$img" ] || { echo "No encontré Ubuntu 24.04 en tu región. Mándale una captura a Claude."; exit 1; }
zonas=$(oci iam availability-domain list --compartment-id "$T" --query 'data[].name' | tr -d '[]," ' | sed '/^$/d')
datos=$(mktemp); trap 'rm -f "$datos" "$datos.e"' EXIT
printf '#!/bin/bash\ncurl -fsSL --retry 10 --retry-all-errors https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/claude/app-sin-configurar/apps/nube/oracle.sh | bash\n' > "$datos"

echo "4/4  Creo el servidor gratis (2 núcleos, 12 GB)"
for i in $(seq "$INTENTOS"); do
  for z in $zonas; do
    if id=$(oci compute instance launch --compartment-id "$T" --availability-domain "$z" --display-name "$N" --shape "$FORMA" --shape-config '{"ocpus":2,"memoryInGBs":12}' --image-id "$img" --subnet-id "$sub" --assign-public-ip true --user-data-file "$datos" --query data.id --raw-output 2>"$datos.e"); then fin "$id"; fi
    grep -qiE "capacity|TooManyRequests|InternalError" "$datos.e" || { echo "Oracle no me dejó crearlo:"; grep -E '"(code|message)"' "$datos.e" || tail -5 "$datos.e"; echo "Mándale una captura a Claude."; exit 1; }
  done
  [ "$i" = "$INTENTOS" ] || { echo "     Sin lugar por ahora. Vuelvo a intentar en $PAUSA segundos ($i de $INTENTOS). Deja la página abierta."; sleep "$PAUSA"; }
done
echo; echo "Oracle no tiene lugares gratis en este momento. No se creó el servidor ni se cobró nada. Pega el mismo renglón más tarde."; exit 1
