"""Perfiles de calibración: lectura abierta para la app (RF02); escritura solo admin con auditoría (RF08)."""

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.db import get_db
from app.deps import require_admin
from app.models import Auditoria, GrupoMicrofono, ModeloTelefono, PerfilCalibracion, UsuarioWeb

router = APIRouter(prefix="/api/v1", tags=["calibracion"])


class GrupoIn(BaseModel):
    descripcion: str = Field(min_length=1, max_length=200)


class ModeloIn(BaseModel):
    marca: str = Field(min_length=1, max_length=60)
    modelo: str = Field(min_length=1, max_length=80)
    grupo_id: int | None = None


class PerfilIn(BaseModel):
    grupo_id: int
    offset_db: float = Field(ge=-30, le=30)
    uncertainty_db: float = Field(ge=0, le=20)
    saturation_db: float = Field(ge=60, le=140)
    bandas: dict[str, float] | None = None
    error_medido_db: float | None = Field(default=None, ge=0)


def _utc(d: datetime) -> datetime:
    """SQLite devuelve fechas sin zona; se guardan en UTC, así que se marcan como tal para el navegador."""
    return d.replace(tzinfo=timezone.utc) if d.tzinfo is None else d


def _audit(db: Session, user: UsuarioWeb, entidad: str, entidad_id: int, accion: str, detalle: dict | None = None):
    db.add(Auditoria(usuario_id=user.id, entidad=entidad, entidad_id=entidad_id, accion=accion, detalle=detalle))


@router.get("/calibracion/perfil")
def perfil_para_modelo(marca: str, modelo: str, db: Session = Depends(get_db)):
    """La app pide el perfil de su modelo. Sin grupo o sin perfil vigente => `calibrado: false`:
    la app marca la medición como "sin calibrar" y muestra un rango (informe, sec. 3.6)."""
    m = db.scalar(select(ModeloTelefono).where(ModeloTelefono.marca.ilike(marca), ModeloTelefono.modelo.ilike(modelo)))
    perfil = None
    if m and m.grupo_id:
        perfil = db.scalar(
            select(PerfilCalibracion)
            .where(PerfilCalibracion.grupo_id == m.grupo_id, PerfilCalibracion.vigente.is_(True))
            .order_by(PerfilCalibracion.fecha.desc(), PerfilCalibracion.id.desc())
        )
    if perfil is None:
        return {"calibrado": False, "grupo_id": m.grupo_id if m else None, "perfil": None}
    return {
        "calibrado": True,
        "grupo_id": m.grupo_id,
        "perfil": {
            "perfil_id": perfil.id,
            "offset_db": perfil.offset_db,
            "uncertainty_db": perfil.uncertainty_db,
            "saturation_db": perfil.saturation_db,
            "bandas": perfil.bandas,
        },
    }


@router.post("/admin/grupos", status_code=201)
def crear_grupo(body: GrupoIn, db: Session = Depends(get_db), admin: UsuarioWeb = Depends(require_admin)):
    g = GrupoMicrofono(descripcion=body.descripcion)
    db.add(g)
    db.flush()
    _audit(db, admin, "grupo_microfono", g.id, "crear", body.model_dump())
    db.commit()
    return {"id": g.id, "descripcion": g.descripcion}


@router.post("/admin/modelos", status_code=201)
def registrar_modelo(body: ModeloIn, db: Session = Depends(get_db), admin: UsuarioWeb = Depends(require_admin)):
    if body.grupo_id is not None and db.get(GrupoMicrofono, body.grupo_id) is None:
        raise HTTPException(422, "El grupo no existe")
    m = ModeloTelefono(**body.model_dump())
    db.add(m)
    try:
        db.flush()
    except IntegrityError:
        db.rollback()
        raise HTTPException(409, "El modelo ya está registrado")
    _audit(db, admin, "modelo_telefono", m.id, "crear", body.model_dump())
    db.commit()
    return {"id": m.id, "marca": m.marca, "modelo": m.modelo, "grupo_id": m.grupo_id}


@router.post("/admin/perfiles", status_code=201)
def cargar_perfil(body: PerfilIn, db: Session = Depends(get_db), admin: UsuarioWeb = Depends(require_admin)):
    if db.get(GrupoMicrofono, body.grupo_id) is None:
        raise HTTPException(422, "El grupo no existe")
    # Un perfil nuevo reemplaza al vigente; el anterior se conserva como historial.
    vigentes = db.scalars(
        select(PerfilCalibracion).where(PerfilCalibracion.grupo_id == body.grupo_id, PerfilCalibracion.vigente.is_(True))
    )
    for old in vigentes:
        old.vigente = False
    p = PerfilCalibracion(**body.model_dump())
    db.add(p)
    db.flush()
    _audit(db, admin, "perfil_calibracion", p.id, "crear", body.model_dump())
    db.commit()
    return {"id": p.id, "grupo_id": p.grupo_id, "vigente": True}


@router.get("/admin/grupos")
def listar_grupos(db: Session = Depends(get_db), _: UsuarioWeb = Depends(require_admin)):
    return [{"id": g.id, "descripcion": g.descripcion} for g in db.scalars(select(GrupoMicrofono))]


@router.get("/admin/modelos")
def listar_modelos(db: Session = Depends(get_db), _: UsuarioWeb = Depends(require_admin)):
    return [
        {"id": m.id, "marca": m.marca, "modelo": m.modelo, "grupo_id": m.grupo_id}
        for m in db.scalars(select(ModeloTelefono))
    ]


META_ERROR_DB = 2.0  # meta del informe (RNF01): error máximo de ±2 dB(A) frente al sonómetro


@router.get("/admin/validacion")
def validacion_por_modelo(db: Session = Depends(get_db), _: UsuarioWeb = Depends(require_admin)):
    """RF10: corrección vigente y error medido de cada modelo (el del perfil de su grupo).

    Solo muestra lo que se cargó: si no hay mediciones con sonómetro, `error_medido_db` es null y NO se estima.
    `dentro_de_meta` es null mientras no haya un error medido."""
    grupos = {g.id: g.descripcion for g in db.scalars(select(GrupoMicrofono))}
    vigentes: dict[int, PerfilCalibracion] = {}
    anteriores: dict[int, int] = {}
    for p in db.scalars(select(PerfilCalibracion).order_by(PerfilCalibracion.fecha, PerfilCalibracion.id)):
        if p.vigente:
            vigentes[p.grupo_id] = p
        else:
            anteriores[p.grupo_id] = anteriores.get(p.grupo_id, 0) + 1
    filas = []
    for m in db.scalars(select(ModeloTelefono).order_by(ModeloTelefono.marca, ModeloTelefono.modelo)):
        p = vigentes.get(m.grupo_id) if m.grupo_id is not None else None
        err = p.error_medido_db if p else None
        filas.append(
            {
                "marca": m.marca,
                "modelo": m.modelo,
                "grupo_id": m.grupo_id,
                "grupo": grupos.get(m.grupo_id) if m.grupo_id is not None else None,
                "calibrado": p is not None,
                "perfil_id": p.id if p else None,
                "offset_db": p.offset_db if p else None,
                "uncertainty_db": p.uncertainty_db if p else None,
                "saturation_db": p.saturation_db if p else None,
                "error_medido_db": err,
                "dentro_de_meta": None if err is None else err <= META_ERROR_DB,
                "fecha": _utc(p.fecha) if p else None,
                "perfiles_anteriores": anteriores.get(m.grupo_id, 0) if m.grupo_id is not None else 0,
            }
        )
    return {"meta_error_db": META_ERROR_DB, "modelos": filas}


@router.get("/admin/auditoria")
def listar_auditoria(db: Session = Depends(get_db), _: UsuarioWeb = Depends(require_admin)):
    rows = db.scalars(select(Auditoria).order_by(Auditoria.id.desc()).limit(200))
    return [
        {"fecha": _utc(a.fecha), "usuario_id": a.usuario_id, "entidad": a.entidad, "entidad_id": a.entidad_id, "accion": a.accion}
        for a in rows
    ]
