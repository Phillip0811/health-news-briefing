import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { adjacentSegment, findSegment, loadTimeline, lookupRank } from './timeline.js';

const IDLE = { mode: 'idle', playing: false, time: 0, duration: 0, phase: 'none', rank: null };

// 開場音樂 → 晨報的播放流程，並回報目前播到第幾則
export function useBriefingAudio({ date, timelineGeneratedAt, enabled, onNotice }) {
  const introRef = useRef(null);
  const mainRef = useRef(null);
  const [timeline, setTimeline] = useState(null);
  const [state, setState] = useState(IDLE);
  const [rate, setRate] = useState(1);
  const patch = useCallback((next) => setState((prev) => ({ ...prev, ...next })), []);

  useEffect(() => {
    if (enabled) loadTimeline(date, timelineGeneratedAt).then(setTimeline);
  }, [enabled, date, timelineGeneratedAt]);

  const readPosition = useCallback(() => {
    const el = mainRef.current;
    if (!el) return;
    patch({ time: el.currentTime || 0, duration: Number.isFinite(el.duration) ? el.duration : 0, ...lookupRank(timeline, Math.round((el.currentTime || 0) * 1000)) });
  }, [patch, timeline]);

  const playMain = useCallback((seconds) => {
    const el = mainRef.current;
    introRef.current?.pause();
    if (seconds !== undefined) el.currentTime = Math.max(0, seconds);
    patch({ mode: 'main' });
    el.play().catch((err) => {
      if (err.name !== 'AbortError') onNotice('語音無法播放，請稍後再試');
    });
  }, [onNotice, patch]);

  const { mode } = state;
  const toggle = useCallback(() => {
    const intro = introRef.current;
    const main = mainRef.current;
    if (mode === 'intro') {
      if (intro.paused) intro.play().catch(() => playMain());
      else intro.pause();
    } else if (mode === 'main') {
      if (main.paused) playMain();
      else main.pause();
    } else {
      main.currentTime = 0;
      intro.currentTime = 0;
      patch({ mode: 'intro' });
      intro.play().catch(() => playMain(0));
    }
  }, [mode, patch, playMain]);

  const jumpTo = useCallback((rank) => {
    if (!timeline) {
      onNotice('今天沒有語音時間對照表，無法跳到指定則數');
      return false;
    }
    const seg = findSegment(timeline, rank);
    if (!seg) {
      onNotice(`第 ${rank} 則不在今日語音範圍內`);
      return false;
    }
    playMain(seg.startMs / 1000);
    return true;
  }, [onNotice, playMain, timeline]);

  // 有時間對照表就跳則，沒有就前後 15 秒
  const step = useCallback((dir) => {
    if (mode === 'intro') {
      if (dir > 0) playMain(0);
      return;
    }
    const el = mainRef.current;
    if (!timeline) {
      el.currentTime = Math.max(0, el.currentTime + dir * 15);
      return;
    }
    const seg = adjacentSegment(timeline, state.rank, dir);
    if (seg) playMain(seg.startMs / 1000);
  }, [mode, playMain, state.rank, timeline]);

  const seek = useCallback((seconds) => {
    if (mode === 'intro') introRef.current.pause();
    mainRef.current.currentTime = seconds;
    patch({ mode: 'main' });
  }, [mode, patch]);

  const cycleRate = useCallback(() => {
    const next = { 1: 1.25, 1.25: 1.5, 1.5: 2, 2: 1 }[rate];
    mainRef.current.playbackRate = next;
    setRate(next);
  }, [rate]);

  const introProps = {
    ref: introRef,
    src: 'briefing_intro.mp3',
    preload: 'auto',
    onPlay: () => patch({ playing: true }),
    onPause: () => { if (mainRef.current.paused) patch({ playing: false }); },
    onEnded: () => playMain(0),
  };
  const mainProps = {
    ref: mainRef,
    src: 'briefing.mp3',
    preload: 'metadata',
    onPlay: () => { patch({ playing: true, mode: 'main' }); readPosition(); },
    onPause: () => { if (introRef.current.paused) patch({ playing: false }); },
    onLoadedMetadata: readPosition,
    onTimeUpdate: readPosition,
    onSeeked: readPosition,
    onEnded: () => patch({ playing: false, mode: 'ended', rank: null }),
  };

  const activeRank = mode === 'main' ? state.rank : null;
  return useMemo(
    () => ({ ...state, rank: activeRank, rate, hasTimeline: !!timeline, toggle, jumpTo, step, seek, cycleRate, introProps, mainProps }),
    // introProps／mainProps 隨其他相依值更新
    [state, activeRank, rate, timeline, toggle, jumpTo, step, seek, cycleRate], // eslint-disable-line
  );
}
