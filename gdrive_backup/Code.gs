/**
 * 《健人晨報》Google Drive 自動備份接收端（Google Apps Script）
 * 使用方式：
 * 1. 前往 https://script.google.com 新增一個專案
 * 2. 將本檔案程式碼完整貼上並儲存
 * 3. 點右上角「部署 → 新增部署作業 → 網頁應用程式」
 *    - 執行身分：我（您的 Google 帳號）
 *    - 誰可以存取：所有人（僅供有此專屬網址的裝置上傳備份至您的雲端硬碟）
 * 4. 複製產生的「網頁應用程式網址」，貼到 GitHub Secrets（GDRIVE_WEBHOOK_URL）
 *    與《健人晨報》App 設定頁的「Google Drive 備份網址」即可！
 */
function doPost(e) {
  try {
    var payload = JSON.parse(e.postData.contents);
    var dateFolderName = payload.date || Utilities.formatDate(new Date(), "Asia/Taipei", "yyyy-MM-dd");
    var rootName = "健人晨報備份";

    var rootFolder = getOrCreateFolder_(DriveApp.getRootFolder(), rootName);
    var dateFolder = getOrCreateFolder_(rootFolder, dateFolderName);

    var files = payload.files || [];
    var savedNames = [];

    for (var i = 0; i < files.length; i++) {
      var f = files[i];
      if (!f || !f.name || !f.base64) continue;

      var bytes = Utilities.base64Decode(f.base64);
      var blob = Utilities.newBlob(bytes, f.mimeType || "application/octet-stream", f.name);

      // 若同一天有重複備份，先刪除同名舊檔再寫入最新檔
      var existing = dateFolder.getFilesByName(f.name);
      while (existing.hasNext()) {
        existing.next().setTrashed(true);
      }
      dateFolder.createFile(blob);
      savedNames.push(f.name);
    }

    return ContentService
      .createTextOutput(JSON.stringify({ ok: true, date: dateFolderName, saved: savedNames }))
      .setMimeType(ContentService.MimeType.JSON);
  } catch (err) {
    return ContentService
      .createTextOutput(JSON.stringify({ ok: false, error: String(err) }))
      .setMimeType(ContentService.MimeType.JSON);
  }
}

function getOrCreateFolder_(parent, name) {
  var it = parent.getFoldersByName(name);
  if (it.hasNext()) return it.next();
  return parent.createFolder(name);
}
