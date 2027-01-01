import json
import math
import os
import re
import select
import socket
import socketserver
import struct
from pathlib import Path

import numpy as np
import onnxruntime as ort
from modelos import verificar
from scipy.signal import butter, sosfilt
from sentencepiece import SentencePieceProcessor

BASE = Path(__file__).resolve().parent
MODELS = Path(os.getenv("MODELOS_VOZ", BASE / "modelos"))
SR = 24000
CUADRO = 1920  # 80 ms de sonido
# El modelo reserva memoria para 1000 cuadros y la copia entera en cada paso; una frase usa menos de 400.
# Con 448 el modelo da exactamente lo mismo y cada paso tarda un tercio menos.
MEMORIA = 448
MIL, JUSTA = (bytes.fromhex(f"0a0208010a0308{n}0a0208100a020840") for n in ("e807", "c003"))
# A veces la voz se atora: se queda callada a media frase, sigue generando silencio y puede no terminar nunca.
# Si pasa más de 1.3 s callada, vuelve a donde se calló y de varias continuaciones sigue con la que menos se parece al
# silencio. Con menos espera se metía en pausas normales: tardaba más y se le entendía peor.
# Los números son cuadros de 80 ms, salvo VUELTAS y OPCIONES.
BLOQUE, CALLADA, DEJA, SALE, VUELTAS, OPCIONES = 4, 16, 4, 3, 6, 8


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

        def model(que):
            return ort.InferenceSession(que, sess_options=opts, providers=["CPUExecutionProvider"])

        self.tts = model((path / "flow_lm_main_int8.onnx").read_bytes().replace(MIL, JUSTA))
        self.flow = model(str(path / "flow_lm_flow.onnx"))
        self.text = model(str(path / "text_conditioner.onnx"))
        self.audio = model(str(path / "mimi_decoder.onnx"))
        self.info = json.loads((path / "bundle.json").read_text())
        self.memoria = [
            {**i, "shape": [MEMORIA if n == 1000 else n for n in i["shape"]]}
            for i in self.info["flow_lm_state_manifest"]
        ]
        self.bos = np.load(path / "bos_before_voice.npy", allow_pickle=False)
        self.tok = SentencePieceProcessor(model_file=str(path / "tokenizer.model"))
        self.profiles = dict(np.load(BASE / "voz.npz", allow_pickle=False))
        self.oida = {}  # lo que recuerda el modelo después de oír cada perfil: siempre es lo mismo

    def synth(self, line, profile, temp=0.55, steps=1, seed=None, cancel=lambda: False, sale=None):
        """`sale` recibe la voz conforme se hace: solo hasta donde se oye algo, porque de un silencio se puede volver.
        Devuelve lo que falte."""
        words = line.strip()
        if not words:
            raise ValueError("Falta el texto.")
        if words[-1].isalnum():
            words += "."
        tokens = np.array([self.tok.encode(words)], dtype="int64")
        hidden = state(self.memoria)
        rng = np.random.default_rng(seed)

        def advance(a, b):
            condition, score, *states = self.tts.run(None, {"sequence": a, "text_embeddings": b, **hidden})
            hidden.update(zip(hidden.keys(), states, strict=True))
            return condition, score.item()

        nada = np.zeros((1, 0, 32), "float32")
        if profile not in self.oida:
            advance(nada, np.concatenate([self.bos, self.profiles[profile]], axis=1))
            self.oida[profile] = dict(hidden)
        hidden.update(self.oida[profile])
        advance(nada, self.text.run(None, {"token_ids": tokens})[0])
        times = np.linspace(0, 1, steps + 1, dtype=np.float32)[:, None, None]
        z = np.full((1, 1, 32), np.nan, dtype="float32")
        empty = np.empty((1, 0, 1024), "float32")
        end = None
        seq, son, nivel = [], [], []
        dsp, decodificado = state(self.info["mimi_state_manifest"]), {}
        # Para volver a un cuadro basta con decirle a cada capa en cuál va: lo de adelante se escribe encima.
        cuentas, antes = [k for k, x in hidden.items() if x.shape == (1,)], []
        vueltas, hasta, silencio, salio = 0, 0, None, 0

        def sonar():
            nonlocal dsp
            decodificado[len(son)] = dsp
            y, *out = self.audio.run(None, {"latent": np.concatenate(seq[len(son) :], axis=1), **dsp})
            dsp = dict(zip(dsp.keys(), out, strict=True))
            y = y.reshape(-1, CUADRO)
            son.extend(y)
            nivel.extend(np.sqrt(np.mean(y**2, axis=1)))
            decodificado.pop(len(son) - CALLADA - 2 * BLOQUE, None)

        def sacar(c, temp):
            x = rng.normal(0, math.sqrt(temp), (1, 32)).astype("float32")
            for j in range(steps):
                dx = self.flow.run(None, dict(c=c, s=times[j], t=times[j + 1], x=x))[0]
                x += dx / steps
            return x

        while len(seq) < min(180, 36 + 2 * len(words)):
            if cancel():
                raise InterruptedError()
            t = len(seq)
            antes[t:] = [({k: hidden[k] for k in cuentas}, z)]
            c, score = advance(z, empty)
            if end is None and score > -3.5:
                end = t + (9 if len(words.split()) <= 5 else 5)
            if end is not None and t >= end:
                break
            if t < hasta:
                x = max(
                    (sacar(c, 2 * temp) for _ in range(OPCIONES)), key=lambda x: np.sum((x - silencio) ** 2)
                )
            else:
                x = sacar(c, temp)
            z = x[:, None, :]
            seq.append(z)
            if len(seq) - len(son) < BLOQUE:
                continue
            sonar()
            suena = np.flatnonzero(np.array(nivel) >= 0.03 * max(0.05, *nivel))
            callada = len(nivel) - (suena[-1] + 1 if len(suena) else 0)
            if sale and len(son) - callada > salio:
                sale(np.concatenate(son[salio : len(son) - callada]))
                salio = len(son) - callada
            if end is not None or callada < CALLADA or vueltas == VUELTAS:
                continue
            vueltas += 1
            silencio = np.mean(seq[len(seq) - callada + 1 :], axis=0)[0]
            a = (len(nivel) - callada + DEJA) // BLOQUE * BLOQUE
            hasta = a + SALE
            del seq[a:], son[a:], nivel[a:]
            dsp = decodificado[a]
            cuenta, z = antes[a]
            hidden.update(cuenta)
        if end is None:
            raise ValueError("La frase se alargó demasiado.")
        if len(seq) > len(son):
            sonar()
        return np.concatenate([*son[salio:], np.empty(0, "float32")])


def estilo(voz, siente, suave):
    if suave or siente in ("tristeza", "timidez", "vergüenza", "nostalgia", "preocupación"):
        return "tranquila", 0.44 if voz == 1 else 0.50
    if siente in ("molestia", "celos", "nervios"):
        return "natural", 0.54 if voz == 1 else 0.59
    if siente in ("alegría", "entusiasmo", "humor", "sorpresa"):
        return "viva", 0.53 if voz == 1 else 0.59
    return ("natural", 0.48) if voz == 1 else ("viva", 0.50)


def respiro(texto):
    """Centésimas que puede durar un silencio a media frase. Más, se oye como si el audio se trabara; y sin comas ni puntos no debería haber ninguno."""
    return 34 if re.search(r"[,.;:?!…]+\s", texto) else 16


def pausas(y, tope):
    # Conserva el ritmo hablado: solo acorta los silencios que se pasan.
    salto = SR // 100
    cuadros = y[: len(y) // salto * salto].reshape(-1, salto)
    silencio = np.sqrt(np.mean(cuadros**2, axis=1)) < 0.004
    bordes = np.diff(np.r_[0, silencio, 0])
    for a, b in reversed(list(zip(np.flatnonzero(bordes == 1), np.flatnonzero(bordes == -1), strict=True))):
        if b - a <= tope:
            continue
        izq, der = (a + tope // 2 - 1) * salto, (b - tope // 2 + 1) * salto
        mezcla = np.linspace(0, 1, salto)
        transicion = y[izq : izq + salto] * (1 - mezcla) + y[der : der + salto] * mezcla
        y = np.concatenate([y[:izq], transicion, y[der + salto :]])
    return y


def sin_soplo(y):
    """En frases cortas a veces arranca con un soplido de una décima y luego se calla: se oye como si tartamudeara.
    Si lo primero que suena es corto, mucho más bajito que lo demás y va seguido de silencio, no es una palabra."""
    salto = SR // 100
    nivel = np.sqrt(np.mean(y[: len(y) // salto * salto].reshape(-1, salto) ** 2, axis=1))
    suena = nivel > 0.05 * np.max(nivel)
    if not suena.any():
        return y
    a = int(np.argmax(suena))
    b = a + int(np.argmin(np.append(suena[a:], False)))
    c = b + int(np.argmax(np.append(suena[b:], True)))
    if c < len(nivel) and b - a <= 16 and c - b >= 14 and np.max(nivel[a:b]) < 0.4 * np.max(nivel):
        return y[max(0, c - 8) * salto :]
    return y


GRAVES = butter(2, 75, fs=SR, btype="highpass", output="sos")
PRESENCIA = butter(2, [1700, 4100], fs=SR, btype="bandpass", output="sos")


def limpiar(x, tope=34):
    # Corte de graves y presencia leve, sin cambiar tiempo ni altura.
    y = sosfilt(GRAVES, x)
    y += 0.14 * sosfilt(PRESENCIA, y)
    pico = np.max(np.abs(y))
    if not np.isfinite(pico) or pico < 0.005:
        raise ValueError("sin señal")
    activos = np.flatnonzero(np.abs(y) > pico * 0.025)
    y = sin_soplo(y[max(0, activos[0] - 1920) : activos[-1] + 3600])
    y *= min(0.89 / pico, 0.115 / np.sqrt(np.mean(y * y)))
    y = pausas(y, tope)
    fade = np.linspace(0, 1, min(180, len(y) // 2))
    y[: len(fade)] *= fade
    y[-len(fade) :] *= fade[::-1]
    return (y * 32767).astype("<i2").tobytes()


# Cómo sale la voz del modelo casi siempre, medido en 68 frases: su fuerza y su pico.
FUERZA, PICO = 0.003, 0.26
PREVIO, ORILLA = SR // 2, 180


class Seguido:
    """Lo mismo que `limpiar`, conforme sale la voz. El volumen no puede esperar a la frase completa: empieza con lo que
    suele medir y se corrige con lo que lleva dicho. Difiere unos 2 dB al empezar y 1 dB después de dos segundos."""

    def __init__(self, mandar, tope=34):
        self.tope = tope
        self.mandar, self.dicho, self.g, self.pico = mandar, 0, None, PICO
        self.zg, self.zp = np.zeros((len(GRAVES), 2)), np.zeros((len(PRESENCIA), 2))
        self.antes, self.cola = np.empty(0), np.empty(0)
        self.energia, self.n = FUERZA * PREVIO, PREVIO

    def mete(self, x, fin=False):
        if len(x):
            x, self.zg = sosfilt(GRAVES, x, zi=self.zg)
            p, self.zp = sosfilt(PRESENCIA, x, zi=self.zp)
            x = x + 0.14 * p
        empieza = self.g is None
        if empieza:
            x = np.concatenate([self.antes, x])
        real = np.max(np.abs(x), initial=0)
        activos = np.flatnonzero(np.abs(x) > 0.025 * max(self.pico, real))
        if empieza and not len(activos):
            self.antes = x[-1920:]
            return
        if fin:
            x = x[: (activos[-1] if len(activos) else 0) + 3600]
        if empieza:
            x = x[max(0, activos[0] - 1920) :]
            self.pico = 0
        self.pico = max(self.pico, real)
        self.energia, self.n = self.energia + np.sum(x * x), self.n + len(x)
        g = min(0.89 / self.pico, 0.115 / np.sqrt(self.energia / self.n))
        x = pausas(x * np.linspace(g if empieza else min(self.g, 0.89 / self.pico), g, len(x)), self.tope)
        self.g = g
        x = np.concatenate([self.cola, x])
        # La orilla se queda para la siguiente vez: así siempre hay algo que apagar poco a poco cuando termina.
        va = len(x) if fin else max(0, len(x) - ORILLA)
        orilla = np.linspace(0, 1, min(ORILLA, len(x) // 2))
        if empieza:
            x[: len(orilla)] *= orilla
        if fin and len(orilla):
            x[-len(orilla) :] *= orilla[::-1]
        self.cola = x[va:]
        self.dicho += va
        self.mandar((x[:va] * 32767).astype("<i2").tobytes())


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


def legible(texto):
    texto = " ".join(re.sub(r"[^\w\s¿?¡!.,áéíóúüñ:…'-]", " ", texto).split())
    if not any(c.isalnum() for c in texto) or len(texto) > 145:
        raise ValueError("texto")
    return texto


def decir_seguido(motor, p, mandar, cancel=lambda: False):
    """Como `decir`, pero manda la voz conforme se hace. Una frase muy corta se revisa completa antes de mandarla."""
    texto = legible(p["texto"])
    if len(texto.split()) <= 3 or p.get("ambiente"):
        return mandar(decir(motor, p, cancel))
    perfil, temp = estilo(p["voz"], p.get("siente"), p.get("suave"))
    for frase, semilla in intentos(texto):
        voz = Seguido(mandar, respiro(texto))
        try:
            voz.mete(
                motor.synth(frase, perfil, temp, steps=2, seed=semilla, cancel=cancel, sale=voz.mete), True
            )
        except ValueError:
            voz.mete(np.empty(0), True)
        if voz.dicho >= SR * max(0.32, len(texto) / 29):
            return
    if not voz.dicho:
        raise ValueError("sin toma")


def decir(motor, p, cancel=lambda: False):
    texto = legible(p["texto"])
    perfil, temp = estilo(p["voz"], p.get("siente"), p.get("suave"))
    corta, mejor = len(texto.split()) <= 3, b""
    for frase, semilla in intentos(texto):
        try:
            y = motor.synth(frase, perfil, temp, steps=2, seed=semilla, cancel=cancel)
            if len(y) < SR * max(0.32, len(texto) / 29):
                continue
            pcm = limpiar(y, respiro(texto))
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

    def pedazo(self, pcm):
        self.wfile.write(struct.pack("<I", len(pcm)) + pcm)

    def handle(self):
        self.connection.settimeout(3)
        try:
            p = json.loads(self.rfile.readline(2048))
            if p.get("seguido"):  # cada pedazo dice cuánto mide; el que mide 0 avisa que ya terminó
                decir_seguido(self.server.motor, p, self.pedazo, self.colgaron)
                self.pedazo(b"")
            else:
                self.wfile.write(decir(self.server.motor, p, self.colgaron))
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
