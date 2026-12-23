import { useEffect, useState } from 'react';
import { api, post } from '../api';
import { MATCH } from '../lib';

export default function Predict({ token, next, onAuthError }) {
  const [bucket, setBucket] = useState('0-5');
  const [msg, setMsg] = useState(null);
  const [existing, setExisting] = useState(null);
  const [checking, setChecking] = useState(false);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    let active = true;
    setExisting(null);
    setMsg(null);
    if (!token || !next) return () => { active = false; };
    setChecking(true);
    api(`/matches/${MATCH}/predictions/mine?innings=${next.innings}&over=${next.over}`, { token })
      .then((r) => { if (active) setExisting(r.prediction?.bucket ? r.prediction : null); })
      .catch((e) => { if (e.status === 401) onAuthError(); })
      .finally(() => { if (active) setChecking(false); });
    return () => { active = false; };
  }, [token, next?.innings, next?.over, onAuthError]);

  const submit = async () => {
    setMsg(null);
    if (!next || !token || existing || saving) return;
    setSaving(true);
    try {
      await post(`/matches/${MATCH}/predictions`, token, { innings: next.innings, over: next.over, bucket });
      setExisting({ bucket, points: null });
      setMsg({ ok: true, t: `Prediction saved: ${bucket} for over ${next.over + 1}. It is now locked.` });
    } catch (e) {
      setMsg({ ok: false, t: e.message });
      if (e.status === 401) onAuthError();
      // A conflict may mean another tab already submitted. Re-read the server state.
      if (e.status === 409) {
        try {
          const r = await api(`/matches/${MATCH}/predictions/mine?innings=${next.innings}&over=${next.over}`, { token });
          if (r.prediction?.bucket) setExisting(r.prediction);
        } catch { /* keep the original conflict message */ }
      }
    } finally { setSaving(false); }
  };

  return (
    <section className="card" aria-labelledby="h-pred">
      <h2 id="h-pred">🎯 Predict next over</h2>
      <p className="mut small">{next ? `Innings ${next.innings}, over ${next.over + 1} · ` : ''}Choose total runs in that over.</p>
      <label className="sr-only" htmlFor="prediction-bucket">Runs in the next over</label>
      <select id="prediction-bucket" value={bucket} onChange={(e) => setBucket(e.target.value)} aria-label="Runs in the next over" disabled={checking || saving || Boolean(existing)}>
        <option value="0-5">0-5 runs</option><option value="6-10">6-10 runs</option><option value="11+">11+ runs</option>
      </select>
      <div className="row">
        <button className="pri" onClick={submit} disabled={!next || !token || checking || saving || Boolean(existing)}>
          {checking ? 'Checking…' : saving ? 'Submitting…' : existing ? 'Prediction locked' : 'Submit prediction'}
        </button>
        <span className="mut small">10 points exact · 3 points adjacent</span>
      </div>
      {existing && <div role="status" className="small">Your prediction: <strong>{existing.bucket}</strong>{existing.points != null ? ` · ${existing.points} points` : ' · waiting for over completion'}</div>}
      {msg && <div role="status" className={`small ${msg.ok ? '' : 'err'}`}>{msg.t}</div>}
    </section>
  );
}
