import { Suspense, useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  Home, ArrowLeftRight, PiggyBank, Sparkles, CalendarClock, Target, BarChart3, LogOut, Lightbulb, UserRound,
  Menu, PanelLeftClose, PanelLeftOpen, Moon, Sun, Mic, FileUp, Radio,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext.jsx';
import { useTheme } from '../context/ThemeContext.jsx';
import { LiveProvider } from '../context/LiveContext.jsx';
import { CategoriesProvider } from '../context/CategoriesContext.jsx';
import NotificationBell from '../components/NotificationBell.jsx';
import Logo from '../components/Logo.jsx';
import { initials } from '../utils/format.js';
import { Loading } from '../components/ui.jsx';

const NAV = [
  { to: '/dashboard', label: 'Home', icon: Home },
  { to: '/transactions', label: 'Transactions', icon: ArrowLeftRight },
  { to: '/goals', label: 'Goals', icon: Target },
  { to: '/insights', label: 'Insights', icon: Lightbulb },
];
const STATEMENT = { to: '/import', label: 'Bank statement', icon: FileUp };
const LIVE = { to: '/live', label: 'Live updates', icon: Radio };
const PLAN = [
  { to: '/budgets', label: 'Budgets', icon: PiggyBank },
  { to: '/subscriptions', label: 'Subscriptions', icon: CalendarClock },
  { to: '/reports', label: 'Reports', icon: BarChart3 },
];
const BOTTOM = [...NAV, { to: '/settings', label: 'Profile', icon: UserRound }];
const TITLES = [...NAV, ...PLAN, STATEMENT, LIVE, { to: '/assistant', label: 'AI Assistant' }, { to: '/settings', label: 'Profile' }];

export default function AppLayout() {
  const { user, logout } = useAuth();
  const { theme, toggle } = useTheme();
  const navigate = useNavigate();
  const location = useLocation();
  const [collapsed, setCollapsed] = useState(() => {
    try {
      return localStorage.getItem('sw-sidebar') === 'collapsed';
    } catch {
      return false;
    }
  });
  const [mobileOpen, setMobileOpen] = useState(false);

  useEffect(() => setMobileOpen(false), [location.pathname]);
  useEffect(() => {
    try {
      localStorage.setItem('sw-sidebar', collapsed ? 'collapsed' : 'open');
    } catch {
      /* ignore */
    }
  }, [collapsed]);

  const current = TITLES.find((n) => location.pathname.startsWith(n.to));
  const onAssistant = location.pathname.startsWith('/assistant');

  async function handleLogout() {
    await logout();
    navigate('/login');
  }

  const link = ({ to, label, icon: Icon }) => (
    <NavLink key={to} to={to} title={collapsed ? label : undefined}>
      <Icon size={19} />
      <span className="nav-label">{label}</span>
    </NavLink>
  );

  return (
    <LiveProvider>
    <CategoriesProvider>
      <div className="app-shell">
        <aside className={`sidebar ${collapsed ? 'collapsed' : ''} ${mobileOpen ? 'open' : ''}`} aria-label="Main navigation">
          <Link to="/dashboard" className="brand" style={{ textDecoration: 'none' }}>
            <Logo size={50} />
          </Link>
          <nav className="nav">
            {NAV.map(link)}
            {link(STATEMENT)}
            {link(LIVE)}
            <NavLink to="/assistant" className="ai-link" title={collapsed ? 'Ask SpendWise AI' : undefined}>
              <Sparkles size={19} />
              <span className="nav-label">Ask SpendWise AI</span>
            </NavLink>
            <div className="nav-section">Plan</div>
            {PLAN.map(link)}
            <div className="nav-section">Account</div>
            {link({ to: '/settings', label: 'Profile', icon: UserRound })}
            <button className="nav-item" onClick={handleLogout} title={collapsed ? 'Logout' : undefined}>
              <LogOut size={19} />
              <span className="nav-label">Logout</span>
            </button>
          </nav>
          <div className="sidebar-footer desktop-only">
            <button className="nav-item btn btn-ghost btn-block" onClick={() => setCollapsed((c) => !c)} aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'} style={{ justifyContent: collapsed ? 'center' : 'flex-start' }}>
              {collapsed ? <PanelLeftOpen size={18} /> : <PanelLeftClose size={18} />}
              {!collapsed && <span>Collapse</span>}
            </button>
          </div>
        </aside>
        {mobileOpen && <div className="backdrop" onClick={() => setMobileOpen(false)} />}

        <div className={`main ${collapsed ? 'collapsed' : ''}`}>
          <header className="topbar">
            <button className="icon-btn mobile-only" onClick={() => setMobileOpen(true)} aria-label="Open menu">
              <Menu size={20} />
            </button>
            <div className="topbar-title">{current?.label || 'SpendWise'}</div>
            <div className="topbar-spacer" />
            <button className="icon-btn" onClick={toggle} aria-label={`Switch to ${theme === 'dark' ? 'light' : 'dark'} theme`}>
              {theme === 'dark' ? <Sun size={19} /> : <Moon size={19} />}
            </button>
            <NotificationBell />
            <Link to="/settings" className="user-chip" aria-label="Profile">
              <span className="avatar">{initials(user?.name)}</span>
              <span className="name">{user?.name?.split(' ')[0]}</span>
            </Link>
          </header>
          <main className="content" key={location.pathname}>
            <Suspense fallback={<Loading />}>
              <Outlet />
            </Suspense>
          </main>
        </div>

        {!onAssistant && (
          <button className="fab" onClick={() => navigate('/assistant?voice=1')} aria-label="Ask SpendWise AI by voice">
            <Mic size={24} />
          </button>
        )}
        <nav className="bottom-nav" aria-label="Primary">
          {BOTTOM.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to}>
              <Icon size={21} />
              {label}
            </NavLink>
          ))}
        </nav>
      </div>
    </CategoriesProvider>
    </LiveProvider>
  );
}
