import { describe, expect, it, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { validateRegistration } from '../pages/Register.jsx';
import { validateTransaction } from '../components/TransactionForm.jsx';
import { Markdown } from '../utils/markdown.jsx';
import { money, pct, initials } from '../utils/format.js';
import { ProgressBar } from '../components/ui.jsx';

const authState = { status: 'anonymous', user: null, login: vi.fn() };
vi.mock('../context/AuthContext.jsx', () => ({ useAuth: () => authState }));

describe('form validation', () => {
  it('validates registration fields', () => {
    const v = validateRegistration({ name: 'A', email: 'bad', password: 'short', confirmPassword: 'x' });
    expect(Object.keys(v).sort()).toEqual(['confirmPassword', 'email', 'name', 'password']);
    expect(validateRegistration({ name: 'Asha', email: 'a@b.co', password: 'abcdefg1', confirmPassword: 'abcdefg1' })).toEqual({});
    expect(validateRegistration({ name: 'Asha', email: 'a@b.co', password: 'abcdefgh', confirmPassword: 'abcdefgh' }).password).toMatch(/letter and one number/);
  });

  it('validates transactions', () => {
    expect(validateTransaction({ title: ' ', amount: '0', category: '', date: '' })).toEqual({
      title: expect.any(String), amount: expect.any(String), category: expect.any(String), date: expect.any(String),
    });
    expect(validateTransaction({ title: 'Lunch', amount: '120', category: 'Food', date: '2026-01-01' })).toEqual({});
  });
});

describe('formatting', () => {
  it('formats rupees and percentages', () => {
    expect(money(123456.5)).toBe('₹1,23,456.50');
    expect(pct(12.345)).toBe('+12.3%');
    expect(pct(null)).toBe('—');
    expect(initials('Asha Kumar Rao')).toBe('AK');
  });
});

describe('Markdown renderer', () => {
  it('renders bold and lists without injecting HTML', () => {
    render(<div data-testid="md"><Markdown text={'**Actual:** ₹500\n\n- Food\n- <img src=x onerror=alert(1)>'} /></div>);
    expect(screen.getByText('Actual:').tagName).toBe('STRONG');
    expect(screen.getAllByRole('listitem')).toHaveLength(2);
    expect(document.querySelector('img')).toBeNull();
  });
});

describe('ProgressBar', () => {
  it('clamps and colours by threshold', () => {
    const { container, rerender } = render(<ProgressBar value={130} />);
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '100');
    expect(container.querySelector('.progress')).toHaveClass('danger');
    rerender(<ProgressBar value={80} />);
    expect(container.querySelector('.progress')).toHaveClass('warn');
  });
});

describe('routing and auth', () => {
  beforeEach(() => {
    authState.status = 'anonymous';
    authState.login.mockReset();
  });

  const guarded = async (entry = '/dashboard') => {
    const { ProtectedRoute } = await import('../components/ProtectedRoute.jsx');
    return render(
      <MemoryRouter initialEntries={[entry]}>
        <Routes>
          <Route element={<ProtectedRoute />}>
            <Route path="/dashboard" element={<div>Secret dashboard</div>} />
            <Route path="/onboarding" element={<div>Onboarding page</div>} />
          </Route>
          <Route path="/login" element={<div>Login page</div>} />
          <Route path="/welcome" element={<div>Welcome page</div>} />
        </Routes>
      </MemoryRouter>
    );
  };

  it('shows the intro to first-time visitors and login to returning ones', async () => {
    localStorage.removeItem('sw-intro-seen');
    const first = await guarded();
    expect(screen.getByText('Welcome page')).toBeInTheDocument();
    expect(screen.queryByText('Secret dashboard')).not.toBeInTheDocument();
    first.unmount();
    localStorage.setItem('sw-intro-seen', '1');
    await guarded();
    expect(screen.getByText('Login page')).toBeInTheDocument();
  });

  it('sends signed-in users to onboarding only until it is completed', async () => {
    Object.assign(authState, { status: 'authenticated', user: { name: 'A', onboardingCompleted: false } });
    const a = await guarded();
    expect(screen.getByText('Onboarding page')).toBeInTheDocument();
    a.unmount();
    authState.user = { name: 'A', onboardingCompleted: true };
    await guarded('/onboarding');
    expect(screen.getByText('Secret dashboard')).toBeInTheDocument();
    Object.assign(authState, { status: 'anonymous', user: null });
  });

  it('returns people to the page they asked for after login', async () => {
    const { GuestRoute } = await import('../components/ProtectedRoute.jsx');
    Object.assign(authState, { status: 'authenticated', user: { name: 'A', onboardingCompleted: true } });
    const open = (state) => render(
      <MemoryRouter initialEntries={[{ pathname: '/login', state }]}>
        <Routes>
          <Route element={<GuestRoute />}><Route path="/login" element={<div>Login page</div>} /></Route>
          <Route path="/reports" element={<div>Reports page</div>} />
          <Route path="/dashboard" element={<div>Dashboard page</div>} />
        </Routes>
      </MemoryRouter>
    );
    const a = open({ from: { pathname: '/reports' } });
    expect(screen.getByText('Reports page')).toBeInTheDocument();
    a.unmount();
    open(null);
    expect(screen.getByText('Dashboard page')).toBeInTheDocument();
    Object.assign(authState, { status: 'anonymous', user: null });
  });

  it('shows validation errors on the login form without calling the API', async () => {
    const { default: Login } = await import('../pages/Login.jsx');
    render(<MemoryRouter><Login /></MemoryRouter>);
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(screen.getByText('Enter a valid email address')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
    expect(authState.login).not.toHaveBeenCalled();
  });

  it('shows the server error message when login fails', async () => {
    authState.login.mockRejectedValue({ response: { status: 401, data: { error: { message: 'Invalid email or password' } } } });
    const { default: Login } = await import('../pages/Login.jsx');
    render(<MemoryRouter><Login /></MemoryRouter>);
    await userEvent.type(screen.getByLabelText('Email'), 'a@b.co');
    await userEvent.type(screen.getByLabelText('Password'), 'whatever1');
    await userEvent.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
  });
});

describe('voice helpers', () => {
  it('turns markdown answers into natural speech', async () => {
    const { toSpeech } = await import('../hooks/useVoice.js');
    expect(toSpeech('**Actual:** you spent **₹2,450.00** this week')).toBe('Actual: you spent 2,450 rupees this week');
    expect(toSpeech('- Food\n- Travel')).toBe('Food. Travel');
  });
});
