# -*- coding: utf-8 -*-
"""
第 3 步：產生語音簡報（generate_audio.py）
功能說明：
1. 讀取 docs/today.json（由第 2 步產生）。
2. 產生冷靜、專業、口語化的繁體中文晨報講稿，輸出文字檔 docs/briefing.txt：
   - 開場：製作人早安，今天是 x 年 x 月 x 日，星期 x，節氣是 xx，天氣預報 xx。
   - 中段：播報題材價值最高的前 45 則「來源＋標題」（若有跨日後續進展會特別提示；絕不念網址）
   - 結尾：一句專業收尾
3. 使用 edge-tts（微軟台灣中文語音，語速 +8%）產生 docs/briefing.mp3。
4. 若 edge-tts 連線失敗，會記錄錯誤到 log.txt 並提供備案說明，不中斷整體流程。
"""

import asyncio
import json
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, Optional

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
TOP_N = 45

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


def build_briefing_script(today_data: Dict[str, Any], top_n: int = TOP_N) -> str:
    """依 docs/today.json 內容組合冷靜專業的晨報口語講稿。"""
    spoken_date = format_spoken_date(today_data.get("date", ""))
    weekday = today_data.get("weekday", "")
    solar_term_spoken = (today_data.get("solar_term_spoken") or "").strip()
    solar_term = (today_data.get("solar_term") or "").strip()
    weather_summary = (today_data.get("weather_summary") or "").strip()
    total_count = int(today_data.get("total_count", 0))
    articles = today_data.get("articles", [])[:top_n]

    opening_parts = [f"製作人早安，今天是 {spoken_date}，{weekday}"]
    if solar_term_spoken:
        opening_parts.append(solar_term_spoken)
    elif solar_term:
        opening_parts.append(f"節氣是{solar_term}")
    if weather_summary:
        opening_parts.append(f"天氣預報{weather_summary}")

    opening = "，".join(opening_parts) + "。"
    intro = f"過去 24 小時共為您彙整 {total_count} 則健康新聞，以下為您播報題材價值最高的前 {len(articles)} 則重點。"

    lines = [opening + intro]

    for idx, item in enumerate(articles, start=1):
        source = clean_for_speech(item.get("source", "健康媒體"))
        # 優先使用繁體中文標題（英文新聞也會念出翻譯後的中文標題）
        title = clean_for_speech(item.get("title_zh") or item.get("title") or "")
        if not title:
            continue
        end_punct = "" if title.endswith(("。", "！", "？", "!", "?")) else "。"
        if item.get("is_followup"):
            lines.append(f"第 {idx} 則，追蹤最新後續發展，來自 {source}：{title}{end_punct}")
        else:
            lines.append(f"第 {idx} 則，來自 {source}：{title}{end_punct}")

    lines.append("以上是今天的健康新聞晨報，完整清單與科別篩選已整理在網頁中，祝您選題順利。")
    return "\n".join(lines)


async def _run_edge_tts(script_text: str, output_path: Path, voice: str, rate: str) -> None:
    """非同步呼叫 edge-tts 合成語音並儲存為 MP3。"""
    communicate = edge_tts.Communicate(script_text, voice=voice, rate=rate)
    await communicate.save(str(output_path))


def synthesize_mp3(
    script_text: str,
    output_path: Path,
    log_path: Path,
    voice: str = VOICE_NAME,
    rate: str = VOICE_RATE,
    max_retries: int = 2,
) -> bool:
    """
    將講稿合成為 MP3，失敗時最多重試 2 次；
    若仍失敗則將原因寫入 log.txt 並回傳 False（不中斷整體流程）。
    """
    last_error: Optional[Exception] = None
    for attempt in range(1, max_retries + 1):
        try:
            asyncio.run(_run_edge_tts(script_text, output_path, voice, rate))
            if output_path.exists() and output_path.stat().st_size > 0:
                append_log(
                    log_path,
                    f"INFO | 語音簡報產生成功：{output_path.name}（{output_path.stat().st_size} bytes，語速 {rate}）",
                )
                return True
            raise RuntimeError("產出的 MP3 檔案大小為 0 bytes")
        except Exception as exc:
            last_error = exc
            append_log(
                log_path,
                f"WARN | edge-tts 第 {attempt} 次嘗試失敗：{type(exc).__name__}: {exc}",
            )

    err_msg = f"ERROR | edge-tts 語音合成失敗：{type(last_error).__name__}: {last_error}"
    append_log(log_path, err_msg)
    return False


def generate_briefing_audio(base_dir: Optional[Path] = None) -> Dict[str, Any]:
    """讀取 docs/today.json，產生 docs/briefing.txt 與 docs/briefing.mp3。"""
    project_dir = Path(base_dir) if base_dir else Path(__file__).resolve().parent
    docs_dir = project_dir / "docs"
    today_json_path = docs_dir / "today.json"
    script_txt_path = docs_dir / "briefing.txt"
    mp3_path = docs_dir / "briefing.mp3"
    log_path = project_dir / "log.txt"

    if not today_json_path.exists():
        raise FileNotFoundError(f"找不到 {today_json_path}，請先執行 build_site.py")

    with today_json_path.open("r", encoding="utf-8") as f:
        today_data = json.load(f)

    script_text = build_briefing_script(today_data, top_n=TOP_N)
    with script_txt_path.open("w", encoding="utf-8") as f:
        f.write(script_text)

    success = synthesize_mp3(script_text, mp3_path, log_path)
    file_size = mp3_path.stat().st_size if success and mp3_path.exists() else 0

    return {
        "success": success,
        "voice": VOICE_NAME,
        "rate": VOICE_RATE,
        "top_n": TOP_N,
        "script_path": str(script_txt_path),
        "mp3_path": str(mp3_path),
        "mp3_size_bytes": file_size,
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
    else:
        print("❌ edge-tts 語音合成失敗，請查看 log.txt 了解原因。")
        print("   常見原因：微軟免費語音服務暫時限流、無網路連線、或套件版本需更新。")
        print("   備案：仍可直接使用網頁清單與 docs/briefing.txt，或改用 gTTS / Windows 內建語音。")
