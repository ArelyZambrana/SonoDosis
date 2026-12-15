import os
import secrets

DATABASE_URL = os.environ.get("DATABASE_URL", "sqlite:///./dev.db")
# En producción JWT_SECRET es obligatorio. En desarrollo se genera uno por proceso
# (los tokens dejan de valer al reiniciar).
JWT_SECRET = os.environ.get("JWT_SECRET") or secrets.token_urlsafe(48)
JWT_EXPIRE_MINUTES = int(os.environ.get("JWT_EXPIRE_MINUTES", "1440"))
CORS_ORIGINS = [o for o in os.environ.get("CORS_ORIGINS", "http://localhost:4200").split(",") if o]
