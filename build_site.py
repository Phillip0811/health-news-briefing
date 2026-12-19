# -*- coding: utf-8 -*-
"""
第 2 步：關鍵字評分、同事件擇優、跨日後續追蹤與網頁輸出（build_site.py）
功能說明：
1. 讀取 data/raw_news.json、keywords.yml 與 departments.yml。
2. 以「話題性、觀眾興趣度、觀眾有感」為核心評 1–5 星，
   且沒有與普羅大眾日常生活直接關聯的純學術研究，最高封頂 3 顆星。
3. 跨媒體同事件合併：選擇「更吸引人但非農場誇大」的標題優先呈現。
4. 跨日後續發展偵測：比對近 7 天歷史（data/history.json），若有後續進展則加權並標記。
5. 自動計算今日台灣二十四節氣，並抓取台北天氣預報（失敗不中斷）。
6. 支援「每 3 日已選題庫學習」之個人化下週評分參考加權。
7. 輸出含打鉤選題與 12 大科別分類管理功能的網頁 docs/index.html 與 docs/today.json。
"""

import json
import math
import re
import ssl
import sys
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Set, Tuple

import yaml
from jinja2 import Environment, FileSystemLoader, select_autoescape

from learn_preferences import get_preference_insights

# 設定終端機輸出為 UTF-8，避免 Windows 顯示中文亂碼
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

# 台灣時區 (UTC+8)
TW_TZ = timezone(timedelta(hours=8))

# 每日清單新聞總數上限（超過則僅保留評分與發布時間排在最前方的 300 則）
MAX_DAILY_ARTICLES = 300

# 中文星期對照表（Monday=0 ~ Sunday=6）
WEEKDAYS_ZH = ["星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日"]

# 依太陽黃經每 15 度排列的二十四節氣（從春分 0° 起算）
SOLAR_TERMS_24 = [
    "春分", "清明", "穀雨", "立夏", "小滿", "芒種",
    "夏至", "小暑", "大暑", "立秋", "處暑", "白露",
    "秋分", "寒露", "霜降", "立冬", "小雪", "大雪",
    "冬至", "小寒", "大寒", "立春", "雨水", "驚蟄",
]

# WMO 天氣代碼對照繁體中文口語描述
WMO_WEATHER_MAP = {
    0: "晴朗",
    1: "大致晴朗",
    2: "多雲時晴",
    3: "陰天",
    45: "有霧或多雲",
    48: "有霧",
    51: "有零星毛毛雨",
    53: "有毛毛雨",
    55: "有細雨",
    61: "有短暫小雨",
    63: "有陣雨",
    65: "有明顯降雨",
    80: "有短暫陣雨",
    81: "有陣雨",
    82: "有局部大雨",
    95: "有雷陣雨",
    96: "有強雷雨",
    99: "有劇烈雷雨",
}

# 標題詞彙比對時的常見中文停用字
TITLE_STOP_CHARS = set("的了是在有和與及或也都就很要會可把被讓從對為這那嗎呢吧啊！")


def append_log(log_path: Path, message: str) -> None:
    """將訊息附加寫入 log.txt（附帶台灣時間）。"""
    timestamp = datetime.now(TW_TZ).strftime("%Y-%m-%d %H:%M:%S")
    with log_path.open("a", encoding="utf-8") as f:
        f.write(f"[{timestamp}] {message}\n")


def _solar_longitude_deg(dt_utc: datetime) -> float:
    """計算指定 UTC 時間的太陽視黃經（度數 0~360）。"""
    y, m = dt_utc.year, dt_utc.month
    d = dt_utc.day + (dt_utc.hour + dt_utc.minute / 60.0 + dt_utc.second / 3600.0) / 24.0
    if m <= 2:
        y -= 1
        m += 12
    a_val = y // 100
    b_val = 2 - a_val + a_val // 4
    jd = int(365.25 * (y + 4716)) + int(30.6001 * (m + 1)) + d + b_val - 1524.5
    n = jd - 2451545.0
    mean_lon = (280.460 + 0.9856474 * n) % 360.0
    mean_anom = math.radians((357.528 + 0.9856003 * n) % 360.0)
    return (mean_lon + 1.915 * math.sin(mean_anom) + 0.020 * math.sin(2 * mean_anom)) % 360.0


def _solar_term_on_tw_day(date_tw: datetime) -> Optional[str]:
    """判斷該台灣日期（00:00~24:00）是否正好跨過某個二十四節氣交節時刻。"""
    day_start = date_tw.replace(hour=0, minute=0, second=0, microsecond=0)
    start_utc = day_start.astimezone(timezone.utc)
    end_utc = (day_start + timedelta(days=1)).astimezone(timezone.utc)
    idx_start = int(_solar_longitude_deg(start_utc) // 15) % 24
    idx_end = int(_solar_longitude_deg(end_utc) // 15) % 24
    if idx_end != idx_start:
        return SOLAR_TERMS_24[idx_end]
    return None


def get_solar_term_info(dt_tw: datetime) -> Tuple[bool, str, str, str]:
    """
    計算節氣資訊：
    - 若今天正是二十四節氣之一，回傳今天節氣名稱；
    - 若今天不是節氣日，改回傳「下一個節氣的日期及名稱」。
    回傳：(是否為節氣當日, 畫面顯示文字, 語音口播文字, 評分用當令節氣名)
    """
    noon_utc = dt_tw.replace(hour=12, minute=0, second=0, microsecond=0).astimezone(timezone.utc)
    active_term = SOLAR_TERMS_24[int(_solar_longitude_deg(noon_utc) // 15) % 24]

    today_term = _solar_term_on_tw_day(dt_tw)
    if today_term:
        return True, today_term, f"今天是節氣{today_term}", today_term

    for offset in range(1, 22):
        cand = dt_tw + timedelta(days=offset)
        next_term = _solar_term_on_tw_day(cand)
        if next_term:
            display = f"下一個節氣：{cand.month}月{cand.day}日 {next_term}"
            spoken = f"下一個節氣是 {cand.month} 月 {cand.day} 日的{next_term}"
            return False, display, spoken, active_term

    return False, active_term, f"節氣是{active_term}", active_term


def fetch_taipei_weather(log_path: Path) -> str:
    """
    透過免費免金鑰 Open-Meteo API 抓取今日台北天氣預報。
    失敗時不中斷整體流程，記錄 WARN 至 log.txt 並回傳空字串。
    """
    url = (
        "https://api.open-meteo.com/v1/forecast"
        "?latitude=25.0330&longitude=121.5654"
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
        "&timezone=Asia%2FTaipei&forecast_days=1"
    )
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "HealthBriefingMVP/1.0"})
        ctx = ssl.create_default_context()
        with urllib.request.urlopen(req, timeout=8, context=ctx) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        daily = data.get("daily", {})
        wcode = int((daily.get("weather_code") or [2])[0])
        tmax = round(float((daily.get("temperature_2m_max") or [25])[0]))
        tmin = round(float((daily.get("temperature_2m_min") or [18])[0]))
        pop = int((daily.get("precipitation_probability_max") or [20])[0])
        desc = WMO_WEATHER_MAP.get(wcode, "多雲")
        return f"台北{desc}，氣溫 {tmin} 到 {tmax} 度，降雨機率百分之 {pop}"
    except Exception as exc:
        append_log(log_path, f"WARN | 抓取台北天氣預報失敗（略過）：{type(exc).__name__}: {exc}")
        return ""


def extract_title_tokens(title: str) -> Set[str]:
    """抽取標題中的中文雙字詞 (2-grams) 與英數詞彙，用來比對是否為同一事件。"""
    if not title:
        return set()
    cleaned = re.sub(r"https?://\S+", "", title.lower())
    tokens: Set[str] = set()

    # 抽取連續中文片段並切為雙字詞
    for seg in re.findall(r"[\u4e00-\u9fff]+", cleaned):
        filtered = "".join(ch for ch in seg if ch not in TITLE_STOP_CHARS)
        if len(filtered) >= 2:
            for i in range(len(filtered) - 1):
                tokens.add(filtered[i : i + 2])
        elif len(filtered) == 1:
            tokens.add(filtered)

    # 抽取長度 >= 2 的英數關鍵字
    for word in re.findall(r"[a-z0-9]{2,}", cleaned):
        tokens.add(word)

    return tokens


def headline_appeal_score(title_zh: str, clickbait_keywords: List[str]) -> float:
    """
    評估標題的「吸引度（非農場誇大）」分數，用來在多家媒體報同一事件時挑出最佳標題。
    """
    if not title_zh:
        return -10.0

    score = 0.0
    lower_t = title_zh.lower()

    # 1. 具體數字或數據（例如 3大、70%、63歲）通常較吸睛且有資訊量
    if re.search(r"\d+(?:\.\d+)?(?:%|％|歲|大|件|招|倍|成|名|人|天|年|度)?", title_zh):
        score += 1.5

    # 2. 新聞張力與民眾切身感詞彙（非誇大農場詞）
    good_hooks = ["醫揭", "醫師揭", "醫提醒", "警訊", "危機", "竟是", "注意", "關鍵", "真相", "困境", "病逝", "離世", "猝逝", "違規", "下架", "回收"]
    for hook in good_hooks:
        if hook in title_zh:
            score += 1.2

    # 3. 問號或適度斷句（冒號／單驚嘆號）有助口語吸引度
    if "？" in title_zh or "?" in title_zh:
        score += 0.8
    if "：" in title_zh or "！" in title_zh:
        score += 0.4

    # 4. 標題長度適中（14–34 字最適合主播口播與螢幕閱讀）
    t_len = len(title_zh)
    if 14 <= t_len <= 34:
        score += 1.2
    elif t_len < 10 or t_len > 48:
        score -= 1.0

    # 5. 重罰誇大農場標題與推銷詞
    for cb in clickbait_keywords:
        cb_str = str(cb).strip().lower()
        if cb_str and cb_str in lower_t:
            score -= 6.0

    # 連續驚嘆號或過多驚嘆號屬於典型農場風格
    if "!!" in title_zh or "！！" in title_zh or title_zh.count("！") + title_zh.count("!") >= 3:
        score -= 4.0

    return score


def is_clickbait_title(title_zh: str, clickbait_keywords: List[str]) -> bool:
    """判斷標題是否屬於農場誇大或廣告宣傳。"""
    lower_t = (title_zh or "").lower()
    if any(str(cb).strip().lower() in lower_t for cb in clickbait_keywords if str(cb).strip()):
        return True
    if "!!" in title_zh or "！！" in title_zh or title_zh.count("！") + title_zh.count("!") >= 3:
        return True
    return False


def deduplicate_similar_stories(
    articles: List[Dict[str, Any]], kw_config: Dict[str, Any]
) -> List[Dict[str, Any]]:
    """
    將同一事件的多家媒體報導分組：
    挑出「標題最吸引人且非農場誇大」的那則作為代表，並記錄其他亦有報導的媒體名稱。
    """
    clickbait_kws = kw_config.get("clickbait_keywords", [])
    groups: List[List[Dict[str, Any]]] = []
    group_tokens: List[Set[str]] = []

    for art in articles:
        title_zh = art.get("title_zh") or art.get("title") or ""
        tokens = extract_title_tokens(title_zh)
        art["_tokens"] = tokens

        matched_group_idx: Optional[int] = None
        if len(tokens) >= 4:
            for idx, g_tokens in enumerate(group_tokens):
                if len(g_tokens) < 4:
                    continue
                shared = len(tokens & g_tokens)
                ratio = shared / min(len(tokens), len(g_tokens))
                if shared >= 4 and ratio >= 0.42:
                    matched_group_idx = idx
                    break

        if matched_group_idx is not None:
            groups[matched_group_idx].append(art)
            group_tokens[matched_group_idx] |= tokens
        else:
            groups.append([art])
            group_tokens.append(set(tokens))

    merged_articles: List[Dict[str, Any]] = []
    for grp in groups:
        if len(grp) == 1:
            winner = dict(grp[0])
            winner["other_sources"] = []
            merged_articles.append(winner)
            continue

        # 群組內依「標題吸引度（扣掉農場誇大）」挑選最佳代表
        best_art = max(
            grp,
            key=lambda a: (
                headline_appeal_score(a.get("title_zh") or a.get("title") or "", clickbait_kws),
                len(a.get("summary") or ""),
                a.get("published_at", ""),
            ),
        )
        winner = dict(best_art)
        other_srcs = []
        seen_src = {winner.get("source")}
        for item in grp:
            src = item.get("source")
            if src and src not in seen_src:
                seen_src.add(src)
                other_srcs.append(src)
        winner["other_sources"] = other_srcs
        merged_articles.append(winner)

    return merged_articles


def detect_followups_and_update_history(
    articles: List[Dict[str, Any]],
    today_date: str,
    project_dir: Path,
    kw_config: Dict[str, Any],
) -> None:
    """
    與過去 7 天歷史新聞（data/history.json）比對，偵測是否有隔日後續發展；
    偵測完畢後將今日新聞納入歷史紀錄（保留近 7 天）。
    """
    history_path = project_dir / "data" / "history.json"
    history_items: List[Dict[str, Any]] = []

    if history_path.exists():
        try:
            with history_path.open("r", encoding="utf-8") as f:
                loaded = json.load(f)
            if isinstance(loaded, list):
                history_items = loaded
        except Exception:
            history_items = []

    cutoff_date = (datetime.strptime(today_date, "%Y-%m-%d") - timedelta(days=7)).strftime("%Y-%m-%d")
    past_items = [
        h for h in history_items
        if isinstance(h, dict) and h.get("date", "") >= cutoff_date and h.get("date", "") != today_date
    ]
    followup_kws = [str(k).strip().lower() for k in kw_config.get("followup_keywords", []) if str(k).strip()]

    for art in articles:
        art["is_followup"] = False
        art["previous_date"] = None
        art["previous_title"] = None

        tokens = art.get("_tokens") or extract_title_tokens(art.get("title_zh") or "")
        if len(tokens) < 4 or not past_items:
            continue

        title_zh = art.get("title_zh") or ""
        norm_curr = re.sub(r"\s+", "", title_zh).lower()
        curr_link = art.get("link") or ""

        best_prev: Optional[Dict[str, Any]] = None
        best_ratio = 0.0
        for prev in past_items:
            if prev.get("link") == curr_link:
                continue
            prev_title = prev.get("title_zh") or ""
            if re.sub(r"\s+", "", prev_title).lower() == norm_curr:
                continue

            prev_tokens = set(prev.get("tokens") or [])
            if len(prev_tokens) < 4:
                continue
            shared = len(tokens & prev_tokens)
            ratio = shared / min(len(tokens), len(prev_tokens))
            # 隔日同事件但非完全同一篇文章，視為有最新後續發展
            has_followup_cue = any(fk in title_zh.lower() for fk in followup_kws)
            threshold = 0.36 if has_followup_cue else 0.44
            if shared >= 4 and ratio >= threshold and ratio > best_ratio:
                best_ratio = ratio
                best_prev = prev

        if best_prev is not None:
            art["is_followup"] = True
            art["previous_date"] = best_prev.get("date")
            art["previous_title"] = best_prev.get("title_zh")

    # 將今日新聞紀錄寫回 data/history.json（移除同一天舊紀錄避免重複堆疊）
    kept_history = [
        h for h in history_items
        if isinstance(h, dict) and h.get("date", "") >= cutoff_date and h.get("date", "") != today_date
    ]
    for art in articles:
        tokens = art.get("_tokens") or extract_title_tokens(art.get("title_zh") or "")
        kept_history.append(
            {
                "date": today_date,
                "title_zh": art.get("title_zh") or "",
                "source": art.get("source") or "",
                "link": art.get("link") or "",
                "tokens": sorted(tokens),
            }
        )

    with history_path.open("w", encoding="utf-8") as f:
        json.dump(kept_history, f, ensure_ascii=False, indent=2)


def suggest_department(article: Dict[str, Any], departments: List[Dict[str, Any]]) -> Tuple[int, str]:
    """
    依標題（權重 2）與摘要（權重 1）命中科別關鍵字的程度，
    為新聞自動推薦 12 大醫療科別之一；若無明顯命中則預設第 1 個科別。
    """
    title_zh = article.get("title_zh") or article.get("title") or ""
    title_orig = article.get("title_original") or ""
    title_text = f"{title_zh} {title_orig}".lower()
    summary_text = (article.get("summary") or "").lower()

    best_id = int(departments[0].get("id", 1)) if departments else 1
    best_name = str(departments[0].get("name", "心臟腦血管")) if departments else "心臟腦血管"
    best_score = 0

    for dept in departments:
        dept_id = int(dept.get("id", 1))
        dept_name = str(dept.get("name", "心腦血管神經科"))
        keywords = dept.get("keywords", [])

        dept_score = 0
        for kw in keywords:
            kw_lower = str(kw).strip().lower()
            if not kw_lower:
                continue
            if kw_lower in title_text:
                dept_score += 2
            elif kw_lower in summary_text:
                dept_score += 1

        if dept_score > best_score:
            best_score = dept_score
            best_id = dept_id
            best_name = dept_name

    return best_id, best_name


def is_excluded_article(article: Dict[str, Any], kw_config: Dict[str, Any]) -> bool:
    """檢查是否命中完全排除清單（藥廠公關通稿、新藥上市/藥證、特定健保呼籲文）。"""
    title_zh = article.get("title_zh") or article.get("title") or ""
    title_orig = article.get("title_original") or ""
    summary = article.get("summary") or ""
    source = article.get("source") or ""
    combined = f"{title_zh} {title_orig} {summary} {source}".lower()

    # 食藥署／疾管署／衛福部發布的產品回收、下架、邊境不合格安全警訊永遠保留，不因提及藥廠名稱而誤殺
    safety_recall_cues = ("回收", "下架", "警訊", "邊境", "不合格", "抽驗")
    if any(org in source for org in ("食藥署", "疾管署", "衛福部")) and any(c in combined for c in safety_recall_cues):
        return False

    exclude_kws = kw_config.get("exclude_keywords", [])
    if not exclude_kws:
        return False
    return any(str(ek).strip().lower() in combined for ek in exclude_kws if str(ek).strip())


def has_real_case_pattern(title_zh: str) -> bool:
    """偵測標題是否具備「真人案例＋日常情境」（含 XX歲、X旬、XX多歲、夫妻確診與她/他竟是）。"""
    if not title_zh:
        return False
    if re.search(
        r"(?:\d+\s*歲|\d+\s*多歲|[一二三四五六七八九\d]+旬)\s*(?:男|女|少女|少年|老翁|老婦|婦人|婦|翁|阿伯|阿嬤|阿公|男童|女童|童|司機|上班族|病患|患者|男大生|女大生|醫|男子|女子|孩子)",
        title_zh,
    ):
        return True
    if re.search(r"(?:夫妻|夫婦).{0,16}(?:罹癌|確診|癌症|住院|離世)", title_zh):
        return True
    if re.search(r"(?:她|他).{0,18}(?:竟是|一驗|一照|切片|確診|住院|失明|離世)", title_zh):
        return True
    scene_cues = [
        "連開", "起床驚見", "坐沙發", "打羽球", "胃鏡快結束", "大腸鏡",
        "拔罐", "筷子掉", "爬樓梯喘", "爬兩層樓", "半夜癢",
    ]
    return any(cue in title_zh for cue in scene_cues)


# 實證高命中核心來源（依 107 則已選題庫統計）
HIGH_HIT_CORE_SOURCES = (
    "TVBS 健康2.0",
    "Yahoo 奇摩健康",
    "ETtoday 健康雲",
    "名醫健康專搜",
    "影劇名人健康養生",
    "康健雜誌",
    "50+ 熟齡健康",
)


def producer_formula_bonus(title_zh: str, source_name: str) -> Tuple[float, List[str]]:
    """
    依 107 則已選題庫歸納出的「標題結構黃金公式」加權（總和上限 +3.0 分）：
    1. 具體數字清單／解方公式（+1.5）
    2. 反常識迷思反轉結構（+1.5）
    3. 大數據有感背書（+1.0）
    4. 實證高命中核心來源微加權（+0.6）
    """
    bonus = 0.0
    tags: List[str] = []
    if not title_zh:
        return bonus, tags

    # 1. 具體數字清單／解方公式
    if re.search(
        r"(?:\d+|[一二三四五六七八九兩])\s*(?:大|個|種|類|招|款|步驟|習慣|地雷|陷阱|警訊|元凶|食物|誘發因子|秘訣)|排行榜|第\s*[1一]\s*名|黃金(?:步速|睡眠|時間)",
        title_zh,
    ):
        bonus += 1.5
        tags.append("🎯 黃金解方公式")

    # 2. 反常識迷思反轉結構
    if re.search(
        r"別只.{1,10}|以為.{1,14}竟|不是.{1,10}(?:而是|！|!)|愈.{1,6}不一定愈|比.{1,10}更有效|網傳.{1,12}(?:誤區|迷思|錯)",
        title_zh,
    ):
        bonus += 1.5
        tags.append("🎯 迷思反轉")

    # 3. 大數據有感背書
    if re.search(r"\d+\s*萬人研究|\d+\s*成(?:人|都)|風險降\s*\d+|減半", title_zh):
        bonus += 1.0
        tags.append("🎯 大數據有感")

    # 4. 實證高命中核心來源微加權
    if source_name and any(s in source_name for s in HIGH_HIT_CORE_SOURCES):
        bonus += 0.6

    return min(3.0, round(bonus, 2)), tags


def score_article(
    article: Dict[str, Any],
    kw_config: Dict[str, Any],
    solar_term: str = "",
    dept_name: str = "",
    learned_weights: Optional[Dict[str, Any]] = None,
) -> Tuple[int, float, List[str], List[str], bool]:
    """
    計算單則新聞的電視題材價值星等 (1-5 星) 與總分。
    回傳：(星等, 總分, 命中的分類清單, 命中的關鍵字清單, 是否觸發純學術3星封頂)
    """
    title_zh = article.get("title_zh") or article.get("title") or ""
    title_orig = article.get("title_original") or ""
    title_text = f"{title_zh} {title_orig}".lower()
    summary_text = (article.get("summary") or "").lower()
    combined_text = f"{title_text} {summary_text}"
    source_name = article.get("source") or ""

    total_score = 0.0
    matched_categories: List[str] = []
    matched_keywords: List[str] = []
    seen_kw = set()

    for category in kw_config.get("categories", []):
        cat_name = category.get("name", "未分類")
        weight = float(category.get("weight", 1))
        keywords = category.get("keywords", [])

        title_hits: List[str] = []
        summary_hits: List[str] = []

        for kw in keywords:
            kw_str = str(kw).strip()
            if not kw_str:
                continue
            kw_lower = kw_str.lower()
            if kw_lower in title_text:
                title_hits.append(kw_str)
            elif kw_lower in summary_text:
                summary_hits.append(kw_str)

        if title_hits:
            total_score += weight
            if len(title_hits) >= 2:
                total_score += 1.0
            matched_categories.append(cat_name)
        elif summary_hits:
            total_score += weight * 0.5
            matched_categories.append(cat_name)

        for hit in title_hits + summary_hits:
            if hit.lower() not in seen_kw:
                seen_kw.add(hit.lower())
                matched_keywords.append(hit)

    # 真人病例情境加分（+3.0 分）
    if has_real_case_pattern(title_zh):
        total_score += 3.0
        matched_categories.append("真人病例情境")

    # 製作人 6 大選題黃金公式結構加權（上限 +3.0 分）
    formula_bonus, formula_tags = producer_formula_bonus(title_zh, source_name)
    if formula_bonus > 0:
        total_score += formula_bonus
        for ft in formula_tags:
            if ft not in matched_categories:
                matched_categories.append(ft)

    # 當令節氣動態加分（標題命中今日台灣節氣如「大雪」，額外 +2.0 分）
    if solar_term and solar_term in title_zh:
        total_score += 2.0
        matched_categories.append(f"當令節氣（{solar_term}）")

    # 若有多家媒體同時報導同一事件，代表話題熱度高，加 1 分
    if article.get("other_sources"):
        total_score += 1.0

    # 每 3 日學習「已選題庫」後套用的下週個人化偏好加權（最高 +2.0 分，維持公信力不壓過食安/急救大題）
    if isinstance(learned_weights, dict):
        learned_bonus = 0.0
        cat_boosts = learned_weights.get("category_boosts") or {}
        if isinstance(cat_boosts, dict) and matched_categories:
            best_cat_b = max((float(cat_boosts.get(c, 0.0)) for c in matched_categories), default=0.0)
            learned_bonus += best_cat_b

        dept_boosts = learned_weights.get("department_boosts") or {}
        if isinstance(dept_boosts, dict) and dept_name:
            learned_bonus += float(dept_boosts.get(dept_name, 0.0))

        src_boosts = learned_weights.get("source_boosts") or {}
        if isinstance(src_boosts, dict) and source_name:
            for s_key, s_val in src_boosts.items():
                if s_key and s_key in source_name:
                    learned_bonus += float(s_val)
                    break

        kw_boosts = learned_weights.get("keyword_boosts") or {}
        if isinstance(kw_boosts, dict):
            kw_b_sum = 0.0
            for lkw, lval in kw_boosts.items():
                if lkw and str(lkw).lower() in title_text:
                    kw_b_sum += float(lval)
            learned_bonus += min(0.8, kw_b_sum)

        if "真人病例情境" in matched_categories:
            learned_bonus += float(learned_weights.get("real_case_boost", 0.0))

        learned_bonus = min(2.0, round(learned_bonus, 2))
        if learned_bonus > 0:
            total_score += learned_bonus
            if learned_bonus >= 0.6:
                matched_categories.append("🧠 選題偏好加權")

    # 與台灣無關的遙遠國外疫情／地區降權（-4.5 分）
    taiwan_cues = ("台灣", "台人", "赴台", "疾管署", "衛福部", "邊境")
    distant_kws = kw_config.get("distant_foreign_keywords", [])
    if any(str(dk).strip() in title_text for dk in distant_kws if str(dk).strip()):
        if not any(tc in combined_text for tc in taiwan_cues):
            total_score -= 4.5

    # 非健康類或宣傳講座降權詞檢查（每命中一詞扣 2 分）
    for pkw in kw_config.get("penalty_keywords", []):
        pkw_str = str(pkw).strip().lower()
        if pkw_str and pkw_str in title_text:
            total_score -= 2.0

    # 農場誇大標題扣分（-4 分），避免誇大農場文佔據前 15 則
    if is_clickbait_title(title_zh, kw_config.get("clickbait_keywords", [])):
        total_score -= 4.0

    final_score = round(total_score, 1)

    # 依門檻轉換為 1-5 星
    thresholds = kw_config.get("star_thresholds", {})
    if final_score >= float(thresholds.get("five_stars", 7.5)):
        stars = 5
    elif final_score >= float(thresholds.get("four_stars", 5.5)):
        stars = 4
    elif final_score >= float(thresholds.get("three_stars", 3.0)):
        stars = 3
    elif final_score >= float(thresholds.get("two_stars", 1.5)):
        stars = 2
    else:
        stars = 1

    # 純學術研究封頂檢查：若屬於學術研究且與普羅大眾日常生活無直接關聯，最高 3 星
    academic_capped = False
    cap_cfg = kw_config.get("academic_cap", {})
    if cap_cfg:
        max_stars = int(cap_cfg.get("max_stars", 3))
        academic_sources = {str(s) for s in cap_cfg.get("academic_sources", [])}
        academic_kws = [str(k).strip().lower() for k in cap_cfg.get("academic_keywords", []) if str(k).strip()]
        relatable_kws = [
            str(k).strip().lower() for k in cap_cfg.get("everyday_relatable_keywords", []) if str(k).strip()
        ]

        is_academic = any(s in source_name for s in academic_sources) or any(k in title_text for k in academic_kws)
        is_everyday_relatable = any(k in combined_text for k in relatable_kws)

        if is_academic and not is_everyday_relatable and stars > max_stars:
            stars = max_stars
            academic_capped = True

    return stars, final_score, matched_categories, matched_keywords, academic_capped


def build_briefing_site(base_dir: Optional[Path] = None) -> Dict[str, Any]:
    """
    整合跨媒體去重擇優、跨日後續追蹤、話題評分、節氣天氣與網頁輸出。
    """
    project_dir = Path(base_dir) if base_dir else Path(__file__).resolve().parent
    raw_news_path = project_dir / "data" / "raw_news.json"
    keywords_path = project_dir / "keywords.yml"
    departments_path = project_dir / "departments.yml"
    templates_dir = project_dir / "templates"
    docs_dir = project_dir / "docs"
    log_path = project_dir / "log.txt"

    if not raw_news_path.exists():
        raise FileNotFoundError(f"找不到新聞暫存檔：{raw_news_path}，請先執行 fetch_news.py")

    docs_dir.mkdir(parents=True, exist_ok=True)

    with raw_news_path.open("r", encoding="utf-8") as f:
        raw_data = json.load(f)

    with keywords_path.open("r", encoding="utf-8") as f:
        kw_config = yaml.safe_load(f) or {}

    with departments_path.open("r", encoding="utf-8") as f:
        dept_config = yaml.safe_load(f) or {}

    departments: List[Dict[str, Any]] = [
        {"id": int(d["id"]), "name": str(d["name"]), "keywords": d.get("keywords", [])}
        for d in dept_config.get("departments", [])
    ]
    departments_public = [{"id": d["id"], "name": d["name"]} for d in departments]

    now_tw = datetime.now(TW_TZ)
    date_display = now_tw.strftime("%Y-%m-%d")
    weekday_zh = WEEKDAYS_ZH[now_tw.weekday()]
    updated_display = now_tw.strftime("%m/%d %H:%M")
    is_solar_term_today, solar_term_display, solar_term_spoken, active_solar_term = get_solar_term_info(now_tw)
    weather_summary = fetch_taipei_weather(log_path)

    # 步驟 0：先排除命中黑名單（藥廠公關通稿等）的文章
    raw_articles = raw_data.get("articles", [])
    filtered_articles = [a for a in raw_articles if not is_excluded_article(a, kw_config)]
    excluded_count = len(raw_articles) - len(filtered_articles)

    # 步驟 A：跨媒體同事件合併，挑選最吸引人且非農場誇大的標題
    merged_articles = deduplicate_similar_stories(filtered_articles, kw_config)

    # 步驟 B：偵測跨日後重覆話題（「後續最新進展」）並直接排除，避免舊題重複上榜
    detect_followups_and_update_history(merged_articles, date_display, project_dir, kw_config)
    followup_excluded_count = sum(1 for a in merged_articles if a.get("is_followup"))
    fresh_articles = [a for a in merged_articles if not a.get("is_followup")]
    excluded_count += followup_excluded_count

    # 讀取每 3 日從「已選題庫」學到的下週評分參考權重（若已進入生效日即套用）
    pref_path = project_dir / "data" / "learned_preferences.json"
    pref_state: Optional[Dict[str, Any]] = None
    active_learned_weights: Optional[Dict[str, Any]] = None
    if pref_path.exists():
        try:
            loaded_pref = json.loads(pref_path.read_text(encoding="utf-8"))
            if isinstance(loaded_pref, dict):
                pref_state = loaded_pref
                cand_active = loaded_pref.get("active_weights")
                if isinstance(cand_active, dict):
                    eff = str(cand_active.get("effective_from") or "")
                    if not eff or date_display >= eff:
                        active_learned_weights = cand_active
        except Exception:
            pref_state = None
    pref_insights = get_preference_insights(pref_state, date_display)

    scored_articles: List[Dict[str, Any]] = []

    for article in fresh_articles:
        dept_id, dept_name = suggest_department(article, departments)
        stars, score, matched_cats, matched_kws, academic_capped = score_article(
            article,
            kw_config,
            solar_term=active_solar_term,
            dept_name=dept_name,
            learned_weights=active_learned_weights,
        )

        enriched = {k: v for k, v in article.items() if k != "_tokens"}
        enriched["stars"] = stars
        enriched["score"] = score
        enriched["matched_categories"] = matched_cats
        enriched["matched_keywords"] = matched_kws
        enriched["academic_capped"] = academic_capped
        enriched["suggested_department_id"] = dept_id
        enriched["suggested_department_name"] = dept_name
        scored_articles.append(enriched)

    # 依「星等 → 分數 → 發布時間」由高到低排序，並限制每日總數上限最多 300 則
    scored_articles.sort(
        key=lambda item: (item["stars"], item["score"], item.get("published_at", "")),
        reverse=True,
    )
    scored_articles = scored_articles[:MAX_DAILY_ARTICLES]

    star_counts = {1: 0, 2: 0, 3: 0, 4: 0, 5: 0}
    for idx, item in enumerate(scored_articles, start=1):
        item["rank"] = idx
        star_counts[item["stars"]] += 1

    audio_path = docs_dir / "briefing.mp3"
    has_audio = audio_path.exists() and audio_path.stat().st_size > 0
    audio_top_n = 60

    today_payload = {
        "date": date_display,
        "weekday": weekday_zh,
        "is_solar_term_today": is_solar_term_today,
        "solar_term": solar_term_display,
        "solar_term_spoken": solar_term_spoken,
        "weather_summary": weather_summary,
        "generated_at": now_tw.isoformat(),
        "updated_display": updated_display,
        "total_count": len(scored_articles),
        "excluded_count": excluded_count,
        "star_counts": {str(k): v for k, v in star_counts.items()},
        "has_audio": has_audio,
        "audio_file": "briefing.mp3" if has_audio else None,
        "audio_top_n": audio_top_n,
        "departments": departments_public,
        "preference_insights": pref_insights,
        "source_stats": raw_data.get("source_stats", []),
        "articles": scored_articles,
    }

    # 輸出給 Android App 與語音簡報使用的 JSON
    today_json_path = docs_dir / "today.json"
    with today_json_path.open("w", encoding="utf-8") as f:
        json.dump(today_payload, f, ensure_ascii=False, indent=2)

    # 使用 Jinja2 套版產生手機版與電腦網頁
    env = Environment(
        loader=FileSystemLoader(str(templates_dir)),
        autoescape=select_autoescape(["html", "xml"]),
    )
    template = env.get_template("index.html")
    rendered_html = template.render(
        date_display=date_display,
        weekday_zh=weekday_zh,
        is_solar_term_today=is_solar_term_today,
        solar_term=solar_term_display,
        weather_summary=weather_summary,
        updated_display=updated_display,
        total_count=len(scored_articles),
        star_counts=star_counts,
        has_audio=has_audio,
        audio_top_n=audio_top_n,
        departments=departments_public,
        preference_insights=pref_insights,
        articles=scored_articles,
    )

    index_html_path = docs_dir / "index.html"
    with index_html_path.open("w", encoding="utf-8") as f:
        f.write(rendered_html)

    return today_payload


if __name__ == "__main__":
    payload = build_briefing_site()
    print(f"=== 評分與網頁產生完成（{payload['date']} {payload['weekday']}｜節氣：{payload['solar_term']}）===")
    if payload["weather_summary"]:
        print(f"天氣預報：{payload['weather_summary']}")
    print(f"共 {payload['total_count']} 則新聞（已跨媒體合併同事件，排除藥廠/黑名單 {payload.get('excluded_count', 0)} 則），星等分佈：")
    for s in [5, 4, 3, 2, 1]:
        print(f"  {'★' * s}{'☆' * (5 - s)} ({s}星): {payload['star_counts'][str(s)]} 則")

    print("\n=== 評分前 60 則（語音簡報將播報這 60 則）===")
    for item in payload["articles"][:60]:
        follow = "｜🔄後續進展" if item.get("is_followup") else ""
        cap_note = "｜學術封頂3星" if item.get("academic_capped") else ""
        print(
            f"#{item['rank']} [{item['stars']}星 | {item['score']}分 | {item['suggested_department_id']}.{item['suggested_department_name']} | {item['source']}{follow}{cap_note}] "
            f"{item['title_zh']}"
        )
