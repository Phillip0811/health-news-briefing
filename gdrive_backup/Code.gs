/**
 * 《健人晨報》Google Drive 雙向同步＆每日自動備份接收端（Google Apps Script）
 * 使用方式：
 * 1. 前往 https://script.google.com 新增一個專案
 * 2. 將本檔案程式碼完整貼上並儲存
 * 3. 點右上角「部署 → 新增部署作業 → 網頁應用程式」
 *    - 執行身分：我（您的 Google 帳號）
 *    - 誰可以存取：所有人（僅供有此專屬網址的裝置存取您的雲端硬碟）
 * 4. 複製產生的「網頁應用程式網址」，分別貼到：
 *    - 電腦網頁版「已選題庫 → 全自動雲端雙向同步」
 *    - 手機 App「設定 → Google Drive 雙向同步＆每日備份」
 *    - （選用）GitHub Secrets（GDRIVE_WEBHOOK_URL）
 */
var ROOT_FOLDER_NAME = "健人晨報備份";
var TOPIC_SYNC_FILENAME = "健人晨報_雲端題庫同步.json";
var TOMBSTONE_RETENTION_MS = 30 * 24 * 60 * 60 * 1000;
var TOPIC_RETENTION_MS = 365 * 24 * 60 * 60 * 1000;

function isTopicExpiredOverOneYear_(rec, nowMs) {
  if (!rec || rec.deleted) return false;
  var ts = Number(rec.savedAtMs || 0);
  if (!ts && rec.savedDate) {
    var parsed = Date.parse(rec.savedDate + "T00:00:00+08:00");
    if (!isNaN(parsed) && parsed > 0) ts = parsed;
  }
  return ts > 0 && (nowMs - ts) > TOPIC_RETENTION_MS;
}

function doGet(e) {
  try {
    var nowMs = new Date().getTime();
    var rootFolder = getOrCreateFolder_(DriveApp.getRootFolder(), ROOT_FOLDER_NAME);
    var state = loadTopicSyncState_(rootFolder);
    var cleaned = {};
    var topics = state.topics || {};
    for (var k in topics) {
      if (Object.prototype.hasOwnProperty.call(topics, k) && topics[k] && !isTopicExpiredOverOneYear_(topics[k], nowMs)) {
        cleaned[k] = topics[k];
      }
    }
    return jsonResponse_({
      ok: true,
      service: "健人晨報雲端雙向同步",
      updatedAtMs: state.updatedAtMs || 0,
      count: countActiveTopics_(cleaned),
      topics: cleaned
    });
  } catch (err) {
    return jsonResponse_({ ok: false, error: String(err) });
  }
}

function doPost(e) {
  try {
    var rawBody = (e && e.postData && e.postData.contents) ? e.postData.contents : "{}";
    var payload = JSON.parse(rawBody);

    if (payload && payload.action === "sync_topics") {
      return handleTopicSync_(payload);
    }

    // 每日晨報＆語音檔案備份模式（向下相容）
    var dateFolderName = (payload && payload.date) || Utilities.formatDate(new Date(), "Asia/Taipei", "yyyy-MM-dd");
    var rootFolder = getOrCreateFolder_(DriveApp.getRootFolder(), ROOT_FOLDER_NAME);
    var dateFolder = getOrCreateFolder_(rootFolder, dateFolderName);

    var files = (payload && payload.files) || [];
    var savedNames = [];

    for (var i = 0; i < files.length; i++) {
      var f = files[i];
      if (!f || !f.name || !f.base64) continue;

      var bytes = Utilities.base64Decode(f.base64);
      var blob = Utilities.newBlob(bytes, f.mimeType || "application/octet-stream", f.name);

      var existing = dateFolder.getFilesByName(f.name);
      while (existing.hasNext()) {
        existing.next().setTrashed(true);
      }
      dateFolder.createFile(blob);
      savedNames.push(f.name);
    }

    return jsonResponse_({ ok: true, date: dateFolderName, saved: savedNames });
  } catch (err) {
    return jsonResponse_({ ok: false, error: String(err) });
  }
}

function handleTopicSync_(payload) {
  var lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    var nowMs = new Date().getTime();
    var rootFolder = getOrCreateFolder_(DriveApp.getRootFolder(), ROOT_FOLDER_NAME);
    var state = loadTopicSyncState_(rootFolder);
    var merged = {};

    // 先複製雲端既有資料
    var cloudTopics = state.topics || {};
    for (var k in cloudTopics) {
      if (Object.prototype.hasOwnProperty.call(cloudTopics, k) && cloudTopics[k]) {
        merged[k] = cloudTopics[k];
      }
    }

    // 依最後更新時間（LWW）合併來自電腦網頁或手機 App 的選題資料
    var incomingTopics = (payload && payload.topics) || {};
    for (var link in incomingTopics) {
      if (!Object.prototype.hasOwnProperty.call(incomingTopics, link)) continue;
      var inc = incomingTopics[link];
      if (!inc || typeof inc !== "object") continue;

      var cur = merged[link];
      var incTs = Number(inc.updatedAtMs || inc.savedAtMs || 0);
      var curTs = cur ? Number(cur.updatedAtMs || cur.savedAtMs || 0) : -1;

      if (!cur || incTs >= curTs) {
        var winner = copyObj_(inc);
        winner.link = link;
        winner.updatedAtMs = incTs;
        // 若勝出方為有效收錄但未填寫備註，保留舊有效紀錄中的非空白備註（避免 App 改科別清掉網頁備註）
        if (!winner.deleted && (!winner.note || String(winner.note).trim() === "") && cur && !cur.deleted && cur.note) {
          winner.note = cur.note;
        }
        merged[link] = winner;
      } else if (!cur.deleted && (!cur.note || String(cur.note).trim() === "") && !inc.deleted && inc.note) {
        cur.note = inc.note;
      }
    }

    // 清理超過 30 天的刪除標記，以及超過 1 年（365 天）的舊收藏新聞
    var cleaned = {};
    for (var mLink in merged) {
      if (!Object.prototype.hasOwnProperty.call(merged, mLink)) continue;
      var rec = merged[mLink];
      var recTs = Number(rec.updatedAtMs || rec.savedAtMs || 0);
      if (rec.deleted && recTs > 0 && (nowMs - recTs) > TOMBSTONE_RETENTION_MS) {
        continue;
      }
      if (isTopicExpiredOverOneYear_(rec, nowMs)) {
        continue;
      }
      cleaned[mLink] = rec;
    }

    var newState = {
      version: 1,
      updatedAtMs: nowMs,
      topics: cleaned
    };
    saveTopicSyncState_(rootFolder, newState);

    return jsonResponse_({
      ok: true,
      syncedAtMs: nowMs,
      count: countActiveTopics_(cleaned),
      topics: cleaned
    });
  } finally {
    lock.releaseLock();
  }
}

function loadTopicSyncState_(rootFolder) {
  var it = rootFolder.getFilesByName(TOPIC_SYNC_FILENAME);
  if (!it.hasNext()) {
    return { version: 1, updatedAtMs: 0, topics: {} };
  }
  try {
    var content = it.next().getBlob().getDataAsString("UTF-8");
    var parsed = JSON.parse(content || "{}");
    if (!parsed.topics || typeof parsed.topics !== "object") {
      parsed.topics = {};
    }
    return parsed;
  } catch (e) {
    return { version: 1, updatedAtMs: 0, topics: {} };
  }
}

function saveTopicSyncState_(rootFolder, stateObj) {
  var jsonStr = JSON.stringify(stateObj, null, 2);
  var it = rootFolder.getFilesByName(TOPIC_SYNC_FILENAME);
  if (it.hasNext()) {
    var file = it.next();
    file.setContent(jsonStr);
    // 若先前意外重複產生同名檔案，只保留第一份，其餘移至垃圾桶
    while (it.hasNext()) {
      it.next().setTrashed(true);
    }
  } else {
    rootFolder.createFile(TOPIC_SYNC_FILENAME, jsonStr, MimeType.PLAIN_TEXT);
  }
}

function countActiveTopics_(topicsMap) {
  var count = 0;
  for (var k in topicsMap) {
    if (Object.prototype.hasOwnProperty.call(topicsMap, k) && topicsMap[k] && !topicsMap[k].deleted) {
      count += 1;
    }
  }
  return count;
}

function copyObj_(obj) {
  var out = {};
  for (var k in obj) {
    if (Object.prototype.hasOwnProperty.call(obj, k)) {
      out[k] = obj[k];
    }
  }
  return out;
}

function jsonResponse_(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

function getOrCreateFolder_(parent, name) {
  var it = parent.getFoldersByName(name);
  if (it.hasNext()) return it.next();
  return parent.createFolder(name);
}
