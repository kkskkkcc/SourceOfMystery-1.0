"""Audit the combined boss-blade, satellite splash and ranged-armour candidate."""
from pathlib import Path
import hashlib,json,shutil,struct,zipfile
import numpy as np
ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'build/combat-expansion'
BASE=ROOT/'build/alchemy-table/sourceofmystery-alchemy-df23c044ebe6.jar'
HOME=Path('F:/ChatGPT/我的世界神秘之源模组开发/modeling/outsider_blade_skills')
RUNS=[ROOT/'build/combat-expansion-smoke/frontal-final-native',ROOT/'build/combat-expansion-smoke/frontal-final-shader']
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def contains(old,new):
 if isinstance(old,dict):return isinstance(new,dict) and all(k in new and contains(v,new[k]) for k,v in old.items())
 return old==new
def main():
 assert sha(BASE)=='df23c044ebe64af90a5c133e8d0777a89388e4bc110188d481c5e4b959b7cd4d'
 assert 'BUILD SUCCESSFUL' in (OUT/'build-final.log').read_text('utf8')
 results=[]
 for i,run in enumerate(RUNS):
  result=json.loads((run/'combat-verification.json').read_text('utf8'))
  assert result['master_volume']==0 and result['shader_enabled']==bool(i)
  assert all(v for k,v in result.items() if isinstance(v,bool) and k not in ('shader_enabled','real_two_client_multiplayer'))
  assert [v['ranged_hurt_ratio'] for v in result['armor_defence']]==[1,.75,.5,0]
  assert [v['knockback_resistance'] for v in result['armor_defence']]==[0,.25,.5,1]
  assert [v['explosion_packet_scale'] for v in result['armor_defence']]==[1,.75,.5,0]
  assert [v['satellites'] for v in result['satellite_aoe']]==[1,2,5]
  assert [v['damage_per_victim'] for v in result['satellite_aoe']]==[10,30,100]
  log=(run/'launch.log').read_text('utf8',errors='replace')
  assert 'COMBAT_EXPANSION_OK' in log and 'AssertionError' not in log and 'GL_INVALID_' not in log
  assert len(list((run/'screenshots').glob('*.png')))==5
  results.append({'run':run.relative_to(ROOT).as_posix(),'checks':result})
 jar=ROOT/'build/libs/sourceofmystery-1.0.0.jar'
 allowed=('client/OutsiderRenderer','client/OutsiderSpellRenderer','config/MysteryConfig','entity/OutsiderEntity','entity/OutsiderSpell',
          'item/ChestplateEffectHandler','item/MysteryArmorMaterial','item/MysteryChestplateItem','item/SatelliteAttackHandler','network/ModNetwork')
 langs={'assets/sourceofmystery/lang/zh_cn.json','assets/sourceofmystery/lang/en_us.json'}
 meta={'sourceofmystery.mixins.json','sourceofmystery.refmap.json'}
 with zipfile.ZipFile(BASE) as a,zipfile.ZipFile(jar) as b:
  old={n for n in a.namelist() if not n.endswith('/')};new={n for n in b.namelist() if not n.endswith('/')}
  assert not old-new
  changed={n for n in old&new if a.read(n)!=b.read(n)}
  assert all(n in langs|meta or n.endswith('.class') and n.startswith(tuple('com/sourceofmystery/'+p for p in allowed)) for n in changed),sorted(changed)
  added=new-old
  assert len(added)==11 and {'com/sourceofmystery/client/OutsiderBladeEffects.class','com/sourceofmystery/entity/OutsiderBladeCombat.class','com/sourceofmystery/mixin/ExplosionKnockbackMixin.class'}<=added
  assert all(n.startswith(('com/sourceofmystery/client/OutsiderBladeEffects','com/sourceofmystery/entity/OutsiderBladeCombat','com/sourceofmystery/mixin/ExplosionKnockbackMixin')) or any(x in n for x in ('spatial_sweep.bin','void_blade.bin','outsider_spatial_slash.json','outsider_void_blade.json','ranged_attack.json','is_projectile.json')) for n in added)
  assets={n for n in old if n.startswith('assets/')};assert not (changed&assets)-langs
  old_mixin=json.loads(a.read('sourceofmystery.mixins.json'));new_mixin=json.loads(b.read('sourceofmystery.mixins.json'))
  assert new_mixin['mixins']==old_mixin['mixins']+['ExplosionKnockbackMixin'] and new_mixin['client']==old_mixin['client']
  for n in langs|{'sourceofmystery.refmap.json'}:assert contains(json.loads(a.read(n)),json.loads(b.read(n))),n
  for run in RUNS:
   with zipfile.ZipFile(run/'mods/sourceofmystery-shader-check.jar') as tested:assert all(b.read(n)==tested.read(n) for n in new)
  assert not any('Check' in n or 'Smoke' in n or 'GameTests' in n or 'CompatibilityFixture' in n or 'lotterycompat' in n for n in new)
  for n in new:
   if n.endswith('.json'):json.loads(b.read(n))
  for name in ('spatial_sweep','void_blade'):
   data=b.read(f'assets/sourceofmystery/animations/entity/outsider/{name}.bin');header=struct.unpack('<5I',data[:20])
   assert header[0:3]==(0x4f414e31,3,559) and header[4]==60
   frames=np.frombuffer(data[20:],'<f4').reshape(header[3],559,7)
   assert np.isfinite(frames).all() and np.max(np.abs(np.linalg.norm(frames[:,:,3:],axis=2)-1))<1e-5
 digest=sha(jar);candidate=OUT/f'sourceofmystery-combat-expansion-{digest[:12]}.jar'
 if candidate.exists():assert sha(candidate)==digest
 else:shutil.copy2(jar,candidate)
 previews=[]
 for run in RUNS:
  preview=HOME/'export'/('preview-20261115-shader' if 'shader' in run.name else 'preview-20261115-native');preview.mkdir(parents=True,exist_ok=True)
  images=[]
  for p in sorted((run/'screenshots').glob('*.png')):
   shutil.copy2(p,preview/p.name);images.append({'file':p.name,'sha256':sha(preview/p.name)})
  manifest={'jar_sha256':digest,'silent':True,'shader':bool('shader' in run.name),'images':images}
  (preview/'preview-info.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n','utf8');previews.append(str(preview))
 report={'status':'BUILD_NATIVE_AND_SHADER_PASS_APPEARANCE_PENDING_USER','protocol':18,
  'jar':{'path':candidate.relative_to(ROOT).as_posix(),'sha256':digest,'bytes':candidate.stat().st_size},
  'production_entries':len(new),'production_matches_both_native_runs':True,'preserved_existing_nonlanguage_assets':len(assets)-2,
  'existing_language_keys_and_mixin_mappings_preserved':True,'changed_entries':sorted(changed),'added_entries':sorted(added),'removed_entries':[],
  'native_evidence':results,'preview_directories':previews,'motion_checks':json.loads((HOME/'source/animation-verification.json').read_text('utf8')),
  'installed':False,'pushed_to_github':False,
  'limits':['Two silent isolated integrated-client runs; no full modpack, dedicated server or real two-client multiplayer acceptance.',
   'AI choices and meteor gates use controlled server probes; actual hit/damage/projectile/equipment/explosion checks use live ticks. No long natural boss battle or full old meteor CG rerun.',
   'Ranged ratios measured at the damage event before vanilla armor/enchantment processing; existing special fire/wither/breath immunities remain.',
   'Projectile/marked ranged attacks are supported; arbitrary unmarked third-party beams or custom forced teleport/velocity implementations are not exhaustively covered.',
   'No subjective listening or appearance acceptance; MASTER0 throughout.60FPS authored clips are not measured gameplay FPS.']}
 for p in (OUT/'release-verification.json',ROOT/'docs/releases/2026-11-15-combat-expansion.json'):p.write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n','utf8')
 print(json.dumps({k:report[k] for k in ('status','jar','production_entries','preserved_existing_nonlanguage_assets')},ensure_ascii=False,indent=2))
if __name__=='__main__':main()
