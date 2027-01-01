"""Original five-sword choreography. Times are game ticks; +X right, +Y up, -Z forward.
Each key is time, grip XYZ, bearing, elevation, edge roll. Keep rotations unwrapped.
"""
import numpy as np
from scipy.interpolate import CubicSpline, PchipInterpolator
import rig as R
from heishang_motion import unit, smooth

RATE = 6
REST = (.596,-.568,-1.04,39.47,44.57,-155.22)
CLOSED = (-.441,-.4049,-1.18,-74.17,-15.87,100.2)
# Each impact aligns the cutting edge with its instantaneous tangent. The hand
# crosses before the tip, brakes first, and winds back by a different path.
TRACKS = {
 'draw': [
 (0,*CLOSED),(1.6,-.36,-.445,-1.10,-72,-19,86),(2.6,-.16,-.51,-1.04,-76,-22,62),
 (3.45,.20,-.53,-1.03,-82,-26,45),(4.2,.38,-.43,-1.13,-61,-13,35),
 (5,.46,-.28,-1.27,-14,8.4,30),(6,.72,-.12,-1.10,40,34,28),
 (7.6,.79,-.165,-1.10,59,40,17),(9.5,.81,-.23,-1.08,63,38,-9),
 (12,.79,-.32,-1.09,54,22,-53),(15,.76,-.54,-.95,42,8,-98),
 (19,.52,-.62,-1.08,15,23,-144),(24,.58,-.55,-1.04,37,46,-157),(29,*REST)],
 'return_cut': [
 (0,*REST),(1.8,.78,-.32,-1.11,59,29,-95),(3,.80,-.19,-1.15,70,44,-117),
 (3.85,.72,-.16,-1.04,57,44,-129),(5,.115,-.405,-1.29,-3.5,12.3,-139),
 (6.25,-.33,-.49,-1.21,-55,-24,-143),(8,-.47,-.51,-1.13,-78,-24,-145),
 (10,-.42,-.46,-1.09,-80,-14,-139),(14,.05,-.44,-1.12,-57,4,-121),
 (17,.36,-.49,-1.08,-33,19,-97),(20,.54,-.42,-1.04,-12,39,-112),
 (23,.68,-.53,-1,36,50,-153),(27,.59,-.58,-1.04,41,44,-156),(31,*REST)],
 'diagonal': [
 (0,*REST),(1.6,.78,-.46,-.89,62,32,-165),(3,.78,-.25,-1.10,79,16,-179),
 (3.9,.76,-.29,-1.05,57,16,-175),(5,.04,-.30,-1.30,-1.2,9.2,-171),
 (6.2,-.48,-.29,-1.19,-62,1,-171),(7.6,-.55,-.26,-1.13,-84,2,-165),
 (9,-.52,-.25,-1.09,-86,5,-150),(11,-.41,-.33,-1.07,-79,7,-117),
 (14,.01,-.47,-1.12,-49,3,-78),(17,.38,-.62,-1.12,-21,19,-100),
 (21,.61,-.48,-1.01,30,48,-149),(25,.6,-.57,-1.04,41,44,-157),(28,*REST)],
 'rising': [
 (0,*REST),(1.25,.17,-.53,-1.1,-4,20,-104),(2.55,-.25,-.42,-1.10,-60,-2,-28),
 (3.4,-.32,-.42,-1.14,-78,-15,22),(4.1,-.18,-.45,-1.17,-57,-15,36),
 (5,.285,-.37,-1.28,-8.8,11.2,39),(6,.68,-.12,-1.03,43,46,37),
 (7.5,.73,-.03,-1.04,66,59,18),(9,.72,-.025,-1,68,63,-5),
 (12,.69,-.12,-.80,64,58,-45),(16,.78,-.45,-.89,49,22,-107),
 (19,.66,-.61,-1.01,24,17,-137),(23,.56,-.58,-1.07,30,39,-151),
 (27,.59,-.56,-1.04,40,46,-156),(30,*REST)],
 'overhead': [
 (0,*REST),(1.8,.38,-.26,-1.05,26,57,-107),(3.5,0,-.08,-1.09,0,72,-75),
 (4.65,0,-.015,-1.13,0,89,-70),(5.35,0,-.035,-1.17,0,84,-73),
 (6.1,0,-.18,-1.30,0,52,-78),(7,0,-.445,-1.38,0,13,-74),
 (7.9,0,-.555,-1.31,0,1,-61),(9.25,0,-.57,-1.21,0,-2,-44),
 (11,0,-.55,-1.18,0,-.5,-39),(14,0,-.525,-1.16,0,1.5,-42),
 (17,0,-.49,-1.17,0,5,-57),(20,.13,-.46,-1.17,0,17,-79),
 (24,.44,-.42,-1.09,8,31,-106),(28,.68,-.52,-1.02,37,42,-145),
 (32,.66,-.60,-1.02,47,37,-163),(36,.58,-.56,-1.06,37,45,-154),(40,*REST)],
 # Present the broad face, turn through the edge, draw the guard close, cast out.
 'inspect': [
 (0,*REST),(5,.72,-.62,-.97,56,28,-163),(10,.67,-.41,-1.03,18,50,-133),
 (16,.54,-.24,-1.07,-48,30,-97),(23,.67,-.25,-1.15,-73,14,-82),
 (35,.82,-.22,-1.23,-75,12,-71),(41,.81,-.21,-1.20,-73,10,-53),
 (47,.68,-.22,-1.06,-65,9,-6),(53,.60,-.28,-1.01,-62,12,54),
 (61,.65,-.32,-1.09,-59,18,83),(72,.51,-.34,-1.05,-51,22,78),
 (80,.32,-.36,-.91,-48,29,63),(85,.34,-.31,-.92,-53,32,41),
 (91,.59,-.26,-1.05,-46,26,-32),(96,.68,-.42,-1.11,-12,8,-105),
 (99,.76,-.62,-1.03,47,3,-148),(102,.78,-.63,-.96,66,16,-166),
 (108,.60,-.54,-1.05,36,46,-153),(114,*REST)],
 # The sheath is locked to the sword axis until its mouth has cleared the tip.
 'inspect_turn': [
 (0,*REST),(5,.76,-.53,-.92,60,42,-150),(11,.73,-.29,-1.03,9,54,-124),
 (17,.63,-.19,-1.04,-56,25,-97),(23,.77,-.20,-1.09,-74,5,-84),
 (31,.92,-.25,-1.18,-78,-3,-90),(38,.72,-.30,-1.22,-78,-5,-91),
 (44,.29,-.32,-1.17,-76,-5,-94),(49,.14,-.34,-1.13,-74,-7,-96),
 (53,.07,-.35,-1.12,-73,-8,-96),(61,.09,-.30,-1.09,-70,-5,-91),
 (69,.22,-.25,-1.06,-67,4,-80),(74,.45,-.24,-1.12,-69,6,-84),
 (81,.49,-.22,-1.15,-71,7,-90),(85,.43,-.26,-1.12,-74,2,-95),
 (88,.78,-.32,-1.13,-75,-6,-89),(91,1.01,-.33,-1.02,-73,-11,-72),
 (94,.87,-.25,-1.10,-46,-6,-48),(98,.69,-.32,-1.15,11,20,-20),
 (102,.81,-.33,-.91,62,47,-32),(107,.84,-.34,-.86,71,52,-59),
 (113,.64,-.40,-1.03,35,44,-130),(119,.55,-.56,-1.09,24,34,-153),
 (125,.60,-.57,-1.04,40,45,-157),(130,*REST)]
}


def choreograph(data):
    clips = data['clips']
    ready, closed = (R.key_vector(clips[n]['keys'][0]) for n in ('ready','sheathed'))
    rig = R.Rig(data)
    for name, keys in TRACKS.items():
        t = np.arange(keys[-1][0]*RATE+1)/RATE
        def curve(rows, shape=False):
            p = np.asarray(rows)
            if shape:
                return PchipInterpolator(p[:,0],p[:,1:])(t)
            return CubicSpline(p[:,0],p[:,1:],bc_type='clamped')(t)
        def ease(a,b):
            return smooth((t-a)/(b-a))[:,None]
        def lerp(a,b,w):
            return a+(b-a)*w
        row = np.tile(ready,(len(t),1))
        motion = curve(keys)
        if name=='overhead':
            # Keep the hilt and point in the camera's sagittal plane. A spline
            # alone leaks the preceding rising slash into the downward stroke.
            center = ease(0,3.5)*ease(20,17)
            motion[:,[0,3]] *= 1-center
        h = row[:,:3] = motion[:,:3]
        yaw,pitch,roll = np.radians(motion[:,3:]).T
        sin,cos = np.sin,np.cos
        blade = np.column_stack((sin(yaw)*cos(pitch),sin(pitch),-cos(yaw)*cos(pitch)))
        east = np.column_stack((cos(yaw),0*yaw,sin(yaw)))
        edge = east*cos(roll[:,None])+np.cross(east,blade)*sin(roll[:,None])
        row[:,3:6],row[:,6:9] = blade,edge
        # Carry the left fist with the pommel through the heavy cut. Otherwise
        # counterbalance the right shoulder without crossing the cutting plane.
        end = t[-1]
        start = closed if name=='draw' else ready
        w = ease(0,2 if name=='draw' else 4)*ease(end,end-5)
        off = np.tile(ready[10:13],(len(t),1))
        if name=='overhead':
            # Seat both fists on the common wrap of all five hilts. Keep the
            # rear fist on the live blade axis through impact and the low stop.
            grip = ease(.15,3.25)*ease(19,14)
            front = .109
            rear = -.237
            row[:,21:24] = front*blade*grip
            row[:,17:18] = grip
            row[:,18:19] = rear - (rig.fist_front - rig.guard*rig.scale)
            # The hand follows this path when chaining into or out of the cut.
            off = lerp(off,h+rear*blade,grip)
        elif name=='inspect':
            support = h + .39*blade + [0,-.22,.04]
            off = lerp(off,support,ease(9,22)*ease(39,26))
        else:
            off += w*np.column_stack((-.17-.12*h[:,0],.09-.08*h[:,1],-.11+.09*h[:,0]))
        row[:,13:16] = lerp(start[13:16],np.array([-.86,-1.13,.10]),w)
        if name=='overhead':
            # Keep the elbows apart below the centerline of the grip.
            row[:,13:16] = lerp(row[:,13:16],np.array([-.94,-1.24,.24]),grip*ease(5.5,9))
        row[:,16:17] = 12*w
        # For a seated sword the left knuckles stay fixed on the moving throat.
        # Ease the scabbard offscreen before hiding it, no mid-screen visibility cut.
        if name in ('draw','inspect_turn'):
            slide = curve([(0,0),(1.9,0),(2.5,.14),(3.15,.99),(3.85,3.34),(end,3.34)] if name=='draw'
                          else [(0,3.34),(26,3.34),(34,1.66),(44,.36),(49,.16),(53,0),
                                (68,0),(74,.32),(81,.37),(85,.23),(91,2.6),(92,3.34),(end,3.34)],True)
            weight = ease(3.95,3.27) if name=='draw' else ease(26,32)*ease(92,90)
            row[:,17:18] = weight
            row[:,18:19] = .76-.31*ease(0,2.5) if name=='draw' else .43
            row[:,19:21] = (slide>=3.33)
            catch = h+blade*(rig.fist_front+rig.scale*(rig.mouth-rig.guard)+slide+row[:,18:19])
            off = lerp(off,catch,weight)
            if name=='inspect_turn':
                # The left hand is already baked against the moving throat.
                # Avoid a second reach blend when entering or releasing.
                row[:,17:18] = 0
            if name=='draw':
                row[:,21:24] = closed[21:24]*ease(1.88,0)
                row[:,13:16] = lerp(row[:,13:16],ready[13:16],ease(5,10))
        else:
            slide = np.zeros((len(t),1))
        row[:,10:13] = off
        axis = unit(h+row[:,21:24]-[.79,-.99,.10])
        if name=='overhead':
            axis = lerp(axis, unit(h+row[:,21:24]-[.94,-1.24,.24]), grip)
        row[:,24:] = unit(lerp(lerp(start[24:],axis,ease(0,2)),ready[24:],ease(end-5,end)))
        row[0],row[-1] = start,ready
        sheath = row.copy()
        sheath[:,:3] += slide*blade
        for suffix,frames in [('',row),('_sheath',sheath)]:
            clip = clips[name+suffix]
            if name=='overhead' and not suffix:
                clip['reach_to'] = 'blade'
            clip.update(frames_per_tick=RATE,frames=frames.round(6).tolist())
    return data
