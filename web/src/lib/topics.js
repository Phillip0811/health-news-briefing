// 選題庫：localStorage 存取、刪除紀錄、一年自動清理、雲端合併規則
export const STORAGE_KEY = 'health20_saved_topics_v1';
export const DELETED_KEY = 'health20_deleted_topics_v1';
const TOMBSTONE_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const TOPIC_RETENTION_MS = 365 * 24 * 60 * 60 * 1000;

function readObject(key) {
  try {
    const parsed = JSON.parse(localStorage.getItem(key) || '{}');
    return parsed && typeof parsed === 'object' ? parsed : {};
  } catch {
    return {};
  }
}

function parseMs(value) {
  const ms = Date.parse(value);
  return Number.isFinite(ms) && ms > 0 ? ms : 0;
}

function isExpired(item, nowMs) {
  const ts =
    Number(item.savedAtMs || 0) ||
    (item.savedAt ? parseMs(item.savedAt) : 0) ||
    (item.savedDate ? parseMs(`${item.savedDate}T00:00:00+08:00`) : 0);
  return ts > 0 && nowMs - ts > TOPIC_RETENTION_MS;
}

export function createTopicStore({ departments, today }) {
  const listeners = new Set();
  const fallbackDept = departments[0] || { id: 1, name: '' };
  const findDept = (id) => departments.find((d) => Number(d.id) === Number(id)) || fallbackDept;
  const normalizeDeptId = (id) => Number(findDept(id).id);
  const deptName = (id) => findDept(id).name;

  function loadSaved() {
    const map = readObject(STORAGE_KEY);
    const nowMs = Date.now();
    let pruned = false;
    for (const [link, item] of Object.entries(map)) {
      if (!item || typeof item !== 'object') {
        delete map[link];
        continue;
      }
      if (!item.savedAtMs) item.savedAtMs = parseMs(item.savedAt) || 1000;
      if (isExpired(item, nowMs)) {
        delete map[link];
        pruned = true;
        continue;
      }
      item.link = item.link || link;
      item.deptId = normalizeDeptId(item.deptId);
      item.deptName = deptName(item.deptId);
      if (!item.updatedAtMs) item.updatedAtMs = item.savedAtMs;
    }
    if (pruned) localStorage.setItem(STORAGE_KEY, JSON.stringify(map));
    return map;
  }

  function loadDeleted() {
    const now = Date.now();
    return Object.fromEntries(
      Object.entries(readObject(DELETED_KEY))
        .map(([link, ts]) => [link, Number(ts) || 0])
        .filter(([, ts]) => ts > 0 && now - ts <= TOMBSTONE_TTL_MS),
    );
  }

  let snapshot = loadSaved();

  function refresh() {
    snapshot = loadSaved();
    listeners.forEach((fn) => fn());
  }

  function writeSaved(map) {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(map));
    refresh();
  }

  function writeDeleted(map) {
    localStorage.setItem(DELETED_KEY, JSON.stringify(map));
  }

  window.addEventListener('storage', (e) => {
    if (e.key === STORAGE_KEY) refresh();
  });

  return {
    deptName,
    getSnapshot: () => snapshot,
    subscribe(fn) {
      listeners.add(fn);
      return () => listeners.delete(fn);
    },

    add(article, deptId) {
      const nowMs = Date.now();
      const map = loadSaved();
      map[article.link] = {
        link: article.link,
        titleZh: article.title_zh || '',
        titleOrig: article.title_original || '',
        summary: article.summary || '',
        lang: article.lang || 'zh',
        source: article.source || '',
        published: article.published_display || '',
        stars: Number(article.stars) || 1,
        deptId: normalizeDeptId(deptId),
        deptName: deptName(deptId),
        savedDate: today,
        savedAt: new Date(nowMs).toISOString(),
        savedAtMs: nowMs,
        updatedAtMs: nowMs,
        note: '',
      };
      const deleted = loadDeleted();
      delete deleted[article.link];
      writeDeleted(deleted);
      writeSaved(map);
    },

    remove(link) {
      const map = loadSaved();
      delete map[link];
      writeDeleted({ ...loadDeleted(), [link]: Date.now() });
      writeSaved(map);
    },

    update(link, patch) {
      const map = loadSaved();
      if (!map[link]) return false;
      Object.assign(map[link], patch, { updatedAtMs: Date.now() });
      writeSaved(map);
      return true;
    },

    importBackup(incoming) {
      if (!incoming || typeof incoming !== 'object' || Array.isArray(incoming)) {
        throw new Error('格式錯誤');
      }
      // 匯入先前刪除過的題材視為重新收錄，否則下次同步又會被刪除紀錄蓋掉
      const deleted = loadDeleted();
      const restored = Object.entries(incoming).map(([link, item]) => {
        if (!deleted[link] || !item || typeof item !== 'object') return [link, item];
        delete deleted[link];
        return [link, { ...item, updatedAtMs: Date.now() }];
      });
      writeDeleted(deleted);
      writeSaved({ ...loadSaved(), ...Object.fromEntries(restored) });
    },

    buildCloudPayload() {
      const topics = {};
      for (const [link, it] of Object.entries(loadSaved())) {
        topics[link] = {
          link,
          titleZh: it.titleZh || '',
          titleOriginal: it.titleOrig || it.titleOriginal || '',
          summary: it.summary || '',
          source: it.source || '',
          lang: it.lang || 'zh',
          publishedDisplay: it.published || it.publishedDisplay || '',
          stars: Number(it.stars) || 1,
          deptId: it.deptId,
          deptName: it.deptName,
          savedDate: it.savedDate || today,
          savedAtMs: Number(it.savedAtMs) || 1000,
          updatedAtMs: Number(it.updatedAtMs) || Number(it.savedAtMs) || 1000,
          note: it.note || '',
          deleted: false,
        };
      }
      for (const [link, ts] of Object.entries(loadDeleted())) {
        if (!topics[link] || ts > topics[link].updatedAtMs) {
          topics[link] = { link, deleted: true, updatedAtMs: ts };
        }
      }
      return topics;
    },

    applyCloudTopics(cloudTopics) {
      const localSaved = loadSaved();
      const localDeleted = loadDeleted();
      const nextSaved = {};
      const nextDeleted = {};
      const nowMs = Date.now();

      for (const [link, rec] of Object.entries(cloudTopics)) {
        if (!rec || typeof rec !== 'object') continue;
        const cloudTs = Number(rec.updatedAtMs || rec.savedAtMs || 0);
        const active = localSaved[link];
        const activeTs = active ? Number(active.updatedAtMs || active.savedAtMs || 0) : -1;
        const deletedTs = localDeleted[link] || 0;

        // 同步請求期間本機又有異動時，保留較新的一方
        if (Math.max(activeTs, deletedTs) > cloudTs) {
          if (deletedTs >= activeTs) nextDeleted[link] = deletedTs;
          else if (!isExpired(active, nowMs)) nextSaved[link] = active;
          continue;
        }
        if (rec.deleted) {
          if (cloudTs > 0) nextDeleted[link] = cloudTs;
          continue;
        }
        if (isExpired(rec, nowMs)) continue;

        const savedAtMs = Number(rec.savedAtMs || cloudTs || nowMs);
        nextSaved[link] = {
          link,
          titleZh: rec.titleZh || '',
          titleOrig: rec.titleOriginal || rec.titleOrig || '',
          summary: rec.summary || '',
          source: rec.source || '',
          lang: rec.lang || 'zh',
          published: rec.publishedDisplay || rec.published || '',
          stars: Number(rec.stars) || 1,
          deptId: normalizeDeptId(rec.deptId),
          deptName: deptName(rec.deptId),
          savedDate: rec.savedDate || today,
          savedAt: new Date(savedAtMs).toISOString(),
          savedAtMs,
          updatedAtMs: Number(rec.updatedAtMs || savedAtMs),
          note: rec.note || '',
        };
      }

      // 請求送出後才新增、雲端尚未收到的異動也要保留
      for (const [link, item] of Object.entries(localSaved)) {
        if (!(link in cloudTopics)) nextSaved[link] = item;
      }
      for (const [link, ts] of Object.entries(localDeleted)) {
        if (!(link in cloudTopics)) nextDeleted[link] = ts;
      }

      writeDeleted(nextDeleted);
      writeSaved(nextSaved);
    },
  };
}
