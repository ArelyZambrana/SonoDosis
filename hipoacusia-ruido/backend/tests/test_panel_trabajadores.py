"""Panel de empresas y sindicatos (RF08): consentimiento, lista por trabajador, riesgo, turnos y CSV."""

from tests.test_api import jornada, registrar


def registrar_comparte(client, org, nombre, puesto="chofer", turno="mañana", dosis=60.0, n_jornadas=2, comparte=True):
    body = {
        "alias": f"alias-{nombre}", "ocupacion": puesto, "turno": turno,
        "codigo_invitacion": org.codigo_invitacion, "comparte_con_organizacion": comparte, "nombre": nombre,
    }
    r = client.post("/api/v1/trabajadores/registro", json=body)
    assert r.status_code == 201, r.text
    headers = {"Authorization": f"Bearer {r.json()['token']}"}
    jornadas = [jornada(dosis=dosis, day=f"2026-11-{3 + i:02d}") for i in range(n_jornadas)]
    client.post("/api/v1/sync/jornadas", json={"jornadas": jornadas}, headers=headers)
    return headers, r.json()["trabajador_id"]


def rellenar(client, org, n, dosis=20.0):
    """n personas que aceptan compartir, para que la lista alcance el mínimo (5) y se muestre."""
    for i in range(n):
        registrar_comparte(client, org, f"Relleno {i}", dosis=dosis)


def nombres(body):
    return [t["nombre"] for t in body["trabajadores"]]


def test_consent_needs_organization_and_name(client, make_org):
    org, _ = make_org("Sindicato Consent")
    sin_org = client.post("/api/v1/trabajadores/registro", json={
        "alias": "a", "ocupacion": "chofer", "comparte_con_organizacion": True, "nombre": "Ana"})
    assert sin_org.status_code == 422
    sin_nombre = client.post("/api/v1/trabajadores/registro", json={
        "alias": "a", "ocupacion": "chofer", "codigo_invitacion": org.codigo_invitacion,
        "comparte_con_organizacion": True})
    assert sin_nombre.status_code == 422


def test_failed_consent_registration_leaves_no_account(client, make_org, db_session):
    from app.models import Trabajador

    org, _ = make_org("Sindicato Sin Cuenta")
    client.post("/api/v1/trabajadores/registro", json={
        "alias": "fantasma", "ocupacion": "chofer", "codigo_invitacion": org.codigo_invitacion,
        "comparte_con_organizacion": True})
    assert db_session.query(Trabajador).filter_by(alias="fantasma").count() == 0


def test_invalid_shift_is_rejected(client):
    r = client.post("/api/v1/trabajadores/registro", json={"alias": "a", "ocupacion": "chofer", "turno": "madrugada"})
    assert r.status_code == 422


def test_name_is_not_stored_without_consent(client, make_org, db_session):
    from app.models import Trabajador

    org, _ = make_org("Sindicato Sin Nombre")
    _, wid = registrar_comparte(client, org, "Nombre Secreto", comparte=False)
    w = db_session.get(Trabajador, wid)
    assert w.nombre is None and w.comparte_con_organizacion is False


def test_worker_list_shows_only_those_who_consented(client, make_org):
    org, headers = make_org("Sindicato Lista")
    registrar_comparte(client, org, "Ana Visible", dosis=130.0)
    registrar_comparte(client, org, "Beto Oculto", comparte=False, dosis=130.0)
    rellenar(client, org, 4)
    body = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores", headers=headers).json()
    assert body["lista_oculta"] is False
    assert "Ana Visible" in nombres(body) and len(body["trabajadores"]) == 5
    assert body["no_comparten"] == 1
    assert "Beto" not in str(body)
    ana = next(t for t in body["trabajadores"] if t["nombre"] == "Ana Visible")
    assert ana["puesto"] == "chofer" and ana["turno"] == "mañana" and ana["riesgo"] == "alto"
    assert ana["n_jornadas"] == 2 and ana["jornadas_sobre_limite"] == 2


def test_worker_list_sorted_by_risk(client, make_org):
    org, headers = make_org("Sindicato Orden")
    registrar_comparte(client, org, "Zoe Baja", dosis=20.0)
    registrar_comparte(client, org, "Ada Alta", dosis=140.0)
    registrar_comparte(client, org, "Mia Media", dosis=60.0)
    rellenar(client, org, 2)
    lista = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores", headers=headers).json()["trabajadores"]
    orden = [t["nombre"] for t in lista if not t["nombre"].startswith("Relleno")]
    assert orden == ["Ada Alta", "Mia Media", "Zoe Baja"]


def test_worker_detail_and_hidden_cases_look_the_same(client, make_org):
    org_a, ha = make_org("Sindicato Detalle A")
    org_b, hb = make_org("Sindicato Detalle B")
    _, visible = registrar_comparte(client, org_a, "Ana Visible")
    _, oculto = registrar_comparte(client, org_a, "Beto Oculto", comparte=False)
    rellenar(client, org_a, 4)
    ok = client.get(f"/api/v1/organizaciones/{org_a.id}/trabajadores/{visible}", headers=ha)
    assert ok.status_code == 200 and len(ok.json()["jornadas"]) == 2
    assert ok.json()["trabajador"]["nombre"] == "Ana Visible"
    # no compartió, no existe, o es de otra organización: la misma respuesta
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/trabajadores/{oculto}", headers=ha).status_code == 404
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/trabajadores/99999", headers=ha).status_code == 404
    assert client.get(f"/api/v1/organizaciones/{org_b.id}/trabajadores/{visible}", headers=hb).status_code == 404
    # y la otra organización no puede abrir ni la lista ni el detalle de la primera
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/trabajadores", headers=hb).status_code == 403
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/trabajadores/{visible}", headers=hb).status_code == 403


def test_individual_endpoints_need_a_web_login(client, make_org):
    org, _ = make_org("Sindicato Sin Login")
    wh, _ = registrar_comparte(client, org, "Ana Visible")
    assert client.get(f"/api/v1/organizaciones/{org.id}/trabajadores").status_code == 401
    # el token de un trabajador no sirve para el panel
    assert client.get(f"/api/v1/organizaciones/{org.id}/trabajadores", headers=wh).status_code == 401


def test_withdrawing_consent_removes_name_and_listing_but_keeps_group_stats(client, make_org, db_session):
    from app.models import Trabajador

    org, headers = make_org("Sindicato Retiro")
    wh, wid = registrar_comparte(client, org, "Ana Visible")
    for i in range(4):
        registrar_comparte(client, org, f"Otro {i}", comparte=False)
    rellenar(client, org, 5)
    r = client.post("/api/v1/trabajadores/yo/consentimiento", json={"comparte_con_organizacion": False}, headers=wh)
    assert r.status_code == 200 and r.json() == {"comparte_con_organizacion": False}
    assert db_session.get(Trabajador, wid).nombre is None
    lista = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores", headers=headers).json()
    assert lista["lista_oculta"] is False and "Ana Visible" not in nombres(lista)
    assert client.get(f"/api/v1/organizaciones/{org.id}/trabajadores/{wid}", headers=headers).status_code == 404
    rep = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert rep["general"]["n_workers"] == 10  # sigue contando en el grupo


def test_granting_consent_later_needs_name_and_organization(client, make_org):
    org, headers = make_org("Sindicato Despues")
    wh, _ = registrar_comparte(client, org, "Ana", comparte=False)
    rellenar(client, org, 4)
    url = "/api/v1/trabajadores/yo/consentimiento"
    assert client.post(url, json={"comparte_con_organizacion": True}, headers=wh).status_code == 422
    ok = client.post(url, json={"comparte_con_organizacion": True, "nombre": "Ana Pérez"}, headers=wh)
    assert ok.status_code == 200
    lista = client.get(f"/api/v1/organizaciones/{org.id}/trabajadores", headers=headers).json()["trabajadores"]
    assert "Ana Pérez" in [t["nombre"] for t in lista]
    sin_org, _ = registrar(client, "chofer")
    assert client.post(url, json={"comparte_con_organizacion": True, "nombre": "X"}, headers=sin_org).status_code == 422


def test_report_has_breakdown_by_shift(client, make_org):
    org, headers = make_org("Sindicato Turnos")
    for i in range(5):
        registrar_comparte(client, org, f"M{i}", turno="mañana", puesto="chofer")
    for i in range(5):
        registrar_comparte(client, org, f"N{i}", turno="noche", puesto="mecánico", dosis=140.0)
    body = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert set(body["por_turno"]) == {"mañana", "noche"}
    assert body["por_turno"]["noche"]["shifts_over_limit"] == 10
    assert body["trabajadores_registrados"] == 10 and body["trabajadores_que_comparten"] == 10


def test_csv_report_is_downloadable_and_safe(client, make_org):
    org, headers = make_org("Sindicato Csv")
    registrar_comparte(client, org, '=HYPERLINK("http://malo")', dosis=130.0)
    registrar_comparte(client, org, "Beto Oculto", comparte=False)
    rellenar(client, org, 4)
    r = client.get(f"/api/v1/organizaciones/{org.id}/reporte.csv", headers=headers)
    assert r.status_code == 200
    assert r.headers["content-type"].startswith("text/csv")
    assert "attachment" in r.headers["content-disposition"]
    texto = r.content.decode("utf-8-sig")
    assert "'=HYPERLINK" in texto and "\n=HYPERLINK" not in texto and ',=HYPERLINK' not in texto
    assert "Beto" not in texto
    assert "riesgo" in texto and "alto" in texto
    grupos = client.get(f"/api/v1/organizaciones/{org.id}/reporte.csv?tipo=grupos", headers=headers)
    assert grupos.status_code == 200 and "ambito" in grupos.content.decode("utf-8-sig")
    assert client.get(f"/api/v1/organizaciones/{org.id}/reporte.csv?tipo=otro", headers=headers).status_code == 422


def test_csv_needs_access_to_the_organization(client, make_org):
    org_a, _ = make_org("Sindicato Csv A")
    _, hb = make_org("Sindicato Csv B")
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/reporte.csv", headers=hb).status_code == 403
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/reporte.csv").status_code == 401


def test_demo_organization_is_marked_everywhere(client, make_org, db_session):
    org, headers = make_org("Sindicato Demo")
    org.es_demo = True
    db_session.commit()
    registrar_comparte(client, org, "Ana Demo")
    for ruta in ("reporte", "trabajadores"):
        body = client.get(f"/api/v1/organizaciones/{org.id}/{ruta}", headers=headers).json()
        assert body["es_demo"] is True and "DATOS DE PRUEBA" in body["aviso_demo"]
    r = client.get(f"/api/v1/organizaciones/{org.id}/reporte.csv", headers=headers)
    assert "DATOS DE PRUEBA" in r.content.decode("utf-8-sig")
    assert "DATOS-DE-PRUEBA" in r.headers["content-disposition"]


def test_list_is_hidden_until_enough_people_share(client, make_org):
    org, headers = make_org("Sindicato Pocos")  # mínimo 5 por defecto
    _, ana = registrar_comparte(client, org, "Ana Visible", dosis=130.0)
    rellenar(client, org, 3)  # 4 comparten: todavía por debajo del mínimo
    url = f"/api/v1/organizaciones/{org.id}"
    lista = client.get(f"{url}/trabajadores", headers=headers).json()
    assert lista["lista_oculta"] is True and lista["trabajadores"] == []
    assert lista["min_group_size"] == 5 and "5 personas" in lista["motivo_lista_oculta"]
    assert lista["no_comparten"] is None  # tampoco se dice cuántas comparten ni cuántas no
    assert "Ana" not in str(lista)
    assert client.get(f"{url}/trabajadores/{ana}", headers=headers).status_code == 404
    rep = client.get(f"{url}/reporte", headers=headers).json()
    assert rep["trabajadores_que_comparten"] is None and rep["trabajadores_registrados"] == 4
    csv_texto = client.get(f"{url}/reporte.csv", headers=headers).content.decode("utf-8-sig")
    assert "Ana" not in csv_texto and "Relleno" not in csv_texto and "5 personas" in csv_texto
    # con la quinta persona, la lista aparece
    rellenar_uno = client.post("/api/v1/trabajadores/registro", json={
        "alias": "quinta", "ocupacion": "chofer", "codigo_invitacion": org.codigo_invitacion,
        "comparte_con_organizacion": True, "nombre": "Quinta Persona"})
    assert rellenar_uno.status_code == 201
    lista = client.get(f"{url}/trabajadores", headers=headers).json()
    assert lista["lista_oculta"] is False and len(lista["trabajadores"]) == 5
    assert client.get(f"{url}/trabajadores/{ana}", headers=headers).status_code == 200


def test_list_hides_again_if_someone_withdraws(client, make_org):
    org, headers = make_org("Sindicato Baja")
    wh, _ = registrar_comparte(client, org, "Ana Visible")
    rellenar(client, org, 4)
    url = f"/api/v1/organizaciones/{org.id}/trabajadores"
    assert client.get(url, headers=headers).json()["lista_oculta"] is False
    client.post("/api/v1/trabajadores/yo/consentimiento", json={"comparte_con_organizacion": False}, headers=wh)
    assert client.get(url, headers=headers).json()["lista_oculta"] is True


def test_panel_shows_the_invitation_code_of_its_own_organization(client, make_org):
    org, headers = make_org("Sindicato Codigo")
    for ruta in ("reporte", "trabajadores"):
        body = client.get(f"/api/v1/organizaciones/{org.id}/{ruta}", headers=headers).json()
        assert body["codigo_invitacion"] == org.codigo_invitacion
    otra, _ = make_org("Sindicato Ajeno")
    assert client.get(f"/api/v1/organizaciones/{otra.id}/reporte", headers=headers).status_code == 403
