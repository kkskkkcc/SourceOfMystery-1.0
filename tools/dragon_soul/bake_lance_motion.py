"""Coralie performance for the skinned rig. Game XYZ degrees, timing in ticks at 20 Hz."""
from pathlib import Path
import json,numpy as np
from scipy.interpolate import PchipInterpolator,CubicSpline
assets=Path(__file__).resolve().parents[2]/'src/main/resources/assets/sourceofmystery'
source=assets/'animations/entity/dragon_soul.animation.json'
file=json.loads(source.read_text('utf8'));a=file['animations']
dest=source.with_name('coralie.animation.json')
dest.parent.mkdir(exist_ok=True,parents=True)
# lean, turn, bank, weapon arm [shoulder elbow spread], free arm, thighs/knees,
# spear [elevation sweep], wing stroke, open/close free hand, root lift, grip
def P(lean=1,turn=-9,bank=2,R=(9,28,22),L=(4,19,25),legs=(6,18,22,32),tip=(23,25),wing=2,curl=.25,y=0,hold=1,x=0,z=0,fan=0,eyes=0):
 return np.array([lean,turn,bank,*R,*L,*legs,*tip,wing,curl,y,hold,x,z,fan,eyes],float)
def mod(p,**kw):
 q=p.copy()
 for k,z in kw.items():q['lean turn bank r e s l f b hip knee thigh shin pitch arc wing curl y hold x z fan eyes'.split().index(k)]=z
 return q
def turn_curve(name,t):
 if name in ('slash','slash_fast'):
  t=t-(24 if name=='slash' else 15)
  keys=[(-15,0),(-10,-9),(-5,-24),(-3,-23),(-1,-8),(0,-2),(2,14),(3,31),(5,66),(9,198),(12,299),(15,352),(17,360)]
 elif name in ('thrust','thrust_fast'):
  t=t-(7 if name=='thrust' else 5)
  keys=[(-5,0),(-3,-8),(0,0),(2,9),(6,18),(9,5),(12,0)]
 else:return 0.
 return float(PchipInterpolator(*zip(*keys))(np.clip(t,keys[0][0],keys[-1][0])))
def clip(name,events,loop=False):
 # Articulate the free wrist independently, then let the wing tips and the
 # hanging leg catch up with the pelvis. Grounded hand/foot contacts stay keyed.

 k='boss_'+name
 times=np.array([e[0] for e in events],float);end=int(times[-1])
 data=np.stack([e[1] for e in events])
 curve=CubicSpline(times,data,bc_type='periodic') if loop else PchipInterpolator(times,data)
 def at(t):return curve(t%end if loop else np.clip(t,0,end))
 bones={}
 def key(b,t,r,kind='rotation'):
  # Bake curves once. Runtime only needs sub-tick linear interpolation.
  if kind=='rotation':
   rest=18 if b=='RightArm' else -18 if b=='LeftArm' else 0
   r=[-r[0],-r[1],r[2]-rest]
  bones.setdefault(b,{}).setdefault(kind,{})[str(round(t/20,4))]=[round(float(x),3) for x in r]
 # Filter sparse joins offline. The loaded animation stays the same size. Preserve
 # impact poses and endpoints while giving the pelvis, hands and trailing bones
 # different acceleration profiles. Smooth the entire ultimate before splitting.
 contacts={'cleave':[17],'thrust':[7],'slash':[24],'kick':[12],'grab':[12],
           'cleave_fast':[5],'thrust_fast':[5],'slash_fast':[15],'grab_fast':[5],
           'grab_throw':[5],'spear_throw':[15],'spear_catch':[2],
           'magic':[16,20,24,28,32],'full':[10+20*i+h for i in range(5) for h in (3,10,16)]+[116]}
 def ease_pose(t):
  if loop:return at(t)
  phase=np.clip(min(t,end-t)/3,0,1)
  for hit in contacts.get(name,[]):phase=min(phase,abs(hit-t)/1.8)
  blend=phase*phase*(3-2*phase)
  wide=.69 if name.endswith('_fast') else .91
  window=at(t+wide*np.arange(-3,4))
  q=np.average(window,axis=0,weights=[1,6,15,20,15,6,1])
  return at(t)+(q-at(t))*blend
 if name=='taunt':
  gesture=PchipInterpolator([0,4,9,14,16,18,21,25,29,32],
   [[0,0,0,0],[2,3,0,0],[4,6,4,2],[5,3,8,-40],[4,2,4,-29],[2,-3,-7,18],[0,-4,-4,9],[-3,-2,7,0],[-1,0,1,0],[0,0,0,0]])
 # The right forearm spare channel stores axial travel in model units.
 # Centre the staff in guard. Open the rear of the grip on the wind-up
 # for clearance behind the elbow, then let the recovery close it again.
 def grip(t):
  if name in ('hover','stance','fly','taunt','magic','teleport_charge','teleport_arrive'):return 13.
  release={'slash':8,'cleave':4,'kick':4,'full':7,'grab':10}.get(name,0)
  if release:
   u=min(1,t/release)
   return 13*(1-u)**2*(1+2*u)
  return 0.
 for t in range(end+1):
  p=ease_pose(t);lean,turn,bank,r,e,s,l,f,b,hip,knee,thigh,shin,pitch,arc,wing,curl,y,hold,x,z,fan,eyes=p
  lead=ease_pose(t+.85);lag=ease_pose(t-1.25);trail=ease_pose(t-2.6)
  neck,tilt,palm,index=gesture(t) if name=='taunt' else (0,0,0,0)
  # Fingers, wings and feet absorb the follow-through after a strike.
  if not loop:
   hipLead=ease_pose(t+.52)
   hip+=.27*(hipLead[9]-hip);thigh+=.27*(hipLead[11]-thigh)
   late=ease_pose(t-.72)
   knee+=.44*(late[10]-knee);shin+=.44*(late[12]-shin)
   if name=='kick' and 11<=t<=13:shin=p[12]
   wing+=.36*(lag[15]-wing)
   b+=.23*(lag[8]-b)
   if name not in ('grab','grab_fast','spear_throw','spear_catch'):
    f+=.29*(late[7]-f);curl+=.42*(late[16]-curl)
  # Lead with the pelvis. Counterbalance in the ribcage, neck and trailing foot.
  calm=name in ('hover','stance','carry','fly')
  breath=np.sin(2*np.pi*t/end*(2 if name in ('hover','stance') else 1)) if calm else 0.
  # Turn the pelvis under a nearly square chest. Depth separates the thighs
  # before their silhouettes cross. The leading knee remains soft, not locked.
  resting=name=='hover'
  if resting:
   a0=2*np.pi*t/end
   hip=-7+.55*np.sin(2*a0-.94);knee=11+1.45*np.sin(2*a0-1.56)
   thigh=14+.65*np.sin(a0);shin=2.2+.35*np.sin(a0-.6)
   r=-17+.8*np.sin(2*a0-.7);e=12+1.15*breath;s=25+.7*np.sin(a0-.46)
   pitch,arc=45,-100
  key('Root',t,[-x,y+2.6,-z],'position')
  if name in ('slash','slash_fast','thrust','thrust_fast'):key('Root',t,[0,turn_curve(name,t),0])
  key('AllBody',t,[lean*.53,(-16 if resting else lead[1]*.29),bank*.53])
  key('UpBody',t,[lean*.19,turn*.31,bank*.24])
  key('UpperBody',t,[lean*.28+breath*1.06,(16+turn*.69 if resting else turn*.4),bank*.23])
  key('Head',t,[-lean*.72-1.4+eyes+(lead[0]-lean)*.25,-.83*turn+.22*(lead[1]-turn)+neck,-bank*.68+tilt])
  key('LongHair',t,[np.clip(2.8*(trail[0]-lean),-26,25),0,0])
  for sign,side,arm,bend,spread,h,kneeAngle,grasp in [(1,'Right',r,e,s,hip,knee,hold),(-1,'Left',l,f,b,thigh,shin,curl)]:
   key(side+'Arm',t,[arm,sign*(np.clip(.12*sign*turn,-4,7)-(4 if sign<0 and calm else 0)),sign*spread])
   key(side+'ForeArm',t,[bend,index if sign<0 else grip(t),-80 if resting and sign>0 else 0])
   wrist=0 if sign==1 else (6-13*curl)+.16*(lag[6]-l)+palm
   key(side+'Hand',t,[np.clip((lag[4 if sign==1 else 7]-bend)*.4+wrist,-14,14),90*grasp,0 if sign==1 else sign*(11-21*grasp)])
   if resting:
    key(side+'Leg',t,[h,-1 if sign>0 else 2,-sign*2.2])
   else:key(side+'Leg',t,[h,(-sign*(2+.04*h) if calm else sign*(3+.12*h)),sign*(3.6+abs(bank)*.18+max(0,h)*.018 if calm else 6+abs(bank)*.36+max(0,h)*.045)])
   key(side+'LowerLeg',t,[-kneeAngle,0,0])
   key(side+'Foot',t,[np.clip((.18*(kneeAngle-h)-25 if calm else .36*(kneeAngle-h)-16),-27,13),0,sign*1.5 if resting else -sign*4])
   w=.64*wing+.36*lag[15]+sign*(.32*bank+fan)+.12*(lag[1]-turn)
   key('fly' if sign==1 else 'fly2',t,[np.clip(.26*w-2,-6,7),sign*(-15+.095*w),sign*w])
  for i,bn in enumerate(['DragonTailDetail','DragonTailMid','DragonTailTip','DragonTailEnd']):
   lagged=ease_pose(t-2.25*(i+1));key(bn,t,[0,np.clip(-(lagged[1]-turn)*.36-lagged[2]*(1.1+i*.28)+(2.5*np.sin(4*np.pi*t/end-i*.67) if calm else 0),-19,19),0])
  # Present the cutting edge broadside at rest; roll into the plane of the arc.
  edgeRoll=70 if name in ('hover','stance','taunt','magic','carry','fly') else 48
  if name.startswith('slash'):edgeRoll=20+.29*abs(arc)
  if name.startswith('thrust'):edgeRoll=58+67*np.exp(-((t-(7 if name=='thrust' else 5))/2.8)**2)
  if name.startswith('cleave'):edgeRoll=76
  key('longspear',t,[pitch,arc,edgeRoll+bank*.7])
 for bone in bones.values():
  for attr,keys in bone.items():
   if all(v==keys['0.0'] for v in keys.values()):bone[attr]=keys['0.0']
 a[k]={'animation_length':end/20,'loop':bool(loop and name!='ult_flurry'),'bones':bones}
# Movement score. Local flight x is positive towards the spear, z towards
# the target. "fan" leads with one wing in a turn. Gaze stays on the mark.
H=P(1,-6,1.2,(5,62,29),(3,21,24),(2,9,18,34),(151,7),4,.19,0,fan=1,eyes=2)
G=P(-6,-14,2,(6,55,33),(22,41,26),(-3,17,25,44),(114,16),8,.28,-.26,fan=3,eyes=-1)
# Suspended on the right side, wrist unfurls once per long breath.
for name,p,n in [('hover',H,192),('stance',G,144)]:
 k=[]
 for t in range(0,n+1,4):
  a0=2*np.pi*t/n;breath=np.sin(2*a0);stroke=np.sin(3*a0)
  unfurl=(.5-.5*np.cos(a0))**3
  k.append((t,mod(p,lean=p[0]+1.2*np.sin(2*a0-.52),turn=p[1]+2.8*np.sin(a0),
   bank=p[2]+.85*np.sin(a0-.6),hip=p[9]+1.25*np.sin(2*a0-.94),knee=p[10]+2*np.sin(2*a0-1.56),
   r=p[3]+1.7*np.sin(2*a0-.7),e=p[4]+2.4*breath,s=p[5]+1.35*np.sin(a0-.46),l=p[6]+3*unfurl,f=p[7]+7*unfurl+1.3*breath,
   b=p[8]+3*unfurl,thigh=p[11]+2.6*np.sin(a0),shin=p[12]+4.2*np.sin(a0-.6),
   wing=p[15]+5*stroke+1.6*np.sin(6*a0-.35),y=p[17]-.22*np.sin(3*a0-.65),
   curl=p[16]-.12*unfurl+.025*breath,eyes=p[22]-.9*breath)))
 k[-1]=(n,k[0][1]);clip(name,k,True)
# Forward glide and heavy vertical climb have different wing beats.
flight=P(-21,-16,2,(-7,53,37),(-9,27,43),(-14,40,19,62),(102,19),4,.2,z=.9)
clip('fly',[(0,flight),(7,mod(flight,wing=21,lean=-16,shin=53,y=-.62,b=35)),
 (11,mod(flight,wing=11,knee=47)),(15,mod(flight,wing=-10,y=.63,b=48,lean=-24)),
 (22,mod(flight,wing=-4,shin=68,lean=-22,y=.31)),(30,flight)],True)
lift=P(-8,-27,2,(0,67,37),(49,24,20),(-10,43,32,59),(141,37),4,1,eyes=-7)
clip('carry',[(0,lift),(5,mod(lift,lean=-12,wing=23,knee=54,y=-.55)),
 (9,mod(lift,wing=-9,y=.62,l=54,thigh=41)),(13,mod(lift,wing=-3,lean=-6,y=.29)),(16,lift)],True)
veil=P(-18,-31,5,(15,56,26),(37,59,21),(12,48,57,81),(123,26),-8,.88,-1.84,z=-.85,eyes=-6)
clip('teleport_charge',[(0,G),(5,mod(H,wing=19,lean=5,l=28,f=59,y=.83,eyes=5)),
 (11,mod(veil,wing=5,y=-.73,curl=.24)),(16,veil),(20,mod(veil,wing=-5,lean=-15,eyes=2))])
appear=mod(G,wing=20,fan=6,l=9,b=48,r=11,s=40,y=.62,eyes=2)
clip('teleport_arrive',[(0,veil),(2,appear),(4,mod(appear,y=-.61,lean=-12,wing=5)),(7,mod(G,b=36,turn=-28,y=-.47))])
# Execution. Draw the left knee up under a vertical lift; open the guiding
# hand at the apex. Fold on the way down and flare the wings to brake.
gather=P(-12,-27,4,(10,58,31),(32,42,26),(-10,38,57,79),(132,27),17,.74,-1,z=-.63,eyes=-4)
crest=P(10,-23,2,(55,52,31),(45,23,47),(-9,25,60,81),(201,12),-4,.06,3.5,x=.68,z=-1.4,fan=6,eyes=-5)
hammer=P(-7,3,-3,(56,28,31),(9,16,52),(17,46,34,62),(140,4),10,.24,1.7,x=.18,z=.75,fan=-2,eyes=-4)
impact=P(-25,25,-6,(28,12,28),(-11,17,51),(44,54,-12,35),(57,-8),20,.34,-2.55,x=-.57,z=2.1,fan=-5,eyes=-3)
sink=mod(impact,r=19,e=11,pitch=61,lean=-26,y=-3,wing=13,turn=32,z=2.4)
rise=P(-15,9,-1,(9,29,29),(4,31,40),(23,54,12,39),(81,1),-5,.5,-1.15,z=.76)
after=mod(G,turn=-9,lean=-9,r=8,e=38,pitch=96,arc=4,wing=5,y=-.61,thigh=27,shin=52)
clip('cleave',[(0,G),(4,gather),(8,mod(crest,r=37,e=64,y=2.31,wing=-6)),(11,crest),
 (13,mod(crest,lean=6,turn=-18,wing=3,pitch=192)),(14.6,mod(hammer,lean=-3,pitch=155,y=2.1)),(15.8,mod(hammer,r=46,turn=12,lean=-16,pitch=104,y=-.23)),(17,impact),(19,sink),
 (22,mod(sink,wing=4,y=-2.52,eyes=4)),(28,rise),(34,after)])
# Aiming hand marks the line before the same-side hip and shoulder extend.
mark=P(-8,-31,3,(1,54,40),(70,16,27),(-10,35,49,71),(102,0),9,.05,.42,x=.48,z=-1.63,eyes=-2)
draw=mod(mark,turn=-36,lean=-13,wing=21,pitch=90,arc=-4,r=2,e=51,f=12,thigh=55,y=.04,z=-2.46)
line=P(-21,24,-3,(51,8,29),(-12,12,53),(30,50,-15,43),(82,-8),-9,.19,-.46,z=2.6,fan=-6)
pull=mod(line,turn=10,lean=-15,r=28,e=23,pitch=91,wing=15,y=.31,z=.87,hip=16,thigh=13)
ready=mod(G,turn=-26,r=0,e=51,l=33,wing=12,pitch=109,arc=9,y=.09)
# Tip-first stiletto. The shoulder does not wind through a wide arc.
coil=mod(draw,turn=-24,lean=-10,r=9,e=48,l=48,f=30,arc=-16,pitch=91,wing=19,z=-2.56,y=-1.18,thigh=58,shin=81,bank=5)
point=mod(line,lean=-16,turn=22,r=49,e=10,arc=-6,wing=-4,x=.21,z=1.82)
dart=mod(point,lean=-25,r=57,e=7,turn=25,arc=-7,pitch=86,wing=-10,thigh=-14,shin=40,hip=24,knee=64,z=3.68,y=-.93,fan=-6,b=55)
brake=mod(dart,r=43,e=16,lean=-19,turn=23,arc=-9,wing=14,y=-.42,hip=36,knee=62,fan=2,z=2.51)
catch=mod(pull,lean=-9,e=39,r=15,turn=3,wing=19,thigh=31,shin=67,x=-.74,y=.84,z=.4)
clip('thrust',[(0,ready),(3,mod(coil,s=45,pitch=99,arc=-9)),(5,mod(coil,r=15,e=32,lean=-18,turn=-8,arc=-14,z=-.76)),
 (7,dart),(8,mod(dart,z=4,turn=27,eyes=2)),(10,brake),(13,mod(catch,pitch=91,r=22,e=34,lean=-13,turn=8)),(16,mod(ready,turn=-18,pitch=101,e=47,wing=15,y=.48)),(19,ready)])
# The inside wing tucks as the body banks. The low pass ends across the body.
fanout=P(-4,-38,6,(5,32,54),(39,27,24),(-11,35,43,62),(111,67),9,.16,1.35,x=1.61,z=-.47,fan=10)
edge=P(-10,21,-5,(38,19,31),(3,20,55),(29,43,-7,36),(85,-9),4,.26,.06,x=-.54,z=1.7,fan=-9)
hook=P(-15,45,-7,(41,17,31),(-9,20,48),(43,58,-14,48),(72,-65),10,.44,-1.12,x=-1.91,z=1.33,fan=-11)
unwind=mod(edge,r=21,e=32,turn=12,pitch=98,arc=-20,lean=-7,hip=17,thigh=17,y=.5,x=-.7,z=.4,wing=15)
aside=mod(G,turn=-6,bank=-1,r=12,e=43,pitch=109,arc=0,l=12,b=34,thigh=31,shin=51,wing=9,fan=-3)
# Telegraph a broad pass. Keep the tip to the outside for five ticks
# as the pelvis winds back, then cut the arc from right to left.
load=mod(fanout,turn=-44,lean=-9,arc=76,pitch=97,y=-.52,wing=17,fan=7,x=1.84,z=-1.12)
launchSweep=mod(fanout,lean=-7,turn=-15,arc=48,r=22,e=23,x=.91,z=.62,pitch=97)
carrySweep=mod(hook,r=38,arc=-71,turn=48,y=-1.31,wing=13,fan=-8)
spin=mod(aside,lean=-7,turn=-5,bank=-4,r=11,e=47,s=38,b=44,l=5,f=25,hip=-8,knee=36,thigh=54,shin=83,pitch=118,arc=37,wing=0,fan=-4,y=1.32)
flare=mod(G,lean=0,bank=4,turn=-24,r=4,e=65,l=32,b=51,thigh=51,shin=69,pitch=143,arc=32,wing=16,y=1.01)
clip('slash',[(0,G),(5,mod(gather,b=29,turn=-28,wing=3)),(11,mod(fanout,arc=51,s=45,y=.91)),
 (16,fanout),(20,load),(22,launchSweep),(24,edge),(26,hook),(28,carrySweep),
 (30,mod(hook,turn=24,r=31,e=26,arc=-34,wing=16,eyes=3)),(33,spin),(36,flare),(39,mod(aside,turn=-15,wing=12,b=42,arc=9,pitch=121)),(41,aside)])
# Fast branches cut the wind-up and take different paths through the guard.
clip('cleave_fast',[(0,aside),(2,mod(crest,r=38,e=44,pitch=159,y=1.21,wing=8,lean=6)),(3,hammer),(5,impact),(7,sink),(11,mod(sink,turn=24,wing=5,eyes=4)),(16,rise),(22,after)])
clip('slash_fast',[(0,after),(4,mod(fanout,arc=43,s=45,y=.48)),(9,fanout),(11,load),
 (13,launchSweep),(15,edge),(17,hook),(19,carrySweep),(21,mod(hook,turn=21,r=29,e=29,arc=-29,wing=16)),(24,spin),(27,flare),(32,aside)])
clip('thrust_fast',[(0,aside),(2,mod(coil,r=17,e=47)),(3,mod(coil,r=19,e=33,turn=-4)),(5,dart),(7,brake),(12,catch),(17,ready)])
# Aerial heel, left knee hides the foot before extension, tuck back under the hip.
fold=P(-5,-16,5,(0,63,36),(24,47,35),(-12,40,79,99),(139,31),17,.57,.72,x=.67,z=-.8,fan=4)
heel=P(6,-18,-3,(-3,52,44),(-10,14,51),(-15,32,96,4),(130,42),3,.09,1.72,x=-.34,z=1.91,fan=-2,eyes=-4)
clip('kick',[(0,G),(4,mod(fold,lean=-13,thigh=58,y=-1.14,fan=8)),(8,fold),(10,mod(fold,lean=3,shin=81,y=1.5,z=.27)),
 (12,heel),(13,mod(heel,turn=-19,z=2.15)),(16,mod(fold,thigh=70,shin=66,wing=4,y=1,z=.98)),
 (20,mod(fold,lean=-12,thigh=49,shin=78,y=-.43,wing=14)),(24,mod(G,thigh=50,shin=75,l=13,wing=9))])
# Empty-hand attacks. Open fingers first, then close only after reaching the target.
beckon=P(4,-13,2,(1,72,30),(29,68,24),(-3,19,38,76),(150,32),11,.82,.51,z=-.59,eyes=3)
snare=P(-16,-30,3,(-5,51,39),(79,6,24),(-10,37,51,51),(112,42),-8,.03,-.58,x=.5,z=2.23,fan=6)
clasp=mod(snare,l=66,f=22,curl=1,turn=-34,lean=-18,y=-1.03,wing=4,z=2.43)
miss=mod(G,l=35,f=54,curl=.76,turn=-26,lean=-9,wing=13,z=.42)
clip('grab',[(0,G),(6,beckon),(9,mod(beckon,l=39,f=55,curl=.04,b=35,wing=19,z=-1.5)),(12,snare),(14,clasp),(17,mod(clasp,l=49,f=39,wing=16,z=1.22)),(20,miss)])
clip('grab_fast',[(0,ready),(2,mod(beckon,l=46,f=37,curl=.12)),(5,snare),(7,clasp),(10,mod(clasp,l=51,f=37,wing=11,z=1.17)),(13,miss)])
clip('grab_throw',[(0,lift),(2,mod(lift,lean=1,l=73,f=27,y=1.21,wing=4,fan=-3)),(5,mod(snare,l=26,lean=-23,f=6,wing=20,y=-1.7)),(8,mod(snare,l=0,lean=-19,f=11,wing=10,y=-1)),(16,miss)])
# The off hand inscribes an arc. Each projectile leaves at a separate wrist accent.
seal=P(-7,-27,1,(-6,67,33),(72,11,22),(-6,24,40,64),(145,34),6,.08,.22,eyes=-1)
beats=[(0,G),(6,beckon),(10,mod(beckon,b=41,l=53,f=40,curl=.14,wing=17)),(14,mod(seal,l=58,f=33,b=37))]
for i in range(5):
 beats.extend([(16+i*4,mod(seal,turn=-17-i*4,l=78-i,b=37-i*5,wing=12-4*i,y=.51-.15*i,z=.87,curl=.04)),
               (18+i*4,mod(seal,l=67-i,b=35-i*5,f=23,turn=-19-i*4,wing=14-4*i,y=.61-.15*i,curl=.38,z=.29))])
clip('magic',beats+[(38,mod(seal,l=52,f=24,b=33,wing=10,curl=.16)),(42,mod(beckon,lean=-3,l=37,curl=.85)),(48,miss)])
release=P(-15,21,-4,(57,8,26),(-6,17,46),(37,47,-11,29),(87,-6),-6,.3,-.48,z=1.6)
empty=mod(aside,hold=0,r=22,e=24,l=19,wing=11,pitch=109)
clip('spear_throw',[(0,G),(2.5,mod(G,s=42,pitch=133,arc=9,turn=-22,l=47,y=.18,z=-.91)),(5,mod(mark,arc=-8,z=-1.93)),(10,mod(crest,r=31,e=56,l=64,b=27,pitch=153,y=2.06,fan=2)),(12,mod(hammer,lean=3,turn=-13,r=36,pitch=122,wing=18)),
 (14,release),(15,mod(release,hold=.87,z=1.94)),(16,mod(release,hold=0)),(20,mod(release,hold=0,turn=36,lean=-21,r=33,y=-.92)),(26,empty)])
clip('spear_catch',[(0,mod(empty,hold=.86)),(2,mod(empty,hold=1,e=35)),(6,mod(G,turn=-31,lean=3,wing=16,e=71,pitch=142,y=.81)),(12,ready)])
clip('flourish',[(0,aside),(5,mod(unwind,turn=6,r=22)),(11,mod(crest,lean=3,turn=-11,pitch=166,r=43,y=1.17)),(17,mod(H,r=10,s=44,arc=61,pitch=143,wing=14)),(23,mod(mark,l=11,b=40,pitch=123,y=.2)),(28,ready)])
# One dismissive invitation, timed to the voiced question. The chin leads,
# the left palm opens, index curls, then the wrist drops before the elbow.
look=mod(ready,turn=-19,lean=-4,bank=1,l=21,f=51,r=3,e=56,wing=9,eyes=4,y=-.17)
proud=mod(beckon,lean=3,turn=-9,bank=-4,l=33,f=44,b=32,curl=.42,wing=6,eyes=5,
          r=-2,e=63,s=30,arc=26,pitch=139,thigh=41,shin=69,x=-.32,y=.35,z=-.41)
invite=mod(proud,turn=-6,l=51,f=43,b=24,curl=.46,lean=1,wing=3,eyes=1,y=.56,z=.21)
crook=mod(invite,lean=-4,turn=-13,l=44,f=67,b=23,curl=.69,bank=-2,eyes=-2,
          r=-3,e=66,arc=30,pitch=144,y=.21,z=.65,thigh=37,shin=63,fan=-2)
dismiss=mod(crook,lean=2,turn=-18,l=32,f=56,b=36,curl=.22,bank=3,eyes=4,wing=13,y=.55,z=-.24)
clip('taunt',[(0,G),(4,mod(look,pitch=128,arc=15)),(9,proud),(13,invite),
 (15,mod(invite,f=46,l=52,eyes=0,bank=-5)),(18,crook),
 (21,mod(crook,lean=-2,f=64,wing=9,eyes=1,z=.46)),(25,dismiss),
 (29,mod(G,lean=-2,l=15,f=31,b=32,curl=.21,turn=-24,wing=12,pitch=126,eyes=2)),(32,G)])
spent=P(-19,-10,2,(2,33,29),(-7,19,26),(-4,20,26,59),(88,6),-8,.16,-1.82,eyes=-7)
clip('pant',[(0,after),(6,spent),(13,mod(spent,lean=-11,wing=4,y=-1,eyes=-3)),(18,mod(spent,y=-1.63)),(26,mod(spent,lean=-9,wing=6,y=-.82,eyes=3)),(31,mod(spent,lean=-14,y=-1.4)),(40,after)])
# Unbroken 100-tick solo. Left-right crossing, low thrust, descending
# diagonal, rising countercut, aerial finisher. Hits stay on 3/10/16.
launch=mod(fanout,turn=-29,arc=43,s=48,wing=15,y=1)
entry=[(0,G),(4,veil),(7,mod(gather,y=.18))]
rush=[(0,launch),(3,edge),(5,hook),(8,unwind),(10,mod(edge,turn=-4,arc=-15,y=.63)),(13,mark),(16,point),(19,pull),
 (21,mod(draw,z=-1.14)),(23,mod(line,y=-1.28)),(26,mod(rise,turn=15)),(28,mod(launch,y=-.4)),(30,mod(edge,y=-.8)),(32,hook),(34,unwind),(36,mod(line,lean=-12,y=1.27)),(39,mod(crest,y=2.35,lean=6,wing=11)),
 (41,hammer),(43,impact),(45,sink),(48,rise),(50,mod(line,turn=15)),(53,launch),(56,edge),(58,hook),
 (61,mod(hook,arc=-47,wing=18)),(63,mod(edge,arc=-13,turn=7)),(66,launch),(68,mod(draw,turn=-23,r=13,e=51)),(70,point),(73,pull),(76,mod(edge,lean=-7,y=1.06)),(78,hook),
 (81,unwind),(83,mod(line,y=.83)),(86,mod(crest,y=2.74,lean=6,wing=11)),(88,hammer),(90,impact),(92,rise),(94,mod(mark,r=13,e=48,arc=-7)),(96,point),(98,pull),(100,gather)]
finish=[(2,crest),(4,hammer),(6,impact),(8,sink),(11,mod(sink,wing=0,y=-2.16)),(16,mod(rise,wing=6,eyes=-4))]
clip('full',entry+[(10+t,p) for t,p in rush]+[(110+t,p) for t,p in finish])
full=a.pop('boss_full')['bones']
for label,start,end in [('ult_start',0,10),('ult_flurry',10,110),('ult_finish',110,126)]:
 bones={}
 for key,record in full.items():
  kind,vals=next(iter(record.items()))
  if isinstance(vals,dict):vals={str(round((t-start)/20,4)):vals[str(round(t/20,4))] for t in range(start,end+1)}
  bones[key]={kind:vals}
 a['boss_'+label]={'animation_length':(end-start)/20,'loop':False,'bones':bones}

# The old introduction is disabled in the elite encounter. Keep only the live actions and facial tracks.
for k in list(a):
 if k.startswith('boss_intro_'):del a[k]
dest.write_text(json.dumps(file,separators=(',',':')),encoding='utf8')
print(dest,len(a))
# Runtime uses dense arrays for unambiguous sub-tick sampling and interrupted transitions.
import struct
body={k[5:]:v for k,v in a.items() if 'AllBody' in v['bones'] and not k.startswith('boss_voice')}
assert len(body)==25
channels=['Root','Facing']+sorted(set(body['hover']['bones'])-{'Root'})
with dest.with_suffix('.bin').open('wb') as stream:
 def word(s):
  b=s.encode();stream.write(struct.pack('>H',len(b))+b)
 stream.write(struct.pack('>IHH',0x534D3031,len(channels),len(body)))
 for b in channels:word(b)
 for name,record in body.items():
  word(name);n=round(record['animation_length']*20)
  stream.write(struct.pack('>H',n))
  for t in range(n+1):
   for b in channels:
    v=[0,-turn_curve(name,t),0] if b=='Facing' else next(iter(record['bones'][b].values()))
    if isinstance(v,dict):v=v[str(round(t/20,4))]
    if b!='Root':
     v=[-v[0],-v[1],v[2]+(18 if b=='RightArm' else -18 if b=='LeftArm' else 0)]
    stream.write(struct.pack('>fff',*v))

# The vanilla/Gecko controller still times facial channels, audio and spear visibility.
# Only the motion player owns body channels. Do not decode the same skeleton twice.
import copy
clocks=copy.deepcopy(file)
for name in body:
 rec=clocks['animations']['boss_'+name]
 rec['bones']={'Root':{'position':[0,0,0]}}
 if name=='ult_flurry':rec['animation_length']=1.
dest.with_name('coralie_clocks.animation.json').write_text(json.dumps(clocks,separators=(',',':')),encoding='utf8')
