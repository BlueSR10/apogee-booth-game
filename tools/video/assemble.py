"""Turns recorded frames, cards and narration into the final video.
Usage: python3 tools/video/assemble.py <work-dir> <output.mp4> [--audio-only]
Needs ffmpeg/ffprobe and numpy."""
import json, os, subprocess, sys, wave
import numpy as np

work, out = sys.argv[1], sys.argv[2]
audio_only = '--audio-only' in sys.argv
FPS, SR = 30, 44100
LEAD = 0.5
T = json.load(open(f'{work}/timing.json'))
events = json.load(open(f'{work}/events.json'))
manifest = json.load(open(f'{work}/manifest.json'))
FONT = os.path.abspath('src/jsMain/resources/fonts/ChakraPetch-Bold.ttf')
clips_dir = f'{work}/clips'
os.makedirs(clips_dir, exist_ok=True)


def run(cmd):
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode:
        print(r.stderr[-3000:])
        raise SystemExit(f'failed: {" ".join(cmd[:6])}')
    return r


def nframes(scene):
    return len([f for f in os.listdir(f'{work}/frames/{scene}') if f.endswith('.jpg')])


def drawtext(text, start, end, size=36, y='h-170'):
    safe = text.replace("'", '').replace(':', '\\:')
    return (f"drawtext=fontfile={FONT}:text='{safe}':fontsize={size}:fontcolor=white:box=1:boxcolor=0x050a1ccc:boxborderw=16:"
            f"x=(w-text_w)/2:y={y}:enable='between(t,{start:.2f},{end:.2f})'")


def clip_from_frames(name, scene, caps=(), dur=None, fade=True):
    n = nframes(scene)
    d = n / FPS
    vf = list(caps)
    if fade:
        vf.append('fade=t=in:st=0:d=0.2')
        vf.append(f'fade=t=out:st={d - 0.2:.2f}:d=0.2')
    path = f'{clips_dir}/{name}.mp4'
    run(['ffmpeg', '-y', '-loglevel', 'error', '-framerate', str(FPS), '-i', f'{work}/frames/{scene}/%05d.jpg', '-vf', ','.join(vf) if vf else 'null',
         '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '22', '-pix_fmt', 'yuv420p', '-r', str(FPS), path])
    return path, d


def clip_from_png(name, png, seconds, caps=()):
    vf = list(caps) + ['fade=t=in:st=0:d=0.25', f'fade=t=out:st={seconds - 0.25:.2f}:d=0.25', 'format=yuv420p']
    path = f'{clips_dir}/{name}.mp4'
    run(['ffmpeg', '-y', '-loglevel', 'error', '-loop', '1', '-framerate', str(FPS), '-i', png, '-t', f'{seconds:.3f}', '-vf', ','.join(vf),
         '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '22', '-pix_fmt', 'yuv420p', '-r', str(FPS), path])
    return path, seconds


def phone_clip(name, seconds_cap):
    n = nframes('s4-phone')
    d = n / FPS
    path = f'{clips_dir}/{name}.mp4'
    fc = ("[0:v]scale=1920:1080[bg];[1:v]scale=450:942[ph];[bg][ph]overlay=258:69[a];[a][2:v]overlay=240:51,"
          + drawtext('Emulated phone window - 3x speed', 0.3, d - 0.3, 34) + ",fade=t=in:st=0:d=0.2,fade=t=out:st=%.2f:d=0.2,format=yuv420p[v]" % (d - 0.2))
    run(['ffmpeg', '-y', '-loglevel', 'error', '-loop', '1', '-framerate', str(FPS), '-i', f'{work}/cards/phone-bg.png', '-framerate', str(FPS), '-i',
         f'{work}/frames/s4-phone/%05d.jpg', '-loop', '1', '-framerate', str(FPS), '-i', f'{work}/cards/bezel.png', '-filter_complex', fc, '-map', '[v]',
         '-t', f'{d:.3f}', '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '22', '-pix_fmt', 'yuv420p', '-r', str(FPS), path])
    return path, d


# ---------------------------------------------------------------- video
timeline = []  # (scene id, start second, duration, clip paths)
segments = []


def add(scene, parts):
    segments.append((scene, parts))


if not audio_only:
    honest = drawtext('Real build rendered frame by frame, inputs from recorded bot runs, sound effects re-created from the game audio recipes', 0.8, 6.0, 26, 'h-170')
    # 1
    add('s1-hook', [clip_from_frames('s1', 's1-hook', [honest])])
    # 2: slow motion first, then the diagram
    add('s2-concept', [clip_from_frames('s2a', 's2-concept', [drawtext('Slow motion 0.5x', 0.3, 4.0, 32)]),
                       clip_from_png('s2b', f'{work}/cards/diagram.png', T['s2-card'] + 0.0)])
    # 3
    caps3 = []
    for m in manifest['marks'].get('s3-round', []):
        pass
    sped = [m['frame'] for m in manifest['marks'].get('s3-round', []) if m['speed'] == 3]
    if sped:
        a, b = min(sped) / FPS, (max(sped) + 1) / FPS
        caps3.append(drawtext('3x speed', a, b, 44, 'h-300'))
    caps3.insert(0, drawtext('Bot inputs, real build, frame by frame', 3.0, 7.0, 30, 'h-300'))
    caps3.append(drawtext('Purple ghost: the house pro on the same course', 8.0, 14.0, 30, 'h-300'))
    add('s3-round', [clip_from_frames('s3', 's3-round', caps3)])
    # 4
    add('s4-result', [clip_from_frames('s4a', 's4-result', [drawtext('Result card: rank, gap to the house pro, replay QR', 0.5, 6.5, 32, '40')]), phone_clip('s4b', 0)])
    # 5
    add('s5-booth', [clip_from_frames('s5a', 's5a-aurora-attract', [drawtext('Later that day the booth passes half of its daily goal and the aurora unlocks', 0.3, 4.0, 32)]),
                     clip_from_frames('s5b', 's5b-aurora-play', [drawtext('Aurora active: perfect chains count double', 0.3, 3.0, 32)]),
                     clip_from_frames('s5c', 's5c-operator', ['crop=1280:720:320:180,scale=1920:1080:flags=lanczos', drawtext('Operator panel: Hard reset to attract (worst of 20 tries: %s ms)' % json.load(open('docs/measurements/hard-reset-latency.json'))['worstMs'], 0.3, 4.0, 32, '40')]),
                     clip_from_frames('s5d', 's5d-spectator', [drawtext('Second screen during a round: live scoreboard from the same page, no server', 0.3, 4.0, 32)])])
    # 6
    third = T['s6-proof'] / 3
    add('s6-proof', [clip_from_png(f's6{i}', f'{work}/cards/proof-{i}.png', third) for i in (1, 2, 3)])
    # 7
    add('s7-close', [clip_from_png('s7', f'{work}/cards/close.png', T['s7-close'])])

    listing = []
    t = 0.0
    for scene, parts in segments:
        start = t
        for p, d in parts:
            listing.append(p)
            t += d
        timeline.append({'scene': scene, 'start': start, 'duration': t - start})
    with open(f'{work}/concat.txt', 'w') as f:
        for p in listing:
            f.write(f"file '{p}'\n")
    json.dump(timeline, open(f'{work}/timeline.json', 'w'), indent=1)
    run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'concat', '-safe', '0', '-i', f'{work}/concat.txt', '-c', 'copy', f'{work}/video-silent.mp4'])
    total = t
else:
    timeline = json.load(open(f'{work}/timeline.json'))
    total = timeline[-1]['start'] + timeline[-1]['duration']

# ---------------------------------------------------------------- audio
n = int((total + 1) * SR)
sfx = np.zeros(n)
rng = np.random.default_rng(7)
tt = lambda d: np.arange(int(d * SR)) / SR


def osc(kind, f):
    ph = 2 * np.pi * np.cumsum(f) / SR
    if kind == 'sine': return np.sin(ph)
    if kind == 'triangle': return 2 / np.pi * np.arcsin(np.sin(ph))
    if kind == 'sawtooth': return 2 * ((ph / (2 * np.pi)) % 1) - 1
    return np.sign(np.sin(ph))


def put(buf, wave_, at):
    i = int(at * SR)
    if i < 0 or i >= len(buf): return
    j = min(len(buf), i + len(wave_))
    buf[i:j] += wave_[:j - i]


def tone(freq, dur, kind, vol, delay=0.0, slide=0.0):
    t = tt(dur)
    f = np.full_like(t, freq) if not slide else freq * (slide / freq) ** (t / dur)
    env = np.where(t < 0.01, 0.0001 * (vol / 0.0001) ** (t / 0.01), vol * (0.0001 / vol) ** ((t - 0.01) / max(dur - 0.01, 1e-3)))
    return osc(kind, f) * env, delay


def noise(dur, freq, vol, delay=0.0, q=1.2):
    m = int(dur * SR)
    x = rng.standard_normal(m)
    X = np.fft.rfft(x)
    fr = np.fft.rfftfreq(m, 1 / SR)
    X *= np.exp(-0.5 * ((fr - freq) / (freq / q / 2)) ** 2)
    y = np.fft.irfft(X, m)
    y /= max(1e-9, np.abs(y).max())
    t = tt(dur)
    return y * vol * (0.0001 / vol) ** (t / dur), delay


def emit(buf, at, *items):
    for w, d in items:
        put(buf, w, at + d)


def event_sounds(buf, at, ev, combo):
    if ev & 1: emit(buf, at, tone(220, .12, 'triangle', .16, 0, 440), noise(.08, 2200, .12))
    if ev & 2: emit(buf, at, tone(520, .18, 'sine', .12, 0, 180), noise(.2, 900, .08))
    if ev & 4:
        steps = [0, 2, 4, 7, 9, 12, 14, 16]
        f = 440 * 2 ** (steps[max(0, min(len(steps) - 1, combo - 1))] / 12)
        emit(buf, at, tone(f, .25, 'triangle', .2), tone(f * 1.5, .3, 'sine', .12, .06))
    if ev & 8: emit(buf, at, tone(180, .4, 'sawtooth', .18, 0, 60), noise(.35, 400, .2))
    if ev & 16:
        for i in range(4): emit(buf, at, tone(330 * 2 ** (i * 4 / 12), .5, 'sine', .14, i * .09))
    if ev & 32:
        for i in range(7): emit(buf, at, tone(440 * 2 ** (i * 2 / 12), .6, 'triangle', .16, i * .07))
    if ev & 64: emit(buf, at, tone(392, .2, 'triangle', .16), tone(523, .2, 'triangle', .16, .12), tone(659, .4, 'triangle', .18, .24))


start_of = {e['scene']: e['start'] for e in timeline}
# offsets of sub-clips inside scenes whose footage is a part of the scene
sub_offset = {'s3-round': start_of['s3-round'] if 's3-round' in start_of else 0}
for scene, key in (('s3-round', 's3-round'),):
    at0 = start_of[scene]
    for beep, off in ((1, 0.0), (1, 0.82), (1, 1.65), (0, 2.48)):
        emit(sfx, at0 + off, tone(880 if beep == 0 else 440, .35 if beep == 0 else .12, 'square', .08))
    grab_t = None
    for e in events.get(scene, []):
        at = at0 + (e['frame'] + 1) / FPS
        fast = e['tpf'] >= 6
        ev = e['ev']
        if fast: ev &= ~(1 | 2 | 4 | 8)
        event_sounds(sfx, at, ev, e['combo'])
        if e['ev'] & 1 and not fast: grab_t = at
        if e['ev'] & 2 and grab_t is not None and not fast:
            # reeling hiss between grab and release
            d = max(0.05, at - grab_t)
            hiss, _ = noise(d, 1400, 0.06, 0, q=3)
            put(sfx, hiss * np.hanning(len(hiss)), grab_t)
            grab_t = None
if 's5-booth' in start_of:
    s5 = start_of['s5-booth']
    a_dur = nframes('s5a-aurora-attract') / FPS
    play_at = s5 + a_dur
    for e in events.get('s5b', []):
        if e['frame'] == 0:
            continue  # events of the fast-forwarded part before the first recorded frame
        event_sounds(sfx, play_at + (e['frame'] + 1) / FPS, e['ev'], e['combo'])

# ambient pad for the whole video
t = np.arange(n) / SR
pad = np.zeros(n)
for i, f in enumerate([110.0, 164.81, 220.0, 277.18]):
    det = f * (1 + (i - 1.5) * 0.0035)
    pad += osc('sawtooth' if i % 2 == 0 else 'triangle', np.full(n, det)) * (0.5 + 0.5 * np.sin(2 * np.pi * (0.05 + 0.013 * i) * t + i))
# low-pass at about 700 Hz (FFT filter)
Pf = np.fft.rfft(pad)
Pf *= np.exp(-(np.fft.rfftfreq(n, 1 / SR) / 700.0) ** 2)
y = np.fft.irfft(Pf, n)
pad = y / np.abs(y).max() * 0.07

# narration
narr = np.zeros(n)
for sc, nm in (('s1-hook', 's1-hook'), ('s2-concept', 's2-concept'), ('s3-round', 's3-round'), ('s4-result', 's4-result'), ('s5-booth', 's5-booth'), ('s6-proof', 's6-proof'), ('s7-close', 's7-close')):
    src = f'{work}/narr/{nm}.wav'
    tmp = f'{work}/narr/{nm}-44k.wav'
    run(['ffmpeg', '-y', '-loglevel', 'error', '-i', src, '-ar', str(SR), '-ac', '1', tmp])
    with wave.open(tmp) as w:
        x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float64) / 32768
    x *= 0.9 / np.abs(x).max()
    off = start_of[sc] + (LEAD if sc != 's3-round' else 3.0)
    if off + len(x) / SR > start_of[sc] + next(e['duration'] for e in timeline if e['scene'] == sc) + 0.01:
        print('WARNING: narration of', sc, 'overruns its scene by', round(off + len(x) / SR - (start_of[sc] + next(e['duration'] for e in timeline if e['scene'] == sc)), 2), 's')
    put(narr, x, off)

mix = narr * 1.0 + sfx * 0.55 + pad
for nm_, a_ in (('narr', narr), ('sfx', sfx * 0.55), ('pad', pad)):
    print(nm_, 'peak', round(float(np.abs(a_).max()), 2), 'at', round(int(np.abs(a_).argmax()) / SR, 1), 's')
# gentle limiter
peak = np.abs(mix).max()
if peak > 0.95: mix *= 0.95 / peak
mix = mix[: int(total * SR)]
pcm = (np.clip(mix, -1, 1) * 32767).astype(np.int16)
with wave.open(f'{work}/mix.wav', 'wb') as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())

if True:
    run(['ffmpeg', '-y', '-loglevel', 'error', '-i', f'{work}/video-silent.mp4', '-i', f'{work}/mix.wav', '-c:v', 'copy', '-af', 'loudnorm=I=-16:TP=-1.5:LRA=11', '-c:a', 'aac', '-b:a', '160k', '-ar', '44100', '-shortest',
         '-movflags', '+faststart', out])
    probe = run(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', out]).stdout.strip()
    print('video duration', probe, 's')
