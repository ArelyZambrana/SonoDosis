"""Alertas de 50 % y 100 % (entidad Alerta): solo de quienes comparten, y contadas por trabajador en el panel."""

from sqlalchemy import func, select

from app.models import Alerta
from tests.test_api import jornada
from tests.test_panel_trabajadores import registrar_comparte, rellenar


def con_alertas(dosis, *umbrales, day="2026-11-10"):
    j = jornada(dosis=dosis, day=day)
    horas = {50: f"{day}T10:00:00Z", 100: f"{day}T14:00:00Z"}
    j["alertas"] = [{"umbral": u, "hora": horas[u]} for u in umbrales]
    return j


def enviar(client, headers, jornadas):
    r = client.post("/api/v1/sync/jornadas", json={"jornadas": jornadas}, headers=headers)
    assert r.status_code == 200, r.text
    return r.json()


def contar(db):
    return db.scalar(select(func.count()).select_from(Alerta))


def test_panel_cuenta_alertas_de_quien_comparte(client, make_org, db_session):
    org, panel = make_org("Sindicato Alertas")
    rellenar(client, org, 4)
    ana, ana_id = registrar_comparte(client, org, "Ana", n_jornadas=0)
    enviar(client, ana, [con_alertas(120, 50, 100), con_alertas(70, 50, day="2026-11-11"), jornada(dosis=20)])
    assert contar(db_session) == 3

    lista = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores", headers=panel).json()
    fila = next(t for t in lista["trabajadores"] if t["nombre"] == "Ana")
    assert (fila["alertas_50"], fila["alertas_100"]) == (2, 1)
    otro = next(t for t in lista["trabajadores"] if t["nombre"] != "Ana")
    assert (otro["alertas_50"], otro["alertas_100"]) == (0, 0)

    # El filtro de fechas también se aplica a las alertas.
    solo_11 = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores?desde=2026-11-11&hasta=2026-11-11", headers=panel).json()
    fila = next(t for t in solo_11["trabajadores"] if t["nombre"] == "Ana")
    assert (fila["alertas_50"], fila["alertas_100"]) == (1, 0)

    ficha = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores/{ana_id}", headers=panel).json()
    assert (ficha["alertas_50"], ficha["alertas_100"]) == (2, 1)
    assert sum(len(j["alertas"]) for j in ficha["jornadas"]) == 3

    csv = client.get(f"/api/v1/organizaciones/{org.id}/reporte.csv", headers=panel).text
    assert "alertas_del_50_por_ciento,alertas_del_100_por_ciento" in csv


def test_quien_no_comparte_no_deja_alertas_en_el_servidor(client, make_org, db_session):
    org, _ = make_org("Sindicato Privado")
    headers, _ = registrar_comparte(client, org, "Beto", n_jornadas=0, comparte=False)
    r = enviar(client, headers, [con_alertas(150, 50, 100)])
    assert r["aceptadas"] == 1  # la jornada sí llega (cuenta para las estadísticas de grupo)
    assert contar(db_session) == 0  # pero sus alertas no se guardan


def test_retirar_el_consentimiento_borra_sus_alertas(client, make_org, db_session):
    org, _ = make_org("Sindicato Retiro")
    headers, _ = registrar_comparte(client, org, "Carla", n_jornadas=0)
    enviar(client, headers, [con_alertas(150, 50, 100)])
    assert contar(db_session) == 2
    r = client.post("/api/v1/trabajadores/yo/consentimiento", json={"comparte_con_organizacion": False}, headers=headers)
    assert r.status_code == 200
    assert contar(db_session) == 0


def test_borrar_la_cuenta_borra_sus_alertas(client, make_org, db_session):
    org, _ = make_org("Sindicato Baja")
    headers, _ = registrar_comparte(client, org, "Dani", n_jornadas=0)
    enviar(client, headers, [con_alertas(150, 50, 100)])
    assert client.delete("/api/v1/trabajadores/yo", headers=headers).status_code == 200
    assert contar(db_session) == 0


def test_alertas_repetidas_o_invalidas(client, make_org, db_session):
    org, _ = make_org("Sindicato Validacion")
    headers, _ = registrar_comparte(client, org, "Eli", n_jornadas=0)
    j = con_alertas(150, 50, 50, 100)  # el 50 % repetido se guarda una sola vez
    enviar(client, headers, [j])
    assert contar(db_session) == 2
    enviar(client, headers, [j])  # reintento de la misma jornada: no duplica
    assert contar(db_session) == 2
    mala = con_alertas(150, 50)
    mala["alertas"][0]["umbral"] = 75
    assert client.post("/api/v1/sync/jornadas", json={"jornadas": [mala]}, headers=headers).status_code == 422


def test_jornadas_sin_alertas_siguen_funcionando(client, make_org):
    org, _ = make_org("Sindicato Viejo")
    headers, _ = registrar_comparte(client, org, "Fede", n_jornadas=0)
    assert enviar(client, headers, [jornada()])["aceptadas"] == 1  # app vieja: sin el campo "alertas"
