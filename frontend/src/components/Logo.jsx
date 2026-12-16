import logoFull from '../assets/brand/logo-full.svg';
import logoMark from '../assets/brand/logo-mark.svg';
import wordmark from '../assets/brand/wordmark.svg';

/**
 * The approved SpendWise artwork from Illustrator (Asset 1.svg): white wallet icon,
 * white "spend" (outlined from Thonburi) and yellow (#ffcc2a) script "wise". It is designed for
 * the red brand background, so on light/dark surfaces it sits on a red gradient tile.
 */

/** Icon only. `variant="light"` = already on red, so no tile. */
export function LogoMark({ size = 36, variant = 'brand' }) {
  if (variant === 'light') return <img src={logoMark} alt="" width={size} height={size} className="brand-mark" />;
  return (
    <span className="logo-tile brand-mark" style={{ width: size, height: size }} aria-hidden="true">
      <img src={logoMark} alt="" />
    </span>
  );
}

export function Wordmark({ height = 26 }) {
  return <img src={wordmark} alt="SpendWise" className="wordmark-img" style={{ height }} />;
}

/** Full stacked logo exactly as designed (icon above "spend wise"). */
export function LogoFull({ height = 120, style }) {
  return <img src={logoFull} alt="SpendWise" style={{ height, width: 'auto', display: 'block', ...style }} />;
}

/** Horizontal lockup: icon + wordmark. On app surfaces it sits on a red pill. */
export default function Logo({ showName = true, size = 36, variant }) {
  if (variant === 'light') {
    return (
      <span className="logo-lockup bare" aria-label="SpendWise">
        <LogoMark size={size} variant="light" />
        {showName && <Wordmark height={size * 0.78} />}
      </span>
    );
  }
  return (
    <span className="logo-lockup" aria-label="SpendWise">
      <LogoMark size={size - 6} variant="light" />
      {showName && <Wordmark height={(size - 6) * 0.8} />}
    </span>
  );
}
