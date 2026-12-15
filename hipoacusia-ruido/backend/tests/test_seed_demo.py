"""Datos de demostración: cargar sin duplicar y restaurar sin tocar a los trabajadores reales."""

from sqlalchemy import func, select

from app import seed_demo
from app.models import Jornada, Organizacion, Trabajador, UsuarioWeb
from app.security import verify_password
from tests.test_api import jornada


def _contar(db, modelo):
    return db.scalar(select(func.count()).select_from(modelo))


def test_cargar_dos_veces_no_duplica(db_session):
    seed_demo.cargar(db_session)
    trabajadores, jornadas = _contar(db_session, Trabajador), _contar(db_session, Jornada)
    assert trabajadores == 15 and jornadas > 0
    seed_demo.cargar(db_session)
    assert _contar(db_session, Trabajador) == trabajadores
    assert _contar(db_session, Jornada) == jornadas


def test_restaurar_conserva_al_trabajador_real_y_arregla_la_demo(client, db_session):
    seed_demo.cargar(db_session)
    org = db_session.scalar(select(Organizacion).where(Organizacion.codigo_invitacion == seed_demo.ORG_CODIGO))

    # Un celular real se registra con el código de la demo y envía una jornada.
    r = client.post("/api/v1/trabajadores/registro", json={
        "alias": "arely-celular", "ocupacion": "chofer", "codigo_invitacion": seed_demo.ORG_CODIGO,
        "comparte_con_organizacion": True, "nombre": "Arely"})
    assert r.status_code == 201, r.text
    real_id = r.json()["trabajador_id"]
    headers = {"Authorization": f"Bearer {r.json()['token']}"}
    assert client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada(dosis=40.0)]}, headers=headers).status_code == 200

    # Se desordena la demo: cambian el nombre, una contraseña y se borra un trabajador inventado.
    org.nombre = "Otro nombre"
    org.min_group_size = 9
    usuario = db_session.scalar(select(UsuarioWeb).where(UsuarioWeb.email == seed_demo.ORG_EMAIL))
    usuario.password_hash = "x"
    usuario.debe_cambiar_password = True
    demo = db_session.scalar(select(Trabajador).where(Trabajador.alias == "demo-chofer-2"))
    db_session.query(Jornada).filter(Jornada.trabajador_id == demo.id).delete()
    db_session.delete(demo)
    db_session.commit()

    seed_demo.cargar(db_session, restaurar=True)

    db_session.refresh(org)
    assert org.nombre == seed_demo.ORG_NOMBRE and org.min_group_size == 5 and org.es_demo
    db_session.refresh(usuario)
    assert verify_password(seed_demo.ORG_PASSWORD, usuario.password_hash)
    assert usuario.debe_cambiar_password is False
    # Vuelven los 15 inventados y el real sigue, con su jornada.
    assert _contar(db_session, Trabajador) == 16
    real = db_session.get(Trabajador, real_id)
    assert real is not None and real.nombre == "Arely"
    assert db_session.scalar(select(func.count()).select_from(Jornada).where(Jornada.trabajador_id == real_id)) == 1
    # Y el panel sigue funcionando con la cuenta de ejemplo.
    login = client.post("/api/v1/auth/login", json={"email": seed_demo.ORG_EMAIL, "password": seed_demo.ORG_PASSWORD})
    assert login.status_code == 200


def test_restaurar_no_borra_un_real_con_alias_de_demo(client, db_session):
    seed_demo.cargar(db_session)
    r = client.post("/api/v1/trabajadores/registro", json={
        "alias": "demo-chofer-1", "ocupacion": "chofer", "codigo_invitacion": seed_demo.ORG_CODIGO,
        "comparte_con_organizacion": False})
    assert r.status_code == 201, r.text
    seed_demo.cargar(db_session, restaurar=True)
    assert db_session.get(Trabajador, r.json()["trabajador_id"]) is not None
    assert _contar(db_session, Trabajador) == 16


def test_demo_solo_dos_con_nombre_y_riesgos_fijos(db_session):
    """Estado que se muestra en la defensa: solo Chofer 01 (ALTO), 02 (MEDIO), 03 y 04 salen con nombre
    (el quinto es un celular real); los otros 11 no aceptan mostrarlo pero siguen contando en el reporte de grupo."""
    from app.domain.risk import classify_worker
    from app.routers.organizaciones import _summary

    seed_demo.cargar(db_session)
    todos = list(db_session.scalars(select(Trabajador)))
    con_nombre = {w.nombre: w for w in todos if w.comparte_con_organizacion}
    assert set(con_nombre) == {"Prueba Chofer 01", "Prueba Chofer 02", "Prueba Chofer 03", "Prueba Chofer 04"}
    assert len(todos) == 15 and all(w.nombre is None for w in todos if not w.comparte_con_organizacion)

    def riesgo(w):
        js = db_session.scalars(select(Jornada).where(Jornada.trabajador_id == w.id))
        return classify_worker([_summary(j) for j in js]).nivel

    assert riesgo(con_nombre["Prueba Chofer 01"]) == "alto"
    assert riesgo(con_nombre["Prueba Chofer 02"]) == "medio"
