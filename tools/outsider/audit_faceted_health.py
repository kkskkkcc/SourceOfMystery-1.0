"""Bound the visual-only gem update against the accepted-behavior HUD candidate."""
from pathlib import Path
from collections import Counter
import hashlib, json, shutil, zipfile
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/faceted-health'
RUNS = [ROOT / 'build/armor-immunity-smoke' / name for name in ('faceted-native', 'faceted-shader')]

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def main():
    base = OUT / 'before-facets.jar'
    jar = ROOT / 'build/libs/sourceofmystery-1.0.0.jar'
    assert sha(base) == '1a5d3557989bd12f35cbb0ac8b274c73f518f5079c2c69c5a318544201dc1336'
    assert 'BUILD SUCCESSFUL' in (OUT / 'build.log').read_text('utf8')
    with zipfile.ZipFile(base) as old, zipfile.ZipFile(jar) as new:
        previous = {n for n in old.namelist() if not n.endswith('/')}
        current = {n for n in new.namelist() if not n.endswith('/')}
        assert not previous - current
        changed = {n for n in previous & current if old.read(n) != new.read(n)}
        assert changed == {'com/sourceofmystery/hud/EquipmentHealthOverlay.class'}, changed
        assert current - previous == {'com/sourceofmystery/hud/FacetedHealthGem.class'}
        results = []
        for index, run in enumerate(RUNS):
            data = json.loads((run / 'armor-immunity-verification.json').read_text('utf8'))
            assert data['master_volume'] == 0 and data['shader_enabled'] == bool(index)
            assert [r['health'] for r in data['hud']] == [120,65,220,220,47,220,20]
            assert [r['health_per_gem'] for r in data['hud']] == [10,10,20,20,20,20,0]
            assert data['hud'][5]['absorption'] == 30 and data['client_flame_predicates_and_equipment_sync']
            assert all(r[k] for r in data['tiers'] for k in ('existing_states_cleaned','damage_feedback_and_energy_rules','live_fire_and_lava_contact'))
            log = (run / 'launch.log').read_text('utf8', errors='replace')
            assert 'ARMOR_IMMUNITY_OK' in log and 'AssertionError' not in log and 'GL_INVALID_' not in log and 'Error rendering overlay' not in log
            with zipfile.ZipFile(run / 'mods/sourceofmystery-shader-check.jar') as tested:
                assert all(tested.read(n) == new.read(n) for n in current)
            def pixels(name):
                return list(Image.open(run / 'screenshots' / name).convert('RGB').crop((460,704,620,720)).getdata())
            amber = Counter(pixels('07-hud.png'))
            for color in ((255,227,160),(156,52,8),(255,182,58),(255,237,180)):
                assert amber[color] > 12, (run.name, color, amber[color])
            onyx = Counter(pixels('09-hud.png'))
            assert onyx[(8,9,14)] > 12 and onyx[(181,179,201)] > 12
            glint = sum(a != b for a,b in zip(pixels('09-hud.png'),pixels('10-hud.png')))
            assert glint > 20
            screenshots = sorted((run / 'screenshots').glob('*.png')); assert len(screenshots) == 28
            results.append({'run':run.relative_to(ROOT).as_posix(),'checks':data,'glint_changed_pixels':glint,
                            'screenshots':[{'file':p.name,'sha256':sha(p)} for p in screenshots]})
    digest = sha(jar)
    candidate = OUT / f'sourceofmystery-faceted-health-{digest[:12]}.jar'
    if candidate.exists(): assert sha(candidate) == digest
    else: shutil.copy2(jar,candidate)
    report = {'status':'BUILD_NATIVE_AND_SHADER_PASS_APPEARANCE_PENDING_USER',
              'jar':{'path':candidate.relative_to(ROOT).as_posix(),'bytes':candidate.stat().st_size,'sha256':digest},
              'baseline_sha256':sha(base),'changed_entries':sorted(changed),'added_entries':sorted(current-previous),
              'removed_entries':[],'existing_assets_and_gameplay_classes_unchanged':True,
              'production_matches_both_tested_jars':True,'native_evidence':results,
              'installed':False,'pushed_to_github':False,
              'limits':['Automated silent isolated integrated-client tests; user appearance approval remains pending.',
                        'No dedicated server, real two-client multiplayer or complete modpack acceptance.',
                        'Facets create a 3D appearance in the 2D HUD; health values and gameplay behavior are unchanged.',
                        'Existing Forge/Oculus/Embeddium and copied-world/offline-profile warnings remain.']}
    for p in (OUT/'release-verification.json', ROOT/'docs/releases/2026-11-18-faceted-health.json'):
        p.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n','utf8')
    print(json.dumps({k:report[k] for k in ('status','jar','changed_entries','added_entries')},ensure_ascii=False,indent=2))

if __name__ == '__main__':
    main()
