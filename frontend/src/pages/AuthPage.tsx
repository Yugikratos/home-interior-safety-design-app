import { FormEvent, useState } from 'react';
import { api } from '../api';
import type { UserSession } from '../types';
import { saveSession } from '../utils/apiClient';

const features = [
  ['01', 'Auto-detect rooms from blueprint images'],
  ['02', 'Drag, resize, and auto-arrange furniture'],
  ['03', 'Live layout scores with exit-path safety checks'],
  ['04', 'Printable design and safety summary']
];

export function AuthPage({ onAuth }: { onAuth: (session: UserSession) => void }) {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  function switchMode(next: 'login' | 'register') {
    setMode(next);
    setError('');
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const session = mode === 'login'
        ? await api.login({ email, password })
        : await api.register({ name, email, password });
      saveSession(session);
      onAuth(session);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <main className="auth-page">
      <div className="auth-layout">
        <aside className="auth-showcase">
          <div className="brand-block">
            <div className="brand-mark">HD</div>
            <div>
              <strong>HomeDesign Pro</strong>
              <span>Interior planning suite</span>
            </div>
          </div>
          <h1>Design safer, smarter homes.</h1>
          <p>Upload a blueprint, map your rooms, arrange furniture, and get spatial design and safety recommendations in minutes.</p>
          <ul className="auth-feature-list">
            {features.map(([num, text]) => (
              <li key={num}><span>{num}</span>{text}</li>
            ))}
          </ul>
        </aside>
        <section className="auth-panel">
          <h2>{mode === 'login' ? 'Welcome back' : 'Create your account'}</h2>
          <p>{mode === 'login' ? 'Sign in to continue planning your projects.' : 'Start your first interior design project today.'}</p>
          <div className="tabs" role="tablist">
            <button type="button" role="tab" aria-selected={mode === 'login'} className={mode === 'login' ? 'active' : ''} onClick={() => switchMode('login')}>Login</button>
            <button type="button" role="tab" aria-selected={mode === 'register'} className={mode === 'register' ? 'active' : ''} onClick={() => switchMode('register')}>Register</button>
          </div>
          <form onSubmit={submit} className="stack">
            {mode === 'register' && (
              <label>Name<input value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" placeholder="Your full name" required /></label>
            )}
            <label>Email<input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" placeholder="you@example.com" required /></label>
            <label>
              Password
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                placeholder={mode === 'register' ? 'At least 6 characters' : 'Your password'}
                required
                minLength={6}
              />
            </label>
            {error && <p className="error" role="alert">{error}</p>}
            <button className="primary" type="submit" disabled={submitting}>
              {submitting ? 'Please wait...' : mode === 'login' ? 'Sign in' : 'Create account'}
            </button>
          </form>
        </section>
      </div>
    </main>
  );
}
