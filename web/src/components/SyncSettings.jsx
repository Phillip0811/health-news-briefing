import { useState } from 'react';

export default function SyncSettings({ sync, status, open, onOpenChange, inputRef }) {
  const [url, setUrl] = useState(sync.getUrl);
  return (
    <details className="sync" open={open} onToggle={(e) => onOpenChange(e.currentTarget.open)}>
      <summary>電腦與手機同步<span className="sync-status" data-tone={status.tone} role="status">{status.text}</span></summary>
      <form onSubmit={(e) => { e.preventDefault(); sync.saveUrl(url); }}>
        <label htmlFor="sync-url">Google Apps Script 同步網址</label>
        <input ref={inputRef} id="sync-url" type="url" value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://script.google.com/macros/s/…/exec" />
        <div className="button-row">
          <button type="submit" className="btn solid">儲存並同步</button>
          <button type="button" className="btn" onClick={() => sync.syncNow(true)}>立即同步</button>
        </div>
      </form>
    </details>
  );
}
