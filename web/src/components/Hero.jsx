import { useEffect, useMemo, useRef } from 'react';
import { GROUPS, groupOf } from '../lib/groups.js';
import { heroIn } from '../lib/motion.js';
import Count from './Count.jsx';
import Ring from './Ring.jsx';

const TITLE = '每日健康新聞晨報';

function GroupRings({ articles, activeGroup, selected, onSelect }) {
  const counts = useMemo(() => {
    const out = {};
    for (const a of articles) {
      const key = groupOf(a.suggested_department_id);
      out[key] = (out[key] || 0) + 1;
    }
    return out;
  }, [articles]);

  return (
    <ul className="groups" aria-label="依科別群組看今日新聞" data-playing={activeGroup ? true : undefined}>
      {GROUPS.map((g) => (
        <li key={g.key}>
          <button type="button" data-group={g.key} data-now={activeGroup === g.key || undefined} aria-pressed={selected === `g:${g.key}`} onClick={() => onSelect(selected === `g:${g.key}` ? 'all' : `g:${g.key}`)}>
            <Ring value={(counts[g.key] || 0) / Math.max(1, articles.length)} stroke={11}><Count value={counts[g.key] || 0} /></Ring>
            <span>{g.label}</span>
          </button>
        </li>
      ))}
    </ul>
  );
}

export default function Hero({ briefing, activeGroup, selected, onSelect, children }) {
  const ref = useRef(null);
  const [, month, day] = briefing.date.split('-');

  useEffect(() => {
    const animations = heroIn(ref.current);
    return () => animations.forEach((a) => a?.revert());
  }, []);

  return (
    <header className="hero" ref={ref}>
      <h1 aria-label={TITLE}>{[...TITLE].map((ch, i) => <span key={i} aria-hidden="true">{ch}</span>)}</h1>
      <div className="hero-sub">
        <p><time dateTime={briefing.date}>{Number(month)}月{Number(day)}日</time> {briefing.weekday}</p>
        <p>{briefing.is_solar_term_today ? `今日節氣：${briefing.solar_term}` : briefing.solar_term}</p>
        {briefing.weather_summary && <p>{briefing.weather_summary}</p>}
        <p>{briefing.updated_display} 更新</p>
      </div>
      <div className="dashboard">
        {children}
        <GroupRings articles={briefing.articles} activeGroup={activeGroup} selected={selected} onSelect={onSelect} />
      </div>
    </header>
  );
}
