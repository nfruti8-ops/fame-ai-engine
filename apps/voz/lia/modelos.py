"""Descarga explícita en el host. El servicio aislado solo verifica y lee."""

import hashlib
import json
import sys
import tempfile
import urllib.request
from pathlib import Path


def correcto(f, dato):
    if not f.is_file() or f.stat().st_size != dato["size"]:
        return False
    with f.open("rb") as archivo:
        return hashlib.file_digest(archivo, "sha256").hexdigest() == dato["sha256"]


def verificar(base, descargar=False):
    for nombre, dato in json.loads(Path(__file__).with_suffix(".json").read_text()).items():
        f = base / nombre
        if correcto(f, dato):
            continue
        if not descargar:
            raise ValueError(f"Falta o no coincide {nombre}")
        f.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=f.parent) as d:
            temp = Path(d) / "parte"
            with urllib.request.urlopen(dato["url"], timeout=120) as r, temp.open("wb") as out:
                while chunk := r.read(1024 * 1024):
                    if out.tell() + len(chunk) > dato["size"]:
                        raise ValueError(nombre)
                    out.write(chunk)
            if not correcto(temp, dato):
                raise ValueError(f"Huella incorrecta en {nombre}")
            temp.replace(f)
        print(nombre, "verificado")


if __name__ == "__main__":
    verificar(Path(sys.argv[1]), descargar=True)
