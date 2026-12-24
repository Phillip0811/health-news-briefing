// 晨霧絲綢：以日期為種子的粒子帶。演算法說明見 web/ART.md
function seededRandom(text) {
  let h = 2166136261;
  for (const ch of text) h = Math.imul(h ^ ch.charCodeAt(0), 16777619);
  return () => {
    h = (h + 0x6d2b79f5) | 0;
    let t = Math.imul(h ^ (h >>> 15), 1 | h);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const PALETTES = {
  light: [[65, 94, 238], [150, 130, 250], [255, 150, 120], [255, 190, 90]],
  dark: [[120, 150, 255], [185, 166, 255], [255, 171, 148], [255, 214, 130]],
};
const SHADES = 24;

function mix(stops, t) {
  const x = Math.min(0.9999, Math.max(0, t)) * (stops.length - 1);
  const i = Math.floor(x);
  return stops[i].map((v, c) => Math.round(v + (stops[i + 1][c] - v) * (x - i)));
}

export function createSilk(date) {
  const random = seededRandom(date);
  const sheets = [0, 1, 2].map((n) => ({
    level: 0.5 + n * 0.17 + (random() - 0.5) * 0.08,
    height: 0.15 + random() * 0.07,
    width: 0.13 + random() * 0.07,
    freq: 0.7 + random() * 0.6,
    phase: random() * Math.PI * 2,
    twist: 0.8 + random() * 0.9,
    pace: (0.1 + random() * 0.07) * (n % 2 ? -1 : 1),
    hue: random() * 0.35,
  }));

  return function draw(ctx, w, h, time, energy, theme) {
    ctx.clearRect(0, 0, w, h);
    const threads = w < 600 ? 26 : 34;
    const points = Math.min(210, Math.round(w / 5.5));
    // 依色階分批繪製，避免每顆粒子都切換顏色
    const batches = Array.from({ length: SHADES }, () => []);
    const tau = Math.PI * 2;

    for (const s of sheets) {
      const lift = s.height * (1 + energy * 0.5);
      for (let i = 0; i < threads; i += 1) {
        const v = i / (threads - 1) - 0.5;
        for (let j = 0; j < points; j += 1) {
          // 粒子沿著絲線流動，錯開半格讓紋理更細
          const u = ((j + (i % 2) * 0.5) / points + time * 0.006 * (1 + energy)) % 1;
          const wave = Math.sin(u * tau * s.freq + s.phase + time * s.pace);
          const fold = Math.cos(u * tau * s.twist + s.phase * 1.7 - time * s.pace * 0.8 + v * 1.4);
          const ripple = Math.sin(u * 9 + v * 5 + time * 0.35) * 0.012 * (1 + energy * 2);
          const y = (s.level + wave * lift + v * s.width * (0.25 + 0.95 * fold) + ripple) * h;
          const x = (u * 1.1 - 0.05 + v * 0.05 * fold) * w;
          const shade = u * 0.65 + s.hue + v * 0.12 + fold * 0.08;
          batches[Math.min(SHADES - 1, Math.max(0, Math.floor(shade * SHADES)))].push(x, y);
        }
      }
    }
    batches.forEach((batch, b) => {
      const [r, g, bl] = mix(PALETTES[theme], b / (SHADES - 1));
      ctx.fillStyle = `rgba(${r},${g},${bl},${theme === 'dark' ? 0.6 : 0.5})`;
      for (let k = 0; k < batch.length; k += 2) ctx.fillRect(batch[k], batch[k + 1], 1.3, 1.3);
    });
  };
}
