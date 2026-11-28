"""为宣传片合成 BGM（WAV）。

和声与织体对齐 promo/film.html 里的 Web Audio 版本：
Fmaj9 → Cmaj9 → Dm9 → Bb6/9，每段 12.5 秒；
三角波铺底（低通 1150Hz）+ 正弦低音 + 稀疏琴音（每拍 42% 概率）；
两处极轻的噪声上扬，对应"出片"（18.2s）与"海报"（37.4s）。
纯脚本生成，不引用任何外部音频素材。
"""

import math
import random
import struct
import wave
from array import array

SR = 44100
DUR = 54.0          # 与影片总长一致
SEED = 20261128

random.seed(SEED)


def midi(n: float) -> float:
    return 440.0 * (2.0 ** ((n - 69) / 12.0))


def adsr(t, start, dur, a, d, s, r, peak):
    """返回 t 时刻的包络值。"""
    if t < start:
        return 0.0
    x = t - start
    if x < a:
        return peak * (x / a)
    if x < a + d:
        return peak * (1.0 - (1.0 - s) * (x - a) / d)
    if x < dur - r:
        return peak * s
    if x < dur:
        return peak * s * (1.0 - (x - (dur - r)) / r)
    return 0.0


def fade_edges(buf, sr=SR, fade=1.5):
    n = int(sr * fade)
    total = len(buf)
    for i in range(min(n, total)):
        k = i / n
        buf[i] *= k
        buf[total - 1 - i] *= k
    return buf


def add(buf, start_sample, samples, gain=1.0):
    n = len(buf)
    for i, v in enumerate(samples):
        j = start_sample + i
        if 0 <= j < n:
            buf[j] += v * gain


def make_pad(freq, dur, sr=SR, detune=0.0, kind="triangle"):
    """带 ADSR 的持续音，采样级生成三角波/正弦。"""
    n = int(dur * sr)
    out = array("d", bytes(8 * n))
    phase = 0.0
    inc = freq / sr
    # 三角波用两段折线近似
    for i in range(n):
        t = i / sr
        env = adsr(t, 0.0, dur, 2.2, 1.4, 0.78, 2.4, 1.0)
        ph = (phase + detune * 1e-4 * t) % 1.0
        if kind == "triangle":
            # 三角波：占空比 50% 的折线
            if ph < 0.25:
                v = 4.0 * ph - 1.0
            elif ph < 0.75:
                v = 3.0 - 4.0 * ph
            else:
                v = 4.0 * ph - 5.0
        else:
            v = math.sin(2 * math.pi * ph)
        out[i] = v * env
        phase += inc
    return out


def make_pluck(freq, dur, sr=SR):
    """短促的琴音：快速起音 + 指数衰减。"""
    n = int(dur * sr)
    out = array("d", bytes(8 * n))
    phase = 0.0
    inc = freq / sr
    for i in range(n):
        t = i / sr
        env = math.exp(-t * 4.2)
        out[i] = math.sin(2 * math.pi * phase) * env
        phase += inc
    return out


def make_bass(freq, dur, sr=SR):
    n = int(dur * sr)
    out = array("d", bytes(8 * n))
    phase = 0.0
    inc = freq / sr
    for i in range(n):
        t = i / sr
        env = adsr(t, 0.0, dur, 1.4, 1.2, 0.75, 1.2, 1.0)
        out[i] = math.sin(2 * math.pi * phase) * env
        phase += inc
    return out


def make_sweep(t0, dur, sr=SR):
    """噪声上扬：带通感用差分近似，频率从 420Hz 升到 4200Hz。"""
    n = int(dur * sr)
    out = array("d", bytes(8 * n))
    prev = 0.0
    lp = 0.0
    for i in range(n):
        t = i / sr
        frac = t / dur
        cutoff = 420.0 * (10.0 ** (frac * 1.0))     # 420 → 4200
        alpha = min(0.99, 2 * math.pi * cutoff / sr)
        noise = random.uniform(-1, 1)
        lp += alpha * (noise - lp)
        hp = noise - lp
        env = math.sin(math.pi * min(1.0, frac)) ** 1.5
        out[i] = hp * env
        prev = noise
    return out


def simple_reverb(buf, sr=SR, mix=0.28, decay=0.72):
    """用几条抽头做近似混响（ Schroeder 风格）。"""
    taps = [(0.0297, 0.62), (0.0371, 0.55), (0.0411, 0.50),
            (0.0437, 0.46), (0.0193, 0.40), (0.0231, 0.36)]
    out = array("d", buf)
    for delay_s, gain in taps:
        d = int(delay_s * sr)
        for i in range(d, len(buf)):
            out[i] += buf[i - d] * gain * mix * (decay ** (delay_s * 30))
    return out


def main():
    total = int(DUR * SR)
    buf = array("d", bytes(8 * total))

    chords = [
        {"root": 41, "notes": [53, 57, 60, 64, 67]},   # Fmaj9
        {"root": 36, "notes": [48, 52, 55, 59, 62]},   # Cmaj9
        {"root": 38, "notes": [50, 53, 57, 60, 64]},   # Dm9
        {"root": 34, "notes": [46, 50, 53, 57, 60]},   # Bb6/9
    ]
    seg = 12.5

    for ci, ch in enumerate(chords):
        t0 = ci * seg + 0.05
        t1 = t0 + seg

        # 铺底：三个微失谐的声部
        for ni, note in enumerate(ch["notes"]):
            peak = 0.028 / (1 + ni * 0.25)
            for k, detune in enumerate([0.0, -4.0, 5.0]):
                kind = "sine" if k == 2 else "triangle"
                f = midi(note)
                if detune:
                    f *= 2 ** (detune / 1200.0)
                pad = make_pad(f, seg + 1.8, detune=detune, kind=kind)
                # 低通 1150Hz（一阶近似，做两次）
                lp = array("d", pad)
                alpha = 1.0 - math.exp(-2 * math.pi * 1150.0 / SR)
                prev_in = prev_out = 0.0
                for i in range(len(lp)):
                    x = lp[i]
                    y = alpha * (prev_out + x - prev_in)
                    prev_in, prev_out = x, y
                    lp[i] = y
                add(buf, int(t0 * SR), lp, peak)

        # 低音
        bass = make_bass(midi(ch["root"] - 12), seg + 1.4)
        add(buf, int(t0 * SR), bass, 0.05)

        # 稀疏琴音
        beat = 60.0 / 72.0
        b = 0
        while b * beat < seg - 1:
            if random.random() <= 0.42:
                t = t0 + b * beat + random.random() * 0.02
                note = ch["notes"][(b + ci) % len(ch["notes"])] + 12
                pluck = make_pluck(midi(note), 1.6)
                add(buf, int(t * SR), pluck, 0.045)
            b += 1

    # 两处噪声上扬
    for t0 in (18.2, 37.4):
        sw = make_sweep(t0, 2.2)
        add(buf, int(t0 * SR), sw, 0.035)

    buf = simple_reverb(buf)
    buf = fade_edges(buf)

    # 归一化到 -1.2 dBFS
    peak = max(abs(v) for v in buf) or 1.0
    scale = (10 ** (-1.2 / 20)) / peak
    frames = bytearray()
    for v in buf:
        x = max(-1.0, min(1.0, v * scale))
        frames += struct.pack("<h", int(x * 32767))

    out = "promo/bgm.wav"
    with wave.open(out, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(bytes(frames))
    print(f"已生成 {out}  {DUR}s  峰值归一到 -1.2dBFS")


if __name__ == "__main__":
    main()
