"""Add overlapping mantle, tail and limb controls to an existing local SOU3.
No vertex, triangle, UV or expression bytes are regenerated."""
import gzip,io,struct,sys,collections
from pathlib import Path
def smooth(t):
 t=max(0,min(1,t));return t*t*(3-2*t)
def refine(pos,w):
 x,y,z=[v*16 for v in pos]
 side='Right' if x>0 else 'Left'
 if 'Cape' in w:
  # Bind by distance along each swept mantle, not just height. The outer
  # spikes keep their full length after reaching the lowest row of vertices.
  u=max(0,min(4,(.63*(26-y)+.37*(abs(x)-4.5))/6.0))
  k=min(3,int(u));f=u-k
  chain=['Cape']+[side+'Mantle'+str(i) for i in range(4)]
  mass=w.pop('Cape')
  w[chain[k]]=mass*(1-f);w[chain[k+1]]=mass*f
 elif any(t in w for t in tail):
  mass=sum(w.get(t,0) for t in tail)
  u=sum(2*i*w.pop(t,0) for i,t in enumerate(tail))/mass
  k=min(5,int(u));f=u-k
  w[links[k]]=mass*(1-f);w[links[k+1]]=mass*f
 elif not any(k.startswith('Digit') for k in w):
  arm,fore=side+'Arm',side+'ForeArm'
  t=(abs(x)-2.411)*.796+(30.978-y)*.603+(z-.712)*.054
  if arm in w:
   a=w[arm]
   if 'UpperBody' in w:
    # Weight by distance down the socket as well as lateral distance:
    # vertices on a diagonal UV seam must not shear on an overhead reach.
    pair=a+w['UpperBody']
    falloff=smooth((.48*t+.52*(abs(x)-2.411)+.70)/3.94)
    blend=.58
    a+=blend*(pair*falloff-a)
    w['UpperBody']=pair-a
   # A deltoid roll at the socket, then a distal twist carried along the
   # humerus, never through the gauntlet or fingers.
   cap=.48*(1-smooth((t-.15)/2.65))
   roll=.78*smooth((t-1.65)/3.35)
   w[side+'Deltoid']=cap*a;w[side+'Twist']=roll*a
   w[arm]=a*(1-cap-roll)
  if 'DownBody' in w and side+'Leg' in w and z>0:
   # Spread flexion over the back of the hip only. Keep the front crease
   # and the opposite leg independent at full extension.
   total=w[side+'Leg']+w['DownBody']
   fraction=w[side+"Leg"]/total
   f=.25*smooth(z/1.8)*smooth(abs(x)/1.7)*4*fraction*(1-fraction)
   w[side+'Leg']=(1-f)*w[side+'Leg']+f*total*max(0,min(1,(23.3-y)/6.12))
   w['DownBody']=total-w[side+'Leg']
  for above,below,helper in [(arm,fore,'Elbow'),(side+'Leg',side+'LowerLeg','Knee')]:
   if above not in w or below not in w:continue
   a,b=w[above],w[below]
   if helper=='Elbow':a+=w.get(side+'Twist',0)
   # Replace matching mass on either side by the half-angle bulge joint.
   mid=.74*min(a,b)
   if mid<1e-5:continue
   if helper=='Elbow': w[side+'Twist']*=1-mid/a
   w[above]*=1-mid/a;w[below]-=mid;w[side+helper]=2*mid
 pairs=sorted(((k,v) for k,v in w.items() if v>1e-6),key=lambda t:-t[1])[:4]
 total=sum(v for _,v in pairs)
 assert total>.97,(pos,w)
 return [(k,v/total) for k,v in pairs]
tail=['DragonTailDetail','DragonTailMid','DragonTailTip','DragonTailEnd']
links=[tail[0],'TailFlex1',tail[1],'TailFlex2',tail[2],'TailFlex3',tail[3]]
additions=[side+x for side in ['Right','Left'] for x in ['Mantle0','Mantle1','Mantle2','Mantle3','Deltoid','Twist','Elbow','Knee']]+links[1::2]
def bake(source,dest):
 r=io.BytesIO(gzip.decompress(source.read_bytes()))
 o=io.BytesIO()
 def read(fmt):return struct.unpack('>'+fmt,r.read(struct.calcsize('>'+fmt)))
 def put(fmt,*args):o.write(struct.pack('>'+fmt,*args))
 def word():return r.read(read('H')[0]).decode()
 def write(s):put('H',len(s));o.write(s.encode())
 assert r.read(4)==b'SOU3'
 n,count=read('HH');names=[word() for _ in range(n)]
 assert n==56 and 'Cape' in names and not set(names).intersection(additions)
 names+=additions
 o.write(b'SOU3');put('HH',len(names),count)
 for k in names:write(k)
 uses=collections.Counter()
 for _ in range(count):
  name=word();write(name)
  nv,ni=read('II');put('II',nv,ni)
  for i in range(nv):
   v=r.read(32);o.write(v)
   weights=[read('Bf') for _ in range(read('B')[0])]
   if name in ('skin','armor'):
    w=refine(struct.unpack('>fff',v[:12]),{names[k]:f for k,f in weights})
    weights=[(names.index(k),f) for k,f in w]
    uses.update(k for k,f in w)
   assert 1<=len(weights)<=4 and abs(sum(f for k,f in weights)-1)<.0001
   put('B',len(weights))
   for k,f in weights:put('Bf',k,f)
   if name in ('face','iris'):o.write(r.read(6))
  o.write(r.read(2*ni))
 assert not r.read() and all(uses[k]>0 for k in additions)
 print(len(names),{k:uses[k] for k in additions})
 dest.write_bytes(gzip.compress(o.getvalue(),mtime=0))
if __name__=='__main__':bake(Path(sys.argv[1]),Path(sys.argv[2]))
