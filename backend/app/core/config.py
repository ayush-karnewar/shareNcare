"""
Configuration — all values come from environment variables.
Never hardcode secrets or production addresses here.
"""

from typing import List
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
    )

    # App
    debug: bool = False
    secret_key: str = "CHANGE_ME_IN_PRODUCTION"
    allowed_origins: List[str] = ["https://your-domain.com"]

    # Database
    database_url: str = "postgresql+asyncpg://snc:snc_pass@db:5432/sharencare"

    # JWT
    jwt_algorithm: str = "HS256"
    jwt_session_expire_minutes: int = 120   # 2-hour session token max

    # Connection codes
    code_ttl_seconds: int = 600             # 10 minutes
    code_length: int = 6

    # Rate limiting
    rate_limit_connect_per_minute: int = 5
    rate_limit_code_per_minute: int = 10

    # TURN server
    turn_server_url: str = "turn:your-turn-server.com:3478"
    turn_server_tls_url: str = "turns:your-turn-server.com:5349"
    turn_secret: str = "CHANGE_ME_TURN_SECRET"
    turn_credential_ttl: int = 86400        # 24 hours

    # STUN
    stun_server_url: str = "stun:stun.l.google.com:19302"


settings = Settings()
