"""Synthesised sound for the guide video: soft background music and UI sound effects.

Everything is generated here from sine waves and noise, so there are no licensing questions.
All functions return float32 numpy arrays at SR (mono for effects, stereo [n, 2] for music).
"""
import numpy as np

SR = 48000
rng = np.random.default_rng(7)  # fixed seed: the same video every time


def t_(sec):
    return np.arange(int(SR * sec)) / SR


def band(noise, lo, hi):
    """Band-pass by zeroing FFT bins (offline, so a brick-wall filter is fine)."""
    spec = np.fft.rfft(noise)
    f = np.fft.rfftfreq(len(noise), 1 / SR)
    spec[(f < lo) | (f > hi)] = 0
    return np.fft.irfft(spec, len(noise)).astype(np.float32)


def norm(x, peak):
    m = np.max(np.abs(x)) or 1.0
    return (x / m * peak).astype(np.float32)


def bell(freq, dur=1.2, decay=0.45):
    """Soft bell: a few inharmonic partials with their own decays."""
    t = t_(dur)
    out = np.zeros_like(t)
    for ratio, amp, d in [(1, 1.0, 1.0), (2.0, 0.35, 0.6), (2.76, 0.2, 0.45), (5.4, 0.06, 0.25)]:
        out += amp * np.sin(2 * np.pi * freq * ratio * t) * np.exp(-t / (decay * d))
    attack = np.minimum(1, t / 0.004)
    return (out * attack).astype(np.float32)


# ---- effects ----
def click():
    t = t_(0.05)
    tick = np.sin(2 * np.pi * 2300 * t) * np.exp(-t / 0.006)
    body = band(rng.standard_normal(len(t)), 900, 6000) * np.exp(-t / 0.004)
    return norm(tick * 0.6 + body * 0.5, 0.32)


def key():
    t = t_(0.035)
    x = band(rng.standard_normal(len(t)), 1500, 7000) * np.exp(-t / 0.005)
    return norm(x, 0.09 * rng.uniform(0.7, 1.0))


def pop():
    t = t_(0.16)
    f = 380 + 700 * np.minimum(1, t / 0.07)  # quick upward glide
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.045) * np.minimum(1, t / 0.003)
    return norm(x, 0.30)


def swish(dur=0.32, lo=900, hi=5500, peak=0.16):
    t = t_(dur)
    env = np.sin(np.pi * np.minimum(1, t / dur)) ** 2
    return norm(band(rng.standard_normal(len(t)), lo, hi) * env, peak)


def whoosh():
    """Scene transition: airy noise swelling then fading, slightly brighter at the peak."""
    dur = 0.75
    t = t_(dur)
    env = np.where(t < 0.45 * dur, (t / (0.45 * dur)) ** 2, np.exp(-(t - 0.45 * dur) / 0.12))
    low = band(rng.standard_normal(len(t)), 200, 1800)
    high = band(rng.standard_normal(len(t)), 1800, 6000)
    mix = low + high * np.clip(env, 0, 1)
    return norm(mix * env, 0.20)


def chime():
    """Success: a rising C–E–G bell arpeggio."""
    out = np.zeros(int(SR * 1.6), np.float32)
    for i, f in enumerate([1046.5, 1318.5, 1568.0]):
        b = bell(f, 1.3, 0.5) * (0.8 + 0.1 * i)
        s = int(SR * 0.075 * i)
        out[s:s + len(b)] += b[: len(out) - s]
    return norm(out, 0.26)


def ding():
    """Notification: two soft bell notes."""
    out = np.zeros(int(SR * 1.4), np.float32)
    for i, f in enumerate([1318.5, 1760.0]):
        b = bell(f, 1.2, 0.4)
        s = int(SR * 0.13 * i)
        out[s:s + len(b)] += b[: len(out) - s]
    return norm(out, 0.24)


def send():
    t = t_(0.18)
    f = 600 + 900 * (t / 0.18) ** 0.6
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * t / 0.18) ** 2
    return norm(x * 0.7 + swish(0.18, 2000, 7000, 0.3)[: len(t)] * 0.3, 0.18)


def receive():
    out = np.zeros(int(SR * 0.5), np.float32)
    for i, f in enumerate([880.0, 1318.5]):
        t = t_(0.3)
        b = np.sin(2 * np.pi * f * t) * np.exp(-t / 0.08) * np.minimum(1, t / 0.004)
        s = int(SR * 0.09 * i)
        out[s:s + len(b)] += b
    return norm(out, 0.2)


def outro():
    """End card: bell chord over a soft shimmer."""
    out = np.zeros(int(SR * 2.6), np.float32)
    for i, f in enumerate([523.25, 659.25, 783.99, 1046.5]):
        b = bell(f, 2.4, 0.9)
        s = int(SR * 0.06 * i)
        out[s:s + len(b)] += b[: len(out) - s] * 0.7
    shimmer = band(rng.standard_normal(len(out)), 5000, 11000) * np.exp(-t_(2.6) / 0.6) * 0.15
    return norm(out + shimmer, 0.28)


EFFECTS = {'click': click, 'key': key, 'pop': pop, 'step': lambda: swish(), 'whoosh': whoosh, 'success': chime,
           'ding': ding, 'send': send, 'receive': receive, 'outro': outro}


# ---- music ----
def midi(n):
    return 440.0 * 2 ** ((n - 69) / 12)


CHORDS = [  # Cmaj9, Am9, Fmaj9, G6/9: warm, unhurried, loops every 4 bars
    [48, 55, 59, 62, 64],
    [45, 52, 55, 59, 60],
    [41, 48, 52, 55, 57],
    [43, 50, 52, 57, 59],
]
BPM = 80
BEAT = 60 / BPM
BAR = 4 * BEAT


def pad_note(freq, dur, detune_cents):
    t = t_(dur)
    f = freq * 2 ** (detune_cents / 1200)
    x = sum(np.sin(2 * np.pi * f * h * t + h) / h ** 1.6 for h in range(1, 7))
    env = np.minimum(1, t / 0.8) * np.minimum(1, (dur - t) / 0.9)
    return (x * np.clip(env, 0, 1)).astype(np.float32)


def pluck(freq, dur=1.2):
    t = t_(dur)
    x = np.sin(2 * np.pi * freq * t) + 0.25 * np.sin(4 * np.pi * freq * t) + 0.08 * np.sin(6 * np.pi * freq * t)
    return (x * np.exp(-t / 0.32) * np.minimum(1, t / 0.006)).astype(np.float32)


def place(out, start, x, gains=(1.0, 1.0)):
    """Add mono x into stereo out at sample `start`, clipped to the buffer."""
    if start >= len(out):
        return
    x = x[: len(out) - start]
    out[start:start + len(x), 0] += x * gains[0]
    out[start:start + len(x), 1] += x * gains[1]


def music(seconds):
    n = int(SR * (seconds + 2))
    out = np.zeros((n, 2), np.float32)
    bar_n = int(SR * BAR)
    bars = int(np.ceil(seconds / BAR)) + 1
    pattern = [0, 2, 1, 3, 2, 4, 3, 1]  # gentle up-and-down arpeggio over 8ths
    for b in range(bars):
        chord = CHORDS[b % 4]
        start = b * bar_n
        # Pad: overlaps into the next bar so chords blend.
        for note in chord[1:]:
            for ch, cents in ((0, -5), (1, 5)):
                p = pad_note(midi(note) * (2 if note < 52 else 1), BAR + 1.0, cents) * 0.04
                place(out, start, p, (1.0, 0.0) if ch == 0 else (0.0, 1.0))
        # Bass: root on beats 1 and 3.
        for beat in (0, 2):
            s = start + int(SR * beat * BEAT)
            t = t_(BEAT * 1.8)
            bass = np.sin(2 * np.pi * midi(chord[0] - 12 if chord[0] > 44 else chord[0]) * t) * np.exp(-t / 0.9) * np.minimum(1, t / 0.03) * 0.07
            place(out, s, bass.astype(np.float32))
        # Plucked arpeggio an octave up, panned gently left/right, a little humanised; rests every 4th bar.
        if b % 4 != 3:
            upper = sorted(chord[1:])
            for i, idx in enumerate(pattern):
                s = start + int(SR * (i * BEAT / 2 + rng.uniform(0, 0.012)))
                p = pluck(midi(upper[idx % len(upper)] + 12)) * 0.12 * rng.uniform(0.75, 1.0)
                pan = 0.5 + (0.25 if i % 2 else -0.25)
                place(out, s, p, (1 - pan, pan))
        # Soft shaker on the off-beats.
        for i in range(8):
            if i % 2:
                s = start + int(SR * i * BEAT / 2)
                t = t_(0.09)
                sh = band(rng.standard_normal(len(t)), 6000, 12000) * np.exp(-t / 0.03) * 0.012
                place(out, s, sh)
    # Simple echo for space, then fades.
    d = int(SR * BEAT * 0.75)
    out[d:] += out[:-d] * 0.22
    total = int(SR * seconds)
    out = out[:total]
    fade_in, fade_out = int(SR * 2.5), int(SR * 3.5)
    out[:fade_in] *= np.linspace(0, 1, fade_in)[:, None]
    out[-fade_out:] *= np.linspace(1, 0, fade_out)[:, None]
    return out
