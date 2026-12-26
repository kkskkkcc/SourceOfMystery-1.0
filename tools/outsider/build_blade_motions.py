"""Retarget two short original attacks onto the existing approved rig, preserving staff-to-hand grip."""
from pathlib import Path
import struct,json
import numpy as np
from scipy.spatial.transform import Rotation as R
from scipy.interpolate import PchipInterpolator
from scipy.ndimage import gaussian_filter1d
from pymeshio.pmx import reader
ROOT=Path(__file__).resolve().parents[2]
HOME=Path('F:/ChatGPT/我的世界神秘之源模组开发/modeling/outsider_blade_skills')
for part in ['source','export','reference']:(HOME/part).mkdir(parents=True,exist_ok=True)
ASSET=ROOT/'src/main/resources/assets/sourceofmystery'
source=ASSET/'animations/entity/outsider/dark_grasp.bin'
raw=source.read_bytes();magic,version,bones,frames,fps=struct.unpack('<5I',raw[:20]);assert bones==559 and fps==60
base=np.frombuffer(raw[20:],'<f4').reshape(frames,bones,7).copy()
model=reader.read_from_file(str(ROOT/'art/outsider_void_boss/v1/combat/outsider_combat.pmx'))
assert len(model.bones)==bones
parents=np.array([b.parent_index for b in model.bones])
staff=next(i for i,b in enumerate(model.bones) if str(b.name)=='VoidStaff')
def world(frame):
 q=R.from_quat(frame[:,3:]).as_matrix();p=frame[:,:3].copy()
 for i,parent in enumerate(parents):
  if parent>=0:p[i]=p[parent]+q[parent]@p[i];q[i]=q[parent]@q[i]
 return q,p
reference_q,reference_p=world(base[0]);wrist=65
relative_q=reference_q[wrist].T@reference_q[staff]
relative_p=reference_q[wrist].T@(reference_p[staff]-reference_p[wrist])
facefile=ASSET/'meshes/entity/outsider_expressions/dark_grasp.bin';facebytes=facefile.read_bytes();fh=struct.unpack('<5I',facebytes[:20]);face=np.frombuffer(facebytes[20:],'<f4').reshape(fh[3],fh[2])
def sample(t):
 f=min(frames-1,t*fps);i=int(f);j=min(frames-1,i+1);u=f-i
 out=base[i]*(1-u)+base[j]*u
 qa=base[i,:,3:];qb=base[j,:,3:].copy();qb[np.sum(qa*qb,axis=1)<0]*=-1
 q=qa*(1-u)+qb*u;out[:,3:]=q/np.linalg.norm(q,axis=1,keepdims=True)
 return out
records=[]
for name,end,release in [('spatial_sweep',2.1,1.),('void_blade',2.6,1.2)]:
 times=np.arange(round(end*fps)+1)/fps
 mapping=PchipInterpolator([0,release*.65,release,release+.4,end],[0,1,3.9,5.5,7])
 strength=PchipInterpolator([0,release*.65,release-.12,release+.13,release+.45,end],[0,1,1,-1,-.45,0])
 output=[];faces=[];grip_error=0
 for t in times:
  oldtime=float(mapping(t));frame=sample(oldtime);q=R.from_quat(frame[:,3:]);weight=float(strength(t))
  rotations=q.as_quat()
  if name=='spatial_sweep':
   offsets={6:[-4*abs(weight),22*weight,0],8:[0,17*weight,0],11:[0,-13*weight,0],55:[-8*abs(weight),-38*weight,-12*weight],60:[0,12*weight,0],25:[-5*abs(weight),8*weight,0]}
  else:offsets={6:[7*weight,0,0],8:[-3*weight,0,0],55:[-18*weight,0,-9*weight],60:[0,8*weight,0]}
  for bone,degrees in offsets.items():rotations[bone]=(q[bone]*R.from_euler('xyz',degrees,degrees=True)).as_quat()
  frame[:,3:]=rotations
  wq,wp=world(frame);sq=wq[wrist]@relative_q;sp=wp[wrist]+wq[wrist]@relative_p;parent=parents[staff]
  frame[staff,:3]=wq[parent].T@(sp-wp[parent]);frame[staff,3:]=R.from_matrix(wq[parent].T@sq).as_quat()
  verify_q,verify_p=world(frame);grip_error=max(grip_error,float(np.linalg.norm(verify_p[staff]-sp)))
  output.append(frame)
  f=min(fh[3]-1,oldtime*fh[4]);i=int(f);j=min(fh[3]-1,i+1);faces.append(face[i]*(1-(f-i))+face[j]*(f-i))
 output=np.asarray(output,dtype='<f4');assert np.isfinite(output).all();assert np.max(np.abs(np.linalg.norm(output[:,:,3:],axis=2)-1))<1e-5
 q=output[:,:,3:].astype(float)
 for i in range(1,len(q)):q[i,np.sum(q[i-1]*q[i],axis=1)<0]*=-1
 q=gaussian_filter1d(q,2.0,axis=0,mode='nearest');q/=np.linalg.norm(q,axis=2,keepdims=True);output[:,:,3:]=q
 for frame in output:
  wq,wp=world(frame);sq=wq[wrist]@relative_q;sp=wp[wrist]+wq[wrist]@relative_p;parent=parents[staff]
  frame[staff,:3]=wq[parent].T@(sp-wp[parent]);frame[staff,3:]=R.from_matrix(wq[parent].T@sq).as_quat()
  _,p=world(frame);grip_error=max(grip_error,float(np.linalg.norm(p[staff]-sp)))
 assert grip_error<1e-4
 # No frame may snap more than 16 degrees across the physical torso/arm hierarchy.
 steps=[]
 for bone in [6,8,25,30,35,55,60,65,staff]:
  q=R.from_quat(output[:,bone,3:]);steps.extend(np.rad2deg((q[:-1].inv()*q[1:]).magnitude()))
 assert max(steps)<16,(name,max(steps))
 data=struct.pack('<5I',magic,version,bones,len(output),fps)+output.tobytes()
 for target in [ASSET/f'animations/entity/outsider/{name}.bin',HOME/f'export/{name}.bin']:target.write_bytes(data)
 data=struct.pack('<5I',*fh[:3],len(output),fps)+np.asarray(faces,dtype='<f4').tobytes()
 (ASSET/f'meshes/entity/outsider_expressions/{name}.bin').write_bytes(data)
 np.savez_compressed(HOME/f'source/{name}.npz',frames=output)
 records.append({'name':name,'frames':len(output),'fps':fps,'seconds':end,'release_seconds':release,'staff_grip_max_error':grip_error,'max_joint_degrees_per_frame':float(max(steps))})
(HOME/'source/animation-verification.json').write_text(json.dumps(records,indent=2)+'\n','utf8')
print(json.dumps(records,indent=2))
