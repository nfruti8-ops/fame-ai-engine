"""Herramienta que trae los motores de voz: enlaces, copias y revisión sin ejecutar nada."""
import importlib.util
import io
import json
import os
import pathlib
import pickle
import struct
import tarfile
import zipfile

import pytest

_s = importlib.util.spec_from_file_location("traer", pathlib.Path(__file__).parents[2] / "scripts/voz/traer.py")
T = importlib.util.module_from_spec(_s)
_s.loader.exec_module(T)


@pytest.fixture(autouse=True)
def casa(tmp_path, monkeypatch):
    monkeypatch.setattr(T, "CASA", tmp_path)
    return tmp_path


def original(casa, archivo, datos):
    d = casa / "original" / "m"
    d.mkdir(parents=True)
    (d / archivo).write_bytes(datos)
    (d / "ficha.json").write_text(json.dumps({"archivo": archivo, "sha256": T.huella(d / archivo), "danio": T.entero(d / archivo)}))
    return d / archivo


def hazip(**que):
    b = io.BytesIO()
    with zipfile.ZipFile(b, "w") as z:
        for k, v in que.items():
            z.writestr(k.replace("__", "/"), v)
    return b.getvalue()


def test_enlaces():
    assert "id=1abcdefghijk" in T.directo("https://drive.google.com/file/d/1abcdefghijk/view?usp=drivesdk")
    assert "id=1abcdefghijk" in T.directo("https://drive.google.com/open?id=1abcdefghijk")
    d = T.directo("https://www.dropbox.com/scl/fi/x/m.zip?rlkey=k&dl=0")
    assert "dl=1" in d and "rlkey=k" in d and "dl=0" not in d
    assert "/resolve/main/" in T.directo("https://huggingface.co/a/b/blob/main/m.onnx")
    for malo in ("http://a.com/x", "file:///etc/passwd", "https://drive.google.com/drive/folders/1abcdefghijk"):
        with pytest.raises(T.Falla):
            T.directo(malo)


def test_boton_de_drive():
    p = '<form id="download-form" action="https://drive.usercontent.google.com/download" method="get"><input type="hidden" name="id" value="z"><input type="hidden" name="uuid" value="u&amp;1"></form>'
    assert T.formulario(p) == "https://drive.usercontent.google.com/download?id=z&uuid=u%261"
    assert T.formulario("<html>no</html>") is None


@pytest.mark.parametrize("n", ["../x", "/etc", "a b", ""])
def test_nombre_malo(n):
    with pytest.raises(T.Falla):
        T.carpeta("original", n)


def test_copia_sin_tocar_original(casa):
    o = original(casa, "m.zip", hazip(README="hola", modelo__run_py="import torch\nfrom numpy import x\n", **{"LICENSE": "MIT License"}))
    antes = T.huella(o)
    c = T.copiar("m")
    (c / "README").write_text("cambiado")
    assert T.huella(o) == antes and T.ver("m")["licencias"]["LICENSE"] == "MIT License"
    with pytest.raises(T.Falla):
        T.copiar("m")


def test_original_cambiado(casa):
    o = original(casa, "m.zip", hazip(a="1"))
    o.write_bytes(hazip(a="2"))
    with pytest.raises(T.Falla, match="cambió"):
        T.copiar("m")


def test_zip_que_se_sale(casa):
    original(casa, "m.zip", hazip(**{"../../fuera.txt": "x"}))
    with pytest.raises(T.Falla, match="fuera"):
        T.copiar("m")
    assert not (casa / "copia" / "m").exists()


def test_tar_que_se_sale(casa):
    b = io.BytesIO()
    with tarfile.open(fileobj=b, mode="w:gz") as t:
        i = tarfile.TarInfo("../../fuera.txt")
        i.size = 1
        t.addfile(i, io.BytesIO(b"x"))
    original(casa, "m.tar.gz", b.getvalue())
    with pytest.raises(T.Falla, match="fuera"):
        T.copiar("m")
    assert not list(casa.rglob("fuera.txt"))


def test_zip_dañado(casa):
    b = bytearray(hazip(a="hola mundo" * 50))
    b[60] ^= 0xFF
    original(casa, "m.zip", bytes(b))
    with pytest.raises(T.Falla, match="dañado|no se puede leer"):
        T.copiar("m")


class Malo:
    def __reduce__(self):
        return os.system, ("touch PICADO",)


def test_pickle_se_mira_sin_ejecutar(casa, monkeypatch):
    monkeypatch.chdir(casa)
    original(casa, "m.zip", hazip(**{"a.pt": hazip(**{"a/data.pkl": pickle.dumps(Malo())}), "b.pt": hazip(**{"b/data.pkl": pickle.dumps({"x": [1]})})}))
    T.copiar("m")
    m = T.ver("m")["modelos"]
    assert any("system" in x for x in m["a.pt"]["raro"]) and m["b.pt"]["raro"] == [] and not (casa / "PICADO").exists()


def test_safetensors_y_programas(casa):
    h = json.dumps({"enc.w": {"dtype": "F16", "shape": [2, 3], "data_offsets": [0, 12]}}).encode()
    original(casa, "m.zip", hazip(**{"m.safetensors": struct.pack("<Q", len(h)) + h + b"0" * 12, "libx.so": b"\x7fELF" + b"\0" * 14 + b"\xb7\0" + b"\0" * 20}))
    T.copiar("m")
    i = T.ver("m")
    assert i["modelos"]["m.safetensors"]["tipos"] == {"F16": 1} and i["programas"]["libx.so"] == "arm64"
