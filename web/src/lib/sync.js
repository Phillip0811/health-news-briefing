// 電腦與手機雙向同步（Google Apps Script）
const SYNC_URL_KEY = 'health20_sync_url_v1';
const isHttps = (url) => url.startsWith('https://');

export function createSync(store, onToast) {
  const listeners = new Set();
  let status = { text: '尚未設定雲端同步', tone: 'idle' };
  let inFlight = false;
  let rerun = false;
  let timer = null;

  function setStatus(text, tone) {
    status = { text, tone };
    listeners.forEach((fn) => fn());
  }

  const getUrl = () => (localStorage.getItem(SYNC_URL_KEY) || '').trim();

  async function syncNow(notify = false) {
    const url = getUrl();
    if (!url) {
      setStatus('尚未設定雲端同步', 'idle');
      return;
    }
    if (inFlight) {
      rerun = true;
      return;
    }
    inFlight = true;
    setStatus('正在雙向同步…', 'idle');
    try {
      const resp = await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'text/plain;charset=utf-8' },
        body: JSON.stringify({ action: 'sync_topics', topics: store.buildCloudPayload() }),
      });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      const data = await resp.json();
      if (!data?.ok || !data.topics) throw new Error(data?.error || '雲端回應格式錯誤');
      store.applyCloudTopics(data.topics);
      const total = Object.keys(store.getSnapshot()).length;
      const hhmm = new Date().toTimeString().slice(0, 5);
      setStatus(`已同步 ${hhmm}，共 ${total} 則`, 'ok');
      if (notify) onToast(`電腦與手機題庫已同步，共 ${total} 則`);
    } catch (err) {
      setStatus(`同步失敗（${err.message || '請檢查網址'}）`, 'error');
      if (notify) onToast('同步失敗，請確認 Apps Script 已重新部署為最新程式碼');
    } finally {
      inFlight = false;
      if (rerun) {
        rerun = false;
        schedule();
      }
    }
  }

  function schedule() {
    if (!getUrl()) return;
    clearTimeout(timer);
    timer = setTimeout(() => syncNow(false), 800);
  }

  function saveUrl(raw) {
    const url = raw.trim();
    if (!url) {
      localStorage.removeItem(SYNC_URL_KEY);
      setStatus('尚未設定雲端同步', 'idle');
      onToast('已關閉雲端同步');
      return;
    }
    if (!isHttps(url)) {
      onToast('請輸入 https://script.google.com/ 開頭的網址');
      return;
    }
    localStorage.setItem(SYNC_URL_KEY, url);
    syncNow(true);
  }

  // 支援用 ?sync=<網址> 快速帶入設定，讀取後從網址列移除
  function init() {
    const params = new URLSearchParams(window.location.search);
    const fromLink = (params.get('sync') || '').trim();
    if (isHttps(fromLink)) {
      localStorage.setItem(SYNC_URL_KEY, fromLink);
      params.delete('sync');
      const qs = params.toString();
      window.history.replaceState({}, document.title, window.location.pathname + (qs ? `?${qs}` : ''));
    }
    syncNow(false);
  }

  return {
    init,
    syncNow,
    schedule,
    saveUrl,
    getUrl,
    getSnapshot: () => status,
    subscribe(fn) {
      listeners.add(fn);
      return () => listeners.delete(fn);
    },
  };
}
