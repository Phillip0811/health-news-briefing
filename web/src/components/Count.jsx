import { useEffect, useRef } from 'react';
import { countTo } from '../lib/motion.js';

export default function Count({ value }) {
  const ref = useRef(null);
  const previous = useRef(0);
  useEffect(() => {
    const animation = countTo(ref.current, previous.current, value);
    previous.current = value;
    return () => animation?.pause();
  }, [value]);
  return <span className="num"><span ref={ref} aria-hidden="true" /><span className="sr-only">{value}</span></span>;
}
