"""Datos de DEMOSTRACIÓN para recorrer el panel sin esperar a tener mediciones reales.

    python -m app.seed_demo               # carga lo que falte; nunca borra nada
    python -m app.seed_demo --restaurar   # vuelve a dejar la organización de ejemplo como al principio

Crea (si no existen): un administrador, una organización de prueba marcada como DEMO con su código de invitación,
un usuario de esa organización, 15 trabajadores SIMULADOS (6 choferes, 6 mecánicos y 3 soldadores, en 3
turnos) con jornadas inventadas de los últimos 14 días, y un grupo de micrófono con un modelo y un perfil de
calibración de ejemplo. Solo 4 trabajadores aceptan mostrar su nombre ("Prueba Chofer 01", con riesgo ALTO, "Prueba Chofer 02",
con riesgo MEDIO, y "Prueba Chofer 03" y "04"); los otros 11 no lo aceptan, pero igual cuentan en el reporte de
grupo. El quinto nombre visible de la demostración es el celular real registrado con el alias "ArelyZam", que
no pertenece al seed y que `--restaurar` no toca: sin él la lista de trabajadores sale oculta (mínimo 5).

IMPORTANTE: todo es inventado, NO son mediciones ni personas reales (los nombres son "Prueba ..."). La organización
queda con `es_demo = True`, y el panel y los CSV lo dicen en pantalla. Solo se ejecuta con una base SQLite local,
para que estas claves de ejemplo nunca terminen en un servidor real. Se puede repetir sin duplicar nada.

`--restaurar` sirve si la demostración se desordenó: devuelve la organización DEMO a su nombre y su código, las
contraseñas de las cuentas de ejemplo a las de siempre, y borra y vuelve a crear SOLO los 15 trabajadores inventados
(con fechas de los últimos 14 días). Los trabajadores registrados desde un celular y sus jornadas no se tocan.

Con la app Android: regístrate con el código de invitación que imprime este script y la ocupación "chofer".
"""

import random
import sys
import uuid
from datetime import datetime, timedelta, timezone

from sqlalchemy import delete, select

from app import config
from app.db import Base, SessionLocal, engine
from app.models import (
    Alerta,
    Auditoria,
    GrupoMicrofono,
    Jornada,
    ModeloTelefono,
    Organizacion,
    PerfilCalibracion,
    Trabajador,
    UsuarioWeb,
)
from app.security import hash_password, hash_worker_token

ADMIN_EMAIL = "admin@demo.local"
ADMIN_PASSWORD = "demo-admin-1234"
ORG_EMAIL = "sindicato@demo.local"
ORG_PASSWORD = "demo-sindicato-1234"
ORG_NOMBRE = "Sindicato de choferes"
ORG_CODIGO = "DEMO-CHOFERES"
DIAS = 14

TURNOS = ["mañana", "tarde", "noche"]  # 5 personas por turno: cada turno alcanza el mínimo para publicarse
# (puesto, cuántos, nivel medio de la jornada en dB(A): inventado, solo para que haya variedad de riesgo)
PUESTOS = [("chofer", 6, 85.0), ("mecánico", 6, 82.0), ("soldador", 3, 89.0)]
# Solo estas personas aceptan mostrar su nombre; el resto cuenta en el reporte de grupo pero no sale con nombre.
SI_COMPARTEN = {"Prueba Chofer 01", "Prueba Chofer 02", "Prueba Chofer 03", "Prueba Chofer 04"}
# Nivel medio fijo (dB(A)) para que el riesgo de esas dos sea siempre el mismo: 01 -> ALTO, 02 -> MEDIO.
NIVEL_FIJO = {"Prueba Chofer 01": 91.0, "Prueba Chofer 02": 85.5}


def _usuario(db, email: str, password: str, rol: str, org_id: int | None, restaurar: bool = False) -> UsuarioWeb:
    u = db.scalar(select(UsuarioWeb).where(UsuarioWeb.email == email))
    if u is not None and restaurar:
        u.password_hash = hash_password(password)
        u.rol = rol
        u.organizacion_id = org_id
        u.debe_cambiar_password = False
    if u is None:
        u = UsuarioWeb(
            email=email,
            password_hash=hash_password(password),
            rol=rol,
            organizacion_id=org_id,
            debe_cambiar_password=False,
        )
        db.add(u)
        db.flush()
    return u


def _jornadas_simuladas(rng: random.Random, nivel_medio: float, turno: str, nivel_fijo: float | None = None) -> list[dict]:
    """Una jornada por día hábil. El nivel medio de cada persona varía un poco para que haya riesgos distintos."""
    ahora = datetime.now(timezone.utc).replace(minute=0, second=0, microsecond=0)
    media = nivel_medio + rng.uniform(-4.0, 4.0)
    if nivel_fijo is not None:
        media = nivel_fijo
    hora_inicio = {"mañana": 6, "tarde": 14, "noche": 22, "rotativo": 8}[turno]
    out = []
    for d in range(1, DIAS + 1):
        dia = ahora - timedelta(days=d)
        if dia.weekday() == 6:  # domingo: sin jornada
            continue
        horas = rng.uniform(6.0, 9.0)
        inicio = dia.replace(hour=hora_inicio)
        nivel = rng.gauss(media, 2.0)  # nivel equivalente de la jornada
        dosis = 100.0 * (horas / 8.0) * 2 ** ((nivel - 85.0) / 3.0)
        insuficiente = rng.random() < 0.08
        out.append(
            {
                "inicio": inicio,
                "fin": inicio + timedelta(hours=horas),
                "laeq_db": round(nivel, 1),
                "dosis": round(dosis, 1),
                "dosis_low": round(dosis / 2.0, 1),
                "dosis_high": round(dosis * 2.0, 1),
                "estado": "insufficient_data" if insuficiente else "determined",
                "cobertura": round(rng.uniform(0.4, 0.7) if insuficiente else rng.uniform(0.85, 1.0), 2),
                "n_bolsillo": rng.choice([0, 0, 600, 1800, 3600]),
            }
        )
    return out


def _token_demo(alias: str) -> str:
    """Marca de los trabajadores inventados: nadie puede iniciar sesión con ella y así se distinguen de los reales."""
    return hash_worker_token(f"demo-no-usable-{alias}")


def _alias_demo() -> list[str]:
    return [f"demo-{puesto.replace('á', 'a')}-{i}" for puesto, cuantos, _ in PUESTOS for i in range(1, cuantos + 1)]


def _borrar_trabajadores_demo(db, org_id: int) -> int:
    """Borra los trabajadores inventados y sus jornadas. Solo los que tienen la marca de demo: un celular real
    que se registró con un alias parecido tiene otro token y no se toca."""
    borrados = 0
    for alias in _alias_demo():
        w = db.scalar(select(Trabajador).where(
            Trabajador.alias == alias, Trabajador.organizacion_id == org_id, Trabajador.token_hash == _token_demo(alias)))
        if w is None:
            continue
        ids = select(Jornada.id).where(Jornada.trabajador_id == w.id)
        db.execute(delete(Alerta).where(Alerta.jornada_id.in_(ids)))
        db.execute(delete(Jornada).where(Jornada.trabajador_id == w.id))
        db.delete(w)
        borrados += 1
    db.flush()
    return borrados


def cargar(db, restaurar: bool = False) -> None:
    """Carga los datos de demostración en la sesión `db` (y confirma). Con `restaurar`, ver el comentario de arriba."""
    rng = random.Random(2026)  # siempre los mismos datos inventados
    org = db.scalar(select(Organizacion).where(Organizacion.codigo_invitacion == ORG_CODIGO))
    if org is None:
        org = Organizacion(
            nombre=ORG_NOMBRE, tipo="sindicato", codigo_invitacion=ORG_CODIGO, min_group_size=5, es_demo=True
        )
        db.add(org)
        db.flush()
    org.es_demo = True
    if restaurar:
        org.nombre = ORG_NOMBRE
        org.tipo = "sindicato"
        org.min_group_size = 5
    admin = _usuario(db, ADMIN_EMAIL, ADMIN_PASSWORD, "admin", None, restaurar)
    _usuario(db, ORG_EMAIL, ORG_PASSWORD, "organizacion", org.id, restaurar)

    if restaurar:
        _borrar_trabajadores_demo(db, org.id)

    # Se buscan por su marca de demo (no solo por el alias), por si un celular real eligió un alias parecido.
    if db.scalar(select(Trabajador.id).where(Trabajador.token_hash == _token_demo("demo-chofer-1"))) is None:
        n = 0
        for puesto, cuantos, nivel in PUESTOS:
            for i in range(1, cuantos + 1):
                nombre = f"Prueba {puesto.capitalize()} {i:02d}"
                alias = f"demo-{puesto.replace('á', 'a')}-{i}"  # igual que _alias_demo()
                turno = TURNOS[n // 5]
                n += 1
                comparte = nombre in SI_COMPARTEN
                w = Trabajador(
                    alias=alias,
                    ocupacion=puesto,
                    turno=turno,
                    organizacion_id=org.id,
                    nombre=nombre if comparte else None,
                    comparte_con_organizacion=comparte,
                    consentimiento_fecha=datetime.now(timezone.utc) if comparte else None,
                    token_hash=_token_demo(alias),  # nadie puede iniciar sesión con esto
                )
                db.add(w)
                db.flush()
                for j in _jornadas_simuladas(rng, nivel, turno, NIVEL_FIJO.get(nombre)):
                    jor = Jornada(trabajador_id=w.id, client_uuid=str(uuid.UUID(int=rng.getrandbits(128), version=4)),
                                  sin_calibrar=True, **j)
                    db.add(jor)
                    if comparte:
                        _alertas_simuladas(db, jor)

    if db.scalar(select(GrupoMicrofono.id).where(GrupoMicrofono.descripcion == "Grupo A (DEMO)")) is None:
        g = GrupoMicrofono(descripcion="Grupo A (DEMO)")
        db.add(g)
        db.flush()
        db.add(ModeloTelefono(marca="Samsung", modelo="SM-A135F", grupo_id=g.id))
        # Sin error medido a propósito: no hay mediciones con sonómetro y el panel no debe mostrar un resultado de validación inventado.
        p = PerfilCalibracion(grupo_id=g.id, offset_db=-2.5, uncertainty_db=2.0, saturation_db=105.0)
        db.add(p)
        db.flush()
        db.add(Auditoria(usuario_id=admin.id, entidad="perfil", entidad_id=p.id, accion="crear",
                         detalle={"nota": "perfil de EJEMPLO inventado para la demostración"}))
    db.commit()


def _alertas_simuladas(db, jor: Jornada) -> None:
    """Alertas inventadas, coherentes con la dosis inventada: se llega al 50 % y al 100 % en la parte de la
    jornada que corresponde si el ritmo fue parejo. Solo para quienes comparten (como en la app real)."""
    db.flush()
    duracion = jor.fin - jor.inicio
    for umbral in (50, 100):
        if jor.dosis >= umbral:
            db.add(Alerta(jornada_id=jor.id, umbral=umbral, hora=jor.inicio + duracion * (umbral / jor.dosis)))


def main(argv: list[str] | None = None) -> int:
    argv = sys.argv[1:] if argv is None else argv
    restaurar = "--restaurar" in argv
    if not config.DATABASE_URL.startswith("sqlite"):
        print("Por seguridad, los datos de demostración solo se cargan en una base SQLite local.")
        return 1
    Base.metadata.create_all(engine)
    with SessionLocal() as db:
        cargar(db, restaurar)

    if restaurar:
        print("Organización de demostración restaurada. Tus celulares registrados y sus jornadas siguen igual.")
    print("Datos de demostración listos (todo inventado, no son mediciones).")
    print(f"  Administrador:  {ADMIN_EMAIL} / {ADMIN_PASSWORD}")
    print(f"  Organización:   {ORG_EMAIL} / {ORG_PASSWORD}")
    print(f"  Código de invitación para la app: {ORG_CODIGO}  (puesto sugerido: chofer)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
