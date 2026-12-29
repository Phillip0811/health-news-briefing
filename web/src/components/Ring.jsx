import { useEffect, useRef } from 'react';
import { drawRing } from '../lib/motion.js';

// 圓環數值。ready 為 false 時先保持空環，等進入畫面再畫
export default function Ring({ value, stroke = 10, ready = true, duration, children }) {
  const ref = useRef(null);
  const previous = useRef(0);
  const r = 50 - stroke / 2;

  useEffect(() => {
    if (!ready) return undefined;
    const animation = drawRing(ref.current, previous.current, value, duration);
    previous.current = value;
    return () => animation?.pause();
  }, [value, ready, duration]);

  return (
    <span className="ring">
      <svg viewBox="0 0 100 100" aria-hidden="true">
        <circle className="ring-track" cx="50" cy="50" r={r} strokeWidth={stroke} />
        <circle ref={ref} className="ring-value" cx="50" cy="50" r={r} strokeWidth={stroke} pathLength="1" strokeDasharray="1 1" style={{ strokeDashoffset: 1 }} data-empty={value <= 0 || undefined} />
      </svg>
      <span className="ring-center">{children}</span>
    </span>
  );
}
