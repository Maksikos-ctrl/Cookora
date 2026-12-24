"""Google Places API (New) and Routes API. The key stays on the server."""

import math
from datetime import datetime
from typing import Any

import httpx

from .config import get_settings
from .schemas import NearbyRequest, RouteOut, RouteRequest, StoreOut

# Coarse price levels relative to an average supermarket. Used for estimates only, never shown as real prices.
CHAIN_PRICE_LEVELS = {
    "lidl": 0.9, "aldi": 0.88, "kaufland": 0.93, "biedronka": 0.88, "penny": 0.92, "netto": 0.92, "atb": 0.9,
    "tesco": 1.0, "rewe": 1.08, "edeka": 1.1, "billa": 1.08, "spar": 1.1, "albert": 1.05, "coop": 1.1,
    "carrefour": 1.02, "mercadona": 0.95, "conad": 1.02, "esselunga": 1.08, "auchan": 1.0, "silpo": 1.08,
    "continente": 0.98, "pingo doce": 1.0, "fresh": 1.08, "walmart": 0.9, "whole foods": 1.35,
}

STORE_FIELDS = ",".join(
    f"places.{field}"
    for field in ("id", "displayName", "formattedAddress", "location", "rating", "currentOpeningHours")
)


def price_level(name: str) -> float | None:
    words = f" {name.lower()} "
    return next((level for chain, level in CHAIN_PRICE_LEVELS.items() if f" {chain} " in words), None)


def distance_m(lat1: float, lon1: float, lat2: float, lon2: float) -> int:
    p1, p2 = math.radians(lat1), math.radians(lat2)
    a = (
        math.sin((p2 - p1) / 2) ** 2
        + math.cos(p1) * math.cos(p2) * math.sin(math.radians(lon2 - lon1) / 2) ** 2
    )
    return round(2 * 6_371_000 * math.asin(math.sqrt(a)))


async def _post(url: str, fields: str, body: dict[str, Any]) -> dict[str, Any]:
    headers = {"X-Goog-Api-Key": get_settings().google_maps_api_key, "X-Goog-FieldMask": fields}
    async with httpx.AsyncClient(timeout=10) as http:
        response = await http.post(url, json=body, headers=headers)
        response.raise_for_status()
        return response.json()


def parse_store(place: dict[str, Any], origin: NearbyRequest) -> StoreOut:
    name = place.get("displayName", {}).get("text", "")
    location = place["location"]
    hours = place.get("currentOpeningHours", {})
    week = hours.get("weekdayDescriptions", [])
    today = datetime.now().weekday()
    return StoreOut(
        id=place["id"],
        name=name,
        address=place.get("formattedAddress", ""),
        latitude=location["latitude"],
        longitude=location["longitude"],
        distance_m=distance_m(origin.latitude, origin.longitude, location["latitude"], location["longitude"]),
        rating=place.get("rating"),
        open_now=hours.get("openNow"),
        # Descriptions look like "Monday: 7:00 AM – 10:00 PM", starting on Monday.
        hours_today=week[today].partition(": ")[2] if len(week) == 7 else None,
        price_level=price_level(name),
    )


async def nearby(request: NearbyRequest) -> list[StoreOut]:
    data = await _post(
        "https://places.googleapis.com/v1/places:searchNearby",
        STORE_FIELDS,
        {
            "includedTypes": ["supermarket"],
            "maxResultCount": 20,
            "rankPreference": "DISTANCE",
            "languageCode": request.language,
            "locationRestriction": {
                "circle": {
                    "center": {"latitude": request.latitude, "longitude": request.longitude},
                    "radius": request.radius_m,
                }
            },
        },
    )
    return sorted((parse_store(p, request) for p in data.get("places", [])), key=lambda s: s.distance_m)


async def route(request: RouteRequest) -> RouteOut | None:
    def waypoint(latitude: float, longitude: float) -> dict[str, Any]:
        return {"location": {"latLng": {"latitude": latitude, "longitude": longitude}}}

    data = await _post(
        "https://routes.googleapis.com/directions/v2:computeRoutes",
        "routes.distanceMeters,routes.duration,routes.polyline.encodedPolyline",
        {
            "origin": waypoint(request.from_latitude, request.from_longitude),
            "destination": waypoint(request.to_latitude, request.to_longitude),
            "travelMode": "WALK",
        },
    )
    routes = data.get("routes")
    if not routes:
        return None
    best = routes[0]
    return RouteOut(
        distance_m=best.get("distanceMeters", 0),
        duration_s=int(float(best["duration"].rstrip("s"))),
        polyline=best["polyline"]["encodedPolyline"],
    )
