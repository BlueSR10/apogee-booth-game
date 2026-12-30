"""Writes English captions (SRT) for the demo video from the narration text and the scene timeline.
usage: python3 tools/video/srt.py <work-dir> <output.srt>"""
import json, re, sys

work, out = sys.argv[1], sys.argv[2]
text = json.load(open('docs/video/narration.json'))
timing = json.load(open(f'{work}/timing.json'))['narration']
timeline = {e['scene']: e for e in json.load(open(f'{work}/timeline.json'))}


def stamp(t):
    ms = int(round(t * 1000))
    return f'{ms // 3600000:02d}:{ms // 60000 % 60:02d}:{ms // 1000 % 60:02d},{ms % 1000:03d}'


rows = []
for scene, line in text.items():
    start = timeline[scene]['start'] + (3.0 if scene == 's3-round' else 0.5)
    dur = timing[scene]
    sentences = re.split(r'(?<=[.!?])\s+', line.strip())
    words = [len(s.split()) for s in sentences]
    total = sum(words)
    t = start
    for s, w in zip(sentences, words):
        d = dur * w / total
        rows.append((t, t + d, s))
        t += d
with open(out, 'w') as f:
    for i, (a, b, s) in enumerate(rows, 1):
        f.write(f'{i}\n{stamp(a)} --> {stamp(b)}\n{s}\n\n')
print(len(rows), 'caption lines')
