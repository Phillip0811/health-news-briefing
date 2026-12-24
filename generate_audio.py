# -*- coding: utf-8 -*-
"""
第 3 步：產生語音簡報與真實時間對照表（generate_audio.py）
功能說明：
1. 讀取 docs/today.json（由第 2 步產生）。
2. 產生冷靜、專業、口語化的繁體中文晨報講稿，輸出文字檔 docs/briefing.txt：
   - 開場：飛哥早安，今天是 x 年 x 月 x 日，星期 x，節氣是 xx，天氣預報 xx。
   - 中段：播報題材價值最高的前 60 則標題（不報出新聞來源以節省播報時間，若有跨日後續進展會特別提示；絕不念網址）
   - 結尾：一句專業收尾
3. 使用 edge-tts（微軟台灣中文語音，語速 +8%）搭配原生 SentenceBoundary 時間標記串流產生
   docs/briefing.mp3，並以純 Python 解析 MPEG Frame 精確量測 MP3 實際總長。
4. 同步輸出真實時間對照表 docs/briefing_timeline.json（及 90 天歷史存檔 docs/archive/YYYY-MM-DD.timeline.json），
   供 Android App 與網頁版實現「念到第幾則，畫面同步亮起並捲到該則」；若標記解析異常則移除舊表避免新舊混搭。
"""

import asyncio
import json
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import edge_tts

# 設定終端機輸出為 UTF-8，避免 Windows 顯示中文亂碼
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

# ==============================================================================
# 【可自行調整的語音設定】
# ==============================================================================
# 台灣中文語音選項：
# - "zh-TW-HsiaoChenNeural"（女聲，自然親切、適合晨報）
# - "zh-TW-YunJheNeural"   （男聲，沉穩專業）
# - "zh-TW-HsiaoYuNeural"  （女聲，清晰俐落）
VOICE_NAME = "zh-TW-HsiaoChenNeural"

# 語速微調（預設加快為 "+8%"；想恢復標準速度可改 "+0%"）
VOICE_RATE = "+8%"

# 語音播報前幾則重點新聞
TOP_N = 60

# 結尾口播句首（供時間標記判斷最後一則結束邊界）
OUTRO_PREFIX = "以上是今天的健康新聞晨報"

# 歷史 timeline JSON 保留天數（與 docs/archive/YYYY-MM-DD.json 一致）
ARCHIVE_RETENTION_DAYS = 90

# 台灣時區 (UTC+8)
TW_TZ = timezone(timedelta(hours=8))


def append_log(log_path: Path, message: str) -> None:
    """將執行訊息或錯誤紀錄附加寫入 log.txt（附帶台灣時間）。"""
    timestamp = datetime.now(TW_TZ).strftime("%Y-%m-%d %H:%M:%S")
    with log_path.open("a", encoding="utf-8") as f:
        f.write(f"[{timestamp}] {message}\n")


def clean_for_speech(text: str) -> str:
    """清理新聞標題中的網址、圖示標記與特殊符號，讓語音唸起來自然流暢。"""
    if not text:
        return ""
    # 移除任何網址，確保絕不念出網址
    cleaned = re.sub(r"https?://\S+", "", text)
    # 移除常見媒體標題尾巴的圖片標記
    cleaned = re.sub(r"[\(（]圖[\)）]", "", cleaned)
    # 將分隔線符號轉成短暫停頓（逗號）
    cleaned = re.sub(r"[｜|/]+", "，", cleaned)
    # 去除引號與書名號等符號
    cleaned = re.sub(r"[\"“”「」『』《》]", "", cleaned)
    # 修正媒體與英文專有名詞的語音唸法（例如 ETtoday 唸成 ET today）
    cleaned = re.sub(r"ETtoday", "ET today", cleaned, flags=re.IGNORECASE)
    cleaned = re.sub(r"ScienceDaily", "Science Daily", cleaned, flags=re.IGNORECASE)
    cleaned = re.sub(r"\bNEJM\b", "N E J M", cleaned)
    cleaned = re.sub(r"\bBMJ\b", "B M J", cleaned)
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    return cleaned


def format_spoken_date(date_str: str) -> str:
    """將 YYYY-MM-DD 格式轉成口語日期（例如：2026 年 12 月 7 日）。"""
    try:
        dt = datetime.strptime(date_str, "%Y-%m-%d")
        return f"{dt.year} 年 {dt.month} 月 {dt.day} 日"
    except ValueError:
        return date_str


def build_briefing_script_with_meta(
    today_data: Dict[str, Any], top_n: int = TOP_N
) -> Tuple[str, List[Dict[str, int]]]:
    """
    依 docs/today.json 內容組合冷靜專業的晨報口語講稿，
    並同步回傳實際納入播報的順序與 rank 清單（供真實時間對照表一一對應）。
    """
    spoken_date = format_spoken_date(today_data.get("date", ""))
    weekday = today_data.get("weekday", "")
    solar_term_spoken = (today_data.get("solar_term_spoken") or "").strip()
    solar_term = (today_data.get("solar_term") or "").strip()
    weather_summary = (today_data.get("weather_summary") or "").strip()
    total_count = int(today_data.get("total_count", 0))
    articles = today_data.get("articles", [])[:top_n]

    opening_parts = [f"飛哥早安，今天是 {spoken_date}，{weekday}"]
    if solar_term_spoken:
        opening_parts.append(solar_term_spoken)
    elif solar_term:
        opening_parts.append(f"節氣是{solar_term}")
    if weather_summary:
        opening_parts.append(f"天氣預報{weather_summary}")

    opening = "，".join(opening_parts) + "。"
    intro = f"過去 24 小時共為您彙整 {total_count} 則健康新聞，以下為您播報題材價值最高的前 {len(articles)} 則重點。"

    lines = [opening + intro]
    spoken_items: List[Dict[str, int]] = []

    for idx, item in enumerate(articles, start=1):
        # 優先使用繁體中文標題（外語新聞也會念出翻譯後的中文標題），不報出新聞來源以節省時間
        title = clean_for_speech(item.get("title_zh") or item.get("title") or "")
        if not title:
            continue
        end_punct = "" if title.endswith(("。", "！", "？", "!", "?")) else "。"
        if item.get("is_followup"):
            lines.append(f"第 {idx} 則，追蹤最新後續發展：{title}{end_punct}")
        else:
            lines.append(f"第 {idx} 則：{title}{end_punct}")
        rank_val = int(item.get("rank") or idx)
        spoken_items.append({"seq": idx, "rank": rank_val})

    lines.append(f"{OUTRO_PREFIX}，完整清單與十二大科別篩選已整理在網頁中，祝您選題順利。")
    return "\n".join(lines), spoken_items


def build_briefing_script(today_data: Dict[str, Any], top_n: int = TOP_N) -> str:
    """依 docs/today.json 內容組合晨報口語講稿（向後相容既有呼叫端）。"""
    script_text, _ = build_briefing_script_with_meta(today_data, top_n=top_n)
    return script_text


def measure_mp3_duration_ms(mp3_bytes: bytes) -> int:
    """
    純 Python 精確解析 MPEG-1 / MPEG-2 / MPEG-2.5 Layer III Frame，
    量測真實 MP3 音檔總長度（毫秒），無需外部 ffmpeg 依賴。
    """
    if not mp3_bytes:
        return 0
    bitrates_v1 = [0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0]
    bitrates_v2 = [0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0]
    sr_v1 = [44100, 48000, 32000, 0]
    sr_v2 = [22050, 24000, 16000, 0]
    sr_v25 = [11025, 12050, 8000, 0]

    i = 0
    n = len(mp3_bytes)
    # 略過開頭 ID3v2 標籤（若有）
    if n >= 10 and mp3_bytes[:3] == b"ID3":
        tag_size = (
            ((mp3_bytes[6] & 0x7F) << 21)
            | ((mp3_bytes[7] & 0x7F) << 14)
            | ((mp3_bytes[8] & 0x7F) << 7)
            | (mp3_bytes[9] & 0x7F)
        )
        i = 10 + tag_size

    total_sec = 0.0
    while i + 4 <= n:
        b0, b1, b2 = mp3_bytes[i], mp3_bytes[i + 1], mp3_bytes[i + 2]
        if b0 == 0xFF and (b1 & 0xE0) == 0xE0:
            ver = (b1 >> 3) & 0x03
            layer = (b1 >> 1) & 0x03
            br_idx = (b2 >> 4) & 0x0F
            sr_idx = (b2 >> 2) & 0x03
            pad = (b2 >> 1) & 0x01
            if ver != 1 and layer == 1 and br_idx not in (0, 15) and sr_idx != 3:
                if ver == 3:
                    br = bitrates_v1[br_idx] * 1000
                    sr = sr_v1[sr_idx]
                    spf = 1152
                    frame_len = (144 * br) // sr + pad
                else:
                    br = bitrates_v2[br_idx] * 1000
                    sr = sr_v2[sr_idx] if ver == 2 else sr_v25[sr_idx]
                    spf = 576
                    frame_len = (72 * br) // sr + pad
                if frame_len >= 4 and i + frame_len <= n:
                    total_sec += spf / sr
                    i += frame_len
                    continue
        i += 1
    return round(total_sec * 1000)


def build_timeline_from_boundaries(
    date_str: str,
    generated_at_iso: str,
    total_duration_ms: int,
    spoken_items: List[Dict[str, int]],
    boundary_events: List[Dict[str, Any]],
) -> Optional[Dict[str, Any]]:
    """
    從 edge-tts 原生回傳的 SentenceBoundary 事件建構真實時間對照表。
    若標記數量不齊或無法通過單調遞增／邊界驗證，回傳 None 絕不輸出估算或損壞時間表。
    """
    if not date_str or not spoken_items or not boundary_events or total_duration_ms <= 0:
        return None

    segments: List[Dict[str, int]] = []
    next_pos = 0
    in_outro = False
    n_items = len(spoken_items)

    for ev in boundary_events:
        if ev.get("type") not in (None, "SentenceBoundary"):
            continue
        text = str(ev.get("text") or "").strip()
        start_ms = round(float(ev.get("offset", 0)) / 10000.0)
        dur_ms = max(0, round(float(ev.get("duration", 0)) / 10000.0))
        end_ms = start_ms + dur_ms

        start_ms = max(0, min(start_ms, total_duration_ms))
        end_ms = max(start_ms, min(end_ms, total_duration_ms))

        # 偵測進入結尾句，不再併入最後一則
        if text.startswith(OUTRO_PREFIX):
            in_outro = True
            continue
        if in_outro:
            continue

        # 檢查是否為下一則的開頭「第 N 則」
        if next_pos < n_items:
            expected_seq = spoken_items[next_pos]["seq"]
            if re.match(rf"^\s*第\s*{expected_seq}\s*則", text):
                rank_val = spoken_items[next_pos]["rank"]
                if segments and start_ms < segments[-1]["startMs"]:
                    return None
                if segments and segments[-1]["endMs"] > start_ms:
                    segments[-1]["endMs"] = start_ms
                segments.append({"rank": rank_val, "startMs": start_ms, "endMs": end_ms})
                next_pos += 1
                continue

        # 同一則新聞內若有多個子句，延伸該則的 endMs
        if segments and end_ms > segments[-1]["endMs"]:
            segments[-1]["endMs"] = end_ms

    if len(segments) != n_items or not segments:
        return None

    # 嚴格驗證單調遞增與範圍合法性
    prev_start = -1
    for seg in segments:
        if seg["startMs"] < prev_start or seg["endMs"] < seg["startMs"] or seg["endMs"] > total_duration_ms:
            return None
        prev_start = seg["startMs"]

    first_start = segments[0]["startMs"]
    return {
        "date": date_str,
        "generatedAt": generated_at_iso,
        "audio": "briefing.mp3",
        "totalDurationMs": int(total_duration_ms),
        "intro": {"startMs": 0, "endMs": int(first_start)},
        "segments": segments,
    }


def prune_old_timeline_archives(
    archive_dir: Path, curr_date_str: str, retention_days: int = ARCHIVE_RETENTION_DAYS
) -> int:
    """清理超過 retention_days 天的舊 YYYY-MM-DD.timeline.json 存檔。"""
    if not archive_dir.exists() or not curr_date_str:
        return 0
    try:
        curr_dt = datetime.strptime(curr_date_str, "%Y-%m-%d").date()
    except ValueError:
        return 0

    pattern = re.compile(r"^(\d{4}-\d{2}-\d{2})\.timeline\.json$")
    pruned = 0
    for cand in archive_dir.glob("*.timeline.json"):
        m = pattern.match(cand.name)
        if not m:
            continue
        try:
            file_dt = datetime.strptime(m.group(1), "%Y-%m-%d").date()
        except ValueError:
            continue
        if (curr_dt - file_dt).days >= retention_days:
            cand.unlink(missing_ok=True)
            pruned += 1
    return pruned


async def _run_edge_tts_with_boundaries(
    script_text: str, output_path: Path, voice: str, rate: str
) -> Tuple[bytes, List[Dict[str, Any]]]:
    """非同步呼叫 edge-tts 串流合成語音，同時蒐集原生 SentenceBoundary 時間標記。"""
    communicate = edge_tts.Communicate(
        script_text, voice=voice, rate=rate, boundary="SentenceBoundary"
    )
    audio_chunks = bytearray()
    boundaries: List[Dict[str, Any]] = []
    async for chunk in communicate.stream():
        chunk_type = chunk.get("type")
        if chunk_type == "audio":
            audio_chunks.extend(chunk.get("data", b""))
        elif chunk_type == "SentenceBoundary":
            boundaries.append(chunk)
    audio_bytes = bytes(audio_chunks)
    if audio_bytes:
        output_path.write_bytes(audio_bytes)
    return audio_bytes, boundaries


def synthesize_mp3(
    script_text: str,
    output_path: Path,
    log_path: Path,
    voice: str = VOICE_NAME,
    rate: str = VOICE_RATE,
    max_retries: int = 2,
) -> Tuple[bool, bytes, List[Dict[str, Any]]]:
    """
    將講稿合成為 MP3 並回傳真實 SentenceBoundary 時間標記，失敗時最多重試 2 次；
    若仍失敗則將原因寫入 log.txt 並回傳 False（不中斷整體流程）。
    """
    last_error: Optional[Exception] = None
    for attempt in range(1, max_retries + 1):
        try:
            audio_bytes, boundaries = asyncio.run(
                _run_edge_tts_with_boundaries(script_text, output_path, voice, rate)
            )
            if audio_bytes and output_path.exists() and output_path.stat().st_size > 0:
                append_log(
                    log_path,
                    f"INFO | 語音簡報產生成功：{output_path.name}（{len(audio_bytes)} bytes，語速 {rate}，標記 {len(boundaries)} 筆）",
                )
                return True, audio_bytes, boundaries
            raise RuntimeError("產出的 MP3 檔案大小為 0 bytes")
        except Exception as exc:
            last_error = exc
            append_log(
                log_path,
                f"WARN | edge-tts 第 {attempt} 次嘗試失敗：{type(exc).__name__}: {exc}",
            )

    err_msg = f"ERROR | edge-tts 語音合成失敗：{type(last_error).__name__}: {last_error}"
    append_log(log_path, err_msg)
    return False, b"", []


def generate_briefing_audio(base_dir: Optional[Path] = None) -> Dict[str, Any]:
    """讀取 docs/today.json，產生 docs/briefing.txt、docs/briefing.mp3 與 docs/briefing_timeline.json。"""
    project_dir = Path(base_dir) if base_dir else Path(__file__).resolve().parent
    docs_dir = project_dir / "docs"
    archive_dir = docs_dir / "archive"
    today_json_path = docs_dir / "today.json"
    script_txt_path = docs_dir / "briefing.txt"
    mp3_path = docs_dir / "briefing.mp3"
    timeline_path = docs_dir / "briefing_timeline.json"
    log_path = project_dir / "log.txt"

    if not today_json_path.exists():
        raise FileNotFoundError(f"找不到 {today_json_path}，請先執行 build_site.py")

    with today_json_path.open("r", encoding="utf-8") as f:
        today_data = json.load(f)

    date_str = str(today_data.get("date") or datetime.now(TW_TZ).strftime("%Y-%m-%d"))
    script_text, spoken_items = build_briefing_script_with_meta(today_data, top_n=TOP_N)
    with script_txt_path.open("w", encoding="utf-8") as f:
        f.write(script_text)

    success, audio_bytes, boundaries = synthesize_mp3(script_text, mp3_path, log_path)
    file_size = mp3_path.stat().st_size if success and mp3_path.exists() else 0

    timeline_payload: Optional[Dict[str, Any]] = None
    if success:
        total_duration_ms = measure_mp3_duration_ms(audio_bytes)
        generated_at_iso = datetime.now(TW_TZ).isoformat(timespec="seconds")
        timeline_payload = build_timeline_from_boundaries(
            date_str=date_str,
            generated_at_iso=generated_at_iso,
            total_duration_ms=total_duration_ms,
            spoken_items=spoken_items,
            boundary_events=boundaries,
        )
        if timeline_payload is not None:
            serialized = json.dumps(timeline_payload, ensure_ascii=False, indent=2)
            timeline_path.write_text(serialized, encoding="utf-8")
            archive_dir.mkdir(parents=True, exist_ok=True)
            (archive_dir / f"{date_str}.timeline.json").write_text(serialized, encoding="utf-8")
            prune_old_timeline_archives(archive_dir, date_str, ARCHIVE_RETENTION_DAYS)
            append_log(
                log_path,
                f"INFO | 時間對照表產生成功：{timeline_path.name}（總長 {total_duration_ms} ms，{len(timeline_payload['segments'])} 則）",
            )
        else:
            # 絕不留下舊版時間表配新版音檔，避免錯位亂捲
            if timeline_path.exists():
                timeline_path.unlink(missing_ok=True)
            append_log(
                log_path,
                f"WARN | 時間對照表建構不完整（預期 {len(spoken_items)} 則、標記 {len(boundaries)} 筆），已停用今日同步捲動並移除舊表",
            )

    return {
        "success": success,
        "voice": VOICE_NAME,
        "rate": VOICE_RATE,
        "top_n": TOP_N,
        "script_path": str(script_txt_path),
        "mp3_path": str(mp3_path),
        "mp3_size_bytes": file_size,
        "timeline_path": str(timeline_path) if timeline_payload is not None else None,
        "timeline": timeline_payload,
        "script_text": script_text,
    }


if __name__ == "__main__":
    result = generate_briefing_audio()
    print("=== 口語講稿內容（docs/briefing.txt）===")
    print(result["script_text"])
    print("\n=== 語音輸出結果 ===")
    if result["success"]:
        kb = result["mp3_size_bytes"] / 1024
        print(f"✅ 成功產生語音檔：{result['mp3_path']}（約 {kb:.1f} KB，語音：{result['voice']}，語速：{result['rate']}）")
        if result["timeline"]:
            tl = result["timeline"]
            print(f"✅ 成功產生時間對照表：{result['timeline_path']}（總長 {tl['totalDurationMs']} ms，{len(tl['segments'])} 則）")
        else:
            print("⚠️ 時間對照表未能產生（不影響 MP3 播放，App 將降級為一般播放）。")
    else:
        print("❌ edge-tts 語音合成失敗，請查看 log.txt 了解原因。")
        print("   常見原因：微軟免費語音服務暫時限流、無網路連線、或套件版本需更新。")
        print("   備案：仍可直接使用網頁清單與 docs/briefing.txt，或改用 gTTS / Windows 內建語音。")
