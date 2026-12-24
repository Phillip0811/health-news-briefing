import { GROUPS } from '../lib/groups.js';
import Segmented from './Segmented.jsx';

export default function Filters({ value, onChange, counts, departments, shown }) {
  const set = (patch) => onChange({ ...value, ...patch });
  const from = (n) => [1, 2, 3, 4, 5].filter((s) => s >= n).reduce((sum, s) => sum + (counts[s] || 0), 0);
  const stars = [[1, '全部'], [5, '5 星'], [4, '4 星以上'], [3, '3 星以上']];
  return (
    <div className="filters">
      <Segmented label="依星等篩選" value={value.minStars} onChange={(minStars) => set({ minStars })} options={stars.map(([n, label]) => ({ value: n, label, count: from(n) }))} />
      <div className="filter-row">
        <select value={value.dept} onChange={(e) => set({ dept: e.target.value })} aria-label="依科別篩選今日新聞">
          <option value="all">全部科別</option>
          <optgroup label="群組">{GROUPS.map((g) => <option key={g.key} value={`g:${g.key}`}>{g.label}</option>)}</optgroup>
          <optgroup label="單一科別">{departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}</optgroup>
        </select>
        <input type="search" value={value.query} onChange={(e) => set({ query: e.target.value })} placeholder="搜尋標題或來源" aria-label="搜尋今日新聞" />
      </div>
      <p className="sr-only" role="status">顯示 {shown} 則</p>
    </div>
  );
}
