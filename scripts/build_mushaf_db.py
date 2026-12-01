#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Builds app/src/main/assets/quran_tajweed.db (114 Surahs, 6236 Ayahs, 604 Pages)
in Uthmanic Hafs script with Tajweed annotations + Lafz al-Jalalah & Raa rules
+ Noon Sakinah (1-word / 2-words) vs Tanween sub-classification
+ downloads Uthmanic TTF font & Arabic UI font.

Primary source : AlQuran Cloud API (quran-tajweed, Hafs Uthmanic)
Fallback source: Quran.com API v4 (uthmani_tajweed, Hafs Uthmanic)
Uses Python standard library only (no pip dependencies required).
"""

import html
from html.parser import HTMLParser
import json
import os
import re
import sqlite3
import sys
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
import urllib.request
import urllib.error

OUT_DB = os.path.join("app", "src", "main", "assets", "quran_tajweed.db")
OUT_FONT = os.path.join("app", "src", "main", "assets", "fonts", "uthmanic.ttf")
OUT_UI_FONT = os.path.join("app", "src", "main", "assets", "fonts", "ui_arabic.ttf")
UI_FONT_URLS = [
    "https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/static/Cairo-Medium.ttf",
    "https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/static/Cairo-Regular.ttf",
    "https://raw.githubusercontent.com/google/fonts/main/ofl/tajawal/Tajawal-Regular.ttf",
]

# Unified Tajweed rules catalog
# (code, name_ar, category, color_hex, description, default_visible, sort_order)
RULES_CATALOG = [
    ("madd_lazim", "مد لازم (6 حركات)", "المدود", "#991B1B",
     "مد لازم يُمد 6 حركات لزوماً لمجيء سكون أصلي بعد حرف المد وصلاً ووقفاً (كلمي مثقل ومخفف، وحرفي مثقل ومخفف؛ ويُستثنى حرف العين فيُمد 4 أو 6).", 1, 1),
    ("madd_muttasil", "مد واجب متصل (4–5 حركات)", "المدود", "#DC2626",
     "اجتماع حرف المد والهمزة في كلمة واحدة؛ يُمد 4 أو 5 حركات وجوباً عند حفص من طريق الشاطبية، ويجوز 6 حركات وقفاً إذا تطرّفت الهمزة.", 1, 2),
    ("madd_munfasil", "مد جائز منفصل (4–5 حركات)", "المدود", "#EA580C",
     "مجيء حرف المد في آخر كلمة والهمزة في أول الكلمة التالية (حقيقياً نحو: بِمَآ أُنزِلَ، أو حكمياً متصلاً رسماً نحو: يَٰٓأَيُّهَا وهَٰٓؤُلَآءِ)؛ يُمد 4 أو 5 حركات من طريق الشاطبية.", 1, 3),
    ("madd_silah_kubra", "مد الصلة الكبرى (4–5 حركات)", "المدود", "#E11D48",
     "مدّ هاء الضمير الموصولة بواو أو ياء صغيرة إذا جاء بعدها همزة قطع في الكلمة التالية (نحو: مَالَهُۥٓ أَخْلَدَهُ، بِهِۦٓ إِلَّا)؛ يُلحق بالمنفصل ويُمد 4 أو 5 حركات.", 1, 4),
    ("madd_arid", "مد عارض للسكون (2/4/6 وقفاً)", "المدود", "#F59E0B",
     "مجيء سكون عارض للوقف بعد حرف المد (نحو: الْعَالَمِينَ، الرَّحِيمِ)؛ يجوز فيه وقفاً القصر (2) أو التوسط (4) أو الطول (6 حركات).", 1, 5),
    ("madd_leen", "مد اللين العارض للسكون (2/4/6 وقفاً)", "المدود", "#D97706",
     "مجيء سكون عارض للوقف بعد واو أو ياء ساكنة مفتوح ما قبلها (نحو: خَوْفٍ، الْبَيْتِ، قُرَيْشٍ)؛ يجوز فيه وقفاً 2 أو 4 أو 6 حركات ولا مدّ فيه وصلاً.", 1, 6),
    ("madd_silah_sughra", "مد الصلة الصغرى (حركتان)", "المدود", "#B45309",
     "مدّ هاء الضمير الغائب الواقعة بين متحركين دون همزة قطع بعدها بمقدار حركتين وصلاً (نحو: لَهُۥ مَا، بِهِۦ بَصِيرًا)، ويُلحق بها ﴿وَيَخْلُدْ فِيهِۦ مُهَانًا﴾ عند حفص.", 1, 7),
    ("madd_badal", "مد البدل (حركتان)", "المدود", "#9333EA",
     "تقدّم الهمز على حرف المدّ في كلمة واحدة دون همز أو سكون بعده (نحو: ءَامَنُوا، إِيمَٰنًا، أُوتُوا)؛ يُمد عند حفص حركتين.", 0, 8),
    ("madd_iwad", "مد العوض (حركتان وقفاً)", "المدود", "#A16207",
     "الوقف على التنوين المنصوب بألف مدية بمقدار حركتين (نحو: عَلِيمًا، أَفْوَاجًا، شَيْـًٔا)، ويُستثنى التنوين على التاء المربوطة (نحو: رَحْمَةً) فتُبدل هاءً ساكنة.", 0, 9),
    ("madd_tabii", "مد طبيعي أصلي (حركتان)", "المدود", "#CA8A04",
     "المد الأصلي الذي لا يتوقف على همز أو سكون ويُمد حركتين، ويشمل الطبيعي الكلمي والطبيعي الحرفي في فواتح السور (حَيٌّ طَهُرَ) ومد التمكين والألفات السبع وقفاً.", 0, 10),
    ("ghunnah", "غنة مشددة (حركتان)", "الغنة والنون والميم", "#15803D",
     "غنة ظاهرة بمقدار حركتين في النون والميم المشددتين.", 1, 11),
    ("ikhfa_haqiqi", "إخفاء حقيقي", "النون الساكنة والتنوين", "#16A34A",
     "نطق النون الساكنة أو التنوين بحالة بين الإظهار والإدغام مع غنة حركتين عند حروف الإخفاء الخمسة عشر.", 1, 12),
    ("ikhfa_shafawi", "إخفاء شفوي", "الميم الساكنة", "#059669",
     "إخفاء الميم الساكنة بغنة حركتين عند ملاقاتها حرف الباء بتلامس خفيف للشفتين.", 1, 13),
    ("iqlab", "إقلاب (قلب)", "النون الساكنة والتنوين", "#0284C7",
     "قلب النون الساكنة أو التنوين ميماً مخفاة بغنة حركتين عند حرف الباء بتلامس خفيف للشفتين.", 1, 14),
    ("idgham_ghunnah", "إدغام بغنة", "النون الساكنة والتنوين", "#0D9488",
     "إدخال النون الساكنة أو التنوين في أحد حروف (ينمو) مع غنة حركتين.", 1, 15),
    ("idgham_shafawi", "إدغام شفوي (متماثلين)", "الميم الساكنة", "#0F766E",
     "إدغام الميم الساكنة في ميم متحركة لتصيرا ميماً واحدة مشددة بغنة حركتين.", 1, 16),
    ("idgham_no_ghunnah", "إدغام بغير غنة", "النون الساكنة والتنوين", "#64748B",
     "إدغام كامل للنون الساكنة أو التنوين في اللام أو الراء بغير غنة.", 1, 17),
    ("idgham_mutajanisayn", "إدغام متجانسين", "الإدغام", "#475569",
     "إدغام حرفين اتحدا مخرجاً واختلفا صفةً.", 1, 18),
    ("idgham_mutaqaribayn", "إدغام متقاربين", "الإدغام", "#6B7280",
     "إدغام حرفين تقاربا مخرجاً وصفةً.", 1, 19),
    ("qalqalah_sughra", "قلقلة صغرى", "صفات الحروف", "#0EA5E9",
     "اضطراب صوت أحد حروف القلقلة (ق ط ب ج د) الساكن سكوناً أصلياً في وسط الكلمة أو في آخر كلمة وسط الآية وصلاً (وتصير كبرى عند الوقف عليها).", 1, 20),
    ("qalqalah_kubra", "قلقلة كبرى", "صفات الحروف", "#1D4ED8",
     "قلقلة أحد حروف (ق ط ب ج د) الموقوف عليه في آخر الآية أو عند علامة وقف (ساكناً أصلاً أو مسكّناً للوقف)، وتكون أشدّ قوةً إذا كان مشدداً (كبرى مشددة / أكبر) نحو: وَتَبَّ، بِالْحَقِّ.", 1, 21),
    ("izhar_halqi", "إظهار حلقي", "النون الساكنة والتنوين", "#047857",
     "إخراج النون الساكنة أو التنوين بوضوح دون غنة زائدة عند أحد حروف الحلق الستة (ء هـ ع ح غ خ).", 0, 22),
    ("izhar_mutlaq", "إظهار مطلق (مستثنى)", "النون الساكنة والتنوين", "#7C3AED",
     "اجتماع النون الساكنة وحرف الإدغام في كلمة واحدة (الدنيا، بنيان، صنوان، قنوان) فتُظهر النون وجوباً.", 0, 23),
    ("izhar_shafawi", "إظهار شفوي", "الميم الساكنة", "#0E7490",
     "إخراج الميم الساكنة بوضوح من غير غنة زائدة عند باقي الحروف غير الميم والباء، ويكون أشد إظهاراً عند الواو والفاء.", 0, 24),
    ("alif_tafkheem", "تفخيم الألف المدية", "التفخيم والترقيق", "#9A3412",
     "تُفخّم الألف المدية تبعاً لما قبلها إذا وقعت بعد حرف استعلاء (خُصّ ضغطٍ قِظ) أو راء مفخّمة أو لام لفظ الجلالة المفخّمة.", 0, 25),
    ("alif_tarqeeq", "ترقيق الألف المدية", "التفخيم والترقيق", "#0284C7",
     "تُرقّق الألف المدية تبعاً لما قبلها إذا وقعت بعد حرف استفال أو راء مرقّقة أو لام لفظ الجلالة المرقّقة.", 0, 26),
    ("lafz_jalalah_tafkheem", "تفخيم لام لفظ الجلالة", "التفخيم والترقيق", "#1E3A8A",
     "تُفخّم لام لفظ الجلالة (الله / اللهم) إذا سُبقت بفتح أو ضم أو ابتُدئ بها.", 0, 27),
    ("lafz_jalalah_tarqeeq", "ترقيق لام لفظ الجلالة", "التفخيم والترقيق", "#0369A1",
     "تُرقّق لام لفظ الجلالة (الله / اللهم) إذا سُبقت بكسر أصلي أو عارض (كالتنوين المتبوع بلفظ الجلالة).", 0, 28),
    ("raa_tafkheem", "تفخيم الراء", "التفخيم والترقيق", "#7C2D12",
     "تُفخّم الراء إذا كانت مفتوحة أو مضمومة، أو ساكنة بعد فتح أو ضم أو همزة وصل، أو بعد كسر تلاه حرف استعلاء مفتوح في كلمتها.", 0, 29),
    ("raa_tarqeeq", "ترقيق الراء", "التفخيم والترقيق", "#0891B2",
     "تُرقّق الراء إذا كانت مكسورة، أو ساكنة بعد كسر أصلي، أو ساكنة للوقف بعد ياء مدية أو ياء لين أو ساكن قبله كسر.", 0, 30),
    ("raa_wajhan", "الراء (ذات الوجهين)", "التفخيم والترقيق", "#7E22CE",
     "موضع يجوز فيه تفخيم الراء وترقيقها عند حفص: (فِرْقٍ) وصلاً ووقفاً، و(مِصْرَ، الْقِطْرِ، يَسْرِ، وَنُذُرِ، فَأَسْرِ) وقفاً.", 0, 31),
    ("lam_shamsiyah", "لام شمسية (مدغمة)", "اللامات والوصل", "#94A3B8",
     "لام شمسية تُكتب ولا تُنطق وتُدغم في الحرف الشمسي المشدد بعدها.", 1, 32),
    ("hamzat_wasl", "همزة وصل", "اللامات والوصل", "#9CA3AF",
     "همزة وصل تسقط في درج الكلام (وصلاً) وتُثبت عند الابتداء بها.", 1, 33),
    ("silent", "حرف يُكتب ولا يُنطق", "الرسم العثماني", "#9CA3AF",
     "حرف زائد في الرسم العثماني (مثل الصفر المستدير) يُكتب ولا يُنطق وصلاً ولا وقفاً.", 1, 34),
]

ALQURAN_CODE_MAP = {
    "m": "madd_lazim",
    "o": "madd_muttasil",   # Refined dynamically into muttasil / munfasil / silah_kubra
    "p": "madd_arid",       # Refined dynamically into arid / leen / munfasil
    "n": "madd_tabii",      # Refined dynamically into silah_sughra / badal / tabii
    "g": "ghunnah",
    "f": "ikhfa_haqiqi",
    "c": "ikhfa_shafawi",
    "i": "iqlab",
    "a": "idgham_ghunnah",
    "w": "idgham_shafawi",
    "u": "idgham_no_ghunnah",
    "d": "idgham_mutajanisayn",
    "b": "idgham_mutaqaribayn",
    "q": "qalqalah",
    "l": "lam_shamsiyah",
    "h": "hamzat_wasl",
    "s": "silent",
}

QURANCOM_CLASS_MAP = {
    "madda_necessary": "madd_lazim",
    "madda_obligatory": "madd_muttasil",
    "madda_obligatory_mottasel": "madd_muttasil",
    "madda_obligatory_monfasel": "madd_munfasil",
    "madda_permissible": "madd_arid",
    "madda_normal": "madd_tabii",
    "ghunnah": "ghunnah",
    "ikhafa": "ikhfa_haqiqi",
    "ikhafa_shafawi": "ikhfa_shafawi",
    "iqlab": "iqlab",
    "idgham_ghunnah": "idgham_ghunnah",
    "idgham_shafawi": "idgham_shafawi",
    "idgham_wo_ghunnah": "idgham_no_ghunnah",
    "idgham_mutajanisayn": "idgham_mutajanisayn",
    "idgham_mutaqaribayn": "idgham_mutaqaribayn",
    "qalaqah": "qalqalah",
    "laam_shamsiyah": "lam_shamsiyah",
    "ham_wasl": "hamzat_wasl",
    "slnt": "silent",
}

ARABIC_DIACRITICS_RE = re.compile(
    r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u200B-\u200F\uFEFF]"
)

SUKUN_CHARS = "\u06E1\u0652"
THROAT_LETTERS = set("ءأإؤئعحغخه")
TANWEEN_CHARS = "\u064B\u064C\u064D"
IQLAB_MEEM_CHARS = "\u06E2\u06ED"
ARABIC_LETTERS = set("ابتثجحخدذرزسشصضطظعغفقكلمنهويءأإؤئىةٱٮ")
LEAKED_MARKUP_RE = re.compile(r"[\[\]<>A-Za-z0-9:]")
ALQURAN_OPEN_TAG_RE = re.compile(r"\[([a-zA-Z][a-zA-Z0-9_-]*)(?::[0-9:_-]+)?\[")
ALQURAN_GENERIC_OPEN_RE = re.compile(r"\[[A-Za-z0-9:_-]+\[")
FATHA = "\u064E"
DAMMA = "\u064F"
KASRA = "\u0650"
SHADDA = "\u0651"
SUPERSCRIPT_ALIF = "\u0670"
SILENT_ZERO = "\u06DF"
IMALAH_DIAMOND = "\u06EA"
HAMZA_ABOVE = "\u0654"
HAMZA_BELOW = "\u0655"
MADDAH_ABOVE = "\u0653"
SMALL_WAW = "\u06E5"
SMALL_YAA = "\u06E6"
SMALL_HIGH_YAA = "\u06E7"
UPRIGHT_ZERO = "\u06E0"   # Alifat as-Saba (small high upright rectangular zero)
HAMZAH_CHARS = set("ءأإآؤئ")
QALQALAH_LETTERS = set("قطبجد")
# Valid Uthmanic stop marks (صلى ۖ، قلى ۗ، مـ ۘ، ج ۚ، تعانق ۛ) — EXCLUDES U+06D9 (ۙ لا تقف)!
WAQF_STOP_MARKS = set("\u06D6\u06D7\u06D8\u06DA\u06DB")
QALQALAH_IDGHAM_PAIRS = {
    ("د", "د"), ("د", "ت"), ("ت", "د"), ("ط", "ط"), ("ط", "ت"), ("ت", "ط"),
    ("ب", "ب"), ("ب", "م"), ("ق", "ق"), ("ق", "ك"), ("ج", "ج"),
}

# All 29 Surahs with Huruf Muqatta'at (+ Surah 42 Ayah 2 عٓسٓقٓ)
MUQATTAAT_AYAHS = {
    (2, 1), (3, 1), (7, 1), (10, 1), (11, 1), (12, 1), (13, 1), (14, 1), (15, 1),
    (19, 1), (20, 1), (26, 1), (27, 1), (28, 1), (29, 1), (30, 1), (31, 1), (32, 1),
    (36, 1), (38, 1), (40, 1), (41, 1), (42, 1), (42, 2), (43, 1), (44, 1), (45, 1),
    (46, 1), (50, 1), (68, 1),
}
HAYYUN_TAHURA_CHARS = set("حيطهر")
MADD_API_RAW_CODES = {"madd_lazim", "madd_muttasil", "madd_munfasil", "madd_arid", "madd_tabii"}
MADD_FARQ_LOCATIONS = {(6, 143), (6, 144), (10, 59), (27, 59)}
MADD_KALIMI_MUKHAFFAF_LOCATIONS = {(10, 51), (10, 91)}

NOON_TANWEEN_RULES = {
    "ikhfa_haqiqi", "iqlab", "idgham_ghunnah", "idgham_no_ghunnah", "izhar_halqi", "izhar_mutlaq"
}

RAA_CASE4_WORDS = {"قرطاس", "قرطس", "فرقه", "ارصادا", "ارصدا", "مرصادا", "مرصدا", "لبالمرصاد", "لبالمرصد"}
ISTILA_LETTERS = set("خصضغطقظ")
RAA_ASRI_LOCATIONS = {(11, 81), (15, 65), (20, 77), (26, 52), (44, 23)}
RAA_NUDHUR_SURAH = 54

FONT_URLS = [
    "https://raw.githubusercontent.com/google/fonts/main/ofl/amiriquran/AmiriQuran-Regular.ttf",
    "https://raw.githubusercontent.com/aliftype/amiri/main/AmiriQuran.ttf",
    "https://raw.githubusercontent.com/quran/quran.com-frontend-next/master/public/fonts/quran/hafs/uthmanic_hafs/UthmanicHafs1Ver18.ttf",
]


def http_get_bytes(url, retries=3, timeout=45):
    headers = {"User-Agent": "MishkatTajweedBuilder/1.1.0 (Android App Build)"}
    last_err = None
    for attempt in range(1, retries + 1):
        try:
            req = urllib.request.Request(url, headers=headers)
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                return resp.read()
        except Exception as exc:
            last_err = exc
            print(f"[WARN] Attempt {attempt}/{retries} failed for {url}: {exc}", flush=True)
            time.sleep(2 * attempt)
    raise RuntimeError(f"Failed to download {url}: {last_err}")


def http_get_json(url, retries=3, timeout=60):
    data = http_get_bytes(url, retries=retries, timeout=timeout)
    return json.loads(data.decode("utf-8"))


def normalize_arabic_plain(text):
    t = ARABIC_DIACRITICS_RE.sub("", text)
    t = t.replace("ٱ", "ا").replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    t = t.replace("ى", "ي").replace("ٮ", "ي").replace("ة", "ه")
    t = re.sub(r"\s+", " ", t).strip()
    return t


def clean_surah_name(name_ar):
    plain = normalize_arabic_plain(name_ar)
    for prefix in ("سوره ", "سورة "):
        if plain.startswith(prefix):
            plain = plain[len(prefix):]
    return plain.strip()


def extract_word_context(full_text, start_idx, end_idx, expand_next_word=False, expand_prev_word=False):
    n = len(full_text)
    left = start_idx
    while left > 0 and not full_text[left - 1].isspace():
        left -= 1
    if expand_prev_word and left > 0:
        l2 = left
        while l2 > 0 and full_text[l2 - 1].isspace():
            l2 -= 1
        while l2 > 0 and not full_text[l2 - 1].isspace():
            l2 -= 1
        left = l2
    right = end_idx
    while right < n and not full_text[right].isspace():
        right += 1
    if expand_next_word:
        r2 = right
        while r2 < n and full_text[r2].isspace():
            r2 += 1
        while r2 < n and not full_text[r2].isspace():
            r2 += 1
        if r2 > right:
            right = r2
    return full_text[left:right].strip()


def get_base_letters(uthmani_text):
    n = len(uthmani_text)
    letters = []
    word_idx = 0
    in_word = False
    i = 0
    while i < n:
        ch = uthmani_text[i]
        if ch.isspace():
            if in_word:
                word_idx += 1
                in_word = False
            i += 1
            continue
        if ch in ARABIC_LETTERS:
            in_word = True
            j = i + 1
            while j < n and (uthmani_text[j] not in ARABIC_LETTERS) and (not uthmani_text[j].isspace()):
                j += 1
            letters.append({
                "idx": i,
                "end": j,
                "ch": ch,
                "diac": uthmani_text[i + 1:j],
                "word_idx": word_idx,
            })
            i = j
        else:
            i += 1

    by_word = {}
    for item in letters:
        by_word.setdefault(item["word_idx"], []).append(item)

    for w_idx, w_items in by_word.items():
        w_start = w_items[0]["idx"]
        w_end = w_items[-1]["end"]
        w_text = uthmani_text[w_start:w_end]
        w_plain = normalize_arabic_plain(w_text)
        w_len = len(w_items)
        for p, item in enumerate(w_items):
            item["pos_in_word"] = p
            item["word_len"] = w_len
            item["word_text"] = w_text
            item["word_plain"] = w_plain

    return letters


def get_primary_vowel(diac):
    for tc in TANWEEN_CHARS:
        if tc in diac:
            return "tanween"
    if FATHA in diac:
        return "fatha"
    if DAMMA in diac:
        return "damma"
    if KASRA in diac:
        return "kasra"
    for sc in SUKUN_CHARS:
        if sc in diac:
            return "sukun"
    if SUPERSCRIPT_ALIF in diac:
        return "fatha"
    return "none"


def parse_alquran_tajweed(raw_text):
    """
    Stack-based parser for AlQuran Cloud `quran-tajweed` markup.
    Properly handles arbitrarily nested tags (e.g. `[u:2334[[g[مّ]ٍ ل]` in 3:153),
    empty tags, unmapped tag codes, and malformed/unbalanced brackets so ZERO
    raw markup syntax ever leaks into `text_uthmani`.
    Returns `(clean_uthmani_text, spans)` sorted outermost-first.
    """
    out_parts = []
    out_len = 0
    stack = []      # (code_letter, start_offset, open_order)
    raw_spans = []  # (start_offset, end_offset, rule_code, open_order)
    n = len(raw_text)
    i = 0
    order_seq = 0

    while i < n:
        ch = raw_text[i]
        if ch == "[":
            m = ALQURAN_OPEN_TAG_RE.match(raw_text, i)
            if m:
                code_letter = m.group(1).lower()
                stack.append((code_letter, out_len, order_seq))
                order_seq += 1
                i = m.end()
                continue
            gm = ALQURAN_GENERIC_OPEN_RE.match(raw_text, i)
            if gm:
                stack.append(("", out_len, order_seq))
                order_seq += 1
                i = gm.end()
                continue
            # Stray '[' -> drop so it never leaks into Quran text
            i += 1
            continue
        elif ch == "]":
            if stack:
                code_letter, start_off, ord_i = stack.pop()
                rule_code = ALQURAN_CODE_MAP.get(code_letter)
                if rule_code and out_len > start_off:
                    raw_spans.append((start_off, out_len, rule_code, ord_i))
            i += 1
            continue
        else:
            j = i + 1
            while j < n and raw_text[j] not in "[]":
                j += 1
            chunk = raw_text[i:j]
            out_parts.append(chunk)
            out_len += len(chunk)
            i = j

    # Close any unclosed tags left on stack
    while stack:
        code_letter, start_off, ord_i = stack.pop()
        rule_code = ALQURAN_CODE_MAP.get(code_letter)
        if rule_code and out_len > start_off:
            raw_spans.append((start_off, out_len, rule_code, ord_i))

    clean_text = "".join(out_parts)
    spans = []
    for s, e, rc, _ in sorted(raw_spans, key=lambda x: (x[0], -(x[1] - x[0]), x[3])):
        if clean_text[s:e].strip():
            spans.append((s, e, rc))
    return clean_text, spans


def parse_qurancom_tajweed(raw_html):
    """
    Stack-based HTML parser for Quran.com API v4 `uthmani_tajweed` markup.
    Properly handles nested `<tajweed>` tags and strips all HTML tags/end markers cleanly.
    """
    cleaned = re.sub(r"<span\s+class=[\"']?end[\"']?[^>]*>.*?</span>", "", raw_html, flags=re.S).strip()

    class _TajweedHTMLParser(HTMLParser):
        def __init__(self):
            super().__init__(convert_charrefs=True)
            self.out_parts = []
            self.out_len = 0
            self.stack = []
            self.raw_spans = []
            self.order_seq = 0

        def handle_starttag(self, tag, attrs):
            if tag.lower() == "tajweed":
                cls_name = ""
                for k, v in attrs:
                    if k.lower() == "class" and v:
                        cls_name = v.strip()
                        break
                self.stack.append((cls_name, self.out_len, self.order_seq))
                self.order_seq += 1

        def handle_endtag(self, tag):
            if tag.lower() == "tajweed" and self.stack:
                cls_name, start_off, ord_i = self.stack.pop()
                rule_code = QURANCOM_CLASS_MAP.get(cls_name)
                if rule_code and self.out_len > start_off:
                    self.raw_spans.append((start_off, self.out_len, rule_code, ord_i))

        def handle_data(self, data):
            if data:
                self.out_parts.append(data)
                self.out_len += len(data)

    parser = _TajweedHTMLParser()
    parser.feed(cleaned)
    parser.close()

    while parser.stack:
        cls_name, start_off, ord_i = parser.stack.pop()
        rule_code = QURANCOM_CLASS_MAP.get(cls_name)
        if rule_code and parser.out_len > start_off:
            parser.raw_spans.append((start_off, parser.out_len, rule_code, ord_i))

    raw_out = "".join(parser.out_parts)
    lead_trim = len(raw_out) - len(raw_out.lstrip())
    clean_text = raw_out.strip()
    max_len = len(clean_text)

    spans = []
    for s, e, rc, _ in sorted(parser.raw_spans, key=lambda x: (x[0], -(x[1] - x[0]), x[3])):
        ns = max(0, s - lead_trim)
        ne = min(max_len, e - lead_trim)
        if ne > ns and clean_text[ns:ne].strip():
            spans.append((ns, ne, rc))
    return clean_text, spans


def classify_api_noon_tanween_span(uthmani_text, start, end, rule_code):
    """
    Accurately classifies an API-tagged Noon Sakinah / Tanween span into:
      - ('tanween', 'تنوين', detailed_note)
      - ('noon_word', 'نون ساكنة (كلمة)', detailed_note)
      - ('noon_two_words', 'نون ساكنة (كلمتين)', detailed_note)
    Handles Uthmanic Tanween Iqlab (where the 2nd vowel is replaced by small meem ۢ/ۭ).
    """
    n = len(uthmani_text)
    seg = uthmani_text[start:end]

    # Look at the first portion of the span before any space
    first_part = seg.split()[0] if seg.strip() else seg

    # Check if there is a literal Noon Sakinah inside first_part
    # Note: In Tanween, the letter carrying tanween might itself be 'ن' (e.g. مُبِينًا, أَمِينٌۢ, شَأْنٍ)
    # So we must check whether 'ن' carries tanween or iqlab-after-vowel!
    is_tanween = False
    has_tanween_mark = any(tc in first_part for tc in TANWEEN_CHARS)
    if has_tanween_mark:
        is_tanween = True
    else:
        # Check if first_part contains a Noon letter that is NOT followed by a vowel+iqlab_meem
        noon_pos_local = first_part.find("ن")
        if noon_pos_local == -1:
            # No Noon letter at all in the first part -> definitely Tanween!
            # (e.g., عَلِيمُۢ بِذَاتِ, شَيْءٍ قَدِيرٌ, رَسُولٌ أَمِينٌ)
            is_tanween = True
        else:
            # There IS a Noon letter; inspect its diacritics inside uthmani_text
            abs_noon = start + noon_pos_local
            j = abs_noon + 1
            noon_diac = []
            while j < n and (uthmani_text[j] not in ARABIC_LETTERS) and (not uthmani_text[j].isspace()):
                noon_diac.append(uthmani_text[j])
                j += 1
            nd = "".join(noon_diac)
            # If the noon itself has fatha/damma/kasra + iqlab small meem (e.g. أَمِينُۢ بِـ), it's Tanween on a word ending with ن!
            if any(v in nd for v in (FATHA, DAMMA, KASRA)) and any(im in nd for im in IQLAB_MEEM_CHARS):
                is_tanween = True
            elif any(tc in nd for tc in TANWEEN_CHARS):
                is_tanween = True
            else:
                is_tanween = False

    # Find the triggering consonant after the Noon/Tanween for rich explanation
    def find_trigger_letter():
        if is_tanween:
            # Walk forward from end (or after space inside seg) to find the first base letter of the NEXT word
            idx = start
            crossed_sp = False
            while idx < n:
                ch = uthmani_text[idx]
                if ch.isspace():
                    crossed_sp = True
                elif crossed_sp and ch in ARABIC_LETTERS:
                    return ch, True
                idx += 1
            return "", True
        else:
            abs_noon = start + first_part.find("ن")
            idx = abs_noon + 1
            crossed_sp = False
            while idx < n:
                ch = uthmani_text[idx]
                if ch.isspace():
                    crossed_sp = True
                elif ch in ARABIC_LETTERS:
                    return ch, crossed_sp
                idx += 1
            return "", False

    trig_ch, crossed_space = find_trigger_letter()

    rule_action_map = {
        "ikhfa_haqiqi": "إخفاء حقيقي بغنة حركتين",
        "iqlab": "إقلاب ميماً مخفاة بغنة حركتين",
        "idgham_ghunnah": "إدغام بغنة حركتين",
        "idgham_no_ghunnah": "إدغام كامل بغير غنة",
        "izhar_halqi": "إظهار حلقي بغير غنة زائدة",
        "izhar_mutlaq": "إظهار مطلق وجوباً لاجتماعهما في كلمة واحدة",
    }
    act = rule_action_map.get(rule_code, "حكم تجويدي")
    after_txt = f" جاء بعدها حرف ({trig_ch})" if trig_ch else ""

    if is_tanween:
        return "tanween", "تنوين", f"تنوين{after_txt.replace('بعدها', 'بعده')} ← {act}."
    if crossed_space:
        return "noon_two_words", "نون ساكنة (كلمتين)", f"نون ساكنة في كلمتين{after_txt} ← {act}."
    return "noon_word", "نون ساكنة (كلمة)", f"نون ساكنة في كلمة واحدة{after_txt} ← {act}."


def detect_izhar_rules(uthmani_text):
    """
    Detects Izhar Halqi, Izhar Mutlaq (4 Quranic words), and Izhar Shafawi
    with exact sub_type & sub_label classification.
    """
    found = []
    n = len(uthmani_text)

    def next_base_letter(idx):
        j = idx
        crossed_space = False
        while j < n:
            ch = uthmani_text[j]
            if ch.isspace():
                crossed_space = True
                j += 1
                continue
            if ch in ARABIC_LETTERS:
                return j, ch, crossed_space
            j += 1
        return -1, "", crossed_space

    for i, ch in enumerate(uthmani_text):
        if ch == "ن":
            j = i + 1
            has_sukun = False
            while j < n and uthmani_text[j] not in ARABIC_LETTERS and not uthmani_text[j].isspace():
                if uthmani_text[j] in SUKUN_CHARS:
                    has_sukun = True
                j += 1
            if has_sukun:
                nxt_idx, nxt_ch, crossed = next_base_letter(j)
                if nxt_idx != -1:
                    if nxt_ch in THROAT_LETTERS:
                        ctx = extract_word_context(uthmani_text, i, nxt_idx + 1, expand_next_word=False)
                        st = "noon_two_words" if crossed else "noon_word"
                        sl = "نون ساكنة (كلمتين)" if crossed else "نون ساكنة (كلمة)"
                        scope_txt = "في كلمتين" if crossed else "في كلمة واحدة"
                        found.append({
                            "start": i, "end": j,
                            "rule_code": "izhar_halqi",
                            "sub_type": st,
                            "sub_label": sl,
                            "matched_text": ctx,
                            "target_letters": uthmani_text[i:j],
                            "note": f"نون ساكنة مظهرة {scope_txt} جاء بعدها حرف حلقي ({nxt_ch})."
                        })
                    elif (not crossed) and nxt_ch in ("و", "ي"):
                        ctx = extract_word_context(uthmani_text, i, nxt_idx + 1, expand_next_word=False)
                        plain_word = normalize_arabic_plain(ctx)
                        if any(k in plain_word for k in ("دنيا", "بنيان", "صنوان", "قنوان")):
                            found.append({
                                "start": i, "end": j,
                                "rule_code": "izhar_mutlaq",
                                "sub_type": "noon_word",
                                "sub_label": "نون ساكنة (كلمة)",
                                "matched_text": ctx,
                                "target_letters": uthmani_text[i:j],
                                "note": f"إظهار مطلق: اجتمعت النون الساكنة مع حرف ({nxt_ch}) في كلمة واحدة."
                            })

        elif ch in TANWEEN_CHARS:
            j = i + 1
            while j < n and not uthmani_text[j].isspace() and uthmani_text[j] in ("ا", "ى", SUPERSCRIPT_ALIF):
                j += 1
            nxt_idx, nxt_ch, crossed = next_base_letter(j)
            if nxt_idx != -1 and crossed and nxt_ch in THROAT_LETTERS:
                ctx = extract_word_context(uthmani_text, max(0, i - 1), nxt_idx + 1, expand_next_word=False)
                found.append({
                    "start": max(0, i - 1), "end": i + 1,
                    "rule_code": "izhar_halqi",
                    "sub_type": "tanween",
                    "sub_label": "تنوين",
                    "matched_text": ctx,
                    "target_letters": uthmani_text[max(0, i - 1):i + 1],
                    "note": f"تنوين مظهر جاء بعده حرف حلقي ({nxt_ch})."
                })

        elif ch == "م":
            j = i + 1
            has_sukun = False
            while j < n and uthmani_text[j] not in ARABIC_LETTERS and not uthmani_text[j].isspace():
                if uthmani_text[j] in SUKUN_CHARS:
                    has_sukun = True
                j += 1
            if has_sukun:
                nxt_idx, nxt_ch, crossed = next_base_letter(j)
                if nxt_idx != -1 and nxt_ch not in ("م", "ب"):
                    ctx = extract_word_context(uthmani_text, i, nxt_idx + 1, expand_next_word=False)
                    if nxt_ch in ("و", "ف"):
                        st = "shafawi_strong"
                        sl = "أشد إظهاراً (واو/فاء)"
                        note = f"إظهار شفوي (أشدّ إظهاراً): ميم ساكنة بعدها حرف ({nxt_ch})، يجب الحذر وبيانها لاتحاد/قرب المخرج الشفوي."
                    else:
                        st = "shafawi_normal"
                        sl = "إظهار مشهور"
                        note = f"إظهار شفوي: ميم ساكنة بعدها حرف ({nxt_ch})."
                    found.append({
                        "start": i, "end": j,
                        "rule_code": "izhar_shafawi",
                        "sub_type": st,
                        "sub_label": sl,
                        "matched_text": ctx,
                        "target_letters": uthmani_text[i:j],
                        "note": note
                    })

    return found


def detect_lafz_jalalah_rules(uthmani_text, letters=None):
    if letters is None:
        letters = get_base_letters(uthmani_text)
    found = []

    by_word = {}
    for pos_global, item in enumerate(letters):
        by_word.setdefault(item["word_idx"], []).append((pos_global, item))

    JALALAH_WITH_ALIF = {
        "الله", "والله", "فالله", "بالله", "تالله", "ابالله", "االله", "ءالله",
        "وتالله", "وبالله", "فبالله", "افبالله",
        "اللهم", "واللهم", "فاللهم", "باللهم", "وباللهم", "فباللهم",
    }
    JALALAH_LILLAH = {"لله", "ولله", "فلله"}

    for w_idx, w_list in by_word.items():
        w_plain = w_list[0][1]["word_plain"]
        if w_plain not in JALALAH_WITH_ALIF and w_plain not in JALALAH_LILLAH:
            continue

        target_global = -1
        for g_idx, item in w_list:
            if item["ch"] == "ل" and (SHADDA in item["diac"]):
                target_global = g_idx
                break
        if target_global == -1:
            for k in range(len(w_list) - 1, -1, -1):
                if w_list[k][1]["ch"] == "ل":
                    target_global = w_list[k][0]
                    break
        if target_global == -1:
            continue

        laam_item = letters[target_global]
        span_start = laam_item["idx"]
        diac_clean_end = laam_item["end"]
        while diac_clean_end > span_start + 1 and (
            uthmani_text[diac_clean_end - 1] == SUPERSCRIPT_ALIF
            or uthmani_text[diac_clean_end - 1] in WAQF_STOP_MARKS
            or uthmani_text[diac_clean_end - 1] == "\u200c"
        ):
            diac_clean_end -= 1
        span_end = diac_clean_end

        if w_plain in JALALAH_LILLAH:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "lafz_jalalah_tarqeeq",
                "sub_type": "jalalah_lillah",
                "sub_label": "بعد لام الجر (لِلَّهِ)",
                "matched_text": laam_item["word_text"],
                "target_letters": uthmani_text[span_start:span_end],
                "note": "ترقيق لام لفظ الجلالة: سُبقت بكسرة اللام الجارة (لِلَّهِ)."
            })
            continue

        alif_global = -1
        for k in range(len(w_list)):
            g_idx, it = w_list[k]
            if g_idx < target_global and it["ch"] in ("ٱ", "ا", "آ"):
                alif_global = g_idx
        if alif_global == -1:
            alif_global = target_global

        # Prefixed form in the same word (e.g. وَٱللَّهُ، بِٱللَّهِ، وَتَٱللَّهِ، وَبِٱللَّهِ، فَبِٱللَّهِ، ءَآللَّهُ)
        if alif_global > w_list[0][0]:
            prev_item = letters[alif_global - 1]
            v = get_primary_vowel(prev_item["diac"])
            ctx = laam_item["word_text"]
            if v == "kasra":
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "lafz_jalalah_tarqeeq",
                    "sub_type": "jalalah_kasra",
                    "sub_label": "بعد كسر أصلي",
                    "matched_text": ctx,
                    "target_letters": uthmani_text[span_start:span_end],
                    "note": f"ترقيق لام لفظ الجلالة: سُبقت بحرف مكسور ({prev_item['ch']})."
                })
            else:
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "lafz_jalalah_tafkheem",
                    "sub_type": "jalalah_fatha",
                    "sub_label": "بعد فتح",
                    "matched_text": ctx,
                    "target_letters": uthmani_text[span_start:span_end],
                    "note": f"تفخيم لام لفظ الجلالة: سُبقت بحرف مفتوح ({prev_item['ch']})."
                })
            continue

        # Start of ayah (e.g. ٱللَّهُ لَآ إِلَٰهَ)
        if alif_global == 0:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "lafz_jalalah_tafkheem",
                "sub_type": "jalalah_start",
                "sub_label": "ابتداءً",
                "matched_text": laam_item["word_text"],
                "target_letters": uthmani_text[span_start:span_end],
                "note": "تفخيم لام لفظ الجلالة: ابتُدئ بها بهمزة وصل مفتوحة."
            })
            continue

        prev_idx = alif_global - 1
        rule_code = "lafz_jalalah_tafkheem"
        sub_type = "jalalah_fatha"
        sub_label = "بعد فتح"
        note = "تفخيم لام لفظ الجلالة: سُبقت بفتح أو ضم."

        between_prev = uthmani_text[letters[prev_idx]["idx"]:letters[alif_global]["idx"]]
        has_waqf_before_jalalah = any(ch in WAQF_STOP_MARKS for ch in between_prev)

        prev_word_id = letters[prev_idx]["word_idx"]
        has_tanween_end = False
        k = prev_idx
        checked = 0
        while k >= 0 and letters[k]["word_idx"] == prev_word_id and checked < 2:
            if get_primary_vowel(letters[k]["diac"]) == "tanween":
                has_tanween_end = True
                break
            k -= 1
            checked += 1

        if has_tanween_end:
            rule_code = "lafz_jalalah_tarqeeq"
            sub_type = "jalalah_tanween"
            sub_label = "بعد تنوين (التقاء ساكنين)"
            note = "ترقيق لام لفظ الجلالة: سُبقت بتنوين وتُكسر نون التنوين وصلاً لالتقاء الساكنين."
        else:
            k = prev_idx
            found_vowel = "none"
            found_char = ""
            while k >= 0 and letters[k]["word_idx"] == prev_word_id:
                it = letters[k]
                v = get_primary_vowel(it["diac"])
                if SILENT_ZERO in it["diac"]:
                    k -= 1
                    continue
                if v in ("fatha", "damma", "kasra"):
                    found_vowel = v
                    found_char = it["ch"]
                    break
                if v == "sukun":
                    if it["ch"] in ("ا", "ى", "و", "ي"):
                        k -= 1
                        continue
                    found_vowel = "sukun"
                    found_char = it["ch"]
                    break
                if it["ch"] in ("ا", "ى", "و", "ي", "ٱ"):
                    k -= 1
                    continue
                k -= 1

            if found_vowel == "kasra":
                rule_code = "lafz_jalalah_tarqeeq"
                sub_type = "jalalah_kasra"
                sub_label = "بعد كسر أصلي"
                note = f"ترقيق لام لفظ الجلالة: سُبقت بكسر في الكلمة السابقة ({found_char})."
            elif found_vowel == "damma":
                rule_code = "lafz_jalalah_tafkheem"
                sub_type = "jalalah_damma"
                sub_label = "بعد ضم"
                note = f"تفخيم لام لفظ الجلالة: سُبقت بضم في الكلمة السابقة ({found_char})."
            elif found_vowel == "fatha":
                rule_code = "lafz_jalalah_tafkheem"
                sub_type = "jalalah_fatha"
                sub_label = "بعد فتح"
                note = f"تفخيم لام لفظ الجلالة: سُبقت بفتح في الكلمة السابقة ({found_char})."

        if has_waqf_before_jalalah and rule_code == "lafz_jalalah_tarqeeq":
            note = note.rstrip(".") + " (وتُفخّم عند الوقف على العلامة والابتداء بلفظ الجلالة)."

        ctx = extract_word_context(uthmani_text, span_start, span_end, expand_prev_word=True)
        found.append({
            "start": span_start, "end": span_end,
            "rule_code": rule_code,
            "sub_type": sub_type,
            "sub_label": sub_label,
            "matched_text": ctx,
            "target_letters": uthmani_text[span_start:span_end],
            "note": note,
        })

    return found


def detect_raa_rules(uthmani_text, surah_id, ayah_number, letters=None):
    if letters is None:
        letters = get_base_letters(uthmani_text)
    found = []
    n_let = len(letters)
    if n_let == 0:
        return found

    muqattaat_word_idx = letters[0]["word_idx"] if (surah_id, ayah_number) in MUQATTAAT_AYAHS else -1

    def build_wasl_hint(v, diac):
        if v == "kasra":
            return " (وتُرقق وصلاً لأنها مكسورة)."
        if v == "tanween" and "\u064D" in diac:
            return " (وتُرقق وصلاً لأنها منوّنة بالكسر)."
        if v == "fatha":
            return " (وتُفخم وصلاً لأنها مفتوحة)."
        if v == "damma":
            return " (وتُفخم وصلاً لأنها مضمومة)."
        if v == "tanween" and "\u064C" in diac:
            return " (وتُفخم وصلاً لأنها منوّنة بالضم)."
        if v == "tanween":
            return " (وتُفخم وصلاً)."
        return "."

    for idx_in_list, item in enumerate(letters):
        if item["ch"] != "ر":
            continue

        span_start = item["idx"]
        span_end = item["end"]
        while span_end > span_start + 1 and (
            uthmani_text[span_end - 1] in WAQF_STOP_MARKS
            or uthmani_text[span_end - 1] == "\u200c"
        ):
            span_end -= 1

        w_plain = item["word_plain"]
        w_text = item["word_text"]
        diac = item["diac"]
        v = get_primary_vowel(diac)
        is_ayah_end = (idx_in_list == n_let - 1)
        is_word_end = (item["pos_in_word"] == item["word_len"] - 1)
        has_waqf_stop = (not is_ayah_end) and _has_waqf_stop_after_letter(uthmani_text, letters, idx_in_list)
        is_waqf_pos = is_ayah_end or has_waqf_stop
        waqf_place = "" if is_ayah_end else " عند علامة الوقف"
        has_orig_sukun = any(sc in diac for sc in SUKUN_CHARS) and (SHADDA not in diac)
        is_tanween_fath = ("\u064B" in diac) or (FATHA in diac and any(im in diac for im in IQLAB_MEEM_CHARS))

        # 0. Huruf Muqatta'at (الٓر، الٓمٓر) -> pronounced "رَا" (open -> Tafkheem)
        if item["word_idx"] == muqattaat_word_idx:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_tafkheem",
                "sub_type": "raa_taf_1",
                "sub_label": "تفخيم — الحالة 1 (مفتوحة/مضمومة)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": "تفخيم الراء (الحالة 1): راء مفتوحة في فواتح السور (تُنطق: رَا)."
            })
            continue

        # 1. Hafs Imalah (مَجْر۪ىٰهَا — Hud 11:41)
        if (surah_id == 11 and ayah_number == 41 and "مجريها" in w_plain) or (IMALAH_DIAMOND in diac):
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_tarqeeq",
                "sub_type": "raa_tar_imalah",
                "sub_label": "إمالة حفص (مَجْر۪ىٰهَا)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": "ترقيق الراء (خاص بحفص): تُرقق وجوباً بسبب الإمالة الكبرى في ﴿مَجْر۪ىٰهَا﴾."
            })
            continue

        # 2. Wajhan Wasl & Waqf: فِرْقٍ (Ash-Shu'ara 26:63)
        if (surah_id == 26 and ayah_number == 63 and w_plain == "فرق") or (
            w_plain == "فرق" and v == "sukun" and idx_in_list > 0
            and get_primary_vowel(letters[idx_in_list - 1]["diac"]) == "kasra"
        ):
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_wajhan",
                "sub_type": "raa_wajhan_wasl",
                "sub_label": "ذات الوجهين وصلاً ووقفاً",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": "يجوز فيها الوجهان (التفخيم والترقيق وصلاً ووقفاً): راء ساكنة وقبلها مكسور وبعدها حرف استعلاء مكسور في ﴿فِرْقٍ﴾."
            })
            continue

        # 3a. Wajhan on Waqf: مِصْرَ (non-tanween)
        if w_plain == "مصر" and not is_tanween_fath and v != "tanween" and is_word_end:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_wajhan",
                "sub_type": "raa_wajhan_waqf",
                "sub_label": "ذات الوجهين وقفاً (التفخيم أولى)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": "يجوز فيها الوجهان وقفاً (والتفخيم أولى): سكنت الراء وقفاً وقبلها حرف استعلاء ساكن (الصاد) وقبله كسر، وتُفخم وصلاً لأنها مفتوحة."
            })
            continue

        # 3b. Wajhan on Waqf: ٱلْقِطْرِ (Saba 34:12)
        if w_plain in ("القطر", "قطر") and surah_id == 34 and ayah_number == 12 and is_word_end:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_wajhan",
                "sub_type": "raa_wajhan_waqf",
                "sub_label": "ذات الوجهين وقفاً (الترقيق أولى)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": "يجوز فيها الوجهان وقفاً (والترقيق أولى): سكنت الراء وقفاً وقبلها حرف استعلاء ساكن (الطاء) وقبله كسر، وتُرقق وصلاً لأنها مكسورة."
            })
            continue

        # 3c. Wajhan on Waqf (deleted Yaa at Hafs): يَسْرِ (89:4), وَنُذُرِ (54:16,18,21,30,37,39), فَأَسْرِ / أَسْرِ
        if is_word_end and (
            (surah_id == 89 and ayah_number == 4 and w_plain == "يسر")
            or (surah_id == RAA_NUDHUR_SURAH and w_plain == "ونذر")
            or ((surah_id, ayah_number) in RAA_ASRI_LOCATIONS and w_plain in ("اسر", "فاسر"))
        ):
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_wajhan",
                "sub_type": "raa_wajhan_waqf",
                "sub_label": "ذات الوجهين وقفاً (الترقيق أولى)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": "يجوز فيها الوجهان وقفاً (والترقيق أولى مراعاةً للياء المحذوفة تخفيفاً عند حفص)، وتُرقق وصلاً لأنها مكسورة."
            })
            continue

        # 4. Accidental Sukun on Waqf (Ayah-End OR Valid Uthmanic Waqf Stop Mark ۖ ۗ ۘ ۚ ۛ — excluding ۙ and original-sukun/tanween-fath)
        if is_waqf_pos and (not has_orig_sukun) and (not is_tanween_fath) and idx_in_list > 0:
            prev1 = letters[idx_in_list - 1]
            if prev1["word_idx"] == item["word_idx"]:
                p1_v = get_primary_vowel(prev1["diac"])
                wasl_hint = build_wasl_hint(v, diac)
                prev2 = letters[idx_in_list - 2] if (
                    idx_in_list >= 2 and letters[idx_in_list - 2]["word_idx"] == item["word_idx"]
                ) else None
                p2_v = get_primary_vowel(prev2["diac"]) if prev2 else "none"

                # 4a. Preceded by Dagger Alif (SUPERSCRIPT_ALIF ٰ) on prev1 -> e.g., ٱلنَّـٰرِ، ٱلْأَبْرَٰرِ، ٱلْأَنْهَـٰرُ، ٱلْكُفَّـٰرِ
                if SUPERSCRIPT_ALIF in prev1["diac"]:
                    found.append({
                        "start": span_start, "end": span_end,
                        "rule_code": "raa_tafkheem",
                        "sub_type": "raa_taf_3",
                        "sub_label": "تفخيم — الحالة 3 (وقفاً بعد مد)",
                        "matched_text": w_text,
                        "target_letters": uthmani_text[span_start:span_end],
                        "note": f"تفخيم الراء وقفاً{waqf_place} (الحالة 3): راء ساكنة للوقف وقبلها ألف مدية (ألف خنجرية){wasl_hint}"
                    })
                    continue

                # 4b. Preceded by Yaa (ي / ى / ٮ) Sakinah or Maddiyah -> Yaa Leen (Case 4) vs Yaa Madd (Case 3)
                if prev1["ch"] in ("ي", "ى", "ٮ") and p1_v in ("sukun", "none") and (SHADDA not in prev1["diac"]):
                    if p2_v == "fatha":
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tarqeeq",
                            "sub_type": "raa_tar_4",
                            "sub_label": "ترقيق — الحالة 4 (بعد ياء لين)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"ترقيق الراء وقفاً{waqf_place} (الحالة 4): راء ساكنة للوقف وقبلها ياء لين (ياء ساكنة قبلها فتح){wasl_hint}"
                        })
                    else:
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tarqeeq",
                            "sub_type": "raa_tar_3",
                            "sub_label": "ترقيق — الحالة 3 (وقفاً بعد ياء مدية)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"ترقيق الراء وقفاً{waqf_place} (الحالة 3): راء ساكنة للوقف وقبلها ياء مدية{wasl_hint}"
                        })
                    continue

                # 4c. Preceded by Alif (ا) or Waw (و) Sakinah/Maddiyah -> Waw Leen vs Alif/Waw Madd (Case 3)
                if prev1["ch"] in ("ا", "و") and p1_v in ("sukun", "none") and (SHADDA not in prev1["diac"]):
                    if prev1["ch"] == "و" and p2_v == "fatha":
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tafkheem",
                            "sub_type": "raa_taf_3",
                            "sub_label": "تفخيم — الحالة 3 (وقفاً بعد واو لين)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"تفخيم الراء وقفاً{waqf_place} (الحالة 3): راء ساكنة للوقف وقبلها واو لين ساكنة مفتوح ما قبلها{wasl_hint}"
                        })
                    else:
                        madd_desc = "ألف بعد فتح" if prev1["ch"] == "ا" else "واو بعد ضم"
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tafkheem",
                            "sub_type": "raa_taf_3",
                            "sub_label": "تفخيم — الحالة 3 (وقفاً بعد مد)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"تفخيم الراء وقفاً{waqf_place} (الحالة 3): راء ساكنة للوقف وقبلها حرف مد ({madd_desc}){wasl_hint}"
                        })
                    continue

                # 4d. Preceded by any other Sakin consonant (e.g. ٱلْفَجْرِ، ٱلْعَصْرِ، خُسْرٍ، حِجْرٍ، لِلذِّكْرِ)
                if p1_v in ("sukun", "none") and (SHADDA not in prev1["diac"]):
                    if p2_v == "kasra":
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tarqeeq",
                            "sub_type": "raa_tar_3",
                            "sub_label": "ترقيق — الحالة 3 (وقفاً بعد ساكن)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"ترقيق الراء وقفاً{waqf_place} (الحالة 3): راء ساكنة للوقف وقبلها حرف ساكن غير مستعلٍ ({prev1['ch']}) وقبلهما مكسور{wasl_hint}"
                        })
                    else:
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tafkheem",
                            "sub_type": "raa_taf_3",
                            "sub_label": "تفخيم — الحالة 3 (وقفاً بعد ساكن)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"تفخيم الراء وقفاً{waqf_place} (الحالة 3): راء ساكنة للوقف وقبلها حرف ساكن ({prev1['ch']}) وقبلهما مفتوح أو مضموم{wasl_hint}"
                        })
                    continue

                # 4e. Preceded directly by a voweled consonant (e.g. مُّسْتَمِرٌّ، بِٱلْبِرِّ، ٱلسَّاحِرُ، سُعُرٍ، شَرٍّ)
                if p1_v == "kasra":
                    found.append({
                        "start": span_start, "end": span_end,
                        "rule_code": "raa_tarqeeq",
                        "sub_type": "raa_tar_2_waqf",
                        "sub_label": "ترقيق — الحالة 2 (وقفاً بعد كسر)",
                        "matched_text": w_text,
                        "target_letters": uthmani_text[span_start:span_end],
                        "note": f"ترقيق الراء وقفاً{waqf_place} (الحالة 2): راء ساكنة للوقف وقبلها حرف مكسور ({prev1['ch']}){wasl_hint}"
                    })
                else:
                    v_ar = "مضموم" if p1_v == "damma" else "مفتوح"
                    found.append({
                        "start": span_start, "end": span_end,
                        "rule_code": "raa_tafkheem",
                        "sub_type": "raa_taf_2_waqf",
                        "sub_label": "تفخيم — الحالة 2 (وقفاً بعد فتح/ضم)",
                        "matched_text": w_text,
                        "target_letters": uthmani_text[span_start:span_end],
                        "note": f"تفخيم الراء وقفاً{waqf_place} (الحالة 2): راء ساكنة للوقف وقبلها حرف {v_ar} ({prev1['ch']}){wasl_hint}"
                    })
                continue

        # Helper for mid-ayah word-final voweled Raa: compute test/emergency Waqf ruling
        def build_mid_ayah_waqf_hint():
            if not is_word_end or idx_in_list <= 0:
                return ""
            prev1 = letters[idx_in_list - 1]
            if prev1["word_idx"] != item["word_idx"]:
                return ""
            p1_v = get_primary_vowel(prev1["diac"])
            prev2 = letters[idx_in_list - 2] if (
                idx_in_list >= 2 and letters[idx_in_list - 2]["word_idx"] == item["word_idx"]
            ) else None
            p2_v = get_primary_vowel(prev2["diac"]) if prev2 else "none"

            if SUPERSCRIPT_ALIF in prev1["diac"]:
                return " — وعند الوقف عليها اختباراً أو اضطراراً: تفخيم (الحالة 3) لأنها ساكنة للوقف وقبلها ألف مدية (ألف خنجرية)."
            if prev1["ch"] in ("ي", "ى", "ٮ") and p1_v in ("sukun", "none") and (SHADDA not in prev1["diac"]):
                if p2_v == "fatha":
                    return " — وعند الوقف عليها اختباراً أو اضطراراً: ترقيق (الحالة 4) لأنها ساكنة للوقف وقبلها ياء لين (ياء ساكنة قبلها فتح)."
                return " — وعند الوقف عليها اختباراً أو اضطراراً: ترقيق (الحالة 3) لأنها ساكنة للوقف وقبلها ياء مدية."
            if prev1["ch"] in ("ا", "و") and p1_v in ("sukun", "none") and (SHADDA not in prev1["diac"]):
                if prev1["ch"] == "و" and p2_v == "fatha":
                    return " — وعند الوقف عليها اختباراً أو اضطراراً: تفخيم (الحالة 3) لأنها ساكنة للوقف وقبلها واو لين ساكنة مفتوح ما قبلها."
                madd_desc = "ألف بعد فتح" if prev1["ch"] == "ا" else "واو بعد ضم"
                return f" — وعند الوقف عليها اختباراً أو اضطراراً: تفخيم (الحالة 3) لأنها ساكنة للوقف وقبلها حرف مد ({madd_desc})."
            if p1_v in ("sukun", "none") and (SHADDA not in prev1["diac"]):
                if p2_v == "kasra":
                    return f" — وعند الوقف عليها اختباراً أو اضطراراً: ترقيق (الحالة 3) لأنها ساكنة للوقف وقبلها حرف ساكن غير مستعلٍ ({prev1['ch']}) وقبلهما مكسور."
                return f" — وعند الوقف عليها اختباراً أو اضطراراً: تفخيم (الحالة 3) لأنها ساكنة للوقف وقبلها حرف ساكن ({prev1['ch']}) وقبلهما مفتوح أو مضموم."
            if p1_v == "kasra":
                return f" — وعند الوقف عليها اختباراً أو اضطراراً: ترقيق (الحالة 2) لأنها ساكنة للوقف وقبلها حرف مكسور ({prev1['ch']})."
            v_ar = "مضموم" if p1_v == "damma" else "مفتوح"
            return f" — وعند الوقف عليها اختباراً أو اضطراراً: تفخيم (الحالة 2) لأنها ساكنة للوقف وقبلها حرف {v_ar} ({prev1['ch']})."

        # 5. Non-Waqf Voweled Raa (Case 1 Tafkheem / Case 1 Tarqeeq)
        if v == "fatha" or is_tanween_fath:
            if is_tanween_fath:
                note_f = "تفخيم الراء (الحالة 1): الراء مفتوحة منوّنة بالنصب (وتُمد مدّ عوض وقفاً بالتفخيم)."
            else:
                waqf_h = build_mid_ayah_waqf_hint()
                note_f = (
                    f"تفخيم الراء وصلاً (الحالة 1): الراء مفتوحة في نفسها{waqf_h}"
                    if waqf_h else
                    "تفخيم الراء (الحالة 1): الراء مفتوحة في نفسها."
                )
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_tafkheem",
                "sub_type": "raa_taf_1",
                "sub_label": "تفخيم — الحالة 1 (مفتوحة/مضمومة)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": note_f
            })
            continue

        if v == "damma" or (v == "tanween" and "\u064C" in diac):
            waqf_h = build_mid_ayah_waqf_hint()
            note_d = (
                f"تفخيم الراء وصلاً (الحالة 1): الراء مضمومة في نفسها{waqf_h}"
                if waqf_h else
                "تفخيم الراء (الحالة 1): الراء مضمومة في نفسها."
            )
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_tafkheem",
                "sub_type": "raa_taf_1",
                "sub_label": "تفخيم — الحالة 1 (مفتوحة/مضمومة)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": note_d
            })
            continue

        if v == "kasra" or (v == "tanween" and "\u064D" in diac):
            waqf_h = build_mid_ayah_waqf_hint()
            note_k = (
                f"ترقيق الراء وصلاً (الحالة 1): الراء مكسورة في نفسها{waqf_h}"
                if waqf_h else
                "ترقيق الراء (الحالة 1): الراء مكسورة في نفسها."
            )
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_tarqeeq",
                "sub_type": "raa_tar_1",
                "sub_label": "ترقيق — الحالة 1 (مكسورة)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": note_k
            })
            continue

        # 6. Original-Sukun Raa (mid-word, word-end mid-ayah, or original-sukun at ayah-end/waqf)
        prev_let = letters[idx_in_list - 1] if (
            idx_in_list > 0 and letters[idx_in_list - 1]["word_idx"] == item["word_idx"]
        ) else None
        next_let = letters[idx_in_list + 1] if (
            idx_in_list + 1 < n_let and letters[idx_in_list + 1]["word_idx"] == item["word_idx"]
        ) else None

        # 6a. Case 4 (Acoustic check + fallback): Sakin after Kasra + non-maksur Isti'la letter in SAME word
        is_case4_acoustic = (
            prev_let is not None
            and get_primary_vowel(prev_let["diac"]) == "kasra"
            and next_let is not None
            and next_let["ch"] in ISTILA_LETTERS
            and get_primary_vowel(next_let["diac"]) in ("fatha", "damma")
        )
        if is_case4_acoustic or w_plain in RAA_CASE4_WORDS or any(w_plain.endswith(cw) for cw in RAA_CASE4_WORDS):
            isti_ch = next_let["ch"] if next_let is not None else "الاستعلاء"
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "raa_tafkheem",
                "sub_type": "raa_taf_4",
                "sub_label": "تفخيم — الحالة 4 (استعلاء مفتوح)",
                "matched_text": w_text,
                "target_letters": uthmani_text[span_start:span_end],
                "note": f"تفخيم الراء (الحالة 4): راء ساكنة وقبلها مكسور لكن جاء بعدها حرف استعلاء مفتوح ({isti_ch}) في نفس الكلمة."
            })
            continue

        if prev_let is not None:
            # 6b. Case 5: Preceded by Hamzat Wasl (distinguish وَٱرْ/فَٱرْ -> Case 2 after fatha vs initial ٱرْ -> Case 5)
            is_hamzat_wasl = (
                prev_let["ch"] == "ٱ"
                or (prev_let["ch"] == "ا" and prev_let["pos_in_word"] == 0
                    and get_primary_vowel(prev_let["diac"]) in ("none", "kasra"))
            )
            if is_hamzat_wasl:
                if prev_let["pos_in_word"] > 0 and idx_in_list >= 2 and letters[idx_in_list - 2]["word_idx"] == item["word_idx"]:
                    pre_wasl = letters[idx_in_list - 2]
                    pre_v = get_primary_vowel(pre_wasl["diac"])
                    if pre_v in ("fatha", "damma"):
                        v_ar = "ضم" if pre_v == "damma" else "فتح"
                        found.append({
                            "start": span_start, "end": span_end,
                            "rule_code": "raa_tafkheem",
                            "sub_type": "raa_taf_2",
                            "sub_label": "تفخيم — الحالة 2 (ساكنة بعد فتح/ضم)",
                            "matched_text": w_text,
                            "target_letters": uthmani_text[span_start:span_end],
                            "note": f"تفخيم الراء (الحالة 2): راء ساكنة سُبقت بحرف ({pre_wasl['ch']}) بعده همزة وصل ساقطة وصلاً، فتُسبق بـ{v_ar} مباشر."
                        })
                        continue

                ctx = extract_word_context(uthmani_text, span_start, span_end, expand_prev_word=(idx_in_list >= 2))
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "raa_tafkheem",
                    "sub_type": "raa_taf_5",
                    "sub_label": "تفخيم — الحالة 5 (همزة وصل)",
                    "matched_text": ctx if prev_let["pos_in_word"] == 0 and idx_in_list >= 2 and letters[idx_in_list - 2]["word_idx"] != item["word_idx"] else w_text,
                    "target_letters": uthmani_text[span_start:span_end],
                    "note": "تفخيم الراء (الحالة 5): راء ساكنة وقبلها همزة وصل (كسر عارض أو منفصل)."
                })
                continue

            # 6c. Case 2: Original Sukun after Kasra or Fatha/Damma
            pv = get_primary_vowel(prev_let["diac"])
            if pv == "kasra":
                sukun_note = (
                    f"ترقيق الراء (الحالة 2 — سكون أصلي وصلاً ووقفاً): راء ساكنة سكوناً أصلياً وقبلها حرف مكسور كسراً أصلياً ({prev_let['ch']})."
                    if is_waqf_pos else
                    f"ترقيق الراء (الحالة 2): راء ساكنة وقبلها حرف مكسور كسراً أصلياً ({prev_let['ch']})."
                )
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "raa_tarqeeq",
                    "sub_type": "raa_tar_2",
                    "sub_label": "ترقيق — الحالة 2 (ساكنة بعد كسر)",
                    "matched_text": w_text,
                    "target_letters": uthmani_text[span_start:span_end],
                    "note": sukun_note
                })
                continue
            elif pv in ("fatha", "damma") or (SUPERSCRIPT_ALIF in prev_let["diac"]):
                v_ar = "مضموم" if pv == "damma" else "مفتوح"
                sukun_note = (
                    f"تفخيم الراء (الحالة 2 — سكون أصلي وصلاً ووقفاً): راء ساكنة سكوناً أصلياً وقبلها حرف {v_ar} ({prev_let['ch']})."
                    if is_waqf_pos else
                    f"تفخيم الراء (الحالة 2): راء ساكنة وقبلها حرف {v_ar} ({prev_let['ch']})."
                )
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "raa_tafkheem",
                    "sub_type": "raa_taf_2",
                    "sub_label": "تفخيم — الحالة 2 (ساكنة بعد فتح/ضم)",
                    "matched_text": w_text,
                    "target_letters": uthmani_text[span_start:span_end],
                    "note": sukun_note
                })
                continue

    return found


def detect_alif_rules(uthmani_text, surah_id, ayah_number, letters=None, jalalah_matches=None):
    """
    Detects Alif Maddiyah (Tafkheem / Tarqeeq) strictly following the preceding letter:
      - Tafkheem: after Isti'la (خ ص ض غ ط ق ظ), after open/mufakhkham Raa (except Imalah مَجْر۪ىٰهَا),
        or after Mufakhkhamah Lam of Lafz al-Jalalah.
      - Tarqeeq: after any Istifal letter, after Imalah-thinned Raa, or after Muraqqaqah Lam of Lafz al-Jalalah.
    Handles explicit Alif (ا), Alif Maksura (ى/ٮ), Uthmanic Waw-chair (وٰ), Dagger Alif (ٰ),
    Alifat as-Saba (ا۠ on Waqf), and Waqf Madd al-Iwad (tanween fath at ayah-end / valid stop mark).
    Excludes Huruf Muqatta'at, Silent Zero (ا۟), mid-ayah Tanween Fath, Taa Marbutah (ةً),
    and Alifs dropped in Wasl due to Iltaqa' as-Sakinayn (before ٱ / Sukun / Shadda).
    """
    if letters is None:
        letters = get_base_letters(uthmani_text)
    found = []
    n_let = len(letters)
    if n_let == 0:
        return found

    muqattaat_word_idx = letters[0]["word_idx"] if (surah_id, ayah_number) in MUQATTAAT_AYAHS else -1

    # Map Lafz al-Jalalah Lam letter index -> tafkheem/tarqeeq code (for any dagger alif on Lam)
    jalalah_by_idx = {}
    if jalalah_matches:
        for jm in jalalah_matches:
            jalalah_by_idx[jm["start"]] = jm["rule_code"]

    def trim_span_end(s_idx, e_idx):
        while e_idx > s_idx + 1 and (
            uthmani_text[e_idx - 1] in WAQF_STOP_MARKS
            or uthmani_text[e_idx - 1] == "\u200c"
        ):
            e_idx -= 1
        return e_idx

    def is_dropped_before_sakin(letter_idx, has_maddah):
        if has_maddah:
            return False
        it = letters[letter_idx]
        if it["pos_in_word"] != it["word_len"] - 1:
            return False
        if letter_idx == n_let - 1:
            return False
        if _has_waqf_stop_after_letter(uthmani_text, letters, letter_idx):
            return False
        nxt = letters[letter_idx + 1]
        if nxt["ch"] == "ٱ":
            return True
        if SHADDA in nxt["diac"] or get_primary_vowel(nxt["diac"]) == "sukun":
            return True
        return False

    def emit_alif(span_start, span_end, word_text, prev_ch, prev_item_idx=None,
                  is_iwad=False, waqf_place="", is_alifat_saba=False, is_imalah=False):
        if span_end <= span_start:
            return
        targ = uthmani_text[span_start:span_end]

        if is_imalah:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "alif_tarqeeq",
                "sub_type": "alif_tar_istifal",
                "sub_label": "بعد راء ممالة (إمالة حفص)",
                "matched_text": word_text,
                "target_letters": targ,
                "note": "ترقيق الألف المدية (خاص بحفص): تُرقّق الألف الممالة تبعاً لترقيق الراء بسبب الإمالة الكبرى في ﴿مَجْر۪ىٰهَا﴾."
            })
            return

        # Determine Tafkheem vs Tarqeeq from preceding consonant
        is_jalalah_lam = (prev_item_idx is not None and prev_item_idx in jalalah_by_idx)
        if is_jalalah_lam:
            j_code = jalalah_by_idx[prev_item_idx]
            if j_code == "lafz_jalalah_tafkheem":
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "alif_tafkheem",
                    "sub_type": "alif_taf_jalalah",
                    "sub_label": "بعد لام لفظ الجلالة المفخمة",
                    "matched_text": word_text,
                    "target_letters": targ,
                    "note": "تفخيم الألف المدية: تتبع ما قبلها ففُخّمت لوقوعها بعد لام لفظ الجلالة المفخّمة."
                })
            else:
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "alif_tarqeeq",
                    "sub_type": "alif_tar_jalalah",
                    "sub_label": "بعد لام لفظ الجلالة المرققة",
                    "matched_text": word_text,
                    "target_letters": targ,
                    "note": "ترقيق الألف المدية: تتبع ما قبلها فرُقّقت لوقوعها بعد لام لفظ الجلالة المرقّقة."
                })
            return

        is_istila = (prev_ch in ISTILA_LETTERS)
        is_raa = (prev_ch == "ر")
        is_tafkheem = is_istila or is_raa

        if is_iwad:
            if is_tafkheem:
                reason = f"حرف استعلاء ({prev_ch})" if is_istila else "راء مفتوحة مفخّمة (ر)"
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "alif_tafkheem",
                    "sub_type": "alif_taf_iwad",
                    "sub_label": "وقفاً (مد عوض بعد مفخم)",
                    "matched_text": word_text,
                    "target_letters": targ,
                    "note": f"تفخيم الألف وقفاً{waqf_place} (مد عوض): تُثبت ألفاً مدية عند الوقف وتُفخّم لوقوعها بعد {reason}."
                })
            else:
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "alif_tarqeeq",
                    "sub_type": "alif_tar_iwad",
                    "sub_label": "وقفاً (مد عوض بعد مرقق)",
                    "matched_text": word_text,
                    "target_letters": targ,
                    "note": f"ترقيق الألف وقفاً{waqf_place} (مد عوض): تُثبت ألفاً مدية عند الوقف وتُرقّق لوقوعها بعد حرف استفال ({prev_ch})."
                })
            return

        saba_note = " (من الألفات السبع: تُثبت ألفاً مدية وقفاً فقط وتسقط وصلاً)." if is_alifat_saba else "."
        if is_istila:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "alif_tafkheem",
                "sub_type": "alif_taf_istila",
                "sub_label": "بعد حرف استعلاء",
                "matched_text": word_text,
                "target_letters": targ,
                "note": f"تفخيم الألف المدية: تتبع ما قبلها ففُخّمت لوقوعها بعد حرف استعلاء ({prev_ch}){saba_note}"
            })
        elif is_raa:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "alif_tafkheem",
                "sub_type": "alif_taf_raa",
                "sub_label": "بعد راء مفخمة",
                "matched_text": word_text,
                "target_letters": targ,
                "note": f"تفخيم الألف المدية: تتبع ما قبلها ففُخّمت لوقوعها بعد راء مفتوحة مفخّمة (ر){saba_note}"
            })
        else:
            found.append({
                "start": span_start, "end": span_end,
                "rule_code": "alif_tarqeeq",
                "sub_type": "alif_tar_istifal",
                "sub_label": "بعد حرف استفال",
                "matched_text": word_text,
                "target_letters": targ,
                "note": f"ترقيق الألف المدية: تتبع ما قبلها فرُقّقت لوقوعها بعد حرف استفال ({prev_ch}){saba_note}"
            })

    for i, item in enumerate(letters):
        if item["word_idx"] == muqattaat_word_idx:
            continue
        ch = item["ch"]
        diac = item["diac"]
        w_text = item["word_text"]
        s_idx = item["idx"]
        e_idx = trim_span_end(s_idx, item["end"])
        prev_let = letters[i - 1] if (i > 0 and letters[i - 1]["word_idx"] == item["word_idx"]) else None

        # A. Written Alif (ا)
        if ch == "ا":
            if SILENT_ZERO in diac or SHADDA in diac:
                continue
            is_saba = (UPRIGHT_ZERO in diac)
            # Reject voweled/sakin alif (unless only MADDAH_ABOVE or UPRIGHT_ZERO)
            if get_primary_vowel(diac) != "none":
                continue
            if prev_let is None:
                continue
            p_diac = prev_let["diac"]
            p_v = get_primary_vowel(p_diac)
            # Check combining Hamza Above (e.g., بِـَٔاخَرِينَ -> true preceding consonant is ء)
            true_prev_ch = "ء" if (HAMZA_ABOVE in p_diac) else prev_let["ch"]
            is_prev_tanween_fath = ("\u064B" in p_diac) or (FATHA in p_diac and any(im in p_diac for im in IQLAB_MEEM_CHARS))

            if is_prev_tanween_fath:
                # Only count Madd al-Iwad Alif at Ayah-end or valid Uthmanic Waqf stop mark (and never on ةً)
                if true_prev_ch == "ة":
                    continue
                is_ayah_end = (i == n_let - 1)
                has_waqf = (not is_ayah_end) and _has_waqf_stop_after_letter(uthmani_text, letters, i)
                if is_ayah_end or has_waqf:
                    waqf_place = "" if is_ayah_end else " عند علامة الوقف"
                    emit_alif(s_idx, e_idx, w_text, true_prev_ch, is_iwad=True, waqf_place=waqf_place)
                continue

            if p_v == "fatha":
                if (not is_saba) and is_dropped_before_sakin(i, MADDAH_ABOVE in diac):
                    continue
                emit_alif(s_idx, e_idx, w_text, true_prev_ch, is_alifat_saba=is_saba)
            continue

        # B. Alif Maksura (ى / ٮ) carrying no vowel of its own (optional ٰ or ٓ) after Fatha / Imalah
        if ch in ("ى", "ٮ"):
            if SILENT_ZERO in diac or SHADDA in diac:
                continue
            has_own_vowel = any(v in diac for v in (FATHA, DAMMA, KASRA, "\u064B", "\u064C", "\u064D")) or any(sc in diac for sc in SUKUN_CHARS)
            if not has_own_vowel and prev_let is not None:
                p_diac = prev_let["diac"]
                p_v = get_primary_vowel(p_diac)
                if IMALAH_DIAMOND in p_diac or (surah_id == 11 and ayah_number == 41 and "مجريها" in item["word_plain"]):
                    emit_alif(s_idx, e_idx, w_text, prev_let["ch"], is_imalah=True)
                    continue
                if p_v == "fatha":
                    is_saba = (UPRIGHT_ZERO in diac)
                    if (not is_saba) and is_dropped_before_sakin(i, MADDAH_ABOVE in diac):
                        continue
                    true_prev_ch = "ء" if (HAMZA_ABOVE in p_diac) else prev_let["ch"]
                    emit_alif(s_idx, e_idx, w_text, true_prev_ch, is_alifat_saba=is_saba)
                    continue

        # C. Uthmanic Waw-chair for Alif (e.g., ٱلصَّلَوٰةَ، ٱلزَّكَوٰةَ، ٱلْحَيَوٰةَ)
        if ch == "و" and (SUPERSCRIPT_ALIF in diac) and (SHADDA not in diac):
            has_own_vowel = any(v in diac for v in (FATHA, DAMMA, KASRA, "\u064B", "\u064C", "\u064D")) or any(sc in diac for sc in SUKUN_CHARS)
            if not has_own_vowel and prev_let is not None and get_primary_vowel(prev_let["diac"]) == "fatha":
                true_prev_ch = "ء" if (HAMZA_ABOVE in prev_let["diac"]) else prev_let["ch"]
                emit_alif(s_idx, e_idx, w_text, true_prev_ch)
                continue

        # D. Dagger Alif (SUPERSCRIPT_ALIF ٰ) attached directly to a consonant (e.g., ٱلسَّمَـٰوَٰتِ، وَأَبْصَـٰرَهُمْ، ذَٰلِكَ، صِرَٰطَ)
        if SUPERSCRIPT_ALIF in diac and ch not in ("ا", "ى", "ٮ"):
            dag_pos = uthmani_text.find(SUPERSCRIPT_ALIF, s_idx, e_idx)
            if dag_pos != -1:
                a_start = dag_pos - 1 if (dag_pos > s_idx and uthmani_text[dag_pos - 1] == "\u0640") else dag_pos
                a_end = dag_pos + 1
                if a_end < e_idx and uthmani_text[a_end] == MADDAH_ABOVE:
                    a_end += 1
                if not is_dropped_before_sakin(i, MADDAH_ABOVE in diac):
                    true_ch = "ء" if (HAMZA_ABOVE in diac and uthmani_text.find(HAMZA_ABOVE, s_idx, dag_pos) != -1) else ch
                    emit_alif(a_start, a_end, w_text, true_ch, prev_item_idx=s_idx)

    return found


def _find_prev_base_letter(letters, char_idx):
    """Returns the index in `letters` of the base letter immediately preceding or containing `char_idx`."""
    best = -1
    for i, it in enumerate(letters):
        if it["idx"] < char_idx:
            best = i
        else:
            break
    return best


def _find_containing_letter(letters, char_idx):
    for i, it in enumerate(letters):
        if it["idx"] <= char_idx < it["end"]:
            return i
    return -1


def _is_trailing_silent_alif(letters, idx, word_idx):
    """Returns True if letters[idx] is a silent-zero letter or trailing Alif Fariqah (اْ / ا۟ / ا after و)."""
    it = letters[idx]
    if it["word_idx"] != word_idx:
        return False
    if SILENT_ZERO in it["diac"]:
        return True
    if it["ch"] == "ا" and it["pos_in_word"] == it["word_len"] - 1 and idx > 0 and letters[idx - 1]["ch"] == "و":
        if get_primary_vowel(it["diac"]) in ("sukun", "none"):
            return True
    return False


def _find_next_base_letter(letters, char_end):
    """Returns index in `letters` of the first base letter at or after `char_end`, skipping silent-zero alif/waw."""
    for i, it in enumerate(letters):
        if it["idx"] >= char_end:
            return i
    return -1


def _is_munfasil_hukmi(word_letters, madd_char_idx):
    """
    Detects Munfasil Hukmi (written attached in Uthmanic script):
      1) Vocative يَا + Hamzah: يَٰٓأَيُّهَا، يَٰٓأَهْلَ، يَٰٓإِبْرَٰهِيمُ، يَٰٓآدَمُ، يَٰٓأُولِى...
      2) Attention هَا + أَنتُمْ / أُولَآءِ: هَٰٓأَنتُمْ، هَٰٓؤُلَآءِ، بِهَٰٓؤُلَآءِ، أَهَٰٓؤُلَآءِ...
    Explicitly excludes هَآؤُمُ (Surah 69:19) which is Muttasil (one lexical word).
    """
    if not word_letters:
        return False
    # Identify letters before and after madd_char_idx inside this word
    before = [it for it in word_letters if it["idx"] < madd_char_idx]
    after = [it for it in word_letters if it["idx"] >= madd_char_idx and not (it["ch"] in ("ا", "ى") and it["idx"] == madd_char_idx)]
    if not before or not after:
        return False

    next_ch = after[0]["ch"]
    if next_ch not in HAMZAH_CHARS:
        return False

    prev_ch = before[-1]["ch"]
    word_plain = word_letters[0]["word_plain"]

    # Case 1: Vocative يَا + Hamzah (word begins with ي then dagger alif / alif madd then hamzah)
    if len(before) == 1 and prev_ch == "ي":
        return True

    # Case 2: Attention هَا in هَٰٓأَنتُمْ or (prefixed) هَٰٓؤُلَآءِ
    if prev_ch == "ه":
        # Check that this is the FIRST madd (after ه), NOT the second madd in هَٰٓؤُلَآءِ
        if "هاولاء" in word_plain or "هؤلاء" in word_plain or "هانتم" in word_plain:
            return True

    return False


def classify_api_madd_spans(uthmani_text, start, end, raw_code, surah_id, ayah_number, letters):
    """
    Refines a single raw API Madd span (m / o / p / n) into one or more scientifically accurate
    (start, end, rule_code, sub_type, sub_label, matched_text, target_letters, note) tuples.
    Handles Muqatta'at splitting, Lazim 4 types + Ayn + Farq, Muttasil vs Munfasil (Haqiqi/Hukmi)
    vs Silah Kubra, Arid vs Leen, and Silah Sughra vs Badal vs Tabii.
    """
    seg = uthmani_text[start:end]
    n_let = len(letters)
    results = []

    # --- A. Muqatta'at Fawatih as-Suwar (Huruf Lazim + Ayn) ---
    if (surah_id, ayah_number) in MUQATTAAT_AYAHS and letters:
        first_w_idx = letters[0]["word_idx"]
        first_w_letters = [it for it in letters if it["word_idx"] == first_w_idx]
        first_w_end = first_w_letters[-1]["end"]
        if start < first_w_end and raw_code == "madd_lazim":
            # Split multi-letter Muqatta'at span (e.g. [m[الٓمٓ]) by individual letters carrying MADDAH_ABOVE
            sub_letters = [it for it in first_w_letters if it["idx"] >= start and it["idx"] < end]
            if not sub_letters:
                c_idx = _find_containing_letter(letters, start)
                if c_idx != -1:
                    sub_letters = [letters[c_idx]]

            w_text = first_w_letters[0]["word_text"]
            for it in sub_letters:
                ch = it["ch"]
                # Skip Alif (no madd) or Hayyun Tahura letters without maddah
                if ch in ("ا", "ٱ") or (ch in HAYYUN_TAHURA_CHARS and MADDAH_ABOVE not in it["diac"]):
                    continue
                if MADDAH_ABOVE not in it["diac"] and len(sub_letters) > 1:
                    continue

                pos_w = it["pos_in_word"]
                next_w_ch = first_w_letters[pos_w + 1]["ch"] if (pos_w + 1 < len(first_w_letters)) else ""

                if ch == "ع":
                    results.append((
                        it["idx"], it["end"], "madd_lazim",
                        "madd_lazim_ayn", "حرف العين (4 أو 6 حركات)",
                        w_text, uthmani_text[it["idx"]:it["end"]],
                        "مد لازم حرفي في حرف (العين) من فواتح السور: وسطه حرف لين، فيُمد عند حفص 4 أو 6 حركات (والطول 6 مقدم)."
                    ))
                elif (ch == "ل" and next_w_ch == "م") or (ch == "س" and next_w_ch == "م"):
                    results.append((
                        it["idx"], it["end"], "madd_lazim",
                        "madd_lazim_harfi_muthaqqal", "حرفي مثقل (6 حركات)",
                        w_text, uthmani_text[it["idx"]:it["end"]],
                        f"مد لازم حرفي مثقل (6 حركات لزوماً): حرف ({ch}) في فواتح السور هجاؤه 3 أحرف وسطها مد وآخره ساكن مدغم فيما بعده."
                    ))
                else:
                    results.append((
                        it["idx"], it["end"], "madd_lazim",
                        "madd_lazim_harfi_mukhaffaf", "حرفي مخفف (6 حركات)",
                        w_text, uthmani_text[it["idx"]:it["end"]],
                        f"مد لازم حرفي مخفف (6 حركات لزوماً): حرف ({ch}) في فواتح السور هجاؤه 3 أحرف وسطها مد وآخره ساكن غير مدغم."
                    ))
            if results:
                return results

    # Locate letter context around `start`..`end`
    c_idx = _find_containing_letter(letters, start)
    p_idx = _find_prev_base_letter(letters, start)
    anchor_idx = c_idx if c_idx != -1 else p_idx
    anchor_word_idx = letters[anchor_idx]["word_idx"] if anchor_idx != -1 else -1
    word_letters = [it for it in letters if it["word_idx"] == anchor_word_idx] if anchor_word_idx != -1 else []
    word_text = word_letters[0]["word_text"] if word_letters else extract_word_context(uthmani_text, start, end)
    word_plain = word_letters[0]["word_plain"] if word_letters else normalize_arabic_plain(word_text)

    # Next base letter after `end`, skipping silent-zero letters (e.g. ا۟ in قَالُوٓاْ إِنَّا)
    nxt_idx = _find_next_base_letter(letters, end)
    while nxt_idx != -1 and nxt_idx < n_let and _is_trailing_silent_alif(letters, nxt_idx, anchor_word_idx):
        nxt_idx += 1
    nxt_letter = letters[nxt_idx] if (nxt_idx != -1 and nxt_idx < n_let) else None

    # --- B. Madd Lazim Kalimi (Muthaqqal / Mukhaffaf / Farq) ---
    if raw_code == "madd_lazim":
        if (surah_id, ayah_number) in MADD_KALIMI_MUKHAFFAF_LOCATIONS and ("الان" in word_plain or "الءان" in word_plain or "الن" in word_plain):
            return [(
                start, end, "madd_lazim",
                "madd_lazim_kalimi_mukhaffaf", "كلمي مخفف (6 حركات)",
                word_text, seg,
                "مد لازم كلمي مخفف (6 حركات لزوماً — أحد الموضعين الوحيدين في القرآن الكريم في سورة يونس: 51 و91، ويجوز فيه أيضاً التسهيل بدون مد)."
            )]
        if (surah_id, ayah_number) in MADD_FARQ_LOCATIONS and ("الذكرين" in word_plain or "الله" in word_plain):
            return [(
                start, end, "madd_lazim",
                "madd_lazim_farq", "مد الفرق — كلمي مثقل (6 حركات)",
                word_text, seg,
                "مد لازم كلمي مثقل يُسمى (مدّ الفرق) للتفريق بين الاستفهام والخبر: يُمد 6 حركات إبدالاً، ويجوز فيه وجه التسهيل."
            )]
        return [(
            start, end, "madd_lazim",
            "madd_lazim_kalimi_muthaqqal", "كلمي مثقل (6 حركات)",
            word_text, seg,
            "مد لازم كلمي مثقل (6 حركات لزوماً): جاء بعد حرف المد حرف مشدد (سكون أصلي مدغم) في كلمة واحدة."
        )]

    # --- C. Silah Kubra (Small Waw ۥ or Small Yaa ۦ after Haa + Hamzah in next word) ---
    has_small_silah_char = (SMALL_WAW in seg) or (SMALL_YAA in seg)
    if has_small_silah_char and anchor_idx != -1 and letters[anchor_idx]["ch"] == "ه":
        is_followed_by_hamzah = (nxt_letter is not None and nxt_letter["word_idx"] != anchor_word_idx and nxt_letter["ch"] in HAMZAH_CHARS)
        if raw_code in ("madd_muttasil", "madd_munfasil") or (MADDAH_ABOVE in seg) or is_followed_by_hamzah:
            ctx = extract_word_context(uthmani_text, start, end, expand_next_word=True)
            return [(
                start, end, "madd_silah_kubra",
                "silah_kubra", "صلة كبرى (4–5 حركات)",
                ctx, seg,
                "مد الصلة الكبرى (4 أو 5 حركات من طريق الشاطبية): هاء ضمير موصولة جاء بعدها همزة قطع في الكلمة التالية."
            )]
        else:
            ctx = extract_word_context(uthmani_text, start, end, expand_next_word=True)
            if surah_id == 25 and ayah_number == 69 and "فيه" in word_plain:
                return [(
                    start, end, "madd_silah_sughra",
                    "silah_sughra_exception", "صلة صغرى (مستثنى حفص)",
                    ctx, seg,
                    "مد الصلة الصغرى (حركتان وصلاً — استثناء خاص بحفص): مُدّت الهاء في ﴿فِيهِۦ مُهَانًا﴾ رغم سبقها بياء ساكنة."
                )]
            return [(
                start, end, "madd_silah_sughra",
                "silah_sughra", "صلة صغرى (حركتان)",
                ctx, seg,
                "مد الصلة الصغرى (حركتان وصلاً): هاء ضمير واقعة بين متحركين دون همزة قطع بعدها."
            )]

    # --- D. Obligatory/Permissible Hamzah Madds -> Split into Munfasil (Haqiqi / Hukmi) vs Muttasil (Mid / End) ---
    if raw_code in ("madd_muttasil", "madd_munfasil") or (raw_code == "madd_arid" and MADDAH_ABOVE in seg):
        # 1) Munfasil Haqiqi: next base letter is in the NEXT word and is a Hamzah
        if nxt_letter is not None and nxt_letter["word_idx"] != anchor_word_idx and nxt_letter["ch"] in HAMZAH_CHARS:
            ctx = extract_word_context(uthmani_text, start, end, expand_next_word=True)
            return [(
                start, end, "madd_munfasil",
                "madd_munfasil_haqiqi", "منفصل حقيقي (كلمتين)",
                ctx, seg,
                "مد جائز منفصل حقيقي (4 أو 5 حركات من طريق الشاطبية): جاء حرف المد في آخر كلمة والهمزة في أول الكلمة التالية."
            )]

        # 2) Munfasil Hukmi: written attached (يَٰٓأَيُّهَا، هَٰٓأَنتُمْ، هَٰٓؤُلَآءِ...)
        if _is_munfasil_hukmi(word_letters, start):
            return [(
                start, end, "madd_munfasil",
                "madd_munfasil_hukmi", "منفصل حكمي (متصل رسماً)",
                word_text, seg,
                "مد جائز منفصل حُكمي (4 أو 5 حركات من طريق الشاطبية): أداة نداء (يا) أو تنبيه (ها) متصلة رسماً بكلمة تبدأ بهمزة."
            )]

        # 3) Muttasil: Hamzah in the SAME word -> check if Hamzah is final (متطرف) or medial (متوسط)
        is_end_hamzah = False
        if nxt_letter is not None and nxt_letter["word_idx"] == anchor_word_idx and nxt_letter["ch"] in HAMZAH_CHARS:
            # Check if any non-silent letter follows this hamzah in the same word
            rem = [it for it in word_letters if it["idx"] > nxt_letter["idx"] and (SILENT_ZERO not in it["diac"])]
            if not rem:
                is_end_hamzah = True
        if is_end_hamzah:
            return [(
                start, end, "madd_muttasil",
                "madd_muttasil_end", "متصل متطرف الهمز (4–5 وصلاً / 6 وقفاً)",
                word_text, seg,
                "مد واجب متصل متطرف الهمز: اجتمع حرف المد والهمزة في آخر كلمة واحدة؛ يُمد 4 أو 5 حركات وصلاً، ويجوز 6 حركات عند الوقف."
            )]
        return [(
            start, end, "madd_muttasil",
            "madd_muttasil_mid", "متصل متوسط الهمز (4–5 حركات)",
            word_text, seg,
            "مد واجب متصل (4 أو 5 حركات وجوباً عند حفص): اجتمع حرف المد والهمزة في كلمة واحدة."
        )]

    # --- E. Permissible Stop Madd ([p[) -> Split into Madd Leen vs Madd Arid lis-Sukun ---
    if raw_code == "madd_arid":
        # Check the madd letter and the vowel of the letter immediately before it
        madd_ch = letters[c_idx]["ch"] if c_idx != -1 else ""
        prev_for_vowel = letters[c_idx - 1] if (c_idx > 0 and letters[c_idx - 1]["word_idx"] == anchor_word_idx) else None
        prev_v = get_primary_vowel(prev_for_vowel["diac"]) if prev_for_vowel else "none"
        if madd_ch in ("و", "ي", "ى") and prev_v == "fatha":
            return [(
                start, end, "madd_leen",
                "leen_arid", "مد لين (2/4/6 وقفاً)",
                word_text, seg,
                "مد اللين العارض للسكون: واو أو ياء ساكنة مفتوح ما قبلها وبعدها سكون عارض للوقف؛ يجوز فيه وقفاً 2 أو 4 أو 6 حركات، ولا مدّ فيه وصلاً."
            )]
        return [(
            start, end, "madd_arid",
            "arid_sukun", "عارض للسكون (2/4/6 وقفاً)",
            word_text, seg,
            "مد عارض للسكون: حرف مد جاء بعده حرف متحرك يُسكّن للوقف؛ يجوز فيه وقفاً 2 أو 4 أو 6 حركات، ووصلاً يُمد حركتين."
        )]

    # --- F. Normal Madd ([n[) -> Check Badal vs Tamkeen vs Tabii ---
    if raw_code == "madd_tabii":
        # Check if preceded directly by Hamzah (e.g. ءَادَمَ / لِإِيلَٰفِ? Wait: in ءَادَمَ the dagger alif is on ء)
        is_badal = False
        if c_idx != -1 and letters[c_idx]["ch"] in HAMZAH_CHARS:
            # Dagger alif sitting directly on a Hamzah letter (e.g. ءَٰدَمَ or إِيمَٰنًا? In ءَٰ, char is ء)
            is_badal = True
        elif c_idx != -1 and letters[c_idx]["ch"] in ("ا", "ى", "و", "ي") and c_idx > 0:
            pl = letters[c_idx - 1]
            if pl["word_idx"] == anchor_word_idx and pl["ch"] in HAMZAH_CHARS:
                is_badal = True

        if is_badal:
            return [(
                start, end, "madd_badal",
                "badal", "مد بدل (حركتان)",
                word_text, seg,
                "مد البدل (حركتان عند حفص): تقدّمت الهمزة على حرف المد في كلمة واحدة دون همز أو سكون بعده."
            )]

        # Check Tamkeen on small high yaa (النبيّين / أميّين)
        if SMALL_HIGH_YAA in seg or (c_idx != -1 and letters[c_idx]["ch"] == "ي" and SHADDA in letters[c_idx]["diac"] and KASRA in letters[c_idx]["diac"]):
            return [(
                start, end, "madd_tabii",
                "tabii_tamkeen", "مد التمكين (حركتان)",
                word_text, seg,
                "مد التمكين (حركتان): ياءان أولاهما مشددة مكسورة والثانية ساكنة مدية؛ يُمكّن المد لئلا تسقط الياء."
            )]

        return [(
            start, end, "madd_tabii",
            "tabii_kalimi", "طبيعي كلمي (حركتان)",
            word_text, seg,
            "مد طبيعي أصلي (حركتان): لا يتوقف على همز أو سكون، وتقوم ذات الحرف به."
        )]

    return [(start, end, raw_code, "", "", word_text, seg, "")]


def detect_additional_madd_rules(uthmani_text, surah_id, ayah_number, letters, occupied):
    """
    Detects Madd rules omitted by the API markup while applying strict Uthmanic filters:
      - Alifat as-Saba (U+06E0 ۠)
      - Natural Harfi Madd in Muqatta'at (حَيٌّ طَهُرَ)
      - Madd al-Iwad at end of ayah (strictly excluding Taa Marbutah ةً)
      - End-of-ayah Madd al-Leen (if not tagged by API)
      - Madd as-Silah as-Sughra (ۥ / ۦ if not tagged by API)
      - Madd al-Badal (ءَامَنُوا، إِيمَٰنًا، أُوتُوا...)
      - Madd at-Tamkeen (حُيِّيتُمْ، النَّبِيِّـۧنَ، ءَامَنُواْ وَعَمِلُواْ، ٱلَّذِى يُوَسْوِسُ)
      - Written Madd Tabii (قَالَ، يَقُولُ، قِيلَ) with strict Iltaqa' as-Sakinayn & Silent-Zero guards.
    """
    found = []
    n_let = len(letters)
    if n_let == 0:
        return found

    def is_occupied(s, e):
        return any(not (e <= os_ or s >= oe_) for os_, oe_ in occupied)

    # 1. Natural Harfi Madd (حَيٌّ طَهُرَ) in Muqatta'at openings
    if (surah_id, ayah_number) in MUQATTAAT_AYAHS:
        first_w_idx = letters[0]["word_idx"]
        for it in letters:
            if it["word_idx"] != first_w_idx:
                break
            if it["ch"] in HAYYUN_TAHURA_CHARS and MADDAH_ABOVE not in it["diac"]:
                if not is_occupied(it["idx"], it["end"]):
                    found.append({
                        "start": it["idx"], "end": it["end"],
                        "rule_code": "madd_tabii",
                        "sub_type": "tabii_harfi",
                        "sub_label": "طبيعي حرفي — حي طهر (حركتان)",
                        "matched_text": it["word_text"],
                        "target_letters": uthmani_text[it["idx"]:it["end"]],
                        "note": f"مد طبيعي حرفي (حركتان): حرف ({it['ch']}) من حروف (حَيٌّ طَهُرَ) في فواتح السور هجاؤه على حرفين."
                    })

    # 2. Madd al-Iwad at the end of the ayah (excluding Taa Marbutah ةً!)
    last_word_idx = letters[-1]["word_idx"]
    last_word_letters = [it for it in letters if it["word_idx"] == last_word_idx]
    tanween_fath_item = None
    for it in reversed(last_word_letters):
        if "ً" in it["diac"]:
            tanween_fath_item = it
            break
    if tanween_fath_item is not None and tanween_fath_item["ch"] != "ة":
        iwad_start = tanween_fath_item["idx"]
        iwad_end = last_word_letters[-1]["end"]
        if not is_occupied(iwad_start, iwad_end):
            found.append({
                "start": iwad_start, "end": iwad_end,
                "rule_code": "madd_iwad",
                "sub_type": "iwad_waqf",
                "sub_label": "مد عوض (حركتان وقفاً)",
                "matched_text": tanween_fath_item["word_text"],
                "target_letters": uthmani_text[iwad_start:iwad_end],
                "note": "مد العوض (حركتان وقفاً): الوقف على التنوين المنصوب بألف مدية (وليس على تاء مربوطة)."
            })

    # 3. End-of-ayah Madd al-Leen fallback (e.g., مِنْ خَوْفٍ، ٱلْبَيْتِ، شَىْءٍ if API didn't tag [p[)
    if len(last_word_letters) >= 3 and tanween_fath_item is None:
        penult = last_word_letters[-2]
        antepenult = last_word_letters[-3]
        if (penult["ch"] in ("و", "ي", "ى")
                and get_primary_vowel(penult["diac"]) in ("sukun", "none")
                and SHADDA not in penult["diac"]
                and get_primary_vowel(antepenult["diac"]) == "fatha"
                and not is_occupied(penult["idx"], penult["end"])):
            found.append({
                "start": penult["idx"], "end": penult["end"],
                "rule_code": "madd_leen",
                "sub_type": "leen_arid",
                "sub_label": "مد لين (2/4/6 وقفاً)",
                "matched_text": penult["word_text"],
                "target_letters": uthmani_text[penult["idx"]:penult["end"]],
                "note": "مد اللين العارض للسكون: واو أو ياء ساكنة مفتوح ما قبلها وبعدها سكون عارض للوقف (2 أو 4 أو 6 حركات وقفاً)."
            })

    # 4. Scan all letters for Alifat as-Saba, Silah Sughra, Badal, Tamkeen, and Written Madd Tabii
    muqattaat_word_idx = letters[0]["word_idx"] if (surah_id, ayah_number) in MUQATTAAT_AYAHS else -1

    for i, item in enumerate(letters):
        if item["word_idx"] == muqattaat_word_idx:
            continue
        ch = item["ch"]
        diac = item["diac"]
        s_idx, e_idx = item["idx"], item["end"]

        # 4a. Alifat as-Saba (U+06E0 ۠)
        if UPRIGHT_ZERO in diac and ch in ("ا", "ى"):
            if not is_occupied(s_idx, e_idx):
                found.append({
                    "start": s_idx, "end": e_idx,
                    "rule_code": "madd_tabii",
                    "sub_type": "tabii_alifat_saba",
                    "sub_label": "الألفات السبع (تُمد وقفاً)",
                    "matched_text": item["word_text"],
                    "target_letters": uthmani_text[s_idx:e_idx],
                    "note": "من الألفات السبع (عليها صفر مستطيل): تسقط وصلاً وتُثبت ألفاً مدية حركتين عند الوقف عليها."
                })
            continue

        # 4b. Un-tagged Silah Sughra (ۥ / ۦ on Haa)
        if ch == "ه" and ((SMALL_WAW in diac) or (SMALL_YAA in diac)) and MADDAH_ABOVE not in diac:
            silah_char = SMALL_WAW if SMALL_WAW in diac else SMALL_YAA
            rel_pos = uthmani_text.find(silah_char, s_idx, e_idx)
            if rel_pos != -1 and not is_occupied(rel_pos, rel_pos + 1):
                ctx = extract_word_context(uthmani_text, rel_pos, rel_pos + 1, expand_next_word=True)
                if surah_id == 25 and ayah_number == 69 and "فيه" in item["word_plain"]:
                    found.append({
                        "start": rel_pos, "end": rel_pos + 1,
                        "rule_code": "madd_silah_sughra",
                        "sub_type": "silah_sughra_exception",
                        "sub_label": "صلة صغرى (مستثنى حفص)",
                        "matched_text": ctx,
                        "target_letters": silah_char,
                        "note": "مد الصلة الصغرى (حركتان وصلاً — استثناء خاص بحفص): مُدّت الهاء في ﴿فِيهِۦ مُهَانًا﴾ رغم سبقها بياء ساكنة."
                    })
                else:
                    found.append({
                        "start": rel_pos, "end": rel_pos + 1,
                        "rule_code": "madd_silah_sughra",
                        "sub_type": "silah_sughra",
                        "sub_label": "صلة صغرى (حركتان)",
                        "matched_text": ctx,
                        "target_letters": silah_char,
                        "note": "مد الصلة الصغرى (حركتان وصلاً): هاء ضمير واقعة بين متحركين دون همزة قطع بعدها."
                    })

        # 4c. Small High Yaa (ۧ U+06E7) Tamkeen (النَّبِيِّـۧنَ، أُمِّيِّـۧنَ)
        if ch == "ي" and (SHADDA in diac) and (KASRA in diac) and (SMALL_HIGH_YAA in diac):
            rel_pos = uthmani_text.find(SMALL_HIGH_YAA, s_idx, e_idx)
            if rel_pos != -1 and not is_occupied(rel_pos, rel_pos + 1):
                found.append({
                    "start": rel_pos, "end": rel_pos + 1,
                    "rule_code": "madd_tabii",
                    "sub_type": "tabii_tamkeen",
                    "sub_label": "مد التمكين (حركتان)",
                    "matched_text": item["word_text"],
                    "target_letters": uthmani_text[s_idx:e_idx],
                    "note": "مد التمكين (حركتان): ياء مشددة مكسورة تلتها ياء مدية ساكنة؛ يُمكّن المد لبيان الياءين."
                })

        # 4d. Written Madd Letter Candidate (ا / ى / و / ي)
        if ch not in ("ا", "ى", "ٮ", "و", "ي"):
            continue
        if is_occupied(s_idx, e_idx):
            continue
        if SILENT_ZERO in diac or UPRIGHT_ZERO in diac or SHADDA in diac or MADDAH_ABOVE in diac:
            continue
        # Madd letters carry no vowel/sukun (only optional dagger alif on ى)
        if get_primary_vowel(diac) not in ("none",):
            if not (ch == "ى" and SUPERSCRIPT_ALIF in diac and not any(v in diac for v in (FATHA, DAMMA, KASRA, "ً", "ٌ", "ٍ"))):
                continue
        if i == 0 or letters[i - 1]["word_idx"] != item["word_idx"]:
            continue

        prev_let = letters[i - 1]
        prev_v = get_primary_vowel(prev_let["diac"])
        madd_kind = ""
        if ch == "ا" and prev_v == "fatha":
            madd_kind = "alif"
        elif ch in ("ى", "ٮ") and prev_v == "fatha":
            madd_kind = "alif"
        elif ch == "ى" and prev_v == "kasra":
            madd_kind = "yaa"
        elif ch == "و" and prev_v == "damma":
            madd_kind = "waw"
        elif ch == "ي" and prev_v == "kasra":
            madd_kind = "yaa"
        else:
            continue

        # Look ahead to next non-silent-zero letter
        nxt_i = i + 1
        while nxt_i < n_let and _is_trailing_silent_alif(letters, nxt_i, item["word_idx"]):
            nxt_i += 1
        nxt_let = letters[nxt_i] if nxt_i < n_let else None

        # Guard: Same-word next letter checks
        if nxt_let is not None and nxt_let["word_idx"] == item["word_idx"]:
            # If followed by Hamzah in same word -> Muttasil (higher priority)
            if nxt_let["ch"] in HAMZAH_CHARS:
                continue
            # If followed by Shadda or Sukun -> Lazim (higher priority)
            if SHADDA in nxt_let["diac"] or get_primary_vowel(nxt_let["diac"]) == "sukun":
                continue
            # If this is the 2nd-to-last letter of the ayah -> Arid lis-Sukun (higher priority)
            if nxt_i == n_let - 1:
                continue
        else:
            # At end of word: Guard against Iltaqa' as-Sakinayn (dropping madd before Hamzat Wasl / Sukun in next word)
            if nxt_let is not None:
                if nxt_let["ch"] == "ٱ":
                    continue
                if SHADDA in nxt_let["diac"] or get_primary_vowel(nxt_let["diac"]) == "sukun":
                    continue
                # If next word starts with Hamzah -> Munfasil (higher priority)
                if nxt_let["ch"] in HAMZAH_CHARS:
                    continue

        # Classify valid 2-count Madd: Badal vs Tamkeen vs Written Tabii
        if prev_let["ch"] in HAMZAH_CHARS:
            found.append({
                "start": s_idx, "end": e_idx,
                "rule_code": "madd_badal",
                "sub_type": "badal",
                "sub_label": "مد بدل (حركتان)",
                "matched_text": item["word_text"],
                "target_letters": uthmani_text[s_idx:e_idx],
                "note": "مد البدل (حركتان عند حفص): تقدّمت الهمزة على حرف المد في كلمة واحدة دون همز أو سكون بعده."
            })
        elif (madd_kind == "yaa" and prev_let["ch"] == "ي" and SHADDA in prev_let["diac"]):
            found.append({
                "start": s_idx, "end": e_idx,
                "rule_code": "madd_tabii",
                "sub_type": "tabii_tamkeen",
                "sub_label": "مد التمكين (حركتان)",
                "matched_text": item["word_text"],
                "target_letters": uthmani_text[s_idx:e_idx],
                "note": "مد التمكين (حركتان): ياءان أولاهما مشددة مكسورة والثانية ساكنة مدية؛ يُمكّن المد لئلا تسقط الياء."
            })
        elif (nxt_let is not None and nxt_let["word_idx"] != item["word_idx"]
              and ((madd_kind == "waw" and nxt_let["ch"] == "و") or (madd_kind == "yaa" and nxt_let["ch"] == "ي"))):
            ctx = extract_word_context(uthmani_text, s_idx, e_idx, expand_next_word=True)
            found.append({
                "start": s_idx, "end": e_idx,
                "rule_code": "madd_tabii",
                "sub_type": "tabii_tamkeen",
                "sub_label": "مد التمكين (حركتان)",
                "matched_text": ctx,
                "target_letters": uthmani_text[s_idx:e_idx],
                "note": "مد التمكين (حركتان): التقاء حرف المد بمثله المتحرك في الكلمة التالية؛ يُمكّن المد لئلا يُدغم."
            })
        else:
            found.append({
                "start": s_idx, "end": e_idx,
                "rule_code": "madd_tabii",
                "sub_type": "tabii_kalimi",
                "sub_label": "طبيعي كلمي (حركتان)",
                "matched_text": item["word_text"],
                "target_letters": uthmani_text[s_idx:e_idx],
                "note": "مد طبيعي أصلي (حركتان): لا يتوقف على همز أو سكون، وتقوم ذات الحرف به."
            })

    return found



def _has_waqf_stop_after_letter(uthmani_text, letters, letter_idx):
    """Returns True if a valid Uthmanic stop mark (ۖ ۗ ۘ ۚ ۛ — excluding ۙ لا تقف) follows this word-final letter."""
    it = letters[letter_idx]
    if it["pos_in_word"] != it["word_len"] - 1:
        return False
    end_bound = letters[letter_idx + 1]["idx"] if (letter_idx + 1 < len(letters)) else len(uthmani_text)
    between = uthmani_text[it["idx"]:end_bound]
    return any(ch in WAQF_STOP_MARKS for ch in between)


def _is_assimilated_qalqalah(letters, letter_idx):
    """Returns True if a Qalqalah letter lacks explicit sukun and is assimilated into the next letter (Idgham)."""
    it = letters[letter_idx]
    if any(sc in it["diac"] for sc in SUKUN_CHARS):
        return False
    if letter_idx + 1 >= len(letters):
        return False
    nxt = letters[letter_idx + 1]
    return (it["ch"], nxt["ch"]) in QALQALAH_IDGHAM_PAIRS


def classify_api_qalqalah_span(uthmani_text, start, end, surah_id, ayah_number, letters):
    """
    Classifies an API-tagged Qalqalah span (`q` / `qalaqah`) into:
      - `qalqalah_kubra` (`qalqalah_kubra_akbar` | `qalqalah_kubra_mukhaffaf` | `qalqalah_kubra_waqf`)
      - `qalqalah_sughra` (`qalqalah_sughra_mid` | `qalqalah_sughra_end_wasl`)
    Returns `(letter_idx, rule_code, sub_type, sub_label, matched_text, target_letters, note)` or `None` if excluded.
    """
    n_let = len(letters)
    if n_let == 0:
        return None

    c_idx = _find_containing_letter(letters, start)
    if c_idx == -1:
        # Search for a Qalqalah letter inside [start, end)
        for idx, it in enumerate(letters):
            if start <= it["idx"] < end and it["ch"] in QALQALAH_LETTERS:
                c_idx = idx
                break
    if c_idx == -1:
        return None

    it = letters[c_idx]
    ch = it["ch"]
    diac = it["diac"]

    # Guard 1: Skip Huruf Muqatta'at (e.g., قٓ = قاف ends with فْ not قْ)
    if (surah_id, ayah_number) in MUQATTAAT_AYAHS and it["word_idx"] == letters[0]["word_idx"]:
        return None

    # Guard 2: Must be a Qalqalah letter and not silent-zero
    if ch not in QALQALAH_LETTERS or SILENT_ZERO in diac:
        return None

    is_ayah_end = (c_idx == n_let - 1)
    is_word_end = (it["pos_in_word"] == it["word_len"] - 1)
    has_waqf = (not is_ayah_end) and _has_waqf_stop_after_letter(uthmani_text, letters, c_idx)

    # Guard 3: Exclude Idgham (Mutamathilayn / Mutajanisayn / Mutaqaribayn) mid-ayah
    if (not is_ayah_end) and (not has_waqf) and _is_assimilated_qalqalah(letters, c_idx):
        return None

    w_text = it["word_text"]
    seg = uthmani_text[start:end]

    if is_ayah_end:
        if SHADDA in diac:
            return (
                c_idx, "qalqalah_kubra", "qalqalah_kubra_akbar", "كبرى مشددة (أكبر)",
                w_text, seg,
                f"قلقلة كبرى مشددة (أكبر — أقوى المراتب): حرف ({ch}) من حروف (قطب جد) مشدد في آخر الآية، يُنبر عليه وتُبيّن قلقلته عند الوقف."
            )
        return (
            c_idx, "qalqalah_kubra", "qalqalah_kubra_mukhaffaf", "كبرى مخففة (رأس آية)",
            w_text, seg,
            f"قلقلة كبرى مخففة (رأس آية): حرف ({ch}) من حروف (قطب جد) ساكن في آخر الآية."
        )

    if has_waqf:
        if SHADDA in diac:
            return (
                c_idx, "qalqalah_kubra", "qalqalah_kubra_akbar", "كبرى مشددة (أكبر)",
                w_text, seg,
                f"قلقلة كبرى مشددة (أكبر — عند علامة وقف): حرف ({ch}) من حروف (قطب جد) مشدد قبل علامة وقف عثمانية."
            )
        return (
            c_idx, "qalqalah_kubra", "qalqalah_kubra_waqf", "كبرى عند علامة وقف",
            w_text, seg,
            f"قلقلة كبرى عند علامة الوقف: حرف ({ch}) من حروف (قطب جد) ساكن في آخر الكلمة قبل علامة وقف عثمانية (وتكون صغرى عند الوصل)."
        )

    if is_word_end:
        return (
            c_idx, "qalqalah_sughra", "qalqalah_sughra_end_wasl", "صغرى آخر الكلمة وصلاً (كبرى وقفاً)",
            w_text, seg,
            f"قلقلة صغرى وصلاً (وتصير كبرى عند الوقف عليها): حرف ({ch}) من حروف (قطب جد) ساكن في آخر الكلمة وسط الآية."
        )

    return (
        c_idx, "qalqalah_sughra", "qalqalah_sughra_mid", "صغرى وسط الكلمة",
        w_text, seg,
        f"قلقلة صغرى (وسط الكلمة): حرف ({ch}) من حروف (قطب جد) ساكن سكوناً أصلياً في وسط الكلمة."
    )


def detect_additional_qalqalah_rules(uthmani_text, surah_id, ayah_number, letters, qalqalah_letter_indices):
    """
    Detects Qalqalah instances omitted by the API markup:
      1) Ayah-end voweled/mushaddad Qalqalah letters silenced on Waqf (e.g. ٱلْفَلَقِ، أَحَدٌ، وَقَبَ، وَتَبَّ، بِٱلْحَقِّ)
      2) Word-final Qalqalah letters right before a valid Uthmanic Waqf stop mark (ۖ ۗ ۘ ۚ ۛ — excluding ۙ لا تقف)
      3) Fallback for any untagged explicit-sukun Qalqalah letter (e.g. from fallback source)
    Strictly excludes:
      - Tanween Fath (ً U+064B / Madd al-Iwad like أَحَدًا، طَبَقًا، حَسَدًا)
      - Huruf Muqatta'at (قٓ، طه، عٓسٓقٓ)
      - Idgham (Mutamathilayn / Mutajanisayn / Mutaqaribayn) & Iltaqa' as-Sakinayn mid-ayah.
    """
    found = []
    n_let = len(letters)
    if n_let == 0:
        return found

    muqattaat_word_idx = letters[0]["word_idx"] if (surah_id, ayah_number) in MUQATTAAT_AYAHS else -1

    for i, it in enumerate(letters):
        if i in qalqalah_letter_indices:
            continue
        if it["word_idx"] == muqattaat_word_idx:
            continue
        ch = it["ch"]
        if ch not in QALQALAH_LETTERS:
            continue
        diac = it["diac"]
        if SILENT_ZERO in diac:
            continue

        is_ayah_end = (i == n_let - 1)
        is_word_end = (it["pos_in_word"] == it["word_len"] - 1)
        has_waqf = (not is_ayah_end) and _has_waqf_stop_after_letter(uthmani_text, letters, i)

        # Case A: Ayah-end OR valid Waqf stop mark -> Qalqalah Kubra (or Akbar if Shadda)
        if is_ayah_end or has_waqf:
            # Strict Exclusion: Tanween Fath (Madd al-Iwad — stops with Alif, NOT Qalqalah!)
            if "\u064B" in diac:
                continue
            if FATHA in diac and any(im in diac for im in IQLAB_MEEM_CHARS):
                continue

            span_start = it["idx"]
            span_end = it["end"]
            # Trim any trailing waqf mark out of the colored letter span so the stop sign stays clean
            while span_end > span_start + 1 and (uthmani_text[span_end - 1] in WAQF_STOP_MARKS or uthmani_text[span_end - 1] == "\u200c"):
                span_end -= 1

            w_text = it["word_text"]
            targ = uthmani_text[span_start:span_end]
            has_orig_sukun = any(sc in diac for sc in SUKUN_CHARS)

            if SHADDA in diac:
                note = (
                    f"قلقلة كبرى مشددة (أكبر — أقوى المراتب): حرف ({ch}) من حروف (قطب جد) مشدد في آخر الآية، يُنبر عليه وتُبيّن قلقلته عند الوقف."
                    if is_ayah_end else
                    f"قلقلة كبرى مشددة (أكبر — عند علامة وقف): حرف ({ch}) من حروف (قطب جد) مشدد قبل علامة وقف عثمانية."
                )
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "qalqalah_kubra",
                    "sub_type": "qalqalah_kubra_akbar",
                    "sub_label": "كبرى مشددة (أكبر)",
                    "matched_text": w_text,
                    "target_letters": targ,
                    "note": note,
                })
            elif is_ayah_end:
                note = (
                    f"قلقلة كبرى مخففة (رأس آية): حرف ({ch}) من حروف (قطب جد) ساكن في آخر الآية."
                    if has_orig_sukun else
                    f"قلقلة كبرى مخففة (رأس آية — سكون عارض للوقف): حرف ({ch}) من حروف (قطب جد) يُسكّن عند الوقف في آخر الآية."
                )
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "qalqalah_kubra",
                    "sub_type": "qalqalah_kubra_mukhaffaf",
                    "sub_label": "كبرى مخففة (رأس آية)",
                    "matched_text": w_text,
                    "target_letters": targ,
                    "note": note,
                })
            else:
                note = (
                    f"قلقلة كبرى عند علامة الوقف: حرف ({ch}) من حروف (قطب جد) ساكن قبل علامة وقف عثمانية (وتكون صغرى عند الوصل)."
                    if has_orig_sukun else
                    f"قلقلة كبرى عند علامة الوقف: حرف ({ch}) من حروف (قطب جد) يُسكّن عند الوقف على علامة الوقف العثمانية (ويُحرّك عند الوصل)."
                )
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "qalqalah_kubra",
                    "sub_type": "qalqalah_kubra_waqf",
                    "sub_label": "كبرى عند علامة وقف",
                    "matched_text": w_text,
                    "target_letters": targ,
                    "note": note,
                })
            qalqalah_letter_indices.add(i)
            continue

        # Case B: Fallback for untagged explicit-sukun Qalqalah mid-word or word-end mid-ayah
        # (In Uthmanic Hafs script, assimilated Idgham letters NEVER carry an explicit sukun mark)
        if any(sc in diac for sc in SUKUN_CHARS) and (SHADDA not in diac):
            span_start = it["idx"]
            span_end = it["end"]
            w_text = it["word_text"]
            targ = uthmani_text[span_start:span_end]
            if is_word_end:
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "qalqalah_sughra",
                    "sub_type": "qalqalah_sughra_end_wasl",
                    "sub_label": "صغرى آخر الكلمة وصلاً (كبرى وقفاً)",
                    "matched_text": w_text,
                    "target_letters": targ,
                    "note": f"قلقلة صغرى وصلاً (وتصير كبرى عند الوقف عليها): حرف ({ch}) من حروف (قطب جد) ساكن في آخر الكلمة وسط الآية."
                })
            else:
                found.append({
                    "start": span_start, "end": span_end,
                    "rule_code": "qalqalah_sughra",
                    "sub_type": "qalqalah_sughra_mid",
                    "sub_label": "صغرى وسط الكلمة",
                    "matched_text": w_text,
                    "target_letters": targ,
                    "note": f"قلقلة صغرى (وسط الكلمة): حرف ({ch}) من حروف (قطب جد) ساكن سكوناً أصلياً في وسط الكلمة."
                })
            qalqalah_letter_indices.add(i)

    return found


DEFAULT_VISIBLE_RULES = {r[0] for r in RULES_CATALOG if r[5] == 1}


def build_ayah_html(uthmani_text, spans_with_ids):
    """
    Renders disjoint AND strictly nested Tajweed spans into valid HTML.
    - Guarantees exact character-for-character Quranic text parity with `uthmani_text`.
    - Skips crossing intervals cleanly (never produces invalid overlapping HTML tags).
    - Emits `event.stopPropagation()` on nested spans so tapping an inner rule opens only that rule,
      while BOTH outer and inner match IDs exist in DOM for highlighting & Infinite Quiz.
    """
    n_text = len(uthmani_text)
    candidates = sorted(
        [(s, e, rc, mid) for (s, e, rc, mid) in spans_with_ids if 0 <= s < e <= n_text],
        key=lambda x: (x[0], -(x[1] - x[0]), 0 if x[2] not in DEFAULT_VISIBLE_RULES else 1, x[3])
    )
    admitted = []
    for s, e, rc, mid in candidates:
        crosses = False
        for as_, ae_, _, _ in admitted:
            if (s < as_ < e < ae_) or (as_ < s < ae_ < e):
                crosses = True
                break
        if not crosses:
            admitted.append((s, e, rc, mid))

    n_adm = len(admitted)
    children = [[] for _ in range(n_adm)]
    roots = []
    for i in range(n_adm):
        si, ei, _, _ = admitted[i]
        parent = -1
        for j in range(i - 1, -1, -1):
            sj, ej, _, _ = admitted[j]
            if sj <= si and ei <= ej:
                parent = j
                break
        if parent == -1:
            roots.append(i)
        else:
            children[parent].append(i)

    def render_range(r_start, r_end, child_indices):
        parts = []
        cursor = r_start
        for ci in child_indices:
            cs, ce, crc, cmid = admitted[ci]
            if cs < cursor:
                continue
            if cs > cursor:
                parts.append(html.escape(uthmani_text[cursor:cs]))
            inner_html = render_range(cs, ce, children[ci])
            parts.append(
                f'<span id="m_{cmid}" class="tj r_{crc}" data-r="{crc}" data-mid="{cmid}" '
                f'onclick="event.stopPropagation();MushafBridge.onRuleClick({cmid})">{inner_html}</span>'
            )
            cursor = ce
        if cursor < r_end:
            parts.append(html.escape(uthmani_text[cursor:r_end]))
        return "".join(parts)

    return render_range(0, n_text, roots)


def strip_leading_basmalah(uthmani_text, spans):
    m = re.match(r"^(\S+\s+\S+\s+\S+\s+\S+\s+)", uthmani_text)
    if not m:
        return uthmani_text, spans
    prefix = m.group(1)
    if normalize_arabic_plain(prefix) != "بسم الله الرحمن الرحيم":
        return uthmani_text, spans
    cut = len(prefix)
    trimmed = uthmani_text[cut:]
    shifted = []
    for s, e, code in spans:
        if e <= cut:
            continue
        ns = max(0, s - cut)
        ne = e - cut
        if ne > ns:
            shifted.append((ns, ne, code))
    return trimmed, shifted


def fetch_from_alquran_cloud():
    print("[INFO] Fetching Hafs Uthmanic Tajweed Quran from AlQuran Cloud API...", flush=True)
    payload = http_get_json("https://api.alquran.cloud/v1/quran/quran-tajweed", retries=3, timeout=90)
    if payload.get("code") != 200 or "data" not in payload:
        raise RuntimeError("Invalid response from AlQuran Cloud")
    surahs_raw = payload["data"]["surahs"]
    surahs_out = []
    ayahs_out = []
    for s in surahs_raw:
        s_num = int(s["number"])
        s_name = s["name"]
        rev_ar = "مكية" if str(s.get("revelationType", "")).lower() == "meccan" else "مدنية"
        s_ayahs = s["ayahs"]
        start_page = int(s_ayahs[0]["page"]) if s_ayahs else 1
        surahs_out.append({
            "id": s_num,
            "name_ar": s_name,
            "name_clean": clean_surah_name(s_name),
            "revelation_type": rev_ar,
            "ayah_count": len(s_ayahs),
            "start_page": start_page,
        })
        for a in s_ayahs:
            uthmani, spans = parse_alquran_tajweed(a["text"])
            ayah_num = int(a["numberInSurah"])
            if s_num not in (1, 9) and ayah_num == 1:
                uthmani, spans = strip_leading_basmalah(uthmani, spans)
            ayahs_out.append({
                "id": int(a["number"]),
                "surah_id": s_num,
                "ayah_number": ayah_num,
                "page": int(a["page"]),
                "juz": int(a["juz"]),
                "hizb_quarter": int(a.get("hizbQuarter", 1)),
                "text_uthmani": uthmani,
                "spans": spans,
            })
    return surahs_out, ayahs_out, "AlQuran Cloud (quran-tajweed / Hafs Uthmanic)"


def fetch_from_quran_com():
    print("[INFO] Fallback: Fetching Hafs Uthmanic Tajweed Quran from Quran.com API v4...", flush=True)
    chapters_data = http_get_json("https://api.quran.com/api/v4/chapters?language=ar", retries=3, timeout=45)
    chapters = chapters_data["chapters"]
    surahs_out = []
    ayahs_out = []
    global_id = 0
    for ch in chapters:
        s_num = int(ch["id"])
        s_name = "سورة " + ch["name_arabic"]
        rev_ar = "مكية" if ch.get("revelation_place") == "makkah" else "مدنية"
        pages = ch.get("pages", [1])
        start_page = int(pages[0]) if pages else 1
        surahs_out.append({
            "id": s_num,
            "name_ar": s_name,
            "name_clean": clean_surah_name(s_name),
            "revelation_type": rev_ar,
            "ayah_count": int(ch["verses_count"]),
            "start_page": start_page,
        })
        url = (
            f"https://api.quran.com/api/v4/verses/by_chapter/{s_num}"
            "?words=false&fields=text_uthmani_tajweed,page_number,juz_number,rub_el_hizb_number&per_page=300"
        )
        vdata = http_get_json(url, retries=3, timeout=45)
        for v in vdata["verses"]:
            global_id += 1
            uthmani, spans = parse_qurancom_tajweed(v["text_uthmani_tajweed"])
            ayahs_out.append({
                "id": global_id,
                "surah_id": s_num,
                "ayah_number": int(v["verse_number"]),
                "page": int(v["page_number"]),
                "juz": int(v["juz_number"]),
                "hizb_quarter": int(v.get("rub_el_hizb_number", 1)),
                "text_uthmani": uthmani,
                "spans": spans,
            })
    return surahs_out, ayahs_out, "Quran.com API v4 (uthmani_tajweed / Hafs)"


def download_uthmanic_font():
    os.makedirs(os.path.dirname(OUT_FONT), exist_ok=True)
    for url in FONT_URLS:
        try:
            print(f"[INFO] Downloading Uthmanic font from {url}...", flush=True)
            font_bytes = http_get_bytes(url, retries=2, timeout=45)
            if len(font_bytes) > 50_000 and font_bytes[:4] in (b"\x00\x01\x00\x00", b"OTTO", b"true"):
                with open(OUT_FONT, "wb") as f:
                    f.write(font_bytes)
                print(f"[OK] Saved Uthmanic font ({len(font_bytes) / 1024:.1f} KB) to {OUT_FONT}", flush=True)
                return
            print(f"[WARN] Downloaded font from {url} failed validation (size={len(font_bytes)})", flush=True)
        except Exception as exc:
            print(f"[WARN] Font download failed for {url}: {exc}", flush=True)
    raise RuntimeError("Could not download a valid Uthmanic TTF font from any configured URL.")


def download_ui_arabic_font():
    os.makedirs(os.path.dirname(OUT_UI_FONT), exist_ok=True)
    for url in UI_FONT_URLS:
        try:
            print(f"[INFO] Downloading Arabic UI font from {url}...", flush=True)
            font_bytes = http_get_bytes(url, retries=2, timeout=35)
            if len(font_bytes) > 30_000 and font_bytes[:4] in (b"\x00\x01\x00\x00", b"OTTO", b"true"):
                with open(OUT_UI_FONT, "wb") as f:
                    f.write(font_bytes)
                print(f"[OK] Saved Arabic UI font ({len(font_bytes) / 1024:.1f} KB) to {OUT_UI_FONT}", flush=True)
                return
        except Exception as exc:
            print(f"[WARN] UI font download skipped for {url}: {exc}", flush=True)
    print("[WARN] Could not download UI font; app will gracefully use system Arabic font.", flush=True)


IRAB_SOURCE_LABEL = "الإعراب الميسّر (القرآن الكريم — spa5k/tafsir_api)"
IRAB_MIRROR_TEMPLATES = [
    "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@v1.2.3/tafsir/al-i-rab-al-muyassar/{surah}.json",
    "https://fastly.jsdelivr.net/gh/spa5k/tafsir_api@v1.2.3/tafsir/al-i-rab-al-muyassar/{surah}.json",
    "https://raw.githubusercontent.com/spa5k/tafsir_api/main/tafsir/al-i-rab-al-muyassar/{surah}.json",
    "https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir/al-i-rab-al-muyassar/{surah}.json",
]


def clean_irab_text(raw_text):
    """Cleans HTML/control artifacts from Al-Irab Al-Muyassar text while preserving readable structure."""
    if not raw_text:
        return ""
    s = str(raw_text)
    s = re.sub(r"<br\s*/?>", "\n", s, flags=re.IGNORECASE)
    s = re.sub(r"</(?:p|div|li|h\d)>", "\n", s, flags=re.IGNORECASE)
    s = re.sub(r"<[^>]+>", "", s)
    s = html.unescape(s)
    s = s.replace("\r\n", "\n").replace("\r", "\n")
    s = re.sub(r"[ \t\f\v]+", " ", s)
    s = re.sub(r" *\n *", "\n", s)
    s = re.sub(r"\n{3,}", "\n\n", s)
    return s.strip()


def parse_irab_surah_payload(surah_id, payload):
    """Parses per-surah JSON payload from spa5k/tafsir_api into {(surah_id, ayah_num): cleaned_text}."""
    out = {}
    items = None
    if isinstance(payload, dict):
        if isinstance(payload.get("ayahs"), list):
            items = payload["ayahs"]
        elif isinstance(payload.get("verses"), list):
            items = payload["verses"]
        else:
            for k, v in payload.items():
                if str(k).isdigit() and isinstance(v, str):
                    txt = clean_irab_text(v)
                    if txt:
                        out[(int(surah_id), int(k))] = txt
            return out
    elif isinstance(payload, list):
        items = payload

    if items:
        for entry in items:
            if not isinstance(entry, dict):
                continue
            ayah_num = entry.get("ayah") or entry.get("verse") or entry.get("numberInSurah") or entry.get("ayah_number")
            if ayah_num is None:
                continue
            try:
                anum = int(ayah_num)
            except (ValueError, TypeError):
                continue
            s_val = entry.get("surah") or entry.get("surah_id") or surah_id
            try:
                sid = int(s_val)
            except (ValueError, TypeError):
                sid = int(surah_id)
            txt = clean_irab_text(entry.get("text") or entry.get("irab") or "")
            if txt:
                out[(sid, anum)] = txt
    return out


def _fetch_irab_single_surah(surah_id):
    last_err = None
    for tmpl in IRAB_MIRROR_TEMPLATES:
        url = tmpl.format(surah=surah_id)
        try:
            data = http_get_json(url, timeout=45, retries=2)
            parsed = parse_irab_surah_payload(surah_id, data)
            if parsed:
                return surah_id, parsed
        except Exception as e:
            last_err = e
    raise RuntimeError(f"Failed to fetch Al-Irab Al-Muyassar for Surah {surah_id}: {last_err}")


def fetch_irab_al_muyassar():
    """Fetches Al-Irab Al-Muyassar for all 114 surahs in parallel with multi-mirror fallback."""
    print("[INFO] Fetching Al-Irab Al-Muyassar (114 Surahs) in parallel...", flush=True)
    irab_map = {}
    failed_surahs = []
    with ThreadPoolExecutor(max_workers=12) as pool:
        futures = {pool.submit(_fetch_irab_single_surah, sid): sid for sid in range(1, 115)}
        for fut in as_completed(futures):
            sid = futures[fut]
            try:
                _, parsed = fut.result()
                irab_map.update(parsed)
            except Exception as e:
                print(f"[WARN] Irab fetch failed for Surah {sid}: {e}", flush=True)
                failed_surahs.append(sid)

    for sid in list(failed_surahs):
        try:
            time.sleep(1.5)
            _, parsed = _fetch_irab_single_surah(sid)
            irab_map.update(parsed)
            failed_surahs.remove(sid)
        except Exception as e:
            print(f"[WARN] Irab retry failed for Surah {sid}: {e}", flush=True)

    print(f"[OK] Fetched Al-Irab Al-Muyassar: {len(irab_map)} ayahs (failed surahs: {len(failed_surahs)})", flush=True)
    if len(irab_map) < 5500:
        raise RuntimeError(f"Irab integrity check failed: expected >= 5500 ayahs, got {len(irab_map)}")
    return irab_map, IRAB_SOURCE_LABEL


def write_sqlite_database(surahs, ayahs, source_label, out_path=OUT_DB, irab_map=None, irab_source_label=""):
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    if os.path.exists(out_path):
        os.remove(out_path)

    conn = sqlite3.connect(out_path)
    cur = conn.cursor()
    cur.executescript("""
        PRAGMA journal_mode = OFF;
        PRAGMA synchronous = OFF;

        CREATE TABLE meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        );

        CREATE TABLE rules (
            code TEXT PRIMARY KEY,
            name_ar TEXT NOT NULL,
            category TEXT NOT NULL,
            color_hex TEXT NOT NULL,
            description TEXT NOT NULL,
            default_visible INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE TABLE surahs (
            id INTEGER PRIMARY KEY,
            name_ar TEXT NOT NULL,
            name_clean TEXT NOT NULL,
            revelation_type TEXT NOT NULL,
            ayah_count INTEGER NOT NULL,
            start_page INTEGER NOT NULL
        );

        CREATE TABLE ayahs (
            id INTEGER PRIMARY KEY,
            surah_id INTEGER NOT NULL,
            ayah_number INTEGER NOT NULL,
            page INTEGER NOT NULL,
            juz INTEGER NOT NULL,
            hizb_quarter INTEGER NOT NULL DEFAULT 1,
            text_uthmani TEXT NOT NULL,
            text_plain TEXT NOT NULL,
            text_html TEXT NOT NULL
        );

        CREATE TABLE tajweed_matches (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            ayah_id INTEGER NOT NULL,
            surah_id INTEGER NOT NULL,
            ayah_number INTEGER NOT NULL,
            page INTEGER NOT NULL,
            rule_code TEXT NOT NULL,
            sub_type TEXT NOT NULL DEFAULT '',
            sub_label TEXT NOT NULL DEFAULT '',
            matched_text TEXT NOT NULL,
            target_letters TEXT NOT NULL,
            note TEXT NOT NULL
        );

        CREATE TABLE ayah_irab (
            surah_id INTEGER NOT NULL,
            ayah_number INTEGER NOT NULL,
            irab_text TEXT NOT NULL,
            irab_plain TEXT NOT NULL,
            PRIMARY KEY (surah_id, ayah_number)
        );
    """)

    cur.executemany(
        "INSERT INTO rules (code, name_ar, category, color_hex, description, default_visible, sort_order) VALUES (?, ?, ?, ?, ?, ?, ?)",
        RULES_CATALOG,
    )

    cur.executemany(
        "INSERT INTO surahs (id, name_ar, name_clean, revelation_type, ayah_count, start_page) VALUES (?, ?, ?, ?, ?, ?)",
        [(s["id"], s["name_ar"], s["name_clean"], s["revelation_type"], s["ayah_count"], s["start_page"]) for s in surahs],
    )

    match_id_counter = 0
    ayah_rows = []
    match_rows = []

    needs_next_word = {
        "ikhfa_haqiqi", "ikhfa_shafawi", "iqlab",
        "idgham_ghunnah", "idgham_shafawi", "idgham_no_ghunnah",
        "idgham_mutajanisayn", "idgham_mutaqaribayn"
    }

    for a in ayahs:
        uthmani = a["text_uthmani"]
        plain = normalize_arabic_plain(uthmani)
        spans_with_ids = []
        occupied = []

        # Hard build-time integrity check: ZERO raw markup characters allowed in Uthmanic text
        leaked = LEAKED_MARKUP_RE.findall(uthmani)
        if leaked:
            raise RuntimeError(
                f"Leaked markup characters {leaked!r} detected in Surah {a['surah_id']} Ayah {a['ayah_number']}: {uthmani}"
            )

        def can_nest_in_html(s, e):
            for os_, oe_ in occupied:
                if (s < os_ < e < oe_) or (os_ < s < oe_ < e):
                    return False
            return True

        def try_add_span(start, end, rule_code, sub_type, sub_label, matched_text, target_letters, note,
                         index_even_if_overlap=False, allow_nested_html=False):
            nonlocal match_id_counter
            if end <= start:
                return
            overlaps = any(not (end <= os_ or start >= oe_) for os_, oe_ in occupied)
            if overlaps and not index_even_if_overlap:
                return
            match_id_counter += 1
            mid = match_id_counter
            if (not overlaps) or (allow_nested_html and can_nest_in_html(start, end)):
                spans_with_ids.append((start, end, rule_code, mid))
                occupied.append((start, end))
            match_rows.append((
                mid, a["id"], a["surah_id"], a["ayah_number"], a["page"],
                rule_code, sub_type, sub_label, matched_text, target_letters, note
            ))

        letters = get_base_letters(uthmani)
        qalqalah_letter_indices = set()

        # 1. Insert verified API markup spans (including nested tags like [u:2334[[g[مّ]ٍ ل])
        for start, end, rule_code in a["spans"]:
            if rule_code in MADD_API_RAW_CODES:
                refined = classify_api_madd_spans(uthmani, start, end, rule_code, a["surah_id"], a["ayah_number"], letters)
                for rs, re_, rcode, st, sl, ctx, targ, nt in refined:
                    try_add_span(rs, re_, rcode, st, sl, ctx, targ, nt,
                                 index_even_if_overlap=True, allow_nested_html=True)
                continue
            if rule_code == "qalqalah":
                q_res = classify_api_qalqalah_span(uthmani, start, end, a["surah_id"], a["ayah_number"], letters)
                if q_res is not None:
                    q_lidx, q_code, q_st, q_sl, q_ctx, q_targ, q_note = q_res
                    qalqalah_letter_indices.add(q_lidx)
                    try_add_span(start, end, q_code, q_st, q_sl, q_ctx, q_targ, q_note,
                                 index_even_if_overlap=True, allow_nested_html=True)
                continue
            target = uthmani[start:end]
            at_word_end = (end >= len(uthmani) or uthmani[end:end + 1].isspace())
            ctx = extract_word_context(uthmani, start, end, expand_next_word=(rule_code in needs_next_word and at_word_end))
            sub_type, sub_label, note = "", "", ""
            if rule_code in NOON_TANWEEN_RULES:
                sub_type, sub_label, note = classify_api_noon_tanween_span(uthmani, start, end, rule_code)
            try_add_span(start, end, rule_code, sub_type, sub_label, ctx, target, note,
                         index_even_if_overlap=True, allow_nested_html=True)

        # 1b. Detect additional Uthmanic Madd rules (Written Tabii, Badal, Iwad, Tamkeen, Hayyun Tahura, Alifat Saba, Silah)
        for md in detect_additional_madd_rules(uthmani, a["surah_id"], a["ayah_number"], letters, occupied):
            try_add_span(
                md["start"], md["end"], md["rule_code"],
                md.get("sub_type", ""), md.get("sub_label", ""),
                md["matched_text"], md["target_letters"], md["note"]
            )

        # 1c. Detect additional Qalqalah Kubra (ayah-end, waqf marks, mushaddadah/akbar) & fallback explicit-sukun Sughra
        for qq in detect_additional_qalqalah_rules(uthmani, a["surah_id"], a["ayah_number"], letters, qalqalah_letter_indices):
            try_add_span(
                qq["start"], qq["end"], qq["rule_code"],
                qq.get("sub_type", ""), qq.get("sub_label", ""),
                qq["matched_text"], qq["target_letters"], qq["note"],
                index_even_if_overlap=True, allow_nested_html=True
            )

        # 2. Detect Izhar Halqi, Izhar Mutlaq, and Izhar Shafawi
        for iz in detect_izhar_rules(uthmani):
            try_add_span(
                iz["start"], iz["end"], iz["rule_code"],
                iz.get("sub_type", ""), iz.get("sub_label", ""),
                iz["matched_text"], iz["target_letters"], iz["note"]
            )

        # 3. Detect Lafz al-Jalalah (Tafkheem / Tarqeeq)
        jalalah_found = detect_lafz_jalalah_rules(uthmani, letters=letters)
        for lj in jalalah_found:
            try_add_span(
                lj["start"], lj["end"], lj["rule_code"],
                lj.get("sub_type", ""), lj.get("sub_label", ""),
                lj["matched_text"], lj["target_letters"], lj["note"]
            )

        # 3b. Detect Alif Maddiyah (Tafkheem / Tarqeeq)
        for al in detect_alif_rules(uthmani, a["surah_id"], a["ayah_number"], letters=letters, jalalah_matches=jalalah_found):
            try_add_span(
                al["start"], al["end"], al["rule_code"],
                al.get("sub_type", ""), al.get("sub_label", ""),
                al["matched_text"], al["target_letters"], al["note"],
                index_even_if_overlap=True, allow_nested_html=True
            )

        # 4. Detect Raa rules (5 Tafkheem + 4 Tarqeeq + Wajhan + Hafs Imalah)
        # Always index Raa in tajweed_matches even when overlapping idgham_no_ghunnah (e.g. مِن رَّبِّهِمْ)
        for rr in detect_raa_rules(uthmani, a["surah_id"], a["ayah_number"], letters=letters):
            try_add_span(
                rr["start"], rr["end"], rr["rule_code"],
                rr.get("sub_type", ""), rr.get("sub_label", ""),
                rr["matched_text"], rr["target_letters"], rr["note"],
                index_even_if_overlap=True, allow_nested_html=True
            )

        ayah_html = build_ayah_html(uthmani, spans_with_ids)
        # Hard build-time integrity check: rendered HTML text MUST equal Uthmanic text character-for-character
        rendered_plain = html.unescape(re.sub(r"<[^>]+>", "", ayah_html))
        if rendered_plain != uthmani:
            raise RuntimeError(
                f"HTML text parity mismatch in Surah {a['surah_id']} Ayah {a['ayah_number']}:\n  EXP: {uthmani}\n  GOT: {rendered_plain}"
            )
        ayah_rows.append((a["id"], a["surah_id"], a["ayah_number"], a["page"], a["juz"], int(a.get("hizb_quarter", 1)), uthmani, plain, ayah_html))

    cur.executemany(
        "INSERT INTO ayahs (id, surah_id, ayah_number, page, juz, hizb_quarter, text_uthmani, text_plain, text_html) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
        ayah_rows,
    )
    cur.executemany(
        "INSERT INTO tajweed_matches (id, ayah_id, surah_id, ayah_number, page, rule_code, sub_type, sub_label, matched_text, target_letters, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        match_rows,
    )

    irab_rows = []
    if irab_map:
        for (sid, anum), txt in sorted(irab_map.items()):
            cleaned = clean_irab_text(txt)
            if cleaned:
                irab_rows.append((sid, anum, cleaned, normalize_arabic_plain(cleaned)))
        cur.executemany(
            "INSERT OR REPLACE INTO ayah_irab (surah_id, ayah_number, irab_text, irab_plain) VALUES (?, ?, ?, ?)",
            irab_rows,
        )

    cur.executescript("""
        CREATE INDEX idx_ayahs_page ON ayahs(page, id);
        CREATE INDEX idx_ayahs_surah ON ayahs(surah_id, ayah_number);
        CREATE INDEX idx_matches_page ON tajweed_matches(page, rule_code);
        CREATE INDEX idx_matches_surah ON tajweed_matches(surah_id, rule_code);
        CREATE INDEX idx_matches_ayah ON tajweed_matches(surah_id, ayah_number);
        CREATE INDEX idx_matches_rule ON tajweed_matches(rule_code);
        CREATE INDEX idx_matches_subtype ON tajweed_matches(sub_type);
        CREATE INDEX idx_irab_surah ON ayah_irab(surah_id, ayah_number);
    """)

    meta_rows = [
        ("source", source_label),
        ("narration", "رواية حفص عن عاصم من طريق الشاطبية"),
        ("surah_count", str(len(surahs))),
        ("ayah_count", str(len(ayahs))),
        ("match_count", str(len(match_rows))),
        ("irab_source", irab_source_label or IRAB_SOURCE_LABEL),
        ("irab_count", str(len(irab_rows))),
        ("db_version", "13"),
    ]
    cur.executemany("INSERT INTO meta (key, value) VALUES (?, ?)", meta_rows)

    conn.commit()
    cur.execute("VACUUM;")
    conn.close()
    size_mb = os.path.getsize(out_path) / (1024 * 1024)
    print(f"[OK] Built SQLite database v13: {out_path} ({size_mb:.2f} MB) | Surahs={len(surahs)} Ayahs={len(ayahs)} Matches={len(match_rows)} Irab={len(irab_rows)}", flush=True)


def run_self_test():
    # 1. AlQuran Cloud + Basmalah strip
    sample_alq = "بِسْمِ [h:1[ٱ]للَّهِ [h:2[ٱ][l[ل]رَّحْمَ[n[ـٰ]نِ [h:3[ٱ][l[ل]رَّحِيمِ"
    u1, sp1 = parse_alquran_tajweed(sample_alq)
    assert "ٱللَّهِ" in u1 and "[" not in u1 and len(sp1) == 6

    sample_baqarah_1 = "بِسْمِ [h:1[ٱ]للَّهِ [h:2[ٱ][l[ل]رَّحْمَ[n[ـٰ]نِ [h:3[ٱ][l[ل]رَّحِيمِ [m[الٓمٓ]"
    ub, spb = parse_alquran_tajweed(sample_baqarah_1)
    ub2, spb2 = strip_leading_basmalah(ub, spb)
    assert ub2 == "الٓمٓ" and spb2 == [(0, len(ub2), "madd_lazim")]

    # 2. Noon Sakinah (1-word / 2-words) vs Tanween sub-type tests (including Iqlab Tanween!)
    nt_raw = "مِ[f[ن] قَبْلُ وَمَ[f[ن]صُورًا وَشَيْ[f[ءٍ] قَدِيرٌ وَمِ[i[نۢ] بَعْدِ وَلَيُ[i[نۢ]بَذَنَّ وَعَلِي[i[مُۢ] بِذَاتِ وَأَمِي[i[نُۢ] بِـ"
    nt_u, nt_sp = parse_alquran_tajweed(nt_raw)
    got_subtypes = [classify_api_noon_tanween_span(nt_u, s, e, c)[0] for s, e, c in nt_sp]
    expected_subtypes = ["noon_two_words", "noon_word", "tanween", "noon_two_words", "noon_word", "tanween", "tanween"]
    assert got_subtypes == expected_subtypes, f"Noon/Tanween mismatch: {got_subtypes} != {expected_subtypes}"

    # 3. Izhar detector sub-types
    sample_izhar = "فَسَيُنۡغِضُونَ مَنۡ ءَامَنَ سَمِيعٌ عَلِيمٌ وَلَهُمۡ فِيهَا وَلَهُمۡ عَذَابٌ صِنۡوَانٌ"
    iz_res = detect_izhar_rules(sample_izhar)
    iz_sub = {(x["rule_code"], x["sub_type"]) for x in iz_res}
    assert ("izhar_halqi", "noon_word") in iz_sub
    assert ("izhar_halqi", "noon_two_words") in iz_sub
    assert ("izhar_halqi", "tanween") in iz_sub
    assert ("izhar_shafawi", "shafawi_strong") in iz_sub
    assert ("izhar_shafawi", "shafawi_normal") in iz_sub
    assert ("izhar_mutlaq", "noon_word") in iz_sub

    # 4. Lafz al-Jalalah sub-type tests
    jl_cases = [
        ("أَحَدٌ ٱللَّهُ", "lafz_jalalah_tarqeeq", "jalalah_tanween"),
        ("قَوْمًا ٱللَّهُ", "lafz_jalalah_tarqeeq", "jalalah_tanween"),
        ("فِي ٱللَّهِ", "lafz_jalalah_tarqeeq", "jalalah_kasra"),
        ("قَالُواْ ٱللَّهُمَّ", "lafz_jalalah_tafkheem", "jalalah_damma"),
        ("عَلَى ٱللَّهِ", "lafz_jalalah_tafkheem", "jalalah_fatha"),
        ("وَلِلَّهِ", "lafz_jalalah_tarqeeq", "jalalah_lillah"),
        ("ٱللَّهُ لَا إِلَٰهَ", "lafz_jalalah_tafkheem", "jalalah_start"),
        ("ءَآللَّهُ أَذِنَ لَكُمْ", "lafz_jalalah_tafkheem", "jalalah_fatha"),
        ("وَتَٱللَّهِ لَأَكِيدَنَّ", "lafz_jalalah_tafkheem", "jalalah_fatha"),
        ("وَبِٱللَّهِ", "lafz_jalalah_tarqeeq", "jalalah_kasra"),
        ("فَبِٱللَّهِ", "lafz_jalalah_tarqeeq", "jalalah_kasra"),
        ("وَٱللَّهُ‌ۖ", "lafz_jalalah_tafkheem", "jalalah_fatha"),
        ("بِكُلِّ شَىْءٍ‌ۖ ٱللَّهُ", "lafz_jalalah_tarqeeq", "jalalah_tanween"),
    ]
    for txt, exp_c, exp_st in jl_cases:
        res = detect_lafz_jalalah_rules(txt)
        assert len(res) == 1 and res[0]["rule_code"] == exp_c and res[0]["sub_type"] == exp_st, f"Jalalah failed {txt}: {res}"

    # 5. Raa rules sub-type tests
    raa_cases = [
        ("رَبَّنَا", 2, 127, "raa_tafkheem", "raa_taf_1"),
        ("مَرْيَمَ", 3, 45, "raa_tafkheem", "raa_taf_2"),
        ("وَٱلْفَجْرِ", 89, 1, "raa_tafkheem", "raa_taf_3"),
        ("قِرْطَاسٍ", 6, 7, "raa_tafkheem", "raa_taf_4"),
        ("قِرْطَـٰسٍ", 6, 7, "raa_tafkheem", "raa_taf_4"),
        ("لَبِٱلْمِرْصَـٰدِ", 89, 14, "raa_tafkheem", "raa_taf_4"),
        ("ٱرْجِعِي", 89, 28, "raa_tafkheem", "raa_taf_5"),
        ("إِنِ ٱرْتَبْتُمْ", 65, 4, "raa_tafkheem", "raa_taf_5"),
        ("وَٱرْحَمْنَا", 2, 286, "raa_tafkheem", "raa_taf_2"),
        ("فَٱرْغَب", 94, 8, "raa_tafkheem", "raa_taf_2"),
        ("رِيحٌ", 10, 22, "raa_tarqeeq", "raa_tar_1"),
        ("فِرْعَوْنَ", 2, 49, "raa_tarqeeq", "raa_tar_2"),
        ("فَٱصْبِرْ", 74, 7, "raa_tarqeeq", "raa_tar_2"),
        ("فَلَا تَنْهَرْ", 93, 10, "raa_tafkheem", "raa_taf_2"),
        ("قَدِيرٌ", 2, 20, "raa_tarqeeq", "raa_tar_3"),
        ("وَلَهُمْ عَذَابٌ كَبِيرٌ‌ۗ وَمَا", 2, 7, "raa_tarqeeq", "raa_tar_3"),
        ("خَيْرٍ", 2, 105, "raa_tarqeeq", "raa_tar_4"),
        ("ذَٰلِكَ خَىْرٌ", 2, 2, "raa_tarqeeq", "raa_tar_4"),
        ("عَذَابَ ٱلنَّـٰرِ", 2, 201, "raa_tafkheem", "raa_taf_3"),
        ("تَجْرِى مِن تَحْتِهَا ٱلْأَنْهَـٰرُ", 2, 25, "raa_tafkheem", "raa_taf_3"),
        ("مُّسْتَمِرٌّ", 54, 2, "raa_tarqeeq", "raa_tar_2_waqf"),
        ("وَسُعُرٍ", 54, 24, "raa_tafkheem", "raa_taf_2_waqf"),
        ("بِٱلْغَوْرِ", 67, 30, "raa_tafkheem", "raa_taf_3"),
        ("مَجْر۪ىٰهَا", 11, 41, "raa_tarqeeq", "raa_tar_imalah"),
        ("فِرْقٍ", 26, 63, "raa_wajhan", "raa_wajhan_wasl"),
        ("مِصْرَ", 12, 99, "raa_wajhan", "raa_wajhan_waqf"),
        ("ٱلْقِطْرِ‌ۖ وَمِنَ", 34, 12, "raa_wajhan", "raa_wajhan_waqf"),
        ("وَٱلَّيْلِ إِذَا يَسْرِ", 89, 4, "raa_wajhan", "raa_wajhan_waqf"),
        ("فَكَيْفَ كَانَ عَذَابِى وَنُذُرِ", 54, 16, "raa_wajhan", "raa_wajhan_waqf"),
        ("فَأَسْرِ بِأَهْلِكَ", 11, 81, "raa_wajhan", "raa_wajhan_waqf"),
        ("بِٱلنُّذُرِ", 54, 23, "raa_tafkheem", "raa_taf_2_waqf"),
        ("مِصْرًا", 2, 61, "raa_tafkheem", "raa_taf_1"),
    ]
    for txt, sid, anum, exp_c, exp_st in raa_cases:
        res = detect_raa_rules(txt, sid, anum)
        assert len(res) >= 1 and res[-1]["rule_code"] == exp_c and res[-1]["sub_type"] == exp_st, f"Raa failed {txt}: {res}"

    # 6. Comprehensive Madd classification & edge-case tests (10 Madd rules!)
    def check_madd_sample(raw_txt, surah_id, ayah_num, expected_pairs, forbidden_codes=None):
        u_txt, raw_sp = parse_alquran_tajweed(raw_txt)
        lets = get_base_letters(u_txt)
        occ = []
        got = []
        for s_, e_, rc in raw_sp:
            if rc in MADD_API_RAW_CODES:
                for rs, re_, rcode, st, sl, ctx, targ, nt in classify_api_madd_spans(u_txt, s_, e_, rc, surah_id, ayah_num, lets):
                    occ.append((rs, re_))
                    got.append((rcode, st, ctx))
            else:
                occ.append((s_, e_))
        for md in detect_additional_madd_rules(u_txt, surah_id, ayah_num, lets, occ):
            occ.append((md["start"], md["end"]))
            got.append((md["rule_code"], md["sub_type"], md["matched_text"]))
        got_pairs = {(c, st) for c, st, _ in got}
        for exp_c, exp_st in expected_pairs:
            assert (exp_c, exp_st) in got_pairs, f"Madd test failed for {raw_txt}: missing {(exp_c, exp_st)}, got={got}"
        if forbidden_codes:
            got_codes = {c for c, _, _ in got}
            for fc in forbidden_codes:
                assert fc not in got_codes, f"Madd test failed for {raw_txt}: forbidden {fc} found in {got}"
        return got

    # 6a. Munfasil Haqiqi (including trailing silent-zero alif قَالُوٓاْ إِنَّا) vs Muttasil (mid & end)
    g_mf = check_madd_sample("بِمَ[o[آ] أُنزِلَ وَقَالُ[o[وٓ][s[اْ] إِنَّ[o[آ] أَعْطَيْنَـٰكَ", 2, 4, [("madd_munfasil", "madd_munfasil_haqiqi")], forbidden_codes={"madd_muttasil"})
    assert any("أُنزِلَ" in ctx for c, _, ctx in g_mf if c == "madd_munfasil"), f"Munfasil context missing next word: {g_mf}"
    check_madd_sample("أُوْلَ[o[ـٰٓ]ئِكَ وَٱلسَّمَ[o[آ]ءِ", 2, 5, [("madd_muttasil", "madd_muttasil_mid"), ("madd_muttasil", "madd_muttasil_end")])

    # 6b. Munfasil Hukmi (يَٰٓأَيُّهَا، هَٰٓأَنتُمْ، هَٰٓؤُلَآءِ has BOTH Munfasil Hukmi + Muttasil End!) vs هَآؤُمُ (Muttasil!)
    check_madd_sample("يَ[o[ـٰٓ]أَيُّهَا ٱلنَّاسُ وَهَ[o[ـٰٓ]أَنتُمْ وَهَ[o[ـٰٓ]ؤُلَ[o[آ]ءِ", 3, 66,
                      [("madd_munfasil", "madd_munfasil_hukmi"), ("madd_muttasil", "madd_muttasil_end")])
    check_madd_sample("هَ[o[آ]ؤُمُ ٱقْرَءُواْ", 69, 19, [("madd_muttasil", "madd_muttasil_mid")], forbidden_codes={"madd_munfasil"})

    # 6c. Silah Kubra & Silah Sughra (including Hafs exception 25:69 فِيهِۦ مُهَانًا)
    g_sk = check_madd_sample("مَالَهُ[o[ۥٓ] أَخْلَدَهُ", 104, 3, [("madd_silah_kubra", "silah_kubra")], forbidden_codes={"madd_muttasil"})
    assert any("أَخْلَدَهُ" in ctx for c, _, ctx in g_sk if c == "madd_silah_kubra")
    check_madd_sample("وَيَخْلُدْ فِيهِ[n[ۦ] مُهَانًا", 25, 69, [("madd_silah_sughra", "silah_sughra_exception"), ("madd_iwad", "iwad_waqf")])
    check_madd_sample("يَـُٔودُهُ[n[ۥ] حِفْظُهُمَا", 2, 255, [("madd_silah_sughra", "silah_sughra")])

    # 6d. Lazim: Kalimi Muthaqqal, Kalimi Mukhaffaf (10:51), Farq (6:143), Harfi Muthaqqal/Mukhaffaf, Ayn (19:1), Hayyun Tahura
    check_madd_sample("وَلَا ٱلضَّ[m[آ]لِّينَ", 1, 7, [("madd_lazim", "madd_lazim_kalimi_muthaqqal")])
    check_madd_sample("ءَ[m[آ]لْـَٔـٰنَ وَقَدْ كُنتُم", 10, 51, [("madd_lazim", "madd_lazim_kalimi_mukhaffaf")])
    check_madd_sample("ءَ[m[آ]لذَّكَرَيْنِ", 6, 143, [("madd_lazim", "madd_lazim_farq")])
    check_madd_sample("[m[الٓمٓ]", 2, 1, [("madd_lazim", "madd_lazim_harfi_muthaqqal"), ("madd_lazim", "madd_lazim_harfi_mukhaffaf")])
    check_madd_sample("[m[كٓ]هي[m[عٓ][m[صٓ]", 19, 1, [("madd_lazim", "madd_lazim_harfi_mukhaffaf"), ("madd_lazim", "madd_lazim_ayn"), ("madd_tabii", "tabii_harfi")])

    # 6e. Arid vs Leen
    check_madd_sample("رَبِّ ٱلْعَـٰلَمِ[p[ي]نَ", 1, 2, [("madd_arid", "arid_sukun")], forbidden_codes={"madd_leen"})
    check_madd_sample("وَءَامَنَهُم مِّنْ خَ[p[و]ْفٍ", 106, 4, [("madd_leen", "leen_arid"), ("madd_badal", "badal")], forbidden_codes={"madd_arid"})

    # 6f. Badal, Tamkeen, Iwad (and Taa Marbutah exclusion!), Alifat as-Saba, Iltaqa' as-Sakinayn guard
    check_madd_sample("ءَامَنُواْ وَعَمِلُواْ وَحُيِّيتُمْ وَٱلنَّبِيِّـۧنَ عَلِيمًا", 2, 25,
                      [("madd_badal", "badal"), ("madd_tabii", "tabii_tamkeen"), ("madd_iwad", "iwad_waqf")])
    check_madd_sample("فِي رَحْمَةً", 2, 26, [], forbidden_codes={"madd_iwad"})
    check_madd_sample("فِى ٱلْأَرْضِ قَالُواْ ٱللَّهُمَّ", 2, 27, [("madd_tabii", "tabii_kalimi")])  # قَالُواْ has tabii on ا, NOT on و before ٱللَّهُمَّ; فِى before ٱلْأَرْضِ skipped!
    g_sakin = check_madd_sample("فِى ٱلْأَرْضِ", 2, 27, [], forbidden_codes={"madd_tabii"})
    check_madd_sample("إِنَّمَا أَنَا۠ نَذِيرٌ", 67, 26, [("madd_tabii", "tabii_alifat_saba")])

    # 7. Nested & malformed markup regression tests (Surah 3 Ayah 153 [u:2334[[g[مّ]ٍ ل] + Quran.com nested HTML)
    raw_3_153 = "يَدْعُوكُمْ فِ[o[ىٓ] أُخْرَٮٰكُمْ فَأَثَ[n[ـٰ]بَكُمْ غَ[i:2333[[g[مَّ]ۢا بِ]غَ[u:2334[[g[مّ]ٍ ل]ِّكَيْلَا تَحْزَنُو[s[اْ] عَلَىٰ مَا فَاتَكُمْ وَلَا مَ[o[آ] أَصَ[n[ـٰ]بَكُمْ‌ۗ"
    u_153, sp_153 = parse_alquran_tajweed(raw_3_153)
    assert not LEAKED_MARKUP_RE.findall(u_153), f"Leaked markup in 3:153: {u_153}"
    assert "غَمَّۢا بِغَمٍّ لِّكَيْلَا" in u_153
    sp_153_codes = [c for _, _, c in sp_153]
    assert "idgham_no_ghunnah" in sp_153_codes and "iqlab" in sp_153_codes and sp_153_codes.count("ghunnah") == 2

    # Malformed / unclosed / stray brackets & unknown tag codes
    u_mal, sp_mal = parse_alquran_tajweed("مِ[u:99[ن رَّ]بِّهِمْ] [z:12[قَ]الَ [h:1[]ٱللَّهُ [f:5[ن كُ")
    assert not LEAKED_MARKUP_RE.findall(u_mal), f"Leaked markup in malformed test: {u_mal}"

    # Quran.com nested HTML tags
    q_u, q_sp = parse_qurancom_tajweed('بِغَ<tajweed class=idgham_wo_ghunnah><tajweed class=ghunnah>مّ</tajweed>ٍ ل</tajweed>ِّكَيْلَا <span class=end>١٥٣</span>')
    assert q_u == "بِغَمٍّ لِّكَيْلَا" and len(q_sp) == 2

    # 8. Comprehensive Qalqalah Sughra / Kubra / Akbar & Exclusions Tests
    def check_qalqalah_sample(raw_txt, surah_id, ayah_num, expected_pairs, forbidden_codes=None):
        u_txt, raw_sp = parse_alquran_tajweed(raw_txt)
        lets = get_base_letters(u_txt)
        q_idxs = set()
        got = []
        for s_, e_, rc in raw_sp:
            if rc == "qalqalah":
                q_res = classify_api_qalqalah_span(u_txt, s_, e_, surah_id, ayah_num, lets)
                if q_res is not None:
                    q_idxs.add(q_res[0])
                    got.append((q_res[1], q_res[2], q_res[4]))
        for qq in detect_additional_qalqalah_rules(u_txt, surah_id, ayah_num, lets, q_idxs):
            got.append((qq["rule_code"], qq["sub_type"], qq["matched_text"]))
        got_pairs = {(c, st) for c, st, _ in got}
        for exp_c, exp_st in expected_pairs:
            assert (exp_c, exp_st) in got_pairs, f"Qalqalah failed for {raw_txt}: missing {(exp_c, exp_st)}, got={got}"
        if forbidden_codes:
            got_codes = {c for c, _, _ in got}
            for fc in forbidden_codes:
                assert fc not in got_codes, f"Qalqalah failed for {raw_txt}: forbidden {fc} found in {got}"
        return got

    # 8a. Sughra mid-word & end-of-word-wasl + Kubra mukhaffaf ayah-end
    check_qalqalah_sample("يَ[q[قْ]طَعُونَ", 2, 27, [("qalqalah_sughra", "qalqalah_sughra_mid")], forbidden_codes={"qalqalah_kubra"})
    check_qalqalah_sample("لَمْ يَلِ[q[دْ] وَلَمْ يُولَ[q[دْ]", 112, 3, [
        ("qalqalah_sughra", "qalqalah_sughra_end_wasl"),
        ("qalqalah_kubra", "qalqalah_kubra_mukhaffaf"),
    ])
    # 8b. Voweled ayah-end Kubra (ٱلْفَلَقِ، أَحَدٌ، وَقَبَ)
    check_qalqalah_sample("قُلْ أَعُوذُ بِرَبِّ ٱلْفَلَقِ", 113, 1, [("qalqalah_kubra", "qalqalah_kubra_mukhaffaf")])
    check_qalqalah_sample("قُلْ هُوَ ٱللَّهُ أَحَدٌ", 112, 1, [("qalqalah_kubra", "qalqalah_kubra_mukhaffaf")])
    # 8c. Mushaddad Kubra (Akbar) at ayah-end (وَتَبَّ، بِٱلْحَقِّ)
    check_qalqalah_sample("تَبَّتْ يَدَآ أَبِى لَهَبٍ وَتَبَّ", 111, 1, [("qalqalah_kubra", "qalqalah_kubra_akbar")])
    check_qalqalah_sample("وَتَوَاصَوْاْ بِٱلْحَقِّ", 103, 3, [("qalqalah_kubra", "qalqalah_kubra_akbar")])
    # 8d. Valid Waqf stop mark (ۗ) vs Forbidden stop mark (ۙ لا تقف)
    check_qalqalah_sample("عَذَابٌ شَدِيدٌ‌ۗ وَهُوَ", 2, 7, [("qalqalah_kubra", "qalqalah_kubra_waqf")])
    check_qalqalah_sample("عَذَابٌ شَدِيدٌۙ وَهُوَ", 2, 8, [], forbidden_codes={"qalqalah_kubra", "qalqalah_sughra"})
    # 8e. Strict Exclusions: Tanween Fath (Madd Iwad), Idgham, Iltaqa' as-Sakinayn, Muqatta'at (قٓ)
    check_qalqalah_sample("وَلَا يُشْرِكْ بِعِبَادَةِ رَبِّهِۦٓ أَحَدًا", 18, 110, [], forbidden_codes={"qalqalah_kubra", "qalqalah_sughra"})
    check_qalqalah_sample("أَحَطتُ وَقَد دَّخَلُواْ قَد تَّبَيَّنَ أَلَمْ نَخْلُقكُّمْ وَلَقَدِ ٱسْتُهْزِئَ", 2, 10, [], forbidden_codes={"qalqalah_kubra", "qalqalah_sughra"})
    check_qalqalah_sample("[m[قٓ] وَٱلْقُرْءَانِ ٱلْمَجِيدِ", 50, 1, [("qalqalah_kubra", "qalqalah_kubra_mukhaffaf")], forbidden_codes={"qalqalah_sughra"})

    # 9. End-to-end SQLite v9 write check (32 rules + Qalqalah Sughra/Kubra/Akbar + Nested Tags + Zero-Leakage Gate)
    ov_u, ov_sp = parse_alquran_tajweed("مِ[u[ن رَّ]بِّهِمْ وَبِمَ[o[آ] أُنزِلَ")
    ql_u, ql_sp = parse_alquran_tajweed("لَمْ يَلِ[q[دْ] وَلَمْ يُولَ[q[دْ]")
    ak_u, ak_sp = parse_alquran_tajweed("تَبَّتْ يَدَآ أَبِى لَهَبٍ وَتَبَّ")
    tmp_db = "/tmp/test_quran_tajweed_v13.db"
    sample_surahs = [{"id": 1, "name_ar": "سورة الفاتحة", "name_clean": "الفاتحة", "revelation_type": "مكية", "ayah_count": 6, "start_page": 1}]
    sample_ayahs = [
        {"id": 1, "surah_id": 1, "ayah_number": 1, "page": 1, "juz": 1, "hizb_quarter": 1, "text_uthmani": u1, "spans": sp1},
        {"id": 2, "surah_id": 1, "ayah_number": 2, "page": 1, "juz": 1, "hizb_quarter": 2, "text_uthmani": nt_u, "spans": nt_sp},
        {"id": 3, "surah_id": 1, "ayah_number": 3, "page": 1, "juz": 1, "hizb_quarter": 5, "text_uthmani": ov_u, "spans": ov_sp},
        {"id": 4, "surah_id": 3, "ayah_number": 153, "page": 69, "juz": 4, "hizb_quarter": 28, "text_uthmani": u_153, "spans": sp_153},
        {"id": 5, "surah_id": 112, "ayah_number": 3, "page": 604, "juz": 30, "hizb_quarter": 240, "text_uthmani": ql_u, "spans": ql_sp},
        {"id": 6, "surah_id": 111, "ayah_number": 1, "page": 603, "juz": 30, "hizb_quarter": 240, "text_uthmani": ak_u, "spans": ak_sp},
    ]
    sample_irab_payload = {
        "ayahs": [
            {"surah": 1, "ayah": 1, "text": "<p>(بِسْمِ) جار ومجرور متعلقان بمحذوف تقديره أبتدئ. (اللَّهِ) لفظ الجلالة مضاف إليه مجرور.</p>"},
            {"surah": 1, "ayah": 2, "text": "(الْحَمْدُ) مبتدأ مرفوع وعلامة رفعه الضمة. (لِلَّهِ) جار ومجرور متعلقان بمحذوف خبر."},
        ]
    }
    sample_irab = parse_irab_surah_payload(1, sample_irab_payload)
    assert len(sample_irab) == 2 and "<p>" not in sample_irab[(1, 1)]
    write_sqlite_database(sample_surahs, sample_ayahs, "SelfTest", out_path=tmp_db, irab_map=sample_irab, irab_source_label="الإعراب الميسّر (اختبار)")
    conn = sqlite3.connect(tmp_db)
    cur = conn.cursor()
    assert cur.execute("SELECT value FROM meta WHERE key='db_version'").fetchone()[0] == "13"
    assert cur.execute("SELECT COUNT(*) FROM ayah_irab").fetchone()[0] == 2
    assert cur.execute("SELECT COUNT(*) FROM ayah_irab WHERE irab_plain LIKE ?", ("%" + normalize_arabic_plain("مبتدأ") + "%",)).fetchone()[0] == 1
    assert cur.execute("SELECT COUNT(*) FROM rules").fetchone()[0] == 34
    assert cur.execute("SELECT hizb_quarter FROM ayahs WHERE id=3").fetchone()[0] == 5
    ov_codes = {r[0] for r in cur.execute("SELECT rule_code FROM tajweed_matches WHERE ayah_id=3").fetchall()}
    assert {"idgham_no_ghunnah", "raa_tafkheem", "madd_munfasil"}.issubset(ov_codes), f"Missing codes: {ov_codes}"
    a4_codes = {r[0] for r in cur.execute("SELECT rule_code FROM tajweed_matches WHERE ayah_id=4").fetchall()}
    assert {"idgham_no_ghunnah", "ghunnah", "iqlab", "madd_munfasil"}.issubset(a4_codes), f"Missing 3:153 codes: {a4_codes}"
    a4_html = cur.execute("SELECT text_html FROM ayahs WHERE id=4").fetchone()[0]
    assert "[" not in a4_html and "]" not in a4_html
    assert "r_idgham_no_ghunnah" in a4_html and "r_ghunnah" in a4_html and "r_iqlab" in a4_html
    a5_pairs = {(r[0], r[1]) for r in cur.execute("SELECT rule_code, sub_type FROM tajweed_matches WHERE ayah_id=5").fetchall()}
    assert ("qalqalah_sughra", "qalqalah_sughra_end_wasl") in a5_pairs and ("qalqalah_kubra", "qalqalah_kubra_mukhaffaf") in a5_pairs, f"Ayah 5 Qalqalah mismatch: {a5_pairs}"
    a6_pairs = {(r[0], r[1]) for r in cur.execute("SELECT rule_code, sub_type FROM tajweed_matches WHERE ayah_id=6").fetchall()}
    assert ("qalqalah_kubra", "qalqalah_kubra_akbar") in a6_pairs, f"Ayah 6 Akbar mismatch: {a6_pairs}"
    st_rows = {r[0] for r in cur.execute("SELECT DISTINCT sub_type FROM tajweed_matches WHERE sub_type != ''").fetchall()}
    assert {"noon_word", "noon_two_words", "tanween", "madd_munfasil_haqiqi", "qalqalah_sughra_end_wasl", "qalqalah_kubra_akbar"}.issubset(st_rows), f"Missing subtypes: {st_rows}"
    conn.close()
    os.remove(tmp_db)
    # 10. Alif Maddiyah (Tafkheem / Tarqeeq) comprehensive tests
    alif_cases = [
        ("خَـٰلِدِينَ", 2, 25, [("alif_tafkheem", "alif_taf_istila")]),
        ("وَٱلْقَآئِمِينَ", 2, 125, [("alif_tafkheem", "alif_taf_istila")]),
        ("وَأَبْصَـٰرَهُمْ", 6, 110, [("alif_tafkheem", "alif_taf_istila")]),
        ("وَصِرَٰطَ", 1, 7, [("alif_tafkheem", "alif_taf_raa")]),
        ("وَٱلْقُرَىٰ", 6, 92, [("alif_tafkheem", "alif_taf_raa")]),
        ("وَطَغَىٰ", 79, 37, [("alif_tafkheem", "alif_taf_istila")]),
        ("قَدِيرًا", 4, 133, [("alif_tafkheem", "alif_taf_iwad")]),
        ("حَفِيظًا‌ۖ وَمَآ", 6, 107, [("alif_tafkheem", "alif_taf_iwad"), ("alif_tarqeeq", "alif_tar_istifal")]),
        ("عَـٰلِمًا", 2, 2, [("alif_tarqeeq", "alif_tar_istifal"), ("alif_tarqeeq", "alif_tar_iwad")]),
        ("وَٱلصَّلَوٰةَ", 2, 43, [("alif_tarqeeq", "alif_tar_istifal")]),
        ("مَجْر۪ىٰهَا", 11, 41, [("alif_tarqeeq", "alif_tar_istifal"), ("alif_tarqeeq", "alif_tar_istifal")]),
        ("سَمِيعَۢا بَصِيرًا", 4, 134, [("alif_tafkheem", "alif_taf_iwad")]),
        ("وَصَّيْنَا ٱلَّذِينَ", 4, 131, []),
    ]
    for txt, sid, anum, exp_list in alif_cases:
        res_al = detect_alif_rules(txt, sid, anum)
        got_list = [(x["rule_code"], x["sub_type"]) for x in res_al]
        assert got_list == exp_list, f"Alif failed for {txt}: got={got_list}, exp={exp_list}"

    print("[SELF-TEST PASSED] SQLite v13 (34 rules + Al-Irab Al-Muyassar) + Alif + Raa + Jalalah + Qalqalah + 10-Rule Madd Engine verified!")


def main():
    if "--self-test" in sys.argv:
        run_self_test()
        return

    try:
        surahs, ayahs, source_label = fetch_from_alquran_cloud()
    except Exception as e1:
        print(f"[WARN] Primary source failed ({e1}). Switching to fallback...", flush=True)
        surahs, ayahs, source_label = fetch_from_quran_com()

    pages = {a["page"] for a in ayahs}
    if len(surahs) != 114:
        raise RuntimeError(f"Integrity check failed: expected 114 surahs, got {len(surahs)}")
    if len(ayahs) != 6236:
        raise RuntimeError(f"Integrity check failed: expected 6236 ayahs, got {len(ayahs)}")
    if len(pages) != 604 or min(pages) != 1 or max(pages) != 604:
        raise RuntimeError(f"Integrity check failed: expected 604 pages (1..604), got {len(pages)}")

    irab_map, irab_src = fetch_irab_al_muyassar()
    write_sqlite_database(surahs, ayahs, source_label, OUT_DB, irab_map=irab_map, irab_source_label=irab_src)
    download_uthmanic_font()
    download_ui_arabic_font()


if __name__ == "__main__":
    main()
