import { Flame, Sparkles, Target } from 'lucide-react';
import { Link } from 'react-router-dom';
import { LogoFull } from '../components/Logo.jsx';

export default function AuthLayout({ children }) {
  return (
    <div className="auth">
      <div className="auth-panel">
        <div className="rupee-rain" aria-hidden="true">
          {[8, 22, 41, 63, 78, 90].map((l, i) => (
            <span key={l} style={{ left: `${l}%`, fontSize: 20 + (i % 3) * 14, animationDuration: `${14 + i * 3}s`, animationDelay: `${-i * 4}s` }}>₹</span>
          ))}
        </div>
        <Link to="/welcome" className="brand" style={{ padding: 0, color: '#fff', textDecoration: 'none', position: 'relative' }}>
          <LogoFull height={96} />
        </Link>
        <div style={{ position: 'relative' }}>
          <h2>
            Every rupee <em>counts.</em>
          </h2>
          <p>Track what comes in, see where it goes, and watch your savings grow towards the things that matter to you.</p>
          <div className="auth-feature">
            <span><Target size={16} /></span> Goals with real progress, not guesses
          </div>
          <div className="auth-feature">
            <span><Flame size={16} /></span> Streaks and milestones that reward good habits
          </div>
          <div className="auth-feature">
            <span><Sparkles size={16} /></span> A voice assistant that reads your actual numbers
          </div>
        </div>
        <p style={{ fontSize: 12, color: 'rgba(255,255,255,.6)', position: 'relative' }}>Save small. Build big. © {new Date().getFullYear()} SpendWise</p>
      </div>
      <div className="auth-form-wrap">{children}</div>
    </div>
  );
}
