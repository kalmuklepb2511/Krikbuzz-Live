import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { post } from '../api';
import { useAuth } from '../auth';

export default function AuthPage({ mode }) {
  const signup = mode === 'signup';
  const { save } = useAuth();
  const go = useNavigate();
  const [f, setF] = useState({ name: '', email: '', password: '' });
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setF({ ...f, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault(); setErr(''); setBusy(true);
    try { const r = await post(`/auth/${mode}`, '', f); save(r.token, r.user); go('/'); }
    catch (x) { setErr(x.message); } finally { setBusy(false); }
  };
  return (
    <section className="card auth">
      <h2>{signup ? 'Register' : 'Log in'}</h2>
      <form onSubmit={submit}>
        {signup && <label>Name<input value={f.name} onChange={set('name')} autoComplete="name" maxLength={50} required /></label>}
        <label>Email<input type="email" value={f.email} onChange={set('email')} autoComplete="email" required /></label>
        <label>Password{signup && ' (6+ characters)'}<input type="password" value={f.password} onChange={set('password')} autoComplete={signup ? 'new-password' : 'current-password'} minLength={signup ? 6 : undefined} required /></label>
        <button className="pri" disabled={busy}>{signup ? 'Create account' : 'Log in'}</button>
        <div className="err small" role="alert">{err}</div>
      </form>
      <p className="mut small">{signup ? <>Already registered? <Link to="/login">Log in</Link></> : <>New here? <Link to="/register">Create an account</Link></>}</p>
    </section>
  );
}
