"""Wrap the two public core packs in the experimental, read-only SQLite format."""
import hashlib
import sqlite3
import tempfile
import zipfile
from contextlib import closing
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PACKS = ROOT / "packs/public"
CHUNK = 65536
LIMIT = 64 * 1024 * 1024
TABLES = {"manifest": "manifest.json", "poems": "poems.jsonl", "translations": "translations.jsonl"}


def convert(source, expected):
    if source.stat().st_size > LIMIT:
        raise ValueError("Archive too large")
    destination = ROOT / "build" / "sqlite-packs" / source.with_suffix(".sqlite").name
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=destination.parent) as temp, source.open("rb") as f:
        if hashlib.sha256(f.read()).hexdigest() != expected:
            raise ValueError(f"Unexpected edition of {source.name}")
        f.seek(0)
        db = Path(temp) / destination.name
        with zipfile.ZipFile(f) as z, closing(sqlite3.connect(db)) as conn, conn:
            names = sorted(z.namelist())
            if names not in [sorted(TABLES.values()), ["manifest.json", "poems.jsonl"]]:
                raise ValueError("Invalid entry list")
            conn.execute("PRAGMA journal_mode=DELETE")
            conn.execute("PRAGMA page_size=4096")
            conn.execute(f"PRAGMA max_page_count={LIMIT // 4096}")
            for table, name in TABLES.items():
                conn.execute(f"CREATE TABLE {table}(seq INTEGER PRIMARY KEY, data BLOB NOT NULL)")
                if name not in names:
                    continue
                if not 0 < z.getinfo(name).file_size <= (CHUNK if table == "manifest" else LIMIT):
                    raise ValueError(f"Invalid size for {name}")
                with z.open(name) as stream:
                    conn.executemany(f"INSERT INTO {table}(data) VALUES (?)",
                                     ((block,) for block in iter(lambda: stream.read(CHUNK), b"")))
        db.replace(destination)
    print(destination.relative_to(ROOT), destination.stat().st_size)


if __name__ == "__main__":
    checksums = {name: digest for digest, name in
                 (line.split() for line in (PACKS / "SHA256SUMS").read_text().splitlines())}
    for lang in ("zh", "en"):
        pack = PACKS / f"{lang}-core-classics.poepack"
        convert(pack, checksums[pack.name])
