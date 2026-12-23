"""Contrato entre el modelo y el motor.

El modelo entrega un formato compacto (cuesta menos tokens) y el backend lo valida y lo expande al plan
interno. El modelo NO decide tiempos, estados, afinidad ni identificadores.
"""

from typing import Any, Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator

TONES = ["neutral", "friendly", "playful", "affectionate", "sad", "anxious", "angry", "sarcastic", "hostile"]
STYLES = ["casual", "friendly", "playful", "curious", "caring", "serious", "dry", "flirty", "firm"]
Tone = Literal["neutral", "friendly", "playful", "affectionate", "sad", "anxious", "angry", "sarcastic", "hostile"]
Style = Literal["casual", "friendly", "playful", "curious", "caring", "serious", "dry", "flirty", "firm"]


class WirePlan(BaseModel):
    model_config = ConfigDict(extra="forbid")
    user_tone: Tone
    style: Style
    messages: list[str] = Field(min_length=1, max_length=4)
    should_continue: bool = False

    @field_validator("messages")
    @classmethod
    def _clean(cls, v: list[str]) -> list[str]:
        out = [m.strip() for m in v if m and m.strip()]
        if not out:
            raise ValueError("plan sin mensajes")
        if any(len(m) > 900 for m in out):
            raise ValueError("burbuja demasiado larga")
        return out


class PlannedMessage(BaseModel):
    text: str
    style: Style


class ConversationPlan(BaseModel):
    messages: list[PlannedMessage]
    should_continue: bool
    user_tone: Tone


def wire_schema(max_bubbles: int) -> dict[str, Any]:
    return {
        "type": "object",
        "properties": {
            "user_tone": {"enum": TONES},
            "style": {"enum": STYLES},
            "messages": {
                "type": "array",
                "minItems": 1,
                "maxItems": max_bubbles,
                "items": {"type": "string", "minLength": 1, "maxLength": 500},
            },
            "should_continue": {"type": "boolean"},
        },
        "required": ["user_tone", "style", "messages", "should_continue"],
        "additionalProperties": False,
    }
