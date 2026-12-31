"""Synthesizes the narration with Piper (voice "joe", dataset license CC0, see NOTICE) and derives scene durations.
Usage: <piper venv python> tools/video/tts.py <work-dir> <piper-dir>
Writes <work-dir>/narr/<scene>.wav and <work-dir>/timing.json (seconds per scene)."""
import json, subprocess, sys, wave, os, math

work, piper_dir = sys.argv[1], sys.argv[2]
text = json.load(open('docs/video/narration.json'))
os.makedirs(f'{work}/narr', exist_ok=True)
dur = {}
for sid, line in text.items():
    out = f'{work}/narr/{sid}.wav'
    subprocess.run([sys.executable, '-m', 'piper', '-m', f'{piper_dir}/joe.onnx', '-f', out, '--length-scale', '1.0', '--sentence-silence', '0.35'],
                   input=line.encode(), check=True, cwd=piper_dir)
    with wave.open(out) as w:
        dur[sid] = w.getnframes() / w.getframerate()
    print(sid, round(dur[sid], 2), 's,', len(line.split()), 'words')

LEAD, TAIL = 0.5, 1.1
FPS = 30
s3_frames = 75 + 1500 // 2 + 2100 // 6 + 900 // 2
T = {}
T['s1-hook'] = dur['s1-hook'] + LEAD + TAIL
T['s2-card'] = 8.0
T['s2-concept'] = max(dur['s2-concept'] + LEAD + TAIL, T['s2-card'] + 8.0)
T['s3-round'] = s3_frames / FPS
T['s4-result-seconds'] = 9.0
T['s4-phone-seconds'] = max(dur['s4-result'] + LEAD + TAIL - 9.0, 10.0)
T['s4-result'] = T['s4-result-seconds'] + T['s4-phone-seconds']
T['s5-booth'] = dur['s5-booth'] + LEAD + TAIL
total5 = round(T['s5-booth'] * FPS)
used = round(total5 * 0.2) + round(total5 * 0.22) + round(total5 * 0.33)
T['s5d-spectator'] = (total5 - used) / FPS
T['s6-proof'] = dur['s6-proof'] + LEAD + TAIL
T['s7-close'] = dur['s7-close'] + LEAD + 2.5
T['total'] = sum(T[k] for k in ('s1-hook', 's2-concept', 's3-round', 's4-result', 's5-booth', 's6-proof', 's7-close'))
T['narration'] = dur
json.dump(T, open(f'{work}/timing.json', 'w'), indent=1)
print('total video seconds', round(T['total'], 1))
print('s3 narration', round(dur['s3-round'], 1), 'of', round(T['s3-round'], 1))
