import { useNavigate, Link } from 'react-router-dom';
import { ArrowRight } from 'lucide-react';
import logoBrand from '../assets/brand/logo-horizontal.svg';
import CoinJar from '../components/CoinJar.jsx';
import { markIntroSeen } from '../components/ProtectedRoute.jsx';

const RAIN = Array.from({ length: 14 }, (_, i) => ({
  left: (i * 37) % 100,
  size: 18 + ((i * 7) % 5) * 10,
  duration: 12 + ((i * 5) % 9) * 2,
  delay: -((i * 3) % 17),
}));

export default function Welcome() {
  const navigate = useNavigate();
  const go = (to) => {
    markIntroSeen();
    navigate(to);
  };
  return (
    <div className="splash">
      <div className="rupee-rain" aria-hidden="true">
        {RAIN.map((r, i) => (
          <span key={i} style={{ left: `${r.left}%`, fontSize: r.size, animationDuration: `${r.duration}s`, animationDelay: `${r.delay}s` }}>
            ₹
          </span>
        ))}
      </div>
      <div className="splash-top">
        <span />
        <Link to="/login" className="link" onClick={markIntroSeen}>
          Log in
        </Link>
      </div>
      <div className="splash-main">
        <div>
          <img src={logoBrand} alt="SpendWise" className="splash-logo" />
          <h1>
            Every rupee
            <br />
            <em>counts.</em>
          </h1>
          <p className="lead">Small decisions today. Bigger possibilities tomorrow. SpendWise turns everyday choices into savings you can see.</p>
          <div className="cta">
            <button className="btn btn-white" onClick={() => go('/register')}>
              Start Your Journey <ArrowRight size={18} />
            </button>
            <button className="btn btn-ghost link" style={{ color: 'rgba(255,255,255,.85)' }} onClick={() => go('/login')}>
              I already have an account
            </button>
          </div>
        </div>
        <CoinJar />
      </div>
      <div className="splash-taglines">
        <span>Save small. Build big.</span>
        <span>Spend smart. Save smarter.</span>
        <span>Every rupee has a purpose.</span>
      </div>
    </div>
  );
}
