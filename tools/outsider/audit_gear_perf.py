"""Verify the tested client resources and copy the matching release, without installing it."""
import json
import hashlib
import sys
import shutil
from pathlib import Path
from zipfile import ZipFile

root = Path(__file__).resolve().parents[2]
out = root/'build/gear-perf'
energy = root/'build/energy-gear'
release = root/'build/libs/sourceofmystery-1.0.0.jar'
original = root/'build/eyelib-compat/sourceofmystery-eyelib-compat-3cba3e2d989e.jar'
before, after, native, shader, nether, *repeats = sys.argv[1:]
def digest(path):
    with path.open('rb') as stream:
        sha=hashlib.sha256()
        for block in iter(lambda:stream.read(1024*1024),b''):
            sha.update(block)
        return sha.hexdigest()

def verified(folder, marker, file, jar=release):
    logs = (folder/'launch.log').read_text(encoding='utf8',errors='replace')
    assert marker in logs and 'AssertionError' not in logs and 'A single server tick' not in logs
    assert 'Missing textures in model sourceofmystery:item/gear_icon' not in logs
    assert 'Minecraft failed to create base texture for AutoGlowingTexture' not in logs
    assert 'GL_INVALID_' not in logs and 'Cannot load the entity glint' not in logs
    with ZipFile(jar) as official, ZipFile(folder/'mods/sourceofmystery-shader-check.jar') as test:
        diff=[name for name in official.namelist() if not name.endswith('/') and official.read(name)!=test.read(name)]
        assert not diff,diff
    return json.loads((folder/file).read_text(encoding='utf8'))

def deps(folder):
    return {p.name:digest(p) for p in (folder/'mods').glob('*.jar') if not p.name.startswith('sourceofmystery-')}

assert digest(original)=='3cba3e2d989e1002b963ff4fdfab4aa5201895812913f0f170852315f587d18a'
report=dict(sha256=digest(release),original_sha256=digest(original),size=release.stat().st_size,installed=False,
            labels=sys.argv[1:],notes='Fresh isolated worlds and configs. Frame intervals in ms, 1.1s excluded per scene, 180 samples. No multiplayer.')
with ZipFile(release) as jar, ZipFile(original) as old:
    assert jar.testzip() is None
    entries={n for n in jar.namelist() if not n.endswith('/')}
    assert all(n in entries for n in old.namelist() if not n.endswith('/'))
    assert not any('SmokeCheck' in k or 'GearPerfCheck' in k or 'NetherTravelCheck' in k for k in entries)
    assert len([n for n in entries if '/textures/item/gear_icon/' in n])==11
    assert old.read('com/sourceofmystery/mixin/EyeLibTargetMixin.class')==jar.read('com/sourceofmystery/mixin/EyeLibTargetMixin.class')
    assert 'GalathSpawnMixin' in json.loads(jar.read('sourceofmystery.mixins.json'))['mixins']
    tables=[json.loads(jar.read(f'assets/sourceofmystery/lang/{lang}.json')) for lang in ('zh_cn','en_us')]
    assert all(tables[1][k].count('%s')==v.count('%s') for k,v in tables[0].items() if '.gear.' in k)
    report['entries']=len(entries)
    for key,z in [('old_faces',old),('new_faces',jar)]:
        report[key]={n.split('/')[-1]:z.read(n).count(b'\nf ') for n in sorted(entries) if '/models/item/' in n and n.endswith('.obj')}
    assert sum(report['new_faces'].values()) < sum(report['old_faces'].values())*.35
base=verified(out/before,'GEAR_PERF_OK','perf.json',original)
test=verified(out/after,'GEAR_PERF_OK','perf.json')
with ZipFile(out/before/'mods/sourceofmystery-shader-check.jar') as x,ZipFile(out/after/'mods/sourceofmystery-shader-check.jar') as y:
    name='com/sourceofmystery/client/GearPerfCheck.class'
    assert x.read(name)==y.read(name)
for k in ('mods','gpu','cap','resolution','shader'):
    assert base[k]==test[k]
for k in ('divine','preview','dragon','dark','staff','icons','mixed','repeat'):
    assert test[k]['frames']==base[k]['frames']==180
    assert test[k]['p50']<base[k]['p50'],k
    assert (out/after/'screenshots'/(k+'.png')).stat().st_size>1024
report.update(before=base,after=test)
report['combat']={}
for i,label in enumerate((native,shader)):
    result=verified(energy/label,'ENERGY_GEAR_OK','energy-gear.json')
    assert result['shader']==bool(i) and result['volume']==0
    assert len(list((energy/label/'screenshots').glob('*.png')))==11
    assert all(v for k,v in result.items() if k not in ('volume','shader'))
    for k in ['boss no retreat','boss ignores launches','boss clears loaded stone and respects bedrock','all 11 descriptions',
              'divine lightning preserved when boost off']+[f'server accepted attack {i}' for i in range(1,6)]:
        assert result[k]
    assert sum(' no spend' in k for k in result)==3
    report['combat'][label]=sum(v is True for k,v in result.items() if k!='shader')
travel=verified(out/nether,'NETHER_TRAVEL_OK','nether.json')
assert travel['delivered']==9 and travel['distance']==512 and travel['mainAllowed'] and travel['asyncBlocked']
assert travel['mods']==test['mods'] and travel['neo']=='1.1.3'
report['nether']=travel
mods=deps(out/before)
assert len(mods)>=140 and mods==deps(out/after)==deps(out/nether)
report['other_mod_files']=len(mods)
for label in repeats:
    repeat=verified(out/label,'GEAR_PERF_OK','perf.json')
    assert mods==deps(out/label)
    for k in ('mods','gpu','cap','resolution','shader'):
        assert repeat[k]==test[k]
    for k in ('divine','preview','dragon','dark','staff','icons','mixed','repeat'):
        assert repeat[k]['frames']==180 and repeat[k]['p50']<base[k]['p50'],k
    report.setdefault('repeats',{})[label]=repeat
dest=out/('sourceofmystery-gear-performance-'+report['sha256'][:12]+'.jar')
shutil.copy2(release,dest)
assert digest(dest)==report['sha256']
report['artifact']=dest.name
(out/'verification.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf8')
print(dest,report['sha256'],report['combat'],report['nether'])
