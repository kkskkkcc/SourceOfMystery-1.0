"""Author the ascension CG performance: player motion, root path and camera.

python tools/divine/author_ascension.py [--preview]
Writes assets/sourceofmystery/cinematic/divine_ascension.json, sampled at RATE Hz in
story time (DivineCGTimeline.storyTime). Coordinates are stage-local metres; the player's
root is the feet position, yaw 0 faces stage -Z, 180 faces +Z. Part rotations use vanilla
ModelPart radians (xRot negative swings a limb forward, zRot positive moves the right arm out).
Camera frames with equal timestamps mark a cut.
"""
import argparse
import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import cg_body as B  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'src/main/resources/assets/sourceofmystery/cinematic/divine_ascension.json'
RATE = 20
START, END = 4.0, 35.7
PARTS = ('head', 'body', 'rightArm', 'leftArm', 'rightLeg', 'leftLeg')
LIFTS = ('rightLeg.lift', 'leftLeg.lift')
STEP = .5
IMPACT = [5.54 + i*.6 for i in range(5)]
EQUIP = 24.7
SIT_LEGS = -math.pi / 2
# Contact-driven values. solve() replaces them from the stage geometry before frames are built;
# the defaults are only starting points.
TUNE = {
    'stand': -3.8,                    # root z before the floating armor
    'reach': (-1.32, -1.22),          # arm xRot at full reach, right and left
    'heart': (-.75, -.55, -.05),      # right arm rotation for the hand at the heart
    'front': -6.95,                   # root z standing just in front of the seat
    'seat': (1.975, -7.3),            # root y, z when seated
    'rest': (-.5, 0.0, .1),           # right arm rotation with the hand on the armrest
    'gaze': -.05,                     # seated head pitch
    'inspect': -.62,                  # right arm yRot raising the gauntlet before the eyes
}
CLEAR = .004                          # target contact clearance in metres


def smooth(x):
    x = min(1.0, max(0.0, x))
    return x * x * x * (x * (6 * x - 15) + 10)


def ramp(t, a, b):
    return smooth((t - a) / (b - a))


def mix(a, b, u):
    return a + (b - a) * u


class Track:
    """Sparse keys (t, value) with smoothstep easing between neighbours."""

    def __init__(self, *keys):
        self.keys = sorted(keys)

    def __call__(self, t):
        k = self.keys
        if t <= k[0][0]:
            return k[0][1]
        for (t0, v0), (t1, v1) in zip(k, k[1:]):
            if t <= t1:
                return mix(v0, v1, smooth((t - t0) / (t1 - t0)))
        return k[-1][1]


# ---------------------------------------------------------------- root path
def foothold(n):
    # Two footprints on each 1.40 m tread. The last stride brings both feet together.
    if n <= 0:
        return 4.45, 0.
    if n <= 10:
        return 3.74 - .70*(n-1), .36*((n+1)//2)
    return (-3.13 if n == 11 else TUNE['stand']), 1.80


def climb(t):
    q = min(13.,max(0.,(t-12)/STEP))
    k = min(12,int(q))
    f = q-k
    def mid(n):
        return (foothold(n)[0]+foothold(n-1)[0])*.5
    def tangent(n):
        return (mid(n+1)-mid(n-1))*.5 if 0<n<13 else 0.
    # Carry momentum across contacts without dragging the planted foot along.
    z = mix(mid(k),mid(k+1),f*f*(3-2*f)) + f*(1-f)*((1-f)*tangent(k)-f*tangent(k+1))
    back,h0 = foothold(k-1)
    support,h = foothold(k)
    front,h1 = foothold(k+1)
    arc = math.sin(math.pi*f)**2
    stride = min(1.,(back-front)/.70)
    moving = mix(back,front,smooth(f))
    high = mix(h0,h1,ramp(f,0,.35 if h>h0 else .46)) + (.12 if h1>h else .09)*arc*stride
    # Invert the rigid leg swing at the ankle. The bottom corner of a pitched
    # boot, not the centre of its sole, is what touches the stone.
    angles,limits = [],[]
    for foot,level in ((moving,high),(support,h)):
        a = math.asin((foot-z)/.75)
        angles.append(a)
        limits.append(level-.75+.75*math.cos(a)+.125*abs(math.sin(a)))
    weight = ramp(q,0,1)*(1-ramp(q,12,13))
    hips = mix(min(h0,h),min(h,h1),ramp(f,0,.80)) + weight*(-.048+.054*arc)
    y = min(hips,*limits)
    lifts = [16*(limit-y) for limit in limits]
    if k%2:
        angles.reverse()
        lifts.reverse()
    return (0.,y,z), angles, lifts, weight, q


def root(t):
    """Feet position and yaw in degrees."""
    if t < 12:
        drift = ramp(t,4,5) * (1-ramp(t,9.88,10.65))
        recoil = sum(ramp(t,k,k+.052)*(1-ramp(t,k+.052,k+.37)) for k in IMPACT)
        # The chest contracts on impact. The feet lag, float up, then settle
        # onto the dais before the first stair reaches its stop.
        shock=ramp(t,9.48,9.56)*(1-ramp(t,9.56,9.72))
        surge=ramp(t,9.56,9.80)
        height=.48+.075*math.sin(t*4.2)-.17*recoil-.17*ramp(t,8.8,9.45)-.09*shock+.72*surge
        return (0.0,drift*height,4.2+.25*surge), 0.0

    if t < 18.5:
        return climb(t)[0], 0.0
    lift = .3 * ramp(t, 24.1, 24.75) * (1 - ramp(t, 25.6, 26.4))
    if t < 29.5:
        return (0.0, 1.8 + lift, TUNE['stand']), 0.0
    # Approach the throne. The eyes lead the shoulders and the hips lag behind.
    yaw=180*ramp(t,31.15,32.82)
    # Three planted strides. Stay in front of the seat throughout the turn.
    u=min(3.,(t-29.5)/.7)
    progress=(int(u)+smooth(u%1))/3
    return (0.0,1.8,mix(TUNE['stand'],-5.72,progress)),yaw

# ---------------------------------------------------------------- body performance
def zero():
    return {p: [0.0, 0.0, 0.0] for p in PARTS}


def add(pose, part, x=0.0, y=0.0, z=0.0, w=1.0):
    pose[part][0] += x * w
    pose[part][1] += y * w
    pose[part][2] += z * w


def gait(pose, phase, lead, w, lift=.95, swing=.42, lean=.1):
    """One stair or flat stride; phase 0..1, lead +1 right leg leads."""
    s = math.sin(math.pi * phase)
    front = -lift * s
    back = .35 * s
    r, l = (front, back) if lead > 0 else (back, front)
    add(pose, 'rightLeg', x=r, w=w)
    add(pose, 'leftLeg', x=l, w=w)
    add(pose, 'rightArm', x=-r * swing, w=w)
    add(pose, 'leftArm', x=-l * swing, w=w)
    add(pose, 'body', x=lean + .04 * s, y=.06 * lead * s, w=w)
    add(pose, 'head', x=-lean * .6, y=-.05 * lead * s, w=w)


def pose(t):
    p = zero()
    breath = math.sin(t * 1.55)
    add(p, 'body', x=.012 * breath)
    add(p, 'rightArm', z=.06 + .015 * breath)
    add(p, 'leftArm', z=-.06 - .015 * breath)
    weight = ramp(t,4,4.65)*(1-ramp(t,9.7,10.7))
    recoil = sum(ramp(t,k,k+.052)*(1-ramp(t,k+.052,k+.37)) for k in IMPACT)
    strain = ramp(t,7.93,8.17)*(1-ramp(t,8.17,8.26))
    release = ramp(t,9.56,9.78)*(1-ramp(t,9.89,10.56))
    add(p,'body',x=.09*weight+.42*strain-.25*recoil-.16*release)
    add(p,'head',x=.43*weight+.17*strain-.67*release-.52*recoil,y=.38*math.sin(4*t)*weight*(1-strain))
    for sign,arm,leg in [(1,'rightArm','rightLeg'),(-1,'leftArm','leftLeg')]:
        add(p,arm,x=-.24*weight-.31*strain+.25*recoil,z=sign*(.36*weight+.36*recoil+1.08*release+.08*math.sin(t*5+sign)*weight))
        add(p,leg,x=sign*.16*weight-.12*strain,z=sign*.095*weight)
    # Right palm receives the five lights. As the left catches up the
    # wrists form a cup, with the rigid vanilla hands kept a sphere apart.
    gather=ramp(t,8.21,8.30)*(1-ramp(t,9.535,9.73))
    join=ramp(t,8.54,8.96)
    close=ramp(t,8.62,9.32)
    for sign,arm in ((1,'rightArm'),(-1,'leftArm')):
        strength=gather*(1 if sign==1 else join)
        x=-1.27+.055*recoil+.032*math.sin(t*4)+.025*close
        y=sign*(mix(.39 if sign==1 else .18,-.196,join*.7+close*.3)+.12*ramp(t,9.41,9.55))
        z=sign*(.105-.085*close)
        p[arm]=[mix(old,new,strength) for old,new in zip(p[arm],(x,y,z))]
    p['head'][1]=mix(p['head'][1],.56*(1-join),gather)
    p['head'][0]=mix(p['head'][0],.35+.27*join-.14*recoil,gather)
    p['body'][0]=mix(p['body'][0],.062+.008*close-.14*recoil,gather)
    # Flex at the waist, recoil and take the weight on one foot. Let the
    # knees and elbows settle a fraction later than the head and shoulders.
    clutch=ramp(t,9.45,9.56)*(1-ramp(t,9.56,9.69))
    landing=ramp(t,10.32,10.66)*(1-ramp(t,10.66,11.19))
    breathe=ramp(t,9.60,9.78)*(1-ramp(t,9.78,10.42))
    add(p,'body',x=.14*clutch-.14*breathe+.23*landing,z=.058*breathe-.05*landing)
    add(p,'head',x=.135*clutch-.27*breathe+.32*landing,y=-.17*breathe+.13*landing)
    for sign,arm,leg in [(1,'rightArm','rightLeg'),(-1,'leftArm','leftLeg')]:
        add(p,arm,x=-.24*clutch+.23*breathe-.39*landing,z=sign*(.16*landing-.11*breathe))
        add(p,leg,x=sign*(.19*breathe+.14*landing)-.14*breathe)
    add(p,'head',x=-.12*ramp(t,10.8,11.42)*(1-ramp(t,12,12.6)))

    # B. the stairway rises: weight shifts back, the right hand starts to lift.
    rise = ramp(t, 10.77, 11.43) * (1 - ramp(t, 11.7, 12.2))
    add(p, 'head', x=-.26 * rise)
    add(p, 'body', x=-.05 * rise)
    add(p, 'rightArm', x=-.28 * rise, z=.08 * rise)
    # C. Shoulder counter-swing and weight transfer follow the planted foot.
    if 12 <= t < 18.5:
        _,legs,_,w,q = climb(t)
        roll = math.sin(q*math.pi)*w
        lean = w*(.064+.075*(1-ramp(q,9,11))+.019*math.cos(2*q*math.pi))
        add(p,'body',x=lean,y=.085*math.cos(q*math.pi)*w,z=.047*roll)
        add(p,'head',x=-lean*.54,y=-.038*roll,z=-.024*roll)
        for side,angle in zip(('right','left'),legs):
            add(p,side+'Leg',x=angle)
            add(p,side+'Arm',x=-.69*angle-.045*w,z=(.093 if side=='right' else -.093)*w)
    # E. before the floating armor: the right hand lifts first towards the light, chin lifts.
    heart = ramp(t, 18.8, 20.0) * (1 - ramp(t, 20.6, 21.3))
    hx, hy, hz = TUNE['heart']
    add(p, 'rightArm', x=hx * heart, y=hy * heart, z=(hz - .06) * heart)
    add(p, 'head', x=-.08 * ramp(t, 18.5, 19.4))
    # F. both hands reach out and rest on the suit's chest; the right leads.
    right = ramp(t, 20.9, 22.1) * (1 - ramp(t, 24.0, 24.35))
    left = ramp(t, 21.4, 22.5) * (1 - ramp(t, 24.0, 24.35))
    tremble = .015 * (1 + math.sin(t * 2.1))
    add(p, 'rightArm', x=TUNE['reach'][0] * right, z=(.1 + tremble) * right)
    add(p, 'leftArm', x=TUNE['reach'][1] * left, z=(-.1 - tremble) * left)
    add(p, 'body', x=.03 * right)
    add(p, 'head', x=.12 * right)
    # G. bestowal: lifted, arms open wide, head thrown back.
    open_ = ramp(t, 24.1, 24.7) * (1 - ramp(t, 25.6, 26.5))
    add(p, 'rightArm', x=-.3 * open_, z=1.25 * open_)
    add(p, 'leftArm', x=-.3 * open_, z=-1.25 * open_)
    add(p, 'head', x=-.5 * open_)
    add(p, 'body', x=-.13 * open_)
    add(p, 'rightLeg', x=.12 * open_, z=.06 * open_)
    add(p, 'leftLeg', x=-.04 * open_, z=-.06 * open_)
    # H. inspecting the armor: right gauntlet, then chest, then a firm stance.
    hand = ramp(t, 26.2, 26.9) * (1 - ramp(t, 27.5, 28.0))
    # Raise first, then bring the gauntlet across, so the arm never passes through the chest.
    across = ramp(t, 26.55, 27.05) * (1 - ramp(t, 27.5, 28.0))
    add(p, 'rightArm', x=-1.45 * hand, y=TUNE['inspect'] * across)
    add(p, 'head', x=.28 * hand, y=-.32 * hand)
    chest = ramp(t, 27.6, 28.2) * (1 - ramp(t, 28.7, 29.3))
    add(p, 'rightArm', x=-.85 * chest, z=.35 * chest)
    add(p, 'leftArm', x=-.85 * chest, z=-.35 * chest)
    add(p, 'head', x=.5 * chest)
    stance = ramp(t, 28.8, 29.4) * (1 - ramp(t, 29.5, 29.9))
    add(p, 'rightArm', z=.18 * stance)
    add(p, 'leftArm', z=-.18 * stance)
    add(p, 'rightLeg', z=.07 * stance)
    add(p, 'leftLeg', z=-.07 * stance)
    add(p, 'head', x=-.1 * stance)
    # I. three strides to the throne, an unhurried turn.
    if 29.5 <= t < 31.6:
        u = (t - 29.5) / .7
        k = int(u)
        gait(p, u - k, 1 if k % 2 == 0 else -1, ramp(t, 29.5, 29.75) * (1 - ramp(t, 31.4, 31.6)),
             lift=.55, swing=.5, lean=.04)
    turn = ramp(t,30.83,31.5)*(1-ramp(t,31.5,32.72))
    add(p,'head',y=-.98*turn,x=.13*turn-.115*ramp(t,32.35,33.75))
    add(p,'body',y=-.15*turn)
    add(p,'head',x=.14*ramp(t,33.82,34.88),y=-.07*ramp(t,33.76,34.72))
    for side,arm in [(1,'rightArm'),(-1,'leftArm')]:
        add(p,arm,z=side*(.14*turn+.23*ramp(t,32.5,33.9)),x=side*.21*turn)
    if 31.6 <= t < 32.82:
        u = (t-31.6)/.61
        gait(p,u%1,1 if u<1 else -1,1,lift=.26,swing=.23,lean=0)

    return p


# ---------------------------------------------------------------- contacts
def boxes(t, lift=(0.0, 0.0), override=None):
    (x, y, z), yaw = root(t)
    p = pose(t)
    if override:
        for part, value in override.items():
            p[part] = list(value)
    return B.pose_boxes((x, y, z), yaw, p, lift, armor=t >= EQUIP)


def bisect(fn, lo, hi, target, steps=40):
    """Solve fn(v) = target for a monotonic fn on [lo, hi]."""
    flo = fn(lo) - target
    for _ in range(steps):
        mid = (lo + hi) / 2
        fm = fn(mid) - target
        if (fm > 0) == (flo > 0):
            lo, flo = mid, fm
        else:
            hi = mid
    return (lo + hi) / 2


def solve_reach():
    """Stand where the leading right hand meets the floating suit's chest, then bring the left to it."""
    def gap(arm):
        return min(c[2] for c in boxes(23.0)[arm].corners()) - B.ARMOR_FRONT
    TUNE['stand'] = bisect(lambda z: (TUNE.__setitem__('stand', z), gap('rightArm'))[1], -4.2, -3.4, CLEAR)
    right = TUNE['reach'][0]
    TUNE['reach'] = (right, bisect(lambda a: (TUNE.__setitem__('reach', (right, a)), gap('leftArm'))[1],
                                   -.8, -1.5, CLEAR))


def solve_heart():
    """Right hand as close to the heart as a rigid arm allows without entering the body."""
    TUNE['heart'] = (0.0, 0.0, .06)
    base = pose(20.0)['rightArm']
    best = None
    for x in np.arange(-1.7, -.2, .05):
        for y in np.arange(-1.3, .31, .05):
            for z in np.arange(-.5, .31, .05):
                arm = (base[0] + x, base[1] + y, base[2] + z)
                b = boxes(20.0, override={'rightArm': arm})
                hand = B.limb(b['rightArm'])
                if B.penetration(hand, b['body']) > .001 or B.penetration(hand, b['head']) > .001:
                    continue
                target = b['body'].center + b['body'].axes @ (np.array([1.5, -2.0, -2.0]) * B.PX)
                d = np.linalg.norm(b['rightArm'].end_face() - target)
                if best is None or d < best[0]:
                    best = (d, x, y, z)
    TUNE['heart'] = (round(best[1], 3), round(best[2], 3), round(best[3] + .06, 3))
    return best[0]


def solve_seat():
    """Seat root against the throne mesh: back on the backrest, thighs on the cushion."""
    def parts(t, names):
        b = boxes(t)
        return [p for n in names for k in (n, n + '.armor') if k in b for p in B.box_samples(b[k])]
    for _ in range(3):
        y, z = TUNE['seat']
        TUNE['seat'] = (y, bisect(lambda v: (TUNE.__setitem__('seat', (y, v)),
                                             B.clearance(parts(35.0, ('body', 'head')), (0, 0, -1), .4))[1],
                                  -7.2, -8.1, CLEAR))
        y, z = TUNE['seat']
        TUNE['seat'] = (bisect(lambda v: (TUNE.__setitem__('seat', (v, z)),
                                          B.clearance(parts(35.0, ('rightLeg', 'leftLeg')), (0, -1, 0)))[1],
                               1.8, 2.3, CLEAR), z)
    # Standing at the seat edge: the back of the legs just clear of the cushion front.
    def edge(v):
        TUNE['front'] = v
        return min(min(B.clearance(pts, (0, 0, -1), .4), B.clearance(pts, (0, -1, 0)))
                   for pts in (parts(t, ('rightLeg', 'leftLeg', 'body')) for t in (32.7, 32.8, 32.9, 32.99)))
    TUNE['front'] = bisect(edge, -6.5, -7.3, .02)


def solve_rest():
    """Right arm (left mirrors it) with the hand lying on the armrest."""
    best = None
    for x in np.arange(-1.6, -.1, .05):
        for z in np.arange(0, 1.21, .05):
            for y in (-.2, 0.0, .2):
                TUNE['rest'] = (x, y, z)
                b = boxes(35.0)
                arm = B.outer(b, 'rightArm')
                hand = [arm.end_face()]
                under = B.clearance(hand, (0, -1, 0))
                if not (0 <= under < .15):
                    continue
                low = B.clearance(B.box_samples(B.sub(arm, 1, 0, 1), 3), (0, -1, 0))
                back = B.clearance(B.box_samples(B.limb(arm), 3), (0, 0, -1), .4)
                if low < 0 or back < 0 or any(B.penetration(B.limb(b['rightArm']), b[k]) > .002 for k in ('body', 'rightLeg')):
                    continue
                score = abs(low - CLEAR) + .02 * abs(x)
                if best is None or score < best[0]:
                    best = (score, x, y, z)
    _, x, y, z = best

    def low(v):
        TUNE['rest'] = (v, y, z)
        return B.clearance(B.box_samples(B.sub(B.outer(boxes(35.0), 'rightArm'), 1, 0, 1), 3), (0, -1, 0))
    TUNE['rest'] = (bisect(low, x + .05, x - .05, CLEAR), y, z)


def solve_inspect():
    """Bring the gauntlet as far across as the arm allows without entering the chest or head."""
    def depth(v):
        TUNE['inspect'] = v
        b = boxes(27.05)
        return max(B.penetration(B.limb(b['rightArm']), b[k]) for k in ('body', 'head'))
    limit = depth(0.0) + .002
    TUNE['inspect'] = bisect(depth, 0.0, -.62, limit) if depth(-.62) > limit else -.62


def solve():
    solve_reach()
    solve_inspect()
    solve_heart()

    print('tuned', {k: tuple(round(float(v), 4) for v in val) if isinstance(val, tuple) else round(float(val), 4)
                    for k, val in TUNE.items()})


def stance(t):
    """(stance leg, swing progress 0..1) during a stride, or None when both feet are planted."""
    def lead(k):
        return 'leftLeg' if k % 2 == 0 else 'rightLeg'
    if 29.5 <= t < 31.6:
        u = (t - 29.5) / .7
        return lead(int(u)), u - int(u)
    if 31.6 <= t < 32.82:
        u=(t-31.6)/.61
        return lead(int(u)),u%1

    return None


def ground(times):
    """Root drop and leg lifts (px) that plant the stance foot and keep the swing foot clear."""
    other = {'rightLeg': 'leftLeg', 'leftLeg': 'rightLeg'}
    drop, lifts = np.zeros(len(times)), np.zeros((len(times), 2))
    for i, t in enumerate(times):
        s = stance(t)
        if s is None:
            continue
        leg, phase = s
        b = boxes(t)
        gap = {k: B.ground_gap(b[k]) for k in ('rightLeg', 'leftLeg')}
        # Weight stays on the stance foot for the first half, then moves to the landing foot.
        w = smooth((phase - .5) / .5)
        drop[i] = -mix(gap[leg], gap[other[leg]], w)
        for j, k in enumerate(('rightLeg', 'leftLeg')):
            lifts[i, j] = max(0.0, -(gap[k] + drop[i]) + .01) * 16
    # Lift a little before a riser is reached and release it smoothly.
    win = int(.1 * RATE)
    held = np.array([lifts[max(0, i - win):i + win + 1].max(0) for i in range(len(times))])
    kernel = np.ones(2 * win + 1) / (2 * win + 1)
    smooth_lift = np.stack([np.convolve(np.pad(held[:, j], win, mode='edge'), kernel, 'valid') for j in range(2)], 1)
    for i,t in enumerate(times):
        if 12 <= t <= 18.5:
            smooth_lift[i] = climb(t)[2]
    return drop, smooth_lift


# ---------------------------------------------------------------- camera
def orbit_shot(t):
    pull=ramp(t,4,4.55)
    push=ramp(t,4.68,5.18)
    a=mix(-.95,.49,pull)-.01*push
    r=6.4+.67*pull+3.33*push
    h=2.9+9.94*pull-5.89*push
    e,l=rel(t,(math.sin(a)*r,h,math.cos(a)*r),(0,1+.33*pull+.19*push,0))
    return e,l,48+11*pull-5*push


def rel(t, eye, look):
    (px, py, pz), _ = root(t)
    return (px + eye[0], py + eye[1], pz + eye[2]), (px + look[0], py + look[1], pz + look[2])


def lerp3(a, b, u):
    return tuple(mix(x, y, u) for x, y in zip(a, b))


SHOTS = []


def shot(t0, t1):
    def deco(fn):
        SHOTS.append((t0, t1, fn))
        return fn
    return deco


@shot(4,5.18)
def s_orbit(t,u):
    return orbit_shot(t)


@shot(5.18,8.0)
def s_summon(t,u):
    # A single banking push over the planet. Stabilise the camera through each impact.
    a=.48+.29*math.sin(u*math.pi*1.68)
    r=mix(10.4,4.6,smooth(u))
    ease=ramp(t,5.18,5.45)
    y=mix(root(t)[0][1],.48,ease)
    return (math.sin(a)*r,y+mix(6.95,3.02,smooth(u)),4.2+math.cos(a)*r),(0,y+mix(1.52,1.12,u),4.2),mix(54,50,u)


@shot(8,12)
def s_trial(t,u):
    # Wide view of the original wheel. Track the five lights across the right
    # shoulder, frame the cupped hands, then orbit into the stair reveal.
    palm=.25*ramp(t,8.21,8.38)+.75*ramp(t,8.40,8.51)
    detail=ramp(t,8.39,8.505)*(1-ramp(t,8.54,8.92))
    join=ramp(t,8.51,8.98)
    hold=ramp(t,8.54,9.24)
    entry=ramp(t,9.29,9.54)
    burst=ramp(t,9.555,9.81)
    arc=ramp(t,9.68,10.95)
    settle=ramp(t,10.58,11.92)
    rootpos=root(t)[0]
    x=.59*palm*(1-join)
    y=rootpos[1]+1.12+.24*palm-.13*entry+.19*burst
    r=6.41-3.86*palm-.68*detail-.12*hold+.44*entry+2.67*burst-1.5*arc-.38*settle
    a=.20-.51*palm+.46*join+.046*entry+.624*burst+1.82*arc+.14*settle
    z=rootpos[2]-.51*palm+.51*entry
    # Lift over the rail, then come down behind the actor, looking up the stairs.
    eye=(x+r*math.sin(a),y+.24+.97*palm-.81*join-.22*hold+.62*entry-.82*burst+1.20*math.sin(math.pi*arc)+.16*arc,z-r*math.cos(a))
    look=(x,y-.12*burst+1.21*settle,z-8.7*settle)
    return eye,look,49-9*palm-4*hold+6*entry+9*burst-settle


@shot(12.0, 15.2)
def s_track(t, u):
    z=climb(t)[0][2]
    level=.36*(t-12)
    return (1.86,level+1.35,z+2.15-.60*smooth(u)),(0,level+.97,z-.12),mix(60,67,smooth(u))


@shot(15.2, 18.6)
def s_hero(t, u):
    z=climb(t)[0][2]
    level=.36*min(5,t-12)
    return (1.90,level+1.62,z-1.94+.45*smooth(u)),(0,level+1.02,z),mix(60,64,smooth(u))


@shot(18.6, 21.0)
def s_shoulder(t, u):
    e, _ = rel(t, lerp3((-1.45, 2.25, 2.5), (-1.25, 2.2, 2.1), u), (0, 0, 0))
    return e, (0, 2.9, -4.55), mix(38, 34, u)


@shot(21.0, 24.1)
def s_hands(t, u):
    return lerp3((2.4, 3.35, -4.95), (2.15, 3.25, -4.7), u), (0, 3.05, -4.2), 40


@shot(24.1, 25.6)
def s_bestow(t, u):
    a = mix(.82, -.86, smooth(u))
    e, l = rel(t, (math.sin(a) * 3.45, mix(.18, .6, u), -math.cos(a) * 3.45), (0, 1.23, 0))
    return e, l, mix(50, 44, u)


@shot(25.6, 27.6)
def s_inspect(t, u):
    e, l = rel(t, lerp3((1.48, 1.62, -2.63), (1.13, 1.59, -2.46), u), (0, 1.42, 0))
    return e, l, mix(40, 36, u)


@shot(27.6, 29.5)
def s_above(t, u):
    e, l = rel(t, lerp3((-1.35, 3.1, 1.85), (-1.15, 2.95, 1.55), u), (.05, 1.2, -.3))
    return e, l, 44


@shot(29.5,31.15)
def s_follow(t,u):
    e,_=rel(t,(-1.48-.47*u,1.42+.14*u,3.8-1.43*u),(0,0,0))
    return e,(0,mix(3.03,3.34,u),mix(-6.35,root(t)[0][2],smooth(u))),mix(45,40,u)


@shot(31.15,35.7)
def s_manifest(t,u):
    # One uninterrupted reverse dolly. While still close, keep the face in
    # the upper third. Tilt up only once there is room above the foot line.
    arc=ramp(t,31.15,33.74)
    pull=ramp(t,32.05,34.52)
    a=mix(.688,0,arc)
    r=3.1-.48*ramp(t,31.15,32.05)+5.68*pull-.38*ramp(t,34.52,35.35)
    z=root(t)[0][2]
    eye=(-r*math.sin(a),3.36-.98*arc+.12*pull,z+r*math.cos(a))
    target=mix(3.34,3.15,arc)
    angle=mix(math.atan2(target-eye[1],r),math.radians(15.65),pull)
    return eye,(0,eye[1]+math.tan(angle)*r,z),mix(40,58,pull)


def camera_frames():
    frames = []
    for t0, t1, fn in SHOTS:
        n = max(2, int(round((t1 - t0) * RATE)) + 1)
        for i in range(n):
            t = t0 + (t1 - t0) * i / (n - 1)
            e, l, f = fn(t, (t - t0) / (t1 - t0))
            frames.append([round(t, 4), *[round(v, 4) for v in e], *[round(v, 4) for v in l], round(f, 3)])
    return frames


def body_frames():
    n = int(round((END - START) * RATE)) + 1
    times = [START + i / RATE for i in range(n)]
    drop, lifts = ground(times)
    out = []
    for i, t in enumerate(times):
        (x, y, z), yaw = root(t)
        p = pose(t)
        out.append([round(t, 4), round(x, 4), round(y + drop[i], 4), round(z, 4), round(yaw, 3),
                    *[round(v, 4) for part in PARTS for v in p[part]], *[round(v, 3) for v in lifts[i]]])
    return out


def cues():
    """Sound cues in story time: [t, sound, volume]. The ascent cue starts with the CG itself."""
    out = [[4,'void',.69],[8,'trial',.86],[9.54,'breakthrough',.92],[10,'stairs',.8],
           [12,'approach',.64],[18.62,'call',.58],[18.82,'heart',.8],[22.1,'touch',.74],
           [24.1,'bestowal',.89],[24.7,'armor',.74],[25.5,'divinity',.63],
           [31.15,'turn',.72],[32.7,'throne',.8],[33.58,'avatar',.85]]
    out += [[round(5+i*.6,4),key,.93] for i,key in enumerate(('water','wood','fire','earth','metal'))]
    for i,k in enumerate([*[12+(n+1)*STEP for n in range(13)],30.2,30.9,31.6,32.21,32.82]):
        out.append([round(k,4),('step','step_l','step_r','step_soft')[i%4],.74 if i<10 and i%2==0 else .54])

    return sorted(out, key=lambda c: c[0])


def build():
    return {'version': 1, 'rate': RATE, 'start': START, 'end': END, 'parts': list(PARTS), 'cues': cues(),
            'body_columns': ['t', 'x', 'y', 'z', 'yaw'] + [f'{p}.{a}' for p in PARTS for a in 'xyz'] + list(LIFTS),
            'camera_columns': ['t', 'eye.x', 'eye.y', 'eye.z', 'look.x', 'look.y', 'look.z', 'fov'],
            'body': body_frames(), 'camera': camera_frames()}


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--preview', action='store_true')
    args = ap.parse_args()
    solve()
    data = build()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(data, separators=(',', ':')) + '\n', encoding='utf8')
    print(OUT.relative_to(ROOT), len(data['body']), 'body frames', len(data['camera']), 'camera frames')
    if args.preview:
        from preview_ascension import contact_sheet
        contact_sheet(data, ROOT / 'tools/gear/out/ascension_sheet.png')
