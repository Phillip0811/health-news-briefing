# -*- coding: utf-8 -*-
"""
每日健康新聞晨報 — 一鍵完整執行入口（run_all.py）
供本機每日手動一鍵執行，以及第 4 步 GitHub Actions 自動排程呼叫。

執行流程：
1. 抓取最新 24 小時健康新聞（fetch_news.py）
2. 進行關鍵字評分與 9 大科別推薦，產出 docs/today.json（build_site.py）
3. 產生口語講稿與語音簡報 docs/briefing.mp3（generate_audio.py）
4. 重新整理 docs/index.html，確保網頁頂部正確顯示語音播放器（build_site.py）
"""

import sys
from pathlib import Path

from backup_gdrive import backup_to_gdrive
from build_site import build_briefing_site
from fetch_news import fetch_all_news
from generate_audio import generate_briefing_audio
from learn_preferences import run_preference_learning

# 設定終端機輸出為 UTF-8，避免 Windows 顯示中文亂碼
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")


def main() -> None:
    project_dir = Path(__file__).resolve().parent

    print("【步驟 1/4】正在抓取各健康媒體 RSS 與串流...")
    fetch_summary = fetch_all_news(project_dir)
    print(f" -> 共取得過去 24 小時內 {fetch_summary['total_count']} 則不重複新聞。")

    print("【步驟 2/4】正在執行 3 日選題學習、話題評分與 12 大科別分類...")
    run_preference_learning(project_dir)
    site_payload = build_briefing_site(project_dir)
    print(f" -> 已產出 {site_payload['date']}（{site_payload['weekday']}）新聞資料。")

    print("【步驟 3/4】正在產生台灣中文語音簡報 mp3...")
    audio_result = generate_briefing_audio(project_dir)
    if audio_result["success"]:
        kb = audio_result["mp3_size_bytes"] / 1024
        print(f" -> 語音簡報已產出：{audio_result['mp3_path']}（{kb:.1f} KB）")
    else:
        print(" -> ⚠️ 語音簡報產出失敗（詳見 log.txt），網頁仍會正常更新。")

    print("【步驟 4/4】正在更新網頁與語音播放器狀態...")
    build_briefing_site(project_dir)

    print("【步驟 5/5】正在執行 Google Drive 雲端備份（若有設定）...")
    backup_to_gdrive(project_dir)
    print(" -> 全部完成！請開啟 docs/index.html 查看今日晨報。")


if __name__ == "__main__":
    main()
