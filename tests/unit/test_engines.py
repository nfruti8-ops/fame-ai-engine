import random
from datetime import UTC, date, datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

import pytest
from pydantic import ValidationError

from fame.db.models import CharacterSchedule, CharacterWorldEvent
from fame.emotions import engine as emo
from fame.initiative.engine import decide, in_quiet_hours
from fame.life import engine as life
from fame.memory.temporal import resolve
from fame.personality.profile import Baseline, _minutes, load_yaml
from fame.personality.prompt import system_prompt
from fame.personality.settings import CharacterSettings, UserSettings, effective
from fame.personality.stylizer import Texting, expand, stylize
from fame.relationships import engine as rels
from fame.timing import engine as timing

CHARS = {p.stem: load_yaml(p) for p in Path("characters").glob("*.yaml")}
MX = ZoneInfo("America/Mexico_City")
NOW = datetime(2026, 12, 23, 18, 0, tzinfo=UTC)


# ---- personajes


def test_six_adult_distinct_characters():
    assert set(CHARS) == {"mia", "valeria", "akira", "luna", "zoe", "emma"}
    assert all(p.age >= 18 for p in CHARS.values())
    assert len({p.voice.summary for p in CHARS.values()}) == 6
    assert len({system_prompt(p, effective(p, CharacterSettings())) for p in CHARS.values()}) == 6


def test_shared_prompt_prefix_enables_cache():
    prompts = [system_prompt(p, effective(p, CharacterSettings())) for p in CHARS.values()]
    prefix = 0
    while len({s[prefix] for s in prompts}) == 1:
        prefix += 1
    assert prefix > 1500


def test_minor_character_is_rejected():
    d = CHARS["mia"].dump() | {"age": 17}
    with pytest.raises(ValidationError):
        type(CHARS["mia"]).model_validate(d)


def test_stylizer_and_expand():
    t = Texting(lowercase=True, drop_opening=True, drop_final_period=True, abbreviate=1.0)
    out = stylize("¿Por qué lo dices? También creo que SÍÍ.", t, 0.9, random.Random(1), False)
    assert out == "x q lo dices? tmb creo q SÍÍ"
    assert expand("tmb creo q si") == "también creo que si"
    assert stylize("Hola. ¿Qué tal?", Texting(), 0.2, random.Random(1), False) == "Hola. ¿Qué tal?"


# ---- vida


def _blocks(p):
    return [CharacterSchedule(weekdays=b.days, start_min=_minutes(b.start), end_min=_minutes(b.end), activity=b.activity, kind=b.kind, availability=b.availability) for b in p.schedule]


def test_life_is_reproducible_and_never_overlaps():
    for p in CHARS.values():
        for i in range(120):
            d = date(2026, 1, 1) + timedelta(days=i)
            a = life.plan_day(p, d, CHARS)
            assert a == life.plan_day(p, d, CHARS)
            for x, y in zip(a, a[1:], strict=False):
                assert x["ends_at"] <= y["starts_at"]


def test_shared_events_match_between_characters():
    hits = 0
    for i in range(200):
        d = date(2026, 1, 1) + timedelta(days=i)
        for a, b, key in (("akira", "zoe", "ajedrez"), ("mia", "luna", "concierto")):
            ea = next((e for e in life.plan_day(CHARS[a], d, CHARS) if e["event_key"] == key), None)
            eb = next((e for e in life.plan_day(CHARS[b], d, CHARS) if e["event_key"] == key), None)
            assert (ea is None) == (eb is None)
            if ea and eb:
                hits += 1
                assert ea["starts_at"] == eb["starts_at"]
    assert hits > 5


def test_sleep_crosses_midnight_and_wakes():
    st = life.resolve(_blocks(CHARS["valeria"]), [], datetime(2026, 12, 24, 3, 0, tzinfo=MX))
    assert st.availability == "sleeping"
    assert st.next_available_at == datetime(2026, 12, 24, 7, 0, tzinfo=MX)


def test_event_overrides_routine_with_single_state():
    at = datetime(2026, 12, 23, 21, 30, tzinfo=MX)
    ev = CharacterWorldEvent(starts_at=at.astimezone(UTC) - timedelta(minutes=10), ends_at=at.astimezone(UTC) + timedelta(hours=1), title="fiesta", outcome="x", kind="social", availability="busy", status="ongoing", shareable=True)
    st = life.resolve(_blocks(CHARS["mia"]), [ev], at)
    assert (st.activity, st.availability) == ("fiesta", "busy")


def test_character_schedules_never_contradict():
    """Ningún personaje puede dormir y trabajar a la vez."""
    for p in CHARS.values():
        iv = life.expand_schedule(_blocks(p), datetime(2026, 12, 23, 0, 0, tzinfo=ZoneInfo(p.timezone)), days=8)
        for (_, e1, a), (s2, _, b) in zip(iv, iv[1:], strict=False):
            assert e1 <= s2, f"{p.slug}: «{a.activity}» se encima con «{b.activity}»"


# ---- tiempos


def _read(**kw):
    base = dict(text_len=20, profile=CHARS["mia"].timing, availability="available", next_available_at=NOW + timedelta(hours=5), now=NOW, trust=0.3, in_conversation=False, pace="normal", read_speed=1.0, rng=random.Random(1))
    return timing.plan_read(**(base | kw))


def test_read_delays_depend_on_state_and_pace():
    assert _read(pace="instant").wait_s == 0
    assert _read(in_conversation=True).wait_s < _read().wait_s < _read(availability="busy").wait_s <= 45
    assert _read(availability="sleeping", pace="realistic").wait_s == 5 * 3600
    assert _read(availability="sleeping", pace="fast").wait_s <= 1.0
    assert _read(profile=CHARS["akira"].timing).wait_s > _read().wait_s


def _bubbles(now=NOW, read=NOW, pace="normal", speed=1.0, texts=("hola", "aquí descansando un rato", "y tú?")):
    return timing.plan_bubbles(texts=list(texts), profile=CHARS["mia"].timing, reading_done_at=read, now=now, energy=0.7, pace=pace, typing_speed=speed, rng=random.Random(3))


def test_bubbles_are_ordered_and_longer_text_takes_longer():
    b = _bubbles()
    assert all(x.deliver_at <= y.typing_at for x, y in zip(b, b[1:], strict=False))
    assert b[1].typing_s > b[0].typing_s
    assert _bubbles(speed=3.0)[-1].deliver_at < b[-1].deliver_at
    assert all(x.deliver_at == NOW for x in _bubbles(pace="instant"))


def test_real_latency_is_credited_against_simulated():
    late = NOW + timedelta(seconds=60)
    b = _bubbles(now=late)
    assert b[0].deliver_at == late  # la inferencia ya tardó más que la pausa simulada


# ---- emoción


def test_one_kind_message_does_not_turn_hostility_into_affection():
    e = emo.baseline(CHARS["mia"].baseline)
    for _ in range(5):
        e = emo.apply_tone(e, "hostile", 0.6)
    assert e.mood == "upset"
    assert emo.apply_tone(e, "affectionate", 0.6).mood == "upset"


def test_emotion_steps_are_bounded_and_return_to_baseline():
    b: Baseline = CHARS["zoe"].baseline
    e0 = emo.baseline(b)
    e1 = emo.apply_tone(e0, "hostile", 0.0)
    assert all(abs(getattr(e1, f) - getattr(e0, f)) <= emo.MAX_STEP + 1e-9 for f in emo.FIELDS)
    back = emo.drift(e1, b, NOW, NOW + timedelta(days=4))
    assert abs(back.valence - b.valence) < 0.01 and back.mood == e0.mood


# ---- relación

ADULT = rels.RomancePolicy(True, True)
NOPE = rels.RomancePolicy(False, True)


def _turn(r, day, totals, tone="playful", signal="none", policy=ADULT, status=None, mems=5, violation=False):
    return rels.process_turn(r, tone=tone, signal=signal, today=day, today_totals=totals, policy=policy, profile=CHARS["mia"], new_romance_status=status, shared_interests=1, boundary_violation=violation, shared_memories=mems)


def test_flooding_messages_cannot_buy_trust():
    r, totals = rels.Rel(), {}
    for _ in range(2000):
        _turn(r, date(2026, 1, 1), totals)
    assert r.trust <= rels.DAILY_CAP["trust"] + 1e-6
    assert r.stage in ("strangers", "acquaintances")


def test_progress_is_gradual_over_weeks_and_friendship_needs_no_romance():
    r, seen = rels.Rel(), []
    for d in range(60):
        totals = {}
        for _ in range(25):
            _turn(r, date(2026, 1, 1) + timedelta(days=d), totals, tone="affectionate", mems=d // 3, policy=NOPE)
        if not seen or seen[-1] != r.stage:
            seen.append(r.stage)
    assert seen == ["acquaintances", "early_friendship", "trusted", "close_friends"]
    assert r.romance == 0


def test_event_ledger_reproduces_state():
    r, total = rels.Rel(), {k: 0.0 for k in rels.DIMS}
    rng = random.Random(5)
    for d in range(20):
        t = {}
        for _ in range(8):
            for c in _turn(r, date(2026, 1, 1) + timedelta(days=d), t, tone=rng.choice(list(rels.TONE_DELTA)), signal=rng.choice(["none", "flirt"])):
                for k, v in c.deltas.items():
                    total[k] += v
    for k in rels.DIMS:
        assert abs(total[k] - getattr(r, k)) < 1e-3


def test_romance_requires_eligibility_trust_and_can_be_refused():
    p = CHARS["mia"]
    r = rels.Rel(trust=0.9, affinity=0.9, familiarity=0.9, romance=0.9, active_days=40)
    assert rels.decide_romance(r, "proposal", p, ADULT, "happy")[0] == "partners"
    assert rels.decide_romance(r, "proposal", p, NOPE, "happy")[0] is None
    assert rels.decide_romance(r, "proposal", p, rels.RomancePolicy(True, False), "happy")[0] is None
    assert rels.decide_romance(r, "proposal", p, ADULT, "upset")[0] is None  # puntos altos no son consentimiento
    early = rels.Rel(trust=0.1)
    status, note = rels.decide_romance(early, "proposal", p, ADULT, "happy")
    assert status is None and "di que no" in note
    r.romance_status = "partners"
    assert rels.compute_stage(r, 10, NOPE) == "close_friends"
    assert rels.decide_romance(r, "breakup", p, ADULT, "happy")[0] == "none"


def test_intimacy_needs_every_gate():
    r = rels.Rel(trust=0.9, affinity=0.9, familiarity=0.9, romance=0.9, active_days=40, romance_status="partners")
    assert rels.compute_stage(r, 10, ADULT) == "romantic_relationship"
    assert rels.compute_stage(r, 10, rels.RomancePolicy(True, True, adult_mode=True)) == "adult_intimacy"


@pytest.mark.parametrize("t,s", [("quieres ser mi novia?", "proposal"), ("me gustas mucho", "flirt"), ("estás bien bonita", "flirt"), ("mejor terminamos", "breakup"), ("q ases", "none"), ("me gusta el café", "none")])
def test_signals(t, s):
    assert rels.detect_signal(t) == s


# ---- iniciativa


def _decide(**kw):
    base = dict(source="life_event", prefs=UserSettings(initiative_enabled=True), blocked=False, local=NOW.astimezone(MX), sent_today=0, unanswered=0, availability="available", stage="acquaintances", last_activity=NOW - timedelta(hours=6), now=NOW)
    return decide(**(base | kw))[0]


def test_initiative_rules():
    assert _decide() == "send"
    assert _decide(prefs=UserSettings()) == "skip"  # sin consentimiento
    assert _decide(unanswered=1) == "skip"  # no insiste
    assert _decide(sent_today=2) == "skip"
    assert _decide(blocked=True) == "skip" and _decide(blocked=True, source="reminder") == "skip"
    assert _decide(availability="sleeping") == "wait"
    assert _decide(local=datetime(2026, 12, 23, 23, 30, tzinfo=MX)) == "wait"
    assert _decide(last_activity=NOW - timedelta(minutes=10)) == "wait"
    assert _decide(stage="strangers") == "skip"
    assert _decide(source="reminder", prefs=UserSettings()) == "send"


def test_quiet_hours_wrap_midnight():
    f = lambda h, m=0: in_quiet_hours(datetime(2026, 1, 1, h, m), "22:30", "08:30")  # noqa: E731
    assert f(23) and f(3) and f(22, 30) and not f(8, 30) and not f(15)


# ---- fechas


@pytest.mark.parametrize("expr,expected", [
    ("mañana tengo examen", (24, 12)), ("pasado mañana", (25, 12)), ("el viernes a las 8 pm", (25, 20)), ("en 3 dias", (26, 12)),
    ("mañana en la mañana", (24, 12)), ("el miercoles", (30, 12)), ("esta noche salgo", (23, 21)), ("mañana a las 5", (24, 17)),
])
def test_relative_dates(expr, expected):
    r = resolve(expr, NOW.astimezone(MX))
    assert (r.day, r.hour) == expected


@pytest.mark.parametrize("expr", ["el lunes pasado", "me gusta el café", "a las 7 de la mañana me levanto", "31 de febrero"])
def test_unclear_dates_are_not_invented(expr):
    assert resolve(expr, NOW.astimezone(MX)) is None
