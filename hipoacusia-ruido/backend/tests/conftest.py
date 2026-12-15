import secrets

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.orm import sessionmaker

from app.db import Base, get_db, make_engine
from app.main import app
from app.models import Organizacion, UsuarioWeb
from app.security import hash_password


@pytest.fixture()
def db_session():
    engine = make_engine("sqlite://")
    Base.metadata.create_all(engine)
    Session = sessionmaker(bind=engine, expire_on_commit=False)
    with Session() as s:
        yield s


@pytest.fixture()
def client(db_session):
    app.dependency_overrides[get_db] = lambda: db_session
    yield TestClient(app)  # sin `with`: no ejecuta el startup que crea dev.db
    app.dependency_overrides.clear()


class Creds:
    """Credenciales aleatorias solo para las pruebas."""

    def __init__(self, email: str):
        self.email = email
        self.password = secrets.token_urlsafe(12)


def _make_user(db, email, rol, org_id=None) -> Creds:
    c = Creds(email)
    db.add(UsuarioWeb(email=email, password_hash=hash_password(c.password), rol=rol, organizacion_id=org_id))
    db.commit()
    return c


def login(client, creds: Creds) -> dict:
    r = client.post("/api/v1/auth/login", json={"email": creds.email, "password": creds.password})
    assert r.status_code == 200, r.text
    return {"Authorization": f"Bearer {r.json()['access_token']}"}


@pytest.fixture()
def admin_headers(client, db_session):
    return login(client, _make_user(db_session, "admin@test.local", "admin"))


@pytest.fixture()
def make_org(db_session, client):
    """Crea una organización con su usuario web; devuelve (org, headers)."""

    def _make(nombre: str, min_group_size: int = 5):
        org = Organizacion(nombre=nombre, tipo="sindicato", codigo_invitacion=secrets.token_urlsafe(9), min_group_size=min_group_size)
        db_session.add(org)
        db_session.commit()
        creds = _make_user(db_session, f"{nombre.lower().replace(' ', '')}@test.local", "organizacion", org.id)
        return org, login(client, creds)

    return _make
