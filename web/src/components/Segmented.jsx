import { useLayoutEffect, useRef } from 'react';
import { slideThumb } from '../lib/motion.js';

export default function Segmented({ label, options, value, onChange, className = '' }) {
  const rootRef = useRef(null);
  const thumbRef = useRef(null);
  const placed = useRef(false);

  useLayoutEffect(() => {
    const active = () => rootRef.current.querySelector('[aria-pressed="true"]');
    const animation = slideThumb(thumbRef.current, active(), !placed.current);
    placed.current = true;
    const resize = new ResizeObserver(() => {
      if (!animation || animation.completed) slideThumb(thumbRef.current, active(), true);
    });
    rootRef.current.querySelectorAll('button').forEach((b) => resize.observe(b));
    return () => {
      animation?.pause();
      resize.disconnect();
    };
  }, [value]);

  return (
    <div className={`segmented ${className}`} role="group" aria-label={label} ref={rootRef}>
      <span className="thumb" ref={thumbRef} />
      {options.map((o) => (
        <button key={o.value} type="button" aria-pressed={o.value === value} onClick={() => onChange(o.value)}>
          {o.label} <span className="num" {...(o.countProps || {})}>{o.count}</span>
        </button>
      ))}
    </div>
  );
}
