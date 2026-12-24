from typing import Annotated, Any, Literal

from pydantic import BaseModel, Field, StringConstraints

Language = Annotated[str, StringConstraints(pattern=r"^[a-z]{2}(-[A-Za-z]{2,4})?$")]
# About 5 MB of image data once decoded.
Base64Image = Annotated[str, StringConstraints(max_length=7_000_000)]
MediaType = Literal["image/jpeg", "image/png", "image/webp"]


class Image(BaseModel):
    data: Base64Image
    media_type: MediaType = "image/jpeg"


class ChatTurn(BaseModel):
    role: Literal["user", "assistant"]
    text: str = Field(max_length=4000)
    image: Image | None = None


class ChefContext(BaseModel):
    language: Language = "en"
    recipe: str | None = Field(default=None, max_length=8000)
    step: str | None = Field(default=None, max_length=1000)
    pantry: list[str] = Field(default_factory=list, max_length=200)
    allergens: list[str] = Field(default_factory=list, max_length=20)
    goal: str | None = Field(default=None, max_length=50)
    skill: str | None = Field(default=None, max_length=50)
    catalog: dict[str, str] = Field(default_factory=dict, max_length=200)


class ChatRequest(BaseModel):
    turns: list[ChatTurn] = Field(min_length=1, max_length=40)
    context: ChefContext = Field(default_factory=ChefContext)


class RecipeRequest(BaseModel):
    wishes: str = Field(max_length=1000)
    servings: int = Field(ge=1, le=20)
    max_minutes: int | None = Field(default=None, ge=5, le=600)
    max_budget_eur: float | None = Field(default=None, gt=0, le=1000)
    known_ingredients: list[str] = Field(default_factory=list, max_length=300)
    context: ChefContext = Field(default_factory=ChefContext)


class VisionRequest(BaseModel):
    image: Image
    language: Language = "en"
    known_ingredients: list[str] = Field(default_factory=list, max_length=300)
    recipe: str | None = Field(default=None, max_length=8000)


class GeneratedIngredient(BaseModel):
    id: str | None
    name: str
    emoji: str
    amount: float
    unit: Literal["GRAM", "ML", "PIECE", "TBSP", "TSP"]
    grams_per_piece: float
    category: Literal["VEGETABLES", "FRUIT", "MEAT_FISH", "DAIRY", "GRAINS", "HERBS", "PANTRY", "OTHER"]
    kcal_per_100g: float
    protein_per_100g: float
    fat_per_100g: float
    carbs_per_100g: float
    allergens: list[Literal["GLUTEN", "MILK", "EGGS", "FISH", "SOY", "SESAME", "NUTS", "SHELLFISH"]]


class GeneratedStep(BaseModel):
    text: str
    action: Literal["CHOP", "MIX", "BOIL", "SIMMER", "FRY", "BAKE", "REST", "SERVE"]
    tip: str | None
    done_when: str | None
    temperature_c: int | None
    timer_seconds: int | None


class GeneratedRecipe(BaseModel):
    title: str
    description: str
    cuisine: Literal["ITALIAN", "ASIAN", "AMERICAN", "SLOVAK", "UKRAINIAN", "FRENCH", "GREEK", "TURKISH", "OTHER"]
    categories: list[
        Literal["BREAKFAST", "LUNCH", "DINNER", "DESSERT", "QUICK", "BUDGET", "HIGH_PROTEIN", "VEGETARIAN"]
    ]
    difficulty: Literal["EASY", "MEDIUM", "HARD"]
    prep_minutes: int
    cook_minutes: int
    servings: int
    ingredients: list[GeneratedIngredient]
    steps: list[GeneratedStep]
    equipment: list[Literal["POT", "PAN", "OVEN", "BLENDER", "GRATER", "MICROWAVE", "AIR_FRYER"]]


class DetectedIngredient(BaseModel):
    id: str | None
    name: str
    emoji: str
    estimated_grams: float
    confidence: float


class DetectedIngredients(BaseModel):
    ingredients: list[DetectedIngredient]


class DishReview(BaseModel):
    is_food: bool
    summary: str
    appearance: int
    color: int
    texture: int
    presentation: int
    improvements: list[str]


class NearbyRequest(BaseModel):
    latitude: float = Field(ge=-90, le=90)
    longitude: float = Field(ge=-180, le=180)
    radius_m: int = Field(default=3000, ge=100, le=20000)
    language: Language = "en"


class StoreOut(BaseModel):
    id: str
    name: str
    address: str
    latitude: float
    longitude: float
    distance_m: int
    rating: float | None
    open_now: bool | None
    hours_today: str | None
    price_level: float | None


class RouteRequest(BaseModel):
    from_latitude: float = Field(ge=-90, le=90)
    from_longitude: float = Field(ge=-180, le=180)
    to_latitude: float = Field(ge=-90, le=90)
    to_longitude: float = Field(ge=-180, le=180)


class RouteOut(BaseModel):
    distance_m: int
    duration_s: int
    polyline: str


class SnapshotIn(BaseModel):
    # Version the client last saw; 0 when it has never synced.
    base_version: int = Field(ge=0)
    data: dict[str, Any]


class SnapshotOut(BaseModel):
    version: int
    data: dict[str, Any]
