// 全站動畫集中在這裡。系統設定「減少動態」時一律直接跳到結果
import { animate, createTimer, spring, stagger } from 'animejs';

const OUT = 'out(3)';
const soft = spring({ bounce: 0.18, duration: 420 });
export const reduced = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches;
export const scrollBehavior = () => (reduced() ? 'auto' : 'smooth');

const run = (targets, params) => (reduced() || !targets ? null : animate(targets, params));

export const heroIn = (root) => [
  run(root.querySelectorAll('h1 span'), { opacity: [0, 1], translateY: ['0.6em', '0em'], duration: 620, delay: stagger(38), ease: OUT }),
  run(root.querySelectorAll('.hero-sub, .dashboard'), { opacity: [0, 1], translateY: [22, 0], duration: 640, delay: stagger(110, { start: 260 }), ease: OUT }),
];

export const riseIn = (el, delay = 0) => run(el, { opacity: [0, 1], translateY: [26, 0], duration: 520, delay, ease: OUT });
export const popIn = (el) => run(el, { opacity: [0, 1], scale: [0.94, 1], duration: 420, ease: soft });
export const press = (el) => run(el, { scale: [0.92, 1], duration: 380, ease: soft });
export const spinIn = (el) => run(el, { rotate: [-70, 0], scale: [0.6, 1], duration: 420, ease: soft });
export const bump = (els) => run(els, { scale: [1.35, 1], duration: 460, ease: soft });

export function drawRing(circle, from, to, duration = 900) {
  const offset = String(1 - to);
  if (reduced()) {
    circle.style.strokeDashoffset = offset;
    return null;
  }
  return animate(circle, { strokeDashoffset: [1 - from, 1 - to], duration, ease: 'out(4)' });
}

export function countTo(el, from, to) {
  if (reduced() || from === to) {
    el.textContent = to;
    return null;
  }
  const state = { n: from };
  return animate(state, { n: to, duration: 800, ease: 'out(4)', onUpdate: () => { el.textContent = Math.round(state.n); } });
}

export function slideThumb(thumb, target, instant) {
  return animate(thumb, {
    translateX: target.offsetLeft, width: target.offsetWidth,
    duration: instant || reduced() ? 0 : 420, ease: soft,
  });
}

export function openHeight(el, fromHeight) {
  return run(el, {
    height: [fromHeight, el.offsetHeight], duration: 320, ease: OUT,
    onComplete: () => { el.style.height = ''; },
  });
}

export function collapse(el, done) {
  if (reduced() || !el) {
    done();
    return;
  }
  el.style.overflow = 'hidden';
  animate(el, {
    opacity: 0, height: [el.offsetHeight, 0], paddingTop: 0, paddingBottom: 0, marginTop: 0,
    duration: 260, ease: OUT, onComplete: done,
  });
}

// 常駐在頁面上的浮動元件：滑入、滑出
export function setShown(el, shown, distance = 90) {
  return animate(el, {
    translateY: shown ? 0 : distance, opacity: shown ? 1 : 0,
    duration: reduced() ? 0 : 420, ease: shown ? soft : OUT,
  });
}

export const slidePanel = (el, dir) => run(el, { opacity: [0, 1], translateX: [dir * 36, 0], duration: 380, ease: OUT });

// 篩選時，留下的卡片滑到新位置，新出現的卡片升起。只處理畫面內的卡片
const inViewport = (rect) => rect.bottom > 0 && rect.top < window.innerHeight;
export function recordCards(root) {
  const tops = new Map();
  for (const card of root.querySelectorAll('.story')) {
    const rect = card.getBoundingClientRect();
    if (rect.top > window.innerHeight) break;
    if (inViewport(rect)) tops.set(card, rect.top);
  }
  return tops;
}
export function rearrangeCards(root, before) {
  if (reduced()) return;
  let i = 0;
  for (const [card, top] of recordCards(root)) {
    const old = before.get(card);
    if (old === undefined) riseIn(card, i * 45);
    else if (Math.abs(old - top) > 1) animate(card, { translateY: [old - top, 0], opacity: 1, duration: 460, ease: soft });
    seen.add(card);
    i += 1;
  }
}

// 換色時新主題從按鈕位置擴散開來；不支援的瀏覽器直接換
export function switchTheme(button, apply) {
  if (reduced() || !document.startViewTransition) {
    apply();
    return;
  }
  const { left, top, width, height } = button.getBoundingClientRect();
  const x = left + width / 2;
  const y = top + height / 2;
  const radius = Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y));
  document.startViewTransition(apply).ready.then(() => {
    document.documentElement.animate(
      { clipPath: [`circle(0 at ${x}px ${y}px)`, `circle(${radius}px at ${x}px ${y}px)`] },
      { duration: 520, easing: 'cubic-bezier(0.4, 0, 0.2, 1)', pseudoElement: '::view-transition-new(root)' },
    );
  }).catch(() => {});
}

// 離屏卡片高度是估計值，捲動結束後若有偏差再補正一次
export function centerOn(el) {
  el.scrollIntoView({ behavior: scrollBehavior(), block: 'center' });
  window.addEventListener('scrollend', () => {
    const rect = el.getBoundingClientRect();
    const target = Math.max(0, (window.innerHeight - rect.height) / 2);
    if (Math.abs(rect.top - target) > 60) el.scrollIntoView({ behavior: scrollBehavior(), block: 'center' });
  }, { once: true });
}

// 收入選題時，一顆光點從按鈕飛向選題庫數字
export function flyToLibrary(from) {
  const target = [...document.querySelectorAll('[data-library-count]')].find((el) => el.offsetParent);
  if (reduced() || !target || !from) return;
  const a = from.getBoundingClientRect();
  const b = target.getBoundingClientRect();
  const dot = document.createElement('i');
  dot.className = 'fly-dot';
  dot.style.left = `${a.left + a.width / 2 - 7}px`;
  dot.style.top = `${a.top + a.height / 2 - 7}px`;
  document.body.append(dot);
  animate(dot, {
    translateX: { to: b.left + b.width / 2 - a.left - a.width / 2, ease: 'inOut(2)' },
    translateY: { to: b.top + b.height / 2 - a.top - a.height / 2, ease: 'in(2)' },
    scale: [1, 0.5],
    duration: 520,
    onComplete: () => {
      dot.remove();
      bump(target);
    },
  });
}

export const frameLoop = (onFrame) => createTimer({ frameRate: 30, onUpdate: (t) => onFrame(t.currentTime / 1000) });
export const easeValue = (state, to) => animate(state, { value: to, duration: 1400, ease: 'inOut(2)' });

// 卡片第一次進入畫面時才播放進場
const seen = new WeakSet();
let observer = null;
const callbacks = new WeakMap();
export function onFirstView(el, callback) {
  observer ||= new IntersectionObserver((entries) => {
    entries.filter((e) => e.isIntersecting).forEach((e, i) => {
      observer.unobserve(e.target);
      if (seen.has(e.target)) return;
      seen.add(e.target);
      callbacks.get(e.target)?.(i * 60);
    });
  });
  callbacks.set(el, callback);
  observer.observe(el);
  return () => observer.unobserve(el);
}
