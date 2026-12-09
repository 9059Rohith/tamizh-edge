"""A single-route dispatch service. No microphone data crosses this boundary."""

import hashlib, secrets, os, json
from datetime import date, datetime, timedelta, timezone
from pathlib import Path
from uuid import UUID
from zoneinfo import ZoneInfo
from contextlib import asynccontextmanager
from typing import Literal
import jwt
import sqlalchemy as sa
from sqlalchemy.exc import IntegrityError
from fastapi import FastAPI, HTTPException, Depends
from fastapi.security import HTTPBearer
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, ConfigDict, Field

root = Path(__file__).resolve().parents[1]
db = sa.create_engine(
    os.getenv("DATABASE_URL", "sqlite:///./edge.db"), pool_pre_ping=True
)
m = sa.MetaData()
orders = sa.Table(
    "orders",
    m,
    sa.Column("id", sa.Integer, primary_key=True, autoincrement=False),
    sa.Column("recipient", sa.String, nullable=False),
    sa.Column("area", sa.String, nullable=False),
    sa.Column("window", sa.String, nullable=False),
    sa.Column("status", sa.String, nullable=False),
    sa.Column("day", sa.String, nullable=False),
    sa.Column("version", sa.Integer, nullable=False),
    sa.Column("owner", sa.String, nullable=False),
)
events = sa.Table(
    "events",
    m,
    sa.Column("key", sa.String, primary_key=True),
    sa.Column("fingerprint", sa.String),
    sa.Column("actor", sa.String),
    sa.Column("created", sa.String),
    sa.Column("result", sa.JSON),
)
notes = sa.Table(
    "feedback",
    m,
    sa.Column("id", sa.Integer, primary_key=True),
    sa.Column("kind", sa.String),
    sa.Column("created", sa.String),
)


def now():
    return datetime.now(timezone.utc)


def today():
    return now().astimezone(ZoneInfo("Asia/Kolkata")).date()


def seed():
    m.create_all(db)
    with db.begin() as c:
        if c.scalar(sa.select(sa.func.count()).select_from(orders)):
            return
        for i, name, place, slot, status in [
            (42, "Kumar", "Gandhipuram", "10:40", "Assigned"),
            (24, "Revathi", "RS Puram", "11:20", "Assigned"),
            (44, "Manikandan", "Peelamedu", "12:15", "Assigned"),
            (45, "Sundar", "Saibaba Colony", "09:15", "Delivered"),
            (46, "Jeeva", "Hope College", "09:45", "Delivered"),
        ]:
            c.execute(
                orders.insert().values(
                    id=i,
                    recipient=name,
                    area=place,
                    window=slot,
                    status=status,
                    day=str(today()),
                    version=1,
                    owner="driver",
                )
            )


@asynccontextmanager
async def lifespan(app):
    for name in ["ADMIN_PASSWORD", "DRIVER_PASSWORD", "JWT_SECRET"]:
        if len(os.environ.get(name, "")) < 12:
            raise RuntimeError("Set " + name + " (at least 12 characters)")
    seed()
    yield


app = FastAPI(title="Tamizh Edge Dispatch", version="0.1.0", lifespan=lifespan)
bearer = HTTPBearer()


def identity(token=Depends(bearer)):
    try:
        return jwt.decode(
            token.credentials,
            os.environ["JWT_SECRET"],
            algorithms=["HS256"],
            audience="route07",
            options={"require": ["exp", "sub"]},
        )["sub"]
    except jwt.InvalidTokenError:
        raise HTTPException(401, "Sign in again")


def admin(actor=Depends(identity)):
    if actor != "admin":
        raise HTTPException(403, "Supervisor access required")
    return actor


class Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Login(Strict):
    role: Literal["admin", "driver"]
    password: str = Field(max_length=256)


class Operation(Strict):
    key: UUID
    order: int = Field(ge=1, le=999999)
    version: int = Field(ge=1)
    action: Literal["reschedule", "deliver"]
    day: date | None = None
    confirmed: Literal[True]


class Feedback(Strict):
    kind: Literal["helpful", "wrong_words", "wrong_answer"]


@app.get("/health")
def health():
    with db.connect() as c:
        c.execute(sa.text("select 1"))
    return {"ok": True}


@app.post("/v1/login")
def login(body: Login):
    if not secrets.compare_digest(
        body.password.encode(), os.environ[body.role.upper() + "_PASSWORD"].encode()
    ):
        raise HTTPException(401, "Invalid credentials")
    return {
        "token": jwt.encode(
            {"aud": "route07", "sub": body.role, "exp": now() + timedelta(hours=12)},
            os.environ["JWT_SECRET"],
            algorithm="HS256",
        )
    }


@app.get("/v1/assignments")
def snapshot(actor=Depends(identity)):
    with db.connect() as c:
        rows = (
            c.execute(
                sa.select(orders)
                .where(orders.c.owner == "driver")
                .order_by(orders.c.window)
            )
            .mappings()
            .all()
        )
        log = (
            c.execute(sa.select(events).order_by(events.c.created.desc()).limit(100))
            .mappings()
            .all()
        )
        counts = (
            dict(
                c.execute(
                    sa.select(notes.c.kind, sa.func.count()).group_by(notes.c.kind)
                ).all()
            )
            if actor == "admin"
            else {}
        )
        return {
            "asOf": now().isoformat(),
            "orders": [dict(r) for r in rows],
            "events": [
                {"time": e["created"], "actor": e["actor"], **e["result"]}
                for e in log
                if actor == "admin" or e["actor"] == actor
            ],
            "feedback": counts,
        }


@app.get("/v1/operations/{key}")
def get_op(key: UUID, actor=Depends(identity)):
    with db.connect() as c:
        row = (
            c.execute(sa.select(events).where(events.c.key == str(key)))
            .mappings()
            .first()
        )
        if not row or actor not in [row.actor, "admin"]:
            raise HTTPException(404, "Operation not found")
        return row.result


@app.post("/v1/operations")
def commit(item: Operation, actor=Depends(identity)):
    key = str(item.key)
    if (item.action == "reschedule") != (item.day is not None):
        raise HTTPException(422, "Specify a date only for rescheduling")
    fp = hashlib.sha256(item.model_dump_json().encode()).hexdigest()
    try:
        with db.begin() as c:
            c.execute(
                events.insert().values(
                    key=key, actor=actor, created=now().isoformat(), fingerprint=fp
                )
            )
            row = (
                c.execute(
                    sa.select(orders).where(orders.c.id == item.order).with_for_update()
                )
                .mappings()
                .first()
            )
            outcome = "accepted"
            if not row or row.owner != "driver":
                outcome = "rejected"
            elif row.version != item.version or row.status == "Delivered":
                outcome = "conflict"
            elif item.day and (
                item.day <= today() or item.day > today() + timedelta(days=30)
            ):
                outcome = "expired"
            else:
                upd = (
                    {"status": "Delivered"}
                    if item.action == "deliver"
                    else {"day": str(item.day), "status": "Rescheduled"}
                )
                changed = c.execute(
                    orders.update()
                    .where(orders.c.id == item.order, orders.c.version == item.version)
                    .values(version=item.version + 1, **upd)
                )
                if changed.rowcount != 1:
                    outcome = "conflict"
            result = dict(
                key=key,
                order=item.order,
                action=item.action,
                day=str(item.day) if item.day else None,
                outcome=outcome,
            )
            c.execute(events.update().where(events.c.key == key).values(result=result))
            return result
    except IntegrityError:
        with db.connect() as c:
            prev = (
                c.execute(sa.select(events).where(events.c.key == key))
                .mappings()
                .first()
            )
            if prev and prev.actor == actor and prev.fingerprint == fp:
                return prev.result
            raise HTTPException(409, "Operation key already used")


@app.post("/v1/feedback")
def feedback(body: Feedback, actor=Depends(identity)):
    with db.begin() as c:
        c.execute(notes.insert().values(kind=body.kind, created=now().isoformat()))
    return {"ok": True}


@app.get("/v1/packs/manifest")
def manifest(actor=Depends(identity)):
    return json.loads((root / "models.json").read_text(encoding="utf8"))


if (root / "web/dist").exists():
    app.mount("/", StaticFiles(directory=root / "web/dist", html=True), name="console")
