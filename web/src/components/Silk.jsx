import { useEffect, useRef } from 'react';
import { easeValue, frameLoop, reduced } from '../lib/motion.js';
import { createSilk } from '../lib/silk.js';

export default function Silk({ date, theme, playing, still }) {
  const ref = useRef(null);
  const energy = useRef({ value: 0 });
  const clock = useRef(12);

  useEffect(() => {
    const tween = easeValue(energy.current, playing ? 1 : 0);
    return () => tween.pause();
  }, [playing]);

  useEffect(() => {
    const canvas = ref.current;
    const ctx = canvas.getContext('2d');
    const draw = createSilk(date);
    let size = [0, 0];
    let last = clock.current;
    const paint = (time) => {
      last = time;
      clock.current = time;
      draw(ctx, size[0], size[1], time, energy.current.value, theme);
    };
    const resize = new ResizeObserver(() => {
      const dpr = Math.min(2, window.devicePixelRatio || 1);
      size = [canvas.clientWidth, canvas.clientHeight];
      canvas.width = size[0] * dpr;
      canvas.height = size[1] * dpr;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      paint(last);
    });
    resize.observe(canvas);
    if (still || reduced()) return () => resize.disconnect();

    // 頁首離開畫面就停止運算，省電
    const start = clock.current;
    const loop = frameLoop((t) => paint(t + start));
    const visible = new IntersectionObserver(([e]) => (e.isIntersecting ? loop.resume() : loop.pause()));
    visible.observe(canvas);
    return () => {
      loop.revert();
      visible.disconnect();
      resize.disconnect();
    };
  }, [date, theme, still]);

  return <canvas ref={ref} className="silk" aria-hidden="true" />;
}
