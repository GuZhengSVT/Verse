import hashlib
import json
from pathlib import Path
import tempfile
import unittest
import zipfile

from build_pack import build_pack


DEMO = Path(__file__).resolve().parents[1] / "examples" / "demo"


class PackTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.src = Path(tmp.name)
        self.out = self.src / "out" / "demo.poepack"
        self.manifest = json.loads((DEMO / "manifest.json").read_bytes())
        self.poems = [json.loads(row) for row in (DEMO / "poems.jsonl").read_bytes().splitlines()]
        self.translations = [json.loads((DEMO / "translations.jsonl").read_bytes())]

    def write_inputs(self):
        (self.src / "manifest.json").write_text(json.dumps(self.manifest), encoding="utf-8")
        for name, rows in (("poems", self.poems), ("translations", self.translations)):
            (self.src / f"{name}.jsonl").write_bytes(
                b"\r\n".join(json.dumps(row).encode() for row in rows)
            )

    def write_review(self, **changes):
        digests = {f.name: hashlib.sha256(f.read_bytes()).hexdigest()
                   for f in self.src.glob("*.json*") if f.name != "review.json"}
        review = {"reviewed_by": "test", "basis": "unit test only", "redistribution_approved": True,
                  "inputs_sha256": digests, **changes}
        (self.src / "review.json").write_text(json.dumps(review), encoding="utf-8")

    def public_inputs(self):
        self.manifest.update(license="CC0-1.0", jurisdiction_tier="LICENSED")
        for row in self.poems + self.translations:
            row["source_url"] = "https://example.org/source"
        self.write_inputs()

    def test_reproducible_demo_and_digests(self):
        build_pack(DEMO, self.out)
        expected = self.out.read_bytes()
        self.write_inputs()  # CRLF input with escaped Unicode and no final newline
        build_pack(self.src, self.out)
        self.assertEqual(expected, self.out.read_bytes())
        with zipfile.ZipFile(self.out) as pack:
            self.assertEqual(set(pack.namelist()), {"poems.jsonl", "translations.jsonl", "manifest.json"})
            manifest = json.loads(pack.read("manifest.json"))
            for name, rows in (("poems.jsonl", self.poems), ("translations.jsonl", self.translations)):
                data = pack.read(name)
                self.assertTrue(data.endswith(b"\n"))
                self.assertEqual(manifest["sha256"][name], hashlib.sha256(data).hexdigest())
                self.assertEqual([json.loads(row) for row in data.splitlines()], rows)
            self.assertEqual(set(manifest["sha256"]), {"poems.jsonl", "translations.jsonl"})

    def test_no_translations(self):
        self.write_inputs()
        (self.src / "translations.jsonl").unlink()
        build_pack(self.src, self.out)
        with zipfile.ZipFile(self.out) as pack:
            self.assertEqual(set(pack.namelist()), {"poems.jsonl", "manifest.json"})
            self.assertEqual(list(json.loads(pack.read("manifest.json"))["sha256"]), ["poems.jsonl"])

    def test_invalid_manifest(self):
        original = self.manifest
        for patch in ({"schema_version": True}, {"sha256": {}}, {"languages": ["en", "en"]},
                      {"languages": ["zh_CN"]}, {"pack_id": "verse..demo"}, {"license": "unknown"}):
            with self.subTest(patch=patch):
                self.manifest = original | patch
                self.write_inputs()
                with self.assertRaises(ValueError):
                    build_pack(self.src, self.out)

    def test_invalid_record(self):
        original = self.poems[0]
        for patch in ({"canonical_key": "a b"}, {"quality_score": True}, {"quality_score": 101},
                      {"quality_score": float("nan")}, {"lang": "zh-Hant"}, {"lines": ["", " "]},
                      {"lines": ["abc\n123"]}, {"themes": ["x", "x"]}, {"title": "字" * 1025},
                      {"author": "a\x00b"}, {"era": 12}, {"unknown": True}):
            with self.subTest(field=list(patch)):
                self.poems[0] = original | patch
                self.write_inputs()
                with self.assertRaisesRegex(ValueError, "poems.jsonl:1"):
                    build_pack(self.src, self.out)

    def test_invalid_jsonl_does_not_replace_previous_output(self):
        self.write_inputs()
        build_pack(self.src, self.out)
        previous = self.out.read_bytes()
        for raw in (b"", b"\n", b"\xff", b'{"k":1,"k":2}', b"a" * (1024 * 1024 + 1)):
            with self.subTest(length=len(raw)):
                (self.src / "poems.jsonl").write_bytes(raw)
                with self.assertRaises(ValueError):
                    build_pack(self.src, self.out)
                self.assertEqual(self.out.read_bytes(), previous)
                self.assertEqual(list(self.out.parent.iterdir()), [self.out])

    def test_duplicate_poem(self):
        self.poems.append(self.poems[0])
        self.write_inputs()
        with self.assertRaisesRegex(ValueError, "duplicate canonical_key"):
            build_pack(self.src, self.out)

    def test_excessive_compression(self):
        self.poems[0]["lines"] = ["a" * 8192] * 64
        self.write_inputs()
        with self.assertRaisesRegex(ValueError, "compression ratio"):
            build_pack(self.src, self.out)
        self.assertFalse(self.out.exists())

    def test_invalid_translation(self):
        original = self.translations[0]
        for patch in ({"canonical_key": "missing"}, {"provider": "ai:x"}, {"provider": "preset:"},
                      {"target_lang": "fr-"}, {"translated_lines": []}, {"translator_credit": ""}):
            with self.subTest(patch=patch):
                self.translations = [original | patch]
                self.write_inputs()
                with self.assertRaisesRegex(ValueError, "translations.jsonl:1"):
                    build_pack(self.src, self.out)
        self.translations = [original, original]
        self.write_inputs()
        with self.assertRaisesRegex(ValueError, "duplicate translation"):
            build_pack(self.src, self.out)

    def test_public_sources_and_terms_required(self):
        self.public_inputs()
        for url in (None, "http://example.org", "https://user:password@example.org", "https:///"):
            with self.subTest(url=url):
                self.translations[0]["source_url"] = url
                self.write_inputs()
                self.write_review()
                with self.assertRaisesRegex(ValueError, "source_url"):
                    build_pack(self.src, self.out)
        self.manifest.update(license="unknown")
        self.write_inputs()
        self.write_review()
        with self.assertRaisesRegex(ValueError, "terms"):
            build_pack(self.src, self.out)

    def test_approval_is_explicit_and_bound_to_exact_sources(self):
        self.public_inputs()
        with self.assertRaises(FileNotFoundError):
            build_pack(self.src, self.out)
        for patch in ({"reviewed_by": " "}, {"basis": ""}, {"redistribution_approved": False},
                      {"redistribution_approved": 1}, {"inputs_sha256": {}}):
            self.write_review(**patch)
            with self.assertRaises(ValueError):
                build_pack(self.src, self.out)
        self.write_review()
        build_pack(self.src, self.out)
        with zipfile.ZipFile(self.out) as pack:
            self.assertNotIn("review.json", pack.namelist())
        for obj, key in ((self.manifest, "attribution"), (self.poems[0], "title"),
                         (self.translations[0], "translator_credit")):
            obj[key] += "!"
            self.write_inputs()
            with self.assertRaisesRegex(ValueError, "approval"):
                build_pack(self.src, self.out)
            obj[key] = obj[key][:-1]
