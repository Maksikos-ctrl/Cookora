import hmac
from functools import lru_cache
from typing import Annotated

import jwt
from fastapi import Depends, Header, HTTPException, status

from .config import Settings, get_settings

FIREBASE_KEYS_URL = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"


@lru_cache
def firebase_keys() -> jwt.PyJWKClient:
    return jwt.PyJWKClient(FIREBASE_KEYS_URL, cache_keys=True)


def current_user(
    settings: Annotated[Settings, Depends(get_settings)],
    authorization: Annotated[str, Header()] = "",
) -> str:
    unauthorized = HTTPException(status.HTTP_401_UNAUTHORIZED, "Invalid or missing token")
    scheme, _, token = authorization.partition(" ")
    if scheme.lower() != "bearer" or not token:
        raise unauthorized

    if settings.dev_token and hmac.compare_digest(token.encode(), settings.dev_token.encode()):
        return "dev"

    if not settings.firebase_project_id:
        raise unauthorized
    try:
        claims = jwt.decode(
            token,
            firebase_keys().get_signing_key_from_jwt(token).key,
            algorithms=["RS256"],
            audience=settings.firebase_project_id,
            issuer=f"https://securetoken.google.com/{settings.firebase_project_id}",
            options={"require": ["exp", "iat", "sub"]},
        )
    except jwt.PyJWTError as error:
        raise unauthorized from error
    if not claims["sub"]:
        raise unauthorized
    return claims["sub"]


CurrentUser = Annotated[str, Depends(current_user)]
