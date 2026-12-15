"""RF10 / CU10: el panel de calibración muestra el error por modelo, sin inventar resultados."""

URL = "/api/v1/admin/validacion"


def _grupo(client, h, nombre="Grupo A"):
    return client.post("/api/v1/admin/grupos", json={"descripcion": nombre}, headers=h).json()["id"]


def _modelo(client, h, marca, modelo, grupo_id=None):
    r = client.post("/api/v1/admin/modelos", json={"marca": marca, "modelo": modelo, "grupo_id": grupo_id}, headers=h)
    assert r.status_code == 201, r.text


def _perfil(client, h, grupo_id, offset=1.0, error=None):
    body = {"grupo_id": grupo_id, "offset_db": offset, "uncertainty_db": 2.0, "saturation_db": 100.0}
    if error is not None:
        body["error_medido_db"] = error
    assert client.post("/api/v1/admin/perfiles", json=body, headers=h).status_code == 201


def test_empty_when_nothing_is_registered(client, admin_headers):
    body = client.get(URL, headers=admin_headers).json()
    assert body["modelos"] == [] and body["meta_error_db"] == 2.0


def test_model_without_group_or_profile_is_not_calibrated_and_has_no_error(client, admin_headers):
    _modelo(client, admin_headers, "Xiaomi", "Redmi 9")
    g = _grupo(client, admin_headers)
    _modelo(client, admin_headers, "Samsung", "A15", g)  # grupo sin perfil
    filas = {f["modelo"]: f for f in client.get(URL, headers=admin_headers).json()["modelos"]}
    for f in filas.values():
        assert f["calibrado"] is False and f["error_medido_db"] is None and f["dentro_de_meta"] is None
        assert f["offset_db"] is None and f["perfil_id"] is None
    assert filas["Redmi 9"]["grupo"] is None and filas["A15"]["grupo"] == "Grupo A"


def test_profile_without_measured_error_does_not_invent_one(client, admin_headers):
    g = _grupo(client, admin_headers)
    _modelo(client, admin_headers, "Samsung", "A15", g)
    _perfil(client, admin_headers, g, offset=3.0)  # sin error medido
    f = client.get(URL, headers=admin_headers).json()["modelos"][0]
    assert f["calibrado"] is True and f["offset_db"] == 3.0
    assert f["error_medido_db"] is None and f["dentro_de_meta"] is None


def test_error_is_compared_with_the_two_db_goal(client, admin_headers):
    g1, g2 = _grupo(client, admin_headers, "Bueno"), _grupo(client, admin_headers, "Malo")
    _modelo(client, admin_headers, "Samsung", "A15", g1)
    _modelo(client, admin_headers, "Motorola", "G14", g2)
    _perfil(client, admin_headers, g1, error=1.5)
    _perfil(client, admin_headers, g2, error=2.0)
    _perfil(client, admin_headers, g2, error=3.4)  # reemplaza al anterior
    filas = {f["modelo"]: f for f in client.get(URL, headers=admin_headers).json()["modelos"]}
    assert filas["A15"]["dentro_de_meta"] is True
    assert filas["G14"]["error_medido_db"] == 3.4 and filas["G14"]["dentro_de_meta"] is False
    assert filas["G14"]["perfiles_anteriores"] == 1 and filas["A15"]["perfiles_anteriores"] == 0


def test_only_admin_can_see_validation(client, make_org):
    _, org_headers = make_org("Sindicato Valid")
    assert client.get(URL).status_code == 401
    assert client.get(URL, headers=org_headers).status_code == 403
