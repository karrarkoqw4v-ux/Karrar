"""بوت التفاعلات التلقائية للقنوات.

- رسالة ترحيب إجبارية احترافية + زر إضافة قناة (يعرض قنوات المستخدم عبر request_chat)
- بعد الربط: بطاقة بمعلومات القناة والمؤسس والصلاحيات
- زر الإيموجيات: 10 أزرار جاهزة + إيموجيات مخصصة (عادية/مميزة حتى 50) + عدد التفاعلات لكل إيموجي
- مرافقة تلقائية: كل منشور جديد في القناة يُفاعَل عليه بالإيموجيات المحددة
"""
import asyncio
import json
import logging
import os
import random
import sqlite3
import ssl
import time
from pathlib import Path

from aiogram import Bot, Dispatcher, F, Router
from aiogram.client.default import DefaultBotProperties
from aiogram.client.session.aiohttp import AiohttpSession
from aiogram.enums import ChatMemberStatus, ParseMode
from aiogram.filters import Command, CommandStart
from aiogram.fsm.context import FSMContext
from aiogram.fsm.state import State, StatesGroup
from aiogram.types import (BotCommand, CallbackQuery, ChatAdministratorRights, InlineKeyboardButton, InlineKeyboardMarkup,
                           KeyboardButton, KeyboardButtonRequestChat, Message, ReactionTypeCustomEmoji,
                           ReactionTypeEmoji, ReplyKeyboardMarkup)
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("chbot")

TOKEN = os.environ["BOT_TOKEN"]
HELPERS = [t.strip() for t in os.getenv("HELPER_TOKENS", "").split(",") if t.strip()]
PROXY = os.getenv("PROXY", "").strip() or None
CA = os.getenv("CA_BUNDLE", "").strip() or None
DB_PATH = os.getenv("DB_PATH", str(Path(__file__).parent / "channels.db"))
MAX_EMOJIS = 50

BTN_ADD = "➕ إضافة قناة"
BTN_EMO = "🎭 الإيموجيات"
BTN_MY = "📡 قنواتي"
BTN_POLL = "📊 الاستطلاعات"
BTN_BOTS = "🤖 البوتات المساعدة"

# إيموجيات التفاعل المسموحة في تيليجرام (بدون FE0F)
ALLOWED = ("👍 👎 ❤ 🔥 🥰 👏 😁 🤔 🤯 😱 🤬 😢 🎉 🤩 🤮 💩 🙏 👌 🕊 🤡 🥱 🥴 😍 🐳 ❤‍🔥 🌚 🌭 💯 🤣 ⚡ 🍌 🏆 💔 🤨 😐 "
           "🍓 🍾 💋 🖕 😈 😴 😭 🤓 👻 👨‍💻 👀 🎃 🙈 😇 😨 🤝 ✍ 🤗 🫡 🎅 🎄 ☃ 💅 🤪 🗿 🆒 💘 🙉 🦄 😘 💊 🙊 😎 "
           "👾 🤷‍♂ 🤷 🤷‍♀ 😡").split()
ALLOWED_SORTED = sorted(ALLOWED, key=len, reverse=True)
PRESETS = ["👍", "❤", "🔥", "🥰", "👏", "🎉", "🤩", "😍", "💯", "⚡"]


def norm(e: str) -> str:
    return e.replace("️", "")


# ───────────────────────── قاعدة البيانات ─────────────────────────
db = sqlite3.connect(DB_PATH, check_same_thread=False)
db.row_factory = sqlite3.Row
db.executescript("""
CREATE TABLE IF NOT EXISTS channels(
  chat_id INTEGER PRIMARY KEY, owner_id INTEGER NOT NULL, title TEXT, username TEXT,
  emojis TEXT NOT NULL DEFAULT '[]', per_count INTEGER NOT NULL DEFAULT 1, active INTEGER NOT NULL DEFAULT 1,
  added_ts INTEGER NOT NULL DEFAULT (strftime('%s','now')));
CREATE TABLE IF NOT EXISTS helpers(token TEXT PRIMARY KEY, username TEXT);
CREATE TABLE IF NOT EXISTS users(uid INTEGER PRIMARY KEY, name TEXT, ts INTEGER DEFAULT (strftime('%s','now')));
""")
for _col in ("poll_active INTEGER NOT NULL DEFAULT 0", "poll_hours INTEGER NOT NULL DEFAULT 12", "poll_last INTEGER NOT NULL DEFAULT 0"):
    try:
        db.execute("ALTER TABLE channels ADD COLUMN " + _col)
    except sqlite3.OperationalError:
        pass
db.execute("CREATE TABLE IF NOT EXISTS polls(id INTEGER PRIMARY KEY AUTOINCREMENT, chat_id INTEGER, question TEXT, options TEXT)")
db.commit()


def my_channels(uid: int):
    return db.execute("SELECT * FROM channels WHERE owner_id=? ORDER BY added_ts", (uid,)).fetchall()


def get_channel(chat_id: int):
    return db.execute("SELECT * FROM channels WHERE chat_id=?", (chat_id,)).fetchone()


# ───────────────────────── النصوص ─────────────────────────
WELCOME = (
    "✨ <b>أهلاً بك في بوت التفاعل الذكي</b> ✨\n"
    "━━━━━━━━━━━━━━━━━━\n\n"
    "🚀 <b>حوّل قناتك إلى قناة نابضة بالتفاعل</b> — يرافق البوت قناتك ويتفاعل تلقائياً مع كل منشور جديد "
    "بالإيموجيات التي تختارها أنت.\n\n"
    "<b>📋 خطوات البدء:</b>\n\n"
    "<b>١</b> ➜ اضغط على زر <b>«➕ إضافة قناة»</b> واختر قناتك من القائمة\n"
    "<b>٢</b> ➜ أضف البوت <b>مشرفاً</b> في القناة وامنحه <b>الصلاحيات كاملة</b> ✅\n"
    "<b>٣</b> ➜ اضغط على زر <b>«🎭 الإيموجيات»</b> وحدّد الإيموجيات وعدد التفاعلات\n"
    "<b>٤</b> ➜ فعّل <b>«📊 الاستطلاعات»</b> لينشر البوت استطلاعات تلقائية تحرّك قناتك\n\n"
    "━━━━━━━━━━━━━━━━━━\n"
    "<blockquote>💡 تنبيه: يجب أن تكون أنت مالك القناة أو مشرفاً فيها حتى تتمكن من ربطها.</blockquote>"
)

# صلاحيات المشرف المطلوبة (كاملة)
FULL = dict(is_anonymous=False, can_manage_chat=True, can_delete_messages=True, can_manage_video_chats=True,
            can_restrict_members=True, can_promote_members=True, can_change_info=True, can_invite_users=True,
            can_post_messages=True, can_edit_messages=True, can_pin_messages=True, can_post_stories=True,
            can_edit_stories=True, can_delete_stories=True)


if "can_send_welcome_messages" in ChatAdministratorRights.model_fields:  # حسب إصدار aiogram
    FULL["can_send_welcome_messages"] = True


def main_kb() -> ReplyKeyboardMarkup:
    add = KeyboardButton(
        text=BTN_ADD,
        request_chat=KeyboardButtonRequestChat(
            request_id=1, chat_is_channel=True,
            user_administrator_rights=ChatAdministratorRights(**FULL),
            bot_administrator_rights=ChatAdministratorRights(**FULL),
            bot_is_member=False, request_title=True, request_username=True))
    return ReplyKeyboardMarkup(keyboard=[[add], [KeyboardButton(text=BTN_EMO), KeyboardButton(text=BTN_POLL)], [KeyboardButton(text=BTN_BOTS), KeyboardButton(text=BTN_MY)]],
                               resize_keyboard=True, input_field_placeholder="اختر من القائمة 👇")


RIGHTS = [("can_post_messages", "نشر الرسائل"), ("can_edit_messages", "تعديل الرسائل"),
          ("can_delete_messages", "حذف الرسائل"), ("can_invite_users", "دعوة المشتركين"),
          ("can_change_info", "تعديل معلومات القناة"), ("can_manage_chat", "إدارة القناة"),
          ("can_pin_messages", "تثبيت الرسائل")]


async def channel_card(bot: Bot, chat_id: int) -> tuple[str, bool]:
    """يبني بطاقة 'تم الاتصال'. يعيد (النص، هل البوت مشرف)"""
    me = await bot.get_chat_member(chat_id, bot.id)
    if me.status != ChatMemberStatus.ADMINISTRATOR:
        return "", False
    chat = await bot.get_chat(chat_id)
    try:
        count = await bot.get_chat_member_count(chat_id)
    except Exception:  # noqa: BLE001
        count = "—"
    owner_name, owner_line = "—", "—"
    try:
        for a in await bot.get_chat_administrators(chat_id):
            if a.status == ChatMemberStatus.CREATOR:
                u = a.user
                owner_name = u.full_name
                owner_line = f"@{u.username}" if u.username else f"<code>{u.id}</code>"
                break
    except Exception:  # noqa: BLE001
        pass
    got = [f"✅ {label}" for key, label in RIGHTS if getattr(me, key, False)]
    ident = f"@{chat.username}" if chat.username else f"<code>{chat.id}</code>"
    text = (
        "🎉 <b>تم الاتصال في قناتك بنجاح</b> ✅\n"
        "━━━━━━━━━━━━━━━━━━\n\n"
        "📡 <b>معلومات القناة</b> 👇\n"
        f"├ 🏷 <b>الاسم:</b> {chat.title}\n"
        f"├ 🆔 <b>المعرّف:</b> {ident}\n"
        f"└ 👥 <b>عدد المشتركين:</b> <code>{count}</code>\n\n"
        "🔑 <b>الصلاحيات التي حصلتُ عليها</b>\n"
        "<blockquote>" + ("\n".join(got) or "لا شيء") + "</blockquote>\n\n"
        "👑 <b>معلومات المؤسس</b>\n"
        f"├ 👤 <b>اسم المؤسس:</b> {owner_name}\n"
        f"└ 🛡 <b>المسؤول:</b> {owner_line}\n\n"
        "━━━━━━━━━━━━━━━━━━\n"
        "➡️ الخطوة التالية: اضغط <b>«🎭 الإيموجيات»</b> لتحديد التفاعلات."
    )
    return text, True


# ───────────────────────── الإيموجيات ─────────────────────────
class S(StatesGroup):
    custom = State()
    count = State()


def parse_emojis(m: Message) -> list[dict]:
    """يستخرج الإيموجيات المميزة (custom_emoji) والعادية المسموحة بترتيب الإرسال"""
    out, seen = [], set()
    text = m.text or ""
    raw = text.encode("utf-16-le")
    items = []
    spans = []
    for e in m.entities or []:
        if e.type == "custom_emoji":
            items.append((e.offset, {"t": "c", "v": e.custom_emoji_id}))
            spans.append((e.offset, e.offset + e.length))
    # إزالة المميّز من النص ثم البحث عن العادية
    keep = bytearray()
    for i in range(len(raw) // 2):
        if not any(a <= i < b for a, b in spans):
            keep += raw[2 * i:2 * i + 2]
    rest = bytes(keep).decode("utf-16-le", "ignore").replace("️", "")
    i = 0
    pos_items = []
    while i < len(rest):
        for em in ALLOWED_SORTED:
            if rest.startswith(em, i):
                pos_items.append((i + 10_000_000, {"t": "e", "v": em}))  # بعد المميّز
                i += len(em)
                break
        else:
            i += 1
    for _, it in sorted(items, key=lambda x: x[0]) + pos_items:
        k = (it["t"], it["v"])
        if k not in seen:
            seen.add(k)
            out.append(it)
    return out[:MAX_EMOJIS]


def emo_label(it: dict) -> str:
    return it["v"] if it["t"] == "e" else "💎"


def pick_kb(chosen: list[str]) -> InlineKeyboardMarkup:
    rows, row = [], []
    for e in PRESETS:
        row.append(InlineKeyboardButton(text=(f"✅{e}" if e in chosen else e), callback_data=f"pe:{e}"))
        if len(row) == 5:
            rows.append(row)
            row = []
    rows.append([InlineKeyboardButton(text="✨ الإيموجيات المخصصة", callback_data="pc")])
    rows.append([InlineKeyboardButton(text="💾 حفظ ومتابعة", callback_data="ps")])
    return InlineKeyboardMarkup(inline_keyboard=rows)


def count_kb() -> InlineKeyboardMarkup:
    nums = [1, 2, 3, 5, 10, 20, 50, 100]
    rows = [[InlineKeyboardButton(text=str(n), callback_data=f"cn:{n}") for n in nums[:4]],
            [InlineKeyboardButton(text=str(n), callback_data=f"cn:{n}") for n in nums[4:]]]
    return InlineKeyboardMarkup(inline_keyboard=rows)


def chan_pick_kb(rows, prefix: str) -> InlineKeyboardMarkup:
    return InlineKeyboardMarkup(inline_keyboard=[[InlineKeyboardButton(text=f"📡 {r['title']}",
                                                                      callback_data=f"{prefix}:{r['chat_id']}")] for r in rows])


router = Router()


@router.message(CommandStart())
async def start(m: Message, state: FSMContext):
    await state.clear()
    db.execute("INSERT OR IGNORE INTO users(uid,name) VALUES(?,?)", (m.from_user.id, m.from_user.full_name))
    db.commit()
    await m.answer(WELCOME, reply_markup=main_kb())


@router.message(F.chat_shared)
async def shared(m: Message, bot: Bot):
    chat_id = m.chat_shared.chat_id
    uid = m.from_user.id
    try:
        text, ok = await channel_card(bot, chat_id)
    except Exception as e:  # noqa: BLE001
        log.warning("shared fail: %s", e)
        ok, text = False, ""
    if not ok:
        await m.answer("⚠️ <b>لم يتم الربط بعد</b>\n\nالبوت ليس مشرفاً في هذه القناة. أضفه <b>مشرفاً بصلاحيات كاملة</b> "
                       "ثم اضغط «➕ إضافة قناة» واختر القناة مرة أخرى.", reply_markup=main_kb())
        return
    try:  # يجب أن يكون المستخدم مالكاً أو مشرفاً
        mem = await bot.get_chat_member(chat_id, uid)
        if mem.status not in (ChatMemberStatus.CREATOR, ChatMemberStatus.ADMINISTRATOR):
            raise PermissionError
    except Exception:  # noqa: BLE001
        await m.answer("⛔ يجب أن تكون <b>مالك القناة أو مشرفاً</b> فيها لتربطها.", reply_markup=main_kb())
        return
    chat = await bot.get_chat(chat_id)
    db.execute("INSERT INTO channels(chat_id,owner_id,title,username) VALUES(?,?,?,?) "
               "ON CONFLICT(chat_id) DO UPDATE SET owner_id=excluded.owner_id,title=excluded.title,username=excluded.username",
               (chat_id, uid, chat.title, chat.username))
    db.commit()
    await m.answer(text, reply_markup=main_kb())


def is_admin(uid: int) -> bool:
    ids = {int(x) for x in os.getenv("ADMIN_IDS", "").replace(" ", "").split(",") if x.isdigit()}
    if ids:
        return uid in ids
    r = db.execute("SELECT uid FROM users ORDER BY ts, rowid LIMIT 1").fetchone()
    return bool(r) and r["uid"] == uid


@router.message(Command("addhelper"))
async def add_helper(m: Message, bot: Bot):
    """/addhelper TOKEN — يضيف بوتاً مساعداً (كل بوت = تفاعل واحد إضافي على كل منشور)"""
    if not is_admin(m.from_user.id):
        return
    parts = (m.text or "").split(maxsplit=1)
    try:
        await m.delete()  # حذف الرسالة لإخفاء التوكن
    except Exception:  # noqa: BLE001
        pass
    if len(parts) < 2:
        await m.answer("أرسل: <code>/addhelper TOKEN</code>\nأنشئ بوتات من @BotFather ثم أضفها <b>مشرفة</b> في قناتك.")
        return
    tok = parts[1].strip()
    hb = make_bot(tok)
    try:
        me = await hb.get_me()
    except Exception:  # noqa: BLE001
        await hb.session.close()
        await m.answer("⛔ التوكن غير صالح.")
        return
    if tok == TOKEN or any(h.token == tok for h in HELPER_BOTS):
        await hb.session.close()
        await m.answer("ℹ️ هذا البوت مضاف مسبقاً.")
        return
    HELPER_BOTS.append(hb)
    USERNAMES[hb.id] = me.username
    db.execute("INSERT OR IGNORE INTO helpers(token,username) VALUES(?,?)", (tok, me.username))
    db.commit()
    missing = []
    for r in my_channels(m.from_user.id):
        try:
            mem = await hb.get_chat_member(r["chat_id"], hb.id)
            if mem.status != ChatMemberStatus.ADMINISTRATOR:
                missing.append(r["title"])
        except Exception:  # noqa: BLE001
            missing.append(r["title"])
    msg = f"✅ تمت إضافة البوت المساعد @{me.username}\n🤖 إجمالي البوتات الآن: <b>{1 + len(HELPER_BOTS)}</b> = تفاعلات لكل منشور."
    if missing:
        msg += "\n\n⚠️ أضفه <b>مشرفاً</b> في: " + "، ".join(missing)
    await m.answer(msg)


@router.message(F.text == BTN_MY)
async def mine(m: Message):
    rows = my_channels(m.from_user.id)
    if not rows:
        await m.answer("📭 لا توجد قنوات مربوطة بعد.\nاضغط «➕ إضافة قناة» للبدء.")
        return
    lines = []
    for r in rows:
        ems = " ".join(emo_label(i) for i in json.loads(r["emojis"])) or "—"
        lines.append(f"📡 <b>{r['title']}</b>\n   🎭 {ems}\n   🔁 {r['per_count']} لكل إيموجي")
    await m.answer("<b>📡 قنواتك المربوطة</b>\n━━━━━━━━━━━━━━━━━━\n\n" + "\n\n".join(lines))


@router.message(F.text == BTN_EMO)
async def emo_menu(m: Message, state: FSMContext):
    rows = my_channels(m.from_user.id)
    if not rows:
        await m.answer("📭 اربط قناة أولاً بالضغط على «➕ إضافة قناة».")
        return
    if len(rows) == 1:
        await begin_pick(m, state, rows[0]["chat_id"])
    else:
        await m.answer("📡 <b>اختر القناة:</b>", reply_markup=chan_pick_kb(rows, "ch"))


async def begin_pick(m: Message, state: FSMContext, chat_id: int):
    await state.update_data(chat_id=chat_id, chosen=[], custom=[])
    await m.answer("🎭 <b>اختر الإيموجيات</b>\n━━━━━━━━━━━━━━━━━━\n"
                   "اختر من الأزرار الجاهزة أو اضغط <b>«✨ الإيموجيات المخصصة»</b> وأرسل حتى "
                   f"<b>{MAX_EMOJIS}</b> إيموجي (عادي أو مميز).", reply_markup=pick_kb([]))


@router.callback_query(F.data.startswith("ch:"))
async def cb_chan(c: CallbackQuery, state: FSMContext):
    await c.answer()
    await begin_pick(c.message, state, int(c.data.split(":")[1]))


@router.callback_query(F.data.startswith("pe:"))
async def cb_toggle(c: CallbackQuery, state: FSMContext):
    d = await state.get_data()
    if "chat_id" not in d:
        await c.answer("ابدأ من زر الإيموجيات", show_alert=True)
        return
    e = c.data[3:]
    ch = d.get("chosen", [])
    ch.remove(e) if e in ch else ch.append(e)
    await state.update_data(chosen=ch)
    await c.message.edit_reply_markup(reply_markup=pick_kb(ch))
    await c.answer()


@router.callback_query(F.data == "pc")
async def cb_custom(c: CallbackQuery, state: FSMContext):
    await state.set_state(S.custom)
    await c.message.answer(f"✨ أرسل الآن الإيموجيات التي تريدها في رسالة واحدة (حتى <b>{MAX_EMOJIS}</b>).\n"
                           "<blockquote>• القنوات المميزة: تعمل الإيموجيات المميزة 💎\n"
                           "• القنوات العادية: تعمل الإيموجيات العادية فقط</blockquote>")
    await c.answer()


@router.message(S.custom, F.text)
async def got_custom(m: Message, state: FSMContext):
    items = parse_emojis(m)
    if not items:
        await m.answer("⚠️ لم أجد إيموجيات صالحة للتفاعل. أرسل إيموجيات عادية مدعومة أو مميزة.")
        return
    d = await state.get_data()
    await state.update_data(custom=items)
    await state.set_state(None)
    shown = " ".join(emo_label(i) for i in items)
    await m.answer(f"✅ تم استلام <b>{len(items)}</b> إيموجي:\n{shown}\n\nاضغط «💾 حفظ ومتابعة» في الرسالة السابقة، "
                   "أو أضف المزيد من الأزرار.", reply_markup=pick_kb(d.get("chosen", [])))


@router.callback_query(F.data == "ps")
async def cb_save(c: CallbackQuery, state: FSMContext):
    d = await state.get_data()
    items = [{"t": "e", "v": e} for e in d.get("chosen", [])] + d.get("custom", [])
    items = items[:MAX_EMOJIS]
    if not items:
        await c.answer("اختر إيموجي واحداً على الأقل", show_alert=True)
        return
    await state.update_data(final=items)
    await state.set_state(S.count)
    await c.message.answer(f"🔢 <b>كم تريد تفاعلاً على كل إيموجي؟</b>\nاختر رقماً أو أرسله.", reply_markup=count_kb())
    await c.answer()


async def finish(msg: Message, state: FSMContext, n: int, bot: Bot):
    d = await state.get_data()
    items, chat_id = d["final"], d["chat_id"]
    db.execute("UPDATE channels SET emojis=?, per_count=?, active=1 WHERE chat_id=?",
               (json.dumps(items, ensure_ascii=False), n, chat_id))
    db.commit()
    await state.clear()
    bots = 1 + len(HELPERS)
    want = n * len(items)
    note = ""
    if want > bots:
        note = (f"\n\n<blockquote>⚠️ تيليجرام يسمح لكل بوت بتفاعل واحد فقط على المنشور. المتاح الآن <b>{bots}</b> بوت، "
                f"فسيصل التفاعل الفعلي إلى <b>{bots}</b> لكل منشور. لزيادته أنشئ بوتات من @BotFather وأضفها بالأمر <code>/addhelper TOKEN</code> ثم اجعلها مشرفة في القناة.</blockquote>")
    await msg.answer("🎊 <b>تم حفظ الإعدادات بنجاح</b>\n━━━━━━━━━━━━━━━━━━\n"
                     f"🎭 الإيموجيات: {' '.join(emo_label(i) for i in items)}\n"
                     f"🔁 التفاعل لكل إيموجي: <b>{n}</b>\n\n"
                     "✅ البوت الآن يرافق قناتك ويتفاعل مع كل منشور جديد تلقائياً." + note, reply_markup=main_kb())


@router.callback_query(F.data.startswith("cn:"), S.count)
async def cb_count(c: CallbackQuery, state: FSMContext, bot: Bot):
    await c.answer()
    await finish(c.message, state, int(c.data[3:]), bot)


@router.message(S.count, F.text.regexp(r"^\d{1,4}$"))
async def txt_count(m: Message, state: FSMContext, bot: Bot):
    n = max(1, min(int(m.text), 1000))
    await finish(m, state, n, bot)


# ───────────────────────── الاستطلاعات التلقائية ─────────────────────────
POLL_BANK = [
    ("🔥 ما رأيك بمحتوى القناة؟", ["رائع جداً 😍", "جيد 👍", "يحتاج تطوير 🤔"]),
    ("⏰ متى تفضّل أن ننشر المحتوى الجديد؟", ["الصباح ☀️", "الظهيرة 🌤", "المساء 🌆", "الليل 🌙"]),
    ("🎯 ما نوع المحتوى الذي تريد المزيد منه؟", ["معلومات مفيدة 📚", "ترفيه 😂", "عروض وأخبار 📣", "كل ما سبق ✨"]),
    ("💬 هل تتابع القناة يومياً؟", ["نعم يومياً ✅", "أحياناً 🕐", "أول مرة 👋"]),
    ("⭐ قيّم تجربتك مع القناة", ["⭐⭐⭐⭐⭐", "⭐⭐⭐⭐", "⭐⭐⭐", "⭐⭐"]),
    ("🤝 هل رشّحت القناة لأصدقائك؟", ["نعم ✅", "سأفعل قريباً 🔜", "لا بعد 🙈"]),
    ("🌟 ما أكثر ما يعجبك في القناة؟", ["التنوع 🎨", "الجودة 💎", "سرعة النشر ⚡", "التفاعل 💬"]),
    ("📅 كم مرة تريد منشورات في اليوم؟", ["١–٢ 📌", "٣–٥ 📚", "أكثر من ٥ 🚀"]),
    ("😍 أي إيموجي يعبّر عن مزاجك اليوم؟", ["😎", "🥳", "😴", "🤯"]),
    ("🏆 صوّت: أفضل فقرة في القناة؟", ["الأخبار 📰", "المسابقات 🎁", "النصائح 💡", "الميمز 😂"]),
]


class P(StatesGroup):
    add = State()


def poll_panel(r) -> tuple[str, InlineKeyboardMarkup]:
    n = db.execute("SELECT COUNT(*) c FROM polls WHERE chat_id=?", (r["chat_id"],)).fetchone()["c"]
    st = "🟢 مفعّلة" if r["poll_active"] else "🔴 متوقفة"
    text = ("📊 <b>الاستطلاعات التلقائية</b>\n━━━━━━━━━━━━━━━━━━\n"
            f"📡 القناة: <b>{r['title']}</b>\n"
            f"⚙️ الحالة: {st}\n"
            f"⏱ كل: <b>{r['poll_hours']}</b> ساعة\n"
            f"📝 استطلاعاتك المخصصة: <b>{n}</b> (+ {len(POLL_BANK)} جاهزة)")
    c = r["chat_id"]
    hours = [InlineKeyboardButton(text=(f"✅{h}س" if h == r["poll_hours"] else f"{h}س"), callback_data=f"ph:{c}:{h}")
             for h in (3, 6, 12, 24)]
    kb = InlineKeyboardMarkup(inline_keyboard=[
        [InlineKeyboardButton(text=("⏸ إيقاف" if r["poll_active"] else "▶️ تفعيل"), callback_data=f"pt:{c}")],
        hours,
        [InlineKeyboardButton(text="➕ إضافة استطلاع", callback_data=f"pa:{c}"),
         InlineKeyboardButton(text="🚀 نشر الآن", callback_data=f"pn:{c}")]])
    return text, kb


async def show_poll(msg: Message, chat_id: int, edit: bool = False):
    r = get_channel(chat_id)
    text, kb = poll_panel(r)
    await (msg.edit_text(text, reply_markup=kb) if edit else msg.answer(text, reply_markup=kb))


@router.message(F.text == BTN_POLL)
async def poll_menu(m: Message):
    rows = my_channels(m.from_user.id)
    if not rows:
        await m.answer("📭 اربط قناة أولاً بالضغط على «➕ إضافة قناة».")
    elif len(rows) == 1:
        await show_poll(m, rows[0]["chat_id"])
    else:
        await m.answer("📡 <b>اختر القناة:</b>", reply_markup=chan_pick_kb(rows, "pl"))


def owned(uid: int, chat_id: int):
    r = get_channel(chat_id)
    return r if r and r["owner_id"] == uid else None


@router.callback_query(F.data.startswith("pl:"))
async def cb_pl(c: CallbackQuery):
    await c.answer()
    if owned(c.from_user.id, int(c.data[3:])):
        await show_poll(c.message, int(c.data[3:]))


@router.callback_query(F.data.startswith("pt:"))
async def cb_pt(c: CallbackQuery):
    cid = int(c.data[3:])
    r = owned(c.from_user.id, cid)
    if not r:
        return await c.answer()
    db.execute("UPDATE channels SET poll_active=?, poll_last=? WHERE chat_id=?",
               (0 if r["poll_active"] else 1, int(time.time()), cid))
    db.commit()
    await c.answer("تم ✅")
    await show_poll(c.message, cid, edit=True)


@router.callback_query(F.data.startswith("ph:"))
async def cb_ph(c: CallbackQuery):
    _, cid, h = c.data.split(":")
    if not owned(c.from_user.id, int(cid)):
        return await c.answer()
    db.execute("UPDATE channels SET poll_hours=? WHERE chat_id=?", (int(h), int(cid)))
    db.commit()
    await c.answer("تم ✅")
    await show_poll(c.message, int(cid), edit=True)


@router.callback_query(F.data.startswith("pa:"))
async def cb_pa(c: CallbackQuery, state: FSMContext):
    cid = int(c.data[3:])
    if not owned(c.from_user.id, cid):
        return await c.answer()
    await state.set_state(P.add)
    await state.update_data(poll_chat=cid)
    await c.message.answer("📝 أرسل الاستطلاع بهذا الشكل (كل سطر):\n"
                           "<blockquote>السؤال\nالخيار الأول\nالخيار الثاني\nالخيار الثالث</blockquote>\n"
                           "من خيارين إلى 10 خيارات.")
    await c.answer()


@router.message(P.add, F.text)
async def got_poll(m: Message, state: FSMContext):
    lines = [x.strip() for x in m.text.splitlines() if x.strip()]
    if len(lines) < 3 or len(lines) > 11 or len(lines[0]) > 300 or any(len(x) > 100 for x in lines[1:]):
        await m.answer("⚠️ الصيغة غير صحيحة: سطر للسؤال (≤300 حرف) ثم من 2 إلى 10 خيارات (≤100 حرف لكل خيار).")
        return
    d = await state.get_data()
    db.execute("INSERT INTO polls(chat_id,question,options) VALUES(?,?,?)",
               (d["poll_chat"], lines[0], json.dumps(lines[1:], ensure_ascii=False)))
    db.commit()
    await state.clear()
    await m.answer("✅ تمت إضافة الاستطلاع، وسيدخل في الدورة التلقائية.", reply_markup=main_kb())
    await show_poll(m, d["poll_chat"])


async def send_auto_poll(bot: Bot, chat_id: int) -> bool:
    custom = [(r["question"], json.loads(r["options"])) for r in
              db.execute("SELECT question,options FROM polls WHERE chat_id=?", (chat_id,))]
    q, opts = random.choice(custom + POLL_BANK)
    try:
        await bot.send_poll(chat_id, q, options=opts, is_anonymous=True)
        return True
    except Exception as e:  # noqa: BLE001
        log.warning("poll fail %s: %s", chat_id, e)
        return False


@router.callback_query(F.data.startswith("pn:"))
async def cb_pn(c: CallbackQuery, bot: Bot):
    cid = int(c.data[3:])
    if not owned(c.from_user.id, cid):
        return await c.answer()
    ok = await send_auto_poll(bot, cid)
    await c.answer("🚀 تم نشر الاستطلاع" if ok else "⛔ تعذّر النشر: تأكد أن البوت مشرف ويملك صلاحية النشر", show_alert=not ok)


async def poll_scheduler(bot: Bot):
    while True:
        await asyncio.sleep(60)
        try:
            now = int(time.time())
            for r in db.execute("SELECT * FROM channels WHERE poll_active=1 AND active=1").fetchall():
                if now - r["poll_last"] >= r["poll_hours"] * 3600:
                    await send_auto_poll(bot, r["chat_id"])
                    db.execute("UPDATE channels SET poll_last=? WHERE chat_id=?", (now, r["chat_id"]))
                    db.commit()
        except Exception as e:  # noqa: BLE001
            log.warning("scheduler: %s", e)


# ───────────────────────── الأوامر ─────────────────────────
COMMANDS = [("start", "🏠 القائمة الرئيسية"), ("channels", "📡 قنواتي المربوطة"), ("emojis", "🎭 ضبط الإيموجيات"),
            ("polls", "📊 الاستطلاعات التلقائية"), ("bots", "🤖 البوتات المساعدة"), ("status", "📈 حالة البوت والتفاعل"), ("help", "ℹ️ المساعدة")]

HELP = ("ℹ️ <b>أوامر البوت</b>\n━━━━━━━━━━━━━━━━━━\n"
        + "\n".join(f"/{c} — {d}" for c, d in COMMANDS)
        + "\n\n<blockquote>لإضافة قناة اضغط «➕ إضافة قناة» من القائمة (/start).</blockquote>")


@router.message(Command("help"))
async def cmd_help(m: Message):
    await m.answer(HELP, reply_markup=main_kb())


@router.message(Command("channels"))
async def cmd_channels(m: Message):
    await mine(m)


@router.message(Command("emojis"))
async def cmd_emojis(m: Message, state: FSMContext):
    await state.clear()
    await emo_menu(m, state)


@router.message(Command("polls"))
async def cmd_polls(m: Message, state: FSMContext):
    await state.clear()
    await poll_menu(m)


@router.message(Command("status"))
async def cmd_status(m: Message):
    rows = my_channels(m.from_user.id)
    bots = 1 + len(HELPER_BOTS)
    lines = [f"🤖 البوتات العاملة: <b>{bots}</b> (تفاعل لكل منشور حتى <b>{bots}</b>)"]
    if not rows:
        lines.append("📭 لا توجد قنوات مربوطة.")
    for r in rows:
        n_em = len(json.loads(r["emojis"]))
        total = min(bots, n_em * r["per_count"])
        lines.append(f"\n📡 <b>{r['title']}</b>\n├ 🎭 إيموجيات: <b>{n_em}</b> × {r['per_count']}\n"
                     f"├ ✅ التفاعل الفعلي لكل منشور: <b>{total}</b>\n"
                     f"├ 🔄 المرافقة: {'🟢 تعمل' if r['active'] else '🔴 متوقفة'}\n"
                     f"└ 📊 الاستطلاعات: {'🟢 كل ' + str(r['poll_hours']) + ' ساعة' if r['poll_active'] else '🔴 متوقفة'}")
    await m.answer("📈 <b>حالة البوت</b>\n━━━━━━━━━━━━━━━━━━\n" + "\n".join(lines))


# ───────────────────────── قسم البوتات المساعدة ─────────────────────────
BOTS_PAGE = 10
ADMIN_LINK = "https://t.me/{u}?startchannel=true&admin=manage_chat+change_info+post_messages+edit_messages+delete_messages+invite_users"


async def is_admin_in(b: Bot, chat_id: int) -> bool:
    try:
        return (await b.get_chat_member(chat_id, b.id)).status == ChatMemberStatus.ADMINISTRATOR
    except Exception:  # noqa: BLE001
        return False


async def bots_view(chat_id: int, page: int):
    allb = [B_MAIN] + HELPER_BOTS
    flags = await asyncio.gather(*[is_admin_in(b, chat_id) for b in allb])
    done = sum(flags)
    pages = max(1, -(-len(allb) // BOTS_PAGE))
    page = max(0, min(page, pages - 1))
    r = get_channel(chat_id)
    text = ("🤖 <b>البوتات المساعدة</b>\n━━━━━━━━━━━━━━━━━━\n"
            f"📡 القناة: <b>{r['title']}</b>\n"
            f"👥 إجمالي البوتات: <b>{len(allb)}</b> (مع البوت الأساسي)\n"
            f"✅ مشرفة في القناة: <b>{done}</b>  |  ➕ تحتاج إضافة: <b>{len(allb) - done}</b>\n\n"
            "<blockquote>اضغط على أي بوت ➕ لإضافته <b>مشرفاً</b> في قناتك بصلاحيات كاملة.</blockquote>\n"
            f"📄 صفحة {page + 1}/{pages}")
    rows, row = [], []
    for i in range(page * BOTS_PAGE, min(len(allb), (page + 1) * BOTS_PAGE)):
        u = USERNAMES.get(allb[i].id) or str(allb[i].id)
        tag = "👑" if i == 0 else ("✅" if flags[i] else "➕")
        row.append(InlineKeyboardButton(text=f"{tag} @{u}", url=ADMIN_LINK.format(u=u)))
        if len(row) == 2:
            rows.append(row)
            row = []
    if row:
        rows.append(row)
    nav = []
    if page > 0:
        nav.append(InlineKeyboardButton(text="◀️ السابق", callback_data=f"bp:{chat_id}:{page - 1}"))
    nav.append(InlineKeyboardButton(text="🔄 تحديث", callback_data=f"bp:{chat_id}:{page}"))
    if page < pages - 1:
        nav.append(InlineKeyboardButton(text="التالي ▶️", callback_data=f"bp:{chat_id}:{page + 1}"))
    rows.append(nav)
    return text, InlineKeyboardMarkup(inline_keyboard=rows)


@router.message(F.text == BTN_BOTS)
async def bots_menu(m: Message):
    rows = my_channels(m.from_user.id)
    if not rows:
        await m.answer("📭 اربط قناة أولاً بالضغط على «➕ إضافة قناة».")
    elif len(rows) == 1:
        t, kb = await bots_view(rows[0]["chat_id"], 0)
        await m.answer(t, reply_markup=kb)
    else:
        await m.answer("📡 <b>اختر القناة:</b>", reply_markup=chan_pick_kb(rows, "bc"))


@router.message(Command("bots"))
async def cmd_bots(m: Message):
    await bots_menu(m)


@router.callback_query(F.data.startswith("bc:"))
async def cb_bc(c: CallbackQuery):
    cid = int(c.data[3:])
    if not owned(c.from_user.id, cid):
        return await c.answer()
    await c.answer()
    t, kb = await bots_view(cid, 0)
    await c.message.answer(t, reply_markup=kb)


@router.callback_query(F.data.startswith("bp:"))
async def cb_bp(c: CallbackQuery):
    _, cid, pg = c.data.split(":")
    if not owned(c.from_user.id, int(cid)):
        return await c.answer()
    await c.answer("🔄")
    t, kb = await bots_view(int(cid), int(pg))
    try:
        await c.message.edit_text(t, reply_markup=kb)
    except Exception:  # noqa: BLE001
        pass


# ───────────────────────── المرافقة التلقائية ─────────────────────────
def to_reaction(it: dict):
    return ReactionTypeCustomEmoji(custom_emoji_id=it["v"]) if it["t"] == "c" else ReactionTypeEmoji(emoji=it["v"])


USERNAMES: dict[int, str] = {}


def why(err: str) -> str:
    e = err.lower()
    if "chat not found" in e or "not enough rights" in e or "admin" in e or "kicked" in e or "forbidden" in e:
        return "missing"      # البوت ليس مشرفاً في القناة
    if "reaction_invalid" in e or "reaction" in e:
        return "reaction"     # الإيموجي غير مسموح في القناة
    return "other"


async def react(bot_obj: Bot, chat_id: int, msg_id: int, it: dict):
    """يعيد (اسم البوت، سبب الفشل أو None)"""
    name = USERNAMES.get(bot_obj.id, str(bot_obj.id))
    try:
        await bot_obj.set_message_reaction(chat_id, msg_id, [to_reaction(it)])
        return name, None
    except Exception as e:  # noqa: BLE001
        log.info("react fail %s by @%s: %s", it, name, e)
        return name, why(str(e))


async def post_reactions(owner_bot: Bot, owner_id: int, chat_id: int, msg_id: int, jobs: list):
    res = await asyncio.gather(*[react(a, chat_id, msg_id, it) for a, it in jobs])
    missing = sorted({n for n, r in res if r == "missing"})
    bad = [r for _, r in res if r in ("reaction", "other")]
    ok = sum(1 for _, r in res if r is None)
    msgs = []
    if missing and (chat_id, "missing") not in WARNED:
        WARNED.add((chat_id, "missing"))
        msgs.append(f"⚠️ <b>{len(missing)}</b> بوت لم يتمكن من التفاعل لأنه <b>ليس مشرفاً في القناة</b>:\n"
                    + " ".join("@" + n for n in missing[:40]) + "\n\nأضفها مشرفة في القناة (الصلاحيات الكاملة).")
    if bad and (chat_id, "bad") not in WARNED:
        WARNED.add((chat_id, "bad"))
        msgs.append("⚠️ بعض الإيموجيات رفضها تيليجرام في هذه القناة (قد تكون مميزة 💎 أو غير مسموحة). راجع إعدادات التفاعلات.")
    if ok and (chat_id, "ok") not in WARNED:
        WARNED.add((chat_id, "ok"))
        msgs.append(f"✅ نجح التفاعل: <b>{ok}</b> تفاعلاً على أول منشور.")
    for t in msgs:
        try:
            await owner_bot.send_message(owner_id, t)
        except Exception:  # noqa: BLE001
            pass


WARNED: set = set()
HELPER_BOTS: list[Bot] = []
B_MAIN: Bot = None  # type: ignore


@router.channel_post()
async def on_post(m: Message, bot: Bot):
    ch = get_channel(m.chat.id)
    if not ch or not ch["active"]:
        return
    items = json.loads(ch["emojis"])
    if not items:
        return
    # توزيع عادل: جولة لكل مرحلة تفاعل، فيأخذ كل إيموجي حصته قبل أن يتكرر أي إيموجي
    slots = [it for _ in range(ch["per_count"]) for it in items]
    actors = [bot] + HELPER_BOTS
    jobs = list(zip(actors, slots))
    asyncio.create_task(post_reactions(bot, ch["owner_id"], m.chat.id, m.message_id, jobs))


@router.my_chat_member()
async def on_my_status(u):
    if u.chat.type == "channel" and u.new_chat_member.status in ("left", "kicked"):
        db.execute("UPDATE channels SET active=0 WHERE chat_id=?", (u.chat.id,))
        db.commit()


def make_bot(token: str) -> Bot:
    session = AiohttpSession(proxy=PROXY) if PROXY else AiohttpSession()
    if CA:
        session._connector_init["ssl"] = ssl.create_default_context(cafile=CA)
    return Bot(token, session=session, default=DefaultBotProperties(parse_mode=ParseMode.HTML))


async def main():
    global B_MAIN
    bot = B_MAIN = make_bot(TOKEN)
    HELPER_BOTS.extend(make_bot(t) for t in HELPERS)
    HELPER_BOTS.extend(make_bot(r["token"]) for r in db.execute("SELECT token FROM helpers"))
    dp = Dispatcher()
    dp.include_router(router)
    for hb in [bot] + HELPER_BOTS:
        try:
            USERNAMES[hb.id] = (await hb.get_me()).username
        except Exception:  # noqa: BLE001
            pass
    await bot.set_my_commands([BotCommand(command=c, description=d) for c, d in COMMANDS])
    asyncio.create_task(poll_scheduler(bot))
    me = await bot.get_me()
    log.info("started @%s with %d helper bots", me.username, len(HELPER_BOTS))
    await dp.start_polling(bot, allowed_updates=["message", "callback_query", "channel_post", "my_chat_member"])


if __name__ == "__main__":
    asyncio.run(main())
