import uuid
from collections.abc import AsyncIterator
from dataclasses import dataclass
from typing import Annotated

from fastapi import Depends, HTTPException, Request, Security
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.ext.asyncio import AsyncSession

from fame.config import get_settings
from fame.db.base import session
from fame.safety import auth
from fame.safety.ratelimit import hit

bearer = HTTPBearer(auto_error=False, description="Token de sesión de FAME")


async def db_session() -> AsyncIterator[AsyncSession]:
    async with session() as s:
        yield s


# scope="function": el commit ocurre ANTES de enviar la respuesta, así el cliente lee lo que acaba de escribir.
DB = Annotated[AsyncSession, Depends(db_session, scope="function")]


@dataclass
class Principal:
    user_id: uuid.UUID
    session_id: uuid.UUID
    age_status: str


async def limit(scope: str, ident: str, n: int) -> None:
    ok, retry = await hit(scope, ident, n)
    if not ok:
        raise HTTPException(429, "Demasiadas solicitudes", headers={"Retry-After": str(retry)})


async def principal(cred: Annotated[HTTPAuthorizationCredentials | None, Security(bearer)]) -> Principal:
    if cred is None or len(cred.credentials) > 200:
        raise HTTPException(401, "Falta autenticación", headers={"WWW-Authenticate": "Bearer"})
    async with session() as db:
        try:
            user, s = await auth.authenticate(db, cred.credentials)
        except auth.AuthError:
            raise HTTPException(401, "Sesión inválida", headers={"WWW-Authenticate": "Bearer"}) from None
        p = Principal(user.id, s.id, user.age_status)
    await limit("req", str(p.user_id), get_settings().rate_requests_per_min)
    return p


Me = Annotated[Principal, Depends(principal)]


async def auth_rate(request: Request) -> None:
    await limit("auth", request.client.host if request.client else "?", get_settings().rate_auth_per_min)


def dev_only() -> None:
    if not get_settings().dev_tools:
        raise HTTPException(404)
