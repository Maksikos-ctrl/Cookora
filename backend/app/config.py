from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    database_url: str = "postgresql+psycopg://cookora:cookora@localhost:5432/cookora"

    # Read by the Anthropic SDK itself; kept here only to report whether AI is available.
    anthropic_api_key: str = ""
    anthropic_model: str = "claude-opus-5-6"
    ai_daily_limit: int = 100

    google_maps_api_key: str = ""

    firebase_project_id: str = ""
    # Shared secret for trying the backend without Firebase. Leave empty in production.
    dev_token: str = ""


@lru_cache
def get_settings() -> Settings:
    return Settings()
