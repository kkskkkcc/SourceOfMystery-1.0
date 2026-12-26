"""Audit vanilla pose alignment, increased held scale and exact tested production bytes."""
from pathlib import Path
import hashlib, json, re, shutil, zipfile
import numpy as np
from PIL import Image

ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'build/weapon-visual'
RUNS=[ROOT/'build/weapon-visual-smoke'/n for n in ('final-native','final-shader')]
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()

def main():
    jar=ROOT/'build/libs/sourceofmystery-1.0.0.jar';base=OUT/'before-weapons.jar'
    assert sha(base)=='19bd0a6abd8630ec213a4d7dded0c9e04a7612c8f869dc33d31e6c2731cf0f18'
    for n in ('build-vanilla-aligned.log','build-final-fixture.log'):assert 'BUILD SUCCESSFUL' in (OUT/n).read_text('utf8')
    native=json.loads((OUT/'vanilla-handheld.json').read_text())['display']
    display=json.loads((ROOT/'src/main/resources/assets/sourceofmystery/models/item/gear_sword_display.json').read_text())['display']
    assert all(display[k]==v for k,v in native.items())
    scale=float(re.search(r'HELD_MODEL_SCALE\s*=\s*([.0-9]+)f', (ROOT/'src/main/java/com/sourceofmystery/client/gear/SwordItemRenderer.java').read_text()).group(1))
    old_display=json.loads((OUT/'sword-display-before.json').read_text())['display']
    assert all(display[k]['scale'][0]*scale>old_display[k]['scale'][0] for k in native)
    assert all(display[k]==v for k,v in old_display.items() if k not in native)
    with zipfile.ZipFile(base) as a,zipfile.ZipFile(jar) as b:
        an={n for n in a.namelist() if not n.endswith('/')};bn={n for n in b.namelist() if not n.endswith('/')}
        changed={n for n in an&bn if a.read(n)!=b.read(n)}
        assert changed=={'assets/sourceofmystery/models/item/gear_sword_display.json','com/sourceofmystery/client/gear/GearClient$2.class'}
        assert not an-bn and bn-an=={'com/sourceofmystery/client/gear/SwordItemRenderer.class'}
        evidence=[]
        swords=['mystery_sword','spirit_source_sword','dark_source_sword','origin_dragon_sword','divine_punishment_sword']
        for index,run in enumerate(RUNS):
            report=json.loads((run/'weapon-visual-verification.json').read_text());frames=report['frames']
            assert report['master_volume']==0 and report['shader_enabled']==bool(index) and report['fov']==70
            assert len(frames)==29 and len(list((run/'screenshots').glob('*.png')))==29
            assert [f['main_item'] for f in frames[1:6]]==swords==[f['main_item'] for f in frames[6:11]]
            assert all(f['main_arm']=='RIGHT' for f in frames[1:6]) and all(f['main_arm']=='LEFT' for f in frames[6:11])
            assert [f['main_item'] for f in frames[24:28]]==['diamond_sword']*4
            log=(run/'launch.log').read_text('utf8',errors='replace')
            assert 'WEAPON_VISUAL_OK' in log and 'AssertionError' not in log and 'GL_INVALID_' not in log
            with zipfile.ZipFile(run/'mods/sourceofmystery-shader-check.jar') as tested:assert all(tested.read(n)==b.read(n) for n in bn)
            # Recover the diagonal from actual baked positions and atlas UVs, including UV inset.
            q=np.array(json.loads((run/'vanilla-quad-reference.json').read_text())[0])
            transform=np.linalg.lstsq(np.column_stack([q[:,3:5],np.ones(4)]),q[:,:3],rcond=None)[0]
            direction=transform[0]-transform[1];direction/=np.linalg.norm(direction)
            assert np.allclose(direction,[2**-.5,2**-.5,0],atol=1e-5)
            images=[]
            for f in frames:
                p=run/'screenshots'/f['file'];images.append({'file':f['file'],'sha256':sha(p),'size':Image.open(p).size})
            evidence.append({'run':run.relative_to(ROOT).as_posix(),'checks':report,'vanilla_baked_blade_axis':direction.tolist(),'screenshots':images})
    digest=sha(jar);candidate=OUT/f'sourceofmystery-vanilla-sword-handling-{digest[:12]}.jar'
    if candidate.exists():assert sha(candidate)==digest
    else:shutil.copy2(jar,candidate)
    sources=['src/main/java/com/sourceofmystery/client/gear/GearClient.java','src/main/java/com/sourceofmystery/client/gear/SwordItemRenderer.java',
             'src/main/resources/assets/sourceofmystery/models/item/gear_sword_display.json','src/shaderTest/java/com/sourceofmystery/client/WeaponVisualSmokeCheck.java',
             'tools/outsider/run_oculus_smoke.py','tools/outsider/audit_sword_handling.py','docs/SWORD_HANDLING.md']
    with zipfile.ZipFile(OUT/'source-final.zip','w',zipfile.ZIP_DEFLATED) as archive:
        for n in sources:archive.write(ROOT/n,n)
    report={'status':'BUILD_NATIVE_AND_SHADER_PASS_APPEARANCE_PENDING_USER','jar':{'path':candidate.relative_to(ROOT).as_posix(),'bytes':candidate.stat().st_size,'sha256':digest},
            'baseline_sha256':sha(base),'changed_entries':sorted(changed),'added_entries':sorted(bn-an),'removed_entries':[],
            'gameplay_models_textures_hud_and_other_renderers_preserved':True,'production_matches_both_tested_jars':True,
            'effective_held_scale':{'first_person':.68*scale,'third_person':.85*scale},'vanilla_four_held_transforms_identical':True,
            'native_evidence':evidence,'installed':False,'pushed_to_github':False,
            'limits':['Automated silent isolated-client captures and geometry checks, not physical input or user appearance approval.',
                      'No complete modpack, dedicated-server or real two-client multiplayer acceptance.',
                      'Vanilla item positioning is retained; enlarged blades can leave the viewport just as vanilla swords do at this FOV.',
                      'Earlier baseline/adjusted fixture issues and intermediate angle studies are retained and excluded from final evidence.',
                      'Existing Forge/Oculus/Embeddium, registry-remap and offline-profile warnings remain.']}
    for p in (OUT/'release-verification.json',ROOT/'docs/releases/2026-11-18-sword-handling.json'):p.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n','utf8')
    print(json.dumps({k:report[k] for k in ('status','jar','changed_entries','added_entries','effective_held_scale')},ensure_ascii=False,indent=2))
if __name__=='__main__':main()
