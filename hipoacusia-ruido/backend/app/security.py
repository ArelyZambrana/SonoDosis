import hashlib
import hmac
import secrets
from datetime import datetime, timedelta, timezone

import jwt

from app import config

_ITER = 600_000


def hash_password(password: str) -> str:
    salt = secrets.token_bytes(16)
    dk = hashlib.pbkdf2_hmac("sha256", password.encode(), salt, _ITER)
    return f"pbkdf2_sha256${_ITER}${salt.hex()}${dk.hex()}"


def verify_password(password: str, stored: str) -> bool:
    try:
        _, iters, salt, dk = stored.split("$")
        calc = hashlib.pbkdf2_hmac("sha256", password.encode(), bytes.fromhex(salt), int(iters))
        return hmac.compare_digest(calc.hex(), dk)
    except ValueError:
        return False


def create_access_token(user_id: int, role: str, org_id: int | None) -> str:
    exp = datetime.now(timezone.utc) + timedelta(minutes=config.JWT_EXPIRE_MINUTES)
    return jwt.encode({"sub": str(user_id), "role": role, "org": org_id, "exp": exp}, config.JWT_SECRET, "HS256")


def decode_access_token(token: str) -> dict:
    return jwt.decode(token, config.JWT_SECRET, algorithms=["HS256"])


def new_worker_token() -> tuple[str, str]:
    """Devuelve (token en claro para la app, hash para guardar)."""
    token = secrets.token_urlsafe(32)
    return token, hash_worker_token(token)


def hash_worker_token(token: str) -> str:
    return hashlib.sha256(token.encode()).hexdigest()
