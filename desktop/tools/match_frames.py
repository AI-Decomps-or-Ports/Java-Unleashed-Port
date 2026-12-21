#!/usr/bin/env python3
"""Compare reference screenshots with the desktop runner's output.

usage: match_frames.py <ref_dir> <shots_dir> [<frames_dir>]

For every <name>-original.png in ref_dir (play.sh's FreeJ2ME screenshots of the original jar), prints
how many pixels differ from <shots_dir>/<name>.png (the runner's screenshot at the same script time)
and, if frames_dir is given (the runner's --frames dump), the closest of all dumped frames. A best
frame with 0 differing pixels means the shim drew exactly what FreeJ2ME drew; a difference only at
the same time means the two runs were at different moments (timing).
Needs Pillow and numpy. Screenshots are game data: keep them outside the repository.
"""
import glob
import os
import sys

import numpy as np
from PIL import Image


def load(path):
    return np.asarray(Image.open(path).convert('RGB'), dtype=np.int16)


def diff(a, b):
    if a.shape != b.shape:
        return -2
    return int(np.any(a != b, axis=2).sum())


def main():
    ref_dir, shots_dir = sys.argv[1], sys.argv[2]
    frames_dir = sys.argv[3] if len(sys.argv) > 3 else None
    frames = []
    if frames_dir:
        frames = [(os.path.basename(f), load(f)) for f in sorted(glob.glob(os.path.join(frames_dir, '*.png')))]
    for ref_path in sorted(glob.glob(os.path.join(ref_dir, '*-original.png'))):
        name = os.path.basename(ref_path)[:-len('-original.png')]
        ref = load(ref_path)
        shot = os.path.join(shots_dir, name + '.png')
        same = diff(load(shot), ref) if os.path.exists(shot) else -1
        line = f'{name:8s} same time: {same:6d} px differ'
        if frames:
            best_name, best = min(frames, key=lambda f: diff(f[1], ref) if diff(f[1], ref) >= 0 else 1 << 30)
            line += f'   closest frame {best_name}: {diff(best, ref)} px differ'
        print(line)


if __name__ == '__main__':
    main()
