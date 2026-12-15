from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app import config
from app.db import Base, engine
from app.routers import auth, calibracion, organizaciones, sync, usuarios

@asynccontextmanager
async def lifespan(_: FastAPI):
    # Desarrollo. Para producción se pasará a migraciones (Alembic).
    Base.metadata.create_all(engine)
    yield


app = FastAPI(title="API de SonoDosis (dosis de ruido ocupacional)", version="0.1.0", lifespan=lifespan)
app.add_middleware(
    CORSMiddleware,
    allow_origins=config.CORS_ORIGINS,
    allow_methods=["GET", "POST"],
    allow_headers=["Authorization", "Content-Type"],
)

for r in (auth.router, calibracion.router, sync.router, organizaciones.router, usuarios.router):
    app.include_router(r)


@app.get("/health")
def health():
    return {"ok": True}
