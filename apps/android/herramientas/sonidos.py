"""Sonidos originales de FAME, sintetizados desde cero.   python herramientas/sonidos.py   (necesita numpy y ffmpeg)"""

import subprocess
import wave
from pathlib import Path

import numpy as np

R = 44_100
OUT = Path(__file__).resolve().parents[1] / "app/src/main/res/raw"
azar = np.random.default_rng(4)


def t(ms):
    return np.arange(int(R * ms / 1000)) / R


def env(x, ataque=2, cae=5.0):
    n = len(x)
    e = np.exp(-cae * np.arange(n) / n)
    a = max(1, int(R * ataque / 1000))
    e[:a] *= np.linspace(0, 1, a) ** 2
    e[-a:] *= np.linspace(1, 0, a)
    return x * e


def tono(f0, ms, f1=None, arm=(1, 0.22, 0.06), **k):
    """Seno con un par de armónicos; `f1` lo desliza."""
    x = t(ms)
    f = f0 + ((f1 or f0) - f0) * (1 - np.exp(-6 * x / x[-1]))
    fase = 2 * np.pi * np.cumsum(f) / R
    return env(sum(a * np.sin(fase * (i + 1)) for i, a in enumerate(arm)), **k)


def soplo(ms, corte, grave=0, **k):
    """Aerosol: ruido filtrado, el gesto sonoro de la marca."""
    n = int(R * ms / 1000)
    s = np.fft.rfft(azar.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / R)
    s *= 1 / (1 + (f / corte) ** 4) * (1 - 1 / (1 + (f / max(grave, 1)) ** 4) if grave else 1)
    x = np.fft.irfft(s, n)
    return env(x / np.abs(x).max(), **k)


def junta(*p):
    """(señal, inicio en ms, ganancia)"""
    out = np.zeros(max(int(R * i / 1000) + len(s) for s, i, _ in p) + 200)
    for s, i, g in p:
        a = int(R * i / 1000)
        out[a : a + len(s)] += s * g
    return out


S = {
    "toque": (junta((tono(1500, 26, 900, cae=8), 0, 1), (soplo(14, 5000, 1500, cae=9), 0, 0.25)), 0.35),
    "cambio": (junta((tono(620, 40, 980, cae=6), 0, 1), (soplo(20, 6000, 2000), 0, 0.2)), 0.35),
    "tecla": (junta((soplo(18, 3200, 500, ataque=1, cae=9), 0, 1), (tono(420, 20, 260, ataque=1, cae=9), 0, 0.7)), 0.4),
    "tecla_borrar": (junta((soplo(20, 2200, 300, ataque=1, cae=9), 0, 1), (tono(300, 24, 190, ataque=1, cae=8), 0, 0.8)), 0.4),
    "tecla_espacio": (junta((soplo(26, 1700, 200, ataque=1, cae=8), 0, 1), (tono(230, 30, 160, ataque=1, cae=7), 0, 0.9)), 0.42),
    "enviar": (junta((soplo(170, 5200, 900, ataque=50, cae=4), 0, 0.5), (tono(520, 150, 1040, cae=5), 10, 0.8)), 0.5),
    "recibir": (junta((tono(880, 150, 780, cae=6), 0, 0.8), (tono(1174, 190, cae=7), 62, 0.6)), 0.45),
    "reaccion": (junta((tono(700, 60, 1300, cae=6), 0, 1), (tono(1560, 90, cae=8), 45, 0.5)), 0.4),
    "abrir": (junta((soplo(200, 3600, 500, ataque=70, cae=3.5), 0, 0.7), (tono(330, 170, 495, ataque=20, cae=4), 0, 0.45)), 0.36),
    "cerrar": (junta((soplo(150, 2600, 400, ataque=20, cae=5), 0, 0.7), (tono(480, 130, 310, ataque=10, cae=5), 0, 0.45)), 0.34),
    "borrar": (junta((soplo(240, 2400, 250, ataque=8, cae=6), 0, 1), (tono(240, 190, 110, cae=5), 0, 0.8)), 0.45),
    "exito": (junta((tono(659, 210, cae=5), 0, 0.7), (tono(988, 330, cae=5.5), 95, 0.8)), 0.5),
    "logro": (junta(*[(tono(f, 420, cae=5), i * 85, 0.55) for i, f in enumerate((523, 659, 784, 1047))], (soplo(420, 9000, 4000, ataque=120, cae=4), 230, 0.16)), 0.55),
    "fuego": (junta((soplo(900, 1500, 120, ataque=160, cae=3.2), 0, 1), *[(soplo(10 + 14 * azar.random(), 7000, 1800, ataque=1, cae=7), 90 + 700 * azar.random(), 0.5) for _ in range(16)], (tono(196, 620, 392, ataque=60, cae=3), 60, 0.5), (tono(587, 380, cae=5), 430, 0.4)), 0.55),
    "error": (junta((tono(311, 110, 294, cae=5), 0, 0.9), (tono(233, 190, 220, cae=5), 115, 0.9)), 0.45),
    "aviso": (junta((tono(784, 180, cae=6), 0, 0.7), (tono(1047, 260, cae=6), 120, 0.6)), 0.45),
    "seguidor": (junta((tono(587, 110, 784, cae=5), 0, 0.8), (tono(1175, 220, cae=7), 80, 0.5)), 0.45),
    "publicar": (junta((soplo(380, 6500, 1200, ataque=140, cae=3), 0, 0.75), (tono(392, 320, 784, ataque=40, cae=4), 40, 0.6), (tono(1175, 200, cae=6), 250, 0.35)), 0.5),
}  # fmt: skip

OUT.mkdir(parents=True, exist_ok=True)
for nombre, (x, pico) in S.items():
    x = np.concatenate([x, np.zeros(int(R * 0.01))])
    x = (x / np.abs(x).max() * pico * 32767).astype("<i2")
    tmp = OUT / f"{nombre}.wav"
    with wave.open(str(tmp), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(R); w.writeframes(x.tobytes())  # noqa: E702
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", tmp, "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", tmp.with_suffix(".ogg")], check=True)
    tmp.unlink()
    print(nombre, f"{len(x) / R * 1000:.0f} ms", tmp.with_suffix(".ogg").stat().st_size, "bytes")
