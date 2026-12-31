"""Rebuild the in-game kick curves from the ACCAD Male2_bvh.zip archive.

Run with the archive path as the sole argument. The baked track is checked in
so game builds need no download. See DRAGON_SOUL_MOTION_CREDITS.md.
"""
import io
import json
from pathlib import Path
import sys
import zipfile

import numpy as np
from scipy.interpolate import PchipInterpolator
from scipy.spatial.transform import Rotation


def positions(archive, name):
    """BVH forward kinematics in the source Z-X-Y channel order."""
    hierarchy, data = archive.read(name).decode("ascii").split("MOTION")
    samples = np.loadtxt(io.StringIO(data.strip()), skiprows=2)
    positions, rotations, stack = {}, {}, []
    cursor = 3
    for line in hierarchy.splitlines():
        row = line.split()
        if not row:
            continue
        if row[0] in ("ROOT", "JOINT", "End"):
            joint = row[1]
        elif row[0] == "{":
            stack.append(joint)
        elif row[0] == "}":
            stack.pop()
        elif row[0] == "OFFSET":
            delta = np.array(row[1:], float)
        elif row[0] == "CHANNELS":
            if row[-3:] != ["Zrotation", "Xrotation", "Yrotation"]:
                raise ValueError("Unexpected BVH channel order")
            rotation = Rotation.from_euler("ZXY", samples[:, cursor:cursor+3], degrees=True)
            cursor += 3
            if len(stack) == 1:
                positions[joint] = samples[:, :3]
                rotations[joint] = rotation
            else:
                parent = stack[-2]
                positions[joint] = positions[parent] + rotations[parent].apply(delta)
                rotations[joint] = rotations[parent] * rotation
    return positions


def orientation(axis):
    return np.degrees(np.unwrap(np.arctan2(axis[:, 2], axis[:, 0])))


def angle(a, b):
    def unit(x):
        return x / np.linalg.norm(x, axis=-1, keepdims=True)
    return np.degrees(np.arccos(np.clip((unit(a) * unit(b)).sum(axis=-1), -1, 1)))


def knee(p):
    return angle(p["LeftLeg"] - p["LeftUpLeg"], p["LeftFoot"] - p["LeftLeg"])


def sample(values, frames):
    return PchipInterpolator(np.arange(len(values)), values)(frames)


def convert(spin, side):
    # Zero-based 30 Hz source frames. Stretch the contact over four game ticks
    # and keep the off-leg airborne instead of planting the performer's foot.
    ticks = np.arange(25)
    spin_time = PchipInterpolator([0,2,5,7,9,10,11,12,16,18,20,22,24],
                                  [11,16,23,28,32,34,35,37,37,39,43,48,54])(ticks)
    side_time = PchipInterpolator([0,5,7,9,10,11,12,16,18,20,22,24],
                                  [10,21,25,29,30,31.5,33,33,37,42,48,54])(ticks)
    hips = -orientation(spin["LeftUpLeg"] - spin["RightUpLeg"])
    shoulders = -orientation(spin["LeftArm"] - spin["RightArm"])
    # Convert the offset fighting stance to a forward guard. Stop the pelvis
    # first while the folded knee still carries the shoulder's angular lead.
    yaw = np.interp(sample(hips, spin_time), hips[[11,16,23,28,32,34,35,37,43,54]],
                    [0,5,90,188,246,266,270,270,286,360])
    yaw[:3] = [0,-5,-8]
    yaw[3:6] += [-7,-3,0]
    yaw[16:] = np.interp(sample(hips, spin_time[16:]), hips[[37,39,43,48,54]],
                         [270,271,286,325,358])
    lead = sample(shoulders-hips,spin_time)
    lean = sample(angle(spin["Neck"]-spin["Hips"], np.array([0,1,0])),spin_time)
    # Retain the G4 fold on entry, transition to the lateral G1 extension,
    # then use G1's controlled recoil. Remove the bent-knee capture bias.
    b = knee(side)
    lateral = np.clip((sample(b, side_time)-b[33])/(b[29]-b[33]),0,1)
    rotary = np.clip(sample(knee(spin),spin_time), 3, 104)
    weight = np.interp(ticks,[8,10,12,16,20,22],[0,.32,1,1,.92,0])
    fold = rotary*(1-weight)+(1.5+102*lateral)*weight
    raise_angle = sample(angle(side["LeftLeg"]-side["LeftUpLeg"],np.array([0,-1,0])),side_time)
    return dict(turn=yaw, lead=lead, lean=lean, knee=fold, lift=raise_angle)


if __name__ == "__main__":
    with zipfile.ZipFile(sys.argv[1]) as archive:
        result = convert(positions(archive, "Male2_G4_SpinningBackKick.bvh"),
                         positions(archive, "Male2_G1_SidekickLeadingLeft.bvh"))
    track = {name: values.round(4).tolist() for name,values in result.items()}
    Path(__file__).with_name("side_kick.json").write_text(json.dumps(track, indent=2)+"\n", encoding="utf8")
