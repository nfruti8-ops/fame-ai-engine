#!/usr/bin/env python3
"""Trae un motor de voz desde un enlace, comprueba que llegó entero y lo describe sin ejecutar nada suyo.

    python -I scripts/voz/traer.py bajar  ENLACE NOMBRE [--sha256 HEX]   original, de solo lectura
    python -I scripts/voz/traer.py copiar NOMBRE                         copia de trabajo (la abre si viene comprimida)
    python -I scripts/voz/traer.py ver    NOMBRE                         formatos, arquitectura, dependencias, licencia

Todo queda fuera del repositorio, en $VOCES (por omisión ~/voces): original/, copia/ e informe/.
"""
import argparse
import collections
import hashlib
import html
import json
import os
import pathlib
import pickletools
import re
import shutil
import stat
import struct
import sys
import tarfile
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile

CASA = pathlib.Path(os.environ.get("VOCES", pathlib.Path.home() / "voces"))
MB, GB = 1 << 20, 1 << 30
MAX, MAX_ABIERTO, MAX_ARCHIVOS = 6 * GB, 12 * GB, 50_000


class Falla(Exception):
    pass


# ------------------------------------------------------------------ bajar
def directo(url: str) -> str:
    """Del enlace de «compartir» al del archivo."""
    p = urllib.parse.urlsplit(url.strip())
    q = dict(urllib.parse.parse_qsl(p.query))
    if p.scheme != "https" or not p.hostname:
        raise Falla("El enlace debe empezar con https://")
    if p.hostname in ("drive.google.com", "docs.google.com", "drive.usercontent.google.com"):
        if "/folders/" in p.path:
            raise Falla("Es una carpeta de Drive: comparte el archivo, no la carpeta.")
        m = re.search(r"/d/([\w-]{10,})", p.path)
        ident = m.group(1) if m else q.get("id")
        if not ident:
            raise Falla("No encuentro el archivo en ese enlace de Drive.")
        extra = {"resourcekey": q["resourcekey"]} if "resourcekey" in q else {}
        return "https://drive.usercontent.google.com/download?" + urllib.parse.urlencode({"id": ident, "export": "download", "confirm": "t", **extra})
    if p.hostname in ("www.dropbox.com", "dropbox.com"):
        return urllib.parse.urlunsplit(p._replace(query=urllib.parse.urlencode({**q, "dl": "1"})))
    if p.hostname == "huggingface.co" and "/blob/" in p.path:
        return urllib.parse.urlunsplit(p._replace(path=p.path.replace("/blob/", "/resolve/", 1)))
    return urllib.parse.urlunsplit(p)


class Redirige(urllib.request.HTTPRedirectHandler):
    """Hugging Face publica el sha256 en la primera respuesta, antes de redirigir."""
    sha = None

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if not newurl.startswith("https://"):
            raise Falla("El enlace redirige a un sitio sin cifrar.")
        e = (headers.get("X-Linked-ETag") or "").strip('"')
        if re.fullmatch(r"[0-9a-f]{64}", e):
            self.sha = e
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def abrir(url: str, desde: int):
    r = Redirige()
    cab = {"User-Agent": "Mozilla/5.0", "Accept-Encoding": "identity"}
    if desde:
        cab["Range"] = f"bytes={desde}-"
    return urllib.request.build_opener(r).open(urllib.request.Request(url, headers=cab), timeout=60), r.sha


def nombre_de(resp, url: str) -> str:
    n = resp.headers.get_filename() or urllib.parse.unquote(pathlib.PurePosixPath(urllib.parse.urlsplit(url).path).name)
    return re.sub(r"[^\w.\-]+", "_", n.replace("\\", "/").split("/")[-1]).lstrip(".")[:120] or "motor.bin"


def formulario(pagina: str) -> str | None:
    """Drive pregunta antes de bajar archivos que no revisó: el botón trae el enlace."""
    m = re.search(r'<form[^>]*id="download-form"[^>]*action="([^"]+)"', pagina)
    if not m:
        return None
    campos = {k: html.unescape(v) for k, v in re.findall(r'<input type="hidden" name="([^"]+)" value="([^"]*)"', pagina)}
    return html.unescape(m.group(1)) + "?" + urllib.parse.urlencode(campos)


def huella(ruta: pathlib.Path) -> str:
    with ruta.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def carpeta(tipo: str, nombre: str) -> pathlib.Path:
    if not re.fullmatch(r"[a-z0-9][a-z0-9_-]{0,40}", nombre):
        raise Falla("El nombre va en minúsculas, sin espacios.")
    return CASA / tipo / nombre


def bajar(enlace: str, nombre: str, sha: str | None = None, tope: int = MAX) -> dict:
    dest = carpeta("original", nombre)
    if (dest / "ficha.json").exists():
        raise Falla(f"Ya hay un original llamado «{nombre}»; no lo toco. Usa otro nombre.")
    dest.mkdir(parents=True, exist_ok=True)
    url, parte = directo(enlace), dest / "bajando.part"
    marca = dest / "bajando.url"  # solo se continúa si es el mismo enlace
    if parte.exists() and (not marca.exists() or marca.read_text() != url):
        parte.unlink()
    marca.write_text(url)
    archivo = total = publicado = None
    for intento in range(8):
        ya = parte.stat().st_size if parte.exists() else 0
        if total and ya == total:
            break
        try:
            resp, h = abrir(url, ya)
            with resp:
                publicado = h or publicado
                if resp.headers.get_content_type() == "text/html":
                    pagina = resp.read(2 * MB).decode("utf8", "replace")
                    if "Too many users have viewed or downloaded" in pagina:
                        raise Falla("Drive bloqueó el archivo por demasiadas descargas. Haz una copia en tu Drive y comparte la copia.")
                    sig = formulario(pagina)
                    if sig and sig != url:
                        url = sig
                        continue
                    raise Falla("El enlace abre una página y no el archivo. Revisa que esté compartido como «cualquier persona con el enlace».")
                if ya and resp.status != 206:
                    ya = 0
                largo = resp.headers.get("Content-Length")
                total = ya + int(largo) if largo else None
                if (total or 0) > tope:
                    raise Falla(f"Pesa {total / GB:.1f} GB; el tope es {tope / GB:.0f} GB.")
                if (total or 0) - ya > shutil.disk_usage(dest).free - 2 * GB:
                    raise Falla("No cabe en el disco.")
                archivo = archivo or nombre_de(resp, url)
                t = time.time()
                with parte.open("ab" if ya else "wb") as f:
                    while b := resp.read(4 * MB):
                        ya += len(b)
                        if ya > tope:
                            raise Falla("Pasó del tope de tamaño.")
                        f.write(b)
                        if time.time() - t > 10:
                            t = time.time()
                            print(f"  {ya / MB:.0f} MB" + (f" de {total / MB:.0f}" if total else ""), flush=True)
            if total is None:  # el sitio no dijo cuánto pesa
                total = ya
        except urllib.error.HTTPError as e:
            if e.code < 500 and e.code not in (408, 416, 429):
                raise Falla(f"El sitio respondió {e.code}: el enlace no existe, venció o no es público.") from e
            if e.code == 416:
                parte.unlink(missing_ok=True)
        except (OSError, urllib.error.URLError) as e:
            print(f"  se cortó ({type(e).__name__}); continúo", flush=True)
        if total and parte.exists() and parte.stat().st_size == total:
            break
        time.sleep(min(2 ** intento, 20))
    else:
        raise Falla("No se pudo completar después de 8 intentos. Vuelve a correrlo: continúa donde se quedó.")
    h = huella(parte)
    for quien, espera in (("que me diste", sha and sha.lower()), ("que publica el sitio", publicado)):
        if espera and espera != h:
            raise Falla(f"La huella no coincide con la {quien}: {h}. El archivo llegó dañado o es otro.")
    final = dest / archivo
    parte.rename(final)
    marca.unlink()
    danio = entero(final)
    ficha = {"archivo": archivo, "bytes": total, "sha256": h, "comparada_con": "la tuya" if sha else "la del sitio" if publicado else None, "danio": danio}
    (dest / "ficha.json").write_text(json.dumps(ficha, ensure_ascii=False, indent=1))
    for x in (final, dest / "ficha.json"):
        x.chmod(0o444)
    return ficha


def entero(ruta: pathlib.Path) -> str | None:
    """Lee el comprimido completo; None si está bien."""
    try:
        if zipfile.is_zipfile(ruta):
            with zipfile.ZipFile(ruta) as z:
                malo = z.testzip()
                return f"dañado: {malo}" if malo else None
        if tarfile.is_tarfile(ruta):
            with tarfile.open(ruta) as t:
                for m in t:
                    if m.isfile():
                        f = t.extractfile(m)
                        while f.read(4 * MB):
                            pass
    except Exception as e:  # noqa: BLE001  un comprimido roto falla de muchas formas
        return f"no se puede leer: {type(e).__name__}: {str(e)[:120]}"
    return None


# ------------------------------------------------------------------ copiar
def revisa_original(nombre: str) -> tuple[pathlib.Path, dict]:
    d = carpeta("original", nombre)
    if not (d / "ficha.json").exists():
        raise Falla(f"No hay un original llamado «{nombre}».")
    f = json.loads((d / "ficha.json").read_text())
    if huella(d / f["archivo"]) != f["sha256"]:
        raise Falla("El original cambió desde que se bajó.")
    return d / f["archivo"], f


def copiar(nombre: str) -> pathlib.Path:
    orig, ficha = revisa_original(nombre)
    if ficha["danio"]:
        raise Falla(f"El original está {ficha['danio']}")
    dest = carpeta("copia", nombre)
    if dest.exists():
        raise Falla("Ya hay una copia de trabajo.")
    tmp = dest.with_name(dest.name + ".tmp")
    shutil.rmtree(tmp, ignore_errors=True)
    tmp.mkdir(parents=True)
    # un .pt, .npz, .whl o .apk también es zip, pero se usa cerrado
    es_zip = orig.suffix.lower() == ".zip" and zipfile.is_zipfile(orig)
    if es_zip:
        with zipfile.ZipFile(orig) as z:
            infos = z.infolist()
            cabe(sum(i.file_size for i in infos), len(infos), tmp)
            for i in infos:
                if stat.S_ISLNK(i.external_attr >> 16):
                    raise Falla(f"Trae un acceso directo: {i.filename}")
                dentro(tmp, i.filename)
            z.extractall(tmp)
    elif re.search(r"\.(tar|tgz|tbz2|txz|tar\.\w+)$", orig.name.lower()) and tarfile.is_tarfile(orig):
        with tarfile.open(orig) as t:
            ms = t.getmembers()
            cabe(sum(m.size for m in ms), len(ms), tmp)
            try:
                t.extractall(tmp, filter="data")
            except tarfile.FilterError as e:
                raise Falla(f"Intenta escribir fuera de su carpeta: {e}") from e
    else:
        cabe(orig.stat().st_size, 1, tmp)
        shutil.copyfile(orig, tmp / orig.name)
    for r in tmp.rglob("*"):  # nada queda ejecutable hasta revisarlo
        if r.is_file():
            r.chmod(0o644)
    tmp.rename(dest)
    return dest


def cabe(tam: int, n: int, donde: pathlib.Path) -> None:
    if n > MAX_ARCHIVOS or tam > MAX_ABIERTO or tam > shutil.disk_usage(donde).free - 2 * GB:
        raise Falla(f"Abierto ocupa {tam / GB:.1f} GB en {n} archivos: no cabe o es sospechoso.")


def dentro(base: pathlib.Path, nombre: str) -> None:
    if not (base / nombre).resolve().is_relative_to(base.resolve()):
        raise Falla(f"Intenta escribir fuera de su carpeta: {nombre}")


# ------------------------------------------------------------------ ver
def gguf(r: pathlib.Path) -> dict:
    with r.open("rb") as f:
        _, ver, tensores, claves = struct.unpack("<4sIQQ", f.read(24))
        tam = {0: "B", 1: "b", 2: "H", 3: "h", 4: "I", 5: "i", 6: "f", 7: "?", 10: "Q", 11: "q", 12: "d"}

        def texto():
            return f.read(min(struct.unpack("<Q", f.read(8))[0], 10 * MB)).decode("utf8", "replace")

        def valor(t):
            if t == 8:
                return texto()
            if t == 9:
                sub, n = struct.unpack("<IQ", f.read(12))
                if n > 5_000_000:
                    raise ValueError("lista enorme")
                for _ in range(n):
                    valor(sub)
                return f"[{n}]"
            return struct.unpack("<" + tam[t], f.read(struct.calcsize(tam[t])))[0]
        datos = {}
        for _ in range(min(claves, 2000)):
            k = texto()
            datos[k] = valor(struct.unpack("<I", f.read(4))[0])
    return {"version": ver, "tensores": tensores, **{k: v for k, v in datos.items() if re.match(r"general\.|.*(sample_rate|context_length)", k) and len(str(v)) < 200}}


def safetensors(r: pathlib.Path) -> dict:
    with r.open("rb") as f:
        n = struct.unpack("<Q", f.read(8))[0]
        if n > 100 * MB:
            raise ValueError("encabezado enorme")
        d = json.loads(f.read(n))
    meta = d.pop("__metadata__", {})
    par = 0
    for t in d.values():
        x = 1
        for s in t["shape"]:
            x *= s
        par += x
    return {"tensores": len(d), "parametros_millones": round(par / 1e6, 1), "tipos": dict(collections.Counter(t["dtype"] for t in d.values())), "capas": dict(collections.Counter(".".join(k.split(".")[:2]) for k in d).most_common(12)), "meta": {k: str(v)[:120] for k, v in list(meta.items())[:8]}}


SEGURO = re.compile(r"^(torch|numpy|collections|_codecs|__builtin__ (set|dict|list|int|float|complex|bytearray|object)$|builtins (set|dict|list|int|float|complex|bytearray|object)$)")


def pickle_de(r: pathlib.Path) -> dict:
    """Un .pt/.pth/.ckpt puede ejecutar código al cargarse. Aquí solo se leen los nombres de lo que llamaría."""
    trozos = []
    if zipfile.is_zipfile(r):
        with zipfile.ZipFile(r) as z:
            trozos = [z.read(i) for i in z.infolist() if i.filename.endswith(".pkl") and i.file_size < 200 * MB]
            script = any("/code/" in i.filename for i in z.infolist())
    else:
        script = False
        with r.open("rb") as f:
            trozos = [f.read(200 * MB)]
    llama, pila = set(), []
    for t in trozos:
        for op, arg, _ in pickletools.genops(t):
            if op.name == "GLOBAL":
                llama.add(arg)
            elif op.name == "STACK_GLOBAL":
                llama.add(" ".join(pila[-2:]))
            elif isinstance(arg, str):
                pila = (pila + [arg])[-2:]
    return {"torchscript": script, "llama_a": sorted(llama)[:40], "raro": sorted(x for x in llama if not SEGURO.match(x))}


def elf(b: bytes) -> str:
    return {0x3E: "x86_64", 0xB7: "arm64", 0x28: "arm 32", 0x03: "x86 32"}.get(struct.unpack_from("<H", b, 18)[0], "otra") if len(b) > 20 else "?"


def tipo(r: pathlib.Path) -> str:
    with r.open("rb") as f:
        b = f.read(16)
    e = r.suffix.lower()
    if b[:4] == b"GGUF":
        return "gguf"
    if b[:4] == b"\x7fELF":
        return "programa linux/android"
    if b[:2] == b"MZ":
        return "programa windows"
    if b[4:8] == b"TFL3":
        return "tflite"
    if e == ".safetensors":
        return "safetensors"
    if e in (".pt", ".pth", ".ckpt", ".pkl", ".pickle") or (e == ".bin" and (b[:2] == b"\x80\x02" or b[:4] == b"PK\x03\x04")):
        return "pytorch"
    return {".onnx": "onnx", ".apk": "apk", ".aar": "aar", ".whl": "paquete python", ".py": "python", ".wav": "audio", ".mp3": "audio", ".flac": "audio", ".ogg": "audio", ".dylib": "programa mac"}.get(e, e.lstrip(".") or "sin extensión")


def ver(nombre: str) -> dict:
    base = carpeta("copia", nombre)
    if not base.is_dir():
        raise Falla("Primero haz la copia de trabajo.")
    _, ficha = revisa_original(nombre)
    por, modelos, programas, deps, lic, conf, importa = collections.defaultdict(lambda: [0, 0]), {}, {}, {}, {}, {}, collections.Counter()
    for r in sorted(x for x in base.rglob("*") if x.is_file() and not x.is_symlink()):
        rel, t, n = str(r.relative_to(base)), tipo(r), r.stat().st_size
        por[t][0] += 1
        por[t][1] += n
        try:
            if t in ("gguf", "safetensors", "pytorch"):
                modelos[rel] = {"tipo": t, "MB": round(n / MB, 1), **{"gguf": gguf, "safetensors": safetensors, "pytorch": pickle_de}[t](r)}
            elif t in ("onnx", "tflite"):
                modelos[rel] = {"tipo": t, "MB": round(n / MB, 1)}
            elif t.startswith("programa linux"):
                with r.open("rb") as f:
                    programas[rel] = elf(f.read(24))
            elif t.startswith("programa"):
                programas[rel] = t
            elif t in ("apk", "aar"):
                with zipfile.ZipFile(r) as z:
                    programas[rel] = sorted(i for i in z.namelist() if i.endswith(".so"))[:60]
            elif t == "python" and n < 2 * MB:
                importa.update({m.split(".")[0] for m in re.findall(r"^\s*(?:from|import)\s+([\w.]+)", r.read_text("utf8", "replace"), re.M)})
        except Exception as e:  # noqa: BLE001  un archivo raro no detiene el informe
            modelos[rel] = {"tipo": t, "MB": round(n / MB, 1), "no_se_pudo_leer": f"{type(e).__name__}: {str(e)[:100]}"}
        b = r.name.lower()
        if n < MB and re.fullmatch(r"(requirements.*\.txt|pyproject\.toml|setup\.(py|cfg)|environment\.ya?ml|package\.json|cargo\.toml|cmakelists\.txt|dockerfile)", b):
            deps[rel] = r.read_text("utf8", "replace")[:3000]
        elif n < MB and re.match(r"(licen[sc]e|copying|notice)", b):
            lic[rel] = " ".join(r.read_text("utf8", "replace")[:300].split())
        elif n < MB and re.fullmatch(r"(config|model_index|hparams|.*config.*)\.(json|ya?ml)", b):
            conf[rel] = r.read_text("utf8", "replace")[:1500]
    inf = {"nombre": nombre, "original": ficha, "archivos": {k: {"cuantos": v[0], "MB": round(v[1] / MB, 1)} for k, v in sorted(por.items(), key=lambda x: -x[1][1])}, "modelos": modelos, "programas": programas, "dependencias": deps, "importa": [k for k, _ in importa.most_common(40)], "configuracion": conf, "licencias": lic}
    s = CASA / "informe"
    s.mkdir(parents=True, exist_ok=True)
    (s / f"{nombre}.json").write_text(json.dumps(inf, ensure_ascii=False, indent=1, default=str))
    return inf


def main() -> int:
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    s = a.add_subparsers(dest="que", required=True)
    b = s.add_parser("bajar")
    b.add_argument("enlace")
    b.add_argument("nombre")
    b.add_argument("--sha256")
    for x in ("copiar", "ver"):
        s.add_parser(x).add_argument("nombre")
    o = a.parse_args()
    try:
        r = bajar(o.enlace, o.nombre, o.sha256) if o.que == "bajar" else copiar(o.nombre) if o.que == "copiar" else ver(o.nombre)
    except Falla as e:
        print(f"No se pudo: {e}", file=sys.stderr)
        return 1
    print(json.dumps(r, ensure_ascii=False, indent=1, default=str))
    return 0


if __name__ == "__main__":
    sys.exit(main())
