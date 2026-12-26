#!/usr/bin/env python3
"""Build a schema 1 .poepack from local, curated JSON/JSONL inputs."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import tempfile
from urllib.parse import urlsplit
import zipfile


LANGUAGE_TAG = re.compile(r"[a-z]{2,3}(?:-[A-Z][a-z]{3})?(?:-(?:[A-Z]{2}|[0-9]{3}))?")


def valid_language(value):
    return isinstance(value, str) and LANGUAGE_TAG.fullmatch(value) is not None


PACK_SEGMENT = re.compile(r"[a-z0-9](?:[a-z0-9-]*[a-z0-9])?")
MANIFEST_LIMIT = 64 * 1024
ROW_LIMIT = 1024 * 1024
TOTAL_LIMIT = 512 * 1024 * 1024
ARCHIVE_LIMIT = 128 * 1024 * 1024
PUBLIC_LICENSES = {
    "PD-GLOBAL": {"Public Domain"},
    "PD-CN-US-ONLY": {"Public Domain"},
    "LICENSED": {"CC0-1.0", "CC BY 4.0", "CC BY-SA 4.0", "MIT"},
}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def unique_object(pairs):
    obj = dict(pairs)
    require(len(obj) == len(pairs), "duplicate JSON key")
    return obj


def parse(raw):
    obj = json.loads(raw.decode("utf-8"), object_pairs_hook=unique_object)
    require(isinstance(obj, dict), "expected a JSON object")
    return obj


def encode(obj):
    text = json.dumps(obj, sort_keys=True, separators=(",", ":"), ensure_ascii=False, allow_nan=False)
    return (text + "\n").encode("utf-8")


def metadata(path):
    with path.open("rb") as stream:
        raw = stream.read(MANIFEST_LIMIT + 1)
    require(len(raw) <= MANIFEST_LIMIT, f"{path.name} exceeds 64 KiB")
    return parse(raw), hashlib.sha256(raw).hexdigest()


def fields(obj, required, optional=()):
    missing = set(required) - obj.keys()
    if missing:
        raise ValueError(f"missing fields {sorted(missing)}")
    require(obj.keys() <= set(required) | set(optional), "unknown field")


def text(value, name, limit, blank=False):
    require(isinstance(value, str) and len(value) <= limit and "\0" not in value
            and (blank or value.strip()), f"invalid {name}")


def identifier(value, name):
    text(value, name, 256)
    require(not re.search(r"[\s\x00-\x1f\x7f-\x9f]", value), f"invalid {name}")


def validate_manifest(obj):
    fields(obj, ("pack_id", "name", "schema_version", "content_version", "languages",
                 "license", "jurisdiction_tier", "attribution"), ("source_url",))
    for key, limit in {"pack_id": 255, "name": 256, "content_version": 64, "license": 256,
                       "jurisdiction_tier": 64, "attribution": 16384}.items():
        text(obj[key], key, limit)
    if obj.get("source_url") is not None:
        text(obj["source_url"], "source_url", 2048)
    segments = obj["pack_id"].split(".")
    require(len(segments) >= 2 and all(PACK_SEGMENT.fullmatch(s) for s in segments), "invalid pack_id")
    require(type(obj["schema_version"]) is int and obj["schema_version"] == 1, "expected schema 1")
    langs = obj["languages"]
    require(isinstance(langs, list) and langs and all(valid_language(lang) for lang in langs)
            and len(set(langs)) == len(langs), "invalid languages")
    tier = obj["jurisdiction_tier"]
    if tier == "USER-PRIVATE":
        require(obj["license"] == "Private", "local drafts require license Private")
    else:
        require(obj["license"] in PUBLIC_LICENSES.get(tier, ()), "unrecognized distribution terms")


def verify_review(path, digests):
    # Pin the approval to the input bytes, including attribution and distribution scope.
    review, _ = metadata(path)
    fields(review, ("reviewed_by", "basis", "redistribution_approved", "inputs_sha256"))
    text(review["reviewed_by"], "reviewed_by", 256)
    text(review["basis"], "basis", 16384)
    require(review["redistribution_approved"] is True, "redistribution not approved")
    require(review["inputs_sha256"] == digests, "approval does not cover these exact inputs")


def validate_row(obj, manifest, poem_keys, translation_keys, translation):
    key = obj.get("canonical_key")
    identifier(key, "canonical_key")
    if translation:
        fields(obj, ("canonical_key", "target_lang", "provider", "translator_credit", "translated_lines"),
               ("translated_title", "style", "source_url"))
        require(key in poem_keys, "translation refers to a missing poem")
        require(valid_language(obj["target_lang"]), "invalid target_lang")
        identifier(obj["provider"], "provider")
        require(obj["provider"].startswith("preset:") and len(obj["provider"]) > 7, "expected preset:…")
        text(obj["translator_credit"], "translator_credit", 1024)
        identity = (key, obj["target_lang"], obj["provider"])
        require(identity not in translation_keys, "duplicate translation")
        translation_keys.add(identity)
        lines = obj["translated_lines"]
    else:
        fields(obj, ("canonical_key", "lang", "title", "author", "lines"),
               ("subtitle", "author_en", "era", "form", "themes", "anthologies",
                "notes", "quality_score", "source_url"))
        require(key not in poem_keys, "duplicate canonical_key")
        poem_keys.add(key)
        require(obj["lang"] in manifest["languages"], "undeclared lang")
        text(obj["title"], "title", 1024)
        text(obj["author"], "author", 256)
        score = obj.get("quality_score", 50)
        require(type(score) in (float, int) and 0 <= score <= 100, "invalid quality_score")
        for field in ("themes", "anthologies", "notes"):
            items = obj.get(field, [])
            note = field == "notes"
            require(isinstance(items, list) and len(items) <= (4096 if note else 128), f"invalid {field}")
            for item in items:
                text(item, field, 8192 if note else 256, blank=note)
            require(note or len(set(items)) == len(items), f"duplicate {field}")
        lines = obj["lines"]
    require(isinstance(lines, list) and 1 <= len(lines) <= 8192, "invalid line count")
    for line in lines:
        text(line, "line", 8192, blank=True)
        require("\n" not in line and "\r" not in line, "embedded line break")
    require(any(line.strip() for line in lines), "empty poem or translation")
    for field, limit in {"subtitle": 1024, "author_en": 256, "era": 256, "form": 256,
                         "translated_title": 1024, "style": 256, "source_url": 2048}.items():
        if obj.get(field) is not None:
            text(obj[field], field, limit)
    if manifest["jurisdiction_tier"] != "USER-PRIVATE":
        source = obj.get("source_url") or ""
        url = urlsplit(source)
        require(url.scheme == "https" and url.hostname and url.username is None and url.port != 0
                and not re.search(r"[\s\x00-\x1f\x7f-\x9f]", source),
                "public records need a source_url (HTTPS)")


def entry(name):
    # Avoid timestamps, UID/GID and file modes from the local filesystem.
    info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
    info.create_system = 3
    info.external_attr = 0o100644 << 16
    info.compress_type = zipfile.ZIP_DEFLATED
    return info


def write_archive(folder, archive, manifest, digests):
    poem_keys, translation_keys = set(), set()
    checksums = {}
    total = 0
    for name in ("poems.jsonl", "translations.jsonl"):
        path = folder / name
        translation = name == "translations.jsonl"
        if translation and not path.exists():
            continue
        original, normalized = hashlib.sha256(), hashlib.sha256()
        count = 0
        with path.open("rb") as src, archive.open(entry(name), "w") as dst:
            while raw := src.readline(ROW_LIMIT + 3):
                count += 1
                try:
                    require(count <= 500_000, "too many records")
                    require(len(raw.removesuffix(b"\n").removesuffix(b"\r")) <= ROW_LIMIT, "record too long")
                    obj = parse(raw)
                    validate_row(obj, manifest, poem_keys, translation_keys, translation)
                    data = encode(obj)
                    require(len(data) - 1 <= ROW_LIMIT, "normalized record too long")
                except (ValueError, RecursionError) as exc:
                    raise ValueError(f"{name}:{count}: {exc}") from exc
                total += len(data)
                require(total <= TOTAL_LIMIT, "pack exceeds uncompressed limit")
                original.update(raw)
                normalized.update(data)
                dst.write(data)
        require(count > 0, f"empty {name}")
        digests[name] = original.hexdigest()
        checksums[name] = normalized.hexdigest()
    if manifest["jurisdiction_tier"] != "USER-PRIVATE":
        verify_review(folder / "review.json", digests)
    data = encode({**manifest, "sha256": checksums})
    require(len(data) <= MANIFEST_LIMIT and total + len(data) <= TOTAL_LIMIT, "manifest or pack too large")
    archive.writestr(entry("manifest.json"), data)
    for info in archive.infolist():
        require(info.file_size <= info.compress_size * 200, f"compression ratio too high in {info.filename}")


def build_pack(folder: Path, output: Path):
    require(output.suffix == ".poepack", "expected a .poepack output path")
    manifest, digest = metadata(folder / "manifest.json")
    validate_manifest(manifest)
    output.parent.mkdir(parents=True, exist_ok=True)
    tmp = tempfile.NamedTemporaryFile(dir=output.parent, delete=False)
    path = Path(tmp.name)
    try:
        with tmp, zipfile.ZipFile(tmp, "w") as archive:
            write_archive(folder, archive, manifest, {"manifest.json": digest})
        require(path.stat().st_size <= ARCHIVE_LIMIT, "pack exceeds archive limit")
        path.replace(output)
    finally:
        path.unlink(missing_ok=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    try:
        build_pack(args.folder, args.output)
    except (ValueError, RecursionError, OSError) as error:
        parser.exit(1, f"build_pack: {error}\n")
    print(f"{args.output} ({args.output.stat().st_size} bytes)")
