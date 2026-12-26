"""Check interpolated actor, camera and apparition at 60 Hz, in stage metres."""
import json
import numpy as np
from cg_body import ASSETS, pose_boxes, throne_mesh, tread, ground_gap
from generate_cg_audio import REAL, STORY
from author_ascension import ramp

def interp(data,t):
    k=np.searchsorted(data[:,0],t,side='right')
    a,b=data[k-1],data[k]
    return a+(b-a)*((t-a[0])/(b[0]-a[0]))

def body(row,armor):
    pose=dict(zip(['head','body','rightArm','leftArm','rightLeg','leftLeg'],row[5:23].reshape(6,3)))
    parts=pose_boxes(row[1:4],row[4],pose,row[23:25],armor=armor)
    return np.concatenate([x.corners() for x in parts.values()])

def bent_leg(row,i):
    """Mirror the three skin cross sections in DivineStairLeg, in model pixels."""
    angle=row[17+3*i]
    z=12*np.sin(angle)
    drop=12*np.cos(angle)+abs(z)/6-row[23+i]
    reach=np.hypot(drop,z)
    bend=min(4.8,np.sqrt(max(0,36-.25*reach**2)))*(1-.82*np.clip(z/4,0,1))
    kz=.5*z-bend*drop/reach
    ky=np.clip(.5*drop+bend*z/reach,.23*drop,.74*drop)
    assert 0<ky<drop
    section=np.array([[0.,0.],[ky,kz],[drop,z]])
    # The front edge is closest to the next, higher tread.
    u=np.linspace(0,2,25)
    front=row[3]+(np.interp(u,[0,1,2],section[:,1])-2)/16
    above=row[2]+.751-np.interp(u,[0,1,2],section[:,0])/16
    assert min(h-tread(f) for h,f in zip(above,front))>-.0001
    return np.array([[(-1 if i else 1)*1.9+x,-y,dz+side]
        for y,dz in section for x in (-2,2) for side in (-2,2)])/16+row[1:4]+[0,.751,0]

def eclipse_geometry():
    import struct
    data=(ASSETS/'geo/cinematic/eclipse.mesh').read_bytes()
    assert struct.unpack_from('>II',data)==(0x45434C31,3)
    start=8
    typ=np.dtype([('normal','>f4',3),('material','u1'),('points','>f4',(4,3))])
    layers=[]
    for i in range(3):
        count=struct.unpack_from('>I',data,start)[0]
        start+=4
        layer=np.frombuffer(data,typ,count,start)
        assert np.all(np.isfinite(layer['points'])) and max(layer['material'])<=4
        assert np.min(np.linalg.norm(layer['normal'],axis=1))>.99
        layers.append(np.unique(layer['points'].reshape(-1,3),axis=0).astype(float))
        start+=typ.itemsize*count
    assert start==len(data)
    return layers

def projected_extent(layers,sec,phase):
    # Apply the staggered rotation in DivineEclipse in local coordinates.
    from cg_body import rot
    nearest=-10.
    bottom=10.
    for i,pts in enumerate(layers):
        open_=ramp(phase,.105*i,.74+.13*i)
        if open_<.001:continue
        y=np.deg2rad((1-open_)*(-16 if i==1 else 14)+(14 if i==1 else -5)*np.sin(sec*.24+i))
        x=np.deg2rad([6,-12,0][i])
        z=np.deg2rad(sec*[1.9,-4.1,6.3][i]+(1-open_)*34)
        xyz=(pts@(rot(0,y,0)@rot(x,0,0)@rot(0,0,z)).T+[0,0,(i-1)*.09])*(.86+.14*phase)
        nearest=max(nearest,xyz[:,2].max())
        bottom=min(bottom,xyz[:,1].min())
    return nearest,bottom

def check():
    layers=eclipse_geometry()
    track=json.loads((ASSETS/'cinematic/divine_ascension.json').read_text())
    cam=np.array(track['camera'])
    actor=np.array(track['body'])
    throne=throne_mesh().reshape(-1,3)
    near,back=throne[:,2].max(),throne[:,2].min()
    result={}
    def record(key,value):
        if key not in result or value<result[key][0]:
            result[key]=[round(float(value),5),round(float(sec),4)]
    # The entire return from impact to the stairs is a single dolly.
    # A duplicated key would introduce a cut in tracked camera sampling.
    start,end=np.interp([8,12],STORY,REAL)
    assert not any(8<r[0]<12 and r[0]==q[0] for r,q in zip(cam,cam[1:]))
    seconds=np.arange(start,end-.001,1/60)
    views=np.stack([interp(cam,t) for t in np.interp(seconds,REAL,STORY)])
    axes=views[:,4:7]-views[:,1:4]
    axes/=np.linalg.norm(axes,axis=1)[:,None]
    max_degrees=np.rad2deg(np.arccos(np.clip(np.sum(axes[1:]*axes[:-1],axis=1),-1,1))).max()
    assert max_degrees<1 and np.linalg.norm(np.diff(views[:,1:4],axis=0),axis=1).max()<.12
    # Original receiving pose: no arm may already be stretched out to catch a
    # stream, even at the last planetary impact. Only then may the right lead.
    for t in (5.54,6.14,6.74,7.34,7.94,8.13):
        q=interp(actor,t)
        assert abs(q[11])<.68 and abs(q[14])<.68
    assert interp(actor,8.44)[11]<-1.1 and interp(actor,8.44)[14]>-.6
    assert abs(interp(actor,10.66)[2])<.01
    steps=[t for t,key,_ in track['cues'] if key.startswith('step') and 12<t<=18.5]
    assert steps==[12.5+.5*i for i in range(13)]
    # Evaluate the frames actually seen between adjacent 20 Hz animation keys.
    # Limits include the 9.5% cinematic bars and quantisation of leg rotations.
    slip=[]
    for stride,touch in enumerate(steps):
        z=[]
        for t in np.linspace(touch-.5,touch,61):
            sec=np.interp(t,STORY,REAL)
            row=interp(actor,t)
            pose=dict(zip(track['parts'],row[5:23].reshape(6,3)))
            parts=pose_boxes(row[1:4],row[4],pose,row[23:25],False)
            feet=[parts['leftLeg'],parts['rightLeg']]
            support=feet[stride%2]
            z.append(support.end_face()[2])
            assert min(map(ground_gap,feet))>-.0001 and ground_gap(support)<.006, t
            if t==touch:
                assert max(map(ground_gap,feet))<.002,t
            frame=interp(cam,t)
            eye=frame[1:4]
            forward=frame[4:7]-eye
            forward/=np.linalg.norm(forward)
            side=np.cross(forward,[0,1,0])
            up=np.cross(side/np.linalg.norm(side),forward)
            points=np.concatenate([x.corners() for name,x in parts.items() if not name.endswith("Leg")]
                                  +[bent_leg(row,i) for i in (0,1)])
            v=((points-eye)@up)/(((points-eye)@forward)*np.tan(np.deg2rad(frame[-1]/2)))
            record('stairs_frame_margin',.80-max(abs(v)))
        slip.append(np.ptp(z))
    assert max(slip)<.001,slip
    print('13 footfalls, maximum planted ankle travel',round(float(max(slip)),6))
    for sec in np.arange(start,np.interp(9.56,STORY,REAL),1/60):
        t=np.interp(sec,REAL,STORY)
        row=interp(actor,t)
        pose=dict(zip(track['parts'],row[5:23].reshape(6,3)))
        boxes=pose_boxes(row[1:4],row[4],pose,row[23:25],False)
        hands=[boxes[side+'Arm'] for side in ('right','left')]
        if t>=8.96 and t<9.50:
            # Nearest edges of the hand boxes at the end of each rigid arm.
            corners=[hand.corners() for hand in hands]
            gap=corners[0][:,0].min()-corners[1][:,0].max()
            record('space_between_palms',gap)
            tips=np.array([hand.end_face() for hand in hands])
            record('palm_to_chest_depth',row[3]-.15-tips[:,2].mean())
            record('centered_between_hands',.025-abs(tips[:,0].mean()))
    for sec in np.arange(np.interp(24.1,STORY,REAL),REAL[-2],1/60):
        t=np.interp(sec,REAL,STORY)
        frame=interp(cam,t)
        eye=frame[1:4]
        row=interp(actor,t)
        points=body(row,True)
        record('camera_above_platform',eye[1]-tread(eye[2]))
        record('body_to_throne',points[:,2].min()-near)
        if 24.7<t:
            local=points-row[1:4]
            yaw=np.deg2rad(row[4])
            record('wearable_to_back',.69-(local[:,0]*np.sin(yaw)+local[:,2]*np.cos(yaw)).max())
            record('wearable_to_throne',row[3]+min(.69*np.cos(yaw),.741*np.cos(yaw))-.78*abs(np.sin(yaw))-near)
            record('wearable_to_floor',row[2]+1.501-.19-.78-1.8)
        if 25.6<t<32.15:
            depth,low=projected_extent(layers,sec,ramp(t,25.6,29.1)*(1-ramp(t,31.35,32.15)))
            record('small_crown_to_throne',back+11.7-1.86*depth)
            record('small_crown_to_floor',4.65+1.86*low-1.8)
        if t<31.15: continue
        forward=frame[4:7]-eye
        forward/=np.linalg.norm(forward)
        side=np.cross(forward,[0,1,0])
        up=np.cross(side/np.linalg.norm(side),forward)
        def project(pts):
            return ((pts-eye)@up)/(((pts-eye)@forward)*np.tan(np.deg2rad(frame[-1]/2)))
        record('head_in_frame',.80-project(points).max())
        if t>33.85: record('feet_in_frame',.80+project(points).min())
        if t<32.67: continue
        phase=ramp(t,32.67,34.04)
        ghost=interp(actor,t-.24)
        ghost[1:4]=0
        big=body(ghost,False)*7+[0,2.73+1.03*phase+.085*np.sin(t*3),-19.4]
        depth,low=projected_extent(layers,sec,ramp(t,32.88,34.07))
        if depth>-10:
            record('avatar_to_crown',big[:,2].min()+26.5-8.82*depth)
        record('avatar_to_platform',-10.8-big[:,2].max())
        record('avatar_above_floor',big[:,1].min()-1.8)
        record('great_crown_to_floor',14.56+8.82*low-1.8)
        if t>34.52:record('avatar_head_in_frame',.80-project(big).max())
    print(json.dumps(result,indent=1))
    assert min(v[0] for v in result.values())>0
    return result

if __name__=='__main__':check()
