"""Retarget the supplied 0.1.5 first-person actions to the five local sword grips.
Run author.py <input.jar> with numpy and scipy. Only the motion entries are read.
"""
import struct
from zipfile import ZipFile

import numpy as np
from scipy.spatial.transform import Rotation, Slerp

import rig as R

SCALE = 2.22
RATE = 3  # 60 samples per second
HITS = {'draw': 14.5, 'diagonal': 13.7, 'rising': 15.9, 'return_cut': 15.9, 'overhead': 17.8}


def load(z, name):
    raw = z.read('assets/delta_heishang/motion/' + name + '.bin')
    magic, frames, count, duration, fps = struct.unpack_from('>4sIIff', raw)
    if magic != b'HSA1' or count != 42 or abs(fps - 60) > 1 or not 2 <= frames <= 1500:
        raise ValueError('Unexpected motion data: ' + name)
    return np.frombuffer(raw, '>f4', offset=20).reshape(frames, count, 10).astype(float)


def smooth(x):
    x = np.clip(x, 0., 1.)
    return x*x*(3-2*x)


def unit(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-8)


def dot(a, b):
    return (a*b).sum(-1, keepdims=True)


def mix(x, y, t):
    return x + (y-x)*t


def orient(rows):
    b = unit(rows[:, 3:6])
    e = unit(rows[:, 6:9] - b * dot(b, rows[:, 6:9]))
    return Rotation.from_matrix(np.stack((e, b, np.cross(e, b)), axis=-1))


def blend(rows, other, t):
    # Shortest-arc rotations prevent the edge collapsing into the blade axis.
    a = orient(rows)
    b = orient(np.broadcast_to(other, rows.shape))
    out = mix(rows, other, t[:, None])
    # Follow one quaternion hemisphere throughout the overlap. Taking the
    # shortest arc independently at every sample can flip at 180 degrees.
    delta = (a.inv()*b).as_quat()
    pivot = int(np.argmin(abs(t-.5)))
    if delta[pivot,3] < 0:
        delta[pivot] *= -1
    for step in (-1,1):
        for i in range(pivot+step, len(t) if step>0 else -1, step):
            if delta[i] @ delta[i-step] < 0:
                delta[i] *= -1
    angle = 2*np.arctan2(np.linalg.norm(delta[:,:3],axis=1),delta[:,3])
    mat = (a * Rotation.from_rotvec(unit(delta[:,:3])*(angle*t)[:,None])).as_matrix()
    out[:, 3:6], out[:, 6:9] = mat[:, :, 1], mat[:, :, 0]
    return out


def join(a, b, overlap):
    t = smooth(np.linspace(0, 1, overlap))
    return np.concatenate((a[:-overlap], blend(a[-overlap:], b[:overlap], t), b[overlap:]))


def poses(raw, time, name):
    # Camera-space joints 4/5 carry sword and scabbard. 40/41 are the two palms.
    idx = np.arange(len(raw))
    def joint(i):
        j = raw[:, i]
        pos = SCALE*np.stack([np.interp(time, idx, x) for x in j[:, :3].T], axis=-1)
        rot = Slerp(idx, Rotation.from_quat(j[:, 3:7]))(time).as_matrix()
        return pos, -rot[:, :, 1], -rot[:, :, 2]
    h, blade, edge = joint(4)
    sh, sb, se = joint(5)
    right, axis, _ = joint(40)
    left, _, _ = joint(41)
    sheath = np.interp(time, idx, raw[:, 5, 7])[:, None]
    # Keep the grip on the shaft when the source palm closes. Allow throws and releases.
    delta = right-h
    along = np.clip(dot(delta, blade), -.16, .16)
    grip = h + along*blade
    free = smooth((np.linalg.norm(right-grip, axis=1, keepdims=True)-.12)/.25)
    hand = mix(grip, right, free)
    # A native Minecraft arm has no elbow. Aim from a virtual shoulder just outside
    # the frustum, retaining a small amount of the captured wrist direction.
    arm = unit(unit(hand - [.78,-.91,.24]) + .17*axis)
    # The original palms have finger offsets. Center the block fists on the
    # second grip or scabbard while they are holding it, but retain free reaches.
    if name in ('melee_1','melee_2','melee_2_1','melee_3','put_away','draw'):
        rear = grip - .343*blade
        if name == 'melee_3':
            # Hand-over-hand switch during the finishing cut.
            rear = mix(rear, grip + .286*blade,
                       smooth((time[:,None]-1)/5)*smooth((38-time[:,None])/13))
        weight = smooth((.47 - np.linalg.norm(left-rear,axis=1,keepdims=True))/.25)
        left = mix(left, rear, weight * (1-free) * (1-sheath))
    tube = sh + along*sb
    catch = tube + np.clip(dot(left-tube,sb),.54,1.26)*sb
    w = smooth((.50 - np.linalg.norm(catch-left,axis=1,keepdims=True))/.26)
    left = mix(left,catch,w*sheath)
    left_origin = np.array([-.76,-1.02,.19])
    out = np.zeros((len(time), R.WIDTH))
    out[:, :3], out[:, 3:6], out[:, 6:9] = grip, blade, edge
    out[:, 10:13], out[:, 13:16] = left, left_origin
    out[:, 19:21] = 1
    out[:, 21:24] = hand - grip
    out[:, 24:] = arm
    sc = np.zeros_like(out)
    # Subtract the axial palm shift so the seated scabbard mouth follows the guard.
    sc[:, :3], sc[:, 3:6], sc[:, 6:9] = sh + along*sb, sb, se
    sc[:, 19:21] = (sheath < .5)
    return out, sc


def retarget(data, path):
    clips = data['clips']
    ready, seated = [R.key_vector(clips[k]['keys'][0]) for k in ('ready', 'sheathed')]
    source = {}
    with ZipFile(path) as z:
        for n in ('draw','draw_1','put_away','put_away_1','melee_1','melee_2','melee_3',
                  'melee_1_1','melee_2_1','inspect','inspect_1'):
            source[n] = load(z, n)

    def track(n, name=None):
        raw = source[n]
        time = np.arange(len(raw), dtype=float)
        if name in HITS:
            # Preserve the existing damage tick, then resume the source clock.
            target = clips['rising' if name == 'return_cut' else name]['impact']*RATE
            time = np.interp(time, [0,target,target+18,len(raw)-1], [0,HITS[name],target+18,len(raw)-1])
        return poses(raw, time, n)

    def save(name, pair, start, end, enter=8, leave=39):
        body, sc = pair
        total = len(body)-1
        pad = (-total) % RATE
        # Keep the left palm seated as the sheath turns. A zero "along" channel
        # would otherwise pull the fist to the mouth halfway through the blend.
        body[:, 18] = seated[18]
        for rows, is_sc in ((sc,True),(body,False)):
            for pose, times, span in ((start,np.arange(total+1),enter),(end,np.arange(total,-1,-1),leave)):
                if pose is None:
                    continue
                mask = times < span
                u = 1 - times[mask]/span
                original = rows[mask].copy()
                weight = smooth(u)
                rows[mask] = blend(original,pose,weight)
                if pose is end:
                    # The wrist settles before the tip. Follow the last arc of
                    # the captured cut while releasing the support hand first.
                    settle = smooth(u*1.14)
                    tip = smooth((u-.075)/.925)
                    rows[mask, 3:9] = blend(original,pose,tip)[:, 3:9]
                    rows[mask, :3] = mix(original[:, :3], pose[:3], settle[:, None])
                    if not is_sc and end is ready:
                        drop = smooth(u*1.32)
                        rows[mask,10:16] = mix(original[:,10:16],pose[10:16],drop[:,None])
                        rows[mask,11] -= .15 * np.sin(np.pi*drop)**2
                    elif not is_sc and end is seated:
                        # Move the right palm in world space independently of
                        # the returning scabbard instead of lerping grip offsets.
                        release = smooth(u*1.13)
                        hand = mix(original[:,:3]+original[:,21:24],
                                   pose[:3]+pose[21:24], release[:,None])
                        rows[mask,21:24] = hand - rows[mask,:3]
                        rows[mask,17] = smooth(u*1.7)
                rows[times==0] = pose
            if not is_sc:
                body[:, 19:21] = sc[:, 19:21]
            rows = np.pad(rows, ((0,pad),(0,0)), mode='edge')
            meta = {}
            if not is_sc and name in HITS:
                meta = {k:clips['rising' if name=='return_cut' else name][k] for k in ('impact','chain')}
            clips[name + ('_sheath' if is_sc else '')] = dict(meta, frames_per_tick=RATE,
                frames=rows.round(6).tolist())

    def splice(a,b,count):
        return tuple(join(x,y,count) for x,y in zip(a,b))

    # Equip with the left-hand sheathed take. The opening attack has an actual
    # cutting phase, whereas the plain draw has none. Recover to our drawn guard.
    save('equip',track('draw_1'),None,seated,leave=49)
    draw = track('draw')
    recover = tuple(x[31:] for x in draw)
    opening = tuple(x[:76] for x in track('melee_1_1','draw'))
    save('draw',splice(opening,recover,14),seated,ready,enter=6)
    for name,n in [('diagonal','melee_1'),('rising','melee_2'),('overhead','melee_3')]:
        save(name,track(n,name),ready,ready,enter=7,leave=47 if name=='diagonal' else 38)
    # The alternate second cut and second inspection return to a sheathed grip.
    # Bring them back through the captured draw without altering the combo state.
    redraw = tuple(x[6:] for x in draw)
    save('return_cut',splice(track('melee_2_1','return_cut'),redraw,12),ready,ready,enter=6)
    save('inspect',track('inspect'),ready,ready,enter=14)
    save('inspect_turn',splice(track('inspect_1'),redraw,12),ready,ready,enter=14)
    lower = track('put_away')
    # Stretch the lift rather than holding a static frame below the camera.
    reverse = source['put_away_1']
    lift = poses(reverse, np.linspace(13, 0, 41), 'put_away_1')
    save('sheathe',splice(lower,lift,18),ready,seated,leave=33)
    return data
