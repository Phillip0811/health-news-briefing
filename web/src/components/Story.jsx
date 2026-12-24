import { memo, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { groupOf } from '../lib/groups.js';
import { flyToLibrary, onFirstView, openHeight, press, riseIn, spinIn } from '../lib/motion.js';
import Icon from './Icon.jsx';
import Ring from './Ring.jsx';

// 外部資料只允許一般網址，避免 javascript: 之類的連結
export const safeHref = (url) => (/^https?:\/\//i.test(url || '') ? url : undefined);
const plainTag = (tag) => tag.replace(/^[^\p{L}\p{N}]+/u, '');

export function Outlink({ href, children, ...rest }) {
  return <a href={safeHref(href)} target="_blank" rel="noopener noreferrer" {...rest}>{children}</a>;
}

function Sources({ item }) {
  if (item.merged_sources?.length) {
    return <>，另有 {item.merged_sources.map((ms, i) => (
      <span key={ms.url || i}>{i > 0 && '、'}<Outlink href={ms.url} title={ms.title}>{ms.source}</Outlink></span>
    ))}</>;
  }
  return item.other_sources?.length ? <>，另有 {item.other_sources.join('、')} 報導</> : null;
}

function Story({ item, lead, departments, savedDeptId, isNow, canJump, onToggle, onDept, onJump }) {
  const isSaved = savedDeptId !== undefined;
  const [draftDept, setDraftDept] = useState(item.suggested_department_id);
  const [open, setOpen] = useState(lead);
  const [seen, setSeen] = useState(false);
  const cardRef = useRef(null);
  const pickRef = useRef(null);
  const iconRef = useRef(null);
  const moreRef = useRef(null);
  const closedHeight = useRef(null);
  const Heading = lead ? 'h2' : 'h3';
  const longSummary = (item.summary || '').length > 60;
  const showOriginal = ['en', 'ja'].includes(item.lang) && item.title_original && item.title_original !== item.title_zh;

  const toggle = () => {
    onToggle(item, draftDept);
    if (isSaved) setDraftDept(item.suggested_department_id);
    press(pickRef.current);
    spinIn(iconRef.current);
    if (!isSaved) flyToLibrary(pickRef.current);
  };

  useEffect(() => onFirstView(cardRef.current, (delay) => {
    riseIn(cardRef.current, delay);
    setSeen(true);
  }), []);

  useLayoutEffect(() => {
    if (closedHeight.current !== null) openHeight(moreRef.current, closedHeight.current);
  }, [open]);
  const toggleOpen = () => {
    closedHeight.current = moreRef.current.offsetHeight;
    setOpen(!open);
  };

  return (
    <article ref={cardRef} id={`story-${item.rank}`} className={lead ? 'story lead' : 'story'} data-group={groupOf(item.suggested_department_id)} data-saved={isSaved || undefined} data-now={isNow || undefined}>
      <span className="score" role="img" aria-label={`${item.stars} 星，${item.score} 分`} title={`${item.score} 分`}>
        <Ring value={item.stars / 5} stroke={10} ready={seen}><span className="num">{item.stars}</span><Icon name="star" size={11} /></Ring>
      </span>
      <div className="story-body">
        <Heading className="story-title"><Outlink href={item.link}>{item.title_zh}</Outlink></Heading>
        {showOriginal && <p className="story-original" lang={item.lang}>{item.title_original}</p>}
        <p className="story-meta">
          <span>第 <span className="num">{item.rank}</span> 則</span>
          <span className="num">{item.published_display}</span>
          <span>{item.source}<Sources item={item} /></span>
          {isNow && <span className="now-tag"><span className="bars" aria-hidden="true"><i /><i /><i /></span>播報中</span>}
        </p>
        {item.is_followup && item.previous_title && <p className="story-note">後續進展。前情（{item.previous_date}）：{item.previous_title}</p>}
        <div className="story-more" ref={moreRef}>
          {item.summary && <p className="story-summary" data-clamped={(longSummary && !open) || undefined}>{item.summary}</p>}
          {(item.matched_categories?.length > 0 || item.academic_capped) && (
            <ul className="tags" data-clamped={!open || undefined}>
              {item.academic_capped && <li>學術研究，上限 3 星</li>}
              {item.matched_categories?.map((c) => <li key={c}>{plainTag(c)}</li>)}
            </ul>
          )}
        </div>
        {longSummary && !lead && (
          <button type="button" className="text-btn" aria-expanded={open} onClick={toggleOpen}>{open ? '收合' : '展開全文摘要'}</button>
        )}
        {item.stance === 'pro_con' && item.merged_sources?.length > 0 && (
          <div className="procon">
            <strong>正反兩說</strong>
            <ul>{item.merged_sources.map((ms, i) => <li key={ms.url || i}><Outlink href={ms.url}>{ms.title || ms.source}</Outlink>（{ms.source}）</li>)}</ul>
          </div>
        )}
        <div className="story-actions">
          <button ref={pickRef} type="button" className="btn pick" aria-pressed={isSaved} onClick={toggle}>
            <span ref={iconRef} className="icon-spin"><Icon name={isSaved ? 'check' : 'plus'} size={18} /></span>{isSaved ? '已收入' : '留下做節目'}
          </button>
          <select
            aria-label="醫療科別"
            value={isSaved ? savedDeptId : draftDept}
            onChange={(e) => {
              const id = Number(e.target.value);
              setDraftDept(id);
              if (isSaved) onDept(item.link, id);
            }}
          >
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
          {canJump && (
            <button type="button" className="icon-btn" onClick={() => onJump(item.rank)} aria-label={`從第 ${item.rank} 則開始播放`} title="從這則開始播放"><Icon name="voice" /></button>
          )}
        </div>
      </div>
    </article>
  );
}

export default memo(Story);
