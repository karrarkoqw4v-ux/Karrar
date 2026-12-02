"""يبني voices/: عيّنات ogg للأصوات الـ30 + voices.json (طبقة وسرعة كل صوت نسبةً لصوت راما الأساسي)"""
import asyncio, json, subprocess, sys, wave, os
from pathlib import Path
import numpy as np
import edge_tts

SRC = [Path(p) for p in sys.argv[1:3]]      # مجلد voice و مجلد friend
OUT = Path(__file__).parent.parent / "voices"
PROXY = os.getenv("PROXY") or None


def load(path):
    w = wave.open(str(path)); sr = w.getframerate(); x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(float) / 32768
    return x, sr


def pitch_rate(x, sr):
    rms = np.sqrt((x ** 2).mean()); fr = int(sr * 0.04); ps = []; env = []
    for i in range(0, len(x) - fr, fr // 2):
        s = x[i:i + fr]; env.append(np.sqrt((s ** 2).mean()))
        if np.sqrt((s ** 2).mean()) < rms * 0.7: continue
        s = s - s.mean(); ac = np.correlate(s, s, "full")[len(s) - 1:]
        lo, hi = int(sr / 400), int(sr / 80); k = lo + np.argmax(ac[lo:hi])
        if ac[k] > 0.5 * ac[0]: ps.append(sr / k)
    env = np.convolve(np.array(env), np.ones(3) / 3, "same"); thr = env.max() * 0.25
    peaks = sum(1 for i in range(1, len(env) - 1) if env[i] > thr and env[i] >= env[i - 1] and env[i] > env[i + 1])
    voiced = max((env > thr).sum() * (fr // 2) / sr, 0.5)
    return float(np.median(ps)), peaks / voiced           # هرتز ، مقاطع/ثانية


async def rana_base():
    p = OUT / "_rana.mp3"
    await edge_tts.Communicate("مرحبا بك أرسل لي أي كلمة وسأحولها إلى صوت أنثوي جميل", "ar-IQ-RanaNeural", proxy=PROXY).save(str(p))
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(p), "-ar", "24000", "-ac", "1", str(OUT / "_rana.wav")], check=True)
    x, sr = load(OUT / "_rana.wav"); r = pitch_rate(x, sr)
    p.unlink(); (OUT / "_rana.wav").unlink(); return r


def main():
    OUT.mkdir(exist_ok=True)
    bp, br = asyncio.run(rana_base()); print("rana base", round(bp), round(br, 2))
    files = sorted(SRC[0].glob("*.wav")) + sorted(SRC[1].glob("*.wav"))
    meta = {}
    for i, f in enumerate(files, 1):
        x, sr = load(f); p, r = pitch_rate(x, sr)
        hz = int(max(-40, min(70, p - bp)))
        rate = int(max(-25, min(15, (r / br - 1) * 100 - 10)))   # -10 = نعومة أساسية
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(f), "-af", "highpass=f=75,loudnorm=I=-16:TP=-1.5", "-ar", "48000", "-ac", "1",
                        "-c:a", "libopus", "-b:a", "32k", str(OUT / f"{i:02d}.ogg")], check=True)
        meta[str(i)] = {"pitch": f"{hz:+d}Hz", "rate": f"{rate:+d}%", "src": f.name, "f0": round(p)}
    (OUT / "voices.json").write_text(json.dumps(meta, ensure_ascii=False, indent=1))
    print(len(meta), "voices"); print(json.dumps(dict(list(meta.items())[:4]), ensure_ascii=False))


main()
