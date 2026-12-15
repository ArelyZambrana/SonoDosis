"""Alta de trabajadores y sincronización de jornadas desde la app (RF07).

Solo llegan resúmenes por jornada: nunca audio ni niveles segundo a segundo (RNF02).
"""

from datetime import datetime, timezone
from typing import Literal
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field, model_validator
from sqlalchemy import delete, select
from sqlalchemy.orm import Session

from app.db import get_db
from app.deps import current_worker
from app.models import Alerta, Jornada, Organizacion, Trabajador
from app.security import new_worker_token

router = APIRouter(prefix="/api/v1", tags=["sync"])


TURNOS = "^(mañana|tarde|noche|rotativo)$"


class RegistroIn(BaseModel):
    alias: str = Field(min_length=1, max_length=80)
    ocupacion: str = Field(min_length=1, max_length=80)  # el "puesto"
    turno: str | None = Field(default=None, pattern=TURNOS)
    # Opcional: unirse a una organización es un acto voluntario del trabajador.
    codigo_invitacion: str | None = None
    # Opcional y por separado: además de unirse, aceptar que la organización vea su nombre y sus jornadas.
    comparte_con_organizacion: bool = False
    nombre: str | None = Field(default=None, max_length=120)


class ConsentimientoIn(BaseModel):
    comparte_con_organizacion: bool
    nombre: str | None = Field(default=None, max_length=120)


def _aplicar_consentimiento(w: Trabajador, comparte: bool, nombre: str | None) -> None:
    """Un solo lugar para las reglas del consentimiento.

    Compartir exige pertenecer a una organización y dar un nombre; sin consentimiento el nombre no se guarda.
    """
    nombre = (nombre or "").strip()
    if comparte:
        if w.organizacion_id is None:
            raise HTTPException(422, "Para compartir tus datos hace falta unirte a una organización con un código.")
        if not nombre:
            raise HTTPException(422, "Para compartir tus datos con la organización escribe tu nombre.")
        w.comparte_con_organizacion = True
        w.nombre = nombre
        w.consentimiento_fecha = datetime.now(timezone.utc)
    else:
        w.comparte_con_organizacion = False
        w.nombre = None
        w.consentimiento_fecha = None


class AlertaIn(BaseModel):
    umbral: Literal[50, 100]
    hora: datetime


def borrar_alertas(db: Session, trabajador_id: int) -> None:
    """Borra las alertas de un trabajador (al retirar el consentimiento o al borrar la cuenta)."""
    ids = select(Jornada.id).where(Jornada.trabajador_id == trabajador_id)
    db.execute(delete(Alerta).where(Alerta.jornada_id.in_(ids)))


class JornadaIn(BaseModel):
    client_uuid: UUID
    inicio: datetime
    fin: datetime
    laeq_db: float | None = Field(default=None, ge=0, le=200)
    dosis_low: float = Field(ge=0)
    dosis: float = Field(ge=0)
    dosis_high: float = Field(ge=0)
    estado: str = Field(pattern="^(determined|insufficient_data)$")
    cobertura: float = Field(ge=0, le=1)
    n_bolsillo: int = Field(default=0, ge=0)
    sin_calibrar: bool = False
    # Opcional: las alertas de 50 % y 100 % de esta jornada. La app solo las envía si la persona comparte sus
    # datos con la organización, y el servidor además lo comprueba (si no comparte, las descarta).
    alertas: list[AlertaIn] = Field(default_factory=list, max_length=10)  # repetidas se guardan una vez

    @model_validator(mode="after")
    def _coherente(self):
        if self.fin <= self.inicio:
            raise ValueError("fin debe ser posterior a inicio")
        if not (self.dosis_low <= self.dosis <= self.dosis_high):
            raise ValueError("se espera dosis_low <= dosis <= dosis_high")
        return self


class SyncIn(BaseModel):
    jornadas: list[JornadaIn] = Field(max_length=200)


@router.post("/trabajadores/registro", status_code=201)
def registrar_trabajador(body: RegistroIn, db: Session = Depends(get_db)):
    org_id = None
    if body.codigo_invitacion:
        org = db.scalar(select(Organizacion).where(Organizacion.codigo_invitacion == body.codigo_invitacion))
        if org is None:
            raise HTTPException(422, "Código de invitación inválido")
        org_id = org.id
    token, token_hash = new_worker_token()
    w = Trabajador(
        alias=body.alias, ocupacion=body.ocupacion, turno=body.turno, organizacion_id=org_id, token_hash=token_hash
    )
    _aplicar_consentimiento(w, body.comparte_con_organizacion, body.nombre)  # falla antes de guardar nada
    db.add(w)
    db.commit()
    # El token solo se entrega aquí; en la base queda su hash.
    return {
        "trabajador_id": w.id,
        "token": token,
        "organizacion_id": org_id,
        "comparte_con_organizacion": w.comparte_con_organizacion,
    }


@router.post("/trabajadores/yo/consentimiento")
def cambiar_consentimiento(
    body: ConsentimientoIn, worker: Trabajador = Depends(current_worker), db: Session = Depends(get_db)
):
    """Aceptar o retirar en cualquier momento que la organización vea el nombre y las jornadas propias.

    Retirarlo borra el nombre del servidor y saca a la persona de la lista individual; sus jornadas siguen
    contando solo en las estadísticas de grupo.
    """
    _aplicar_consentimiento(worker, body.comparte_con_organizacion, body.nombre)
    if not worker.comparte_con_organizacion:
        borrar_alertas(db, worker.id)  # se enviaron por el consentimiento: al retirarlo, se borran
    db.commit()
    return {"comparte_con_organizacion": worker.comparte_con_organizacion}


@router.delete("/trabajadores/yo")
def borrar_mi_cuenta(worker: Trabajador = Depends(current_worker), db: Session = Depends(get_db)):
    """Baja voluntaria: borra al trabajador y todas sus jornadas del servidor, sin posibilidad de deshacerlo.

    Solo puede borrarse la cuenta dueña del token. No se deja registro de auditoría con datos de la
    persona: la auditoría (RF08) cubre cambios de calibración, no a los trabajadores. Las copias de
    seguridad de la base, si existen, quedan fuera de este endpoint.
    """
    borrar_alertas(db, worker.id)
    borradas = db.execute(delete(Jornada).where(Jornada.trabajador_id == worker.id)).rowcount
    db.delete(worker)
    db.commit()
    return {"jornadas_borradas": borradas}


@router.post("/sync/jornadas")
def sincronizar(body: SyncIn, worker: Trabajador = Depends(current_worker), db: Session = Depends(get_db)):
    existentes = set(db.scalars(select(Jornada.client_uuid).where(Jornada.trabajador_id == worker.id)))
    aceptadas = duplicadas = 0
    for j in body.jornadas:
        key = str(j.client_uuid)
        if key in existentes:  # reintento de la app: idempotente
            duplicadas += 1
            continue
        jornada = Jornada(
            trabajador_id=worker.id,
            client_uuid=key,
            inicio=j.inicio,
            fin=j.fin,
            laeq_db=j.laeq_db,
            dosis_low=j.dosis_low,
            dosis=j.dosis,
            dosis_high=j.dosis_high,
            estado=j.estado,
            cobertura=j.cobertura,
            n_bolsillo=j.n_bolsillo,
            sin_calibrar=j.sin_calibrar,
        )
        db.add(jornada)
        if worker.comparte_con_organizacion and j.alertas:
            db.flush()  # para tener jornada.id
            for umbral in sorted({a.umbral for a in j.alertas}):  # una por umbral
                hora = min(a.hora for a in j.alertas if a.umbral == umbral)
                db.add(Alerta(jornada_id=jornada.id, hora=hora, umbral=umbral))
        existentes.add(key)
        aceptadas += 1
    db.commit()
    return {"aceptadas": aceptadas, "duplicadas": duplicadas}
