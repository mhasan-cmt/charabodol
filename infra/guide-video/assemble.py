"""Frames + narration + sound effects + music → guide.mp4 (H.264/AAC, faststart), captions and a poster.

Audio is mixed here in numpy: the voice-over, a sound effect for every logged event (clicks, typing,
pops, success chimes…) plus a whoosh at each scene change, and soft music that ducks under the voice.
"""
import json, os, re, subprocess, wave
import numpy as np
import sound

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, 'work')  # frames/, audio/*.wav + durations.json, clips/
OUT = os.path.join(HERE, '..', '..', 'frontend', 'public', 'guide')
SR = sound.SR
LEAD = 0.4             # narration starts this long into each scene
MUSIC_GAIN = 0.11      # music level with no one talking (soft)
MUSIC_DUCKED = 0.055   # under the voice: about 6 dB lower again
SFX_GAIN = 0.9
SCENES = [f's{i}' for i in range(1, 10)]
NARRATION = json.load(open(os.path.join(HERE, 'narration.json'), encoding='utf-8'))


def run(*args):
    subprocess.run(args, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def seconds(path):
    return float(subprocess.check_output(['ffprobe', '-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', path]))


def read_mono(path):
    """Any audio file → mono float32 at SR (ffmpeg does the resampling)."""
    raw = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', path, '-f', 'f32le', '-ac', '1', '-ar', str(SR), '-'])
    return np.frombuffer(raw, np.float32).copy()


def moving_avg(x, win):
    """Centred moving average in O(n) (np.convolve would be O(n·win) on millions of samples)."""
    c = np.cumsum(np.concatenate([np.zeros(win // 2 + 1), x, np.zeros(win // 2)]), dtype=np.float64)
    return ((c[win:win + len(x)] - c[:len(x)]) / win).astype(np.float32)


def add(track, t, x, gain=1.0):
    s = int(t * SR)
    if s >= len(track) or s < 0:
        return
    x = x[: len(track) - s]
    track[s:s + len(x)] += x * gain


os.makedirs(os.path.join(ROOT, 'clips'), exist_ok=True)
os.makedirs(OUT, exist_ok=True)

# ---- video: one silent clip per scene, then one file ----
offsets, metas, t = {}, {}, 0.0
for s in SCENES:
    meta = json.load(open(os.path.join(ROOT, 'frames', s, 'meta.json')))
    clip = os.path.join(ROOT, 'clips', f'{s}.mp4')
    listing = os.path.join(ROOT, 'frames', s, 'list.txt')
    fresh = os.path.exists(clip) and os.path.getmtime(clip) > os.path.getmtime(listing)
    if not fresh: run('ffmpeg', '-y', '-f', 'concat', '-safe', '0', '-i', os.path.join(ROOT, 'frames', s, 'list.txt'),
        '-vf', 'fps=30,scale=1920:1080,format=yuv420p', '-t', f"{meta['seconds']:.3f}", '-an',
        '-c:v', 'libx264', '-preset', 'slow', '-crf', '18', clip)
    offsets[s], metas[s] = t, meta
    t += seconds(clip)
    print(s, f"{meta['seconds']:.1f}s at {offsets[s]:.1f}s, {len(meta.get('events', []))} cues")
total = t
with open(os.path.join(ROOT, 'clips', 'list.txt'), 'w') as f:
    f.writelines(f"file '{s}.mp4'\n" for s in SCENES)
video = os.path.join(ROOT, 'video.mp4')
run('ffmpeg', '-y', '-f', 'concat', '-safe', '0', '-i', os.path.join(ROOT, 'clips', 'list.txt'),
    '-vf', f'fade=in:st=0:d=0.6,fade=out:st={total - 0.8:.2f}:d=0.8', '-an',
    '-c:v', 'libx264', '-preset', 'slow', '-crf', '24', '-profile:v', 'high', '-pix_fmt', 'yuv420p', video)

# ---- audio ----
n = int(total * SR)
voice = np.zeros(n, np.float32)
sfx = np.zeros(n, np.float32)
for s in SCENES:
    v = read_mono(os.path.join(ROOT, 'audio', f'{s}.wav'))
    add(voice, offsets[s] + LEAD, v / (np.abs(v).max() or 1) * 0.8)
    if s != 's1':
        add(sfx, offsets[s] - 0.3, sound.whoosh(), SFX_GAIN)
    rng = np.random.default_rng(int(s[1:]))
    for e in metas[s].get('events', []):
        at = offsets[s] + e['t']
        if e['type'] == 'typing':  # one soft key tick per character
            step = e['delay'] * 1.15 / 1000
            for i in range(e['chars']):
                add(sfx, at + i * step + rng.uniform(0, 0.012), sound.key(), SFX_GAIN)
        elif e['type'] in sound.EFFECTS:
            add(sfx, at, sound.EFFECTS[e['type']](), SFX_GAIN)

# Music ducks while the narrator speaks (envelope smoothed so it breathes, not pumps).
win = int(0.3 * SR)
level = moving_avg(np.abs(voice), win)
speaking = (level > 0.02).astype(np.float32)
smooth = int(0.6 * SR)
speaking = np.clip(moving_avg(speaking, smooth) * 1.5, 0, 1)
music = sound.music(total)
music = music / (np.abs(music).max() or 1)
gain = MUSIC_GAIN - (MUSIC_GAIN - MUSIC_DUCKED) * speaking
mix = music[:n] * gain[:len(music), None] + (voice + sfx)[:, None]
mix_path = os.path.join(ROOT, 'mix.wav')
with wave.open(mix_path, 'wb') as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR)
    w.writeframes((np.clip(mix / max(1.0, np.abs(mix).max()), -1, 1) * 32767).astype('<i2').tobytes())

run('ffmpeg', '-y', '-i', video, '-i', mix_path,
    '-af', f'loudnorm=I=-16:TP=-1.5:LRA=11,afade=out:st={total - 0.8:.2f}:d=0.8',
    '-map', '0:v', '-map', '1:a', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '160k', '-ar', '48000',
    '-movflags', '+faststart', '-shortest', os.path.join(OUT, 'guide.mp4'))

# ---- captions: each scene's sentences share its narration time, weighted by length ----
def ts(x):
    h, rem = divmod(x, 3600); m, sec = divmod(rem, 60)
    return f'{int(h):02d}:{int(m):02d}:{sec:06.3f}'
cues = ['WEBVTT', '']
for s in SCENES:
    start = offsets[s] + LEAD
    dur = seconds(os.path.join(ROOT, 'audio', f'{s}.wav'))
    parts = [p.strip() for p in re.split(r'(?<=[।!?])\s+', NARRATION[s]) if p.strip()]
    weight = sum(len(p) for p in parts)
    for p in parts:
        end = start + dur * len(p) / weight
        cues += [f'{ts(start)} --> {ts(end)}', p, '']
        start = end
open(os.path.join(OUT, 'guide.bn.vtt'), 'w', encoding='utf-8', newline='\n').write('\n'.join(cues))

# ---- poster: the listing page with price and delivery (scene 3) ----
run('ffmpeg', '-y', '-ss', f'{offsets["s3"] + 4.8:.2f}', '-i', os.path.join(OUT, 'guide.mp4'), '-frames:v', '1',
    '-vf', 'scale=1280:720', '-c:v', 'libwebp', '-quality', '82', os.path.join(OUT, 'guide-poster.webp'))
print(f'total {total:.1f}s, {os.path.getsize(os.path.join(OUT, "guide.mp4")) / 1e6:.1f} MB')
