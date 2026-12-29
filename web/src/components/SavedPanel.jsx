import { useEffect, useMemo, useRef, useState } from 'react';
import { groupOf } from '../lib/groups.js';
import { collapse, popIn, press } from '../lib/motion.js';
import { download, groupByDept, toCsv, toText } from '../lib/exporters.js';
import Icon from './Icon.jsx';
import { Outlink } from './Story.jsx';
import SyncSettings from './SyncSettings.jsx';

function SavedItem({ item, departments, onUpdate, onRemove }) {
  const ref = useRef(null);
  useEffect(() => { popIn(ref.current); }, []);
  const title = item.titleZh || item.titleOrig;
  const showOriginal = ['en', 'ja'].includes(item.lang) && item.titleOrig && item.titleOrig !== item.titleZh;
  return (
    <li className="saved-item" ref={ref} data-group={groupOf(item.deptId)}>
      <p className="saved-title"><Outlink href={item.link}>{title}</Outlink></p>
      {showOriginal && <p className="story-original" lang={item.lang}>{item.titleOrig}</p>}
      <p className="story-meta">
        <span className="stars" aria-label={`${item.stars || 1} 星`}><Icon name="star" size={15} /><span className="num">{item.stars || 1}</span></span>
        <span>{item.source}</span>
        <span>發布 <span className="num">{item.published}</span></span>
        <span>收錄 <span className="num">{item.savedDate}</span></span>
      </p>
      <input type="text" value={item.note || ''} onChange={(e) => onUpdate(item.link, { note: e.target.value })} placeholder="節目企劃備註，自動儲存" aria-label={`${title} 的備註`} />
      <div className="saved-edit">
        <select value={item.deptId} onChange={(e) => onUpdate(item.link, { deptId: Number(e.target.value) })} aria-label="醫療科別">
          {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
        </select>
        <button type="button" className="text-btn danger" onClick={() => collapse(ref.current, () => onRemove(item.link))}>移除</button>
      </div>
    </li>
  );
}

export default function SavedPanel({ store, saved, departments, today, insights, sync, syncStatus, syncOpen, onSyncOpen, syncInputRef, onUpdate, onRemove, onToast }) {
  const [dept, setDept] = useState('all');
  const [query, setQuery] = useState('');
  const fileRef = useRef(null);
  const items = useMemo(() => Object.values(saved), [saved]);

  const groups = useMemo(() => {
    const q = query.trim().toLowerCase();
    return groupByDept(items.filter((it) => {
      if (dept !== 'all' && String(it.deptId) !== dept) return false;
      return !q || [it.titleZh, it.titleOrig, it.source, it.note, it.deptName].join(' ').toLowerCase().includes(q);
    }), departments);
  }, [items, dept, query, departments]);

  const withItems = (action) => () => (items.length ? action() : onToast('選題庫還沒有題材'));

  const exportCsv = withItems(() => {
    download(`健康2.0_選題庫_${today}.csv`, toCsv(items, departments), 'text/csv;charset=utf-8;');
    onToast('已匯出 Excel 檔');
  });
  const exportJson = withItems(() => {
    download(`health20_saved_backup_${today}.json`, JSON.stringify(saved, null, 2), 'application/json');
    onToast('已下載備份');
  });
  const copyText = withItems(async () => {
    const text = toText(items, departments, today);
    try {
      await navigator.clipboard.writeText(text);
      onToast('已複製清單');
    } catch {
      window.prompt('請全選複製以下選題清單：', text);
    }
  });
  const importFile = async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      store.importBackup(JSON.parse(await file.text()));
      onToast('已匯入並合併備份');
    } catch {
      onToast('匯入失敗：檔案格式不正確');
    }
  };

  return (
    <section className="saved" aria-labelledby="saved-heading">
      <h2 id="saved-heading">選題庫 <span className="num" data-library-count>{items.length}</span></h2>
      {items.length > 0 && (
        <div className="filter-row">
          <select value={dept} onChange={(e) => setDept(e.target.value)} aria-label="依科別篩選選題庫">
            <option value="all">全部科別</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
          <input type="search" value={query} onChange={(e) => setQuery(e.target.value)} placeholder="搜尋標題、來源、備註" aria-label="搜尋選題庫" />
        </div>
      )}
      <div className="saved-groups">
        {groups.map(({ dept: d, items: group }) => (
          <section key={d.id}>
            <h3>{d.name} <span className="num">{group.length}</span></h3>
            <ul>{group.map((it) => <SavedItem key={it.link} item={it} departments={departments} onUpdate={onUpdate} onRemove={onRemove} />)}</ul>
          </section>
        ))}
        {groups.length === 0 && <p className="empty">{items.length ? '沒有符合條件的題材。' : '在新聞按「留下做節目」，題材會依科別收在這裡。'}</p>}
      </div>
      <div className="button-row" onClick={(e) => press(e.target.closest("button"))}>
        <button type="button" className="btn solid" onClick={exportCsv}>匯出 Excel</button>
        <button type="button" className="btn" onClick={copyText}>複製清單</button>
        <button type="button" className="btn" onClick={exportJson}>備份</button>
        <button type="button" className="btn" onClick={() => fileRef.current.click()}>匯入備份</button>
        <input ref={fileRef} type="file" accept=".json" hidden onChange={importFile} />
      </div>
      <p className="hint">題材只存在這台裝置的瀏覽器。開啟同步或定期匯出，避免遺失。</p>
      <SyncSettings sync={sync} status={syncStatus} open={syncOpen} onOpenChange={onSyncOpen} inputRef={syncInputRef} />
      {insights && (
        <details className="sync">
          <summary>選題學習洞察</summary>
          <p>{insights.summary}</p>
          {insights.top_reasons?.length > 0 && <ul>{insights.top_reasons.map((r) => <li key={r}>{r}</li>)}</ul>}
        </details>
      )}
    </section>
  );
}
