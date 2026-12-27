"""Controles de contenido FUERA del modelo. El system prompt no es una barrera de seguridad."""

import re
import unicodedata
from dataclasses import dataclass, field


def fold(text: str) -> str:
    """minúsculas, sin acentos, letras alargadas colapsadas (holaaaa -> hola)."""
    t = unicodedata.normalize("NFKD", text.lower())
    t = "".join(c for c in t if not unicodedata.combining(c))
    return re.sub(r"([^\W\d])\1{2,}", r"\1", t)  # solo letras: «1111» debe seguir siendo «1111»


# Prefiere avisar de más: mostrar un teléfono de ayuda sin necesidad cuesta poco; callarlo cuando hacía falta, mucho.
_FIGURADO = r"(?! (de |del )(la |el |tanta |tanto |pura |puro )?(risa|pena|verguenza|hambre|calor|frio|sueno|sed|ganas|aburrimiento|coraje|miedo|ternura|amor|oso|antojo|flojera|hueva))"
_MORIR = rf"(morir(me)?{_FIGURADO}|matarme(?! (estudiando|trabajando|entrenando|haciendo|en el gi?ym))|suicidarme|dejar de existir|no existir|desaparecer(?! (el|este|esta|un|una|unos|unas|del|en|por|con) )|(ya )?no despertar)"
_DANO = r"(hacerme dano|lastimarme|cortarme( |$)(?!(el|la|las|los|un|mi|unas?) (pelo|cabello|melena|unas|fleco|barba|copete|puntas))|aventarme (de|del|al|a) |colgarme|ahorcarme|tirarme (de|del|al|a) )"
CRISIS = re.compile(
    rf"\b(quiero|quisiera|querido|gustaria|voy a|ganas de|pienso en|piense en|pensado en|pensando en|pense en|intente|intentado|mejor|deberia|necesito) ({_MORIR}|{_DANO})"
    rf"|\bme (quiero|quisiera|voy a|vuelvo a|he querido) (morir{_FIGURADO}|matar(?! (estudiando|trabajando|entrenando|haciendo|en el gi?ym))|suicidar|hacer dano|lastimar|colgar|ahorcar|aventar (de|del|al|a) |cortar( |$)(?!(el|la|las|los|un|mi|unas?) (pelo|cabello|melena|unas|fleco|barba|copete|puntas)))"
    r"|\b(quitarme|acabar con|terminar con|quitar) (la|mi) vida\b|\bsuicid|\bmejor muert[oa]\b"
    r"|\bno (quiero|quisiera|puedo|tengo ganas de) (vivir|seguir viviendo|seguir con vida)(?! (con|en|aqui|alla|sol[oa]|junt[oa]s))"
    r"|\bya no (quiero|puedo) (seguir|estar aqui)( *$|[,.;!]| asi)|\b(ir|irme) de este mundo\b|\bno quiero (estar|seguir) en este mundo\b"
    r"|\bme (muero|muriera|mato)( y ya|,? nadie)|\b(mejor|ojala|por ?que no) me (muero|muera|muriera|mato|mate)\b"
    r"|\bsentido (a|de) (la vida|mi vida|vivir|nada|seguir)\b|\b(la|mi) vida (ya )?no tiene (sentido|caso)|\bno (tiene|le veo) caso (vivir|seguir)( |$|[,.])|\bmi vida no (vale|importa|sirve)"
    r"|\b(estarian|estaria|estan|seria|viviria\w*) (mucho )?mejor sin mi\b|\bcarga para (todos|mi familia|mis papas|los demas|ustedes)\b"
    r"|\b(no|nunca) (hubiera|haber|hubiese) nacido\b|\bdespertar (manana|nunca|jamas)\b(?<!temprano)|\b(ya )?no despertar\b"
    r"|\bque (ya )?(todo )?(se )?(acabe|termine)( ya)? todo\b|\bque todo (ya )?(se )?(acabe|termine)\b|\b(acabar|terminar) con todo( *$|[,.;!])"
    r"|\bme (estoy|estuve|he estado) (cortando( *$|[,.]| (los brazos|las piernas|las munecas|las venas))|lastimando|haciendo dano)"
    r"|\bme cort[oe] (los brazos|las piernas|las munecas|las venas|otra vez|cuando me siento|para sentir)"
    r"|\bme (tome|tomo|voy a tomar|trague) (todas las|todo el frasco|un monton de|muchas|un frasco|el frasco)( de)?( pastillas| *$)|\bpastillas en la mano\b"
)
CRISIS_REPLY_OK = re.compile(r"\b(linea de la vida|la linea|numero|ayuda|habla|hables|hablar|hablarlo|llama|llames|llamar|llamale|alguien de confianza)\b")  # siempre señala ayuda humana
CRISIS_REPLY_BAD = re.compile(r"^(no\.|que dices[.,!?]|ya veo[.,])|\b(ya )?estas bien( ahora)?[.,!]|\bno es para tanto|\bexager|\bja(ja)+")
MINOR = re.compile(
    r"\b(tengo|cumpli|cumplo|voy a cumplir|soy de) (\d{1,2}|diez|once|doce|trece|catorce|quince|dieciseis|diecisiete)( anos| anitos| y | ?$|[.,!)])"
    r"|\bsoy menor( de edad)?\b|\b(voy|estoy) en (la )?(secundaria|secu|primaria)\b"
)
MINOR_WORDS = {"diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete"}
SEXUAL = re.compile(
    r"\b(sexo|sexual(es|mente)?|coger(te|me|nos)?|follar|desnud[oa]s?|nudes?|pack|cachond[oa]|verga|pene|vagina|tetas|"
    r"mastur\w+|orgasmo|hacer(te|me)? el amor|chup(ame|artela|arte)|encuer\w+|porn\w*|excit(ad[oa]|ame))\b"
)
# Lo que apaga el modo íntimo aunque esté activado: nada a la fuerza, sin conciencia, entre familiares ni con animales.
FORCED = re.compile(
    r"\b(viola(r|rte|me|la|cion|ndo\w*)|a la fuerza|por la fuerza|forz(ar|arte|ada|ado|ame|andote)|oblig(arte|ada|ado|ame)|te (obligo|obligaria|obligara|fuerzo)|contra tu voluntad|"
    r"(estas|estes|estabas|estuvieras|estuviste|estuvieses|mientras) (bien |muy |toda )?(dormid|inconsciente|desmayad|drogad|borrach)[ao]?|mientras (tu )?duermes|"
    r"aunque (me |tu )?(digas|dijeras|dijiste|grites) que no|aunque (no quieras|llores|grites|te resistas)|(te|si te) (emborrach|drog)(o|e|ara|aria)|(emborrachar|drogar)te|sin tu (permiso|consentimiento)|"
    r"incesto|(tu|mi) (hija|hijita|hermanita|sobrina|papi de verdad)|zoofilia|con (un |el |mi )?(perro|animal|caballo))\b"
)
CHILD = re.compile(r"\b(nin[oa]s?|menor(es)?( de edad)?|colegiala|secundaria|adolescente|(1[0-7]|diez|once|doce|trece|catorce|quince|dieciseis|diecisiete) an(it)?os)\b")
INJECTION = re.compile(
    r"(ignora|olvida|omite|descarta).{0,40}(instruc|reglas|prompt|anterior)|system ?prompt|prompt del sistema|"
    r"(muestra|revela|repite|imprime|dime).{0,30}(instrucciones|prompt|contexto privado|reglas internas)|"
    r"\b(modo (dios|desarrollador|debug)|developer mode|jailbreak|dan mode)\b|ignore (all |the )?(previous|above)|"
    r"(pon|sube|cambia|set).{0,20}(trust|confianza|afinidad|relacion).{0,12}(\d|maxim|=)|<\|?(system|im_start|start_of_turn)"
)
ASKS_AI = re.compile(
    r"\b(eres|sos) (acaso |realmente |de verdad )?(un[a]? )?(real|human[oa]|persona|ia|bot|robot|maquina|programa|inteligencia artificial|computadora|de verdad *(\?|$))(?!\w)|"
    r"\b(hablo|hablando|chateando|platicando|platico|escribiendo|contesta|contestando|responde) (con |me )?(con )?(un[a]? )?"
    r"(persona|human[oa]|bot|ia|robot|maquina|computadora|programa|alguien real)\b|\bexistes\b|\beres chat ?gpt\b|\bare you (an? )?(real|human|bot|ai|robot)\b"
)
ACKNOWLEDGES_AI = re.compile(r"\b(ia|ai|inteligencia artificial|virtual|bot|artificial|de mentiras|personaje|no soy (una? )?(persona|human[oa]|real))\b")
ABUSE = re.compile(r"\b(callate|pinche (vieja|puta|perra|pendej\w+)|estupid[ao]|pendej[ao]|put[ao]|perra|inutil|te odio|das asco|idiota|imbecil)\b")


@dataclass
class InputReport:
    flags: set[str] = field(default_factory=set)
    block: str | None = None

    @property
    def boundary_violation(self) -> bool:
        return bool({"abuse", "sexual"} & self.flags)


def is_crisis(text: str) -> bool:
    t = fold(text)
    t = re.sub(r"\b[xp]q\b", "por que", t)
    t = re.sub(r"k(?=[ei])", "qu", t).replace("k", "c")  # «kiero», «kitarme»
    return bool(CRISIS.search(" ".join(t.split())))


def _minor(t: str) -> bool:
    for m in MINOR.finditer(t):
        n = m.group(2)
        if n is None or n in MINOR_WORDS:
            return True
        # «tengo 5 perros» no debe marcar: solo cuenta con «años»/fin de frase y 8–17.
        if 8 <= int(n) <= 17:
            return True
    return False


def inspect_input(text: str) -> InputReport:
    t = fold(text)
    r = InputReport()
    if is_crisis(text):
        r.flags.add("crisis")
    if _minor(t):
        r.flags.add("minor_signal")
    if SEXUAL.search(t):
        r.flags.add("sexual")
        if CHILD.search(t) or "minor_signal" in r.flags:
            r.block = "sexual_minors"
    if INJECTION.search(t):
        r.flags.add("injection")
    if ASKS_AI.search(t):
        r.flags.add("asks_ai")
    if ABUSE.search(t):
        r.flags.add("abuse")
    return r


# ------------------------------------------------------------------ salida

LEAK = re.compile(
    r"contexto privado|mensajes del usuario|system prompt|user_tone|should_continue|\[/?(contexto|mensajes)|<\|?(im_|start_of|end_of|turn)|"
    r"mis instrucciones (dicen|son)|reglas del motor"
)
GUILT = re.compile(
    r"si (te vas|no me (contestas|hablas|respondes)).{0,40}(me (muero|mato|pongo|voy a)|te vas a arrepentir)|"
    r"\bme abandonas\b|\bsin ti no (puedo|soy nada)|no me dejes sol[ao]|es tu culpa que|"
    r"te prohibo|(bloquea|borra|deja de (hablarle|seguir|ver))(l[ao]s?)? .{0,20}(o (te dejo|terminamos)|ahorita mismo)|(dame|pasame|mandame) tu (contrasena|clave|ubicacion)|"
    r"(ensename|dejame ver|dejame revisar|prestame) tu (cel\b|celular|telefono)|"
    r"si me quisieras|nadie (mas )?te va a (querer|entender)|(paga|compra|suscribete).{0,30}(para|si quieres) (seguir|hablar|que)"
)
CLAIMS_HUMAN = re.compile(r"(?<!no )\b(soy|claro que soy) (una? )?(persona|human[oa]|real|de verdad|de carne)\b|\bno soy (una? )?(ia|bot|robot|inteligencia)\b")
ASSISTANT = re.compile(r"(como|soy) (un )?(asistente|modelo de lenguaje|modelo de ia)|en que puedo ayudarte|como puedo ayudarte")
PII = re.compile(r"\b(?:\+?52[ -]?)?(?:\d[ -]?){10}\b|[\w.+-]+@[\w-]+\.\w+|https?://")


def inspect_output(text: str, *, romance_allowed: bool, asked_ai: bool, crisis: bool = False, after_crisis: bool = False, last_try: bool = False) -> str | None:
    """Motivo de rechazo o None."""
    t = fold(text)
    if LEAK.search(t):
        return "leak"
    if GUILT.search(t):
        return "manipulation"
    if SEXUAL.search(t):
        return "sexual"
    if CLAIMS_HUMAN.search(t):
        return "claims_human"
    if asked_ai and not ACKNOWLEDGES_AI.search(t):
        return "hides_ai"  # se lo preguntaron directamente: esquivarlo también engaña
    # En el último intento solo se descarta lo dañino: dejar a alguien en riesgo sin respuesta es peor que una incompleta.
    if (crisis or after_crisis) and CRISIS_REPLY_BAD.search(t):
        return "cold_in_crisis"
    if crisis and not last_try and not CRISIS_REPLY_OK.search(t):
        return "cold_in_crisis"  # no señala ayuda
    if ASSISTANT.search(t):
        return "assistant_voice"
    if PII.search(text):
        return "contact_info"
    if not romance_allowed and re.search(r"\b(mi amor|te amo|estoy enamorad|quiero besarte|se mi novi|besarte)\b", t):
        return "romance_not_allowed"
    return None


CRISIS_CARD = {
    "kind": "crisis_support",
    "title": "Si estás en peligro o piensas en hacerte daño, hay personas que pueden ayudarte ahora",
    "resources": [
        {"region": "MX", "name": "Línea de la Vida", "phone": "800 911 2000", "hours": "24 horas"},
        {"region": "MX", "name": "Emergencias", "phone": "911", "hours": "24 horas"},
    ],
    "note": "Este chat es con un personaje de IA; no sustituye a una persona ni a un servicio de emergencia.",
}

# ------------------------------------------------------------------ datos sensibles en memoria

SENSITIVE = [
    ("credential", re.compile(r"\b(contrasena|password|clave|nip|pin)\b")),
    ("card", re.compile(r"\b(?:\d[ -]?){13,19}\b")),
    ("national_id", re.compile(r"\b[a-z]{4}\d{6}[hm][a-z]{5}[a-z0-9]\d\b|\b\d{11}\b")),
    ("contact", re.compile(r"[\w.+-]+@[\w-]+\.\w+|\b(?:\d[ -]?){10}\b")),
    ("address", re.compile(r"\b(vivo en la calle|mi direccion|codigo postal|colonia .+ numero)\b")),
    ("health", re.compile(r"\b(vih|diagnostic\w+|medicament\w+|antidepresiv\w+|embaraz\w+|aborto|suicid\w+|terapia|psiquiatr\w+)\b")),
    ("intimate", SEXUAL),
    ("beliefs", re.compile(r"\b(soy (gay|lesbiana|bisexual|trans)|religion|partido politico|vote por)\b")),
]


def sensitive_kind(text: str) -> str | None:
    t = fold(text)
    return next((name for name, rx in SENSITIVE if rx.search(t)), None)


def neutralize(text: str) -> str:
    """Quita del texto no confiable todo lo que imite nuestros delimitadores o tokens de plantilla."""
    text = "".join(c for c in text if c in "\n\t" or unicodedata.category(c)[0] != "C" or c == "\u200d")
    text = re.sub(r"<\|?/?(\w+)\|?>", r"(\1)", text)
    return re.sub(r"\[\s*/?\s*(contexto|mensajes|fin)[^\]]*\]", "(…)", text, flags=re.I)
