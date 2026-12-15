from datetime import datetime, timezone

from sqlalchemy import JSON, Boolean, DateTime, Float, ForeignKey, Integer, String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from app.db import Base


def _now() -> datetime:
    return datetime.now(timezone.utc)


class Organizacion(Base):
    __tablename__ = "organizacion"
    id: Mapped[int] = mapped_column(primary_key=True)
    nombre: Mapped[str] = mapped_column(String(120))
    tipo: Mapped[str] = mapped_column(String(20))  # sindicato | empresa
    codigo_invitacion: Mapped[str] = mapped_column(String(32), unique=True)
    min_group_size: Mapped[int] = mapped_column(Integer, default=5)
    # Organización de demostración: todo lo que contiene es inventado y el panel lo dice en pantalla.
    es_demo: Mapped[bool] = mapped_column(Boolean, default=False)


class UsuarioWeb(Base):
    __tablename__ = "usuario_web"
    id: Mapped[int] = mapped_column(primary_key=True)
    email: Mapped[str] = mapped_column(String(200), unique=True)
    password_hash: Mapped[str] = mapped_column(String(300))
    rol: Mapped[str] = mapped_column(String(20))  # admin | organizacion
    organizacion_id: Mapped[int | None] = mapped_column(ForeignKey("organizacion.id"), nullable=True)
    # Verdadero con una contraseña temporal entregada por el administrador.
    debe_cambiar_password: Mapped[bool] = mapped_column(Boolean, default=False)


class Trabajador(Base):
    """Usuario de la app.

    Por defecto es un seudónimo (alias): la organización solo ve estadísticas de grupo. Si la persona acepta
    expresamente (`comparte_con_organizacion`), la organización ve su nombre, puesto, turno y el resumen de sus
    jornadas. El nombre solo se guarda mientras haya consentimiento y se borra al retirarlo.
    """

    __tablename__ = "trabajador"
    id: Mapped[int] = mapped_column(primary_key=True)
    alias: Mapped[str] = mapped_column(String(80))
    ocupacion: Mapped[str] = mapped_column(String(80))  # el "puesto" del informe
    turno: Mapped[str | None] = mapped_column(String(20), nullable=True)  # mañana | tarde | noche | rotativo
    nombre: Mapped[str | None] = mapped_column(String(120), nullable=True)
    comparte_con_organizacion: Mapped[bool] = mapped_column(Boolean, default=False)
    consentimiento_fecha: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    organizacion_id: Mapped[int | None] = mapped_column(ForeignKey("organizacion.id"), nullable=True)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True)
    creado: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now)


class GrupoMicrofono(Base):
    __tablename__ = "grupo_microfono"
    id: Mapped[int] = mapped_column(primary_key=True)
    descripcion: Mapped[str] = mapped_column(String(200))


class ModeloTelefono(Base):
    __tablename__ = "modelo_telefono"
    __table_args__ = (UniqueConstraint("marca", "modelo"),)
    id: Mapped[int] = mapped_column(primary_key=True)
    marca: Mapped[str] = mapped_column(String(60))
    modelo: Mapped[str] = mapped_column(String(80))
    grupo_id: Mapped[int | None] = mapped_column(ForeignKey("grupo_microfono.id"), nullable=True)


class PerfilCalibracion(Base):
    __tablename__ = "perfil_calibracion"
    id: Mapped[int] = mapped_column(primary_key=True)
    grupo_id: Mapped[int] = mapped_column(ForeignKey("grupo_microfono.id"))
    offset_db: Mapped[float] = mapped_column(Float)
    uncertainty_db: Mapped[float] = mapped_column(Float)
    saturation_db: Mapped[float] = mapped_column(Float)
    bandas: Mapped[dict | None] = mapped_column(JSON, nullable=True)  # corrección por banda (informe, tabla 9)
    error_medido_db: Mapped[float | None] = mapped_column(Float, nullable=True)
    vigente: Mapped[bool] = mapped_column(Boolean, default=True)
    fecha: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now)


class Jornada(Base):
    """Resumen de una jornada (RF07: solo datos agregados, nunca audio ni mediciones segundo a segundo)."""

    __tablename__ = "jornada"
    __table_args__ = (UniqueConstraint("trabajador_id", "client_uuid"),)
    id: Mapped[int] = mapped_column(primary_key=True)
    trabajador_id: Mapped[int] = mapped_column(ForeignKey("trabajador.id"))
    client_uuid: Mapped[str] = mapped_column(String(36))  # idempotencia de reintentos
    inicio: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    fin: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    laeq_db: Mapped[float | None] = mapped_column(Float, nullable=True)
    dosis_low: Mapped[float] = mapped_column(Float)
    dosis: Mapped[float] = mapped_column(Float)
    dosis_high: Mapped[float] = mapped_column(Float)
    estado: Mapped[str] = mapped_column(String(20))  # determined | insufficient_data
    cobertura: Mapped[float] = mapped_column(Float)
    n_bolsillo: Mapped[int] = mapped_column(Integer, default=0)
    sin_calibrar: Mapped[bool] = mapped_column(Boolean, default=False)


class Alerta(Base):
    """Entidad Alerta del informe (Tabla 9): jornada, hora y umbral (50 o 100 % de la dosis diaria).

    Solo se guarda de quienes aceptaron compartir sus datos con la organización, y se borra si retiran ese
    consentimiento. Como mucho una por umbral y jornada.
    """

    __tablename__ = "alerta"
    __table_args__ = (UniqueConstraint("jornada_id", "umbral"),)
    id: Mapped[int] = mapped_column(primary_key=True)
    jornada_id: Mapped[int] = mapped_column(ForeignKey("jornada.id"), index=True)
    hora: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    umbral: Mapped[int] = mapped_column(Integer)  # 50 | 100


class Auditoria(Base):
    """RF08: cada cambio de calibración queda con fecha y autor."""

    __tablename__ = "auditoria"
    id: Mapped[int] = mapped_column(primary_key=True)
    usuario_id: Mapped[int] = mapped_column(ForeignKey("usuario_web.id"))
    fecha: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_now)
    entidad: Mapped[str] = mapped_column(String(40))
    entidad_id: Mapped[int] = mapped_column(Integer)
    accion: Mapped[str] = mapped_column(String(20))
    detalle: Mapped[dict | None] = mapped_column(JSON, nullable=True)
