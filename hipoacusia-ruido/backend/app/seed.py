"""Crea el primer administrador. Uso (la contraseña se lee del entorno, no se imprime):

    ADMIN_EMAIL=correo@ejemplo.com ADMIN_PASSWORD=... python -m app.seed
"""

import os
import sys

from sqlalchemy import select

from app.db import Base, SessionLocal, engine
from app.models import UsuarioWeb
from app.security import hash_password


def main() -> int:
    email, password = os.environ.get("ADMIN_EMAIL"), os.environ.get("ADMIN_PASSWORD")
    if not email or not password or len(password) < 10:
        print("Define ADMIN_EMAIL y ADMIN_PASSWORD (mínimo 10 caracteres).", file=sys.stderr)
        return 1
    Base.metadata.create_all(engine)
    with SessionLocal() as db:
        if db.scalar(select(UsuarioWeb).where(UsuarioWeb.email == email.lower())):
            print("Ese administrador ya existe.")
            return 0
        db.add(UsuarioWeb(email=email.lower(), password_hash=hash_password(password), rol="admin"))
        db.commit()
    print("Administrador creado.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
