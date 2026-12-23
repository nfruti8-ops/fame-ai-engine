"""Sesiones opacas (solo se guarda el hash), tickets de un uso para WebSocket e intercambio de identidad."""

import hashlib
import secrets
import uuid
from datetime import timedelta

import jwt
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from fame import clock
from fame.config import get_settings
from fame.conversation.events import redis
from fame.db.models import AuthSession, User


class AuthError(Exception):
    pass


def _hash(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()


async def issue(db: AsyncSession, user: User, kind: str) -> tuple[str, AuthSession]:
    token = "fame_" + secrets.token_urlsafe(32)
    # Las sesiones usan el reloj REAL: adelantar el reloj narrativo no las caduca.
    s = AuthSession(
        user_id=user.id, token_hash=_hash(token), kind=kind, expires_at=clock.real_now() + timedelta(hours=get_settings().session_ttl_hours)
    )
    db.add(s)
    await db.flush()
    return token, s


async def authenticate(db: AsyncSession, token: str) -> tuple[User, AuthSession]:
    row = (
        await db.execute(
            select(User, AuthSession)
            .join(AuthSession, AuthSession.user_id == User.id)
            .where(AuthSession.token_hash == _hash(token), AuthSession.revoked_at.is_(None), AuthSession.expires_at > clock.real_now())
        )
    ).first()
    if row is None or row[0].disabled:
        raise AuthError
    return row[0], row[1]


async def create_ws_ticket(user_id: uuid.UUID, conversation_id: uuid.UUID) -> str:
    """El token de sesión nunca viaja en la URL: el WebSocket usa un ticket efímero, de un uso y atado al recurso."""
    ticket = secrets.token_urlsafe(24)
    await redis().set(f"fame:ws:{_hash(ticket)}", f"{user_id}|{conversation_id}", ex=get_settings().ws_ticket_ttl_s)
    return ticket


async def redeem_ws_ticket(ticket: str) -> tuple[uuid.UUID, uuid.UUID]:
    raw = await redis().getdel(f"fame:ws:{_hash(ticket)}")
    if not raw:
        raise AuthError
    u, c = raw.split("|")
    return uuid.UUID(u), uuid.UUID(c)


async def verify_assertion(assertion: str) -> dict:
    """Aserción firmada por el servicio de identidad de FAME. El `jti` solo se acepta una vez (anti-replay)."""
    s = get_settings()
    if not s.exchange_secret:
        raise AuthError
    try:
        claims = jwt.decode(
            assertion,
            s.exchange_secret.get_secret_value(),
            algorithms=["HS256"],
            audience=s.exchange_audience,
            issuer=s.exchange_issuer,
            options={"require": ["exp", "iat", "sub", "jti"]},
            leeway=10,
        )
    except jwt.PyJWTError as e:
        raise AuthError from e
    if claims["exp"] - claims["iat"] > 300:
        raise AuthError
    if not await redis().set(f"fame:jti:{_hash(str(claims['jti']))}", "1", nx=True, ex=600):
        raise AuthError
    return claims
