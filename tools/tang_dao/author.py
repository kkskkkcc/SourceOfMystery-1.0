"""Author the first-person Tang Dao clips and write first_person/tang_dao.json.

python tools/tang_dao/author.py path/to/delta-heishang-0.1.5-forge-1.20.1.jar
Keys are written in view terms for a right-handed player: where the main fist is, where the
tip points, and which way the edge faces. Forearm vectors guide the shoulder-to-fist
direction in view space through the reach, the cut, and recovery.
Run report.py afterwards for the frame-by-frame checks.
"""
import json
import math
import re
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import rig as R  # noqa: E402

TAN = math.tan(math.radians(35))
ASPECT = 854 / 480
RIG = dict(blade_scale=1.70, third_person_scale=2.0, guard=0.03, fist_front=0.25, tip=1.825, scabbard_mouth=0.12,
           scabbard_drop=[-0.25, -0.9, 0.25])


def at(sx, sy, depth):
    """View point from screen coordinates (-1..1, y up) and depth in blocks."""
    return np.array([sx * depth * TAN * ASPECT, sy * depth * TAN, -depth])


# Free arm resting out of view under the left of the screen; its arm rises from below.
OFF_REST = at(-.55, -1.85, .75)
OFF_FROM = np.array([-.45, -1.6, -.35])
LOW_ARM = (-.46, .83, -.30)
WIDE_ARM = (-.87, .40, -.47)
PULL_ARM = (-.23, .99, -.88)
HIGH_ARM = (-.62, .72, -.32)


def key(t, hand, tip=None, edge=(0, 0, -1), blade=None, *, forearm=LOW_ARM, off_hand=OFF_REST, off_from=OFF_FROM,
        off_roll=0.0, reach=0.0, along=0.12, travel=1.0, drop=1.0, main_hand=None):
    hand = np.asarray(hand, float)
    b = R.unit(np.asarray(blade, float) if blade is not None else np.asarray(tip, float) - hand)
    r = lambda xs: [round(float(x), 4) for x in xs]
    result = {'t': t, 'hand': r(hand), 'blade': r(b), 'edge': r(edge), 'dev': 0, 'forearm': r(R.unit(forearm)),
              'off_hand': r(off_hand), 'off_from': r(off_from), 'off_roll': off_roll,
              'reach': reach, 'along': along, 'travel': travel, 'drop': drop}
    if main_hand is not None:
        result['hand_offset'] = r(np.asarray(main_hand) - hand)
    return result


def clips():
    out = {}
    K = key
    # ------------------------------------------------------------ guards
    # Pitch the forearm forward by 60 degrees around camera X, keeping the fist on the grip.
    ready = dict(hand=at(.46, -.78, 1.04), blade=(.453, .702, -.55), edge=(-.46, -.22, -.86),
                 forearm=(.10, .12591, -.97808))
    # The sheathed weapon stays in the left hand. The right fist rests separately.
    h0 = at(-.30, -.49, 1.18)
    b = R.unit(at(-1.01, -.77, 1.64) - h0)
    sheath_edge = (.1, 1, .2)
    hold = dict(off_from=np.array([-1.90, -1.35, -.59]))
    seated = dict(hand=h0, blade=b, edge=sheath_edge, forearm=PULL_ARM, reach=1, along=.76, travel=0, drop=0, **hold)
    # Vanilla empty-hand coordinates at rest, also the first and last animated fist.
    sheathed = dict(seated, main_hand=(.6938, -.5378, -1.0362), forearm=(.3336, .4698, -.8173))
    out['ready'] = {'keys': [K(0, **ready)]}
    out['sheathed'] = {'keys': [K(0, **sheathed)]}

    # Lift the partially open sheath, slide the exposed steel home, then let go.
    # Both props receive the same offset until they seat, so their axes stay aligned.
    def seat_slide(t, exposed, drop):
        offset = np.asarray(RIG['scabbard_drop']) * drop
        return K(t, h0 - exposed * b + offset, blade=b, edge=sheath_edge,
                 forearm=PULL_ARM, reach=1, along=.76, travel=0, drop=drop, **hold)

    out['equip'] = {'scabbard_anchor': 13, 'reach_to': 'scabbard', 'keys': [
        seat_slide(0, .49, .54),
        seat_slide(2, .49, .25),
        seat_slide(4, .45, .06),
        seat_slide(6, .26, 0),
        seat_slide(8, 0, 0),
        K(9, **seated),
        K(13, **sheathed)]}

    # Wide rising draw. The left hand draws the sheath away while the right hand
    # clears the blade. The edge then cuts from the lower left through to the upper right.
    out['draw'] = {'impact': 5, 'chain': 9, 'scabbard_anchor': 0, 'reach_to': 'scabbard', 'keys': [
        K(0, **sheathed),
        K(1.55, **seated),
        K(2.65, h0 - .55 * b, blade=b, edge=sheath_edge, forearm=PULL_ARM,
          reach=1, along=.76, travel=.326, drop=0, **hold),
        K(3.50, h0 - 1.02 * b, blade=b, edge=sheath_edge, forearm=PULL_ARM,
          reach=1, along=.76, travel=.668, drop=0, **hold),
        K(4.12, at(.40, -.77, .97), tip=at(-1.20, -.58, 1.82), edge=(.81, .55, -.04),
          forearm=HIGH_ARM, reach=.82, along=.76, travel=.65, drop=.36, **hold),
        K(5, at(.56, -.52, 1.03), tip=at(0, 0, 2.02), edge=(.83, .55, -.03), travel=.78, drop=.84),
        K(5.78, at(.94, -.02, .97), tip=at(1.45, .75, 1.52), edge=(.45, .71, .54), forearm=WIDE_ARM),
        K(7, at(1.31, .30, .83), tip=at(2.15, 1.30, 1.12), edge=(.10, .74, .66), forearm=WIDE_ARM),
        K(8.4, at(1.37, -.17, .87), tip=at(2.14, .52, 1.27), edge=(.21, -.6, .80), forearm=WIDE_ARM),
        K(11, at(.92, -.89, .93), tip=at(.75, .26, 1.91), edge=(.38, -.1, -.92)),
        K(15, **ready)]}

    # Descending diagonal: wind up above the right shoulder, release through centre,
    # and carry the weight beyond the opposite lower corner before returning.
    out['diagonal'] = {'impact': 5, 'chain': 9, 'keys': [
        K(0, **ready),
        K(1.5, at(.87, -.17, .91), tip=at(1.20, 1.33, 1.35), edge=(-.32, .42, -.86), forearm=HIGH_ARM),
        K(3.2, at(1.08, .58, .86), tip=at(1.55, 1.56, 1.33), edge=(-.64, -.42, -.63), forearm=WIDE_ARM),
        K(4.10, at(.81, .25, .91), tip=at(.96, .94, 2.0), edge=(-.82, -.56, -.05), forearm=(-.80, .68, -.57)),
        K(5, at(.34, -.48, 1.07), tip=at(0, .02, 2.15), edge=(-.77, -.64, -.01), forearm=(-.42, .94, -.52)),
        K(5.75, at(-.16, -.83, 1.01), tip=at(-1.04, -.52, 1.84), edge=(-.72, -.68, .06)),
        K(7, at(-.70, -1.26, .94), tip=at(-2.07, -1.42, 1.32), edge=(-.37, -.78, .51)),
        K(8.8, at(-.58, -1.45, .91), tip=at(-1.62, -1.68, 1.4), edge=(.12, -.73, -.68)),
        K(11.5, at(.19, -1.12, .98), tip=at(-.10, .25, 2.1), edge=(-.13, -.23, -1)),
        K(15, **ready)]}

    # An upward return cut starts well below the left corner and ends above the right.
    out['rising'] = {'impact': 5, 'chain': 9, 'keys': [
        K(0, **ready),
        K(.75, (.478, -.656, -.972), blade=(-.495, .652, -.574), edge=(.508, -.319, -.800)),
        K(1.5, at(.18, -1.24, .89), tip=at(-.95, -.88, 1.48), edge=(.22, .78, -.6)),
        K(3.0, at(-.63, -1.24, .93), tip=at(-1.54, -1.14, 1.55), edge=(.53, .83, -.14)),
        K(4.1, at(-.28, -.94, .95), tip=at(-.80, -.61, 1.98), edge=(.65, .74, -.17)),
        K(5, at(.22, -.60, 1.03), tip=at(0, 0, 2.15), edge=(.67, .74, .02)),
        K(5.75, at(.71, -.17, 1.00), tip=at(.95, .85, 1.61), edge=(.64, .71, .28), forearm=(-.79, .74, -.55)),
        K(7, at(1.27, .46, .84), tip=at(1.65, 1.66, 1.12), edge=(.46, .60, .65), forearm=WIDE_ARM),
        K(8.8, at(1.18, .15, .90), tip=at(1.53, 1.40, 1.59), edge=(.68, -.2, .70), forearm=WIDE_ARM),
        K(11.2, at(.80, -.67, .99), tip=at(.53, .67, 2.15), edge=(.24, -.20, -1)),
        K(15, **ready)]}

    # The overhead cut briefly shows the left fist as a counterweight. The blade and
    # main wrist climb above frame, come forward, then follow through under the screen.
    out['overhead'] = {'impact': 7, 'chain': 10, 'keys': [
        K(0, **ready),
        K(2.1, at(.84, .12, .90), blade=(.12, .87, .48), edge=(-.09, .22, -.98), forearm=HIGH_ARM,
          off_hand=at(-.40, -1.02, .87)),
        K(3.65, at(.99, .78, .86), blade=(.10, .70, .71), edge=(-.10, .61, -.78), forearm=WIDE_ARM,
          off_hand=at(-.48, -.86, .90)),
        K(5.3, at(.68, .48, .96), tip=at(.32, 1.70, 1.45), edge=(-.12, -.8, -.58), forearm=WIDE_ARM,
          off_hand=at(-.49, -1.14, .80)),
        K(6.25, at(.57, -.24, 1.03), tip=at(.15, .82, 1.96), edge=(0, -.86, -.45), forearm=(-.72, 1.05, -1.05)),
        K(7, at(.16, -.67, 1.05), tip=at(0, 0, 2.18), edge=(-.20, -.97, 0), forearm=(-.37, .90, -.60)),
        K(7.82, at(-.01, -1.19, 1.02), tip=at(-.17, -1, 1.98), edge=(-.18, -.88, .38)),
        K(9.3, at(.10, -1.65, .94), tip=at(-.12, -2.25, 1.65), edge=(-.12, -.59, .79)),
        K(12.4, at(.45, -1.28, .98), tip=at(.16, .22, 2.05), edge=(.05, -.58, -.82)),
        K(17, **ready)]}

    # ------------------------------------------------------------ sheathe
    end = 14
    out['sheathe'] = {'scabbard_anchor': end, 'reach_to': 'scabbard', 'keys': [
        K(0, **ready),
        # Turn the edge clear of the blade axis while the tip comes left to meet the sheath.
        K(2, (.577, -.384, -.987), blade=(-.547, .547, -.633), edge=(-.767, -.025, .641),
          forearm=(-.341, .793, -.449), off_from=(-1.054, -1.496, -.45),
          reach=.192, along=.387, travel=.876, drop=.763),
        K(4, h0 - 1.02 * b + [.04, 0, 0], blade=b, edge=sheath_edge,
          forearm=PULL_ARM, reach=.55, along=.76, travel=.72, drop=.36, **hold),
        K(6, h0 - 1.02 * b, blade=b, edge=sheath_edge,
          forearm=PULL_ARM, reach=1, along=.76, travel=.658, drop=0, **hold),
        K(8, h0 - .56 * b, blade=b, edge=sheath_edge,
          forearm=PULL_ARM, reach=1, along=.76, travel=.309, drop=0, **hold),
        K(11, **seated),
        K(end, **sheathed)]}

    # ------------------------------------------------------------ inspect: show the flat, wipe, turn, flick
    face = dict(hand=at(.50, -.70, .80), tip=at(-.55, -.25, 1.35), edge=(0, -1, .15))
    wipe = dict(off_from=np.array([-.35, -1.4, -.5]))
    out['inspect'] = {'reach_to': 'blade', 'keys': [
        K(0, **ready),
        K(8, **face, reach=0, along=.25, **wipe),
        K(12, **face, reach=1, along=.25, **wipe),
        K(24, **face, reach=1, along=.95, **wipe),
        K(28, **face, reach=0, along=.95, **wipe),
        K(34, at(.50, -.70, .85), tip=at(-.25, .48, 1.5), edge=(-.2, .1, 1)),
        K(42, at(.50, -.70, .85), tip=at(-.25, .48, 1.5), edge=(-.2, .1, 1)),
        K(44, at(.62, -.80, .92), tip=at(.55, .20, 2.0), edge=(.5, .6, -.6)),
        K(46, at(.72, -1.19, 1.02), tip=at(.95, -.62, 2.0), edge=(.6, -.7, 0)),
        K(54, **ready)]}
    return out


FRAMES_PER_TICK = 3


def bake(clip):
    """Write a complete pose at every 1/60 second of a 20 TPS animation."""
    keys = clip['keys']
    if len(keys) == 1:
        return clip
    times = [key['t'] for key in keys]
    values = [R.key_vector(key) for key in keys]
    frames = [R.sample(times, values, i / FRAMES_PER_TICK).round(5).tolist()
              for i in range(round(times[-1] * FRAMES_PER_TICK) + 1)]
    return {**{name: value for name, value in clip.items() if name != 'keys'},
            'frames_per_tick': FRAMES_PER_TICK, 'frames': frames}


def main():
    data = {'version': 1, 'rig': RIG, 'combo': ['diagonal', 'rising', 'overhead'],
            'clips': {name: bake(clip) for name, clip in clips().items()}}
    if len(sys.argv) != 2:
        raise SystemExit('Pass the supplied 0.1.5 motion JAR to rebuild the actions.')
    from heishang_motion import retarget
    from sword_flow import choreograph
    data = choreograph(retarget(data, sys.argv[1]))
    # One JSON row per baked frame, for inspecting individual poses in a diff.
    text = json.dumps(data, indent=1, ensure_ascii=False)
    text = re.sub(r'(?m)^( +)\[\n((?: +[-.\d]+,?\n){27}) +\]',
                  lambda m: m[1] + '[' + ' '.join(m[2].split()) + ']', text)
    R.CLIPS.write_text(text + '\n', encoding='utf8')
    print('wrote', R.CLIPS)


if __name__ == '__main__':
    main()
