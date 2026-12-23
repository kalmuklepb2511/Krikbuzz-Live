/** Thin fetch wrapper. Errors carry `.status` so callers can react to 401. */
export async function api(path, { token, ...opts } = {}) {
  const r = await fetch('/api' + path, { ...opts, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) } });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) {
    const e = new Error(r.status === 401 ? 'Please log in or register first.' : j.error || 'Error ' + r.status);
    e.status = r.status;
    throw e;
  }
  return j;
}
export const post = (path, token, body) => api(path, { method: 'POST', token, body: JSON.stringify(body) });
