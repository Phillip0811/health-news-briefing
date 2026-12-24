# 《健康2.0》每日健康新聞晨報 MVP

專為電視健康節目製作團隊打造的自動化選題工具：每天清晨自動抓取台灣、中國、影劇健康精選與國際醫學新知，依「真人病例、視覺警訊、反常識禁忌、當令節氣食譜」評選 1–5 星題材價值，並產出深色手機版網頁、JSON 資料介面與台灣繁體中文語音簡報（MP3）。

---

## 一、檔案結構說明

| 檔案／資料夾 | 用途說明 |
| :--- | :--- |
| `sources.yml` | 新聞來源清單（台灣 7 ＋ 影劇健康 3 ＋ 中國 4 ＋ 國際 2，共 16 個），可隨時開關或增刪 |
| `keywords.yml` | 評分關鍵字、純學術 3 星封頂規則、藥廠通稿完全排除清單（`exclude_keywords`） |
| `departments.yml` | 8 大民眾直覺醫療科別與自動推薦關鍵字 |
| `fetch_news.py` | 第 1 步：抓取過去 24 小時新聞、娛樂版健康過濾、簡轉繁與英翻中並陳 |
| `build_site.py` | 第 2 步：跨媒體同事件去重擇優、跨日後續發展偵測、話題評分、節氣天氣與網頁輸出 |
| `generate_audio.py` | 第 3 步：產生含節氣與台北天氣的口語講稿（前 45 則、語速 `+8%`）與 `docs/briefing.mp3` |
| `run_all.py` | 一鍵完整執行入口（依序執行上述三步驟） |
| `docs/index.html` | GitHub Pages 晨報網頁（亮／暗兩色、語音播放、依科別收選題並匯出 Excel），每天自動產生，請勿手改 |
| `web/` | 網頁介面原始碼（React＋anime.js） |
| `templates/index.html` | 由 `web/` 打包出的版型，`build_site.py` 每天把當日資料填進去，請勿手改 |
| `docs/today.json` | 每日完整結構化資料（供 Android App 直接讀取） |
| `docs/briefing.mp3` | 每日語音簡報檔 |
| `docs/briefing.txt` | 每日語音講稿文字檔 |
| `.github/workflows/daily_briefing.yml` | GitHub Actions 每天台灣時間 05:40 排程觸發（UTC `40 21 * * *`，補償排隊延遲後約 06:15 前後完成）＋手動按鈕 |
| `.github/workflows/keepalive.yml` | 每月 1 號保活心跳，防止超過 60 天無活動被停用排程 |

---

## 二、如何自己調整設定（不用懂程式）

1. **增減新聞來源**：打開 `sources.yml`，把不想抓的來源 `enabled: true` 改成 `false`。
2. **新增拒看的藥廠通稿／關鍵字**：打開 `keywords.yml`，在最上方的 `exclude_keywords` 清單多加一行詞彙即可完全剔除。
3. **更換語音聲音或調整則數**：打開 `generate_audio.py` 最上方：
   - 女聲自然：`zh-TW-HsiaoChenNeural`（預設）
   - 男聲沉穩：`zh-TW-YunJheNeural`
   - 語速：`VOICE_RATE = "+8%"`
   - 則數：`TOP_N = 45`

4. **修改網頁介面**（需要 Node.js 22 以上）：改 `web/src/` 裡的檔案，再執行下面指令並提交 `templates/index.html`。每日自動排程不需要 Node.js。
   ```bash
   cd web && npm ci && npm run build
   ```

---

## 三、出錯時怎麼辦？（排查清單）

### 1. 早上打開網頁發現沒有更新
- **檢查排程是否正常**：打開您的 GitHub 網頁 → 點上方 **「Actions」** 分頁 → 看最新一次執行是綠色勾勾 ✅ 還是紅色叉叉 ❌。
- **手動補跑**：在 **Actions** → 左側點 **「每日健康新聞晨報」** → 右側點 **「Run workflow」** → 再按一次綠色的 **「Run workflow」**，等約 1–2 分鐘就會立刻更新完成。
- **注意 GitHub 排程延遲**：GitHub 免費自動排程在清晨尖峰常有 20–40 分鐘排隊延遲；本專案已提前至台灣時間 05:40 排程觸發，預期約 06:15 前後產出完成（實際時間以當日 Actions 記錄為準）。

### 2. 某個媒體的新聞突然抓不到
- 本程式設計為「單一來源失敗不影響其他來源」，您可以打開專案裡的 `log.txt` 查看哪個來源出現 `ERROR`。
- 若該媒體長期改版失效，請打開 `sources.yml` 將該來源的 `enabled: true` 改成 `false`。

### 3. 網頁看得到新聞，但上方沒有語音播放器（`briefing.mp3` 失敗）
- 常見原因為微軟免費語音服務 `edge-tts` 暫時限流或改版，請查看 `log.txt` 最後幾行。
- **立即備案**：網頁與所有新聞清單仍可正常閱讀與選題；講稿文字也已存於 `docs/briefing.txt`，可用手機內建朗讀功能直接聽。
- **修復方法**：若因 `edge-tts` 舊版協定失效，在電腦或 GitHub Actions 把 `edge-tts` 更新到最新版即可（`pip install -U edge-tts`）。

### 4. GitHub Actions 出現權限錯誤（`Permission denied` / 無法 `git push`）
- 到 GitHub 專案頁面的 **Settings → Actions → General**，拉到最下面 **Workflow permissions**，確認勾選 **「Read and write permissions」**，按下 **Save**。

### 5. 電腦上執行 `git` 或 `python` 顯示「無法辨識」
- 請把執行程式的終端機或編輯器關掉重開（讓新安裝的系統路徑生效），再重新執行即可。

### 6. 在「已選題庫」勾選的資料不見了？
- 勾選資料存在您**當下使用的瀏覽器**（例如手機 Chrome 或電腦 Edge），換台裝置不會自動同步。
- 建議每次選題結束後，在「📁 已選題庫（8大科別）」分頁點一下 **「📊 匯出 Excel (CSV)」** 存檔，或使用 **「💾 備份 JSON」** 傳到手機／電腦匯入合併。
