"""Prueba de señal contra el socket local. No escribe archivos de sonido."""

import hashlib
import json
import os
import socket
import time

import numpy as np


def probar(voz, emocion, suave=False, texto="Hola, qué gusto que me llamaste. ¿Cómo va tu día?"):
    antes = time.monotonic()
    with socket.socket(socket.AF_UNIX) as s:
        s.settimeout(20)
        s.connect(os.environ.get("VOZ_SOCKET", "/voz/lia.sock"))
        s.sendall((json.dumps(dict(voz=voz, texto=texto, siente=emocion, suave=suave)) + "\n").encode())
        with s.makefile("rb") as f:
            pcm = f.read()
    y = np.frombuffer(pcm, dtype="<i2").astype(float) / 32768
    assert 0.3 < len(y) / 24000 <= 15
    assert np.max(np.abs(y)) < 0.91
    assert np.mean(y**2) ** 0.5 > 0.01
    print(
        voz,
        emocion,
        "suave" if suave else "",
        round(len(y) / 24000, 2),
        "s de audio en",
        round(time.monotonic() - antes, 2),
        "s",
    )
    return hashlib.sha256(pcm).digest()


if __name__ == "__main__":
    una, dos = probar(1, "calma"), probar(2, "calma")
    assert una != dos
    probar(1, "alegría")
    probar(2, "tristeza")
    probar(1, "molestia")
    probar(2, "calma", True, "Sí, te escucho.")
    # Estas se trababan con los puntos suspensivos delante y perdían 4.5 s antes de fallar.
    for t in ("qué padre", "qué bueno", "qué onda", "cuéntame", "pobrecito", "no"):
        probar(1, "curiosidad", texto=t)
