import { useEffect, useRef, useState } from 'react';
import { Volume2, VolumeX } from 'lucide-react';

/**
 * A small rigid-body simulation of Indian coins dropping into a glass jar.
 *
 * Physics: gravity, air drag, coin–coin and coin–glass collisions with
 * restitution (bounce) and Coulomb friction, angular velocity from friction
 * (so coins spin and roll), positional correction so coins stack, and resting
 * damping so the pile settles instead of jittering. Fixed 240 Hz sub-steps.
 *
 * Coins follow the real series: ₹1, ₹2, ₹5 (stainless steel / nickel-brass),
 * ₹10 (bimetallic, brass centre in a steel ring) and ₹20 (12-sided, brass ring
 * with a steel centre). Relative sizes match their real diameters.
 */

const COINS = [
  { value: 1, d: 20, kind: 'steel', weight: 18 },
  { value: 2, d: 23, kind: 'steel', weight: 20 },
  { value: 5, d: 25, kind: 'brass', weight: 26 },
  { value: 10, d: 27, kind: 'bi10', weight: 24 },
  { value: 20, d: 27, kind: 'bi20', weight: 12 },
];
const TOTAL_WEIGHT = COINS.reduce((s, c) => s + c.weight, 0);
const pickCoin = (rnd) => {
  let t = rnd * TOTAL_WEIGHT;
  for (const c of COINS) if ((t -= c.weight) <= 0) return c;
  return COINS[0];
};

const STEEL = ['#f4f6f8', '#cfd5db', '#8e98a3'];
const BRASS = ['#fbe7a6', '#e0b04e', '#9a6a17'];

/* ------------------------------- coin sprites ------------------------------- */

function metalGradient(g, r, [hi, mid, lo]) {
  const grad = g.createRadialGradient(-r * 0.4, -r * 0.45, r * 0.05, 0, 0, r * 1.05);
  grad.addColorStop(0, hi);
  grad.addColorStop(0.55, mid);
  grad.addColorStop(1, lo);
  return grad;
}

function polygon(g, r, sides) {
  g.beginPath();
  for (let i = 0; i < sides; i += 1) {
    const a = (i / sides) * Math.PI * 2 - Math.PI / 2;
    g[i ? 'lineTo' : 'moveTo'](Math.cos(a) * r, Math.sin(a) * r);
  }
  g.closePath();
}

function makeSprite(coin, r, dpr) {
  const pad = r * 0.35;
  const size = Math.ceil((r * 2 + pad * 2) * dpr);
  const cv = document.createElement('canvas');
  cv.width = size;
  cv.height = size;
  const g = cv.getContext('2d');
  g.scale(dpr, dpr);
  g.translate(r + pad, r + pad);

  const outer = coin.kind === 'bi10' ? STEEL : coin.kind === 'steel' ? STEEL : BRASS;
  const inner = coin.kind === 'bi10' ? BRASS : coin.kind === 'bi20' ? STEEL : outer;
  const shape = (rr) => (coin.kind === 'bi20' ? polygon(g, rr, 12) : (g.beginPath(), g.arc(0, 0, rr, 0, Math.PI * 2)));

  // contact shadow (baked, slightly below the coin)
  g.save();
  g.filter = `blur(${r * 0.12}px)`;
  g.fillStyle = 'rgba(30,0,8,0.45)';
  g.beginPath();
  g.arc(0, r * 0.1, r * 1.0, 0, Math.PI * 2);
  g.fill();
  g.restore();

  // body + milled rim
  shape(r);
  g.fillStyle = metalGradient(g, r, outer);
  g.fill();
  g.lineWidth = r * 0.06;
  g.strokeStyle = 'rgba(0,0,0,0.28)';
  g.stroke();
  if (coin.kind !== 'bi20') {
    g.save();
    g.strokeStyle = 'rgba(255,255,255,0.18)';
    g.lineWidth = r * 0.05;
    for (let i = 0; i < 60; i += 1) {
      const a = (i / 60) * Math.PI * 2;
      g.beginPath();
      g.moveTo(Math.cos(a) * r * 0.93, Math.sin(a) * r * 0.93);
      g.lineTo(Math.cos(a) * r * 0.99, Math.sin(a) * r * 0.99);
      g.stroke();
    }
    g.restore();
  }

  // recessed field (lit from top-left, so the recess is darker top-left)
  const fieldR = coin.kind.startsWith('bi') ? r * 0.66 : r * 0.82;
  shape(fieldR);
  if (inner !== outer) {
    g.fillStyle = metalGradient(g, fieldR, inner);
    g.fill();
  }
  const rec = g.createLinearGradient(-fieldR, -fieldR, fieldR, fieldR);
  rec.addColorStop(0, 'rgba(0,0,0,0.16)');
  rec.addColorStop(0.5, 'rgba(0,0,0,0)');
  rec.addColorStop(1, 'rgba(255,255,255,0.22)');
  g.fillStyle = rec;
  g.fill();
  g.lineWidth = r * 0.035;
  g.strokeStyle = 'rgba(0,0,0,0.22)';
  g.stroke();

  // embossed denomination
  const emboss = (text, y, px, weight = 700) => {
    g.font = `${weight} ${px}px Poppins, Inter, system-ui, sans-serif`;
    g.textAlign = 'center';
    g.textBaseline = 'middle';
    g.fillStyle = 'rgba(255,255,255,0.65)';
    g.fillText(text, -px * 0.04, y - px * 0.05);
    g.fillStyle = 'rgba(0,0,0,0.35)';
    g.fillText(text, px * 0.05, y + px * 0.06);
    g.fillStyle = inner === BRASS ? '#c99632' : '#b3bcc6';
    g.fillText(text, 0, y);
  };
  emboss(String(coin.value), r * 0.1, r * (coin.value >= 10 ? 0.72 : 0.86));
  emboss('₹', -r * 0.48, r * 0.3, 600);

  // specular glint
  const spec = g.createRadialGradient(-r * 0.45, -r * 0.5, 0, -r * 0.45, -r * 0.5, r * 0.7);
  spec.addColorStop(0, 'rgba(255,255,255,0.55)');
  spec.addColorStop(1, 'rgba(255,255,255,0)');
  shape(r);
  g.fillStyle = spec;
  g.fill();

  return { canvas: cv, half: r + pad };
}

/* ------------------------------- jar geometry ------------------------------- */

function buildJar(W, H) {
  const jw = Math.min(W * 0.7, H * 0.62);
  const cx = W / 2;
  const L = cx - jw / 2;
  const R = cx + jw / 2;
  const neckW = jw * 0.6;
  const nL = cx - neckW / 2;
  const nR = cx + neckW / 2;
  const lipY = H * 0.12;
  const shoulderY = H * 0.2;
  const bodyY = H * 0.29;
  const bottom = H * 0.92;
  const cr = jw * 0.13;

  // Inner glass surface as line segments (coins collide with these).
  const pts = [[nL, lipY], [nL, shoulderY], [L, bodyY], [L, bottom - cr]];
  for (let i = 1; i <= 5; i += 1) {
    const a = Math.PI - (i / 5) * (Math.PI / 2);
    pts.push([L + cr + Math.cos(a) * cr, bottom - cr + Math.sin(a) * cr]);
  }
  pts.push([R - cr, bottom]);
  for (let i = 1; i <= 5; i += 1) {
    const a = Math.PI / 2 - (i / 5) * (Math.PI / 2);
    pts.push([R - cr + Math.cos(a) * cr, bottom - cr + Math.sin(a) * cr]);
  }
  pts.push([R, bodyY], [nR, shoulderY], [nR, lipY]);
  const segs = [];
  for (let i = 0; i < pts.length - 1; i += 1) segs.push([...pts[i], ...pts[i + 1]]);
  return { pts, segs, cx, L, R, nL, nR, lipY, shoulderY, bodyY, bottom, jw };
}

/* --------------------------------- physics --------------------------------- */

const E_COIN = 0.32; // restitution, metal on metal
const E_GLASS = 0.38;
const MU = 0.3; // friction
const SLOP = 0.25;

function resolve(a, b, nx, ny, pen, e, hit) {
  // a may be static (null). Normal points from a to b.
  const ima = a ? a.im : 0;
  const imb = b.im;
  const ira = a ? a.r : 0;
  const rbx = -nx * b.r;
  const rby = -ny * b.r;
  const rax = nx * ira;
  const ray = ny * ira;
  const vax = a ? a.vx - a.w * ray : 0;
  const vay = a ? a.vy + a.w * rax : 0;
  const vbx = b.vx - b.w * rby;
  const vby = b.vy + b.w * rbx;
  const rvx = vbx - vax;
  const rvy = vby - vay;
  const vn = rvx * nx + rvy * ny;

  // positional correction so stacked coins don't sink into each other
  const corr = (Math.max(pen - SLOP, 0) * 0.8) / (ima + imb);
  if (a) {
    a.x -= nx * corr * ima;
    a.y -= ny * corr * ima;
  }
  b.x += nx * corr * imb;
  b.y += ny * corr * imb;
  b.contact = true;
  if (a) a.contact = true;
  if (vn > 0) return;

  const rest = vn < -40 ? e : 0;
  const jn = (-(1 + rest) * vn) / (ima + imb);
  const tx = -ny;
  const ty = nx;
  const vt = rvx * tx + rvy * ty;
  const kt = ima + imb + ira * ira * (a ? a.iI : 0) + b.r * b.r * b.iI;
  let jt = -vt / kt;
  const maxF = MU * jn;
  if (jt > maxF) jt = maxF;
  if (jt < -maxF) jt = -maxF;
  const px = jn * nx + jt * tx;
  const py = jn * ny + jt * ty;
  b.vx += px * imb;
  b.vy += py * imb;
  b.w += (rbx * py - rby * px) * b.iI;
  if (a) {
    a.vx -= px * ima;
    a.vy -= py * ima;
    a.w -= (rax * py - ray * px) * a.iI;
  }
  if (hit && jn * imb > 120) hit(jn * imb);
}

function stepWorld(world, dt, hit) {
  const { coins, jar, g } = world;
  for (const c of coins) {
    c.vy += g * dt;
    const drag = 1 - 0.15 * dt;
    c.vx *= drag;
    c.vy *= drag;
    c.x += c.vx * dt;
    c.y += c.vy * dt;
    c.a += c.w * dt;
    c.contact = false;
  }
  for (let it = 0; it < 4; it += 1) {
    for (let i = 0; i < coins.length; i += 1) {
      const a = coins[i];
      for (let j = i + 1; j < coins.length; j += 1) {
        const b = coins[j];
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const rr = a.r + b.r;
        const d2 = dx * dx + dy * dy;
        if (d2 >= rr * rr || d2 === 0) continue;
        const d = Math.sqrt(d2);
        resolve(a, b, dx / d, dy / d, rr - d, E_COIN, it === 0 ? hit : null);
      }
      for (const [x1, y1, x2, y2] of jar.segs) {
        const ex = x2 - x1;
        const ey = y2 - y1;
        const t = Math.max(0, Math.min(1, ((a.x - x1) * ex + (a.y - y1) * ey) / (ex * ex + ey * ey)));
        const px = x1 + ex * t;
        const py = y1 + ey * t;
        const dx = a.x - px;
        const dy = a.y - py;
        const d2 = dx * dx + dy * dy;
        if (d2 >= a.r * a.r || d2 === 0) continue;
        const d = Math.sqrt(d2);
        resolve(null, a, dx / d, dy / d, a.r - d, E_GLASS, it === 0 ? hit : null);
      }
    }
  }
  // resting contact: bleed off tiny motions so the pile comes to rest
  for (const c of coins) {
    if (!c.contact) continue;
    c.w *= 0.985;
    if (Math.abs(c.vx) + Math.abs(c.vy) < 12) {
      c.vx *= 0.9;
      c.vy *= 0.9;
      c.w *= 0.9;
    }
  }
}

/* --------------------------------- sound --------------------------------- */

function makeClink() {
  const Ctx = window.AudioContext || window.webkitAudioContext;
  if (!Ctx) return null;
  const ctx = new Ctx();
  let last = 0;
  return {
    ctx,
    play(strength) {
      const now = ctx.currentTime;
      if (now - last < 0.035) return;
      last = now;
      const vol = Math.min(0.12, strength / 9000);
      const base = 2600 + Math.random() * 1800;
      [1, 1.47, 2.09].forEach((m, i) => {
        const o = ctx.createOscillator();
        const gn = ctx.createGain();
        o.type = 'sine';
        o.frequency.value = base * m;
        gn.gain.setValueAtTime(vol / (i + 1), now);
        gn.gain.exponentialRampToValueAtTime(0.0001, now + 0.12 + i * 0.05);
        o.connect(gn).connect(ctx.destination);
        o.start(now);
        o.stop(now + 0.25);
      });
    },
  };
}

/* -------------------------------- component -------------------------------- */

const reducedMotion = () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
const fmt = new Intl.NumberFormat('en-IN');

export default function CoinJar() {
  const wrapRef = useRef(null);
  const canvasRef = useRef(null);
  const worldRef = useRef(null);
  const soundRef = useRef(null);
  const [total, setTotal] = useState(0);
  const [count, setCount] = useState(0);
  const [full, setFull] = useState(false);
  const [sound, setSound] = useState(false);
  const soundOn = useRef(false);
  soundOn.current = sound;

  useEffect(() => {
    const canvas = canvasRef.current;
    const wrap = wrapRef.current;
    const ctx = canvas.getContext('2d');
    let W = 0;
    let H = 0;
    let dpr = 1;
    let raf = 0;
    let visible = true;
    let lastT = 0;
    let nextDrop = 0;
    let seed = 7;
    const rand = () => ((seed = (seed * 16807) % 2147483647) - 1) / 2147483646;
    const world = { coins: [], jar: null, g: 0, base: 0, sprites: new Map(), capacity: 0, counted: 0 };
    worldRef.current = world;

    function layout() {
      const rect = wrap.getBoundingClientRect();
      const oldW = W;
      const oldH = H;
      W = rect.width;
      H = rect.height;
      dpr = Math.min(window.devicePixelRatio || 1, 2);
      canvas.width = Math.round(W * dpr);
      canvas.height = Math.round(H * dpr);
      world.jar = buildJar(W, H);
      world.g = H * 5.2; // ~9.8 m/s² for a jar about 20 cm tall
      world.base = world.jar.jw / 13;
      world.sprites.clear();
      for (const c of COINS) world.sprites.set(c.value, makeSprite(c, (world.base * c.d) / 25, dpr));
      const innerArea = (world.jar.R - world.jar.L) * (world.jar.bottom - world.jar.bodyY);
      world.capacity = Math.floor((innerArea * 0.78) / (Math.PI * world.base * world.base));
      if (oldW && oldH) {
        for (const c of world.coins) {
          c.x *= W / oldW;
          c.y *= H / oldH;
          c.r = (world.base * c.coin.d) / 25;
        }
      }
    }

    function addCoin(x) {
      const j = world.jar;
      const coin = pickCoin(rand());
      const r = (world.base * coin.d) / 25;
      const xMin = j.nL + r + 1;
      const xMax = j.nR - r - 1;
      const m = coin.d * coin.d;
      world.coins.push({
        coin,
        r,
        x: Math.max(xMin, Math.min(xMax, x ?? xMin + rand() * (xMax - xMin))),
        y: -r * 2,
        vx: (rand() - 0.5) * W * 0.15,
        vy: H * 0.4,
        a: rand() * Math.PI * 2,
        w: (rand() - 0.5) * 14,
        im: 1 / m,
        iI: 1 / (0.5 * m * r * r),
        counted: false,
      });
      if (world.coins.length >= world.capacity) setFull(true);
    }

    function countLanded() {
      let changed = false;
      for (const c of world.coins) {
        if (!c.counted && c.y > world.jar.bodyY) {
          c.counted = true;
          world.counted += c.coin.value;
          changed = true;
        }
      }
      if (changed) {
        setTotal(world.counted);
        setCount(world.coins.filter((c) => c.counted).length);
      }
    }

    function drawJarBack() {
      const j = world.jar;
      // floor shadow
      const sh = ctx.createRadialGradient(j.cx, j.bottom + 6, 4, j.cx, j.bottom + 6, j.jw * 0.62);
      sh.addColorStop(0, 'rgba(30,0,8,0.45)');
      sh.addColorStop(1, 'rgba(30,0,8,0)');
      ctx.fillStyle = sh;
      ctx.fillRect(j.L - j.jw * 0.2, j.bottom - 10, j.jw * 1.4, 40);
      // back glass
      ctx.beginPath();
      j.pts.forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo'](x, y));
      ctx.closePath();
      const bg = ctx.createLinearGradient(j.L, 0, j.R, 0);
      bg.addColorStop(0, 'rgba(255,255,255,0.10)');
      bg.addColorStop(0.5, 'rgba(255,255,255,0.03)');
      bg.addColorStop(1, 'rgba(255,255,255,0.09)');
      ctx.fillStyle = bg;
      ctx.fill();
    }

    function drawJarFront() {
      const j = world.jar;
      const t = Math.max(3, j.jw * 0.022); // glass thickness
      // glass walls
      ctx.beginPath();
      j.pts.forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo'](x, y));
      ctx.lineJoin = 'round';
      ctx.lineCap = 'round';
      ctx.lineWidth = t;
      ctx.strokeStyle = 'rgba(255,255,255,0.42)';
      ctx.stroke();
      ctx.lineWidth = 1;
      ctx.strokeStyle = 'rgba(255,255,255,0.75)';
      ctx.stroke();
      // thick glass base
      ctx.fillStyle = 'rgba(255,255,255,0.16)';
      ctx.fillRect(j.L + j.jw * 0.1, j.bottom, j.jw * 0.8, t * 1.6);
      // lip (rolled rim seen slightly from above)
      ctx.beginPath();
      ctx.ellipse(j.cx, j.lipY, (j.nR - j.nL) / 2 + t, t * 1.4, 0, 0, Math.PI * 2);
      ctx.lineWidth = t * 0.9;
      ctx.strokeStyle = 'rgba(255,255,255,0.6)';
      ctx.stroke();
      // specular reflections on the curved glass
      const hl = ctx.createLinearGradient(j.L, 0, j.L + j.jw * 0.22, 0);
      hl.addColorStop(0, 'rgba(255,255,255,0)');
      hl.addColorStop(0.35, 'rgba(255,255,255,0.32)');
      hl.addColorStop(1, 'rgba(255,255,255,0)');
      ctx.fillStyle = hl;
      ctx.beginPath();
      ctx.roundRect(j.L + j.jw * 0.06, j.bodyY + 14, j.jw * 0.09, (j.bottom - j.bodyY) * 0.7, 20);
      ctx.fill();
      ctx.fillStyle = 'rgba(255,255,255,0.14)';
      ctx.beginPath();
      ctx.roundRect(j.R - j.jw * 0.1, j.bodyY + 26, j.jw * 0.035, (j.bottom - j.bodyY) * 0.5, 10);
      ctx.fill();
    }

    function render() {
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, W, H);
      drawJarBack();
      for (const c of world.coins) {
        const s = world.sprites.get(c.coin.value);
        ctx.save();
        ctx.translate(c.x, c.y);
        ctx.rotate(c.a);
        ctx.drawImage(s.canvas, -s.half, -s.half, s.half * 2, s.half * 2);
        ctx.restore();
      }
      // glass tint over the coins inside
      ctx.save();
      ctx.beginPath();
      world.jar.pts.forEach(([x, y], i) => ctx[i ? 'lineTo' : 'moveTo'](x, y));
      ctx.closePath();
      ctx.clip();
      ctx.fillStyle = 'rgba(255,240,245,0.06)';
      ctx.fillRect(0, 0, W, H);
      ctx.restore();
      drawJarFront();
    }

    const hit = (s) => soundOn.current && soundRef.current?.play(s);

    function frame(t) {
      raf = requestAnimationFrame(frame);
      if (!visible) {
        lastT = t;
        return;
      }
      const dt = Math.min(0.05, lastT ? (t - lastT) / 1000 : 0.016);
      lastT = t;
      const autoTarget = Math.min(world.capacity * 0.55, 34);
      if (t > nextDrop && world.coins.length < autoTarget) {
        addCoin();
        nextDrop = t + (world.coins.length < 12 ? 260 : 900) + rand() * 300;
      }
      const sub = Math.ceil(dt / (1 / 240));
      for (let i = 0; i < sub; i += 1) stepWorld(world, dt / sub, hit);
      countLanded();
      render();
    }

    layout();
    world.drop = (clientX) => {
      if (world.coins.length >= world.capacity) return;
      const rect = canvas.getBoundingClientRect();
      addCoin(clientX != null ? clientX - rect.left : undefined);
    };

    if (reducedMotion()) {
      // Settle a pile off-screen and show a still image.
      for (let i = 0; i < 30; i += 1) {
        addCoin();
        for (let k = 0; k < 60; k += 1) stepWorld(world, 1 / 240);
      }
      for (let k = 0; k < 1200; k += 1) stepWorld(world, 1 / 240);
      countLanded();
      render();
      world.drop = () => {};
    } else {
      raf = requestAnimationFrame(frame);
    }

    const ro = new ResizeObserver(() => {
      layout();
      render();
    });
    ro.observe(wrap);
    const io = new IntersectionObserver(([e]) => (visible = e.isIntersecting && !document.hidden));
    io.observe(wrap);
    const onVis = () => (visible = !document.hidden);
    document.addEventListener('visibilitychange', onVis);
    // Fonts load after first paint; redraw coin faces with Poppins.
    document.fonts?.ready.then(() => {
      layout();
      render();
    });

    return () => {
      cancelAnimationFrame(raf);
      ro.disconnect();
      io.disconnect();
      document.removeEventListener('visibilitychange', onVis);
      soundRef.current?.ctx.close();
    };
  }, []);

  function drop(e) {
    if (!soundRef.current && sound) soundRef.current = makeClink();
    worldRef.current?.drop(e?.clientX);
  }

  function toggleSound() {
    if (!soundRef.current) soundRef.current = makeClink();
    soundRef.current?.ctx.resume();
    setSound((s) => !s);
  }

  return (
    <div className="coinjar">
      <div ref={wrapRef} className="coinjar-stage" onPointerDown={drop}>
        <canvas ref={canvasRef} role="img" aria-label={`A glass jar holding ${count} coins worth ₹${fmt.format(total)}`} />
      </div>
      <div className="coinjar-meta">
        <div>
          <div className="coinjar-total num">₹{fmt.format(total)}</div>
          <div className="coinjar-sub">
            {count} coin{count === 1 ? '' : 's'} · {full ? 'Jar full. Small amounts add up.' : 'Tap the jar to drop a coin'}
          </div>
        </div>
        <div className="row" style={{ gap: 6 }}>
          <button type="button" className="coinjar-btn" onClick={() => drop()} disabled={full}>
            Drop a coin
          </button>
          <button type="button" className="coinjar-btn icon" onClick={toggleSound} aria-pressed={sound} aria-label={sound ? 'Mute coin sounds' : 'Play coin sounds'}>
            {sound ? <Volume2 size={16} /> : <VolumeX size={16} />}
          </button>
        </div>
      </div>
    </div>
  );
}
