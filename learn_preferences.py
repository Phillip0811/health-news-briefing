# -*- coding: utf-8 -*-
"""
選題偏好自動學習模組（learn_preferences.py）
功能說明：
1. 每 3 日從使用者設定的 Google Drive 同步題庫（GDRIVE_WEBHOOK_URL，或本機快照）讀取「已選題庫」。
2. 分析這些被選中做節目的新聞為何入選（命中的黃金題材分類、12 大科別、真人案例情境、常選關鍵字與備註線索）。
3. 將學到的偏好加權排入「下週（下週一起）」評分參考（pending_weights -> active_weights），
   在維持醫藥正確與排除黑名單的前提下，讓下週晨報自動優先推播更合製作人胃口的好題材！
"""

import json
import os
import re
import ssl
import sys
import urllib.request
from collections import Counter
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

import yaml

# 設定終端機輸出為 UTF-8
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

# 台灣時區 (UTC+8)
TW_TZ = timezone(timedelta(hours=8))

# 學習分析週期：每 3 天重新分析一次已選題庫
ANALYSIS_INTERVAL_DAYS = 3

# 停用字過濾（避免把「健康」「醫師」「這招」等極常見詞誤學為個人偏好）
LEARN_STOPWORDS = {
    "健康", "醫師", "醫生", "專家", "研究", "發現", "最新", "台灣", "中國",
    "日本", "香港", "報導", "新聞", "注意", "小心", "關鍵", "原來", "竟然",
    "方法", "原因", "症狀", "警訊", "習慣", "每天", "時間", "這樣", "不要",
    "千萬", "自己", "身體", "生活", "飲食", "食物", "問題", "可能", "導致",
    "風險", "治療", "改善", "預防", "怎麼", "什麼", "為何", "這些", "這個",
    "他們", "大家", "網友", "分享", "公開", "曝光", "揭密", "提醒", "警告",
}


def append_log(log_path: Path, message: str) -> None:
    """將學習紀錄寫入 log.txt（附帶台灣時間）。"""
    timestamp = datetime.now(TW_TZ).strftime("%Y-%m-%d %H:%M:%S")
    with log_path.open("a", encoding="utf-8") as f:
        f.write(f"[{timestamp}] {message}\n")


def _has_real_case(text: str) -> bool:
    """偵測是否具備「真人案例＋日常情境」（與 build_site.py 同步）。"""
    if not text:
        return False
    if re.search(
        r"(?:\d+\s*歲|\d+\s*多歲|[一二三四五六七八九\d]+旬)\s*(?:男|女|少女|少年|老翁|老婦|婦人|婦|翁|阿伯|阿嬤|阿公|男童|女童|童|司機|上班族|病患|患者|男大生|女大生|醫|男子|女子|孩子)",
        text,
    ):
        return True
    if re.search(r"(?:夫妻|夫婦).{0,16}(?:罹癌|確診|癌症|住院|離世)", text):
        return True
    if re.search(r"(?:她|他).{0,18}(?:竟是|一驗|一照|切片|確診|住院|失明|離世)", text):
        return True
    cues = (
        "連開", "起床驚見", "坐沙發", "打羽球", "胃鏡", "大腸鏡",
        "拔罐", "筷子掉", "爬樓梯喘", "爬兩層樓", "半夜癢",
    )
    return any(c in text for c in cues)


def _fetch_cloud_saved_topics(webhook_url: str, log_path: Path) -> List[Dict[str, Any]]:
    """從 Google Apps Script Web App 網址（doGet）讀取目前雲端已選題庫。"""
    if not webhook_url or not webhook_url.startswith("http"):
        return []
    try:
        req = urllib.request.Request(
            webhook_url,
            headers={"User-Agent": "HealthBriefingLearner/1.0"},
        )
        ctx = ssl.create_default_context()
        with urllib.request.urlopen(req, timeout=15, context=ctx) as resp:
            raw = resp.read().decode("utf-8", errors="ignore")
        data = json.loads(raw)
        if not isinstance(data, dict) or not data.get("ok"):
            return []
        topics_obj = data.get("topics") or {}
        if isinstance(topics_obj, dict):
            return [
                v for v in topics_obj.values()
                if isinstance(v, dict) and not v.get("deleted") and (v.get("titleZh") or v.get("titleOriginal"))
            ]
        return []
    except Exception as exc:
        append_log(log_path, f"WARN | 選題學習讀取雲端題庫失敗（略過）：{type(exc).__name__}: {exc}")
        return []


def _load_local_snapshot_topics(snapshot_path: Path) -> List[Dict[str, Any]]:
    """讀取選用的本機題庫快照（供離線測試或手動匯出快照使用）。"""
    if not snapshot_path.exists():
        return []
    try:
        data = json.loads(snapshot_path.read_text(encoding="utf-8"))
        if isinstance(data, list):
            return [x for x in data if isinstance(x, dict) and not x.get("deleted")]
        if isinstance(data, dict):
            topics_obj = data.get("topics") or data.get("savedTopics") or data
            if isinstance(topics_obj, list):
                return [x for x in topics_obj if isinstance(x, dict) and not x.get("deleted")]
            if isinstance(topics_obj, dict):
                return [v for v in topics_obj.values() if isinstance(v, dict) and not v.get("deleted")]
    except Exception:
        pass
    return []


def _extract_chinese_terms(text: str) -> List[str]:
    """從標題與備註抽取 2～4 字有意義的中文健康詞彙。"""
    if not text:
        return []
    terms: List[str] = []
    for seg in re.findall(r"[\u4e00-\u9fff]{2,}", text):
        if 2 <= len(seg) <= 4 and seg not in LEARN_STOPWORDS:
            terms.append(seg)
        elif len(seg) > 4:
            # 對較長中文片段取滑動 2 字與 3 字詞
            for n in (2, 3):
                for i in range(len(seg) - n + 1):
                    sub = seg[i : i + n]
                    if sub not in LEARN_STOPWORDS:
                        terms.append(sub)
    return terms


def analyze_topics_to_weights(
    topics: List[Dict[str, Any]],
    kw_config: Dict[str, Any],
    dept_config: Dict[str, Any],
    effective_from: str,
) -> Dict[str, Any]:
    """
    分析使用者留下做節目的已選題庫，找出入選原因與偏好特徵，
    轉換為柔和且有上限的評分加權（供下週選題使用）。
    """
    total = len(topics)
    cat_counter: Counter = Counter()
    dept_counter: Counter = Counter()
    kw_counter: Counter = Counter()
    term_counter: Counter = Counter()
    src_counter: Counter = Counter()
    real_case_hits = 0

    categories = kw_config.get("categories", [])
    dept_map = {
        int(d["id"]): str(d["name"])
        for d in dept_config.get("departments", [])
        if "id" in d and "name" in d
    }

    for item in topics:
        title_zh = str(item.get("titleZh") or item.get("title") or "").strip()
        title_orig = str(item.get("titleOriginal") or item.get("titleOrig") or "").strip()
        note = str(item.get("note") or "").strip()
        combined = f"{title_zh} {title_orig} {note}".lower()

        if _has_real_case(f"{title_zh} {note}"):
            real_case_hits += 1

        # 統計命中的選題價值分類與關鍵字
        for cat in categories:
            cat_name = str(cat.get("name", ""))
            matched_in_cat = False
            for kw in cat.get("keywords", []):
                kw_str = str(kw).strip()
                if kw_str and kw_str.lower() in combined:
                    kw_counter[kw_str] += 1
                    matched_in_cat = True
            if matched_in_cat and cat_name:
                cat_counter[cat_name] += 1

        # 統計使用者實際歸類的醫療科別
        dept_name = str(item.get("deptName") or "").strip()
        try:
            dept_id = int(item.get("deptId") or 0)
        except (TypeError, ValueError):
            dept_id = 0
        resolved_dept = dept_name or dept_map.get(dept_id, "")
        if resolved_dept:
            dept_counter[resolved_dept] += 1

        # 統計媒體來源（僅取主媒體名）
        src = str(item.get("source") or "").strip().split("・")[0].strip()
        if src:
            src_counter[src] += 1

        # 統計高頻詞彙（標題與備註）
        for term in set(_extract_chinese_terms(f"{title_zh} {note}")):
            term_counter[term] += 1

    # 計算柔和且有上限的加權值
    category_boosts: Dict[str, float] = {}
    if cat_counter:
        max_cat = max(cat_counter.values())
        for name, cnt in cat_counter.most_common(6):
            ratio = cnt / max(1, max_cat)
            category_boosts[name] = round(0.4 + 0.8 * ratio, 2)  # 最高 +1.2

    department_boosts: Dict[str, float] = {}
    if dept_counter:
        max_dept = max(dept_counter.values())
        for dname, cnt in dept_counter.most_common(5):
            ratio = cnt / max(1, max_dept)
            department_boosts[dname] = round(0.3 + 0.7 * ratio, 2)  # 最高 +1.0

    # 合併關鍵字與高頻詞作為推薦關鍵字加權
    merged_kws: Counter = Counter()
    for k, c in kw_counter.items():
        merged_kws[k] += c * 2
    for t, c in term_counter.items():
        if c >= 2 or total <= 3:
            merged_kws[t] += c

    keyword_boosts: Dict[str, float] = {}
    if merged_kws:
        max_kw = max(merged_kws.values())
        for kw, score_cnt in merged_kws.most_common(20):
            ratio = score_cnt / max(1, max_kw)
            keyword_boosts[kw] = round(0.25 + 0.55 * ratio, 2)  # 最高 +0.8

    source_boosts: Dict[str, float] = {}
    if src_counter:
        max_src = max(src_counter.values())
        for src_name, cnt in src_counter.most_common(6):
            if cnt >= 2 or total <= 5:
                ratio = cnt / max(1, max_src)
                source_boosts[src_name] = round(0.2 + 0.3 * ratio, 2)  # 最高 +0.5

    real_case_boost = 0.6 if total > 0 and (real_case_hits / total) >= 0.2 else 0.0

    # 產出人類可讀的入選原因總結
    reasons: List[str] = []
    if cat_counter:
        top_cats_str = "、".join(f"「{k}」({v}則)" for k, v in cat_counter.most_common(3))
        reasons.append(f"最吸引您的題材類型：{top_cats_str}")
    if dept_counter:
        top_depts_str = "、".join(f"{k}({v}則)" for k, v in dept_counter.most_common(3))
        reasons.append(f"最常收錄的醫療科別：{top_depts_str}")
    if real_case_boost > 0:
        reasons.append(f"偏好「真人案例＋生活情境」敘事（佔比 {round(real_case_hits * 100 / total)}%）")
    if keyword_boosts:
        top_kws = "、".join(list(keyword_boosts.keys())[:8])
        reasons.append(f"高頻關注關鍵字：{top_kws}")
    if source_boosts:
        top_srcs = "、".join(list(source_boosts.keys())[:4])
        reasons.append(f"偏愛媒體來源：{top_srcs}")

    summary = (
        f"已分析 {total} 則您留下做節目的已選題庫；"
        f"以下偏好加權將於下週（{effective_from} 起）正式套用至每日晨報評分。"
    )

    return {
        "effective_from": effective_from,
        "analyzed_count": total,
        "category_boosts": category_boosts,
        "department_boosts": department_boosts,
        "keyword_boosts": keyword_boosts,
        "source_boosts": source_boosts,
        "real_case_boost": real_case_boost,
        "top_reasons": reasons,
        "analysis_summary": summary,
    }


def run_preference_learning(base_dir: Optional[Path] = None, force: bool = False) -> Dict[str, Any]:
    """
    執行選題學習主流程：
    1. 檢查是否有待生效的「下週權重」（pending_weights），若已到生效日則切換為 active_weights。
    2. 每 3 日分析一次「已選題庫」，算出最新入選原因並排入下週（下週一）生效。
    """
    project_dir = Path(base_dir) if base_dir else Path(__file__).resolve().parent
    data_dir = project_dir / "data"
    data_dir.mkdir(parents=True, exist_ok=True)
    pref_path = data_dir / "learned_preferences.json"
    snapshot_path = data_dir / "saved_topics_snapshot.json"
    kw_path = project_dir / "keywords.yml"
    dept_path = project_dir / "departments.yml"
    log_path = project_dir / "log.txt"

    now_tw = datetime.now(TW_TZ)
    today_str = now_tw.strftime("%Y-%m-%d")

    state: Dict[str, Any] = {
        "version": 1,
        "last_analyzed_at": None,
        "last_analyzed_date": "",
        "next_analysis_date": "",
        "analyzed_count": 0,
        "active_weights": None,
        "pending_weights": None,
    }
    if pref_path.exists():
        try:
            loaded = json.loads(pref_path.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                state.update(loaded)
        except Exception:
            pass

    # 步驟 A：檢查待生效權重是否已進入「下週生效日」
    pending = state.get("pending_weights")
    if isinstance(pending, dict):
        eff_from = str(pending.get("effective_from") or "")
        if eff_from and today_str >= eff_from:
            state["active_weights"] = pending
            state["pending_weights"] = None
            append_log(log_path, f"INFO | 選題學習偏好已於本週生效（來自 {eff_from} 排程）。")

    # 步驟 B：判斷是否已滿 3 日需重新分析已選題庫
    need_analyze = force or not state.get("last_analyzed_at")
    if not need_analyze and state.get("last_analyzed_at"):
        try:
            last_dt = datetime.fromisoformat(str(state["last_analyzed_at"]))
            if (now_tw - last_dt) >= timedelta(days=ANALYSIS_INTERVAL_DAYS):
                need_analyze = True
        except ValueError:
            need_analyze = True

    if need_analyze:
        webhook_url = os.environ.get("GDRIVE_WEBHOOK_URL", "").strip()
        topics = _fetch_cloud_saved_topics(webhook_url, log_path)
        if not topics:
            topics = _load_local_snapshot_topics(snapshot_path)

        if topics:
            with kw_path.open("r", encoding="utf-8") as f:
                kw_config = yaml.safe_load(f) or {}
            with dept_path.open("r", encoding="utf-8") as f:
                dept_config = yaml.safe_load(f) or {}

            # 計算「下週一」日期作為新權重生效日
            days_until_next_monday = 7 - now_tw.weekday()
            next_monday = (now_tw.date() + timedelta(days=days_until_next_monday)).isoformat()
            next_check_date = (now_tw.date() + timedelta(days=ANALYSIS_INTERVAL_DAYS)).isoformat()

            learned = analyze_topics_to_weights(topics, kw_config, dept_config, effective_from=next_monday)
            state["pending_weights"] = learned
            state["last_analyzed_at"] = now_tw.isoformat()
            state["last_analyzed_date"] = today_str
            state["next_analysis_date"] = next_check_date
            state["analyzed_count"] = learned["analyzed_count"]

            append_log(
                log_path,
                f"INFO | 每3日選題學習分析完成：共分析 {learned['analyzed_count']} 則，預計下週 ({next_monday}) 套用。",
            )
        else:
            # 尚未連線雲端或題庫尚無資料時，保留狀態說明，不阻斷排程
            if not state.get("status_note"):
                state["status_note"] = (
                    "每 3 日自動分析已選題庫功能已就緒；待設定雲端同步網址並收錄選題後，"
                    "系統將自動分析入選原因並於下週套用評分參考。"
                )

    pref_path.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8")
    return state


def get_preference_insights(pref_state: Optional[Dict[str, Any]], today_str: str) -> Dict[str, Any]:
    """整理供前端網頁與 Android App 顯示的選題學習洞察摘要。"""
    if not isinstance(pref_state, dict):
        return {"enabled": False}

    active = pref_state.get("active_weights")
    pending = pref_state.get("pending_weights")
    source_block = active if isinstance(active, dict) else (pending if isinstance(pending, dict) else None)

    if source_block is None:
        return {
            "enabled": False,
            "last_analyzed_date": pref_state.get("last_analyzed_date", ""),
            "next_analysis_date": pref_state.get("next_analysis_date", ""),
            "analyzed_count": int(pref_state.get("analyzed_count", 0)),
            "top_reasons": [],
            "summary": pref_state.get(
                "status_note",
                "每 3 日自動分析已選題庫功能已就緒，待收錄選題後將產出入選原因分析。",
            ),
        }

    return {
        "enabled": True,
        "last_analyzed_date": pref_state.get("last_analyzed_date", ""),
        "next_analysis_date": pref_state.get("next_analysis_date", ""),
        "active_from": str(active.get("effective_from", "")) if isinstance(active, dict) else "",
        "pending_from": str(pending.get("effective_from", "")) if isinstance(pending, dict) else "",
        "analyzed_count": int(source_block.get("analyzed_count", pref_state.get("analyzed_count", 0))),
        "top_reasons": list(source_block.get("top_reasons", [])),
        "summary": str(source_block.get("analysis_summary", "")),
    }


if __name__ == "__main__":
    result = run_preference_learning()
    print("=== 每 3 日選題學習執行結果 ===")
    insights = get_preference_insights(result, datetime.now(TW_TZ).strftime("%Y-%m-%d"))
    print(json.dumps(insights, ensure_ascii=False, indent=2))
