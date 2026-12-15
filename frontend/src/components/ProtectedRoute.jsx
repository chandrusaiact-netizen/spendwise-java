import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext.jsx';
import { LogoFull } from './Logo.jsx';

const INTRO_KEY = 'sw-intro-seen';
export const hasSeenIntro = () => {
  try {
    return localStorage.getItem(INTRO_KEY) === '1';
  } catch {
    return true;
  }
};
export const markIntroSeen = () => {
  try {
    localStorage.setItem(INTRO_KEY, '1');
  } catch {
    /* ignore */
  }
};

export function BootScreen() {
  return (
    <div className="full-center" style={{ background: 'var(--brand-grad)' }} aria-busy="true" aria-label="Loading SpendWise">
      <div style={{ animation: 'pop .6s var(--ease-out)' }}>
        <LogoFull height={150} />
      </div>
    </div>
  );
}

/** Signed-in area. First-time users are sent to onboarding once. */
export function ProtectedRoute() {
  const { status, user } = useAuth();
  const location = useLocation();
  if (status === 'loading') return <BootScreen />;
  if (status !== 'authenticated') return <Navigate to={hasSeenIntro() ? '/login' : '/welcome'} replace state={{ from: location }} />;
  const onboarding = location.pathname === '/onboarding';
  if (!user.onboardingCompleted && !onboarding) return <Navigate to="/onboarding" replace />;
  if (user.onboardingCompleted && onboarding) return <Navigate to="/dashboard" replace />;
  return <Outlet />;
}

/** After logging in, people return to the page they first asked for. */
export function GuestRoute() {
  const { status } = useAuth();
  const location = useLocation();
  if (status === 'loading') return <BootScreen />;
  if (status === 'authenticated') return <Navigate to={location.state?.from?.pathname || '/dashboard'} replace />;
  return <Outlet />;
}

/** "/" — returning users go straight in; first-time visitors see the intro. */
export function RootRedirect() {
  const { status } = useAuth();
  if (status === 'loading') return <BootScreen />;
  if (status === 'authenticated') return <Navigate to="/dashboard" replace />;
  return <Navigate to={hasSeenIntro() ? '/login' : '/welcome'} replace />;
}
