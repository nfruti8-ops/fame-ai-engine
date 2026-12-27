import json
import math
import os
import re
import select
import socket
import socketserver
from pathlib import Path

import numpy as np
import onnxruntime as ort
from modelos import verificar
from scipy.signal import butter, sosfilt
from sentencepiece import SentencePieceProcessor

BASE = Path(__file__).resolve().parent
MODELS = Path(os.getenv("MODELOS_VOZ", BASE / "modelos"))
SR = 24000


def state(items):
    return {
        item["input_name"]: np.full(
            item["shape"],
            {"nan": np.nan, "ones": 1}.get(item["fill"], 0),
            dtype=item["dtype"],
        )
        for item in items
    }


class Voice:
    def __init__(self, path=MODELS / "pocket"):
        opts = ort.SessionOptions()
        opts.intra_op_num_threads = 1
        opts.inter_op_num_threads = 1
        opts.add_session_config_entry("session.intra_op.allow_spinning", "0")

        def model(name):
            return ort.InferenceSession(
                str(path / (name + ".onnx")),
                sess_options=opts,
                providers=["CPUExecutionProvider"],
            )

        self.tts = model("flow_lm_main_int8")
        self.flow = model("flow_lm_flow")
        self.text = model("text_conditioner")
        self.audio = model("mimi_decoder")
        self.info = json.loads((path / "bundle.json").read_text())
        self.bos = np.load(path / "bos_before_voice.npy", allow_pickle=False)
        self.tok = SentencePieceProcessor(model_file=str(path / "tokenizer.model"))
        self.profiles = dict(np.load(BASE / "voz.npz", allow_pickle=False))

    def synth(self, line, profile, temp=0.55, steps=1, seed=None, cancel=lambda: False):
        words = line.strip()
        if not words:
            raise ValueError("Falta el texto.")
        if words[-1].isalnum():
            words += "."
        tokens = np.array([self.tok.encode(words)], dtype="int64")
        ref = self.profiles[profile]
        hidden = state(self.info["flow_lm_state_manifest"])
        rng = np.random.default_rng(seed)

        def advance(a, b):
            condition, score, *states = self.tts.run(None, {"sequence": a, "text_embeddings": b, **hidden})
            hidden.update(zip(hidden.keys(), states, strict=True))
            return condition, score.item()

        for prefix in [
            np.concatenate([self.bos, ref], axis=1),
            self.text.run(None, {"token_ids": tokens})[0],
        ]:
            advance(np.zeros((1, 0, 32), "float32"), prefix)
        times = np.linspace(0, 1, steps + 1, dtype=np.float32)[:, None, None]
        z = np.full((1, 1, 32), np.nan, dtype="float32")
        empty = np.empty((1, 0, 1024), "float32")
        end = None
        seq = []
        for t in range(min(180, 36 + 2 * len(words))):
            if cancel():
                raise InterruptedError()
            c, score = advance(z, empty)
            if end is None and score > -3.5:
                end = t + (9 if len(words.split()) <= 5 else 5)
            if end is not None and t >= end:
                break
            x = rng.normal(0, math.sqrt(temp), (1, 32)).astype("float32")
            for j in range(steps):
                dx = self.flow.run(None, dict(c=c, s=times[j], t=times[j + 1], x=x))[0]
                x += dx / steps
            z = x[:, None, :]
            seq.append(z)
        if end is None:
            raise ValueError("La frase se alargó demasiado.")
        dsp = state(self.info["mimi_state_manifest"])
        parts = []
        for i in range(0, len(seq), 16):
            if cancel():
                raise InterruptedError()
            y, *out = self.audio.run(None, {"latent": np.concatenate(seq[i : i + 16], axis=1), **dsp})
            dsp.update(zip(dsp.keys(), out, strict=True))
            parts.append(y.ravel())
        return np.concatenate(parts)


def estilo(voz, siente, suave):
    if suave or siente in ("tristeza", "timidez", "vergüenza", "nostalgia", "preocupación"):
        return "tranquila", 0.44 if voz == 1 else 0.50
    if siente in ("molestia", "celos", "nervios"):
        return "natural", 0.54 if voz == 1 else 0.59
    if siente in ("alegría", "entusiasmo", "humor", "sorpresa"):
        return "viva", 0.53 if voz == 1 else 0.59
    return ("natural", 0.48) if voz == 1 else ("viva", 0.50)


def pausas(y):
    # Conserva el ritmo hablado. Acorta solo huecos continuos de más de 650 ms.
    salto = SR // 100
    cuadros = y[: len(y) // salto * salto].reshape(-1, salto)
    silencio = np.sqrt(np.mean(cuadros**2, axis=1)) < 0.004
    bordes = np.diff(np.r_[0, silencio, 0])
    for a, b in reversed(list(zip(np.flatnonzero(bordes == 1), np.flatnonzero(bordes == -1), strict=True))):
        if b - a <= 65:
            continue
        izq, der = (a + 21) * salto, (b - 20) * salto
        mezcla = np.linspace(0, 1, salto)
        transicion = y[izq : izq + salto] * (1 - mezcla) + y[der : der + salto] * mezcla
        y = np.concatenate([y[:izq], transicion, y[der + salto :]])
    return y


def limpiar(x):
    # Corte de graves y presencia leve, sin cambiar tiempo ni altura.
    y = sosfilt(butter(2, 75, fs=SR, btype="highpass", output="sos"), x)
    y += 0.14 * sosfilt(butter(2, [1700, 4100], fs=SR, btype="bandpass", output="sos"), y)
    pico = np.max(np.abs(y))
    if not np.isfinite(pico) or pico < 0.005:
        raise ValueError("sin señal")
    activos = np.flatnonzero(np.abs(y) > pico * 0.025)
    y = y[max(0, activos[0] - 1920) : activos[-1] + 3600]
    y *= min(0.89 / pico, 0.115 / np.sqrt(np.mean(y * y)))
    y = pausas(y)
    fade = np.linspace(0, 1, min(180, len(y) // 2))
    y[: len(fade)] *= fade
    y[-len(fade) :] *= fade[::-1]
    return (y * 32767).astype("<i2").tobytes()


def ambiente(pcm, tipo, seed):
    """Fondo sintético independiente a unos 30 dB por debajo de la señal."""
    if tipo not in ("calle", "movimiento"):
        return pcm
    voz = np.frombuffer(pcm, dtype="<i2").astype(float) / 32768
    rng = np.random.default_rng(seed)
    n = len(voz)
    t = np.arange(n) / SR
    dur = t[-1]

    def banda(lo, hi):
        y = sosfilt(butter(2, [lo, hi], fs=SR, btype="bandpass", output="sos"), rng.normal(size=n))
        return y / (np.std(y) + 1e-9)

    roce = banda(100, 740) * np.exp(-(((t - dur * rng.uniform(0.2, 0.8)) / 0.085) ** 2))
    base = 0.24 * banda(65, 280) + 0.1 * banda(550, 3700)
    if tipo == "calle":
        paso = np.exp(-(((t - dur * rng.uniform(0.32, 0.65)) / 1.05) ** 2))
        base += paso * (
            0.65 * banda(45, 200)
            + 0.27 * banda(270, 2200)
            + 0.36 * np.sin(2 * np.pi * (105 * t - 8 * t**2 / dur))
        )
    fondo = (base + 0.85 * roce) * np.clip(np.minimum(t, dur - t) / 0.09, 0, 1)
    rms = np.sqrt(np.mean(voz**2))
    mezcla = voz + fondo * min(0.006, rms * 0.055)
    return (np.clip(mezcla, -0.955, 0.955) * 32767).astype("<i2").tobytes()


def intentos(texto):
    """Con puntos suspensivos delante, «qué padre» o «cuéntame» nunca terminan: el modelo se traba. Esas van sin puntos."""
    corta = len(texto.split()) <= 3
    normal = "... " + texto + (" ..." if corta else "")
    if not corta:
        return [(normal, 23), (normal, 64)]
    sin = [(texto, 3), ("¡" + texto.lstrip("¡"), 23), (texto, 1)]
    if re.match(r"[¿¡]*(qu[eé]|cu[eé]ntame)\b", texto, re.I):
        return sin
    return [(normal, 23), *sin]


def mochada(pcm, texto, sin_puntos):
    """Una frase corta que dura menos de lo que se tarda en decirla o, sin puntos delante, empieza de golpe: se comió parte."""
    y = np.frombuffer(pcm, dtype="<i2").astype(float)
    golpe = sin_puntos and np.sqrt(np.mean(y[: SR // 50] ** 2)) > 0.1 * np.max(np.abs(y))
    return golpe or len(y) / SR < 0.1 + len(texto) / 20


def decir(motor, p, cancel=lambda: False):
    texto = re.sub(r"[^\w\s¿?¡!.,áéíóúüñ:…'-]", " ", p["texto"])
    texto = " ".join(texto.split()).strip()
    if not any(c.isalnum() for c in texto) or len(texto) > 145:
        raise ValueError("texto")
    perfil, temp = estilo(p["voz"], p.get("siente"), p.get("suave"))
    corta, mejor = len(texto.split()) <= 3, b""
    for frase, semilla in intentos(texto):
        try:
            y = motor.synth(frase, perfil, temp, steps=2, seed=semilla, cancel=cancel)
            if len(y) < SR * max(0.32, len(texto) / 29):
                continue
            pcm = limpiar(y)
        except ValueError:
            continue
        if not corta or not mochada(pcm, texto, frase[0] != "."):
            mejor = pcm
            break
        mejor = max(mejor, pcm, key=len)
    if not mejor:
        raise ValueError("sin toma")
    return ambiente(mejor, p.get("ambiente"), sum(map(ord, texto)) + p["voz"])


class Peticion(socketserver.StreamRequestHandler):
    def colgaron(self):
        """La otra parte cerró: interrumpieron la frase y ya no hace falta."""
        listo, _, _ = select.select([self.connection], [], [], 0)
        return bool(listo) and self.connection.recv(1, socket.MSG_PEEK) == b""

    def handle(self):
        self.connection.settimeout(3)
        try:
            p = json.loads(self.rfile.readline(2048))
            pcm = decir(self.server.motor, p, self.colgaron)
            self.wfile.write(pcm)
        except Exception:
            # El cliente usa la voz de respaldo. Nunca registrar el texto.
            return


if __name__ == "__main__":
    verificar(MODELS)
    ruta = Path(os.getenv("VOZ_SOCKET", "/voz/lia.sock"))
    ruta.unlink(missing_ok=True)
    os.umask(0o077)
    with socketserver.UnixStreamServer(str(ruta), Peticion) as servidor:
        servidor.motor = Voice()
        servidor.serve_forever()
