import { useEffect, useRef, useState } from 'react';
import { Trophy } from 'lucide-react';
import { money } from '../utils/format.js';

const reduced = () => typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;

/** Counts smoothly from the previous value to the new one. */
export function useCountUp(value, duration = 900) {
  const [shown, setShown] = useState(reduced() ? value : 0);
  const from = useRef(0);
  useEffect(() => {
    const target = Number(value) || 0;
    if (reduced()) {
      setShown(target);
      return undefined;
    }
    const start = performance.now();
    const origin = from.current;
    let raf;
    const tick = (t) => {
      const k = Math.min(1, (t - start) / duration);
      const eased = 1 - Math.pow(1 - k, 3);
      setShown(origin + (target - origin) * eased);
      if (k < 1) raf = requestAnimationFrame(tick);
      else from.current = target;
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [value, duration]);
  return shown;
}

const whole = new Intl.NumberFormat('en-IN', { maximumFractionDigits: 0 });

/** Big rupee figure with a separate currency glyph and counting animation. */
export function AnimatedMoney({ value, className = '', decimals = false }) {
  const v = useCountUp(value);
  const neg = v < 0;
  return (
    <span className={className} aria-label={money(value)}>
      {neg && '−'}
      <span className="cur">₹</span>
      {decimals ? Math.abs(v).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) : whole.format(Math.abs(Math.round(v)))}
    </span>
  );
}

/** Circular progress ring (used on the red hero). */
export function ProgressRing({ value = 0, size = 168, stroke = 14, label = 'of target' }) {
  const r = (size - stroke) / 2;
  const c = 2 * Math.PI * r;
  const [p, setP] = useState(0);
  useEffect(() => {
    const id = requestAnimationFrame(() => setP(Math.max(0, Math.min(100, value))));
    return () => cancelAnimationFrame(id);
  }, [value]);
  return (
    <div className="ring" style={{ width: size, height: size }} role="img" aria-label={`${Math.round(value)}% ${label}`}>
      <svg width={size} height={size}>
        <defs>
          <linearGradient id="goldGrad" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#ffe29a" />
            <stop offset="1" stopColor="#f5a524" />
          </linearGradient>
        </defs>
        <circle className="ring-track" cx={size / 2} cy={size / 2} r={r} fill="none" strokeWidth={stroke} />
        <circle className="ring-fill" cx={size / 2} cy={size / 2} r={r} fill="none" strokeWidth={stroke} strokeLinecap="round" strokeDasharray={c} strokeDashoffset={c * (1 - p / 100)} />
      </svg>
      <div className="ring-center">
        <div>
          <div className="p">{Math.round(value)}%</div>
          <div className="l">{label}</div>
        </div>
      </div>
    </div>
  );
}

const COLORS = ['#ffd36b', '#ffffff', '#ff9bb8', '#f5a524', '#ffe9b0'];

/** Full-screen achievement moment with falling coins and confetti. */
export function Celebration({ open, title, message, onClose }) {
  useEffect(() => {
    if (!open) return undefined;
    const onKey = (e) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open, onClose]);
  if (!open) return null;
  const pieces = reduced() ? [] : Array.from({ length: 46 }, (_, i) => i);
  return (
    <div className="celebrate" role="dialog" aria-modal="true" aria-label={title} onClick={onClose}>
      <div className="confetti" aria-hidden="true">
        {pieces.map((i) =>
          i % 4 === 0 ? (
            <i key={i} className="coin" style={{ left: `${(i * 23) % 100}%`, animationDuration: `${2.4 + (i % 5) * 0.5}s`, animationDelay: `${(i % 9) * 0.12}s` }}>
              ₹
            </i>
          ) : (
            <i key={i} style={{ left: `${(i * 37) % 100}%`, background: COLORS[i % COLORS.length], animationDuration: `${2 + (i % 6) * 0.45}s`, animationDelay: `${(i % 11) * 0.1}s` }} />
          )
        )}
      </div>
      <div className="celebrate-card" onClick={(e) => e.stopPropagation()}>
        <div className="trophy">
          <Trophy size={40} />
        </div>
        <h2>{title}</h2>
        <p>{message}</p>
        <button className="btn btn-white btn-lg" style={{ marginTop: 24 }} onClick={onClose} autoFocus>
          Keep going
        </button>
      </div>
    </div>
  );
}
