"""The deep boom of ducky's All Might Chop held to the end (ducky 2027-01-01). Made here from nothing but sine waves and noise, no
sample. python tools/weapons/make_chop_boom.py  ->  sounds/chop_boom.ogg (needs ffmpeg), which the pack builder puts in both packs.

A body that falls from 92 to 44 Hz and stays there; over it 90 to 150 Hz, which is all a phone's speaker can play of it (the ear
adds the deep note to it by itself); a rumble that rolls away to both sides. Stereo on purpose: Java fades only mono with distance."""
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

RATE, LONG, PEAK = 44100, 1.9, 10 ** (-3 / 20)
HERE = Path(__file__).resolve().parent / "sounds"


def band(noise, low, high):
    """Only low to high Hz of it, with soft edges."""
    f = np.fft.rfftfreq(len(noise), 1 / RATE)
    keep = 1 / (1 + (low / np.maximum(f, 1e-6)) ** 6) / (1 + (f / high) ** 6)
    out = np.fft.irfft(np.fft.rfft(noise) * keep, len(noise))
    return out / np.abs(out).max()


def tone(hz):
    return np.sin(2 * np.pi * np.cumsum(hz) / RATE)


def boom():
    t = np.arange(int(RATE * LONG)) / RATE
    rng = np.random.default_rng(39)
    up = np.clip(t / .006, 0, 1) ** 2 * (3 - 2 * np.clip(t / .006, 0, 1))          # no click
    body = tone(44 + 48 * np.exp(-t / .07)) * (.25 * np.exp(-t / .16) + .75 * np.exp(-t / .55))
    chest = tone(98 + 52 * np.exp(-t / .09)) * np.exp(-t / .30)                    # 150 down to 98 Hz
    warm = np.tanh(2.2 * body)                                                     # its overtones: 130 Hz and up
    rumble = [band(rng.standard_normal(len(t)), 35, 140) * np.clip(t / .05, 0, 1) * np.exp(-t / .48) for _ in range(2)]
    both = .75 * body + .30 * warm + .60 * chest
    out = np.stack([(both + .42 * (.7 * a + .3 * b)) * up for a, b in (rumble, rumble[::-1])], 1)
    end = np.clip((LONG - t) / .5, 0, 1)
    out *= (end * end * (3 - 2 * end))[:, None]
    return out / np.abs(out).max() * PEAK


def write(path, x):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(2), w.setsampwidth(2), w.setframerate(RATE)
        w.writeframes((x * 32767).round().astype("<i2").tobytes())


if __name__ == "__main__":
    HERE.mkdir(exist_ok=True)
    wav = HERE / "chop_boom.wav"
    write(wav, boom())
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", "-flags", "+bitexact", "-fflags", "+bitexact",
                    "-serial_offset", "39", str(HERE / "chop_boom.ogg")], check=True)
    wav.unlink()
    print((HERE / "chop_boom.ogg").stat().st_size, "bytes", file=sys.stderr)
