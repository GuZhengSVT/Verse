"""Prepare the private lab inputs for SqliteDeviceRun. Never touch the reading editions."""
import hashlib
import json
from pathlib import Path
import sqlite3
from contextlib import closing

root = Path(__file__).resolve().parents[1]
out = root / "build/sqlite-device-cases"
out.mkdir(parents=True, exist_ok=True)
for lang in ("zh", "en"):
    (out / f"{lang}.sqlite").write_bytes((root / f"build/sqlite-packs/{lang}-core-classics.sqlite").read_bytes())
data = (out / "zh.sqlite").read_bytes()
(out / "short.sqlite").write_bytes(data[:100])
(out / "broken.sqlite").write_bytes(data[:-4096])
for case in ("schema", "digest", "late"):
    path = out / f"{case}.sqlite"
    path.write_bytes(data)
    with closing(sqlite3.connect(path)) as db, db:
        if case == "schema":
            db.execute("CREATE TABLE extra(value TEXT)")
            continue
        manifest = json.loads(db.execute("SELECT data FROM manifest").fetchone()[0])
        if case == "digest":
            manifest["sha256"]["poems.jsonl"] = "0" * 64
        else:
            rows = b"".join(row[0] for row in db.execute("SELECT data FROM poems ORDER BY seq")).splitlines(True)
            rows[-1] = rows[0]
            payload = b"".join(rows)
            manifest["sha256"]["poems.jsonl"] = hashlib.sha256(payload).hexdigest()
            db.execute("DELETE FROM poems")
            db.executemany("INSERT INTO poems(data) VALUES (?)",
                           ((payload[i:i+65536],) for i in range(0,len(payload),65536)))
        db.execute("UPDATE manifest SET data=?", (json.dumps(manifest,ensure_ascii=False).encode(),))
