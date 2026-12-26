"""Check the isolated EyeLib runs against the original and repaired production jars."""
import hashlib
import json
import shutil
import sys
from pathlib import Path
from zipfile import ZipFile

root = Path(__file__).resolve().parents[2]
out = root / "build/eyelib-compat"
base = root / "build/energy-gear/sourceofmystery-energy-gear-5cae372e1421.jar"
fixed = root / "build/libs/sourceofmystery-1.0.0.jar"
before, minimal, pack, absent, earlier = sys.argv[1:]

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def files(jar):
    return {p for p in jar.namelist() if not p.endswith("/")}

def verify(label, production):
    folder = out / label
    log = (folder / "launch.log").read_text(encoding="utf8", errors="replace")
    checks = json.loads((folder / "eye-target.json").read_text(encoding="utf8"))
    assert "EYE_TARGET_OK" in log and "AssertionError" not in log
    assert checks["master"] == 0 and checks["forge"] == "47.4.21" and checks["java"] == "21.0.3"
    if label != absent:
        eye = next((folder / "mods").glob("eyelib*.jar"))
        assert sha(eye) == "470b80a81338145d259d7f9d142055421fae81121232960488e4d05bc82844fa"
        assert checks["living"] and checks["eyelib"] == "21.1.14"
    if label in (before, earlier):
        assert "ExperienceOrb" in checks["baseline"] and "ExtraEntityUpdateData.java:77" in checks["baseline"]
    elif label == absent:
        assert checks["absent"] and not list((folder / "mods").glob("eyelib*.jar"))
    else:
        assert checks["orb"] and checks["invalid_ticks"] == 60 and checks["reacquired"]
        assert "ExperienceOrb cannot be cast" not in log
    with ZipFile(folder / "mods/sourceofmystery-shader-check.jar") as tested, ZipFile(production) as release:
        assert all(tested.read(p) == release.read(p) for p in files(release))
        checks["production_files_matched"] = len(files(release))
    return checks

assert sha(base) == "5cae372e1421613d7c1fcf2c511a9f04343a1e809bfc2d548a2c1b5e8a0e234e"
with ZipFile(base) as old, ZipFile(fixed) as new:
    assert new.testzip() is None
    added = files(new) - files(old)
    assert not files(old) - files(new)
    assert added == {"com/sourceofmystery/mixin/EyeLibTargetMixin.class"}, added
    changed = [p for p in files(old) if old.read(p) != new.read(p)]
    assert set(changed) <= {"sourceofmystery.mixins.json", "sourceofmystery.refmap.json"}, changed
    config = json.loads(new.read("sourceofmystery.mixins.json"))
    config["client"].remove("EyeLibTargetMixin")
    assert config == json.loads(old.read("sourceofmystery.mixins.json"))
    assert json.loads(new.read("sourceofmystery.refmap.json")) == json.loads(old.read("sourceofmystery.refmap.json"))
report = {"original_sha256":sha(base), "sha256":sha(fixed), "size":fixed.stat().st_size,
          "added":sorted(added), "changed":sorted(changed), "runs":{}}
for label in [before, minimal, pack, absent]:
    report["runs"][label] = verify(label, base if label == before else fixed)
previous = root / "build/energy-gear/pre-change.jar"
report["earlier_sha256"] = sha(previous)
report["runs"][earlier] = verify(earlier, previous)
assert report["runs"][pack]["mods"] >= 150
assert report["runs"][pack]["live_guardian_ticks"] >= 60
saved_files = json.loads((out/"original-save-hashes.json").read_text(encoding="utf-8-sig"))
report["source_save_checks"] = {Path(row["Path"]).name: sha(Path(row["Path"])) == row["Hash"].lower()
                                for row in saved_files}
original_mods = Path("F:/AAAAmc/versions/拖入到pcl/mods")
deps = [d for d in original_mods.glob("*.jar") if not d.name.startswith("sourceofmystery-")]
for dep in deps:
    assert sha(dep) == sha(out/pack/"mods"/dep.name), dep
report["other_mod_jars_matched"] = len(deps)
dest = out / ("sourceofmystery-eyelib-compat-" + report["sha256"][:12] + ".jar")
shutil.copy2(fixed, dest)
assert sha(dest) == report["sha256"]
report["artifact"] = dest.name
(out/"verification.json").write_text(json.dumps(report, indent=2), encoding="utf8")
print(json.dumps(report, indent=2))
