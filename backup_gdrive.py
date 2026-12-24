# -*- coding: utf-8 -*-
"""
每日播報自動備份至 Google Drive（backup_gdrive.py）
功能說明：
1. 讀取環境變數 GDRIVE_WEBHOOK_URL（設定於 GitHub Secrets，不把密鑰寫進程式碼）。
2. 將當日產出的 docs/today.json、docs/briefing.txt 與 docs/briefing.mp3
   打包成 JSON 上傳到您的 Google Apps Script，存進 Google Drive「健人晨報備份/YYYY-MM-DD/」。
3. 若未設定網址或網路暫時異常，只會記到 log.txt，不會中斷每日晨報發布。
"""

import base64
import json
import os
import ssl
import sys
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

TW_TZ = timezone(timedelta(hours=8))


def append_log(log_path: Path, message: str) -> None:
    timestamp = datetime.now(TW_TZ).strftime("%Y-%m-%d %H:%M:%S")
    with log_path.open("a", encoding="utf-8") as f:
        f.write(f"[{timestamp}] {message}\n")


def backup_to_gdrive(base_dir: Optional[Path] = None) -> bool:
    project_dir = Path(base_dir) if base_dir else Path(__file__).resolve().parent
    log_path = project_dir / "log.txt"
    docs_dir = project_dir / "docs"
    webhook_url = os.environ.get("GDRIVE_WEBHOOK_URL", "").strip()

    if not webhook_url:
        print(" -> 未設定 GDRIVE_WEBHOOK_URL，略過雲端 Google Drive 備份。")
        return False

    today_json_path = docs_dir / "today.json"
    date_tag = datetime.now(TW_TZ).strftime("%Y-%m-%d")
    if today_json_path.exists():
        try:
            date_tag = json.loads(today_json_path.read_text(encoding="utf-8")).get("date", date_tag)
        except Exception:
            pass

    targets = [
        ("today.json", "application/json", docs_dir / "today.json"),
        ("briefing_timeline.json", "application/json", docs_dir / "briefing_timeline.json"),
        ("briefing.txt", "text/plain", docs_dir / "briefing.txt"),
        ("briefing.mp3", "audio/mpeg", docs_dir / "briefing.mp3"),
    ]

    files_payload: List[Dict[str, str]] = []
    for fname, mime, fpath in targets:
        if fpath.exists() and fpath.stat().st_size > 0:
            encoded = base64.b64encode(fpath.read_bytes()).decode("ascii")
            files_payload.append({"name": fname, "mimeType": mime, "base64": encoded})

    if not files_payload:
        append_log(log_path, "WARN | 沒有可備份至 Google Drive 的檔案。")
        return False

    body = json.dumps({"date": date_tag, "files": files_payload}, ensure_ascii=False).encode("utf-8")
    try:
        req = urllib.request.Request(
            webhook_url,
            data=body,
            headers={
                "Content-Type": "application/json; charset=utf-8",
                "User-Agent": "JianRenBriefing/1.0",
            },
            method="POST",
        )
        ctx = ssl.create_default_context()
        with urllib.request.urlopen(req, timeout=60, context=ctx) as resp:
            resp_text = resp.read().decode("utf-8", errors="ignore")
        append_log(log_path, f"INFO | Google Drive 備份成功（{date_tag}）：{resp_text[:120]}")
        print(f" -> Google Drive 備份完成（資料夾：{date_tag}）")
        return True
    except Exception as exc:
        append_log(log_path, f"WARN | Google Drive 備份失敗（不影響晨報）：{type(exc).__name__}: {exc}")
        print(f" -> ⚠️ Google Drive 備份失敗：{exc}")
        return False


if __name__ == "__main__":
    backup_to_gdrive()
