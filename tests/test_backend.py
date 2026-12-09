import os, secrets, uuid, datetime, tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import pytest
from fastapi.testclient import TestClient

tmp = tempfile.TemporaryDirectory()
os.environ["DATABASE_URL"] = os.getenv(
    "TEST_DATABASE_URL", "sqlite:///" + str(Path(tmp.name) / "test.db")
)
for key in ("ADMIN_PASSWORD", "DRIVER_PASSWORD", "JWT_SECRET"):
    os.environ[key] = secrets.token_hex(24)
from backend.main import app, db, m, today


@pytest.fixture()
def api():
    assert db.url.database.endswith("test.db") or db.url.database == "edge_test"
    m.drop_all(db)
    with TestClient(app) as client:
        yield client
    db.dispose()


def auth(c, role="driver"):
    r = c.post(
        "/v1/login",
        json={"role": role, "password": os.environ[role.upper() + "_PASSWORD"]},
    )
    assert r.status_code == 200
    return {"Authorization": "Bearer " + r.json()["token"]}


def op():
    return {
        "order": 24,
        "action": "reschedule",
        "version": 1,
        "confirmed": True,
        "key": str(uuid.uuid4()),
        "day": str(today() + datetime.timedelta(days=1)),
    }


def test_auth(api):
    assert api.get("/v1/assignments").status_code in [401, 403]
    assert (
        api.post("/v1/login", json={"role": "driver", "password": "no"}).status_code
        == 401
    )
    assert (
        api.get("/v1/assignments", headers={"Authorization": "Bearer bad"}).status_code
        == 401
    )


def test_correction_and_retry(api):
    h = auth(api)
    data = op()
    for _ in range(3):
        r = api.post("/v1/operations", headers=h, json=data)
        assert r.json()["outcome"] == "accepted"
    assert api.get("/v1/operations/" + data["key"], headers=h).json() == r.json()
    s = api.get("/v1/assignments", headers=auth(api, "admin")).json()
    assert len(s["events"]) == 1
    rows = {x["id"]: x for x in s["orders"]}
    assert rows[42]["version"] == 1 and rows[24]["version"] == 2
    assert rows[24]["day"] == data["day"]
    assert (
        api.post("/v1/operations", headers=h, json={**data, "order": 42}).status_code
        == 409
    )


def test_conflict(api):
    h = auth(api)
    assert (
        api.post("/v1/operations", headers=h, json=op()).json()["outcome"] == "accepted"
    )
    assert (
        api.post("/v1/operations", headers=h, json=op()).json()["outcome"] == "conflict"
    )


@pytest.mark.parametrize(
    "patch,expected",
    [
        ({"order": 999}, "rejected"),
        ({"day": str(today())}, "expired"),
        ({"order": 46}, "conflict"),
    ],
)
def test_invalid(api, patch, expected):
    assert (
        api.post("/v1/operations", headers=auth(api), json={**op(), **patch}).json()[
            "outcome"
        ]
        == expected
    )


@pytest.mark.parametrize(
    "patch",
    [
        {"confirmed": False},
        {"day": None},
        {"action": "delete"},
        {"audio": "not allowed"},
    ],
)
def test_payload(api, patch):
    assert (
        api.post(
            "/v1/operations", headers=auth(api), json={**op(), **patch}
        ).status_code
        == 422
    )


def test_metrics(api):
    h = auth(api)
    assert (
        api.post("/v1/feedback", headers=h, json={"kind": "helpful"}).status_code == 200
    )
    assert api.get("/v1/assignments", headers=h).json()["feedback"] == {}
    assert (
        api.get("/v1/assignments", headers=auth(api, "admin")).json()["feedback"][
            "helpful"
        ]
        == 1
    )
    assert api.get("/v1/packs/manifest", headers=h).json()["graphBytes"] == 119441964


def test_concurrent(api):
    h = auth(api)
    body = op()
    with ThreadPoolExecutor(6) as pool:
        res = list(
            pool.map(
                lambda _: api.post("/v1/operations", headers=h, json=body).json(),
                range(12),
            )
        )
    assert len({r["key"] for r in res}) == 1 and all(
        r["outcome"] == "accepted" for r in res
    )
    assert len(api.get("/v1/assignments", headers=h).json()["events"]) == 1


def test_revoked_assignment(api):
    from backend.main import orders

    h = auth(api)
    with db.begin() as c:
        c.execute(
            orders.update().where(orders.c.id == 24).values(owner="different-worker")
        )
    assert (
        api.post("/v1/operations", headers=h, json=op()).json()["outcome"] == "rejected"
    )
    assert all(
        o["id"] != 24 for o in api.get("/v1/assignments", headers=h).json()["orders"]
    )
    with db.connect() as c:
        assert (
            c.scalar(
                orders.select()
                .with_only_columns(orders.c.version)
                .where(orders.c.id == 24)
            )
            == 1
        )


def test_delayed_driver_cannot_overwrite_dispatch(api):
    h = auth(api)
    admin = auth(api, "admin")
    queued = op()
    assert (
        api.post(
            "/v1/operations",
            headers=admin,
            json={**op(), "action": "deliver", "day": None},
        ).json()["outcome"]
        == "accepted"
    )
    assert (
        api.post("/v1/operations", headers=h, json=queued).json()["outcome"]
        == "conflict"
    )
    snapshot = api.get("/v1/assignments", headers=h).json()
    assert next(r for r in snapshot["orders"] if r["id"] == 24)["status"] == "Delivered"


def test_duplicate_confirm_with_new_id(api):
    h = auth(api)
    with ThreadPoolExecutor(2) as pool:
        results = list(
            pool.map(
                lambda body: api.post("/v1/operations", headers=h, json=body).json()[
                    "outcome"
                ],
                [op(), op()],
            )
        )
    assert sorted(results) == ["accepted", "conflict"]


def test_feedback_has_no_voice_or_transcript(api):
    h = auth(api)
    for key in ["audio", "transcript", "recording", "recipient"]:
        assert (
            api.post(
                "/v1/feedback", headers=h, json={"kind": "helpful", key: "redacted"}
            ).status_code
            == 422
        )
    assert (
        api.get("/v1/assignments", headers=auth(api, "admin")).json()["feedback"] == {}
    )


def test_expired_and_wrong_audience(api):
    import jwt

    for expiry, audience in [(1, "route07"), (4102444800, "wrong")]:
        token = jwt.encode(
            dict(sub="driver", exp=expiry, aud=audience),
            os.environ["JWT_SECRET"],
            algorithm="HS256",
        )
        assert (
            api.get(
                "/v1/assignments", headers={"Authorization": "Bearer " + token}
            ).status_code
            == 401
        )
