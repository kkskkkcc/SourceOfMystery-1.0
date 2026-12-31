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
# ACCAD G4 spin and G1 side kick, resampled by retarget_soul_kick.py.
kick_capture=json.loads(Path(__file__).with_name('side_kick.json').read_text('utf8'))
def turn_curve(name,t):
 if name in ('slash','slash_fast'):
  t=t-(24 if name=='slash' else 15)
  keys=[(-15,0),(-10,-9),(-5,-24),(-3,-23),(-1,-8),(0,-2),(2,16),(3,40),(5,97),(8,191),(11,276),(14,339),(16,357),(17,360)]
 elif name=='kick':
  return float(kick_turn(kick_phase(t)))
 elif name in ('thrust','thrust_fast'):
  t=t-(7 if name=='thrust' else 5)
  keys=[(-5,0),(-3,-4),(0,0),(2,1.5),(4,2),(7,1),(10,0)]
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
  # Bake integer ticks once. The renderer interpolates between samples.
  if kind=='rotation':
   rest=18 if b=='RightArm' else -18 if b=='LeftArm' else 0
   r=[-r[0],-r[1],r[2]-rest]
  bones.setdefault(b,{}).setdefault(kind,{})[str(round(t/20,4))]=[round(float(x),3) for x in r]
 # Reserve the last few ticks for deceleration through the guard.  A cut
 # recovers from its outside edge, a thrust retracts along the attack line.
 # The arms settle after the pelvis, the spear after the wrist.
 recover={
  'cleave':27,'cleave_fast':15,'thrust':13,'thrust_fast':11,
  'slash':35,'slash_fast':26,'kick':20,'grab':17,'grab_fast':10,
  'grab_throw':11,'magic':39,'taunt':24,'pant':31,'flourish':20,
  'spear_catch':6,
 }.get(name)
 def ramp(t,a,b):
  x=max(0.,min(1.,(t-a)/(b-a)))
  return x*x*(3-2*x)
 # Filter sparse joins offline. The loaded animation stays the same size. Preserve
 # impact poses and endpoints while giving the pelvis, hands and trailing bones
 # different acceleration profiles. Smooth the entire ultimate before splitting.
 contacts={'cleave':[17],'thrust':[7],'slash':[24],'kick':[12],'grab':[12],
           'cleave_fast':[5],'thrust_fast':[5],'slash_fast':[15],'grab_fast':[5],
           'grab_throw':[5],'spear_throw':[15],'spear_catch':[2],
           'magic':[16,20,24,28,32],'full':[10+20*i+h for i in range(5) for h in (3,10,16)]+[116]}
 follow=np.array([0,0,.2,.8,1.1,.7,.45,.85,.75,0,.7,0,.7,1.25,1.35,1.5,1,.1,0,0,0,1.3,.2])
 def ease_pose(t):
  if loop:return at(t)
  phase=1.0
  for hit in contacts.get(name,[]):phase=min(phase,abs(hit-t)/1.45)
  blend=phase*phase*(3-2*phase)
  if name=='kick' and 12<=t<=16:return at(t)
  wide=.50 if name.endswith('_fast') or name=='full' else .66
  window=at(t+wide*np.arange(-3,4))
  q=np.average(window,axis=0,weights=[1,6,15,20,15,6,1])
  p=at(t)+(q-at(t))*blend
  if recover is not None:
   # Delay the pole and wing tips. At clip end some velocity remains for
   # the runtime player to carry into either a new combo or a moving idle.
   u=np.clip((t-recover-follow)/(end-recover+2.0),0,1)
   p=p+(guard-p)*u*u*(3-2*u)
  return p
 if name=='taunt':
  gesture=PchipInterpolator([0,4,9,14,16,18,21,25,29,32],
   [[0,0,0,0],[2,3,0,0],[4,6,4,2],[5,3,8,-40],[4,2,4,-29],[2,-3,-7,18],[0,-4,-4,9],[-3,-2,7,0],[-1,0,1,0],[0,0,0,0]])
 # The right forearm spare channel stores axial travel in model units.
 # Centre the staff in guard. Open the rear of the grip on the wind-up
 # for clearance behind the elbow, then let the recovery close it again.
 # Reach full extension on contact. The guide fingers slacken on
 # the moving shaft, then lock before the blade takes the load.
 slide={'thrust':(3,7,10,18),'thrust_fast':(1,5,8,16),
         'cleave':(1,11,23,34),'cleave_fast':(0,5,9,21),
         'slash':(2,13,29,40),'slash_fast':(0,6,20,31),
         'full':(1,9,123,131),'spear_throw':(1,11,27,29),
         'kick':(0,5,18,24),
         'grab':(1,10,14,20),'grab_fast':(0,5,7,13),
         'flourish':(1,10,19,29)}.get(name)
 def grip(t):
  if name in ('carry','recall'):return 0.
  if name=='grab_throw':return 13*ramp(t,7,16)
  if name=='spear_catch':return 13*ramp(t,3,12)
  if slide is None:return 13.
  a,b,c,d=slide
  return 13*(1-ramp(t,a,b)+ramp(t,c,d))
 for t in range(end+1):
  p=ease_pose(t);lean,turn,bank,r,e,s,l,f,b,hip,knee,thigh,shin,pitch,arc,wing,curl,y,hold,x,z,fan,eyes=p
  lead=ease_pose(t+.85);lag=ease_pose(t-1.25);trail=ease_pose(t-2.6)
  if not loop:
   # Shoulder follows the chest, elbow opens later. The pole lags the
   # shoulder on reversal, with the contact poses pinned to combat ticks.
   free=min(1.,min((abs(t-hit)/2.2 for hit in contacts.get(name,[])),default=1.))
   delay=free*free*(3-2*free)
   r+=.21*delay*(lag[3]-r)
   e+=.34*delay*(lag[4]-e)
   pitch+=.29*delay*(lag[13]-pitch)
   arc+=.21*delay*(lag[14]-arc)
   # Retract the elbow outboard while the butt clears the right thigh.
   if name=='kick':s+=9*(1-ramp(t,1,5))
   if name=='thrust_fast':s+=2*ramp(t,7,10)*(1-ramp(t,13,17))
   hold*=1-min(.085,abs(grip(t+.5)-grip(t-.5))*.025)*delay
  neck,tilt,palm,index=gesture(t) if name=='taunt' else (0,0,0,0)
  # Fingers, wings and feet absorb the follow-through after a strike.
  if not loop:
   hipLead=ease_pose(t+.52)
   hip+=.27*(hipLead[9]-hip);thigh+=.27*(hipLead[11]-thigh)
   late=ease_pose(t-.72)
   knee+=.44*(late[10]-knee);shin+=.44*(late[12]-shin)
   if name=='kick':
    # Drive the heel from the chamber, keeping a soft knee at impact.
    # Do not use the loose trailing-leg delay for the striking leg.
    thigh,shin=p[11:13]
    # Drive the chamber from the motion capture. Keep the authored entry
    # and exit for blending to the airborne guard with a two-metre spear.
    capture=ramp(t,4,8)*(1-ramp(t,20,24))
    shin+=capture*(kick_capture['knee'][t]-shin)
    thigh+=capture*.32*(.54*shin+2.3-thigh)
    leadAngle=kick_capture['lead'][t]
    turn+=capture*(leadAngle-turn)*.65
    bank+=capture*(max(-33,-.70*kick_capture['lean'][t])-bank)
    lean-=capture*11
    # Roll the pelvis with the extended leg. Waist, rib cage and ankle
    # finish on the same line as the right foot takes the weight.
    bank+=(-76-bank)*kick_roll(t)
    z=kick_travel(t)
    y+=(kick_height(t)-2.6-y)*ramp(t,5,8)*(1-ramp(t,20,24))
   wing+=.36*(lag[15]-wing)
   b+=.23*(lag[8]-b)
   if name not in ('grab','grab_fast','spear_throw','spear_catch'):
    f+=.29*(late[7]-f);curl+=.42*(late[16]-curl)
  # Airborne counterbalance. Hip rotation leads, the lower leg lags
  # the knee, then the ankle absorbs the last few degrees on recoil.
  # Positive pulse widths are in ticks relative to each contact.
  fanLeg=toeR=toeL=0.
  if not loop:
   def pulse(dt,centre,width):
    return np.exp(-((dt-centre)/width)**2)
   def beat(dt):
    return (pulse(dt,-2.4,2.2),pulse(dt,.45,1.95),pulse(dt,3.2,2.6),pulse(dt,6.1,3.0))
   hits=contacts.get(name,[])
   if hits:
    dt=t-hits[0]
    loadIn,drive,catch,settle=beat(dt)
    weight=ramp(t,0,2.1)*(1-ramp(t,end-4,end))
    loadIn*=weight;drive*=weight;catch*=weight;settle*=weight
    if name.startswith('slash'):
     # Sweep the free arm back as the outside knee opens, then tuck
     # during the spin. Unfurl the trailing calf last to brake rotation.
     spin=pulse(dt,8.8,3.45)
     openOut=pulse(dt,13.1,2.6)
     hip+=8*loadIn-6*drive+10*spin
     knee+=12*loadIn-11*drive+13*catch+16*spin-9*openOut
     thigh+=8*loadIn-8*catch+10*spin
     shin+=10*loadIn+13*drive-10*catch+14*spin-13*openOut
     l+=7*loadIn-12*drive-6*catch+13*spin
     f+=9*loadIn-7*drive+18*catch+11*spin
     b+=10*catch-9*spin+6*openOut
     fanLeg=3*drive+4*catch-3*spin+3*openOut
     bank+=2*loadIn-2*catch+3*openOut
     toeR=-11*drive+9*catch-8*spin;toeL=8*drive-13*catch+7*openOut
    elif name.startswith('thrust') or name=='spear_throw':
     # Reach in opposition. The trailing heel streams back on extension;
     # the bent lead knee comes up to arrest the thrust.
     hip+=6*loadIn+9*catch-4*settle
     knee+=13*loadIn-9*drive+11*catch
     thigh+=9*loadIn-7*drive+6*settle
     shin+=10*loadIn-17*drive+6*catch+8*settle
     toeL=-17*drive-7*catch+7*settle;toeR=8*drive-10*catch
     l+=8*loadIn-8*drive-9*catch+7*settle
     b+=5*drive+6*catch
     f+=8*loadIn+15*catch
     fanLeg=2*loadIn+2.8*drive
    elif name.startswith('cleave') or name=='full':
     if name=='full':
      # Superpose the rebound of all strikes, including the seams
      # between the three pieces of the ultimate.
      drive=sum(pulse(t-hit,.5,1.45) for hit in hits)*weight
      catch=sum(pulse(t-hit,3,1.8) for hit in hits)*weight
      loadIn=sum(pulse(t-hit,-1.8,1.7) for hit in hits)*weight
     hip+=10*catch-6*loadIn;thigh+=6*loadIn+8*catch
     knee+=10*loadIn-8*drive+16*catch
     shin+=9*loadIn-9*drive+18*catch
     toeR=11*drive-10*catch;toeL=-12*drive+6*catch
     fanLeg=3*catch+1.6*drive
     l+=9*loadIn-6*drive+6*settle;f+=16*catch-5*drive
     b+=7*drive-5*catch
     y+=.34*loadIn-.45*catch+.18*settle
     wing+=4*loadIn-6*catch+3*settle
    elif name=='kick':
     # Spot over the leading shoulder, with the rear foot trailing the turn.
     neck=28*ramp(t,2,5)*(1-ramp(t,7,10))
     toeR=-11*drive+4*settle
     fanLeg=-2.3*loadIn+1.6*catch
    elif name.startswith('grab') or name=='magic':
     # The reaching hand keeps its original contact, the free side
     # resists the pull. Each spell gets a smaller recoil.
     if name=='magic':
      drive=sum(pulse(t-hit,.3,1.25) for hit in hits)
      catch=sum(pulse(t-hit,2,1.33) for hit in hits)
     knee+=8*loadIn-5*drive+8*catch;shin+=9*drive+6*settle
     thigh+=6*drive-4*catch;hip-=4*drive
     toeR=-10*drive+5*catch;toeL=7*drive
     e+=5*drive-4*catch;s+=4*drive
     if name=='magic':s+=12*ramp(t,7,13)*(1-ramp(t,31,37))
   # The armature must not lock at full extension, especially on a
   # rapid reversal. Tendons brake before the solver's hard stops.
   hip=np.clip(hip,-16.5,95);thigh=np.clip(thigh,-16.5,96)
   knee=np.clip(knee,3,105);shin=np.clip(shin,1.5 if name=='kick' else 3,106)
   l=np.clip(l,-35,99);f=np.clip(f,5,98);b=np.clip(b,15,59)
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
   pitch,arc=45,69
  key('Root',t,[-x,y+2.6,-z],'position')
  if name in ('slash','slash_fast','thrust','thrust_fast','kick'):key('Root',t,[0,turn_curve(name,t),0])
  # Uncouple the ribcage from the pelvis while the left hip turns over.
  # The knee folds in the sagittal plane of the abducted thigh. The
  # shoulder and eyes lead, but the hips do not turn into a front kick.
  opened=ramp(t,5,10)*(1-ramp(t,18,24)) if name=='kick' else 0.
  roll=kick_roll(t) if name=='kick' else 0.
  def blend(v,target):return v+(target-v)*opened
  # Start the turn at the hips. Wind the upper body against it, then let
  # the shoulder pass the hips as the legs brake. Preserve net aim at impact.
  driveTurn=0.
  if not loop and hits and name!='kick':
   driveTurn=np.clip((ease_pose(t+1.15)[1]-turn)*.36,-8,8)*weight
  key('AllBody',t,[blend(lean*.53,0),blend(-16 if resting else np.clip(lead[1]*.29+driveTurn,-17,17),0),bank*.53+bank*.47*opened])
  key('UpBody',t,[lean*.19*(1-roll)-roll*4,blend(turn*.31-driveTurn*.8,15)-roll*13,blend(bank*.24,0)-roll*4])
  key('UpperBody',t,[(lean*.28+breath*1.06)*(1-roll)-roll*3,blend(16+turn*.69 if resting else turn*.4,22)-roll*19,blend(bank*.23,-1)-roll*1])
  key('Head',t,[blend(-lean*.72-1.4+eyes+(lead[0]-lean)*.25,-20)-roll*12,blend(-.83*turn+.22*(lead[1]-turn)+neck,43)-roll*47,blend(-bank*.68+tilt,-10)+roll*8])
  key('LongHair',t,[np.clip(2.8*(trail[0]-lean),-26,25),0,0])
  for sign,side,arm,bend,spread,h,kneeAngle,grasp in [(1,'Right',r,e,s,hip,knee,hold),(-1,'Left',l,f,b,thigh,shin,curl)]:
   key(side+'Arm',t,[arm,sign*(np.clip(.12*sign*turn,-4,7)-(4 if sign<0 and calm else 0)),sign*spread])
   key(side+'ForeArm',t,[bend,index if sign<0 else grip(t),(-80 if name in ('hover','stance') else 0) if sign>0 else int(resting)])
   wrist=0 if sign==1 else (6-13*curl)+.16*(lag[6]-l)+palm
   key(side+'Hand',t,[np.clip((lag[4 if sign==1 else 7]-bend)*.4+wrist,-14,14),90*grasp,0 if sign==1 else sign*(11-21*grasp)])
   if resting:
    key(side+'Leg',t,[h,-1 if sign>0 else 2,-sign*2.2])
   elif name=='kick':
    # Bring the heel under the folded knee. Line the shin up with the
    # thigh by pushing out from the hip, not by flicking the toe upward.
    if sign<0:
     h+=roll*.94
     spread=kick_spread(t)
     # Roll the hip over as the thigh lifts. Keep the heel level at full reach.
     spread+=capture*.35*(np.clip(.58*kick_capture['lift'][t],18,57)-spread)
     spread+=(14.7-spread)*roll
     key(side+'Leg',t,[h,-6-5*opened,-spread])
    else:
     key(side+'Leg',t,[h,5+6*opened,7+12*opened+12*roll])
   else:key(side+'Leg',t,[h,(-sign*(2+.04*h) if calm else sign*(3+.12*h)),sign*(3.6+abs(bank)*.18+max(0,h)*.018 if calm else 6+abs(bank)*.36+max(0,h)*.045+fanLeg)])
   plant=ramp(t,7,10)*(1-ramp(t,18,22)) if name=='kick' and sign>0 else 0
   key(side+'LowerLeg',t,[-kneeAngle,0,plant])
   ankle=.18*(kneeAngle-h)-25 if calm else .36*(kneeAngle-h)-16+(toeR if sign==1 else toeL)
   if name=='kick' and sign<0:
    # Lead with the heel and keep the toe below the outside edge.
    ankle=kick_ankle(t)
   elif not loop and hits:
    # A trailing foot yields at the ankle before the calf finishes braking.
    calf=10 if sign>0 else 12
    ankle+=np.clip(.32*(late[calf]-p[calf]),-6,6)*weight
   key(side+'Foot',t,[np.clip(ankle,-27,13),0,sign*1.5 if resting else -sign*4])
   w=.64*wing+.36*lag[15]+sign*(.32*bank+fan)+.12*(lag[1]-turn)
   key('fly' if sign==1 else 'fly2',t,[np.clip(.26*w-2,-6,7),sign*(-15+.095*w),sign*w])
  for i,bn in enumerate(['DragonTailDetail','DragonTailMid','DragonTailTip','DragonTailEnd']):
   lagged=ease_pose(t-2.25*(i+1));key(bn,t,[0,np.clip(-(lagged[1]-turn)*(.36 if calm else .14)-lagged[2]*(1.1+i*.28)+(2.5*np.sin(4*np.pi*t/end-i*.67) if calm else 0),-19,19),0])
  # Present the cutting edge broadside at rest; roll into the plane of the arc.
  edgeRoll=70 if name in ('hover','stance','taunt','magic','carry','fly') else 48
  if name.startswith('slash'):edgeRoll=20+.29*abs(arc)
  if name.startswith('thrust'):edgeRoll=58+67*np.exp(-((t-(7 if name=='thrust' else 5))/2.8)**2)
  if name.startswith('cleave'):edgeRoll=76
  if recover is not None:edgeRoll+=(70-edgeRoll)*ramp(t,recover,end+1)
  key('longspear',t,[pitch,arc,edgeRoll+bank*.7])
 for bone in bones.values():
  for attr,keys in bone.items():
   if all(v==keys['0.0'] for v in keys.values()):bone[attr]=keys['0.0']
 a[k]={'animation_length':end/20,'loop':bool(loop and name!='ult_flurry'),'bones':bones}
# Movement score. Local flight x is positive towards the spear, z towards
# the target. "fan" leads with one wing in a turn. Gaze stays on the mark.
H=P(1,-6,1.2,(5,62,29),(3,21,24),(2,9,18,34),(151,7),4,.19,0,fan=1,eyes=2)
G=P(-6,-14,2,(6,55,33),(22,41,26),(-3,17,25,44),(114,16),8,.28,-.26,fan=3,eyes=-1)
guard=mod(H,arc=23)
# Suspended on the right side, wrist unfurls once per long breath.
for name,p,n in [('hover',H,192),('stance',guard,192)]:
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
# The grip falls first, letting the head overtake it at the bottom.
# Knees and wings brake the descent. The blade rolls out to the weapon
# side while the torso is still low, before the grip returns to centre.
drop=mod(hammer,lean=-11,turn=7,r=51,e=23,pitch=124,arc=1,y=.53,z=1.17)
check=mod(sink,lean=-24,turn=29,r=20,e=15,hip=40,knee=57,thigh=6,shin=55,
          pitch=64,arc=-6,wing=18,y=-2.53,z=2.34)
peel=mod(rise,lean=-20,turn=16,r=11,e=27,pitch=72,arc=9,wing=5,hip=37,knee=62,y=-1.8,z=1.42)
returning=mod(after,lean=-6,turn=-17,r=7,e=50,pitch=116,arc=19,wing=-1,y=.58,z=-.61)
clip('cleave',[(0,G),(4,mod(gather,y=-1.42,wing=21)),(8,mod(crest,r=37,e=64,y=2.31,wing=-6)),
 (11,crest),(12.8,mod(crest,lean=4,turn=-16,pitch=194,y=3.32,wing=4,fan=4)),
 (14,mod(hammer,lean=1,r=59,e=41,pitch=171,turn=-7,y=2.41)),
 (15,drop),(16,mod(drop,lean=-20,turn=18,r=39,e=16,pitch=85,arc=-5,y=-1.35,z=1.87)),
 (17,impact),(18.5,check),(21,peel),(24,mod(rise,arc=7,pitch=87,e=34,s=35,wing=-6,y=-.43)),
 (28,returning),(31,mod(guard,turn=-12,wing=6,e=64,arc=27,pitch=154,y=.15)),(34,guard)])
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
# Chamber the shaft before opening the elbow. Retrieve it along the
# same narrow corridor before lifting the point back above the shoulder.
chamberLine=mod(coil,pitch=85,arc=-16,turn=-21,r=9,e=48,l=46,f=31,y=-.91,z=-3.35)
feed=mod(chamberLine,r=22,e=33,turn=-3,lean=-16,arc=-12,pitch=84,wing=5,z=-1.71)
punch=mod(dart,turn=12,r=42,e=16,lean=-22,pitch=85,arc=-9,z=1.45,hip=15,knee=51,thigh=8)
extension=mod(dart,turn=26,r=58,e=6,pitch=86,arc=-6,z=4.06,eyes=2,wing=-3)
drawBack=mod(brake,arc=-6,turn=15,r=34,e=22,pitch=86,lean=-16,z=1.48,wing=17)
elbowBack=mod(catch,pitch=88,arc=-9,r=15,e=39,lean=-10,turn=-5,z=-1.28,y=.18)
clip('thrust',[(0,guard),(2,mod(coil,r=6,e=60,l=35,pitch=112,arc=2,z=-1.76)),
 (4,chamberLine),(5,feed),(6,punch),(7,dart),(8,extension),(9.5,mod(brake,arc=-6,pitch=85)),
 (11,drawBack),(13,elbowBack),(16,mod(ready,turn=-19,pitch=112,e=49,wing=8,y=.49)),(19,mod(ready,pitch=119,arc=11,s=37))])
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
# Enter the turn already loaded. Keep the full lever through the far edge,
# then draw the elbow and knee in to complete the turn at a smaller radius.
windSweep=mod(load,turn=-46,arc=79,pitch=92,hip=-7,knee=41,thigh=52,shin=79,y=-1.06)
passEdge=mod(hook,arc=-73,turn=47,r=42,e=17,pitch=78,y=-.74,z=1.6)
fold=mod(hook,turn=22,r=27,e=34,arc=-25,wing=14,eyes=3,hip=21,thigh=11,shin=62,y=-.31)
# Both variants have the same seven-tick active window and deceleration.
sweepExit=[(-4,windSweep),(-2,mod(launchSweep,pitch=91)),(0,edge),(2,passEdge),
 (3,mod(carrySweep,pitch=76,arc=-79)),(4.5,mod(carrySweep,turn=41,e=23,arc=-60)),
 (6,fold),(8.5,spin),(11,mod(flare,pitch=134,wing=9)),(14,mod(aside,turn=-15,wing=14,b=38,arc=26,pitch=148)),(17,guard)]
def sweep(t):return [(t+dt,p) for dt,p in sweepExit]
clip('slash',[(0,G),(4,mod(gather,b=31,turn=-22,wing=5)),(9,mod(fanout,arc=44,s=42,y=.83)),
 (14,mod(fanout,arc=64,y=1.45)),(17,mod(fanout,arc=73,pitch=99,wing=12,y=.38))]+sweep(24))
# Fast branches shorten the load but retain a complete braking phase.
clip('cleave_fast',[(0,guard),(1.6,mod(crest,r=36,e=54,pitch=166,y=1.53,lean=6)),
 (2.5,mod(hammer,r=52,e=40,pitch=147,lean=-3)),(3.65,mod(drop,pitch=101,r=43,turn=15,lean=-16)),
 (5,impact),(6.5,check),(9,peel),(12,rise),(16,returning),(19,mod(guard,pitch=153,wing=6)),(22,guard)])
clip('slash_fast',[(0,guard),(4,mod(fanout,arc=46,s=46,y=.86)),(8,mod(fanout,pitch=102,arc=71))]+sweep(15))
clip('thrust_fast',[(0,guard),(1.8,mod(chamberLine,e=56,pitch=103,arc=-8,z=-2.15)),
 (3,feed),(4,punch),(5,dart),(6,extension),(8,drawBack),(11,mod(elbowBack,arc=-7)),(14,ready),(17,mod(ready,pitch=119,arc=11,s=37))])
# Compress the captured spin around its highest-speed section. The shoulder
# winds first, then the pelvis catches it just before knee extension.
kick_turn=PchipInterpolator(np.arange(25),kick_capture['turn'])
kick_phase=PchipInterpolator([0,3,4,5,6,7,8,9,10,11,24],
                             [0,1.85,2.0,2.5,3.7,5.75,7.55,9,10,11,24])
# Heel and hips surge forward together. The chest catches up one tick later.
# Positions are in model sixteenths, measured along the locked attack line.
kick_travel=PchipInterpolator([0,3,5,7,8,9,10,11,12,16,17,18,20,22,24],
                              [0,-1.6,-2.2,-1.7,4,16,28.7,32,34.6,34.6,34.2,31.5,21,8,1])
# Set down before the extension. The right ankle is pinned through recoil.
kick_height=PchipInterpolator([5,7,8,9,10,11,12,16,17,18,19,20,22,24],
                              [2.6,3.5,3.1,.7,-1.7,-.65,-.25,-.25,-.5,-1.1,1.4,2.6,2.7,1.9])
kick_roll=PchipInterpolator([0,7,8,9,10,11,12,16,17,18,19,20,22,24],
                            [0,0,.03,.12,.34,.76,1,1,.95,.76,.49,.25,.03,0])
# Turning side thrust. Knee chambers across the torso, the hip rolls
# over, and the heel drives laterally. The combat window stays at tick 12.
kick_ankle=PchipInterpolator([0,4,7,9,11,12,16,18,20,24],
                              [-17,-24,-10,3,13,15,15,8,-5,-20])
kick_spread=PchipInterpolator([0,3,5,7,8,9,10,11,12,16,17,18,20,22,24],
                               [7,9,13,24,34,44,50,55,57,57,56,53,43,21,6])
wind=P(-12,-24,-5,(5,60,42),(29,56,35),(12,39,28,48),(143,23),14,.54,-1.47,x=.75,z=-.95,fan=-6)
pivot=P(-8,15,1,(8,65,38),(49,78,28),(9,63,47,88),(146,26),-8,.87,.22,x=.48,z=-1.31,fan=8)
chamber=P(-12,23,-23,(11,72,31),(40,90,18),(54,86,63,104),(154,-26),-7,.89,.06,x=.05,z=-2.5,fan=2)
heel=P(-10,22,-30,(4,74,26),(65,78,24),(56,99,3.1,1.5),(155,-24),-10,.94,.35,x=.15,z=4.25,fan=0)
recoil=P(-9,21,-22,(8,69,34),(32,82,23),(37,65,56,96),(153,-25),4,.7,.34,x=.16,z=.51,fan=-2)
clip('kick',[(0,G),(3.6,wind),(6.7,pivot),
 (8,mod(chamber,bank=-16,thigh=72,shin=98,y=.94,z=-1.65)),(9.5,chamber),
 (10,mod(chamber,bank=-26,thigh=61,shin=103,z=-1.14)),
 (11,mod(heel,bank=-28,thigh=29,shin=70,z=1.92)),
 # Hold the line for 200 ms. The trailing knee, wings and guard keep settling.
 (12,heel),(16,mod(heel,hip=53,knee=96,wing=-5,e=70,f=82,fan=-2)),
 (17,mod(heel,thigh=8,shin=10,hip=49,knee=90,z=4.01,wing=-3)),
 (18,mod(heel,bank=-28,thigh=21,shin=34,hip=41,knee=73,z=3.25,wing=1)),
 (20,recoil),(22,mod(recoil,bank=-10,turn=6,thigh=47,shin=75,z=-.5,wing=13)),
 (24,mod(G,hip=6,knee=27,thigh=27,shin=57,l=16,y=-.7))])
# Empty-hand attacks. Open fingers first, then close only after reaching the target.
beckon=P(4,-13,2,(1,72,30),(29,68,24),(-3,19,38,76),(150,32),11,.82,.51,z=-.59,eyes=3)
snare=P(-16,-30,3,(-5,51,39),(79,6,24),(-10,37,51,51),(112,42),-8,.03,-.58,x=.5,z=2.23,fan=6)
clasp=mod(snare,l=66,f=22,curl=1,turn=-34,lean=-18,y=-1.03,wing=4,z=2.43)
miss=mod(G,l=35,f=54,curl=.76,turn=-26,lean=-9,wing=13,z=.42)
# Reach open, close on the target, draw the elbow to the ribs. A miss
# travels further into the empty space before the outside wing brakes it.
reachIn=mod(beckon,lean=-5,turn=-17,l=38,f=54,curl=.05,b=35,wing=19,
            thigh=47,shin=74,y=-.48,z=-1.85)
secure=mod(clasp,l=70,f=17,curl=.94,lean=-19,turn=-35,z=2.76,y=-1.23,wing=7)
tug=mod(clasp,l=44,f=52,curl=.97,lean=-8,turn=-18,y=-.26,wing=18,z=.53,hip=8,knee=47)
clip('grab',[(0,G),(5,beckon),(8,reachIn),(10,mod(reachIn,l=55,f=31,z=-.25,wing=7)),
 (12,snare),(13.5,secure),(16.5,tug),(18.5,mod(miss,curl=.56,wing=8,y=.14)),(20,miss)])
clip('grab_fast',[(0,guard),(2,mod(reachIn,l=46,f=37,z=-1.07)),(5,snare),
 (6.5,secure),(9.5,tug),(13,miss)])
# The throw releases at tick 5. Keep the fist closed through the lift,
# then let it open as the torso folds forwards over the raised knee.
heave=mod(lift,lean=0,turn=-20,l=78,f=18,y=1.37,wing=3,fan=-4,z=-.71,thigh=46,shin=64)
fling=mod(snare,l=31,lean=-24,turn=-36,f=8,wing=19,y=-1.8,curl=.09,z=2.25,hip=21,knee=53)
clip('grab_throw',[(0,lift),(2,heave),(3.5,mod(heave,lean=-9,l=66,f=13,wing=12,y=.26,z=.84,curl=.99)),
 (5,fling),(7,mod(fling,l=4,lean=-22,f=12,wing=13,y=-2.12,z=2.45)),
 (10,mod(miss,l=16,f=28,y=-.9,wing=-3,curl=.24)),(13,mod(miss,l=25,wing=4,z=-.3,y=.18)),(16,miss)])
# The off hand inscribes an arc. Each projectile leaves at a separate wrist accent.
seal=P(-7,-27,1,(-6,67,33),(72,11,22),(-6,24,40,64),(145,34),6,.08,.22,eyes=-1)
beats=[(0,G),(5,beckon),(9,mod(beckon,b=41,l=48,f=53,curl=.34,wing=18,z=-.86)),
 (12,mod(seal,l=55,f=42,b=39,y=.81)),(14,mod(seal,l=59,f=34,b=37,z=-.63,curl=.45))]
for i in range(5):
 # A continuous fan, not five identical shoulder resets. The elbow takes
 # the repeated impulse while the pelvis slowly winds beneath the ribs.
 beat=16+i*4
 cast=mod(seal,turn=-15-i*5,l=77-i,b=38-i*5,wing=11-3*i,y=.53-.15*i,
          z=1.06+.11*i,curl=.04,lean=-10-i*.7,bank=3-i*1.4,x=.45-.23*i)
 beats.extend([(beat,cast),(beat+1.7,mod(cast,l=66-i,f=26,turn=-17-i*5,wing=15-3*i,
               y=.61-.15*i,curl=.41,z=.07,lean=-6-i*.6))])
clip('magic',beats+[(37,mod(seal,l=57,f=31,b=28,wing=10,curl=.48,y=-.52)),
 (40,mod(beckon,lean=-5,l=42,f=42,curl=.8,y=.08,s=38,arc=24,pitch=145)),(44,mod(beckon,l=22,curl=.36,wing=5,s=36,arc=23)),(48,G)])
release=P(-15,21,-4,(57,8,26),(-6,17,46),(37,47,-11,29),(87,-6),-6,.3,-.48,z=1.6)
# Leave the hand on the return line for the actual time of flight.
empty=mod(aside,hold=.12,r=18,e=32,l=19,wing=9,pitch=99,arc=-3,s=32)
clip('recall',[(0,empty),(6,mod(empty,r=20,e=30,f=44,y=.21,wing=3,turn=-9)),
 (12,mod(empty,hold=.19,r=19,e=33,y=.11,wing=6,thigh=35)),
 (19,mod(empty,hold=.08,e=35,lean=-10,y=-.36,wing=15,shin=57)),(26,empty)],True)
# Keep the weapon over the throwing shoulder. The hips turn before the
# elbow extends; release at 15 and let the empty hand follow through.
aim=mod(mark,arc=3,pitch=113,z=-1.95,r=7,e=55,wing=11)
cock=mod(crest,r=35,e=59,s=38,l=64,b=30,pitch=143,arc=16,y=1.86,fan=2,
         turn=-36,lean=4,z=-2.2)
castLine=mod(release,turn=13,r=49,e=19,lean=-10,pitch=95,z=.48,wing=4)
clip('spear_throw',[(0,G),(3,mod(G,s=42,pitch=134,arc=11,turn=-22,l=47,y=.18,z=-.91)),
 (6,aim),(10,cock),(12,mod(cock,turn=-16,r=38,e=49,pitch=124,lean=-3,wing=13,z=-1.22)),
 (13.5,castLine),(15,mod(release,hold=.91,z=2.24)),(16,mod(release,hold=.04,turn=29,z=2.56)),
 (18.5,mod(release,hold=0,turn=36,lean=-23,r=34,e=17,wing=17,y=-1.26,z=2.19)),
 (22,mod(empty,r=23,e=29,turn=12,wing=5,y=-.14,z=.61)),(26,empty)])
# Receive forward, let the elbow fold and the body yield before regripping.
receive=mod(empty,hold=1,e=37,r=19,turn=-8,z=.33,pitch=101,arc=1,s=35)
yieldBack=mod(G,turn=-27,lean=2,wing=16,e=65,pitch=120,arc=7,y=.42,z=-1.71,
              thigh=43,shin=66,hip=1,knee=32,s=37)
clip('spear_catch',[(0,mod(empty,hold=.62)),(2,receive),(3,mod(receive,e=46,r=14,turn=-16,z=-.55,pitch=107)),
 (5,yieldBack),(7.5,mod(G,turn=-19,lean=2,wing=10,e=67,pitch=142,y=.69,z=-.73)),
 (10,mod(guard,turn=-9,e=62,pitch=153,y=.08)),(12,guard)])
clip('flourish',[(0,guard),(5,mod(unwind,turn=6,r=22)),(11,mod(crest,lean=3,turn=-11,pitch=166,r=43,y=1.17)),(17,mod(H,r=10,s=44,arc=61,pitch=143,wing=14)),(23,mod(mark,l=11,b=40,pitch=123,y=.2)),(28,ready)])
# One dismissive invitation, timed to the voiced question. The chin leads,
# the left palm opens, index curls, then the wrist drops before the elbow.
look=mod(ready,turn=-19,lean=-4,bank=1,l=21,f=51,r=3,e=56,wing=9,eyes=4,y=-.17)
proud=mod(beckon,lean=3,turn=-9,bank=-4,l=33,f=44,b=32,curl=.42,wing=6,eyes=5,
          r=-2,e=63,s=30,arc=26,pitch=139,thigh=41,shin=69,x=-.32,y=.35,z=-.41)
invite=mod(proud,turn=-6,l=51,f=43,b=24,curl=.46,lean=1,wing=3,eyes=1,y=.56,z=.21)
crook=mod(invite,lean=-4,turn=-13,l=44,f=67,b=23,curl=.69,bank=-2,eyes=-2,
          r=-3,e=66,arc=30,pitch=144,y=.21,z=.65,thigh=37,shin=63,fan=-2)
dismiss=mod(crook,lean=2,turn=-18,l=32,f=56,b=36,curl=.22,bank=3,eyes=4,wing=13,y=.55,z=-.24)
clip('taunt',[(0,guard),(4,mod(look,pitch=128,arc=15)),(9,proud),(13,invite),
 (15,mod(invite,f=46,l=52,eyes=0,bank=-5)),(18,crook),
 (21,mod(crook,lean=-2,f=64,wing=9,eyes=1,z=.46)),(25,dismiss),
 (29,mod(G,lean=-2,l=15,f=31,b=32,curl=.21,turn=-24,wing=12,pitch=126,eyes=2)),(32,G)])
spent=P(-19,-10,2,(2,33,29),(-7,19,26),(-4,20,26,59),(88,6),-8,.16,-1.82,eyes=-7)
clip('pant',[(0,guard),(6,spent),(13,mod(spent,lean=-11,wing=4,y=-1,eyes=-3)),(18,mod(spent,y=-1.63)),(26,mod(spent,lean=-9,wing=6,y=-.82,eyes=3)),(31,mod(spent,lean=-14,y=-1.4)),(40,after)])
# Unbroken 100-tick solo. Left-right crossing, low thrust, descending
# diagonal, rising countercut, aerial finisher. Hits stay on 3/10/16.
launch=mod(fanout,turn=-29,arc=43,s=48,wing=15,y=1)
entry=[(0,G),(4,veil),(7,mod(gather,y=.18))]
# Carry the outside edge of each pass into the next loaded position.
# The short reversals use folded elbows instead of swinging the full
# lever backwards. Each line below ends at a new change of direction.
reverse=mod(hook,turn=33,arc=-45,r=29,e=34,lean=-10,pitch=89,y=-.29)
halfDraw=mod(draw,r=16,e=43,turn=-16,pitch=89,arc=-10,z=-1.56,s=36)
lowLine=mod(line,lean=-17,pitch=79,y=-1.21,z=2.36)
highLine=mod(point,lean=-12,pitch=93,y=1.21,z=2.03)
rush=[
 (0,launch),(3,edge),(5.4,passEdge),(7,reverse),(10,mod(edge,turn=-4,arc=-15,y=.63)),
 (11.5,mod(launch,arc=25,r=19,e=37)),(13.5,halfDraw),(16,point),(17,mod(point,z=2.4)),(19,pull),
 (21,halfDraw),(23,lowLine),(24,mod(lowLine,z=2.61)),(26,mod(rise,turn=15)),
 (28,mod(launch,y=-.4,arc=53)),(30,mod(edge,y=-.8)),(32,passEdge),(34,reverse),
 (36,highLine),(37,mod(highLine,pitch=111,r=52)),(39.5,mod(crest,y=2.35,lean=6,wing=11)),
 (41,drop),(43,impact),(44.5,check),(47,peel),(48.5,halfDraw),(50,mod(line,turn=15)),
 (51.5,mod(pull,arc=11)),(53,launch),(56,edge),(58.5,passEdge),
 (61,mod(reverse,arc=-51,wing=18)),(63,mod(edge,arc=-11,turn=7)),(65.5,launch),
 (68,halfDraw),(70,point),(71,mod(point,z=2.4)),(73,mod(pull,arc=17)),
 (74.5,mod(launch,arc=31)),(76,mod(edge,lean=-7,y=1.06)),(78.5,passEdge),
 (80.5,reverse),(83,highLine),(84,mod(highLine,pitch=113)),(86.5,mod(crest,y=2.74,lean=6,wing=11)),
 (88,drop),(90,impact),(91,check),(92.5,peel),(94,halfDraw),(96,point),(97,mod(point,z=2.4)),
 (98.5,pull),(100,gather)]
finish=[(2,crest),(3,mod(crest,turn=-12,lean=3,pitch=175)),(4,drop),
 (5,mod(drop,r=39,e=16,lean=-20,turn=18,pitch=87,y=-1.3)),(6,impact),
 (7.5,check),(10,mod(peel,wing=5,y=-2.06)),(13,mod(rise,wing=-4,pitch=84,eyes=-4)),
 (16,mod(after,wing=9,pitch=103,arc=9,e=41,lean=-10,y=-.51))]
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
assert len(body)==26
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
