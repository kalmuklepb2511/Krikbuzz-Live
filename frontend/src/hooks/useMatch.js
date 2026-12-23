import { useCallback, useEffect, useRef, useState } from 'react';
import { api } from '../api';
import { MATCH as M, nextOpen } from '../lib';

/**
 * All live state for the match. Realtime contract: the socket is opened with `since=<last seq seen>`, so after any drop
 * the server replays every missed ball in order before live ones; `addBall` ignores anything already seen.
 */
export function useMatch() {
  const [balls, setBalls] = useState([]); // newest first
  const [latest, setLatest] = useState(null);
  const [commentary, setCommentary] = useState({});
  const [next, setNext] = useState(null);
  const [leaderboard, setLeaderboard] = useState([]);
  const [summaries, setSummaries] = useState([]);
  const [chat, setChat] = useState([]);
  const [conn, setConn] = useState('connecting');
  const [alert, setAlert] = useState('');
  const [loading, setLoading] = useState(true);
  const last = useRef(0);
  const cache = useRef([]);

  const addBall = useCallback((b) => {
    if (b.seq <= last.current) return;
    last.current = b.seq;
    setLatest(b); setNext(nextOpen(b));
    setBalls((p) => [b, ...p].slice(0, 60));
    if (b.commentary) setCommentary((c) => ({ ...c, [b.seq]: b.commentary }));
    cache.current = [...cache.current, b].slice(-30); // offline scorecard
    try { localStorage.setItem('cache', JSON.stringify(cache.current)); } catch { /* storage full or disabled */ }
  }, []);
  const loadLeaderboard = useCallback(() => api(`/matches/${M}/leaderboard`).then((r) => setLeaderboard(r.leaderboard)).catch(() => {}), []);
  const addSummary = useCallback((innings, lines) => setSummaries((p) => (p.some((s) => s.innings === innings) ? p : [{ innings, lines }, ...p].slice(0, 5))), []);

  useEffect(() => {
    let ws, timer, retry = 0, stopped = false;

    const connect = () => {
      if (stopped) return;
      ws = new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws?matchId=${M}&since=${last.current}`);
      ws.onopen = () => { retry = 0; setConn('live'); setAlert(''); };
      ws.onmessage = (e) => {
        const m = JSON.parse(e.data);
        if (m.type === 'ball') addBall(m);
        else if (m.type === 'commentary') setCommentary((c) => ({ ...c, [m.seq]: m.text }));
        else if (m.type === 'chat') setChat((p) => [...p, m].slice(-100));
        else if (m.type === 'leaderboard') loadLeaderboard();
        else if (m.type === 'summary') addSummary(m.innings, m.highlights);
      };
      ws.onclose = () => { if (stopped) return; setConn('reconnecting'); timer = setTimeout(connect, Math.min(1000 * 2 ** retry++, 8000)); };
    };

    const load = async () => {
      try {
        const s = await api(`/matches/${M}/state`);
        setBalls([]);
        if (s.lastBall) {
          last.current = Math.max(0, s.lastBall.seq - 30);
          (await api(`/matches/${M}/balls?since=${last.current}`)).balls.forEach(addBall);
        }
        setNext(s.nextOpen); setLoading(false);
        loadLeaderboard();
        api(`/matches/${M}/summaries`).then((r) => [...r.summaries].reverse().forEach((x) => addSummary(x.innings, x.text.split('\n')))).catch(() => {});
        api(`/matches/${M}/chat`).then((r) => setChat(r.messages)).catch(() => {});
        connect();
      } catch (e) {
        setConn('offline');
        setAlert(navigator.onLine ? `Could not load the match (${e.message}). Retrying…` : 'You are offline — showing the last saved scorecard.');
        setBalls([]); last.current = 0;
        try { JSON.parse(localStorage.getItem('cache') || '[]').forEach(addBall); } catch { /* ignore a corrupt cache */ }
        setLoading(false);
        timer = setTimeout(load, 3000);
      }
    };

    load();
    return () => { stopped = true; clearTimeout(timer); if (ws) ws.close(); };
  }, [addBall, addSummary, loadLeaderboard]);

  return { balls, latest, commentary, next, leaderboard, summaries, chat, conn, alert, loading, dismissAlert: () => setAlert('') };
}
