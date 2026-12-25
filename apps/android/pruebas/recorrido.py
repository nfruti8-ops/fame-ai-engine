"""Usa la app en un teléfono o emulador conectado: toca, escribe y guarda capturas reales.

    python3 recorrido.py CARPETA paso [paso…]     # pasos: toca:Texto  xy:.5,.9  escribe:hola  teclas:hola  atras  espera:3  foto:nombre  ve:Texto,40  desliza:.5,.8,.5,.3
"""
import os, re, subprocess, sys, time
ADB = [os.environ.get("ADB", "adb")]

def adb(*a, t=60):
    try: return subprocess.run(ADB + list(a), capture_output=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return b""

def nodos():
    for _ in range(4):
        x = adb("exec-out", "uiautomator dump /dev/tty", t=40).decode("utf8", "ignore")
        if "<node" in x: break
    r = []
    for n in re.findall(r"<node [^>]*>", x):
        g = lambda k: (re.search(rf' {k}="([^"]*)"', n) or [0, ""])[1]
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", g("bounds"))[:4])
        r.append((g("text"), g("content-desc"), (x1 + x2) // 2, (y1 + y2) // 2))
    return r

def busca(q, limite):
    fin = time.time() + limite
    while True:
        l = nodos()
        for f in (lambda s: s == q, lambda s: q in s):
            for t, d, x, y in l:
                if f(t) or f(d): return x, y
        if time.time() > fin: raise SystemExit(f"NO ENCONTRÉ «{q}» en: {[t or d for t, d, *_ in l if t or d]}")

def main(carpeta, pasos):
    w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size").decode())[-1])
    pt = lambda s: [str(int(float(v) * (h if i % 2 else w))) for i, v in enumerate(s.split(","))]
    for p in pasos:
        k, _, v = p.partition(":"); t0 = time.time()
        if k == "toca": x, y = busca(v, 25); adb("shell", "input", "tap", str(x), str(y))
        elif k == "sosten": x, y = busca(v, 25); adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), "2500")
        elif k == "ve": q, _, n = v.partition(","); busca(q, float(n or 25))
        elif k == "xy": adb("shell", "input", "tap", *pt(v))
        elif k == "desliza": adb("shell", "input", "swipe", *pt(v), "400")
        elif k == "escribe": adb("shell", "input", "text", v.replace(" ", "%s"))
        elif k == "teclas": # en el teclado FAME; con mayúscula automática al empezar
            n = {(d or t).lower(): (x, y) for t, d, x, y in nodos()}
            adb("shell", ";".join("input tap %d %d" % n["espacio" if c == " " else c] for c in v))
        elif k == "atras": adb("shell", "input", "keyevent", "4")
        elif k == "espera": time.sleep(float(v))
        elif k == "lista": print([(t, d) for t, d, *_ in nodos() if t or d])
        elif k == "foto": open(os.path.join(carpeta, v + ".png"), "wb").write(adb("exec-out", "screencap", "-p"))
        else: raise SystemExit("paso desconocido: " + p)
        print(f"{p}  {time.time() - t0:.1f}s", flush=True)

if __name__ == "__main__": main(sys.argv[1], sys.argv[2:])
