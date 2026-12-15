import uuid

from tests.conftest import Creds, login  # noqa: F401


def jornada(dosis=60.0, low=None, high=None, estado="determined", day="2026-11-03"):
    return {
        "client_uuid": str(uuid.uuid4()),
        "inicio": f"{day}T08:00:00Z",
        "fin": f"{day}T16:00:00Z",
        "laeq_db": 84.0,
        "dosis_low": dosis * 0.9 if low is None else low,
        "dosis": dosis,
        "dosis_high": dosis * 1.1 if high is None else high,
        "estado": estado,
        "cobertura": 0.95,
    }


def registrar(client, ocupacion, codigo=None, alias="trabajador"):
    r = client.post("/api/v1/trabajadores/registro", json={"alias": alias, "ocupacion": ocupacion, "codigo_invitacion": codigo})
    assert r.status_code == 201, r.text
    return {"Authorization": f"Bearer {r.json()['token']}"}, r.json()["trabajador_id"]


def test_login_wrong_password_and_unknown_user_look_the_same(client, admin_headers):
    a = client.post("/api/v1/auth/login", json={"email": "admin@test.local", "password": "incorrecta"})
    b = client.post("/api/v1/auth/login", json={"email": "nadie@test.local", "password": "incorrecta"})
    assert a.status_code == b.status_code == 401
    assert a.json() == b.json()


def test_protected_routes_need_token(client):
    assert client.get("/api/v1/auth/me").status_code == 401
    assert client.get("/api/v1/organizaciones/1/reporte").status_code == 401
    assert client.post("/api/v1/sync/jornadas", json={"jornadas": []}).status_code == 401


def test_calibration_flow_and_audit(client, admin_headers):
    g = client.post("/api/v1/admin/grupos", json={"descripcion": "Grupo A"}, headers=admin_headers).json()
    client.post("/api/v1/admin/modelos", json={"marca": "Samsung", "modelo": "A15", "grupo_id": g["id"]}, headers=admin_headers)

    # Sin perfil cargado todavía => sin calibrar
    r = client.get("/api/v1/calibracion/perfil", params={"marca": "samsung", "modelo": "a15"}).json()
    assert r["calibrado"] is False

    p1 = {"grupo_id": g["id"], "offset_db": 2.5, "uncertainty_db": 2.0, "saturation_db": 105}
    assert client.post("/api/v1/admin/perfiles", json=p1, headers=admin_headers).status_code == 201
    r = client.get("/api/v1/calibracion/perfil", params={"marca": "Samsung", "modelo": "A15"}).json()
    assert r["calibrado"] is True and r["perfil"]["offset_db"] == 2.5

    # Un perfil nuevo reemplaza al vigente
    client.post("/api/v1/admin/perfiles", json={**p1, "offset_db": 3.0}, headers=admin_headers)
    r = client.get("/api/v1/calibracion/perfil", params={"marca": "Samsung", "modelo": "A15"}).json()
    assert r["perfil"]["offset_db"] == 3.0

    # Modelo desconocido => sin calibrar, no error
    r = client.get("/api/v1/calibracion/perfil", params={"marca": "X", "modelo": "Y"}).json()
    assert r == {"calibrado": False, "grupo_id": None, "perfil": None}

    audit = client.get("/api/v1/admin/auditoria", headers=admin_headers).json()
    assert [a["entidad"] for a in audit].count("perfil_calibracion") == 2
    assert all(a["usuario_id"] and a["fecha"] for a in audit)


def test_org_user_cannot_edit_calibration(client, make_org):
    _, headers = make_org("Sindicato Uno")
    assert client.post("/api/v1/admin/grupos", json={"descripcion": "x"}, headers=headers).status_code == 403


def test_invalid_profile_rejected(client, admin_headers):
    g = client.post("/api/v1/admin/grupos", json={"descripcion": "G"}, headers=admin_headers).json()
    bad = {"grupo_id": g["id"], "offset_db": 99, "uncertainty_db": 2, "saturation_db": 100}
    assert client.post("/api/v1/admin/perfiles", json=bad, headers=admin_headers).status_code == 422


def test_sync_is_idempotent(client):
    headers, _ = registrar(client, "chofer")
    batch = {"jornadas": [jornada(), jornada()]}
    assert client.post("/api/v1/sync/jornadas", json=batch, headers=headers).json() == {"aceptadas": 2, "duplicadas": 0}
    assert client.post("/api/v1/sync/jornadas", json=batch, headers=headers).json() == {"aceptadas": 0, "duplicadas": 2}


def test_sync_rejects_incoherent_range(client):
    headers, _ = registrar(client, "chofer")
    bad = jornada(dosis=50, low=60, high=70)  # dosis_low > dosis
    assert client.post("/api/v1/sync/jornadas", json={"jornadas": [bad]}, headers=headers).status_code == 422


def test_delete_account_removes_worker_and_all_their_shifts(client, db_session):
    from app.models import Jornada, Trabajador

    headers, worker_id = registrar(client, "chofer", alias="se-va")
    other, other_id = registrar(client, "chofer", alias="se-queda")
    client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada(), jornada()]}, headers=headers)
    client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada()]}, headers=other)

    r = client.delete("/api/v1/trabajadores/yo", headers=headers)
    assert r.status_code == 200 and r.json() == {"jornadas_borradas": 2}

    assert db_session.get(Trabajador, worker_id) is None
    assert db_session.query(Jornada).filter_by(trabajador_id=worker_id).count() == 0
    # la otra persona no se toca
    assert db_session.get(Trabajador, other_id) is not None
    assert db_session.query(Jornada).filter_by(trabajador_id=other_id).count() == 1


def test_deleted_token_stops_working_and_cannot_delete_twice(client):
    headers, _ = registrar(client, "chofer")
    assert client.delete("/api/v1/trabajadores/yo", headers=headers).status_code == 200
    assert client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada()]}, headers=headers).status_code == 401
    assert client.delete("/api/v1/trabajadores/yo", headers=headers).status_code == 401


def test_delete_account_needs_a_worker_token(client, admin_headers):
    assert client.delete("/api/v1/trabajadores/yo").status_code == 401
    assert client.delete("/api/v1/trabajadores/yo", headers={"Authorization": "Bearer inventado"}).status_code == 401
    # un token de usuario web (administrador) tampoco sirve para borrar a un trabajador
    assert client.delete("/api/v1/trabajadores/yo", headers=admin_headers).status_code == 401


def test_register_again_after_deleting_starts_from_zero(client, db_session):
    from app.models import Jornada

    headers, _ = registrar(client, "chofer", alias="vuelve")
    client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada()]}, headers=headers)
    client.delete("/api/v1/trabajadores/yo", headers=headers)
    nuevo, nuevo_id = registrar(client, "chofer", alias="vuelve")
    assert db_session.query(Jornada).filter_by(trabajador_id=nuevo_id).count() == 0
    assert client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada()]}, headers=nuevo).status_code == 200


def test_deleting_accounts_can_push_a_group_below_the_anonymity_minimum(client, make_org):
    org, headers = make_org("Sindicato Baja")
    workers = []
    for i in range(5):
        h, _ = registrar(client, "chofer", org.codigo_invitacion, alias=f"p{i}")
        client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada()]}, headers=h)
        workers.append(h)
    assert client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()["general"]["publicado"] is True
    client.delete("/api/v1/trabajadores/yo", headers=workers[0])
    body = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert body["general"]["publicado"] is False  # 4 < k: la baja no deja el reporte con un grupo identificable


def test_bad_invite_code(client):
    r = client.post("/api/v1/trabajadores/registro", json={"alias": "a", "ocupacion": "chofer", "codigo_invitacion": "no-existe"})
    assert r.status_code == 422


def _poblar(client, org, n_workers, ocupacion="chofer", dosis=60.0, estado="determined"):
    for i in range(n_workers):
        h, _ = registrar(client, ocupacion, org.codigo_invitacion, alias=f"persona-secreta-{ocupacion}-{i}")
        client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada(dosis=dosis, estado=estado)]}, headers=h)


def test_report_published_for_large_group_without_identities(client, make_org):
    org, headers = make_org("Sindicato Uno")
    _poblar(client, org, 5, dosis=120.0)
    r = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers)
    assert r.status_code == 200
    body = r.json()
    assert body["general"]["publicado"] is True
    assert body["general"]["n_workers"] == 5
    assert body["general"]["shifts_over_limit"] == 5  # cota baja 108 % >= 100 %
    assert body["criterio"] == "NTS-002/17"
    text = r.text
    assert "persona-secreta" not in text and "trabajador_id" not in text


def test_report_suppressed_for_small_group(client, make_org):
    org, headers = make_org("Sindicato Dos")
    _poblar(client, org, 4)
    body = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert body["general"]["publicado"] is False
    assert body["general"]["motivo"] == "grupo_demasiado_pequeno"


def test_small_occupation_cannot_be_deduced_by_subtraction(client, make_org):
    org, headers = make_org("Sindicato Tres")
    _poblar(client, org, 8, ocupacion="chofer", dosis=60.0)
    _poblar(client, org, 6, ocupacion="mecanico", dosis=60.0)
    _poblar(client, org, 2, ocupacion="cobrador", dosis=200.0)
    body = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert body["general"]["publicado"] is True
    assert "cobrador" not in body["por_ocupacion"]
    # Lo publicado más "otras ocupaciones" cubre el total, y "otras" nunca queda con menos de 5.
    publicados = body["por_ocupacion"]
    assert sum(g["n_workers"] for g in publicados.values()) == body["general"]["n_workers"]
    assert all(g["n_workers"] >= 5 for g in publicados.values())
    assert "otras ocupaciones" in publicados


def test_no_breakdown_when_it_would_leak(client, make_org):
    org, headers = make_org("Sindicato Cuatro")
    _poblar(client, org, 5, ocupacion="chofer")
    _poblar(client, org, 2, ocupacion="mecanico", dosis=200.0)
    body = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert body["general"]["publicado"] is True
    assert body["por_ocupacion"] == {}


def test_org_cannot_read_another_org(client, make_org):
    org_a, headers_a = make_org("Sindicato A")
    org_b, _ = make_org("Sindicato B")
    assert client.get(f"/api/v1/organizaciones/{org_b.id}/reporte", headers=headers_a).status_code == 403
    assert client.get(f"/api/v1/organizaciones/{org_a.id}/reporte", headers=headers_a).status_code == 200


def test_admin_can_read_any_org_report(client, make_org, admin_headers):
    org, _ = make_org("Sindicato A")
    assert client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=admin_headers).status_code == 200


def test_workers_without_org_do_not_appear(client, make_org):
    org, headers = make_org("Sindicato Uno")
    for _ in range(6):
        h, _ = registrar(client, "chofer")  # sin código: no pertenecen a la organización
        client.post("/api/v1/sync/jornadas", json={"jornadas": [jornada()]}, headers=h)
    body = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).json()
    assert body["general"]["publicado"] is False


def _login_raw(client, email, password):
    return client.post("/api/v1/auth/login", json={"email": email, "password": password})


def test_org_user_flow_with_temporary_password(client, admin_headers, make_org):
    org, _ = make_org("Sindicato Uno")
    r = client.post(f"/api/v1/admin/organizaciones/{org.id}/usuarios", json={"email": "Nuevo@Test.local"}, headers=admin_headers)
    assert r.status_code == 201
    assert r.json()["email"] == "nuevo@test.local"
    temporal = r.json()["password_temporal"]

    login_resp = _login_raw(client, "nuevo@test.local", temporal)
    assert login_resp.status_code == 200 and login_resp.json()["debe_cambiar_password"] is True
    headers = {"Authorization": f"Bearer {login_resp.json()['access_token']}"}

    # Con contraseña temporal solo puede ver su perfil y cambiarla
    blocked = client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers)
    assert blocked.status_code == 403 and blocked.json()["detail"] == "cambiar_password"
    assert client.get("/api/v1/auth/me", headers=headers).status_code == 200

    nueva = "otra-clave-larga-123"
    cambiar = lambda actual, nueva_: client.post("/api/v1/auth/cambiar-password", json={"actual": actual, "nueva": nueva_}, headers=headers)  # noqa: E731
    assert cambiar("incorrecta", nueva).status_code == 403
    assert cambiar(temporal, "corta").status_code == 422
    assert cambiar(temporal, temporal).status_code == 422
    assert cambiar(temporal, nueva).status_code == 204

    assert client.get(f"/api/v1/organizaciones/{org.id}/reporte", headers=headers).status_code == 200
    assert _login_raw(client, "nuevo@test.local", temporal).status_code == 401
    assert _login_raw(client, "nuevo@test.local", nueva).json()["debe_cambiar_password"] is False


def test_create_org_user_validations(client, admin_headers, make_org):
    org, org_headers = make_org("Sindicato Uno")
    url = f"/api/v1/admin/organizaciones/{org.id}/usuarios"
    assert client.post(url, json={"email": "no-es-correo"}, headers=admin_headers).status_code == 422
    assert client.post("/api/v1/admin/organizaciones/999/usuarios", json={"email": "a@b.co"}, headers=admin_headers).status_code == 404
    assert client.post(url, json={"email": "a@b.co"}, headers=admin_headers).status_code == 201
    assert client.post(url, json={"email": "A@B.co"}, headers=admin_headers).status_code == 409
    # Un usuario de organización no puede crear otros ni listarlos
    assert client.post(url, json={"email": "c@d.co"}, headers=org_headers).status_code == 403
    assert client.get(url, headers=org_headers).status_code == 403
    lista = client.get(url, headers=admin_headers).json()
    assert [u["email"] for u in lista if u["email"] == "a@b.co"] == ["a@b.co"]


def test_audit_records_user_creation_without_password(client, admin_headers, make_org, db_session):
    from app.models import Auditoria

    org, _ = make_org("Sindicato Uno")
    r = client.post(f"/api/v1/admin/organizaciones/{org.id}/usuarios", json={"email": "x@y.co"}, headers=admin_headers)
    temporal = r.json()["password_temporal"]
    filas = db_session.query(Auditoria).filter_by(entidad="usuario_web").all()
    assert len(filas) == 1 and temporal not in str(filas[0].detalle)
