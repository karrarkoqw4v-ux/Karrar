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

import json
import sqlite3

import edge_tts
from aiogram import Bot, Dispatcher, F
from aiogram.client.default import DefaultBotProperties
from aiogram.client.session.aiohttp import AiohttpSession
from aiogram.enums import ChatAction, ParseMode
from aiogram.filters import Command, CommandStart
from aiogram.types import (BotCommand, CallbackQuery, FSInputFile, InlineKeyboardButton, InlineKeyboardMarkup,
                           KeyboardButton, Message, ReplyKeyboardMarkup)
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


def tts_params(idx: int) -> dict:
    """يضبط الطبقة والسرعة حسب الصوت المختار (0 = الافتراضي)"""
    v = VOICES.get(str(idx))
    return dict(rate=v["rate"] if v else RATE, pitch=v["pitch"] if v else PITCH, proxy=PROXY)


def pick_voice(text: str) -> str:
    ar = len(re.findall(r"[؀-ۿ]", text))
    lat = len(re.findall(r"[A-Za-z]", text))
    return VOICE_AR if ar >= lat else VOICE_EN


async def synth(text: str, out_ogg: Path, voice_idx: int = 0) -> None:
    mp3 = out_ogg.with_suffix(".mp3")
    await edge_tts.Communicate(text, pick_voice(text), **tts_params(voice_idx)).save(str(mp3))
    proc = await asyncio.create_subprocess_exec(
        "ffmpeg", "-y", "-loglevel", "error", "-i", str(mp3), "-c:a", "libopus", "-b:a", "32k",
        "-ar", "48000", "-ac", "1", str(out_ogg), stdout=asyncio.subprocess.DEVNULL, stderr=asyncio.subprocess.PIPE)
    _, err = await proc.communicate()
    mp3.unlink(missing_ok=True)
    if proc.returncode != 0 or not out_ogg.exists():
        raise RuntimeError("ffmpeg: " + err.decode(errors="ignore")[:200])


VOICES = json.loads((Path(__file__).parent / "voices" / "voices.json").read_text(encoding="utf-8"))
BTN_VOICES = "🎙 الأصوات"
DB = sqlite3.connect(str(Path(__file__).parent / "users.db"), check_same_thread=False)
DB.execute("CREATE TABLE IF NOT EXISTS prefs(uid INTEGER PRIMARY KEY, voice INTEGER NOT NULL DEFAULT 0)")
DB.commit()


def get_voice(uid: int) -> int:
    r = DB.execute("SELECT voice FROM prefs WHERE uid=?", (uid,)).fetchone()
    return r[0] if r else 0


def set_voice(uid: int, v: int) -> None:
    DB.execute("INSERT INTO prefs(uid,voice) VALUES(?,?) ON CONFLICT(uid) DO UPDATE SET voice=excluded.voice", (uid, v))
    DB.commit()


def kb_main() -> ReplyKeyboardMarkup:
    return ReplyKeyboardMarkup(keyboard=[[KeyboardButton(text=BTN_VOICES)]], resize_keyboard=True)


PER_PAGE = 15


def voices_kb(cur: int, page: int) -> InlineKeyboardMarkup:
    ids = list(range(1, len(VOICES) + 1))
    chunk = ids[page * PER_PAGE:(page + 1) * PER_PAGE]
    rows, row = [], []
    for i in chunk:
        row.append(InlineKeyboardButton(text=("✅ " if i == cur else "") + f"صوت {i}", callback_data=f"v:{i}:{page}"))
        if len(row) == 3:
            rows.append(row); row = []
    if row: rows.append(row)
    rows.append([InlineKeyboardButton(text="🎀 الصوت الافتراضي (راما)", callback_data=f"v:0:{page}")])
    nav = []
    if page > 0: nav.append(InlineKeyboardButton(text="◀️ السابق", callback_data=f"vp:{page - 1}"))
    if (page + 1) * PER_PAGE < len(ids): nav.append(InlineKeyboardButton(text="التالي ▶️", callback_data=f"vp:{page + 1}"))
    if nav: rows.append(nav)
    return InlineKeyboardMarkup(inline_keyboard=rows)


dp = Dispatcher()


@dp.message(CommandStart())
async def start(m: Message):
    await m.answer(WELCOME, reply_markup=kb_main())


@dp.message(Command("voices"))
@dp.message(F.text == BTN_VOICES)
async def voices_menu(m: Message):
    await m.answer("🎙 <b>اختر الصوت</b>\nاضغط على رقم لتسمع تسجيل الصوت الأصلي، وسيقرأ لك البوت بنفس طبقته وسرعته ✅",
                   reply_markup=voices_kb(get_voice(m.from_user.id), 0))


@dp.callback_query(F.data.startswith("vp:"))
async def voices_page(c: CallbackQuery):
    await c.message.edit_reply_markup(reply_markup=voices_kb(get_voice(c.from_user.id), int(c.data[3:])))
    await c.answer()


@dp.callback_query(F.data.startswith("v:"))
async def voice_pick(c: CallbackQuery, bot: Bot):
    _, i, pg = c.data.split(":")
    i = int(i)
    set_voice(c.from_user.id, i)
    await c.message.edit_reply_markup(reply_markup=voices_kb(i, int(pg)))
    await c.answer("تم اختيار الصوت ✅" if i else "الصوت الافتراضي ✅")
    f = Path(__file__).parent / "voices" / f"{i:02d}.ogg"
    if i and f.exists():
        await bot.send_voice(c.message.chat.id, FSInputFile(f), caption=f"🎧 صوت {i} — اكتب أي كلمة لأقرأها بهذا الصوت")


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
            await synth(text, out, get_voice(uid))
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
    await bot.set_my_commands([BotCommand(command="start", description="🏠 البداية"), BotCommand(command="voices", description="🎙 اختيار الصوت")])
    log.info("started @%s", me.username)
    await dp.start_polling(bot, allowed_updates=["message"])


if __name__ == "__main__":
    asyncio.run(main())
