"""Fechas relativas en español -> instante. Determinista: el modelo solo copia la expresión, no calcula."""

import re
from datetime import datetime, timedelta

from fame.safety.content import fold

DAYS = {"lunes": 0, "martes": 1, "miercoles": 2, "jueves": 3, "viernes": 4, "sabado": 5, "domingo": 6}
MONTHS = {m: i + 1 for i, m in enumerate("enero febrero marzo abril mayo junio julio agosto septiembre octubre noviembre diciembre".split())}
NUM = {"un": 1, "una": 1, "dos": 2, "tres": 3, "cuatro": 4, "cinco": 5, "seis": 6, "siete": 7, "ocho": 8, "diez": 10, "quince": 15}


def _hour(t: str) -> tuple[int, int] | None:
    m = re.search(r"\ba las? (\d{1,2})(?::(\d{2}))?\s*(am|pm|de la manana|de la tarde|de la noche)?", t)
    if not m:
        return None
    h, mi, suf = int(m[1]), int(m[2] or 0), m[3] or ""
    if h > 23 or mi > 59:
        return None
    if suf in ("pm", "de la tarde", "de la noche") and h < 12:
        h += 12
    elif suf in ("am", "de la manana") and h == 12:
        h = 0
    elif not suf and 1 <= h <= 6:
        h += 12
    return h, mi


def resolve(expr: str, said_at_local: datetime) -> datetime | None:
    """Devuelve la fecha del evento (mediodía local si no se dijo hora) o None si no hay fecha clara."""
    t = fold(expr)
    base = said_at_local.replace(hour=12, minute=0, second=0, microsecond=0)
    day: datetime | None = None
    if re.search(r"\bpasado manana\b", t):
        day = base + timedelta(days=2)
    elif re.search(r"\b(hoy|al rato|en la (tarde|noche)|esta (tarde|noche))\b", t):
        day = base
    elif re.search(r"(?<!la )(?<!de )\b(manana|mñn|mnn)\b", t):
        day = base + timedelta(days=1)
    elif m := re.search(r"\ben (\d{1,2}|" + "|".join(NUM) + r") (dias?|semanas?|mes(?:es)?)\b", t):
        n = NUM.get(m[1]) or int(m[1])
        day = base + timedelta(days=n * (7 if m[2].startswith("sem") else 30 if m[2].startswith("mes") else 1))
    elif m := re.search(r"\b(\d{1,2}) de (" + "|".join(MONTHS) + r")\b", t):
        try:
            day = base.replace(month=MONTHS[m[2]], day=int(m[1]))
            if day.date() < base.date():
                day = day.replace(year=day.year + 1)
        except ValueError:
            return None
    elif m := re.search(r"\b(" + "|".join(DAYS) + r")\b", t):
        if re.search(r"\b(pasado|antepasado)\b", t):
            return None
        delta = (DAYS[m[1]] - base.weekday()) % 7 or 7
        day = base + timedelta(days=delta)
    elif re.search(r"\b(la )?(proxima semana|semana que viene|otra semana)\b", t):
        day = base + timedelta(days=7)
    if day is None:
        return None
    if hm := _hour(t):
        day = day.replace(hour=hm[0], minute=hm[1])
    elif re.search(r"\bnoche\b", t):
        day = day.replace(hour=21)
    return day
