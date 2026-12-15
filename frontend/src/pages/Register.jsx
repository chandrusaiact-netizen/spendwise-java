import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthLayout from '../layouts/AuthLayout.jsx';
import { Button, Field } from '../components/ui.jsx';
import { useAuth } from '../context/AuthContext.jsx';
import { parseError } from '../services/api.js';

export function validateRegistration(f) {
  const v = {};
  if (f.name.trim().length < 2) v.name = 'Name must be at least 2 characters';
  if (!/^\S+@\S+\.\S+$/.test(f.email)) v.email = 'Enter a valid email address';
  if (f.password.length < 8) v.password = 'Password must be at least 8 characters';
  else if (!/[A-Za-z]/.test(f.password) || !/\d/.test(f.password)) v.password = 'Use at least one letter and one number';
  if (f.confirmPassword !== f.password) v.confirmPassword = 'Passwords do not match';
  return v;
}

export default function Register() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: '', email: '', password: '', confirmPassword: '' });
  const [errors, setErrors] = useState({});
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function submit(e) {
    e.preventDefault();
    const v = validateRegistration(form);
    setErrors(v);
    if (Object.keys(v).length) return;
    setLoading(true);
    setError('');
    try {
      await register(form);
      navigate('/onboarding', { replace: true });
    } catch (err) {
      const p = parseError(err);
      setError(p.message);
      setErrors(p.fields);
    } finally {
      setLoading(false);
    }
  }

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }));
  return (
    <AuthLayout>
      <form className="auth-form" onSubmit={submit} noValidate>
        <div>
          <h1>Create your account</h1>
          <p className="muted" style={{ marginTop: 6 }}>Start tracking your money in under a minute.</p>
        </div>
        {error && <div className="alert alert-error" role="alert">{error}</div>}
        <Field label="Full name" htmlFor="name" error={errors.name}>
          <input id="name" autoComplete="name" className={`input ${errors.name ? 'invalid' : ''}`} value={form.name} onChange={set('name')} />
        </Field>
        <Field label="Email" htmlFor="email" error={errors.email}>
          <input id="email" type="email" autoComplete="email" className={`input ${errors.email ? 'invalid' : ''}`} value={form.email} onChange={set('email')} />
        </Field>
        <Field label="Password" htmlFor="password" error={errors.password} hint="At least 8 characters, with a letter and a number">
          <input id="password" type="password" autoComplete="new-password" className={`input ${errors.password ? 'invalid' : ''}`} value={form.password} onChange={set('password')} />
        </Field>
        <Field label="Confirm password" htmlFor="confirmPassword" error={errors.confirmPassword}>
          <input id="confirmPassword" type="password" autoComplete="new-password" className={`input ${errors.confirmPassword ? 'invalid' : ''}`} value={form.confirmPassword} onChange={set('confirmPassword')} />
        </Field>
        <Button type="submit" loading={loading} className="btn-primary btn-block">
          Create account
        </Button>
        <p className="muted" style={{ textAlign: 'center' }}>
          Already have an account? <Link to="/login">Log in</Link>
        </p>
      </form>
    </AuthLayout>
  );
}
