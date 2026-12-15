"""Alta de usuarios del panel para una organización (solo administrador)."""

import re
import secrets

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import get_db
from app.deps import require_admin
from app.models import Auditoria, Organizacion, UsuarioWeb
from app.security import hash_password

router = APIRouter(prefix="/api/v1/admin/organizaciones", tags=["usuarios"])

_EMAIL = re.compile(r"^[^@\s]+@[^@\s]+\.[^@\s]+$")


class UsuarioIn(BaseModel):
    email: str


@router.post("/{org_id}/usuarios", status_code=201)
def crear_usuario(org_id: int, body: UsuarioIn, db: Session = Depends(get_db), admin: UsuarioWeb = Depends(require_admin)):
    if db.get(Organizacion, org_id) is None:
        raise HTTPException(404, "Organización no encontrada")
    email = body.email.strip().lower()
    if not _EMAIL.match(email) or len(email) > 200:
        raise HTTPException(422, "Correo inválido")
    if db.scalar(select(UsuarioWeb).where(UsuarioWeb.email == email)):
        raise HTTPException(409, "Ese correo ya tiene una cuenta")

    temporal = secrets.token_urlsafe(12)
    user = UsuarioWeb(
        email=email, password_hash=hash_password(temporal), rol="organizacion",
        organizacion_id=org_id, debe_cambiar_password=True,
    )
    db.add(user)
    db.flush()
    # La contraseña temporal no se guarda en la auditoría.
    db.add(Auditoria(usuario_id=admin.id, entidad="usuario_web", entidad_id=user.id, accion="crear", detalle={"email": email, "organizacion_id": org_id}))
    db.commit()
    # Se muestra una sola vez: el administrador debe entregarla por un canal seguro.
    return {"id": user.id, "email": email, "password_temporal": temporal}


@router.get("/{org_id}/usuarios")
def listar_usuarios(org_id: int, db: Session = Depends(get_db), _: UsuarioWeb = Depends(require_admin)):
    rows = db.scalars(select(UsuarioWeb).where(UsuarioWeb.organizacion_id == org_id).order_by(UsuarioWeb.email))
    return [{"id": u.id, "email": u.email, "debe_cambiar_password": u.debe_cambiar_password} for u in rows]
