import { useEffect, useState } from 'react';

/** Browser/service-worker notification for each fresh wicket (works while the page or installed app is running). */
export function useWicketAlerts(latest) {
  const supported = typeof Notification !== 'undefined';
  const [on, setOn] = useState(() => supported && localStorage.getItem('n') === '1' && Notification.permission === 'granted');
  const [note, setNote] = useState('');

  useEffect(() => {
    if (!on || !latest || !latest.wicket || Date.now() - latest.ts > 15000) return;
    const title = `WICKET! ${latest.batter} is out`;
    const opts = { body: `${latest.totalRuns}/${latest.totalWickets} (${latest.overs})`, icon: '/icon.svg', tag: 'w' + latest.seq };
    const fallback = () => { try { new Notification(title, opts); } catch { /* not allowed here */ } };
    if (navigator.serviceWorker) navigator.serviceWorker.ready.then((r) => r.showNotification(title, opts)).catch(fallback); else fallback();
  }, [latest, on]);

  const toggle = async () => {
    setNote('');
    if (!supported) return setNote('Notifications are not supported in this browser.');
    if (on) { localStorage.setItem('n', '0'); return setOn(false); }
    const granted = (await Notification.requestPermission()) === 'granted';
    localStorage.setItem('n', granted ? '1' : '0'); setOn(granted);
    if (!granted) setNote('Notification permission was not granted.');
  };
  return { on, toggle, note };
}
