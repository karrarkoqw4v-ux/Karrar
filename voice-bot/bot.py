"""بوت تحويل الكلمات إلى صوت أنثوي (بصمة صوتية).

المستخدم يرسل كلمة/جملة قصيرة ← فحص أخلاقي ← معالجة ← تحويل إلى صوت أنثوي عصبي ← إرسال كبصمة (voice note).
"""
import asyncio
import logging
import os
import re
import ssl
import tempfile
import time
from pathlib import Path

import edge_tts
from aiogram import Bot, Dispatcher, F
from aiogram.client.default import DefaultBotProperties
from aiogram.client.session.aiohttp import AiohttpSession
from aiogram.enums import ChatAction, ParseMode
from aiogram.filters import CommandStart
from aiogram.types import FSInputFile, Message
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("voicebot")

TOKEN = os.environ["BOT_TOKEN"]
PROXY = os.getenv("PROXY", "").strip() or None
CA = os.getenv("CA_BUNDLE", "").strip() or None
MAX_CHARS = 300
COOLDOWN = 3.0          # ثواني بين طلب وآخر لكل مستخدم
VOICE_AR = os.getenv("VOICE_AR", "ar-IQ-RanaNeural")      # صوت أنثوي عراقي
VOICE_EN = os.getenv("VOICE_EN", "en-US-AvaMultilingualNeural")  # صوت أنثوي للإنجليزية
RATE = os.getenv("VOICE_RATE", "-12%")     # أبطأ قليلاً = أنعم
PITCH = os.getenv("VOICE_PITCH", "+6Hz")   # طبقة أنثوية أنعم
SEM = asyncio.Semaphore(4)
LAST: dict[int, float] = {}

WELCOME = (
    "مرحباً بك ♥️\n\n"
    "أرسل أي كلمة يتم تحويلها إلى صوت أنثى 👰\n\n"
    "° أرسل كلمة <b>أخلاقية</b> ✅ ولا ترسل كلمات غير أخلاقية ❌ °\n\n"
    "• أرسل الكلمة ≈"
)

# قائمة مختصرة للكلمات غير الأخلاقية (تُطابَق بعد توحيد الحروف)
BAD = """
كس كسم كسمك كسختك عير زب زبي نيك نيج منيوك منيوج شرموط شرموطه قحبه عاهره عاهرة
خنيث لوطي طيز طيزك سكس سكسي عريانه
fuck fucking shit bitch pussy dick cock cunt whore slut asshole porn sex nude nigger
""".split()
BAD_PHRASES = ["ابن الكلب", "ابن الحرام", "ابن القحبه", "ابن الشرموطه", "كس امك", "يلعن", "ياكلب", "يا كلب", "يا حمار"]


def clean(t: str) -> str:
    t = t.lower()
    t = re.sub(r"[ً-ٟـ]", "", t)                    # تشكيل وتطويل
    t = t.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    t = re.sub(r"(.)\1{2,}", r"\1", t)                              # تكرار الحروف
    return t


BAD_SET = {clean(w) for w in BAD}
BAD_PH = [clean(p) for p in BAD_PHRASES]


def is_clean(text: str) -> bool:
    c = clean(text)
    words = re.findall(r"[\w؀-ۿ]+", c)
    if any(w in BAD_SET for w in words):
        return False
    squashed = " ".join(words)
    return not any(p in squashed for p in BAD_PH)


def pick_voice(text: str) -> str:
    ar = len(re.findall(r"[؀-ۿ]", text))
    lat = len(re.findall(r"[A-Za-z]", text))
    return VOICE_AR if ar >= lat else VOICE_EN


async def synth(text: str, out_ogg: Path) -> None:
    mp3 = out_ogg.with_suffix(".mp3")
    await edge_tts.Communicate(text, pick_voice(text), rate=RATE, pitch=PITCH, proxy=PROXY).save(str(mp3))
    proc = await asyncio.create_subprocess_exec(
        "ffmpeg", "-y", "-loglevel", "error", "-i", str(mp3), "-c:a", "libopus", "-b:a", "32k",
        "-ar", "48000", "-ac", "1", str(out_ogg), stdout=asyncio.subprocess.DEVNULL, stderr=asyncio.subprocess.PIPE)
    _, err = await proc.communicate()
    mp3.unlink(missing_ok=True)
    if proc.returncode != 0 or not out_ogg.exists():
        raise RuntimeError("ffmpeg: " + err.decode(errors="ignore")[:200])


dp = Dispatcher()


@dp.message(CommandStart())
async def start(m: Message):
    await m.answer(WELCOME)


@dp.message(F.text)
async def convert(m: Message, bot: Bot):
    text = (m.text or "").strip()
    if text.startswith("/"):
        return
    uid = m.from_user.id
    now = time.monotonic()
    if now - LAST.get(uid, 0) < COOLDOWN:
        await m.answer("⏳ انتظر ثواني قليلة ثم أرسل الكلمة التالية.")
        return
    LAST[uid] = now
    if len(text) > MAX_CHARS:
        await m.answer(f"⚠️ النص طويل. أرسل كلمة أو جملة قصيرة (حتى {MAX_CHARS} حرفاً).")
        return
    if not is_clean(text):
        await m.answer("❌ <b>الكلمة غير أخلاقية</b>\nأرسل كلمة أخلاقية فقط ✅")
        return
    wait = await m.answer("جاري معالجة تحويل الكلمة • ••")
    tmp = Path(tempfile.mkdtemp(prefix="vb_"))
    out = tmp / "voice.ogg"
    try:
        async with SEM:
            await bot.send_chat_action(m.chat.id, ChatAction.RECORD_VOICE)
            await synth(text, out)
        await bot.send_voice(m.chat.id, FSInputFile(out), reply_to_message_id=m.message_id)
    except Exception as e:  # noqa: BLE001
        log.warning("tts fail: %s", e)
        await m.answer("⚠️ تعذّر تحويل الكلمة الآن، حاول مرة أخرى بعد قليل.")
    finally:
        try:
            await wait.delete()
        except Exception:  # noqa: BLE001
            pass
        for f in tmp.glob("*"):
            f.unlink(missing_ok=True)
        tmp.rmdir()


async def main():
    session = AiohttpSession(proxy=PROXY) if PROXY else AiohttpSession()
    if CA:
        session._connector_init["ssl"] = ssl.create_default_context(cafile=CA)
    bot = Bot(TOKEN, session=session, default=DefaultBotProperties(parse_mode=ParseMode.HTML))
    me = await bot.get_me()
    log.info("started @%s", me.username)
    await dp.start_polling(bot, allowed_updates=["message"])


if __name__ == "__main__":
    asyncio.run(main())
