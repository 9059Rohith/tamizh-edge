"""Generate credentials for a private pilot. Never commit .env."""

import secrets
from pathlib import Path

path = Path(__file__).resolve().parents[1] / ".env"
with path.open("x") as f:
    for k in ("ADMIN_PASSWORD", "DRIVER_PASSWORD", "POSTGRES_PASSWORD", "JWT_SECRET"):
        print(k + "=" + secrets.token_hex(24), file=f)
print("Created .env. Keep this file private.")
