"""Compare the reobfuscated release with the actual production entries exercised in both clients."""
import hashlib
import json
import sys
from pathlib import Path
from zipfile import ZipFile

root = Path(__file__).resolve().parents[2]
out = root / "build/energy-gear"
release = root / "build/libs/sourceofmystery-1.0.0.jar"
digest = hashlib.sha256(release.read_bytes()).hexdigest()
assert len(sys.argv) == 3, "Supply native and shader run labels"
report = {"sha256": digest, "size": release.stat().st_size, "clients": []}
with ZipFile(release) as jar:
    assert jar.testzip() is None
    entries = [n for n in jar.namelist() if not n.endswith("/")]
    assert not any("SmokeCheck" in n for n in entries)
    report["production_entries"] = len(entries)
    baseline = out / "pre-change.jar"
    if baseline.exists():
        with ZipFile(baseline) as previous:
            old = {n for n in previous.namelist() if not n.endswith("/")}
            assert not old.difference(entries)
            changed = sorted(n for n in old if previous.read(n) != jar.read(n))
            assert all(n.endswith(".class") or n.endswith(("lang/en_us.json", "lang/zh_cn.json",
                       "sourceofmystery.mixins.json", "sourceofmystery.refmap.json")) for n in changed)
            report["prior_jar"] = hashlib.sha256(baseline.read_bytes()).hexdigest()
            report["changed_entries"] = changed
            report["added_entries"] = sorted(set(entries).difference(old))
    tables = [json.loads(jar.read(f"assets/sourceofmystery/lang/{lang}.json")) for lang in ("zh_cn", "en_us")]
    keys = {k for k in tables[0] if k.startswith("tooltip.sourceofmystery.gear.")}
    assert keys == {k for k in tables[1] if k.startswith("tooltip.sourceofmystery.gear.")}
    assert all(tables[0][k].count("%s") == tables[1][k].count("%s") for k in keys)
    report["bilingual_keys"] = len(keys)
    for shader, label in enumerate(sys.argv[1:]):
        folder = out / label
        checks = json.loads((folder/"energy-gear.json").read_text(encoding="utf8"))
        assert checks["shader"] == bool(shader) and checks["volume"] == 0
        assert checks["all 11 descriptions"] and all(v for k,v in checks.items() if k not in ("shader", "volume"))
        assert all((folder/f"screenshots/shield-{i}.png").stat().st_size > 1000 for i in range(9))
        assert all((folder/f"screenshots/boost-{s}.png").stat().st_size > 1000 for s in ("on","off"))
        log = (folder/"launch.log").read_text(encoding="utf8", errors="replace")
        assert "ENERGY_GEAR_OK" in log and "AssertionError" not in log
        assert "Cannot load the entity glint" not in log and "ShaderCheck掉出了这个世界" not in log
        with ZipFile(folder/"mods/sourceofmystery-shader-check.jar") as tested:
            changed = [n for n in entries if jar.read(n) != tested.read(n)]
            assert not changed, changed
        report["clients"].append({"label": label, "shaders": bool(shader), "production_match": True,
                                  "assertions": sum(v is True for k,v in checks.items() if k != "shader")})
target = out / ("sourceofmystery-energy-gear-" + digest[:12] + ".jar")
target.write_bytes(release.read_bytes())
assert hashlib.sha256(target.read_bytes()).hexdigest() == digest
report["artifact"] = target.name
(out/"verification.json").write_text(json.dumps(report, indent=2), encoding="utf8")
print(json.dumps({k:v for k,v in report.items() if not k.endswith("_entries")}, indent=2))
