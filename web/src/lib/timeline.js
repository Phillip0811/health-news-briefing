// 語音時間對照表（briefing_timeline.json）：播放位置 ↔ 第幾則新聞
export async function loadTimeline(date, generatedAt) {
  try {
    const resp = await fetch(`briefing_timeline.json?t=${Date.now()}`, { cache: 'no-store' });
    if (!resp.ok) return null;
    const tl = await resp.json();
    if (!tl || tl.date !== date) return null;
    if (generatedAt && tl.generatedAt && tl.generatedAt !== generatedAt) return null;
    return Array.isArray(tl.segments) && tl.segments.length > 0 ? tl : null;
  } catch {
    return null;
  }
}

export function lookupRank(timeline, posMs) {
  const segs = timeline?.segments;
  if (!segs) return { phase: 'none', rank: null };
  if (posMs < segs[0].startMs) return { phase: 'intro', rank: null };
  if (posMs >= segs[segs.length - 1].endMs) return { phase: 'outro', rank: null };
  let lo = 0;
  let hi = segs.length - 1;
  while (lo < hi) {
    const mid = (lo + hi + 1) >> 1;
    if (segs[mid].startMs <= posMs) lo = mid;
    else hi = mid - 1;
  }
  return { phase: 'segment', rank: Number(segs[lo].rank) };
}

export const findSegment = (timeline, rank) =>
  timeline?.segments.find((s) => Number(s.rank) === Number(rank)) || null;

export function adjacentSegment(timeline, rank, step) {
  const segs = timeline?.segments;
  if (!segs) return null;
  if (rank === null) return step > 0 ? segs[0] : null;
  const i = segs.findIndex((s) => Number(s.rank) === rank);
  return segs[i + step] || null;
}
