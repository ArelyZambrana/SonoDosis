from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import get_db
from app.deps import current_web_user_any
from app.models import UsuarioWeb
from app.security import create_access_token, hash_password, verify_password

router = APIRouter(prefix="/api/v1/auth", tags=["auth"])

# Hash de relleno: el tiempo de respuesta no revela si el correo existe.
_DUMMY = "pbkdf2_sha256$600000$00$00"


class LoginIn(BaseModel):
    email: str
    password: str


@router.post("/login")
def login(body: LoginIn, db: Session = Depends(get_db)):
    user = db.scalar(select(UsuarioWeb).where(UsuarioWeb.email == body.email.strip().lower()))
    ok = verify_password(body.password, user.password_hash if user else _DUMMY)
    if not user or not ok:
        raise HTTPException(status.HTTP_401_UNAUTHORIZED, "Credenciales incorrectas")
    return {
        "access_token": create_access_token(user.id, user.rol, user.organizacion_id),
        "rol": user.rol,
        "organizacion_id": user.organizacion_id,
        "debe_cambiar_password": user.debe_cambiar_password,
    }


@router.get("/me")
def me(user: UsuarioWeb = Depends(current_web_user_any)):
    return {
        "email": user.email,
        "rol": user.rol,
        "organizacion_id": user.organizacion_id,
        "debe_cambiar_password": user.debe_cambiar_password,
    }


class CambiarPasswordIn(BaseModel):
    actual: str
    nueva: str = Field(min_length=10, max_length=200)


@router.post("/cambiar-password", status_code=204)
def cambiar_password(
    body: CambiarPasswordIn, user: UsuarioWeb = Depends(current_web_user_any), db: Session = Depends(get_db)
):
    if not verify_password(body.actual, user.password_hash):
        raise HTTPException(status.HTTP_403_FORBIDDEN, "La contraseña actual es incorrecta")
    if body.nueva == body.actual:
        raise HTTPException(422, "La contraseña nueva debe ser distinta de la actual")
    user.password_hash = hash_password(body.nueva)
    user.debe_cambiar_password = False
    db.commit()
