import { createRoot } from 'react-dom/client';
import App from './App.jsx';
import './styles.css';

async function loadBriefing() {
  const raw = document.getElementById('briefing-data').textContent.trim();
  // 開發模式沒有嵌入資料，改讀 docs/today.json
  if (!raw.startsWith('{')) return (await fetch('today.json')).json();
  return JSON.parse(raw);
}

loadBriefing().then((briefing) => {
  document.title = `《健康2.0》每日健康新聞晨報｜${briefing.date}`;
  createRoot(document.getElementById('root')).render(<App briefing={briefing} />);
});
