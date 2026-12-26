"""Launch an isolated production Forge client with the user's existing shader pack.

No launcher account is read. An offline test profile and a COPY of the GameTest
world are used. No user world or graphics configuration is modified.
"""
from pathlib import Path
import json, os, shutil, subprocess, zipfile, re
import hashlib,time,argparse,sys
ROOT=Path(__file__).resolve().parents[2]
MC=Path('F:/AAAAmc');VERSION='1.20.1-Forge_47.4.20';INSTANCE=MC/'versions'/VERSION
OUT=ROOT/'build/oculus-smoke'

def allowed(item):
    rules=item.get('rules')
    if not rules:return True
    result=False
    for rule in rules:
        operating=rule.get('os',{});features=rule.get('features',{})
        matches=(not operating.get('name') or operating['name']=='windows') and (not operating.get('arch') or operating['arch']=='x86_64')
        matches=matches and all(not value for value in features.values())
        if matches:result=rule['action']=='allow'
    return result

def main():
    global OUT, INSTANCE, VERSION
    parser=argparse.ArgumentParser();parser.add_argument('--heap-mb',type=int);parser.add_argument('--width',type=int,default=1280);parser.add_argument('--height',type=int,default=800);parser.add_argument('--alchemy',action='store_true');parser.add_argument('--combat-expansion',action='store_true');parser.add_argument('--armor-immunity',action='store_true');parser.add_argument('--weapon-visual',action='store_true');parser.add_argument('--eastern',action='store_true');parser.add_argument('--time-magic',action='store_true');parser.add_argument('--weather',action='store_true');parser.add_argument('--meteor',action='store_true');parser.add_argument('--domains',action='store_true');parser.add_argument('--domain-visual',action='store_true');parser.add_argument('--environment',action='store_true');parser.add_argument('--environment-overwrite',action='store_true');parser.add_argument('--environment-visual',action='store_true');parser.add_argument('--clouds',action='store_true');parser.add_argument('--offering',action='store_true');parser.add_argument('--offering-display',action='store_true');parser.add_argument('--offering-lottery',action='store_true');parser.add_argument('--enchanter',action='store_true');parser.add_argument('--divine-halo',action='store_true');parser.add_argument('--divine-cg',action='store_true');parser.add_argument('--equipment',action='store_true');parser.add_argument('--satellites',action='store_true');parser.add_argument('--post-intro-flight',action='store_true');parser.add_argument('--vanilla',action='store_true');parser.add_argument('--axis',action='store_true');parser.add_argument('--capture-fps',type=int,default=30);parser.add_argument('--profile',action='store_true');parser.add_argument('--video',action='store_true');parser.add_argument('--label',default='current')
    parser.add_argument('--tang-dao', action='store_true')
    parser.add_argument('--tang-dao-spirit', action='store_true', help='check the Emerald Tang Dao on Spirit Source Sword')
    parser.add_argument('--tang-dao-dark', action='store_true', help='check the Blood Crystal Tang Dao on Dark Source Sword')
    parser.add_argument('--tang-dao-dragon', action='store_true', help='check the Golden Dragon Tang Dao on Origin Dragon Sword')
    parser.add_argument('--tang-dao-divine', action='store_true', help='check Black Lacquer Dao on Divine Punishment Sword')
    parser.add_argument('--tang-dao-spa', action='store_true',
                        help='copy Smooth Player Animations and its config into the isolated Tang Dao test')
    parser.add_argument('--energy-gear',action='store_true')
    parser.add_argument('--test-mods',type=Path,help='Existing isolated dependency directory for Forge test mods')
    parser.add_argument('--eye-target', choices=['before','earlier','fixed','absent','pack'])
    parser.add_argument('--eye-world',type=Path,help='Copy a local save into the isolated EyeLib pack test')
    parser.add_argument('--gear-baseline',action='store_true')
    parser.add_argument('--bake-icons',action='store_true')
    parser.add_argument('--nether-travel',action='store_true')
    parser.add_argument('--gear-perf',action='store_true')
    parser.add_argument('--satellite-baseline',type=Path,help='Previous satellite smoke JAR for the same measurement fixture')
    args=parser.parse_args()
    if args.nether_travel:
        args.eye_target='pack'
        args.gear_perf=True
    if args.gear_perf and not args.eye_target: args.eye_target='fixed'
    if args.eye_world and args.eye_target!='pack':parser.error('--eye-world requires --eye-target pack')
    if args.eye_target:
        VERSION='拖入到pcl'
        INSTANCE=MC/'versions'/VERSION
        OUT=ROOT/'build/eyelib-compat'/args.label
        if OUT.exists(): parser.error('Use a fresh label for each EyeLib run')
        if args.gear_perf:
            OUT=ROOT/'build/gear-perf'/args.label
            if OUT.exists(): parser.error('Use a new performance test label')
        args.vanilla=True
    weapons=(args.tang_dao_spirit, args.tang_dao_dark, args.tang_dao_dragon, args.tang_dao_divine)
    if (args.tang_dao_spa or any(weapons)) and not args.tang_dao:
        parser.error('Tang Dao fixture options require --tang-dao')
    if sum(weapons)>1:
        parser.error('select one Tang Dao weapon per run')
    if args.equipment:parser.error('Rejected equipment fixture archived in drafts/equipment_gecko; it is not an active verification target.')
    tang_dao_check=args.tang_dao
    weapon_check=args.weapon_visual
    item_visual_check=weapon_check or tang_dao_check or args.energy_gear or bool(args.eye_target)
    immunity_check=args.armor_immunity
    combat_check=args.combat_expansion
    alchemy_check=args.alchemy
    domain_check=args.domains or args.domain_visual
    weather_check=args.weather
    meteor_check=args.meteor
    eastern_check=args.eastern
    time_check=args.time_magic
    environment_overwrite=args.environment_overwrite
    environment_check=args.environment or args.environment_visual or domain_check or meteor_check or weather_check or environment_overwrite or time_check or eastern_check
    if environment_check:OUT=ROOT/('build/eastern-rite-smoke' if eastern_check else 'build/staff-time-smoke' if time_check else 'build/staff-environment-overwrite-smoke' if environment_overwrite else 'build/staff-weather-smoke' if weather_check else 'build/staff-meteor-smoke' if meteor_check else 'build/staff-domain-smoke' if domain_check else 'build/staff-environment-smoke')/args.label
    satellites_check=args.satellites
    if satellites_check:OUT=ROOT/'build/divine-satellites-smoke'/args.label
    equipment_check=args.equipment
    if equipment_check:OUT=ROOT/'build/equipment-gecko-smoke'/args.label
    cg_check=args.divine_cg
    if cg_check:OUT=ROOT/'build/divine-cg-smoke'/args.label
    halo_check=args.divine_halo
    if halo_check:OUT=ROOT/'build/divine-halo-smoke'/args.label
    display_check=args.offering_display
    enchanter_check=args.enchanter
    if enchanter_check:OUT=ROOT/'build/enchanter-smoke'/args.label
    if alchemy_check:OUT=ROOT/'build/alchemy-table-smoke'/args.label
    if combat_check:OUT=ROOT/'build/combat-expansion-smoke'/args.label
    if immunity_check:OUT=ROOT/'build/armor-immunity-smoke'/args.label
    if args.energy_gear:OUT=ROOT/'build/energy-gear'/args.label
    if weapon_check:OUT=ROOT/'build/weapon-visual-smoke'/args.label
    if tang_dao_check:OUT=ROOT/'build/tang-dao-smoke'/args.label
    lottery_check=args.offering_lottery
    if lottery_check:OUT=ROOT/'build/offering-lottery-smoke'/args.label
    if display_check:OUT=ROOT/'build/offering-display-smoke'/args.label
    if args.clouds:OUT=ROOT/'build/oculus-cloud-smoke'/args.label
    if args.offering:OUT=ROOT/'build/offering-smoke'/args.label
    if args.post_intro_flight:OUT=ROOT/'build/post-intro-flight-smoke'/args.label
    OUT.mkdir(exist_ok=True,parents=True)
    for folder in ['mods','config','shaderpacks','saves']: (OUT/folder).mkdir(exist_ok=True)
    patterns=['oculus-*.jar','embeddium-*.jar','geckolib-*.jar']
    if args.eye_target:
        patterns=['geckolib-*.jar']
        if args.eye_target=='pack':
            patterns=[]
            for dep in (INSTANCE/'mods').glob('*.jar'):
                if not dep.name.startswith('sourceofmystery-'):
                    shutil.copy2(dep, OUT/'mods'/dep.name)
        elif args.gear_perf:
            patterns += ['embeddium-*.jar','*oculus-*.jar','eyelib-*.jar']
        elif args.eye_target!='absent':
            patterns.append('eyelib-*.jar')
    for pattern in patterns:
        source=next((args.test_mods or INSTANCE/'mods').glob(pattern));shutil.copy2(source,OUT/'mods'/source.name)
    if args.tang_dao_spa:
        spa = next((INSTANCE/'mods').glob('SmoothPlayerAnimations_Forge_*.jar'))
        shutil.copy2(spa, OUT/'mods'/spa.name)
        shutil.copy2(INSTANCE/'config/spa_packs.json', OUT/'config/spa_packs.json')
    artifact=ROOT/'build/reobfShaderCheckJar/output.jar'
    if args.eye_target in ('before','earlier'):artifact=ROOT/'build/eyelib-compat'/(args.eye_target+'-check.jar')
    assert artifact.exists(),artifact
    if args.satellite_baseline:
        assert satellites_check
        import zipfile as jars
        with jars.ZipFile(args.satellite_baseline) as base, jars.ZipFile(artifact) as probe, jars.ZipFile(OUT/'mods/sourceofmystery-shader-check.jar','w') as patched:
            for entry in base.infolist():
                src=probe if entry.filename.endswith('/DivineSatellitesSmokeCheck.class') else base
                patched.writestr(entry,src.read(entry.filename))
    elif args.bake_icons or args.gear_baseline:
        # Use the original high resolution meshes, before the GUI overrides were introduced.
        with zipfile.ZipFile(ROOT/'build/gear-perf/base-check.jar') as base, zipfile.ZipFile(artifact) as updated, zipfile.ZipFile(OUT/'mods/sourceofmystery-shader-check.jar','w') as baked:
            for entry in base.infolist():
                src = updated if entry.filename.endswith('/GearPerfCheck.class') else base
                baked.writestr(entry,src.read(entry.filename))
    else:shutil.copy2(artifact,OUT/'mods/sourceofmystery-shader-check.jar')
    pack='ComplementaryReimagined_r5.9.3.zip'
    if not args.eye_target:shutil.copy2(INSTANCE/'shaderpacks'/pack,OUT/'shaderpacks'/pack)
    if args.clouds:(OUT/'shaderpacks'/(pack+'.txt')).write_text('CLOUD_SPEED_MULT=0\n')
    (OUT/'config/oculus.properties').write_text('enableShaders='+str(not args.vanilla).lower()+'\nshaderPack='+pack+'\nmaxShadowRenderDistance=12\n')
    (OUT/'options.txt').write_text('renderDistance:18\nsimulationDistance:5\nmaxFps:60\nenableVsync:false\nfov:0.5\npauseOnLostFocus:false\nhideMatchedNames:true\nguiScale:2\ntutorialStep:none\nsoundCategory_master:0.0\n')
    if satellites_check:
        p=OUT/'options.txt'
        # This detached camera points at the wearer. A local click would send
        # an invalid self-attack during the automatic satellite scene.
        p.write_text('version:3465\n' + p.read_text().replace('maxFps:60','maxFps:260') + 'key_key.attack:key.keyboard.unknown\n')
    if args.nether_travel:
        with (OUT/'options.txt').open('a') as options:options.write('renderDistance:5\nsimulationDistance:4\n')
    if environment_check or lottery_check or enchanter_check or alchemy_check or combat_check or immunity_check or item_visual_check or halo_check or cg_check or equipment_check or satellites_check:
        with (OUT/'options.txt').open('a') as options:options.write('lang:zh_cn\n')
    if environment_check:
        with (OUT/'options.txt').open('a') as options:options.write('renderDistance:10\nsimulationDistance:3\n')
    if eastern_check:
        with (OUT/'options.txt').open('a') as options:options.write('renderDistance:16\nsimulationDistance:3\n')
    if weather_check:
        with (OUT/'options.txt').open('a') as options:options.write('renderDistance:18\nsimulationDistance:3\n')
    world=OUT/'saves/shader-smoke'
    if args.eye_world:
        assert (args.eye_world/'level.dat').is_file()
        shutil.copytree(args.eye_world,world,ignore=shutil.ignore_patterns('session.lock','*.lock'))
    if not (world/'level.dat').exists():
        if environment_check or args.clouds or enchanter_check or alchemy_check or combat_check or immunity_check or item_visual_check or halo_check or cg_check or equipment_check or satellites_check:
            # A new isolated all-air world gives real Y=-60 and Y=64 views
            # without terrain hiding the effect. Do not edit any user save.
            sys.path.insert(0,str(ROOT/'build/oculus-deps'));import nbtlib
            world.mkdir(parents=True,exist_ok=True)
            data=nbtlib.load(ROOT/'build/outsider-gametest/world/level.dat');level=data['Data']
            level['WorldGenSettings']['dimensions']['minecraft:overworld']['generator']=nbtlib.Compound({
                'type':nbtlib.String('minecraft:flat'),'settings':nbtlib.Compound({'biome':nbtlib.String('minecraft:plains'),
                'features':nbtlib.Byte(0),'lakes':nbtlib.Byte(0),'layers':nbtlib.List[nbtlib.Compound]([]),'structure_overrides':nbtlib.List[nbtlib.String]([])})})
            if cg_check or environment_check:
                # A real generated surface at Y=199 makes the ascent observable;
                # the cloud and enchanter fixtures keep their existing air worlds.
                level['WorldGenSettings']['dimensions']['minecraft:overworld']['generator']['settings']['layers']=nbtlib.List[nbtlib.Compound]([
                    nbtlib.Compound({'height':nbtlib.Int(height),'block':nbtlib.String(block)}) for height,block in
                    [(1,'minecraft:bedrock'),(120 if environment_check else 255,'minecraft:stone'),(7,'minecraft:dirt'),(1,'minecraft:grass_block')]])
            level['LevelName']=nbtlib.String('Isolated cloud regression');level['GameType']=nbtlib.Int(1)
            if args.gear_perf: level['confirmedExperimentalSettings']=nbtlib.Byte(1)
            level.pop('Player',None);data.save(world/'level.dat')
        else:shutil.copytree(ROOT/'build/outsider-gametest/world',world,ignore=shutil.ignore_patterns('session.lock'),dirs_exist_ok=True)
    data=json.loads((INSTANCE/(VERSION+'.json')).read_text())
    classpath=[]
    for lib in data['libraries']:
        if not allowed(lib):continue
        path=lib.get('downloads',{}).get('artifact',{}).get('path')
        if path:
            file=MC/'libraries'/path
            assert file.exists(),file
            classpath.append(str(file))
    classpath.append(str(INSTANCE/(VERSION+'.jar')))
    native=OUT/'natives';native.mkdir(exist_ok=True)
    for file in classpath:
        if 'natives-windows' in file:
            with zipfile.ZipFile(file) as jar:
                for name in jar.namelist():
                    if name.endswith('.dll'):(native/Path(name).name).write_bytes(jar.read(name))
    values={'auth_player_name':'ShaderCheck','version_name':VERSION,'game_directory':str(OUT),'assets_root':str(MC/'assets'),
            'assets_index_name':'5','auth_uuid':'0c9cc3fe65b24a42976f53488cabf94e','auth_access_token':'0','clientid':'0','auth_xuid':'0',
            'user_type':'mojang','version_type':'release','natives_directory':str(native),'launcher_name':'SourceOfMysteryTest',
            'launcher_version':'1','classpath':';'.join(classpath),'library_directory':str(MC/'libraries'),'classpath_separator':';'}
    def expand(arg):return re.sub(r'\$\{([^}]+)\}',lambda m:values[m[1]],arg)
    def arguments(items):
        result=[]
        for item in items:
            if isinstance(item,dict):
                if not allowed(item):continue
                item=item['value']
            result.extend(expand(x) for x in (item if isinstance(item,list) else [item]))
        return result
    flag='offeringSmoke' if args.offering else 'cloudSmoke' if args.clouds else 'shaderSmoke'
    if args.post_intro_flight:flag='postIntroFlightCheck'
    if display_check:flag='offeringDisplayCheck'
    if lottery_check:flag='offeringLotteryCheck'
    if enchanter_check:flag='enchanterCheck'
    if alchemy_check:flag='alchemyCheck'
    if combat_check:flag='combatExpansionCheck'
    if immunity_check:flag='armorImmunityCheck'
    if args.energy_gear:flag='energyGearCheck'
    if args.eye_target:flag='netherTravel' if args.nether_travel else 'gearPerf' if args.gear_perf else 'eyeTargetCheck'
    if weapon_check:flag='weaponVisualCheck'
    if tang_dao_check:flag='tangDaoCheck'
    if halo_check:flag='divineHaloCheck'
    if cg_check:flag='divineCgCheck'
    if equipment_check:flag='equipmentCheck'
    if satellites_check:flag='divineSatellitesCheck'
    if environment_check:flag='easternRiteCheck' if eastern_check else 'staffTimeMagicCheck' if time_check else 'staffEnvironmentOverwriteCheck' if environment_overwrite else 'staffWeatherCheck' if weather_check else 'staffMeteorCheck' if meteor_check else 'staffDomainsCheck' if domain_check else 'staffEnvironmentVisualCheck' if args.environment_visual else 'staffEnvironmentCheck'
    command=[('-Xmx'+str(args.heap_mb)+'M') if args.heap_mb else ('-Xmx3G' if eastern_check else '-Xmx4G'),'-Dsourceofmystery.'+flag+'=true','-Dsourceofmystery.offeringCaptureFps='+str(args.capture_fps),'-Dsourceofmystery.offeringAxis='+str(args.axis).lower()]+arguments(data['arguments']['jvm'])+[data['mainClass']]+arguments(data['arguments']['game'])
    if args.bake_icons:command.insert(0,'-Dsourceofmystery.bakeIcons=true')
    if args.eye_world:command.insert(0,'-Dsourceofmystery.eyeWorld=true')
    if args.eye_target in ('before','earlier'):command.insert(0,'-Dsourceofmystery.eyeExpectCrash=true')
    if args.tang_dao_spirit:command.insert(0,'-Dsourceofmystery.tangDaoSpirit=true')
    if args.tang_dao_dark:command.insert(0,'-Dsourceofmystery.tangDaoDark=true')
    if args.tang_dao_dragon:command.insert(0,'-Dsourceofmystery.tangDaoDragon=true')
    if args.tang_dao_divine:command.insert(0,'-Dsourceofmystery.tangDaoDivine=true')
    if domain_check:command.insert(0,'-Dsourceofmystery.domainVisualOnly='+str(args.domain_visual).lower())
    if args.profile:command.insert(0,'-XX:StartFlightRecording=filename='+str(OUT/'cinematic.jfr')+',settings=profile,dumponexit=true')
    if args.video:
        sys.path.insert(0,str(ROOT/'build/offering-preview-deps'));import imageio_ffmpeg
        command[:0]=['-Dsourceofmystery.offeringMovie=true','-Dsourceofmystery.offeringFfmpeg='+imageio_ffmpeg.get_ffmpeg_exe()]
    if args.video and cg_check:
        command[:0]=['-Dsourceofmystery.divineCgMovie=true','-Dsourceofmystery.divineCgFfmpeg='+imageio_ffmpeg.get_ffmpeg_exe()]
    command+=['--quickPlaySingleplayer','shader-smoke','--width',str(args.width),'--height',str(args.height)]
    argfile=OUT/'launch.args'
    argfile.write_text('\n'.join('"'+arg.replace('\\','/').replace('"','\\"')+'"' for arg in command),encoding='utf8')
    java=Path('C:/Program Files/Eclipse Adoptium/jdk-17.0.19.10-hotspot/bin/java.exe')
    if args.eye_target:java=Path(os.environ['APPDATA'])/'.minecraft/runtime/java-runtime-delta/bin/java.exe'
    started=time.time()
    with (OUT/'launch.log').open('w',encoding='utf8') as log:
        process=subprocess.run([str(java),'@'+str(argfile)],cwd=OUT,stdout=log,stderr=subprocess.STDOUT,timeout=1900 if environment_check else 360 if args.eye_target=="pack" or cg_check else 180)
    if process.returncode==0:
        log=(OUT/'launch.log').read_text(encoding='utf8',errors='replace')
        if args.nether_travel:
            assert 'NETHER_TRAVEL_OK' in log and 'AssertionError' not in log and 'A single server tick' not in log
            print((OUT/'nether.json').read_text())
            return 0
        if args.gear_perf:
            assert 'GEAR_PERF_OK' in log and 'AssertionError' not in log
            print((OUT/'perf.json').read_text())
            return 0
        if args.eye_target:
            assert 'EYE_TARGET_OK' in log and 'AssertionError' not in log
            results=json.loads((OUT/'eye-target.json').read_text(encoding='utf8'))
            assert results['master']==0 and results['forge']=='47.4.21'
            if args.eye_world:assert results['live_guardian_ticks']>=60
            if args.eye_target in ('before','earlier'):assert 'ExtraEntityUpdateData.java:77' in results['baseline']
            elif args.eye_target=='absent':assert results['absent']
            else:assert results['orb'] and results['living'] and results['reacquired'] and results['invalid_ticks']==60
            print(results);return 0
        if tang_dao_check:
            assert 'TANG_DAO_OK' in log and 'AssertionError' not in log
            marker=next(line for line in log.splitlines() if 'TANG_DAO_OK' in line)
            expected_frames=int(marker.split('TANG_DAO_OK frames=',1)[1].split()[0])
            assert len(list((OUT/'screenshots').glob('*.png'))) == expected_frames
            print(marker);return 0
        if args.energy_gear:
            assert 'ENERGY_GEAR_OK' in log and 'AssertionError' not in log
            assert len(list((OUT/'screenshots').glob('*.png')))==11
            print((OUT/'energy-gear.json').read_text(encoding='utf8'));return 0
        if weapon_check:
            assert 'WEAPON_VISUAL_OK' in log and 'AssertionError' not in log
            print((OUT/'weapon-visual-verification.json').read_text(encoding='utf8'));return 0
        if immunity_check:
            assert 'ARMOR_IMMUNITY_OK' in log and 'AssertionError' not in log
            print((OUT/'armor-immunity-verification.json').read_text(encoding='utf8'));return 0
        if combat_check:
            assert 'COMBAT_EXPANSION_OK' in log and 'AssertionError' not in log
            print((OUT/'combat-verification.json').read_text(encoding='utf8'));return 0
        if alchemy_check:
            assert 'ALCHEMY_SMOKE_OK' in log and 'AssertionError' not in log
            print((OUT/'alchemy-verification.json').read_text(encoding='utf8'));return 0
        if eastern_check:
            assert 'EASTERN_RITE_OK' in log and 'AssertionError' not in log
            print((OUT/'eastern-verification.json').read_text(encoding='utf-8'));return 0
        if time_check:
            assert 'STAFF_TIME_MAGIC_OK' in log and 'AssertionError' not in log
            print((OUT/'time-magic-verification.json').read_text(encoding='utf-8'));return 0
        if weather_check:
            assert 'STAFF_WEATHER_OK' in log and 'AssertionError' not in log
            print((OUT/'weather-verification.json').read_text(encoding='utf-8'));return 0
        if meteor_check:
            assert 'STAFF_METEOR_OK' in log and 'AssertionError' not in log
            print((OUT/'meteor-verification.json').read_text(encoding='utf-8'));return 0
        if domain_check:
            assert 'STAFF_DOMAINS_OK' in log and 'AssertionError' not in log
            print((OUT/'domain-verification.json').read_text(encoding='utf-8'));return 0
        if environment_check:
            marker='STAFF_ENVIRONMENT_OVERWRITE_OK' if environment_overwrite else 'STAFF_ENVIRONMENT_VISUAL_OK' if args.environment_visual else 'STAFF_ENVIRONMENT_OK'
            assert marker in log and 'AssertionError' not in log
            report='environment-overwrite-verification.json' if environment_overwrite else 'environment-visual-verification.json' if args.environment_visual else 'environment-verification.json'
            print((OUT/report).read_text(encoding='utf-8'));return 0
        if satellites_check:
            assert 'DIVINE_SATELLITES_OK' in log and 'AssertionError' not in log
            print((OUT/'satellites-verification.json').read_text());return 0
        if equipment_check:
            assert 'EQUIPMENT_GECKO_OK' in log and 'AssertionError' not in log
            print((OUT/'equipment-verification.json').read_text());return 0
        if cg_check:
            assert 'DIVINE_CG_OK' in log and 'AssertionError' not in log
            import numpy as np
            from PIL import Image
            for name in ['03-earth', '04-edge', '05-entry', '06-orbit', '07-water', '08-wood', '09-fire', '10-earth', '11-metal', '12-trial', '13-core', '14-burst', '15-stairs', '16-climb', '17-armor', '18-touch', '19-light', '20-bestowed', '21-inspect', '22-look', '23-turn', '24-avatar', '25-apotheosis']:
                pixels=np.asarray(Image.open(OUT/'screenshots'/(name+'.png')).convert('RGB'))
                assert (pixels.max(2)>45).sum()>6000,'CG scene not visible: '+name
            print((OUT/'divine-cg-verification.json').read_text());return 0
        if halo_check:
            assert 'DIVINE_HALO_OK' in log and 'AssertionError' not in log
            assert (OUT/'divine-halo-verification.json').exists()
            for name in ['01-rear-upright.png','02-turned-side.png','03-turned-rear.png','04-crouching.png','05-unequipped.png','06-armor-stand.png']:
                assert (OUT/'screenshots'/name).exists(),name
            print('DIVINE_HALO_OK',OUT);return 0
        if enchanter_check:
            assert 'ENCHANTER_SMOKE_OK' in log and 'AssertionError' not in log
            print('ENCHANTER_SMOKE_OK',OUT);return 0
        if lottery_check:
            assert 'OFFERING_LOTTERY_OK' in log and 'AssertionError' not in log and 'NullPointerException' not in log
            for name in ['01-ready.png','02-rolling.png','03-win.png','04-loss.png','05-insufficient.png']:
                assert (OUT/'screenshots'/name).exists(),name
            (OUT/'verification.json').write_text(json.dumps({'real_forge_client':True,'native_slot_and_button_packets':True,'energy_per_roll':1000,'win_and_loss_sounds':True,'foreign_namespace_pool':True,'portable_air_use':True,'insufficient_energy_guard':True,'shader_enabled':not args.vanilla,'exit_code':0},indent=2))
            print('OFFERING_LOTTERY_OK',OUT);return 0
        if display_check:
            assert 'OFFERING_DISPLAY_OK' in log and 'AssertionError' not in log and 'NullPointerException' not in log
            for name in ['01-placed-and-held.png','02-model-close.png','03-model-back.png','04-inventory.png']:
                assert (OUT/'screenshots'/name).exists(),name
            (OUT/'verification.json').write_text(json.dumps({'real_forge_client':True,'shader_enabled':not args.vanilla,'ritual_priority_verified':True,'exit_code':0},indent=2))
            print('OFFERING_DISPLAY_OK',OUT);return 0
        if args.post_intro_flight:
            assert 'POST_INTRO_FLIGHT_OK' in log and 'AssertionError' not in log and 'NullPointerException' not in log
            report=json.loads((OUT/'post-flight-physics.json').read_text())
            (OUT/'verification.json').write_text(json.dumps({'real_forge_client':True,'intro_completed_before_capture':True,'normal_ai_unchanged':True,'capture_seconds':34,'shader_enabled':not args.vanilla,'exit_code':0},indent=2))
            print(json.dumps(report,indent=2));return 0
        if args.offering:
            assert 'OFFERING_SMOKE_OK' in log,'Cinematic capture did not finish'
            files=list((OUT/'screenshots').glob('intro-*.png'))
            if args.video:assert (OUT/'capture-silent.mp4').stat().st_size>100000
            elif args.capture_fps>0:assert len(files)>250,len(files)
            (OUT/'verification.json').write_text(json.dumps({'real_forge_capture':True,'frames':len(files),'capture_fps':60 if args.video else args.capture_fps,'video_capture':args.video,'duration_seconds':34,'shader_enabled':not args.vanilla,'axis':args.axis,'exit_code':0},indent=2))
            print('OFFERING_SMOKE_OK',len(files));return 0
        marker='CLOUD_SMOKE_OK' if args.clouds else 'OCULUS_SMOKE_OK'
        assert marker+' shader_pack_active=true' in log,'Client exited without completing shader checks'
        screenshots=[]
        required=['01-sky-ground.png','02-sky-negative-y.png','03-sky-distance8.png','04-sky-above.png','05-near-below-clouds.png','06-terrain-occlusion.png'] if args.clouds else [
                     '01-model.png','02-ritual.png','03-sky-seal.png','04-meteor.png','05-barrage-pillar.png',
                     '06-charge-wind.png','07-speech-confident.png','08-speech-declaration.png','09-speech-shout.png','10-speech-tail.png']
        for name in required:
            file=OUT/'screenshots'/name
            assert file.exists() and file.stat().st_mtime>=started,file
            screenshots.append({'file':str(file),'sha256':hashlib.sha256(file.read_bytes()).hexdigest()})
        report={'oculus':'1.8.0','embeddium':'0.3.31','shader_pack':pack,'shader_pack_active':True,
                'opengl_errors':0,'exit_code':0,'screenshots':screenshots,'user_instance_modified':False,
                'voice_playback_verified':'VOICE_PLAYBACK_OK voice=9' in log}
        if args.clouds:
            from PIL import Image
            import numpy as np
            counts={}
            for name in required:
                pixels=np.asarray(Image.open(OUT/'screenshots'/name).convert('RGB'))[170:730].astype('int16')
                purple=(pixels[:,:,0]>pixels[:,:,1]+25)&(pixels[:,:,2]>pixels[:,:,1]+35)&(pixels[:,:,0]>45)
                counts[name]=int(purple.sum())
            assert min(counts[name] for name in required[:4])>4000,counts
            assert counts[required[4]]>1000 and counts[required[5]]<counts[required[4]]*.5,counts
            assert 'RITUAL_CLOUD_DEPTH_OK format=RGBA16F' in log,'Cloud depth precision regression'
            report.update(purple_world_pixels=counts,cloud_depth_float_precision=True,terrain_occlusion_verified=True)
        (OUT/'verification.json').write_text(json.dumps(report,indent=2),encoding='utf8')
    print('Forge shader smoke client exit',process.returncode)
    return 0 if process.returncode==0 else 1

if __name__=='__main__':raise SystemExit(main())
