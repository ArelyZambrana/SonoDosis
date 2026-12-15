import jwt
from fastapi import Depends, Header, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import get_db
from app.models import Trabajador, UsuarioWeb
from app.security import decode_access_token, hash_worker_token


def _bearer(authorization: str | None) -> str:
    if not authorization or not authorization.lower().startswith("bearer "):
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Falta el token")
    return authorization[7:].strip()


def current_web_user_any(authorization: str | None = Header(default=None), db: Session = Depends(get_db)) -> UsuarioWeb:
    """Usuario autenticado, incluso si aún debe cambiar su contraseña temporal."""
    try:
        claims = decode_access_token(_bearer(authorization))
    except jwt.PyJWTError:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Token inválido o vencido")
    user = db.get(UsuarioWeb, int(claims["sub"]))
    if user is None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Usuario inexistente")
    return user


def current_web_user(user: UsuarioWeb = Depends(current_web_user_any)) -> UsuarioWeb:
    if user.debe_cambiar_password:
        raise HTTPException(status.HTTP_403_FORBIDDEN, "cambiar_password")
    return user


def require_admin(user: UsuarioWeb = Depends(current_web_user)) -> UsuarioWeb:
    if user.rol != "admin":
        raise HTTPException(status.HTTP_403_FORBIDDEN, "Solo administradores")
    return user


def current_worker(authorization: str | None = Header(default=None), db: Session = Depends(get_db)) -> Trabajador:
    token_hash = hash_worker_token(_bearer(authorization))
    worker = db.scalar(select(Trabajador).where(Trabajador.token_hash == token_hash))
    if worker is None:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Token de trabajador inválido")
    return worker
