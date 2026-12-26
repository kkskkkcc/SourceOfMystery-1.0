"""Verify the release archive against its test runs and mix directly from shipped OGG files."""
import argparse, json, hashlib, subprocess, shutil, re
from zipfile import ZipFile
from concurrent.futures import ThreadPoolExecutor
import numpy as np
from mix_ascension import ROOT, OUT, SRC, FF, R, db, mix, write, real
from verify_finale import check

def sha(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def decode(data):
    x=subprocess.run([FF,'-v','error','-xerror','-i','pipe:0','-ac','2','-ar',str(R),'-f','f32le','pipe:1'],
                     input=data,capture_output=True,check=True)
    y=np.frombuffer(x.stdout,dtype='<f4').reshape(-1,2)
    assert len(y)>0 and np.isfinite(y).all() and np.std(y)>1e-7,x.stderr
    return y

def command(*args):
    subprocess.run([FF,'-hide_banner','-loglevel','error','-y',*map(str,args)],check=True)

def previews(run,wav,report):
    video=OUT/'ascension-five-elements.mp4'
    command('-i',run/'capture-silent.mp4','-i',wav,'-map','0:v:0','-map','1:a:0','-c:v','copy','-c:a','aac','-b:a','256k','-movflags','+faststart','-t',real(35.7),video)
    short=OUT/'ascension-finale.mp4'
    command('-ss',real(29.5),'-i',video,'-c:v','libx264','-threads','4','-preset','veryfast','-crf','17','-c:a','aac','-b:a','256k','-movflags','+faststart',short)
    seal=OUT/'ascension-elements.mp4'
    command('-ss','34','-i',video,'-t','17','-c:v','libx264','-threads','4','-preset','veryfast','-crf','17','-c:a','aac','-b:a','256k','-movflags','+faststart',seal)
    fusion=OUT/'ascension-fusion.mp4'
    command('-ss','32','-i',video,'-t','38','-c:v','libx264','-threads','4','-preset','veryfast','-crf','17','-c:a','aac','-b:a','256k','-movflags','+faststart',fusion)
    command('-i',OUT/'effects.wav','-b:a','256k',OUT/'effects.mp3')
    stairs=OUT/'ascension-stairs.mp4'
    command('-ss','68','-i',video,'-t','12','-c:v','libx264','-threads','4','-preset','veryfast','-crf','17','-c:a','aac','-b:a','256k','-movflags','+faststart',stairs)
    for path in (video,short,seal,fusion,stairs,OUT/"effects.mp3"):
        command('-xerror','-i',path,'-f','null','-')
        report[path.name]=sha(path)

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('label')
    parser.add_argument('--shader')
    parser.add_argument('--gear')
    parser.add_argument('--perf')
    parser.add_argument('--satellites')
    parser.add_argument('--baseline')
    parser.add_argument('--package',action='store_true')
    parser.add_argument('--audit-only',action='store_true')
    args=parser.parse_args()
    assert not args.package or (args.shader and args.gear and args.satellites), 'Missing real test runs'
    base=ROOT/'build/divine-cg-smoke'
    run=base/args.label
    prod=ROOT/'build/libs/sourceofmystery-1.0.0.jar'
    entries='assets/sourceofmystery/'
    report={'sha256':sha(prod),'bytes':prod.stat().st_size,'base_sha256':sha(SRC),'clearances':check()}
    assert report['base_sha256']=='8b3a5a488893569881095585d40d1bf795d373eb0ba6755611c4c4e137d83a61'
    tests=[run]
    if args.shader:tests.append(base/args.shader)
    if args.gear:tests.append(ROOT/'build/energy-gear'/args.gear)
    if args.perf:tests.append(ROOT/'build/gear-perf'/args.perf)
    if args.satellites:tests.append(ROOT/'build/divine-satellites-smoke'/args.satellites)
    with ZipFile(prod) as z,ZipFile(SRC) as old:
        assert not z.testzip()
        geo=json.loads(z.read(entries+'geo/cinematic/divine_stage.geo.json'))
        steps=[bone for bone in geo['minecraft:geometry'][0]['bones'] if bone['name'].startswith('step_')]
        assert len(steps)==5
        for index,bone in enumerate(steps):
            stone,top,lip=bone['cubes'][:3]
            assert abs(stone['origin'][1]+stone['size'][1]-top['origin'][1])<1e-4
            assert abs(top['origin'][2]+top['size'][2]-lip['origin'][2])<1e-4
            for part in (top,lip):
                assert abs(part['origin'][1]+part['size'][1]-(index+1)*.36*16)<1e-4
        report['flush_stair_edges']=len(steps)
        names=set(z.namelist())
        assert not (set(old.namelist())-names)
        assert not any('SmokeCheck' in n or 'MovieCapture' in n for n in names)
        for n in ('sourceofmystery.mixins.json','com/sourceofmystery/mixin/EyeLibTargetMixin.class','com/sourceofmystery/mixin/GalathSpawnMixin.class'):
            assert z.read(n)==old.read(n)
        for test in tests:
            with ZipFile(test/'mods/sourceofmystery-shader-check.jar') as tc:
                assert all(z.read(n)==tc.read(n) for n in names),test
        report['compared_release_entries']=len(names)
        report['audio_new_files']=sum(n.endswith('.ogg') and n not in old.namelist() for n in names)
        report['audio_reworked_files']=sum(n.endswith('.ogg') and n in old.namelist() and z.getinfo(n).CRC!=old.getinfo(n).CRC for n in names)
        mappings=json.loads(z.read(entries+'sounds.json'))
        langs=[json.loads(z.read(entries+'lang/'+lang+'.json')) for lang in ('zh_cn','en_us')]
        for key,entry in mappings.items():
            assert all(lang.get(entry['subtitle']) for lang in langs),(key,entry['subtitle'])
            for snd in entry['sounds']:
                n=snd if isinstance(snd,str) else snd['name']
                if n.startswith('sourceofmystery:'):assert entries+'sounds/'+n.split(':')[1]+'.ogg' in names,n
        fx=['light_01','twirl_03','flare_01','twirl_01','spark_02','magic_01','light_03']
        assert z.read(entries+'geo/cinematic/eclipse.mesh')[:4]==b'ECL1'
        assert b'Creative Commons Zero' in z.read(entries+'kenney-particle-pack.txt')
        report['particle_textures']={n:hashlib.sha256(z.read(entries+'textures/cinematic/divine/'+n+'.png')).hexdigest() for n in fx}
        report['sound_events']=len(mappings)
        oggs=sorted(n for n in names if n.endswith('.ogg'))
        def decode_file(n):
            y=decode(z.read(n))
            if '/divine_cg/' in n:return n.split('/')[-1][:-4],y
        with ThreadPoolExecutor(4) as pool:
            sounds=dict(result for result in pool.map(decode_file,oggs) if result)
        report['ogg_decoded']=len(oggs)
        track=json.loads(z.read(entries+'cinematic/divine_ascension.json'))
        assert track==json.loads((ROOT/'src/main/resources'/entries/'cinematic/divine_ascension.json').read_text())
        cues=[[0,'ascent',1],*track['cues']]
        assert len(cues)==38 and len(sounds)==24
        song=np.zeros((round(real(35.7)*R),2))
        for t,key,level in cues:mix(song,sounds[key],real(t),level)
        peak=db(abs(song).max())
        assert peak<-1 and np.max(np.abs(song[-R//10:]))<.001
        wav=OUT/'ascension-release.wav'
        write(wav,song)
        summary=subprocess.run([FF,'-nostats','-i',str(wav),'-af','ebur128=peak=true:framelog=verbose','-f','null','-'],capture_output=True,check=True).stderr.decode(errors='replace').split('Summary:')[-1]
        report['audio']={'peak_dbfs':peak,'duration_seconds':len(song)/R,'events':len(cues),'ebur128':summary.split('[out#')[0].replace('\r','').strip()}
    if args.baseline:
        folder=ROOT/'build/divine-satellites-smoke'
        probe='com/sourceofmystery/client/DivineSatellitesSmokeCheck.class'
        with ZipFile(folder/args.baseline/'mods/sourceofmystery-shader-check.jar') as old_sat, ZipFile(folder/args.satellites/'mods/sourceofmystery-shader-check.jar') as new_sat:
            assert old_sat.read(probe)==new_sat.read(probe)
        baseline=json.loads((folder/args.baseline/'satellites-verification.json').read_text())
        assert baseline['hidden_target_health_after']<baseline['hidden_target_health_before']
        for entry in (args.baseline,args.satellites):
            assert 'DIVINE_SATELLITES_OK' in (folder/entry/'launch.log').read_text(errors='ignore')
        report['satellite_baseline']=baseline
    if args.audit_only:
        print('Archive and OGG audit',report['compared_release_entries'],report['ogg_decoded'],report['audio'])
        return
    for test in tests:
        if test.parent==base:
            r=json.loads((test/'divine-cg-verification.json').read_text())
            assert r['sounds']==[c[1] for c in cues] and r['test_client_master_volume']==0 and not r['seek_diagnostics']
            assert r['captured_shots']==58 and r['manifestation']==180
            assert r['camera_type_and_yaw_pitch_restored'] and r['server_gravity_and_input_restored']
            assert 'DIVINE_REPLAY_SKIP_OK' in (test/'launch.log').read_text(errors='ignore')
            assert all(r[k] for k in ['real_player_position_unchanged','second_equip_does_not_replay','ascend_divinity_awarded'])
            assert (test/'screenshots/12b-palm.png').stat().st_size>4096 and (test/'screenshots/25-apotheosis.png').stat().st_size>4096
            if test.name==args.shader:
                assert 'Using shaderpack: ComplementaryReimagined_r5.9.3.zip' in (test/'launch.log').read_text(errors='ignore')
            r['command_replay_and_skip']=True
            report[test.name]=r
        elif test.parent.name=='gear-perf':
            assert 'GEAR_PERF_OK' in (test/'launch.log').read_text(errors='ignore')
            report[test.name]=json.loads((test/'perf.json').read_text())
        elif test.parent.name=='divine-satellites-smoke':
            data=json.loads((test/'satellites-verification.json').read_text())
            assert data['outer_visual']=='five_cinematic_jewels' and data['test_master_volume']==0
            assert data['hidden_target_health_before']>data['hidden_target_health_after']
            report[test.name]=data
        else:
            data=json.loads((test/'energy-gear.json').read_text())
            assert data['volume']==0 and 'ENERGY_GEAR_OK' in (test/'launch.log').read_text(errors='ignore')
            report[test.name]=data
    print(report['audio'],report['ogg_decoded'],report['sha256'])
    if args.package:
        output=OUT/('sourceofmystery-ascension-'+report['sha256'][:12]+'.jar')
        shutil.copy2(prod,output)
        assert sha(output)==report['sha256']
        report['file']=output.name
        for key in ['06-orbit','12-trial','12a-wheel','12bb-held','12b-palm','12d-cupped','14b-glide','15e-step','16a-stride','21b-approach','22c-glance','24b-crown','25-apotheosis']:
            shutil.copy2(run/'screenshots'/(key+'.png'),OUT/(key+'.png'))
        shutil.copy2(ROOT/'build/divine-satellites-smoke'/args.satellites/'screenshots/02-idle-detail.png',OUT/'satellites.png')
        for key in ['04b-launch','04c-orbit','06-stopped-attack-reappears']:
            src=ROOT/'build/divine-satellites-smoke'/args.satellites/'screenshots'/(key+'.png')
            if src.exists():shutil.copy2(src,OUT/(key+'.png'))
        report['protocol']=20
        report['preview_audio']='Reconstructed from the OGG entries at authored cue times. All in-game tests used master volume zero.'
        cache=OUT/'previews.json'
        if cache.exists() and (previous:=json.loads(cache.read_text()))['sha256']==report['sha256'] and previous['capture']==sha(run/'capture-silent.mp4') and previous['audio']==sha(wav):
            for name,expected in previous['outputs'].items():
                assert sha(OUT/name)==expected
                report[name]=expected
        else:
            previews(run,wav,report)
        (ROOT/'docs/releases/2026-12-26-ascension.json').write_text(json.dumps(report,indent=2,ensure_ascii=False)+'\n',encoding='utf8')
if __name__=='__main__':main()
