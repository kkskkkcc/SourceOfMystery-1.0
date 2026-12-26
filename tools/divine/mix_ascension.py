"""Rebuild the sound design from the last shipped mod, with a fixed seed.
No recordings from outside the project. Run after author_ascension.py."""
import json,sys,subprocess,zipfile,shutil
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import numpy as np
import imageio_ffmpeg
from scipy.signal import butter,sosfilt,fftconvolve,resample_poly
from generate_cg_audio import real

ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'build/ascension'
A=ROOT/'src/main/resources/assets/sourceofmystery'
SRC=ROOT/'build/gear-perf/sourceofmystery-gear-performance-8b3a5a488893.jar'
FF=imageio_ffmpeg.get_ffmpeg_exe()
R=44100
rng=np.random.default_rng(262612)
T=lambda n:np.arange(round(n*R))/R
pi=np.pi
def read(p):
    return np.frombuffer(subprocess.check_output([FF,'-v','error','-i',str(p),'-ac','2','-ar',str(R),'-f','f32le','-']),np.float32).reshape(-1,2).astype(float)
def write(path,x):
    path.parent.mkdir(exist_ok=True,parents=True)
    enc=['-c:a','libvorbis','-q:a','6'] if path.suffix=='.ogg' else ['-c:a','pcm_s24le']
    subprocess.run([FF,'-v','error','-y','-ar',str(R),'-ac',str(1 if x.ndim==1 else 2),'-f','f32le','-i','-',*enc,str(path)],input=x.astype('<f4').tobytes(),check=True)
def filt(x,lo,hi):
    return sosfilt(butter(2,[lo,hi],fs=R,btype='bandpass',output='sos'),x,axis=0)
def air(t,lo,hi):
    y=filt(rng.normal(size=len(t)),lo,hi)
    return y/(np.std(y)+1e-9)
def wave(f):return np.sin(2*pi*np.cumsum(f)/R)
def db(x):return round(20*np.log10(max(x,1e-8)),2)
def gain(x,rms,peak=.49):
    return x*min(10**(rms/20)/max(np.std(x),1e-9),peak/max(np.max(np.abs(x)),1e-9))
def env(t,attack,release):
    return np.sin(pi*.5*np.clip(t/attack,0,1))**2*np.sin(pi*.5*np.clip((t[-1]-t)/release,0,1))**2
def fade(x,attack=.003,release=.085):
    y=env(T(len(x)/R),attack,release)
    return x*y.reshape(-1,*([1]*(x.ndim-1)))
def stereo(x,pan=0):
    return np.column_stack((x*np.sqrt(1-pan),x*np.sqrt(1+pan)))
def mix(x,y,when=0,level=1,pan=0):
    if y.ndim==1 and x.ndim==2:y=stereo(y,pan)
    i=round(R*when)
    a=x[i:i+len(y)]
    a+=y[:len(a)]*level
def hall(x,tail=1.7,wet=.22):
    if x.ndim==1:x=stereo(x)
    t=T(tail)
    out=x.copy()
    for i in range(2):
        ir=air(t,180,6400)*np.exp(-7*t/tail)*np.clip((t-.032)*100,0,1)
        ir/=np.linalg.norm(ir)
        for k in range(4):ir[int(R*(.047+.063*k+.014*i))]+=.75/(1+k)
        out[:,i]+=wet*fftconvolve(x[:,i],ir)[:len(x)]
    return out
def thump(t,f=48,decay=5):
    return (wave(f+112*np.exp(-34*t))+.28*wave(2*f+200*np.exp(-32*t))+.35*air(t,70,245))*np.exp(-t*decay)*np.clip(t*420,0,1)
def metal(t,f):
    return sum(wave(r*f+2*np.sin(t*4))*np.exp(-t*(2.6+.45*r))/r**.78 for r in [1,1.51,2.13,3.98,5.32])*np.clip(t*520,0,1)
def crack(t):
    return air(t,1700,10600)*np.exp(-75*t)+.52*air(t,520,3500)*np.exp(-18*t)
def roll(t):
    return (.48*air(t,54,197)+.13*air(t,165,660))*np.exp(-2*t)*(1+.48*np.sin(t*31)+.29*np.sin(t*67))
def sweep(t,seconds=.45):
    u=t/seconds
    return (.76*air(t,130,730)+.39*air(t,660,3160)*u+.13*air(t,4000,8600))*np.exp(-((u-.58)*4.1)**2)
def break_effect(t):
    return thump(t,45,2.85)*1.28+crack(t)*.94+roll(t)*.95+.25*metal(t,458)
def element(i):
    # Travelling front, individual material details, chest contact at story +0.54.
    t=T(5.1)
    x=stereo((.21*roll(t)+.28*thump(t,52+i*4,4)+.10*crack(t)))
    hit=real(5+i*.6+.54)-real(5+i*.6)
    pan=[-.68,.65,-.39,.34,-.05][i]
    u=np.clip(t/hit,0,1)
    bed=env(t,.33,1.32)*(1-.95*np.clip((t-hit)*8,0,1))*(.4+.55*u**3)
    s=air(t,145,520)*.17+air(t,700,2980)*u**3*.11
    if i==0: # water: spray and dispersed bubble chirps
        s+=air(t,310,3600)*(.14+.09*np.sin(8*t))+.13*air(t,5000,11400)*u
        for _ in range(41):
            q=T(.17);mix(s,wave(rng.uniform(440,2100)*(1+2*q))*np.exp(-32*q),rng.uniform(0,hit),.21)
    if i==1: # wood: a twisting trunk with leaf flutter
        s+=air(t,3500,9100)*(.09+.04*np.sin(t*48))*(1+.57*np.sin(16*t))
        for k in range(13):
            q=T(.37);mix(s,metal(q,217+k*14)*np.exp(-15*q)+.22*crack(q),.22+.15*k+rng.uniform(0,.07),.32)
    if i==2: # fire: turbulent ignition and hot sparks
        s+=air(t,98,355)*.27+air(t,260,1460)*(.18+.08*np.sin(22*t))
        for _ in range(55):
            q=T(.06);mix(s,crack(q)*np.exp(-77*q),rng.uniform(.08,hit),rng.uniform(.1,.53))
    if i==3: # earth: broken stone, debris
        s+=air(t,45,165)*.33
        for _ in range(25):
            q=T(.3);mix(s,thump(q,rng.uniform(60,190),21)+.28*crack(q),rng.uniform(.2,hit),rng.uniform(.15,.48))
    if i==4: # metal: bowed rim, blades contracting into a single strike
        s+=.16*metal(t,583)+.12*wave(590+230*u**3+6*np.sin(37*t))+.04*air(t,5430,9420)
        for k in range(5):mix(s,metal(T(.85),862+77*k),.4*k,.21)
    x+=stereo(s*bed,pan*(1-u))
    q=T(1.3);mix(x,thump(q,63-i*5,6)+.32*crack(q)+.22*metal(q,392+i*43),hit,.95)
    return gain(fade(hall(x,2,.24)),-21.8,.59)
def step(i):
    t=T(1.04)
    f=[112,98,106,89][i]
    x=thump(t,f,28)*.68+.21*crack(t)+air(t,180,1350)*np.exp(-33*t)*.38
    for k in range(3):
        q=T(.52)
        mix(x,metal(q,f*(5+k*2.21))*.045+air(q,740,4220)*np.exp(-33*q)*.19,.037+.034*k)
    return gain(fade(hall(stereo(x,(-1)**i*.14),1.28,.28)),-28,.49)
def special():
    clips={name:element(i) for i,name in enumerate(['water','wood','fire','earth','metal'])}
    for i,name in enumerate(['step','step_l','step_r','step_soft']):clips[name]=step(i)
    t=T(22.91)
    f=np.clip((t-13)/9.45,0,1)
    phase=2*pi*(t*.28+np.maximum(0,t-13)**3*.012)
    x=stereo(air(t,53,199)*(.09+.23*f)*env(t,.26,.37))
    wind=air(t,310,2950)*(.035+.12*f)*(.6+.4*np.cos(phase))
    whine=wave(146.83*(1+f**3*2)+2*np.sin(phase))*.14+wave(293.66*(1+f**3*2))*.061
    x+=stereo((wind+whine)*env(t,2.5,.52),.76*np.sin(phase))
    for beat in (4.2,6.,7.5,8.7,9.6,10.32,10.93,11.43,11.82,12.1,12.32):
        mix(x,thump(T(.53),51+beat*1.5,10),beat+10,.42)
    mix(x,sweep(T(2.73),2.5),19.78,.16)
    mix(x,metal(T(.52),880),22.21,.42)
    for k in range(3):
        q=T(2);mix(x,break_effect(q),(.67,1.91,3.23)[k],.66+k*.16,(k-1)*.42)
    for k in range(5):
        mix(x,sweep(T(1.05),.94),6.5+1.24*k,.105,.62-.25*k)
        mix(x,metal(T(1.46),392*2**(k/12)),7.5+1.24*k,.094,.38)
    clips['trial']=gain(fade(hall(x),.06,.21),-20.7,.64)
    for name,duration,weight in [('breakthrough',6.9,.95),('avatar',9.26,.65)]:
        t=T(duration);x=stereo(break_effect(t)*weight+.23*metal(t,294)+.21*wave(83-46*(1-np.exp(-4*t)))*np.exp(-t*1.1))
        for k in range(8):mix(x,crack(T(.34)),.095+.047*k,.15,(-1)**k*.6)
        if name=='breakthrough':
            mix(x,air(t,120,930)*env(t,1.3,2.4),0,.068)
            mix(x,metal(T(5.3),293.66),1.38,.65)
            mix(x,metal(T(4.2),440),2.49,.37)
        if name=='avatar':x+=stereo(.48*metal(t,146)*np.exp(.84*t)+.095*air(t,220,930)*env(t,.6,3.9))
        clips[name]=gain(fade(hall(x,3.5,.35),.004,.66),-22,.74)
    t=T(4.42)
    clips['turn']=gain(fade(hall(stereo(sweep(t,3.68)*.27+.19*metal(t,378),.51*np.sin(3.3*t)),1.92)),-28,.36)
    return clips

def hymn(length,notes,bright=False):
    # A single ascending five-note call, then a much wider answer on the reveal.
    x=np.zeros((len(T(length)),2))
    for start,duration,midi,level in notes:
        t=T(duration)
        f=440*2**((midi-69)/12)
        y=np.zeros((len(t),2))
        for k in range(4):
            phi=2*pi/R*np.cumsum(f*(1+(k-1.5)*.0022+.0014*np.sin(31*t+k)*np.minimum(t,1)))
            v=sum(np.sin(phi*h+.87*k*h)*h**(-1.35 if bright else -1.62) for h in range(1,9))
            y+=stereo(v*env(t,.27+.069*k,.61),-.59+k*.39)
        y+=stereo(np.sin(pi*f*t)*env(t,.51,.84)*.62)
        mix(x,y,start,level)
        mix(x,metal(T(2.1),f*2),start,.45*level)
    return fade(hall(x,3.3,.29),.02,.59)

def scene(base):
    clips=special()
    for name,length,rms,peak in [('ascent',8.8,-23,.52),('void',28.34,-27,.33),('call',5.1,-26,.33),
        ('stairs',6.8,-24,.44),('approach',18.5,-26,.38),('heart',3.85,-23,.44),('touch',3.63,-23,.4),
        ('bestowal',7.8,-20,.66),('armor',2.4,-23,.47),('divinity',19.65,-24,.41),('throne',12.98,-24,.39)]:
        x=read(base/'divine_cg'/(name+'.ogg'))
        if name=='approach': # preserve the original cadence without raising pitch
            x=np.frombuffer(subprocess.check_output([FF,'-v','error','-i',str(base/'divine_cg/approach.ogg'),'-af','atempo=1.34','-ar',str(R),'-ac','2','-f','f32le','-']),np.float32).reshape(-1,2)
        if name in ('touch','heart'):
            # retain both contact and the inhalation ending
            u=np.arange(round(R*length))*len(x)/(R*length)
            if name=='touch':x=np.vstack([x[:int(R*.75)],x[-int(R*(length-.75)):]*np.clip(np.arange(int(R*(length-.75)))[:,None]/2000,0,1)])
        t=T(length)
        out=np.zeros((len(t),2))
        mix(out,filt(x,30,12400))
        # Keep the foundation in the centre and make room for transients.
        mid=out.mean(axis=1)
        out=stereo(mid)+.59*filt(out-stereo(mid),166,13800)
        if name=='ascent':
            out*=np.interp(t,[0,3.7,5.7,7.65,8.8],[.82,1,.26,.46,.82])[:,None]
            mix(out,thump(T(2.2),48,4),.28,.42)
            mix(out,sweep(T(3),2.8),1.42,.18,-.24)
            mix(out,sweep(T(1.5),1.33),2.89,.13,.34)
            mix(out,break_effect(T(2)),4.84,.23)
        elif name=='stairs':
            out*=.49
            mix(out,thump(T(1.72),61,5)+.11*crack(T(1.72)),real(10.65)-real(10),.46)
            for i in range(5):
                q=T(1.54); at=real(10.8+i*.21)-real(10)
                mix(out,sweep(T(.74),.72),at-.62,.08,(i-2)*.16)
                mix(out,thump(q,85-i*6,9)+.21*metal(q,530+i*66)+.25*crack(q),at,.4,(i-2)*.13)
        elif name=='touch':
            out*=env(t,.006,.16)[:,None]
            mix(out,metal(T(1.5),734),real(22.5)-real(22.1),.21,.28)
        elif name=='bestowal':
            mix(out,break_effect(T(2.3)),real(24.7)-real(24.1),.32)
        elif name=='throne':
            mix(out,roll(t),.2,.23)
        elif name=='divinity':
            out*=np.interp(t,[0,7,10.9,11.16,15,19.65],[1,1,.26,.21,.91,0])[:,None]
        clips[name]=gain(fade(out,.009,min(.68,length*.16)),rms,peak)
    # Water, wood, fire, earth and metal. Answer the same intervals in the upper register.
    line=[(7.5+4*k,4.76,n,1+k*.105) for k,n in enumerate((50,53,55,57,60))]
    line[:0]=[(.08,7.6,38,.58),(2.26,6,45,.39),(5.21,4.8,57,.25)]
    clips['void']+=gain(hymn(28.34,line),-28,.2)
    answer=[(0,3.6,50,1),(1.14,2.95,57,.55),(2.6,3.1,62,.72),(3.1,2.8,66,.56),(3.61,2.84,69,.58),(4.24,2.48,74,.68)]
    answer=[(s*1.39,d*1.82,n,v) for s,d,n,v in answer]
    answer.extend([(6.22,6.3,50,.75),(7.3,4.95,69,.24),(8.34,4.33,74,.4)])
    clips['divinity']+=gain(hymn(19.65,[(3.8,7.6,50,.62),(7,6.7,57,.58),(12.65,6.7,45,.6),(14.2,4.7,52,.36)]),-31,.16)
    clips['trial']+=gain(hymn(22.91,[(.04,14.8,35,.83),(.8,15.2,36,.68),(13.1,9.38,47,.36),(17.6,4.95,54,.29)]),-29,.16)
    clips['throne']+=gain(hymn(12.98,answer,True),-26,.23)
    clips['divinity'][-int(R*2):]*=np.linspace(1,0,int(R*2))[:,None]
    clips['trial'][-int(.36*R):]*=np.clip(np.linspace(1,-2,int(.36*R)),0,1)[:,None]
    return clips

def design():
    result={}
    # Positional effects must be mono, or OpenAL will not pan them with the source.
    for key in ['dragon_soul.slash','dragon_soul.cleave','dragon_soul.thrust','weeping_death_lord.swing','weeping_death_lord.shatter','weeping_death_lord.quake','gear.shield','gear.break']:
        for n in range(3):
            t=T(1.55 if key.endswith(('quake','break')) else .86)
            rate=1+.055*(n-1)
            if key.endswith('shield'):x=metal(t,730*rate)*.36+.34*thump(t,128,17)+.21*crack(t)
            elif key.endswith('break'):x=.35*metal(t,440*rate)+.56*thump(t,90,8)+.28*air(t,870,4700)*np.exp(-6*t)
            elif key.endswith('quake'):x=roll(t)+thump(t,44*rate,3)+.28*crack(t)
            elif key.endswith('shatter'):
                x=crack(t)*.29
                for _ in range(14):mix(x,metal(T(.61),rng.uniform(990,2430)),rng.uniform(0,.24),.15)
            else:
                d={'slash':.155,'cleave':.265,'thrust':.12,'swing':.42}[key.split('.')[-1]]*rate
                x=sweep(t,d)
                mix(x,metal(T(.6),176/d)*np.exp(-T(.6)*6),d*.52,.24)
                mix(x,thump(T(.59),50+11/d,16),d*.55,.55)
            result[key+str(n)]=gain(fade(hall(x,.93,.18).mean(1)),-25 if 'gear' not in key else -27,.55)
    for k,f in [('on',810),('off',530),('protect',326)]:
        t=T(1.8 if k=='protect' else .58)
        x=metal(t,f)*np.exp(-t*(.1 if k=='protect' else 6))+.24*crack(t)
        if k=='protect':x+=thump(t)+.36*roll(t)
        else:x+=.24*wave(f*(1+.29*np.tanh((t-.07)*28)*(1 if k=='on' else -1)))*np.exp(-13*t)
        result['gear.'+k]=gain(fade(hall(x,.8,.23).mean(1)),-25,.48)
    for key,f,sec in [('slam',47,2.75),('charge',96,1.4),('orb_charge',55,1.15),('orb_explode',49,2.9),('descend',69,3.2)]:
        t=T(sec)
        if 'charge' in key:
            x=(.26*air(t,74,580)+.14*air(t,680,3800)*(t/sec)**2+wave(f*(1+(t/sec)**3))*.45)*env(t,sec*.82,.2)
        else:
            x=break_effect(t)+.58*wave(f+16*np.exp(-t*5))*np.exp(-t*2)
            if key=='descend':x+=air(t,95,940)*env(t,.7,2)*.29
            if key=='orb_explode':mix(x,thump(T(1.5),36,3),.18,.84)
        result['divine_heavenly_dao.'+key]=gain(fade(hall(x,1.95,.29).mean(1)),-23 if 'charge' in key else -21,.63)
    for i,key in enumerate(['staff.environment_shift','staff.domain_expansion','staff.weather_control','archmage']):
        t=T(1.64);f=[107,60,84,166][i]
        x=sweep(t,2.15)*.38+wave(f+f*(t/1.65)**3)*env(t,1.35,.26)*.48
        if i==0:x+=.24*metal(t,521)
        if i==1:x+=.35*roll(t)
        if i==2:x+=.29*air(t,170,1400)*env(t,.7,.6)
        if i==3:x+=.29*metal(t,878)
        result[key+'.charge']=gain(fade(hall(x).mean(1)),-24,.48)
        t=T(2.53)
        x=roll(t)*(.5+i*.16)+.47*thump(t,f,4)+.15*crack(t)
        if i==0:x+=.36*metal(t,656)
        if i==1:mix(x,thump(T(1.5),43,3),.18,.78)
        if i==2:mix(x,air(t,350,1700)*env(t,.28,2)*.22,0)
        if i==3:x+=.34*metal(t,333)+.29*sweep(t,.8)
        result[key+'.release']=gain(fade(hall(x,2.3,.32).mean(1)),-23,.54)
    return result

names={'water':('水 · 沧海奔涌','Water surges'),'wood':('木 · 万木破土','Roots split the earth'),
'fire':('火 · 烈焰腾空','Flame erupts'),'earth':('土 · 山岳震动','Mountains rumble'),'metal':('金 · 百刃齐鸣','Metal resonates'),
'trial':('天劫降临','Heavenly tribulation'),'breakthrough':('五行归一','Five elements unite'),
'turn':('神甲轻响','Armor shifts'),'avatar':('法相显圣','The divine form awakens'),'throne':('神座显现','The throne rises')}
gear={'on':('能量增伤开启','Energy surge enabled'),'off':('能量增伤关闭','Energy surge disabled'),
'shield':('护盾抵挡伤害','Shield absorbs a hit'),'break':('护盾消散','Shield dissipates'),'protect':('天佑护身','Divine protection')}
def save_json(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
def main():
    base=OUT/'old/sounds'
    with zipfile.ZipFile(SRC) as z:
        for n in z.namelist():
            if '/sounds/' in n and n.endswith('.ogg'):
                p=base/n.split('/sounds/')[1]
                p.parent.mkdir(exist_ok=True,parents=True);p.write_bytes(z.read(n))
        mapping=json.loads(z.read('assets/sourceofmystery/sounds.json'))
    cg=scene(base)
    fx=design()
    tasks=[]
    for name,x in cg.items():
        tasks.append((A/'sounds/divine_cg'/(name+'.ogg'),x))
        mapping['divine_cg.'+name]={'subtitle':'subtitles.sourceofmystery.divine_cg.'+('step' if name.startswith('step') else name),
          'sounds':[dict(name='sourceofmystery:divine_cg/'+name,stream=len(x)>R*7)]}
    groups={}
    for key,x in fx.items():
        name='resonance/'+key.replace('.','/')
        tasks.append((A/'sounds'/(name+'.ogg'),x))
        eid=key.rstrip('012')
        groups.setdefault(eid,[]).append(dict(name='sourceofmystery:'+name,attenuation_distance=64 if eid.startswith('staff.') else 16))
    for key,sounds in groups.items():mapping[key]=dict(subtitle=mapping.get(key,{}).get('subtitle','subtitles.sourceofmystery.'+key),sounds=sounds)
    # Preserve spatial radius, voice actors, and animation lengths. Tame large peaks in the source file
    # instead of multiplying a high playSound radius by a tiny sounds.json volume.
    def level(p):
        rel=p.relative_to(base)
        x=read(p).mean(1)
        if 'dragon_soul' in str(p): y=gain(filt(x,68,13700),-20.8,.50)
        elif 'voice' in str(p): y=gain(filt(x,68,13700),-21.3,.50)
        elif 'weather' in str(p):
            # Smooth level across variants, cut subsonics and preserve the original loop length.
            y=gain(x,-23,.47)
        elif 'staff' in str(p):y=gain(filt(x,32,15400),-24.2 if 'charge' in str(p) else -22.7,.51)
        elif 'meteor_fall' in str(p):y=gain(filt(x,32,12800),-21.7,.52)
        elif 'heel_step' in str(p):y=gain(x,-28,.45)
        else:y=gain(x,-24,.5)
        write(A/'sounds'/rel,y if 'weather' in str(p) else fade(y,.001,.016))
    with ThreadPoolExecutor(4) as pool:
        list(pool.map(level,[p for p in base.rglob('*.ogg') if 'divine_cg' not in str(p)]))
        list(pool.map(lambda v:write(*v),tasks))
    save_json(A/'sounds.json',mapping)
    for i,lang in enumerate(['zh_cn','en_us']):
        p=A/'lang'/(lang+'.json')
        table=json.loads(p.read_text(encoding='utf8'))
        for prefix,labels in [('divine_cg.',names),('gear.',gear),('staff.domain_expansion.',{
              'charge':('领域蓄势','Domain gathers power'),'release':('领域展开','Domain expands')})]:
            for k,pair in labels.items():table['subtitles.sourceofmystery.'+prefix+k]=pair[i]
        save_json(p,table)
    track=json.loads((A/'cinematic/divine_ascension.json').read_text())
    mixdown=np.zeros((round(real(35.7)*R),2))
    timeline=[]
    for t,name,volume in [[0,'ascent',1],*track['cues']]:
        y=read(A/'sounds/divine_cg'/(name+'.ogg'))
        mix(mixdown,y,real(t),volume)
        timeline.append((round(real(t),4),name,volume,len(y)/R))
    print('CG peak dB',db(abs(mixdown).max()),'RMS',db(np.std(mixdown)),flush=True)
    assert abs(mixdown).max()<.87
    write(OUT/'ascension.wav',mixdown)
    save_json(OUT/'cues.json',timeline)
    # A short, uncompressed audition strip using the encoded game files.
    montage=np.zeros((R*26,2))
    for k,key in enumerate(('gear.on','gear.off','gear.shield0','gear.break1','gear.protect','dragon_soul.slash2','dragon_soul.thrust1','weeping_death_lord.swing1','weeping_death_lord.quake1','staff.domain_expansion.charge','staff.domain_expansion.release','divine_heavenly_dao.charge','divine_heavenly_dao.slam','divine_heavenly_dao.orb_charge','divine_heavenly_dao.orb_explode')):
        mix(montage,read(A/'sounds/resonance'/(key.replace('.','/')+'.ogg')),k*1.59,.83)
    write(OUT/'effects.wav',montage)
    print('CG clips',len(cg),'FX',len(fx),'events',len(mapping))
if __name__=='__main__':main()
