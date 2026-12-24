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

import difflib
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

from learn_preferences import get_preference_insights

# 設定終端機輸出為 UTF-8，避免 Windows 顯示中文亂碼
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

# 台灣時區 (UTC+8)
TW_TZ = timezone(timedelta(hours=8))

# 每日清單新聞總數上限（超過則僅保留評分與發布時間排在最前方的 300 則）
MAX_DAILY_ARTICLES = 300

# 歷史 JSON 存檔保留天數（超過自動刪除最舊的）
ARCHIVE_RETENTION_DAYS = 90

# 網頁版型的資料佔位符，以及網頁會用到的新聞欄位
PAGE_DATA_TOKEN = "__BRIEFING_DATA__"
PAGE_ARTICLE_FIELDS = (
    "rank", "stars", "score", "title_zh", "title_original", "summary", "link", "source", "lang",
    "published_display", "matched_categories", "academic_capped", "suggested_department_id",
    "merged_sources", "other_sources", "stance", "is_followup", "previous_date", "previous_title",
)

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

# 健康新聞常見泛用雙字詞（去重比對時排除，避免因「醫師提醒」等套語誤併）
GENERIC_HEALTH_BIGRAMS = {
    "醫師", "醫生", "營養", "養師", "專家", "研究", "發現", "最新", "提醒", "警告",
    "小心", "注意", "健康", "養生", "身體", "症狀", "食物", "飲食", "每天", "台灣",
    "中國", "日本", "香港", "醫院", "門診", "臨床", "患者", "病患", "民眾", "教授",
    "揭秘", "關鍵", "方法", "習慣", "風險", "問題", "影響", "導致", "可能", "其實",
    "竟然", "原來", "千萬", "不要", "這些", "這個", "這樣", "如何", "怎麼", "什麼",
    "一次", "曝光", "熱議", "網傳", "中醫", "西醫", "這幾", "醫揭", "名醫", "教你",
    "告訴", "恐致", "竟是", "醫學", "醫療", "保健", "預防", "改善", "治療", "診斷",
    "檢查", "護理", "衛教", "醫曝", "醫授", "醫指", "報導", "新聞", "焦點",
}

GENERIC_ENTITY_STOPWORDS = {
    "tvbs", "ettoday", "yahoo", "news", "hket", "topick", "hk01", "cna",
    "com", "tw", "hk", "cn", "jp", "www", "http", "https", "rss", "amp",
}

GENERIC_BRACKET_LABELS = {
    "快訊", "獨家", "懶人包", "圖", "影", "名醫觀點", "健康2.0", "附食譜", "有食譜",
    "完整版", "一次看", "影音", "專訪", "觀點", "解析", "總整理", "懶人包",
}

# 主題別名正規化（統一簡稱與異體寫法）
TOPIC_ALIASES: Tuple[Tuple[str, str], ...] = (
    ("維他命d", "維生素d"),
    ("維他命b", "維生素b"),
    ("維他命c", "維生素c"),
    ("含糖飲", "含糖飲料"),
    ("短視頻", "短影音"),
    ("阿滋海默", "阿茲海默"),
    ("帶狀皰疹", "皮蛇"),
    ("帶狀疱疹", "皮蛇"),
    ("打邊爐", "火鍋"),
)

# 過度寬泛的單一疾病詞（兩篇僅共同出現單一此類詞時，不直接視為同主題誤併／降排）
BROAD_DISEASE_TERMS = {
    "糖尿病", "高血壓", "高血脂", "膽固醇", "失智", "中風", "癌症", "流感", "新冠",
    "大腸癌", "肺癌", "乳癌", "肝癌", "胃癌", "胰臟癌", "心臟病", "腎臟病", "心肌梗塞",
}

# 具體健康主題詞庫（供 Tier 1 正反兩說與 Tier 3 同主題降排比對）
NARROW_TOPIC_TERMS: Tuple[str, ...] = (
    "液態熱量", "手搖飲", "含糖飲料", "無糖飲料", "生酮", "間歇性斷食", "168斷食", "斷食",
    "超慢跑", "瘦瘦針", "猛健樂", "魚油", "褪黑激素", "膠原蛋白", "益生菌", "葉黃素",
    "維生素d", "維生素b", "維生素c", "補鎂", "補鐵", "補鈣", "咖啡", "綠茶", "抹茶", "紅茶",
    "隔夜菜", "氣炸鍋", "微波爐", "不沾鍋", "微塑膠", "塑化劑", "蘇丹紅", "黃麴毒素",
    "脂肪肝", "痛風", "尿酸", "肌少症", "骨質疏鬆", "皮蛇", "睡眠呼吸中止", "打呼",
    "ai短劇", "短影音", "短劇", "手機藍光", "冬至", "湯圓", "盆菜", "火鍋",
    "薑母鴨", "麻油雞", "泡湯", "除濕機", "pm2.5", "空污", "諾羅", "腸病毒", "流感",
    "新冠", "登革熱", "麻疹", "黴漿菌", "乾眼症", "白內障", "青光眼", "飛蚊症", "牙周病",
    "幽門桿菌", "胃食道逆流", "大腸鏡", "胃鏡", "白飯", "雞蛋", "優格", "香蕉", "番茄",
    "藍莓", "苦茶油", "橄欖油", "堅果", "燕麥", "豆漿", "牛奶", "地瓜", "黑芝麻", "紅酒",
    "喝酒", "抽菸", "電子煙", "檳榔", "熬夜", "午睡", "深蹲", "走路", "日行萬步", "步速",
    "拉筋", "泡腳", "拔罐", "刮痧", "推拿", "玻尿酸", "醫美", "染髮", "洗頭", "刷牙",
    "漱口水", "枕頭", "耳垂", "月牙", "乾癬", "蕁麻疹", "異位性皮膚炎", "香港腳", "灰指甲",
    "甲狀腺", "多囊性卵巢", "更年期", "攝護腺", "腎結石", "膽結石", "痔瘡", "靜脈曲張",
    "足底筋膜炎", "五十肩", "坐骨神經痛", "椎間盤突出", "自律神經", "恐慌症", "憂鬱症",
    "失智", "阿茲海默", "帕金森", "心肌梗塞", "心房顫動", "中風", "動脈瘤", "血栓",
    "大腸癌", "胰臟癌", "肺癌", "肺腺癌", "乳癌", "肝癌", "胃癌", "食道癌", "口腔癌",
    "攝護腺癌", "淋巴癌", "皮膚癌", "子宮頸癌", "糖尿病", "高血壓", "高血脂", "膽固醇",
    "洗腎", "腎臟病", "氣喘", "肺炎", "肺栓塞", "氣胸", "皮肌炎", "紅斑性狼瘡", "類風濕",
    "花粉症", "過敏性鼻炎", "心臟病", "癌症",
)

# 正反立場偵測詞彙（駁斥／澄清優先判定為 refute_con）
REFUTE_PATTERNS: Tuple[str, ...] = (
    "駁斥", "闢謠", "辟謠", "打臉", "反駁", "澄清", "推翻", "破除", "翻案", "平反",
    "洗白", "別再信", "別被騙", "假的", "無根據", "沒有根據", "沒根據", "無科學根據",
    "並非", "不是真的", "其實不會", "不會導致", "不會引發", "不會造成", "不會提高",
    "並不會", "無關", "沒關聯", "無直接關聯", "不一定", "未必", "錯了", "搞錯", "別誤會",
    "遭疑", "質疑", "爭議", "兩派", "正反", "反對", "醫打臉", "醫澄清", "醫駁", "醫闢謠",
    "沒這回事", "過度誇大", "免驚", "不必恐慌", "不用怕", "無須恐慌", "其實可以吃",
    "其實能吃", "反而有助", "反而能降", "其實無害",
)

CLAIM_RISK_PATTERNS: Tuple[re.Pattern, ...] = tuple(
    re.compile(p) for p in (
        r"提高.{0,6}風險", r"增加.{0,6}風險", r"風險增", r"風險高", r"風險飆",
        r"恐致", r"恐釀", r"恐害", r"恐增", r"易致", r"會導致", r"會引發", r"會造成",
        r"誘發", r"加速", r"惡化", r"傷腦", r"傷腎", r"傷肝", r"傷心", r"致癌", r"致命",
        r"害你", r"毀掉", r"毒害", r"元凶", r"禍首", r"殺手", r"千萬別", r"不要吃",
        r"少吃", r"避開", r"地雷", r"陷阱", r"警訊", r"危機", r"研究證實", r"研究指",
        r"研究發現", r"竟會", r"竟然會",
    )
)

# 具體突發事件動詞（搭配實體命中時強化 Tier 2 同事件判斷）
EVENT_CUE_TERMS: Tuple[str, ...] = (
    "病逝", "逝世", "辭世", "離世", "猝逝", "驟逝", "過世", "享壽", "享年",
    "送醫", "住院", "急救", "開刀", "動手術", "回收", "下架", "召回",
    "檢出", "超標", "邊境", "不合格", "抽驗", "停售", "食藥署",
)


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


def normalize_taipei_iso(raw_dt: Any) -> str:
    """將輸入時間字串正規化為台北時區（+08:00）ISO-8601 格式；缺少或無效時回傳空字串。"""
    if not isinstance(raw_dt, str) or not raw_dt.strip():
        return ""
    try:
        iso_str = raw_dt.strip().replace("Z", "+00:00")
        dt = datetime.fromisoformat(iso_str)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=TW_TZ)
        return dt.astimezone(TW_TZ).isoformat(timespec="seconds")
    except ValueError:
        return ""


def build_latest_payload(
    date_display: str,
    generated_at_iso: str,
    scored_articles: List[Dict[str, Any]],
) -> Dict[str, Any]:
    """組裝機器可讀的 docs/latest.json 資料結構（缺值給空字串/null，絕不編造）。"""
    items: List[Dict[str, Any]] = []
    for item in scored_articles:
        merged_sources = [
            {
                "source": str(ms.get("source") or ""),
                "title": str(ms.get("title") or ""),
                "url": str(ms.get("url") or ""),
            }
            for ms in (item.get("merged_sources") or [])
            if isinstance(ms, dict) and (ms.get("source") or ms.get("url"))
        ]
        items.append(
            {
                "rank": int(item["rank"]),
                "stars": int(item["stars"]),
                "score": round(float(item["score"]), 1),
                "tags": list(item.get("matched_categories") or []),
                "title": str(item.get("title_zh") or item.get("title") or ""),
                "url": str(item.get("link") or ""),
                "source": str(item.get("source") or ""),
                "publishedAt": normalize_taipei_iso(item.get("published_at") or ""),
                "summary": str(item.get("summary") or ""),
                "mergedSources": merged_sources,
                "stance": "pro_con" if item.get("stance") == "pro_con" else None,
            }
        )
    return {
        "date": date_display,
        "generatedAt": generated_at_iso,
        "items": items,
    }


def write_latest_and_archive(
    docs_dir: Path,
    latest_payload: Dict[str, Any],
    retention_days: int = ARCHIVE_RETENTION_DAYS,
) -> Dict[str, Any]:
    """
    覆蓋 docs/latest.json 前，保留前一日 JSON 進 docs/archive/YYYY-MM-DD.json；
    同時存下當日 archive JSON，並自動刪除超過 retention_days 天的最舊存檔。
    僅保存 JSON，不存檔 HTML 網頁。
    """
    latest_path = docs_dir / "latest.json"
    archive_dir = docs_dir / "archive"
    archive_dir.mkdir(parents=True, exist_ok=True)

    date_pattern = re.compile(r"^\d{4}-\d{2}-\d{2}$")
    curr_date_str = str(latest_payload.get("date") or "")
    curr_date = datetime.strptime(curr_date_str, "%Y-%m-%d").date()

    # 覆蓋前，先將既有的前一日 latest.json 備份進 archive/（若尚未存檔）
    if latest_path.exists():
        try:
            prev_payload = json.loads(latest_path.read_text(encoding="utf-8"))
            prev_date_str = str(prev_payload.get("date") or "")
            if date_pattern.match(prev_date_str) and prev_date_str != curr_date_str:
                prev_archive_path = archive_dir / f"{prev_date_str}.json"
                if not prev_archive_path.exists():
                    prev_archive_path.write_text(
                        json.dumps(prev_payload, ensure_ascii=False, indent=2),
                        encoding="utf-8",
                    )
        except Exception:
            pass

    serialized = json.dumps(latest_payload, ensure_ascii=False, indent=2)
    latest_path.write_text(serialized, encoding="utf-8")

    # 當日 JSON 另存 docs/archive/YYYY-MM-DD.json（同日重跑具冪等性）
    today_archive_path = archive_dir / f"{curr_date_str}.json"
    today_archive_path.write_text(serialized, encoding="utf-8")

    # 自動清理超過 retention_days 天的最舊 JSON 與 timeline.json 存檔
    file_date_pattern = re.compile(r"^(\d{4}-\d{2}-\d{2})\.json$")
    timeline_date_pattern = re.compile(r"^(\d{4}-\d{2}-\d{2})\.timeline\.json$")
    valid_archives: List[Tuple[Any, Path]] = []
    pruned_files: List[str] = []

    for candidate in archive_dir.glob("*.json"):
        mt = timeline_date_pattern.match(candidate.name)
        if mt:
            try:
                file_dt = datetime.strptime(mt.group(1), "%Y-%m-%d").date()
                if (curr_date - file_dt).days >= retention_days:
                    candidate.unlink(missing_ok=True)
                    pruned_files.append(candidate.name)
            except ValueError:
                pass
            continue
        m = file_date_pattern.match(candidate.name)
        if not m:
            continue
        try:
            file_dt = datetime.strptime(m.group(1), "%Y-%m-%d").date()
        except ValueError:
            continue
        if (curr_date - file_dt).days >= retention_days:
            candidate.unlink(missing_ok=True)
            pruned_files.append(candidate.name)
        else:
            valid_archives.append((file_dt, candidate))

    # 雙重保險：若有效存檔數仍超過 retention_days，刪除日期最舊者
    if len(valid_archives) > retention_days:
        valid_archives.sort(key=lambda pair: pair[0])
        overflow = len(valid_archives) - retention_days
        for _, old_path in valid_archives[:overflow]:
            old_path.unlink(missing_ok=True)
            pruned_files.append(old_path.name)

    return {
        "latest_path": str(latest_path),
        "archive_path": str(today_archive_path),
        "pruned_count": len(pruned_files),
        "pruned_files": pruned_files,
    }


def _extract_dedup_features(article: Dict[str, Any]) -> Dict[str, Any]:
    """抽取三層去重所需的標題特徵（核心雙字詞、三字詞、具名實體、主題詞與正反立場）。"""
    title_zh = str(article.get("title_zh") or article.get("title") or "")
    lower_t = title_zh.lower()
    norm_title = re.sub(r"[\s\W_]+", "", lower_t)

    # 正規化主題別名供詞彙比對
    alias_text = lower_t
    for src_alias, dst_alias in TOPIC_ALIASES:
        if src_alias in alias_text:
            alias_text = alias_text.replace(src_alias, dst_alias)

    all_tokens = extract_title_tokens(alias_text)
    core_tokens = all_tokens - GENERIC_HEALTH_BIGRAMS

    # 中文連續片段 3-grams（對人名、產品名、特定事件具高精確度）
    char_trigrams: Set[str] = set()
    for seg in re.findall(r"[\u4e00-\u9fff]+", alias_text):
        filtered = "".join(ch for ch in seg if ch not in TITLE_STOP_CHARS)
        if len(filtered) >= 3:
            for i in range(len(filtered) - 2):
                char_trigrams.add(filtered[i : i + 3])

    # 具名實體：英數專有名詞、引號內名詞、年齡+身分標籤
    specific_entities: Set[str] = set()
    for tok in re.findall(r"[a-z][a-z0-9\-\.]{1,12}|[0-9]+\.[0-9]+", alias_text):
        clean_tok = tok.strip(".-")
        if len(clean_tok) >= 2 and clean_tok not in GENERIC_ENTITY_STOPWORDS:
            specific_entities.add(clean_tok)
    for quoted in re.findall(r"[「『《]([^」』》]{2,10})[」』》]", title_zh):
        q_clean = quoted.strip()
        if q_clean and q_clean not in GENERIC_BRACKET_LABELS:
            specific_entities.add(q_clean.lower())
    for age_tag in re.findall(r"(?:\d+多?歲|[一二三四五六七八九\d]+旬)", title_zh):
        specific_entities.add(age_tag)

    # 主題詞分類（區分具體窄主題 vs. 過度寬泛疾病詞）
    all_topics: Set[str] = set()
    narrow_topics: Set[str] = set()
    for term in NARROW_TOPIC_TERMS:
        if term in alias_text:
            all_topics.add(term)
            if term not in BROAD_DISEASE_TERMS:
                narrow_topics.add(term)

    # 立場偵測：反駁／澄清優先於風險宣稱
    stance_polarity = "neutral"
    if any(pat in lower_t for pat in REFUTE_PATTERNS):
        stance_polarity = "refute_con"
    elif any(rx.search(lower_t) for rx in CLAIM_RISK_PATTERNS):
        stance_polarity = "claim_risk"

    has_event_cue = any(cue in title_zh for cue in EVENT_CUE_TERMS)

    return {
        "norm_title": norm_title,
        "all_tokens": all_tokens,
        "core_tokens": core_tokens,
        "char_trigrams": char_trigrams,
        "specific_entities": specific_entities,
        "all_topics": all_topics,
        "narrow_topics": narrow_topics,
        "stance_polarity": stance_polarity,
        "has_event_cue": has_event_cue,
    }


def is_pro_con_pair(fa: Dict[str, Any], fb: Dict[str, Any]) -> bool:
    """Tier 1：判斷兩則是否為「同主題正反兩說」（一側風險/宣稱、另一側駁斥/澄清）。"""
    if {fa["stance_polarity"], fb["stance_polarity"]} != {"claim_risk", "refute_con"}:
        return False

    shared_narrow = fa["narrow_topics"] & fb["narrow_topics"]
    shared_all_topics = fa["all_topics"] & fb["all_topics"]
    shared_core = fa["core_tokens"] & fb["core_tokens"]
    shared_entities = fa["specific_entities"] & fb["specific_entities"]
    min_core = max(1, min(len(fa["core_tokens"]), len(fb["core_tokens"])))

    if len(shared_all_topics) >= 2:
        return True
    if len(shared_narrow) >= 1 and len(shared_core) >= 2:
        return True
    if len(shared_entities) >= 1 and len(shared_core) >= 2:
        return True
    if len(shared_core) >= 3 and (len(shared_core) / min_core) >= 0.30:
        return True
    return False


def is_same_event_pair(fa: Dict[str, Any], fb: Dict[str, Any]) -> bool:
    """Tier 2：保守判斷兩則是否為「同一人物/事件、不同媒體重複報導」。"""
    # 正反兩說由 Tier 1 獨立處理，絕不在 Tier 2 當成單純重複報導併掉
    if {fa["stance_polarity"], fb["stance_polarity"]} == {"claim_risk", "refute_con"}:
        return False

    shared_core = len(fa["core_tokens"] & fb["core_tokens"])
    if shared_core < 3:
        return False

    min_core = min(len(fa["core_tokens"]), len(fb["core_tokens"]))
    ratio_core = (shared_core / min_core) if min_core >= 3 else 0.0
    shared_trigrams = len(fa["char_trigrams"] & fb["char_trigrams"])
    shared_entities = len(fa["specific_entities"] & fb["specific_entities"])
    seq_ratio = difflib.SequenceMatcher(None, fa["norm_title"], fb["norm_title"]).ratio()

    if seq_ratio >= 0.68:
        return True
    if shared_core >= 4 and ratio_core >= 0.45:
        return True
    if shared_trigrams >= 3 and ratio_core >= 0.32:
        return True
    if (
        shared_entities >= 1
        and (ratio_core >= 0.35 or shared_trigrams >= 2)
        and fa["has_event_cue"]
        and fb["has_event_cue"]
    ):
        return True
    return False


def is_same_topic_pair(
    fa: Dict[str, Any],
    fb: Dict[str, Any],
    dept_a: int,
    dept_b: int,
) -> bool:
    """Tier 3：判斷兩則是否為「同主題不同事件」，避免在高排名相鄰洗版。"""
    if fa["narrow_topics"] & fb["narrow_topics"]:
        return True
    if len(fa["all_topics"] & fb["all_topics"]) >= 2:
        return True
    shared_core = len(fa["core_tokens"] & fb["core_tokens"])
    min_core = min(len(fa["core_tokens"]), len(fb["core_tokens"]))
    ratio_core = (shared_core / min_core) if min_core >= 3 else 0.0
    if dept_a == dept_b and shared_core >= 3 and ratio_core >= 0.30:
        return True
    return False


def angle_data_strength(article: Dict[str, Any], clickbait_kws: List[str]) -> float:
    """評估文章的角度與數據強度，用於 Tier 3 同主題不同事件時決定誰留高排名。"""
    title_zh = str(article.get("title_zh") or article.get("title") or "")
    strength = float(article.get("score", 0.0))
    if re.search(r"\d+(?:\.\d+)?(?:%|％|倍|成|萬人|千人|大|招|種|項|步驟|歲)", title_zh):
        strength += 1.0
    if has_real_case_pattern(title_zh) or re.search(r"醫師|營養師|研究|期刊|實測|排行榜", title_zh):
        strength += 0.8
    strength += 0.2 * headline_appeal_score(title_zh, clickbait_kws)
    return round(strength, 3)


def _recompute_stars_with_cap(
    final_score: float,
    article: Dict[str, Any],
    kw_config: Dict[str, Any],
) -> Tuple[int, bool]:
    """依總分與純學術 3 星封頂規則重新計算星等。"""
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

    academic_capped = False
    cap_cfg = kw_config.get("academic_cap", {})
    if cap_cfg:
        title_zh = article.get("title_zh") or article.get("title") or ""
        title_orig = article.get("title_original") or ""
        title_text = f"{title_zh} {title_orig}".lower()
        summary_text = (article.get("summary") or "").lower()
        combined_text = f"{title_text} {summary_text}"
        source_name = article.get("source") or ""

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

    return stars, academic_capped


def cluster_articles_tier1_tier2(
    scored_articles: List[Dict[str, Any]],
    kw_config: Dict[str, Any],
) -> Tuple[List[Dict[str, Any]], Dict[str, int]]:
    """
    先依評分由高到低排序後，針對每個群組的最高分代表（anchor）進行比對（避免鏈式傳遞誤併）：
    - Tier 1（同主題正反兩說）：合併並標記 stance = "pro_con"，保留雙方來源與連結。
    - Tier 2（同事件不同媒體）：僅保留分數最高一則，其他來源放入 merged_sources / other_sources。
    """
    clickbait_kws = kw_config.get("clickbait_keywords", [])
    ordered = sorted(
        scored_articles,
        key=lambda a: (
            float(a.get("score", 0.0)),
            int(a.get("stars", 1)),
            headline_appeal_score(a.get("title_zh") or a.get("title") or "", clickbait_kws),
            len(a.get("summary") or ""),
            a.get("published_at", ""),
        ),
        reverse=True,
    )

    clusters: List[Dict[str, Any]] = []
    same_event_merged = 0
    pro_con_merged = 0

    for art in ordered:
        feat = _extract_dedup_features(art)
        art["_tokens"] = feat["all_tokens"]
        art["_dedup_feat"] = feat

        # 優先檢查 Tier 1：同主題正反兩說
        matched_pro_con_idx: Optional[int] = None
        for idx, cl in enumerate(clusters):
            if is_pro_con_pair(feat, cl["anchor_feat"]):
                matched_pro_con_idx = idx
                break

        if matched_pro_con_idx is not None:
            clusters[matched_pro_con_idx]["members"].append(art)
            clusters[matched_pro_con_idx]["is_pro_con"] = True
            pro_con_merged += 1
            continue

        # 其次檢查 Tier 2：保守同事件重複報導
        matched_event_idx: Optional[int] = None
        for idx, cl in enumerate(clusters):
            if is_same_event_pair(feat, cl["anchor_feat"]):
                matched_event_idx = idx
                break

        if matched_event_idx is not None:
            clusters[matched_event_idx]["members"].append(art)
            same_event_merged += 1
            continue

        clusters.append({"anchor_feat": feat, "members": [art], "is_pro_con": False})

    clustered_articles: List[Dict[str, Any]] = []
    for cl in clusters:
        members = cl["members"]
        winner = dict(members[0])
        winner_url = str(winner.get("link") or "")
        winner_src = str(winner.get("source") or "")

        merged_sources: List[Dict[str, str]] = []
        seen_urls: Set[str] = {winner_url} if winner_url else set()
        other_srcs: List[str] = []
        seen_srcs: Set[str] = {winner_src} if winner_src else set()

        for member in members[1:]:
            m_url = str(member.get("link") or "")
            m_src = str(member.get("source") or "")
            m_title = str(member.get("title_zh") or member.get("title") or "")
            if m_url and m_url in seen_urls:
                continue
            if m_url:
                seen_urls.add(m_url)
            if m_src or m_url:
                merged_sources.append({"source": m_src, "title": m_title, "url": m_url})
            if m_src and m_src not in seen_srcs:
                seen_srcs.add(m_src)
                other_srcs.append(m_src)

        winner["merged_sources"] = merged_sources
        winner["other_sources"] = other_srcs
        winner["stance"] = "pro_con" if (cl["is_pro_con"] and merged_sources) else None

        # 多家媒體同時報導同一事件（非僅同來源重複），代表話題熱度高，+1.0 分並重算星等
        if other_srcs:
            winner["score"] = round(float(winner.get("score", 0.0)) + 1.0, 1)
            new_stars, new_capped = _recompute_stars_with_cap(winner["score"], winner, kw_config)
            winner["stars"] = new_stars
            winner["academic_capped"] = new_capped

        clustered_articles.append(winner)

    return clustered_articles, {
        "same_event_merged": same_event_merged,
        "pro_con_merged": pro_con_merged,
    }


def demote_same_topic_tier3(
    articles: List[Dict[str, Any]],
    kw_config: Dict[str, Any],
) -> Tuple[List[Dict[str, Any]], int]:
    """
    Tier 3（同主題不同事件降排）：
    保留角度或數據較強的一則在高排名，其餘同主題新聞移至排名後段（保留不刪除），
    避免兩則同主題新聞相鄰佔據前段版面。
    """
    clickbait_kws = kw_config.get("clickbait_keywords", [])
    ordered = sorted(
        articles,
        key=lambda a: (
            int(a.get("stars", 1)),
            float(a.get("score", 0.0)),
            angle_data_strength(a, clickbait_kws),
            a.get("published_at", ""),
        ),
        reverse=True,
    )

    kept_primary: List[Dict[str, Any]] = []
    demoted_tail: List[Dict[str, Any]] = []

    for art in ordered:
        feat = art.get("_dedup_feat") or _extract_dedup_features(art)
        dept = int(art.get("suggested_department_id", 0))
        strength = angle_data_strength(art, clickbait_kws)

        match_idx: Optional[int] = None
        for idx, prev in enumerate(kept_primary):
            prev_feat = prev.get("_dedup_feat") or _extract_dedup_features(prev)
            prev_dept = int(prev.get("suggested_department_id", 0))
            if is_same_topic_pair(feat, prev_feat, dept, prev_dept):
                match_idx = idx
                break

        if match_idx is None:
            kept_primary.append(art)
            continue

        prev = kept_primary[match_idx]
        prev_strength = angle_data_strength(prev, clickbait_kws)
        if (
            int(art.get("stars", 1)) == int(prev.get("stars", 1))
            and (float(prev.get("score", 0.0)) - float(art.get("score", 0.0))) <= 1.0
            and strength > prev_strength + 0.5
        ):
            kept_primary[match_idx] = art
            demoted_tail.append(prev)
        else:
            demoted_tail.append(art)

    return kept_primary + demoted_tail, len(demoted_tail)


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
    stars, academic_capped = _recompute_stars_with_cap(final_score, article, kw_config)

    return stars, final_score, matched_categories, matched_keywords, academic_capped


def render_index_html(payload: Dict[str, Any], templates_dir: Path, docs_dir: Path) -> Path:
    """把當日資料嵌入 templates/index.html（由 web/ 打包產生），輸出 docs/index.html。"""
    template = (templates_dir / "index.html").read_text(encoding="utf-8")
    if template.count(PAGE_DATA_TOKEN) != 1:
        raise ValueError(f"templates/index.html 必須剛好包含一個 {PAGE_DATA_TOKEN}，請到 web/ 重新執行 npm run build")

    page_data = {k: v for k, v in payload.items() if k != "source_stats"}
    page_data["articles"] = [{k: a[k] for k in PAGE_ARTICLE_FIELDS if k in a} for a in payload["articles"]]
    # 跳脫 <，避免新聞標題含 </script> 時提早結束資料區塊
    data_json = json.dumps(page_data, ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c")

    index_html_path = docs_dir / "index.html"
    index_html_path.write_text(template.replace(PAGE_DATA_TOKEN, data_json), encoding="utf-8")
    return index_html_path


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

    # 步驟 A：先對所有過濾後新聞評分與推薦科別，確保同事件合併時永遠保留最高分報導
    pre_scored_articles: List[Dict[str, Any]] = []
    for article in filtered_articles:
        dept_id, dept_name = suggest_department(article, departments)
        stars, score, matched_cats, matched_kws, academic_capped = score_article(
            article,
            kw_config,
            solar_term=active_solar_term,
            dept_name=dept_name,
            learned_weights=active_learned_weights,
        )

        enriched = dict(article)
        enriched["stars"] = stars
        enriched["score"] = score
        enriched["matched_categories"] = matched_cats
        enriched["matched_keywords"] = matched_kws
        enriched["academic_capped"] = academic_capped
        enriched["suggested_department_id"] = dept_id
        enriched["suggested_department_name"] = dept_name
        pre_scored_articles.append(enriched)

    # 步驟 B：三層去重 — 先執行 Tier 1（同主題正反兩說）與 Tier 2（同事件不同媒體合併）
    clustered_articles, dedup_stats = cluster_articles_tier1_tier2(pre_scored_articles, kw_config)

    # 步驟 C：偵測跨日後重複話題（「後續最新進展」）並排除（同日正反兩說保留）
    detect_followups_and_update_history(clustered_articles, date_display, project_dir, kw_config)
    followup_excluded_count = sum(
        1 for a in clustered_articles if a.get("is_followup") and a.get("stance") != "pro_con"
    )
    fresh_articles = [
        a for a in clustered_articles if not a.get("is_followup") or a.get("stance") == "pro_con"
    ]
    excluded_count += followup_excluded_count

    # 步驟 D：執行 Tier 3（同主題不同事件降排至後段，避免高排名相鄰洗版）
    ranked_articles, same_topic_demoted = demote_same_topic_tier3(fresh_articles, kw_config)
    dedup_stats["same_topic_demoted"] = same_topic_demoted

    # 移除內部暫存欄位並限制每日總數上限最多 300 則
    scored_articles: List[Dict[str, Any]] = [
        {k: v for k, v in item.items() if not k.startswith("_")}
        for item in ranked_articles[:MAX_DAILY_ARTICLES]
    ]

    star_counts = {1: 0, 2: 0, 3: 0, 4: 0, 5: 0}
    for idx, item in enumerate(scored_articles, start=1):
        item["rank"] = idx
        star_counts[item["stars"]] += 1

    audio_path = docs_dir / "briefing.mp3"
    has_audio = audio_path.exists() and audio_path.stat().st_size > 0
    audio_top_n = 60

    generated_at_iso = now_tw.isoformat(timespec="seconds")

    # 若當日語音時間對照表已產出且日期一致，附加相容版本欄位供 App／網頁版驗證同版
    timeline_path = docs_dir / "briefing_timeline.json"
    timeline_file: Optional[str] = None
    timeline_generated_at = ""
    if timeline_path.exists():
        try:
            tl_data = json.loads(timeline_path.read_text(encoding="utf-8"))
            if (
                isinstance(tl_data, dict)
                and str(tl_data.get("date") or "") == date_display
                and isinstance(tl_data.get("segments"), list)
                and len(tl_data.get("segments")) > 0
            ):
                timeline_file = "briefing_timeline.json"
                timeline_generated_at = str(tl_data.get("generatedAt") or "")
        except Exception:
            timeline_file = None
            timeline_generated_at = ""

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
        "timeline_file": timeline_file,
        "timeline_generated_at": timeline_generated_at,
        "departments": departments_public,
        "preference_insights": pref_insights,
        "source_stats": raw_data.get("source_stats", []),
        "articles": scored_articles,
    }

    # 輸出給 Android App 與語音簡報使用的 JSON（維持既有欄位完全相容）
    today_json_path = docs_dir / "today.json"
    with today_json_path.open("w", encoding="utf-8") as f:
        json.dump(today_payload, f, ensure_ascii=False, indent=2)

    # 輸出機器可讀 docs/latest.json 與 90 天歷史存檔 docs/archive/YYYY-MM-DD.json
    latest_payload = build_latest_payload(date_display, generated_at_iso, scored_articles)
    archive_result = write_latest_and_archive(docs_dir, latest_payload, retention_days=ARCHIVE_RETENTION_DAYS)

    append_log(
        log_path,
        "INFO | 去重與存檔完成："
        f"正反兩說合併 {dedup_stats['pro_con_merged']} 則、"
        f"同事件合併 {dedup_stats['same_event_merged']} 則、"
        f"同主題降排 {dedup_stats['same_topic_demoted']} 則、"
        f"清理舊存檔 {archive_result['pruned_count']} 份",
    )

    # 將當日資料填入網頁版型，產生手機版與電腦網頁
    render_index_html(today_payload, templates_dir, docs_dir)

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
