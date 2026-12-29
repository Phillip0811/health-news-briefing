import { useEffect, useRef } from 'react';
import { popIn, press, setShown, spinIn } from '../lib/motion.js';
import Icon from './Icon.jsx';
import Ring from './Ring.jsx';

const clock = (sec) => `${Math.floor(sec / 60)}:${String(Math.floor(sec % 60)).padStart(2, '0')}`;

function statusText(audio, title, hidden) {
  if (audio.mode === 'intro') return '開場音樂';
  if (audio.mode === 'ended') return '播報結束';
  if (audio.mode !== 'main') return null;
  if (audio.phase === 'intro') return '開場問候';
  if (audio.phase === 'outro') return '播報即將結束';
  if (audio.rank === null) return '晨報播放中';
  return `第 ${audio.rank} 則${hidden ? '（目前篩選未顯示）' : ''}：${title}`;
}

function PlayButton({ audio }) {
  const iconRef = useRef(null);
  const first = useRef(true);
  useEffect(() => {
    if (first.current) first.current = false;
    else spinIn(iconRef.current);
  }, [audio.playing]);
  return (
    <button type="button" className="play-btn" onClick={(e) => { press(e.currentTarget); audio.toggle(); }} aria-label={audio.playing ? '暫停' : '播放晨報'}>
      <Ring value={audio.duration ? audio.time / audio.duration : 0} stroke={6} duration={260}>
        <span className="play-core"><span ref={iconRef}><Icon name={audio.playing ? 'pause' : 'play'} size={26} /></span></span>
      </Ring>
    </button>
  );
}

function StatusLine({ audio, topN, title, hidden }) {
  const ref = useRef(null);
  const text = statusText(audio, title, hidden) || `語音晨報，前 ${topN} 則重點`;
  useEffect(() => { popIn(ref.current); }, [text]);
  return <p className="player-status" ref={ref}>{text}</p>;
}

function Controls({ audio }) {
  const prev = audio.hasTimeline ? ['prev', '上一則'] : ['back15', '倒退 15 秒'];
  const next = audio.mode === 'intro' ? ['next', '略過開場'] : audio.hasTimeline ? ['next', '下一則'] : ['fwd15', '快轉 15 秒'];
  return (
    <div className="player-controls">
      <button type="button" className="icon-btn" onClick={() => audio.step(-1)} aria-label={prev[1]} title={prev[1]}><Icon name={prev[0]} /></button>
      <PlayButton audio={audio} />
      <button type="button" className="icon-btn" onClick={() => audio.step(1)} aria-label={next[1]} title={next[1]}><Icon name={next[0]} /></button>
    </div>
  );
}

export function Player({ audio, topN, title, hidden, ref }) {
  return (
    <section className="player" aria-label="語音晨報" ref={ref}>
      <Controls audio={audio} />
      <div className="player-main">
        <StatusLine audio={audio} topN={topN} title={title} hidden={hidden} />
        <div className="player-seek num">
          <span>{clock(audio.time)}</span>
          <input
            type="range" min="0" max={Math.max(1, Math.floor(audio.duration))} step="1"
            value={Math.floor(audio.time)}
            style={{ '--fill': `${audio.duration ? (audio.time / audio.duration) * 100 : 0}%` }}
            onChange={(e) => audio.seek(Number(e.target.value))}
            aria-label="播放位置" aria-valuetext={`${clock(audio.time)}，共 ${clock(audio.duration)}`}
          />
          <span>{clock(audio.duration)}</span>
        </div>
      </div>
      <div className="player-extra">
        <button type="button" className="chip-btn num" onClick={audio.cycleRate} aria-label={`播放速度 ${audio.rate} 倍，點一下切換`}>{audio.rate}×</button>
        <a className="chip-btn" href="briefing.mp3" download>下載</a>
      </div>
    </section>
  );
}

function MiniBar({ audio, topN, title, hidden, shown }) {
  const ref = useRef(null);
  useEffect(() => { setShown(ref.current, shown); }, [shown]);
  return (
    <div className="mini-bar" role="region" aria-label="迷你播放器" ref={ref} inert={!shown}>
      <StatusLine audio={audio} topN={topN} title={title} hidden={hidden} />
      <Controls audio={audio} />
    </div>
  );
}

function ReturnButton({ rank, onReturn }) {
  const ref = useRef(null);
  useEffect(() => { popIn(ref.current); }, []);
  return <button type="button" className="btn solid return-btn" ref={ref} onClick={onReturn}><Icon name="target" size={18} />回到第 {rank} 則</button>;
}

export function MiniPlayer({ showBar, showReturn, onReturn, ...player }) {
  return (
    <div className="mini">
      {showReturn && <ReturnButton rank={player.audio.rank} onReturn={onReturn} />}
      <MiniBar {...player} shown={showBar} />
    </div>
  );
}
