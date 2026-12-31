"""
Share N Care — FastAPI Backend
Entry point. Mounts all routers and configures middleware.
"""

from contextlib import asynccontextmanager
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.middleware.trustedhost import TrustedHostMiddleware

from app.core.config import settings
from app.core.database import engine, Base
from app.api.v1 import devices, codes, connect, sessions, health
from app.core.rate_limiter import setup_rate_limiter
from app.ws.signaling import router as ws_router


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Create tables on startup
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)
    yield
    # Cleanup on shutdown
    await engine.dispose()


app = FastAPI(
    title="Share N Care API",
    version="1.0.0",
    description="Backend for Share N Care Android-to-Android remote access application.",
    docs_url="/docs" if settings.debug else None,
    redoc_url=None,
    lifespan=lifespan,
)

# CORS — tightly scoped; no wildcard in production
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins,
    allow_credentials=True,
    allow_methods=["GET", "POST", "PATCH", "DELETE"],
    allow_headers=["Authorization", "Content-Type"],
)

setup_rate_limiter(app)

# API routers
app.include_router(health.router, prefix="/api/v1", tags=["health"])
app.include_router(devices.router, prefix="/api/v1/devices", tags=["devices"])
app.include_router(codes.router, prefix="/api/v1/codes", tags=["codes"])
app.include_router(connect.router, prefix="/api/v1/connect", tags=["connect"])
app.include_router(sessions.router, prefix="/api/v1/sessions", tags=["sessions"])

# WebSocket signaling
app.include_router(ws_router, prefix="/ws", tags=["signaling"])
