"""Audit the exact production jar, silent native/shader runs and native HUD pixels."""
from pathlib import Path
from collections import Counter
import hashlib, json, shutil, zipfile
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/armor-immunity'
RUNS = [ROOT / 'build/armor-immunity-smoke' / name for name in ('batched-final-native', 'batched-final-shader')]

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def main():
    baseline = OUT / 'before-immunity.jar'
    jar = ROOT / 'build/libs/sourceofmystery-1.0.0.jar'
    assert sha(baseline) == '614e1946cc9089a785196e19ccaebc2c74f85c50b143adac3f5d519bdd969282'
    for log in ('build-batched-final.log', 'build-test-final.log'):
        assert 'BUILD SUCCESSFUL' in (OUT / log).read_text('utf8')
    with zipfile.ZipFile(baseline) as old, zipfile.ZipFile(jar) as new:
        previous = {n for n in old.namelist() if not n.endswith('/')}
        current = {n for n in new.namelist() if not n.endswith('/')}
        assert not previous - current
        changed = {n for n in previous & current if old.read(n) != new.read(n)}
        assert changed == {'com/sourceofmystery/item/ChestplateEffectHandler.class',
                           'sourceofmystery.mixins.json', 'sourceofmystery.refmap.json'}, changed
        added = current - previous
        assert added == {'com/sourceofmystery/hud/EquipmentHealthOverlay.class',
                         'com/sourceofmystery/mixin/ArmorFireImmunityMixin.class'}, added
        assert not any('SmokeCheck' in n or 'GameTests' in n or 'lotterycompat' in n for n in current)
        a = json.loads(old.read('sourceofmystery.mixins.json')); b = json.loads(new.read('sourceofmystery.mixins.json'))
        assert b['mixins'] == a['mixins'] + ['ArmorFireImmunityMixin'] and b['client'] == a['client']
        for name in current:
            if name.endswith('.json'): json.loads(new.read(name))
        results = []
        for index, run in enumerate(RUNS):
            data = json.loads((run / 'armor-immunity-verification.json').read_text('utf8'))
            assert data['master_volume'] == 0 and data['shader_enabled'] == bool(index)
            assert data['client_flame_predicates_and_equipment_sync']
            assert [r['tier'] for r in data['tiers']] == list(range(7))
            assert all(r[k] for r in data['tiers'] for k in ('existing_states_cleaned', 'damage_feedback_and_energy_rules', 'live_fire_and_lava_contact'))
            assert [len(r['denied_effects']) for r in data['tiers'][:4]] == [0, 0, 0, 1]
            expected_harmful = {'minecraft:' + name for name in ('slowness', 'mining_fatigue', 'instant_damage', 'nausea', 'blindness',
                                'hunger', 'weakness', 'poison', 'wither', 'levitation', 'unluck', 'darkness')}
            expected_harmful |= {'sourceofmystery:extreme_freeze', 'sourceofmystery:domain_binding'}
            assert set(data['tiers'][4]['denied_effects']) == expected_harmful
            assert data['tiers'][4]['denied_effects'] == data['tiers'][5]['denied_effects']
            assert [r['health'] for r in data['hud']] == [120, 65, 220, 220, 47, 220, 20]
            assert [r['health_per_gem'] for r in data['hud']] == [10, 10, 20, 20, 20, 20, 0]
            assert data['hud'][5]['absorption'] == 30
            log = (run / 'launch.log').read_text('utf8', errors='replace')
            assert 'ARMOR_IMMUNITY_OK' in log and 'AssertionError' not in log and 'Error rendering overlay' not in log and 'GL_INVALID_' not in log
            screenshots = sorted((run / 'screenshots').glob('*.png')); assert len(screenshots) == 28
            with zipfile.ZipFile(run / 'mods/sourceofmystery-shader-check.jar') as tested:
                assert all(tested.read(n) == new.read(n) for n in current)
            def pixels(name, box=(460, 704, 620, 718)):
                return Image.open(run / 'screenshots' / name).convert('RGB').crop(box)
            orange = Counter(pixels('07-hud.png').getdata())
            assert orange[(255, 134, 31)] > 300 and orange[(255, 204, 98)] > 100
            black = Counter(pixels('09-hud.png').getdata())
            assert black[(13, 11, 20)] > 400 and black[(143, 131, 173)] > 500
            # Only compare the exact life-icon strip; world animation cannot satisfy this check.
            glint_changes = sum(a != b for a, b in zip(pixels('09-hud.png').getdata(), pixels('10-hud.png').getdata()))
            assert glint_changes > 100
            results.append({'run': run.relative_to(ROOT).as_posix(), 'checks': data,
                            'glint_strip_changed_pixels': glint_changes,
                            'screenshots': [{'file': p.name, 'sha256': sha(p)} for p in screenshots]})
    digest = sha(jar)
    candidate = OUT / f'sourceofmystery-armor-immunity-hud-{digest[:12]}.jar'
    if candidate.exists(): assert sha(candidate) == digest
    else: shutil.copy2(jar, candidate)
    sources = ['src/main/java/com/sourceofmystery/item/ChestplateEffectHandler.java',
               'src/main/java/com/sourceofmystery/hud/EquipmentHealthOverlay.java',
               'src/main/java/com/sourceofmystery/mixin/ArmorFireImmunityMixin.java',
               'src/main/resources/sourceofmystery.mixins.json',
               'src/shaderTest/java/com/sourceofmystery/client/ArmorImmunitySmokeCheck.java',
               'tools/outsider/run_oculus_smoke.py', 'tools/outsider/audit_armor_immunity.py',
               'docs/ARMOR_IMMUNITY_AND_HEALTH_HUD.md', 'build.gradle']
    source_zip = OUT / 'source-final.zip'
    with zipfile.ZipFile(source_zip, 'w', zipfile.ZIP_DEFLATED) as archive:
        for name in sources: archive.write(ROOT / name, name)
    report = {'status': 'BUILD_NATIVE_AND_SHADER_PASS_APPEARANCE_PENDING_USER',
              'jar': {'path': candidate.relative_to(ROOT).as_posix(), 'sha256': digest, 'bytes': candidate.stat().st_size},
              'baseline_sha256': sha(baseline), 'production_entries': len(current),
              'changed_entries': sorted(changed), 'added_entries': sorted(added), 'removed_entries': [],
              'all_existing_assets_preserved': True, 'production_matches_both_tested_jars': True,
              'source_snapshot': {'path': source_zip.relative_to(ROOT).as_posix(), 'sha256': sha(source_zip),
                                  'files': [{'path': n, 'sha256': sha(ROOT / n)} for n in sources]},
              'native_evidence': results, 'installed': False, 'pushed_to_github': False,
              'limits': ['Automated isolated integrated-client checks, not physical-input or user appearance acceptance.',
                         'No full modpack, dedicated server or real two-client multiplayer acceptance.',
                         'Only declared armor immunities are changed; paid damage-block rules and existing combat candidate remain.',
                         'Existing Forge/Mixin API deprecation, Oculus/Embeddium warnings, copied fixture registry-remap messages and offline skin-auth warnings remain; logs are not error-free.']}
    for path in (OUT / 'release-verification.json', ROOT / 'docs/releases/2026-11-17-armor-immunity-hud.json'):
        path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + '\n', 'utf8')
    print(json.dumps({k: report[k] for k in ('status', 'jar', 'production_entries', 'changed_entries', 'added_entries')}, ensure_ascii=False, indent=2))

if __name__ == '__main__':
    main()
