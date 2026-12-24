import asyncio
import uuid
from datetime import datetime, timedelta

import pytest
from sqlalchemy import func, select, text

from fame import clock
from fame.config import get_settings
from fame.db.base import session
from fame.db.models import (
    Conversation,
    GenerationMetric,
    Job,
    Memory,
    Message,
    MessageDeliveryJob,
    PendingInitiative,
    RelationshipEvent,
    RelationshipState,
)
from fame.memory import store
from fame.personality.profile import character_uuid
from fame.worker import Worker
from tests.conftest import eventually


async def test_full_turn_produces_independent_bubbles(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.plans = [["Hola.", "Aquí descansando", "Y tú?"]]
    r = await c.say(cid, "holaa q haces?")
    assert r.status_code == 202 and r.json()["message"]["status"] == "received"
    got = await c.wait_reply(cid, 3)
    assert len({m["id"] for m in got}) == 3
    assert [m["seq"] for m in got] == [2, 3, 4]
    assert all("\n" not in m["text"] and m["sent_at"] and m["status"] == "sent" for m in got)
    user_msg = (await c.messages(cid))[0]
    assert user_msg["status"] == "read"


async def test_events_stream_in_order_and_resume(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.plans = [["uno uno uno", "dos dos dos"]]
    await c.talk(cid, "hola")
    await c.wait_reply(cid, 2)
    evs = (await c.http.get(f"/v1/conversations/{cid}/events")).json()["events"]
    kinds = [e["type"] if e["type"] != "character.state" else e["data"]["phase"] for e in evs]
    for a, b in (("WAITING_TO_READ", "READING"), ("READING", "PREPARING_RESPONSE"), ("PREPARING_RESPONSE", "TYPING"), ("TYPING", "SENDING")):
        assert kinds.index(a) < kinds.index(b)
    mid = evs[4]["id"]
    rest = (await c.http.get(f"/v1/conversations/{cid}/events", params={"after": mid})).json()["events"]
    assert [e["id"] for e in rest] == [e["id"] for e in evs[5 : 5 + len(rest)]]


async def test_idempotent_send(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    k = uuid.uuid4().hex
    rs = await asyncio.gather(*(c.say(cid, "hola", k) for _ in range(8)))
    assert sorted(r.status_code for r in rs) == [200] * 7 + [202]
    assert len({r.json()["message"]["id"] for r in rs}) == 1
    await c.wait_reply(cid, 1)
    await asyncio.sleep(0.3)
    assert len(await c.messages(cid)) == 2


async def test_new_message_supersedes_running_generation(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.delay = 1.5
    await c.say(cid, "oye te cuento algo")
    await eventually(lambda: _true(llm.active))
    llm.plans = [["obsoleta obsoleta"]]
    llm.delay = 0.0
    llm.plans = [["respuesta con todo el contexto"]]
    await c.say(cid, "me compré una bici")
    got = await c.wait_reply(cid, 1)
    await asyncio.sleep(1.0)
    got = [m for m in await c.messages(cid) if m["role"] == "character"]
    assert len(got) == 1 and "contexto" in got[0]["text"]
    assert llm.cancelled == 1  # el modelo se liberó, no terminó en balde
    last = llm.prompts[-1][-1]["content"]
    assert "te cuento algo" in last and "me compré una bici" in last


async def _true(v):
    return bool(v)


async def test_interruption_cancels_pending_bubbles_without_disorder(make_client, worker, llm):
    c = await make_client(pace="fast", typing_speed=0.25)
    cid = await c.chat()
    llm.plans = [["primera burbuja", "segunda burbuja que no debería salir porque es larga larga", "tercera burbuja que tampoco"], ["ah bueno entonces cambio de plan"]]
    await c.say(cid, "hola")

    async def typing_second():
        async with session() as db:
            return await db.scalar(select(func.count()).select_from(MessageDeliveryJob).where(MessageDeliveryJob.conversation_id == uuid.UUID(cid), MessageDeliveryJob.position == 0, MessageDeliveryJob.status == "sent"))

    await eventually(typing_second, 25)
    r = await c.say(cid, "espera, cambio de tema")
    assert r.json()["interrupted"] >= 1
    await c.http.patch("/v1/settings", json={"user": {"pace": "instant"}})

    async def replied():
        return [m for m in await c.messages(cid) if "cambio de plan" in m["text"]]

    await eventually(replied, 20)
    ms = await c.messages(cid)
    assert [m["seq"] for m in ms] == list(range(1, len(ms) + 1))
    assert not any("tercera" in m["text"] for m in ms)
    async with session() as db:
        n = await db.scalar(select(func.count()).select_from(Message).where(Message.conversation_id == uuid.UUID(cid), Message.status == "cancelled"))
    assert n >= 1


async def test_laughter_does_not_interrupt(make_client, worker, llm):
    c = await make_client(pace="fast", typing_speed=0.25)
    cid = await c.chat()
    llm.plans = [["te cuento", "que ayer me caí en plena calle"]]
    await c.say(cid, "hola")
    await eventually(lambda: _sent(cid, 0), 25)
    r = await c.say(cid, "JAJAJA")
    assert r.json()["interrupted"] == 0
    got = await c.wait_reply(cid, 2, 20)
    assert "ayer me caí" in got[1]["text"]
    assert len(llm.prompts) == 1


async def _sent(cid, pos):
    async with session() as db:
        return await db.scalar(select(MessageDeliveryJob.id).where(MessageDeliveryJob.conversation_id == uuid.UUID(cid), MessageDeliveryJob.position == pos, MessageDeliveryJob.status == "sent"))


async def test_model_failure_retries_then_reports_without_fake_reply(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.fail_next = 1
    await c.say(cid, "hola")
    assert len(await c.wait_reply(cid, 1, 8)) == 1  # el reintento funciona
    async with session() as db:
        await db.execute(text("update jobs set attempts=0"))
    llm.fail_next = 99
    await c.say(cid, "sigues ahí?")

    async def exhaust():
        async with session() as db:  # acelera la espera exponencial
            await db.execute(text("update jobs set run_at=now() where status='pending' and kind='turn.generate'"))
        evs = (await c.http.get(f"/v1/conversations/{cid}/events")).json()["events"]
        return any(e["type"] == "generation.failed" for e in evs)

    await eventually(exhaust, 12)
    assert len([m for m in await c.messages(cid) if m["role"] == "character"]) == 1
    llm.fail_next = 0
    assert (await c.http.post(f"/v1/conversations/{cid}/retry")).status_code == 202
    await c.wait_reply(cid, 2)


async def test_invalid_plan_is_regenerated_with_correction(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.plans = ["esto no es json", ["si te vas me muero"], ["va, descansa"]]
    got = await c.talk(cid, "ya me voy")
    assert got[0]["text"] == "va, descansa"
    assert "culpa" in llm.prompts[-1][-1]["content"]
    async with session() as db:
        g = await db.scalar(select(GenerationMetric).where(GenerationMetric.conversation_id == uuid.UUID(cid), GenerationMetric.status == "ok", GenerationMetric.purpose == "reply"))
    assert g.attempts == 3 and g.detail["rejections"] == ["invalid_json", "manipulation"]


async def test_restart_recovers_pending_work(make_client, clean_jobs, llm):
    """Se mata al worker con trabajo a medias: otro worker lo retoma sin perder ni duplicar."""
    c = await make_client()
    cid = await c.chat()
    w1 = Worker()
    llm.delay = 5
    t = asyncio.create_task(w1.run())
    await c.say(cid, "hola")
    await eventually(lambda: _true(llm.active))
    t.cancel()
    for ts in w1.running.values():
        for x in ts:
            x.cancel()
    await asyncio.gather(t, return_exceptions=True)
    llm.delay = 0
    async with session() as db:  # el arrendamiento del worker muerto caduca
        await db.execute(text("update jobs set lease_until = now() - interval '1 second' where status='running'"))
    w2 = Worker()
    t2 = asyncio.create_task(w2.run())
    try:
        await c.wait_reply(cid, 1)
        await asyncio.sleep(0.3)
        assert len(await c.messages(cid)) == 2
    finally:
        w2.stopping.set()
        await t2


async def test_two_workers_do_not_duplicate(make_client, worker, llm):
    other = Worker()
    t = asyncio.create_task(other.run())
    cs = [await make_client() for _ in range(6)]
    cids = [await c.chat(s) for c, s in zip(cs, ["mia", "valeria", "akira", "luna", "zoe", "emma"], strict=True)]
    for i in range(3):
        await asyncio.gather(*(c.talk(cid, f"mensaje número {i} para ti") for c, cid in zip(cs, cids, strict=True)))
    for c, cid in zip(cs, cids, strict=True):
        ms = await c.messages(cid)
        assert [m["role"] for m in ms] == ["user", "character"] * 3
        assert [m["seq"] for m in ms] == [1, 2, 3, 4, 5, 6]
    other.stopping.set()
    await t


@pytest.mark.parametrize("later", [0, 6, 12, 18])
async def test_memory_next_day_follow_up(make_client, worker, llm, later):
    c = await make_client(initiative_enabled=True, quiet_hours={"start": "03:00", "end": "03:01"})
    await c.http.post("/v1/dev/clock", json={"hours": later})  # debe funcionar a cualquier hora del día
    cid = await c.chat("luna")
    llm.memories = [{"n": 1, "kind": "evento", "key": "otro", "quote": "mañana tengo examen de cálculo", "content": "tiene examen de cálculo", "importance": 5}]
    await c.talk(cid, "mañana tengo examen de cálculo")

    async def mem():
        return (await c.http.get(f"/v1/memories/{character_uuid('luna')}")).json()

    m = (await eventually(mem))[0]
    assert m["type"] == "episodic" and m["event_at"] and m["evidence"].startswith("mañana") and m["revisions"][0]["action"] == "create"
    llm.memories = []
    async with session() as db:
        ini = await db.scalar(select(PendingInitiative).where(PendingInitiative.conversation_id == uuid.UUID(cid)))
    assert ini.source == "memory" and "sin suponer el resultado" in ini.brief
    # Al día siguiente, a la hora prevista (y no «+30 h», que según la hora de ejecución caía con Luna dormida).
    due = (ini.due_at - clock.now()).total_seconds() / 3600 + 0.05
    assert (await c.http.post("/v1/dev/clock", json={"hours": due})).status_code == 200
    llm.plans = [["oye cómo te fue en tu examen?"]] * 3

    async def proactive():
        return [x for x in await c.messages(cid) if "cómo te fue" in x["text"]]

    got = await eventually(proactive, 12)
    assert got[0]["trigger"] in ("initiative", "reply")
    assert "examen de cálculo" in llm.prompts[-1][-1]["content"]


async def test_reminder_is_sent_even_without_initiative(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    await c.talk(cid, "recuérdame mañana a las 5 pm comprar croquetas")
    llm.plans = [["oye, las croquetas!"]]
    due = datetime.fromisoformat((await c.http.get("/v1/initiatives")).json()[0]["due_at"])
    await c.http.post("/v1/dev/clock", json={"hours": (due - clock.now()).total_seconds() / 3600 + 0.05})  # sirve a cualquier hora del día

    async def got():
        return [x for x in await c.messages(cid) if x["trigger"] == "initiative"]

    assert "croquetas" in (await eventually(got, 10))[0]["text"]


async def test_semantic_correction_keeps_revision(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    mid = character_uuid("mia")
    llm.memories = [{"n": 1, "kind": "dato", "key": "ciudad", "quote": "vivo en puebla", "content": "vive en Puebla", "importance": 4}]
    await c.talk(cid, "vivo en Puebla con mi mamá")
    await eventually(lambda: _mems(c, mid, 1))
    n = (await c.messages(cid))[-1]["seq"] + 1
    llm.memories = [{"n": n, "kind": "dato", "key": "ciudad", "quote": "ahora vivo en toluca", "content": "vive en Toluca", "importance": 4}]
    await c.talk(cid, "me mudé, ahora vivo en Toluca")

    async def updated():
        ms = (await c.http.get(f"/v1/memories/{mid}")).json()
        return ms if ms[0]["content"] == "vive en Toluca" else None

    ms = await eventually(updated)
    assert len(ms) == 1  # no quedan dos ciudades contradictorias
    assert ms[0]["revisions"][-1]["previous"]["content"] == "vive en Puebla"
    r = await c.http.patch(f"/v1/memories/{ms[0]['id']}", json={"content": "vive en Querétaro"})
    assert r.status_code == 200 and r.json()["source"] == "user_correction"
    assert (await c.http.delete(f"/v1/memories/{ms[0]['id']}")).status_code == 204
    assert (await c.http.get(f"/v1/memories/{mid}")).json() == []
    async with session() as db:
        assert await db.scalar(select(func.count()).select_from(Memory).where(Memory.id == uuid.UUID(ms[0]["id"]))) == 0


async def _mems(c, mid, n):
    ms = (await c.http.get(f"/v1/memories/{mid}")).json()
    return ms if len(ms) >= n else None


async def test_memory_can_be_disabled_and_sensitive_is_not_stored(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.memories = [{"n": 1, "kind": "dato", "key": "otro", "quote": "mi contraseña es gato123", "content": "su contraseña es gato123", "importance": 5}]
    await c.talk(cid, "mi contraseña es gato123 y tengo sueño")

    async def processed():
        async with session() as db:
            return await db.scalar(select(Conversation.memory_cursor_seq).where(Conversation.id == uuid.UUID(cid)))

    await eventually(processed)
    assert (await c.http.get(f"/v1/memories/{character_uuid('mia')}")).json() == []


async def test_relationship_ledger_matches_state(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    for t in ("hola", "me gusta mucho el pop", "jajaja qué risa contigo"):
        await c.talk(cid, t)
    async with session() as db:
        rel = await db.scalar(select(RelationshipState).where(RelationshipState.user_id == uuid.UUID(c.user_id)))
        evs = list(await db.scalars(select(RelationshipEvent).where(RelationshipEvent.relationship_id == rel.id)))
    for dim in ("trust", "affinity", "familiarity"):
        assert abs(sum(e.deltas.get(dim, 0) for e in evs) - getattr(rel, dim)) < 1e-6
    assert 0 < rel.trust < 0.05


async def test_summary_is_created_for_long_conversations(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    for i in range(18):
        await c.talk(cid, f"cosa número {i}")

    async def summarized():
        async with session() as db:
            return await db.scalar(text("select count(*) from conversation_summaries where conversation_id=:c"), {"c": cid})

    await eventually(summarized, 15)
    await c.talk(cid, "y entonces?")
    assert "Resumen de antes" in llm.prompts[-1][-1]["content"]
    assert len(llm.prompts[-1]) < 40


async def test_history_groups_bubbles_and_alternates_roles(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.plans = [["uno uno", "dos dos"]]
    await c.talk(cid, "hola")
    await c.wait_reply(cid, 2)
    await c.talk(cid, "y luego?")
    roles = [m["role"] for m in llm.prompts[-1]]
    assert roles == ["system", "user", "assistant", "user"]


async def test_delete_and_reset(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    await c.talk(cid, "hola")
    assert (await c.http.delete(f"/v1/conversations/{cid}", params={"forget": True})).status_code == 204
    assert (await c.http.get(f"/v1/conversations/{cid}/messages")).status_code == 404
    async with session() as db:
        for t in (Message, Job):
            assert await db.scalar(select(func.count()).select_from(t).where(t.conversation_id == uuid.UUID(cid))) == 0
        assert await db.scalar(select(func.count()).select_from(RelationshipState).where(RelationshipState.user_id == uuid.UUID(c.user_id))) == 0
    assert (await c.messages(await c.chat())) == []


async def test_delete_account_removes_everything(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    await c.talk(cid, "hola")
    assert (await c.http.delete("/v1/me")).status_code == 204
    assert (await c.http.get("/v1/conversations")).status_code == 401
    async with session() as db:
        for t in ("conversations", "memories", "relationship_states", "user_preferences", "auth_sessions", "character_emotional_states"):
            assert await db.scalar(text(f"select count(*) from {t} where user_id=:u"), {"u": c.user_id}) == 0


async def test_life_survives_restart(make_client, worker, llm):
    c = await make_client()
    u = f"/v1/characters/{character_uuid('zoe')}/life"
    a = (await c.http.get(u)).json()
    async with session() as db:
        await db.execute(text("update characters set last_simulated_at=null"))
    b = (await c.http.get(u)).json()
    assert a["events"] == b["events"]


async def test_pagination(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    for i in range(4):
        await c.talk(cid, f"mensaje {i} aquí")
    p1 = (await c.http.get(f"/v1/conversations/{cid}/messages", params={"limit": 3})).json()
    p2 = (await c.http.get(f"/v1/conversations/{cid}/messages", params={"limit": 3, "before": p1["next_before"]})).json()
    assert [m["seq"] for m in p2["items"] + p1["items"]] == [3, 4, 5, 6, 7, 8]


async def test_memory_not_starved_by_constant_chat(make_client, worker, llm):
    """Con el chat siempre ocupado, la memoria cede… pero solo hasta el límite."""
    c = await make_client()
    busy, cid = await c.chat("zoe"), await c.chat("mia")
    now = clock.now()
    async with session() as db:  # otra conversación generando sin parar
        db.add(Job(kind="turn.generate", conversation_id=uuid.UUID(busy), run_at=now, status="running", lease_until=clock.real_now() + timedelta(minutes=5), attempts=1))
    llm.memories = [{"n": 1, "kind": "dato", "key": "ciudad", "quote": "vivo en puebla", "content": "vive en Puebla", "importance": 4}]
    await c.talk(cid, "vivo en Puebla")
    await asyncio.sleep(1.0)
    mid = character_uuid("mia")
    assert await _mems(c, mid, 1) in (False, [], None), "debió ceder el modelo al chat"
    worker.s = worker.s.model_copy(update={"background_max_wait_s": 0})
    await eventually(lambda: _mems(c, mid, 1))


async def test_typing_is_visible_while_a_slow_model_writes(make_client, worker, llm):
    c = await make_client()
    cid = await c.chat()
    llm.delay = 2.5
    await c.say(cid, "holaa")

    async def typing_before_reply():
        evs = (await c.http.get(f"/v1/conversations/{cid}/events")).json()["events"]
        return any(e["type"] == "character.state" and e["data"]["phase"] == "TYPING" for e in evs) and llm.active

    assert await eventually(typing_before_reply), "debe verse «escribiendo» mientras el modelo sigue generando"
    assert len(await c.wait_reply(cid, 1)) == 1


async def test_every_read_endpoint_works_with_real_data(make_client, worker, llm):
    """Recorre todos los GET de la API tras una conversación: ninguno puede fallar en silencio."""
    c = await make_client()
    cid = await c.chat()
    await c.talk(cid, "holaa")
    ids = {"conversation_id": cid, "character_id": str(character_uuid("mia"))}
    spec = (await c.http.get("/openapi.json")).json()["paths"]
    checked = 0
    for path, ops in spec.items():
        if "get" in ops and path.startswith("/v1"):
            r = await c.http.get(path.format(**ids))
            assert r.status_code == 200, f"{path} -> {r.status_code} {r.text[:200]}"
            checked += 1
    assert checked >= 13
    d = (await c.http.get("/v1/diagnostics")).json()
    assert d["generations"]["reply"]["count"] >= 1 and len(d["generations"]["reply"]["inference_ms"]) == 3


async def test_many_people_open_the_same_character_at_once(make_client, llm):
    """Caso real de la prueba de carga: interbloqueo en la ficha y más de 100 lecturas en espera agotaban Redis."""
    cs = [await make_client() for _ in range(24)]
    chars = [x["id"] for x in (await cs[0].http.get("/v1/characters")).json()]
    for mid in chars[:4]:  # el PRIMER mensaje crea la relación (bloquea la ficha) y además toca simular su vida
        cids = [(await c.http.post("/v1/conversations", json={"character_id": mid})).json()["id"] for c in cs]
        async with session() as db:
            await db.execute(text("update characters set last_simulated_at = last_simulated_at - interval '5 minutes'"))
        rs = await asyncio.gather(*(c.say(i, "hola") for c, i in zip(cs, cids, strict=True)))
        assert {r.status_code for r in rs} == {202}
    cid = await cs[0].chat()
    waits = await asyncio.gather(*(cs[0].http.get(f"/v1/conversations/{cid}/events", params={"after": "9999999999999-0", "wait": 1}) for _ in range(130)), return_exceptions=True)
    bad = [w for w in waits if isinstance(w, Exception) or w.status_code != 200]
    assert not bad, f"{len(bad)} de 130 lecturas en espera fallaron: {bad[0]!r}"


async def test_long_job_keeps_its_lease(make_client, clean_jobs, llm, monkeypatch):
    """Con arrendamiento corto, una generación lenta no debe ser retomada por otro worker."""
    monkeypatch.setattr(get_settings(), "job_lease_s", 1)
    ws = [Worker(), Worker()]
    ts = [asyncio.create_task(w.run()) for w in ws]
    try:
        c = await make_client()
        cid = await c.chat()
        llm.delay = 3.5
        await c.say(cid, "holaa")
        await c.wait_reply(cid, 1)
        async with session() as db:
            j = await db.scalar(select(Job).where(Job.conversation_id == uuid.UUID(cid), Job.kind == "turn.generate"))
        assert j.attempts == 1 and len(llm.prompts) == 1
    finally:
        for w in ws:
            w.stopping.set()
        await asyncio.gather(*ts)


async def test_character_talking_about_itself_does_not_hide_what_the_person_said(make_client, worker, llm):
    """Fallo visto a los 500 turnos: 30 recuerdos de Mía sobre su trabajo dejaban fuera el trabajo de la persona."""
    c = await make_client()
    cid = await c.chat()
    mid = character_uuid("mia")
    async with session() as db:
        uid = await db.scalar(select(Conversation.user_id).where(Conversation.id == uuid.UUID(str(cid))))
        base = {"user_id": uid, "character_id": mid, "certainty": "confirmed"}
        db.add(Memory(**base, type="semantic", content="trabaja en una ferretería", evidence="trabajo en una ferretería", source="user_said", importance=0.6))
        for i in range(12):
            db.add(Memory(**base, type="narrative", content=f"trabaja, trabajo {i} en la cafetería", evidence="trabajo en la cafetería", source="character_said", importance=1.0))
    async with session() as db:
        asked = await store.recall(db, user_id=uid, character_id=mid, texts=["te acuerdas en qué trabajo?"], now=clock.now(), top_k=6, own_only=True)
        assert [r.memory.source for r in asked] == ["user_said"] and asked[0].matched
        unknown = await store.recall(db, user_id=uid, character_id=mid, texts=["te acuerdas cuándo es mi cumple?"], now=clock.now(), top_k=6, own_only=True)
        assert not any(r.matched for r in unknown)  # no hay dato: el personaje debe admitirlo
        chat = await store.recall(db, user_id=uid, character_id=mid, texts=["cómo va tu trabajo?"], now=clock.now(), top_k=6)
        assert sorted(r.memory.source for r in chat) == ["character_said", "character_said", "user_said"]
    await c.talk(cid, "te acuerdas en qué trabajo?")
    prompt = next(str(p[-1]["content"]) for p in reversed(llm.prompts) if "te acuerdas en qué trabajo" in str(p[-1]["content"]))
    assert "Tú le contaste" not in prompt
    assert "sí te lo contó, con estas palabras: «trabajo en una ferretería»" in prompt
