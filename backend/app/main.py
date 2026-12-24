import json
import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager
from typing import Annotated

import anthropic
import httpx
from fastapi import Depends, FastAPI, HTTPException, Request, status
from fastapi.responses import JSONResponse, StreamingResponse
from sqlalchemy import delete, select, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.orm import Session

from . import chef, places
from .auth import CurrentUser
from .config import Settings, get_settings
from .db import AiUsage, Base, Snapshot, get_engine, get_session, utcnow
from .schemas import (
    ChatRequest,
    DetectedIngredients,
    DishReview,
    GeneratedRecipe,
    NearbyRequest,
    RecipeRequest,
    RouteOut,
    RouteRequest,
    SnapshotIn,
    SnapshotOut,
    StoreOut,
    VisionRequest,
)

log = logging.getLogger(__name__)

MAX_BODY_BYTES = 12_000_000


@asynccontextmanager
async def lifespan(_: FastAPI) -> AsyncIterator[None]:
    Base.metadata.create_all(get_engine())
    yield


app = FastAPI(title="Cookora API", version="1.0.0", lifespan=lifespan)

Db = Annotated[Session, Depends(get_session)]
Config = Annotated[Settings, Depends(get_settings)]


@app.middleware("http")
async def limit_body(request: Request, call_next):
    if int(request.headers.get("content-length") or 0) > MAX_BODY_BYTES:
        return JSONResponse({"detail": "Request too large"}, status.HTTP_413_CONTENT_TOO_LARGE)
    return await call_next(request)


@app.exception_handler(chef.ChefError)
async def chef_error(_: Request, error: chef.ChefError) -> JSONResponse:
    return JSONResponse({"detail": f"The chef could not answer: {error}"}, status.HTTP_502_BAD_GATEWAY)


@app.exception_handler(anthropic.APIError)
async def ai_error(_: Request, error: anthropic.APIError) -> JSONResponse:
    log.error("AI provider error: %s", error)
    code = 429 if isinstance(error, anthropic.RateLimitError) else 502
    return JSONResponse({"detail": "The AI service is unavailable"}, code)


@app.exception_handler(httpx.HTTPError)
async def maps_error(_: Request, error: httpx.HTTPError) -> JSONResponse:
    log.error("Maps provider error: %s", type(error).__name__)
    return JSONResponse({"detail": "The maps service is unavailable"}, status.HTTP_502_BAD_GATEWAY)


def ai_quota(user: CurrentUser, db: Db, settings: Config) -> None:
    """Counts the request atomically, so parallel calls cannot slip past the daily limit."""
    if not settings.anthropic_api_key:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "AI is not configured on this server")
    statement = (
        insert(AiUsage)
        .values(user_id=user, day=utcnow().date(), requests=1)
        .on_conflict_do_update(
            index_elements=[AiUsage.user_id, AiUsage.day], set_={"requests": AiUsage.requests + 1}
        )
        .returning(AiUsage.requests)
    )
    used = db.execute(statement).scalar_one()
    db.commit()
    if used > settings.ai_daily_limit:
        raise HTTPException(status.HTTP_429_TOO_MANY_REQUESTS, "Daily AI limit reached")


def maps_enabled(_: CurrentUser, settings: Config) -> None:
    if not settings.google_maps_api_key:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "Maps is not configured on this server")


@app.get("/health")
def health(settings: Config) -> dict[str, bool]:
    return {"ok": True, "ai": bool(settings.anthropic_api_key), "maps": bool(settings.google_maps_api_key)}


@app.post("/v1/chef/chat", dependencies=[Depends(ai_quota)])
async def chat(request: ChatRequest) -> StreamingResponse:
    """Server-sent events: `delta` events with text, then `done`, or `error` if the answer broke off."""
    if request.turns[-1].role != "user":
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_CONTENT, "The last turn must come from the user")

    async def events() -> AsyncIterator[str]:
        try:
            async for text in chef.chat(request):
                yield f"event: delta\ndata: {json.dumps({'text': text}, ensure_ascii=False)}\n\n"
        except (chef.ChefError, anthropic.APIError) as error:
            log.error("Chat failed: %s", error)
            yield "event: error\ndata: {}\n\n"
        else:
            yield "event: done\ndata: {}\n\n"

    return StreamingResponse(events(), media_type="text/event-stream", headers={"Cache-Control": "no-store"})


@app.post("/v1/chef/recipe", dependencies=[Depends(ai_quota)])
async def recipe(request: RecipeRequest) -> GeneratedRecipe:
    return await chef.generate_recipe(request)


@app.post("/v1/vision/ingredients", dependencies=[Depends(ai_quota)])
async def vision_ingredients(request: VisionRequest) -> DetectedIngredients:
    return await chef.detect_ingredients(request)


@app.post("/v1/vision/dish", dependencies=[Depends(ai_quota)])
async def vision_dish(request: VisionRequest) -> DishReview:
    return await chef.review_dish(request)


@app.post("/v1/stores/nearby", dependencies=[Depends(maps_enabled)])
async def stores_nearby(request: NearbyRequest) -> list[StoreOut]:
    return await places.nearby(request)


@app.post("/v1/stores/route", dependencies=[Depends(maps_enabled)])
async def stores_route(request: RouteRequest) -> RouteOut:
    found = await places.route(request)
    if found is None:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "No route found")
    return found


@app.get("/v1/sync")
def pull(user: CurrentUser, db: Db) -> SnapshotOut:
    snapshot = db.get(Snapshot, user)
    return SnapshotOut(version=snapshot.version, data=snapshot.data) if snapshot else SnapshotOut(version=0, data={})


@app.put("/v1/sync")
def push(body: SnapshotIn, user: CurrentUser, db: Db) -> SnapshotOut:
    """Optimistic locking: 409 means another device was faster, so pull, merge and push again."""
    if body.base_version == 0:
        statement = insert(Snapshot).values(user_id=user, version=1, data=body.data, updated_at=utcnow())
        statement = statement.on_conflict_do_nothing()
    else:
        statement = (
            update(Snapshot)
            .where(Snapshot.user_id == user, Snapshot.version == body.base_version)
            .values(version=Snapshot.version + 1, data=body.data, updated_at=utcnow())
        )
    version = db.execute(statement.returning(Snapshot.version)).scalar_one_or_none()
    db.commit()
    if version is None:
        raise HTTPException(status.HTTP_409_CONFLICT, "Snapshot has changed")
    return SnapshotOut(version=version, data=body.data)


@app.get("/v1/account/export")
def export_account(user: CurrentUser, db: Db) -> dict:
    """GDPR: everything this server stores about the user."""
    snapshot = db.get(Snapshot, user)
    usage = db.scalars(select(AiUsage).where(AiUsage.user_id == user).order_by(AiUsage.day))
    return {
        "user_id": user,
        "kitchen": snapshot.data if snapshot else {},
        "ai_requests": {row.day.isoformat(): row.requests for row in usage},
    }


@app.delete("/v1/account", status_code=status.HTTP_204_NO_CONTENT)
def delete_account(user: CurrentUser, db: Db) -> None:
    db.execute(delete(Snapshot).where(Snapshot.user_id == user))
    db.execute(delete(AiUsage).where(AiUsage.user_id == user))
    db.commit()
