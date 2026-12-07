# -*- coding: utf-8 -*-
"""
第 1 步：抓取健康新聞（fetch_news.py）
功能說明：
1. 讀取 sources.yml 中啟用的新聞來源（支援台灣、香港、中國大陸、日本、影劇健康精選與國際醫療期刊 RSS）。
2. 支援娛樂版健康關鍵字過濾（require_health_filter），只留名人健康／疾病／養生，不留純八卦。
3. 自動清理 Google 新聞標題尾巴的媒體名稱，並移除重複摘要雜訊（並對 Google 新聞請求加上節流與 429 重試保護）。
4. 支援每個來源獨立設定時間範圍 max_age_hours（預設 24 小時，食藥署消費紅綠燈或權威期刊可設為 168 小時），且由新到舊排序後依標題去重。
5. 簡體中文來源使用 zhconv 離線轉台灣繁體（零限流）；英文與日文來源採本地快取＋雙引擎翻譯成台灣繁體並雙語並陳。
6. 單一來源失敗不中斷整體程式，錯誤寫入 log.txt；結果儲存至 data/raw_news.json。
"""

import html
import json
import re
import ssl
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from email.utils import parsedate_to_datetime
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import feedparser
import yaml
import zhconv

# 設定終端機輸出為 UTF-8，避免 Windows 顯示中文亂碼
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

# 台灣時區 (UTC+8)
TW_TZ = timezone(timedelta(hours=8))

# 預設瀏覽器識別標頭，避免部分新聞網站阻擋程式連線
USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
)

# 娛樂版過濾用健康關鍵字（只有命中任一詞，才會從娛樂版納入晨報）
HEALTH_FILTER_KEYWORDS = (
    "罹癌", "抗癌", "癌症", "腫瘤", "病逝", "逝世", "辭世", "離世", "猝逝", "驟逝",
    "過世", "享壽", "享年", "住院", "急診", "急救", "送醫", "動手術", "手術", "開刀",
    "生病", "中風", "心臟", "心肌", "血栓", "罕病", "潰爛", "暴瘦", "爆瘦", "養生",
    "凍齡", "保養", "減肥", "瘦身", "失眠", "憂鬱", "恐慌", "自律神經", "復健",
    "確診", "腦瘤", "帕金森", "失智", "洗腎", "氣喘", "過敏", "健檢", "戒糖",
    "超慢跑", "健康亮紅燈", "健康拉警報", "身體亮紅燈", "健康", "醫師", "醫院", "病況", "就醫",
)


def append_log(log_path: Path, message: str) -> None:
    """將執行訊息或錯誤紀錄附加寫入 log.txt（附帶台灣時間）。"""
    timestamp = datetime.now(TW_TZ).strftime("%Y-%m-%d %H:%M:%S")
    with log_path.open("a", encoding="utf-8") as f:
        f.write(f"[{timestamp}] {message}\n")


def clean_html_text(raw_text: str, max_len: int = 160) -> str:
    """移除 HTML 標籤與多餘空白，並將摘要限制在指定字數內（不複製全文）。"""
    if not raw_text:
        return ""
    text = html.unescape(raw_text)
    text = re.sub(r"<[^>]+>", " ", text)
    text = re.sub(r"\s+", " ", text).strip()
    if max_len > 0 and len(text) > max_len:
        text = text[:max_len].rstrip() + "…"
    return text


def normalize_title(title: str) -> str:
    """標準化標題格式，用來比對並去除重複新聞。"""
    return re.sub(r"\s+", " ", title).strip().lower()


def parse_iso_datetime(raw_date: str) -> Optional[datetime]:
    """解析 ISO 8601 時間字串並轉成台灣時間 (UTC+8)。"""
    if not isinstance(raw_date, str) or not raw_date.strip():
        return None
    try:
        iso_str = raw_date.strip().replace("Z", "+00:00")
        dt = datetime.fromisoformat(iso_str)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.astimezone(TW_TZ)
    except ValueError:
        return None


def parse_entry_datetime(entry: Any) -> Optional[datetime]:
    """解析單則 RSS 新聞的發布時間，統一轉換為台灣時間 (UTC+8)。"""
    for field in ("published", "updated"):
        raw_date = entry.get(field)
        if isinstance(raw_date, str) and raw_date.strip():
            fixed_date = re.sub(r",(\S)", r", \1", raw_date.strip())
            try:
                dt = parsedate_to_datetime(fixed_date)
                if dt.tzinfo is None:
                    dt = dt.replace(tzinfo=timezone.utc)
                return dt.astimezone(TW_TZ)
            except (TypeError, ValueError):
                pass
            dt = parse_iso_datetime(raw_date)
            if dt is not None:
                return dt

    for parsed_field in ("published_parsed", "updated_parsed"):
        tm = entry.get(parsed_field)
        if tm:
            try:
                dt = datetime(*tm[:6], tzinfo=timezone.utc)
                return dt.astimezone(TW_TZ)
            except (TypeError, ValueError):
                pass

    return None


def fetch_url_bytes(url: str, timeout: int = 15, data: Optional[bytes] = None) -> bytes:
    """下載或 POST 指定網址的資料（設定逾時時間，避免程式卡住）。"""
    req = urllib.request.Request(url, data=data, headers={"User-Agent": USER_AGENT})
    ctx = ssl.create_default_context()
    with urllib.request.urlopen(req, timeout=timeout, context=ctx) as resp:
        return resp.read()


def to_zh_tw_offline(text: str) -> str:
    """使用 zhconv 離線將簡體中文轉成台灣繁體中文，零網路請求、不會限流。"""
    if not text or not text.strip():
        return text
    return zhconv.convert(text, "zh-tw")


def _translate_batch_google(texts: List[str], src_lang: str = "en") -> Optional[List[str]]:
    """嘗試以單次 POST 批次呼叫 Google Translate（每批建議 <= 10 行，支援 en / ja 轉繁體）。"""
    # 先將每條文字內的換行移除，確保輸出行數與輸入一致
    safe_lines = [re.sub(r"\s+", " ", t).strip() for t in texts]
    body = urllib.parse.urlencode({"q": "\n".join(safe_lines)}).encode("utf-8")
    url = f"https://translate.googleapis.com/translate_a/single?client=gtx&sl={src_lang}&tl=zh-TW&dt=t"
    raw = fetch_url_bytes(url, timeout=10, data=body)
    parsed = json.loads(raw.decode("utf-8"))
    joined = "".join(seg[0] for seg in parsed[0] if seg and seg[0])
    out_lines = [line.strip() for line in joined.splitlines()]
    if len(out_lines) == len(safe_lines) and all(out_lines):
        return out_lines
    return None


def _translate_single_mymemory(text: str, src_lang: str = "en") -> Optional[str]:
    """備援引擎：使用免費 MyMemory API 將單句英文或日文翻譯成繁體中文。"""
    clean_q = re.sub(r"\s+", " ", text).strip()[:450]
    url = (
        "https://api.mymemory.translated.net/get"
        f"?q={urllib.parse.quote(clean_q)}&langpair={src_lang}|zh-TW"
    )
    raw = fetch_url_bytes(url, timeout=10)
    data = json.loads(raw.decode("utf-8"))
    if int(data.get("responseStatus", 0)) != 200:
        return None
    translated = (data.get("responseData", {}).get("translatedText") or "").strip()
    if not translated or "MYMEMORY WARNING" in translated.upper():
        return None
    # MyMemory 偶爾會混入少許簡體字詞，再用 zhconv 統一成台灣繁體
    return to_zh_tw_offline(html.unescape(translated))


def _load_translation_cache(cache_path: Path) -> Dict[str, str]:
    """讀取本地翻譯快取檔。"""
    if cache_path.exists():
        try:
            loaded = json.loads(cache_path.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                return loaded
        except Exception:
            pass
    return {}


def _get_cached_translation(cache: Dict[str, str], src_lang: str, text: str) -> Optional[str]:
    """從快取查詢翻譯（同時相容舊版無前綴的英文快取鍵值）。"""
    clean_t = (text or "").strip()
    if not clean_t:
        return None
    scoped_key = f"{src_lang}:{clean_t}"
    if scoped_key in cache:
        return cache[scoped_key]
    if src_lang == "en" and clean_t in cache:
        return cache[clean_t]
    return None


def translate_texts_with_cache(
    texts: List[str], src_lang: str, cache_path: Path, log_path: Path
) -> Dict[str, str]:
    """
    批次翻譯外語文字清單（支援 en / ja → zh-TW）：
    優先讀寫本地快取，Google 批次失敗時自動切換 MyMemory 備援。
    """
    cache = _load_translation_cache(cache_path)

    missing = []
    seen_missing = set()
    for t in texts:
        clean_t = (t or "").strip()
        if (
            clean_t
            and _get_cached_translation(cache, src_lang, clean_t) is None
            and clean_t not in seen_missing
        ):
            seen_missing.add(clean_t)
            missing.append(clean_t)

    if not missing:
        return cache

    google_blocked = False
    fail_count = 0

    for i in range(0, len(missing), 10):
        batch = missing[i : i + 10]
        translated_batch: Optional[List[str]] = None

        if not google_blocked:
            try:
                translated_batch = _translate_batch_google(batch, src_lang=src_lang)
                time.sleep(0.5)
            except Exception:
                # Google Translate 若暫時限流 (429)，改走 MyMemory 備援
                google_blocked = True

        if translated_batch is not None:
            for orig, zh in zip(batch, translated_batch):
                cache[f"{src_lang}:{orig}"] = to_zh_tw_offline(zh)
            continue

        for orig in batch:
            try:
                zh = _translate_single_mymemory(orig, src_lang=src_lang)
                if zh:
                    cache[f"{src_lang}:{orig}"] = zh
                else:
                    fail_count += 1
                time.sleep(0.25)
            except Exception:
                fail_count += 1

    # 只保留最近 1200 筆快取避免檔案無限膨脹
    if len(cache) > 1200:
        keys = list(cache.keys())[-1200:]
        cache = {k: cache[k] for k in keys}

    cache_path.write_text(json.dumps(cache, ensure_ascii=False, indent=2), encoding="utf-8")
    if fail_count:
        lang_label = "英文" if src_lang == "en" else ("日文" if src_lang == "ja" else src_lang)
        append_log(log_path, f"WARN | {lang_label}翻譯有 {fail_count} 則暫時失敗（已保留原文）。")

    return cache


def split_google_news_title(title: str, default_source: str) -> Tuple[str, str]:
    """
    Google 新聞 RSS 的標題通常帶有「 - 媒體名稱」（或「 | 媒體名稱」）。
    將媒體名稱剝離出來放到來源欄位，讓新聞標題更乾淨好讀。
    """
    m = re.match(r"^(.*?)\s+[-|｜]\s+([^\-|｜]{2,22})$", title.strip())
    if m:
        clean_t = m.group(1).strip()
        pub_name = m.group(2).strip()
        if clean_t and pub_name:
            return clean_t, f"{default_source}・{pub_name}"
    return title.strip(), default_source


def passes_health_filter(title: str, summary: str) -> bool:
    """娛樂版專用過濾器：確認新聞與健康、疾病、養生或就醫有關。"""
    combined = f"{title} {summary}"
    return any(kw in combined for kw in HEALTH_FILTER_KEYWORDS)


def fetch_rss_items(url: str, source_name: str) -> List[Dict[str, Any]]:
    """抓取並解析一般 RSS 來源（若遇 HTTP 429 限流會等候 3 秒重試一次），回傳原始條目清單。"""
    try:
        raw_bytes = fetch_url_bytes(url, timeout=15)
    except urllib.error.HTTPError as exc:
        if exc.code == 429:
            time.sleep(3.0)
            raw_bytes = fetch_url_bytes(url, timeout=15)
        else:
            raise
    parsed = feedparser.parse(raw_bytes)
    if getattr(parsed, "bozo", False) and not parsed.entries:
        raise ValueError(f"RSS 格式解析失敗: {parsed.bozo_exception}")

    is_google_news = "news.google.com" in url
    items: List[Dict[str, Any]] = []
    for entry in parsed.entries:
        title = clean_html_text(entry.get("title", ""), max_len=0)
        link = (entry.get("link") or "").strip()
        pub_dt = parse_entry_datetime(entry)
        raw_summary = entry.get("summary") or entry.get("description") or ""
        summary = clean_html_text(raw_summary, max_len=160)

        item_source = source_name
        if is_google_news and title:
            title, item_source = split_google_news_title(title, source_name)
            if summary and title[:12] in summary:
                summary = ""

        items.append(
            {
                "title": title,
                "summary": summary,
                "link": link,
                "source": item_source,
                "pub_dt": pub_dt,
            }
        )
    return items


def fetch_sohu_json_items(url: str, source_name: str) -> List[Dict[str, Any]]:
    """抓取搜狐健康官方分類 JSON 串流，回傳標準化前的原始條目清單。"""
    raw_bytes = fetch_url_bytes(url, timeout=15)
    data = json.loads(raw_bytes.decode("utf-8"))
    if not isinstance(data, list):
        raise ValueError("搜狐健康 API 回傳格式非預期的 JSON 陣列")

    items: List[Dict[str, Any]] = []
    for entry in data:
        title = clean_html_text(entry.get("title") or "", max_len=0)
        art_id = entry.get("id")
        author_id = entry.get("authorId")
        if not art_id or not author_id:
            continue
        link = f"https://www.sohu.com/a/{art_id}_{author_id}"
        pub_dt = parse_iso_datetime(entry.get("publicTime") or "")

        author_name = (entry.get("authorName") or "").strip()
        tags = [
            (t.get("name") or "").strip()
            for t in (entry.get("tags") or [])
            if isinstance(t, dict) and t.get("name")
        ][:4]
        summary_parts = []
        if author_name:
            summary_parts.append(f"作者：{author_name}")
        if tags:
            summary_parts.append(f"標籤：{'、'.join(tags)}")
        summary = "｜".join(summary_parts)

        items.append(
            {
                "title": title,
                "summary": summary,
                "link": link,
                "source": source_name,
                "pub_dt": pub_dt,
            }
        )
    return items


def fetch_all_news(base_dir: Optional[Path] = None) -> Dict[str, Any]:
    """
    從 sources.yml 讀取來源並抓取過去 24 小時內的健康新聞。
    回傳包含統計資訊與新聞清單的字典，並寫入 data/raw_news.json。
    """
    project_dir = Path(base_dir) if base_dir else Path(__file__).resolve().parent
    sources_path = project_dir / "sources.yml"
    log_path = project_dir / "log.txt"
    data_dir = project_dir / "data"
    output_path = data_dir / "raw_news.json"
    cache_path = data_dir / "translation_cache.json"

    data_dir.mkdir(parents=True, exist_ok=True)

    with sources_path.open("r", encoding="utf-8") as f:
        config = yaml.safe_load(f) or {}

    sources = config.get("sources", [])
    now_tw = datetime.now(TW_TZ)
    cutoff_end = now_tw + timedelta(hours=2)

    pending_articles: List[Dict[str, Any]] = []
    seen_titles = set()
    source_stats: List[Dict[str, Any]] = []
    last_gnews_ts = 0.0

    for src in sources:
        if not src.get("enabled", True):
            continue

        name = src.get("name", "未命名來源")
        url = src.get("url", "").strip()
        lang = src.get("lang", "zh")
        src_type = src.get("type", "rss")
        require_health_filter = bool(src.get("require_health_filter", False))
        max_items = int(src.get("max_items", 30))
        max_age_hours = int(src.get("max_age_hours", 24))
        src_cutoff_start = now_tw - timedelta(hours=max_age_hours)

        if not url:
            msg = f"來源「{name}」缺少網址，已略過。"
            append_log(log_path, f"WARN | {msg}")
            source_stats.append({"name": name, "count": 0, "status": "缺少網址"})
            continue

        try:
            if src_type == "sohu_json":
                raw_items = fetch_sohu_json_items(url, name)
            else:
                # Google 新聞 RSS 若連續快速請求容易觸發 429 限流，請求前保持至少 1.1 秒間隔
                if "news.google.com" in url:
                    elapsed = time.time() - last_gnews_ts
                    if last_gnews_ts > 0 and elapsed < 1.1:
                        time.sleep(1.1 - elapsed)
                    try:
                        raw_items = fetch_rss_items(url, name)
                    finally:
                        last_gnews_ts = time.time()
                else:
                    raw_items = fetch_rss_items(url, name)

            # 先依發布時間由新到舊排序，確保像食藥署紅綠燈等「由舊到新」排列的 RSS 也能保留最新條目
            raw_items.sort(
                key=lambda it: it["pub_dt"] or datetime.min.replace(tzinfo=TW_TZ),
                reverse=True,
            )

            kept_count = 0
            for raw_item in raw_items:
                if kept_count >= max_items:
                    break

                title_raw = raw_item["title"]
                link = raw_item["link"]
                pub_dt = raw_item["pub_dt"]
                summary_raw = raw_item["summary"]
                if not title_raw or not link or pub_dt is None:
                    continue

                # 排除少數國際期刊 RSS 夾帶的空殼標題（例如純「JAMA」）
                if lang == "en" and len(title_raw.strip()) < 10:
                    continue

                if not (src_cutoff_start <= pub_dt <= cutoff_end):
                    continue

                if require_health_filter and not passes_health_filter(title_raw, summary_raw):
                    continue

                norm_title = normalize_title(title_raw)
                if norm_title in seen_titles:
                    continue
                seen_titles.add(norm_title)

                pending_articles.append(
                    {
                        "title_original": title_raw,
                        "summary": summary_raw,
                        "link": link,
                        "source": raw_item["source"],
                        "lang": lang,
                        "published_at": pub_dt.isoformat(),
                        "published_display": pub_dt.strftime("%m/%d %H:%M"),
                    }
                )
                kept_count += 1

            source_stats.append({"name": name, "count": kept_count, "status": "成功"})

        except Exception as exc:
            err_msg = f"ERROR | 來源「{name}」抓取失敗 ({url}): {type(exc).__name__}: {exc}"
            append_log(log_path, err_msg)
            source_stats.append({"name": name, "count": 0, "status": f"失敗: {type(exc).__name__}"})

    # 收集所有英文與日文標題及摘要，透過快取＋批次／備援引擎翻譯成台灣繁體
    en_texts: List[str] = []
    ja_texts: List[str] = []
    for item in pending_articles:
        if item["lang"] == "en":
            en_texts.append(item["title_original"])
            if item["summary"]:
                en_texts.append(item["summary"])
        elif item["lang"] == "ja":
            ja_texts.append(item["title_original"])
            if item["summary"]:
                ja_texts.append(item["summary"])

    trans_cache: Dict[str, str] = _load_translation_cache(cache_path)
    if en_texts:
        trans_cache = translate_texts_with_cache(en_texts, "en", cache_path, log_path)
    if ja_texts:
        trans_cache = translate_texts_with_cache(ja_texts, "ja", cache_path, log_path)

    all_articles: List[Dict[str, Any]] = []
    for item in pending_articles:
        lang = item["lang"]
        title_orig = item["title_original"]
        summary = item["summary"]
        src_name = item["source"]

        if lang in ("en", "ja"):
            title_zh = _get_cached_translation(trans_cache, lang, title_orig) or title_orig
            title = f"{title_zh}｜{title_orig}" if title_zh and title_zh != title_orig else title_orig
            if summary:
                summary = _get_cached_translation(trans_cache, lang, summary) or summary
        elif lang == "zh-CN":
            title_zh = to_zh_tw_offline(title_orig)
            title = title_zh
            if summary:
                summary = to_zh_tw_offline(summary)
            src_name = to_zh_tw_offline(src_name)
        else:
            title_zh = title_orig
            title = title_orig

        all_articles.append(
            {
                "title": title,
                "title_zh": title_zh,
                "title_original": title_orig,
                "summary": summary,
                "link": item["link"],
                "source": src_name,
                "lang": lang,
                "published_at": item["published_at"],
                "published_display": item["published_display"],
            }
        )

    # 依發布時間由新到舊排序
    all_articles.sort(key=lambda item: item["published_at"], reverse=True)

    result = {
        "generated_at": now_tw.isoformat(),
        "total_count": len(all_articles),
        "source_stats": source_stats,
        "articles": all_articles,
    }

    with output_path.open("w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=2)

    append_log(
        log_path,
        f"INFO | 抓取完成：共保留過去 24 小時內 {len(all_articles)} 則不重複新聞。",
    )
    return result


if __name__ == "__main__":
    summary_data = fetch_all_news()
    print("=== 各來源抓取統計（過去 24 小時內、已去重）===")
    for stat in summary_data["source_stats"]:
        print(f"- {stat['name']}: {stat['count']} 則（{stat['status']}）")

    print(f"\n總計保留：{summary_data['total_count']} 則新聞")
