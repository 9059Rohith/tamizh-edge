"""Fetch only pinned model binaries, validate every file before installation."""

import hashlib, json, concurrent.futures, urllib.request
from pathlib import Path

root = Path(__file__).resolve().parents[1]


def fetch(item):
    p = root / item["path"]
    if p.exists() and hashlib.sha256(p.read_bytes()).hexdigest() == item["sha256"]:
        return
    p.parent.mkdir(exist_ok=True, parents=True)
    req = urllib.request.Request(item["url"], headers={"User-Agent": "TamizhEdge/0.1"})
    data = urllib.request.urlopen(req, timeout=300).read()
    if hashlib.sha256(data).hexdigest() != item["sha256"]:
        raise ValueError("Unexpected hash for " + p.name)
    p.write_bytes(data)
    print("Verified", p.name)


if __name__ == "__main__":
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        list(pool.map(fetch, json.loads((root / "models.json").read_text())["files"]))
