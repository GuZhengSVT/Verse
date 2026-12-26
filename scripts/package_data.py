"""Verify the published data allowlists and create reproducible release archives."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PACKS = ROOT / "packs/public"
FONTS = ROOT / "fonts"


def checked(directory, sums, suffixes):
    paths = []
    for line in (directory / sums).read_text(encoding="utf-8").splitlines():
        digest, name = line.split("  ", 1)
        path = directory / name
        if (path.name != name or path.suffix not in suffixes or path.is_symlink()
                or path in paths or sha256(path.read_bytes()).hexdigest() != digest):
            raise ValueError(f"Invalid entry in {sums}: {name}")
        paths.append(path)
    if not paths:
        raise ValueError(f"Empty {sums}")
    return paths


def poetry():
    paths = checked(PACKS, "SHA256SUMS", {".poepack"})
    reviews = json.loads((PACKS / "reviews.json").read_bytes())
    if set(reviews) != {p.name for p in paths}:
        raise ValueError("Review list does not match checksums")
    for path in paths:
        review = reviews[path.name]
        with zipfile.ZipFile(path) as archive:
            manifest = json.loads(archive.read("manifest.json"))
            hashes = manifest.pop("sha256")
            data = json.dumps(manifest, ensure_ascii=False, sort_keys=True, separators=(",", ":")) + "\n"
            inputs = {"manifest.json": sha256(data.encode()).hexdigest(), **hashes}
            if (manifest["jurisdiction_tier"] not in {"LICENSED", "PD-CN-US-ONLY", "PD-GLOBAL"}
                    or manifest["license"] == "Private"
                    or review["redistribution_approved"] is not True
                    or review["inputs_sha256"] != inputs
                    or sorted(archive.namelist()) != sorted(inputs)
                    or any(sha256(archive.read(k)).hexdigest() != v for k, v in hashes.items())):
                raise ValueError(f"Unreviewed or modified pack: {path.name}")
    return paths + [PACKS / name for name in ("SHA256SUMS", "reviews.json", "README.md")]


def fonts():
    paths = checked(FONTS, "licenses/SHA256SUMS", {".otf", ".ttf"})
    licenses = [FONTS / "licenses" / (p.stem + ".txt") for p in paths]
    return paths + licenses + [FONTS / "licenses" / name for name in ("SHA256SUMS", "README.md")]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version")
    version = parser.parse_args().version
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        parser.error("Expected a release version such as 0.2.0")
    out = ROOT / "build/release" / version
    out.mkdir(parents=True, exist_ok=True)
    for name, folder, files in [("packs", PACKS, poetry()), ("fonts", FONTS, fonts())]:
        target = out / f"Verse-{version}-{name}.zip"
        with zipfile.ZipFile(target.with_suffix(".tmp"), "w") as archive:
            for path in sorted(files):
                entry = zipfile.ZipInfo(name + "/" + path.relative_to(folder).as_posix())
                entry.external_attr = 0o100644 << 16
                archive.writestr(entry, path.read_bytes(), compress_type=zipfile.ZIP_DEFLATED)
        target.with_suffix(".tmp").replace(target)
        print(target.name, len(files), "files")


if __name__ == "__main__":
    main()
