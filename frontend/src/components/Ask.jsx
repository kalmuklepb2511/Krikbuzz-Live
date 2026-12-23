import { useRef, useState } from 'react';
import { post } from '../api';
import { MATCH } from '../lib';

const SR = typeof window !== 'undefined' ? window.SpeechRecognition || window.webkitSpeechRecognition : null;

export default function Ask({ token, onError }) {
  const [q, setQ] = useState('');
  const [ans, setAns] = useState('');
  const busy = useRef(false);

  const ask = async (question, speak) => {
    if (!question.trim() || busy.current) return;
    busy.current = true; setAns('Thinking…');
    try {
      const a = (await post(`/matches/${MATCH}/ask`, token, { question })).answer;
      setAns(a);
      if (speak && 'speechSynthesis' in window) speechSynthesis.speak(new SpeechSynthesisUtterance(a));
    } catch (e) { setAns(e.message); } finally { busy.current = false; }
  };
  const listen = () => {
    const r = new SR(); r.lang = 'en-IN';
    r.onresult = (e) => { const t = e.results[0][0].transcript; setQ(t); ask(t, true); };
    r.onerror = () => onError('Voice input failed. Check microphone permission.');
    r.start();
  };
  return (
    <section className="card" aria-labelledby="h-ask">
      <h2 id="h-ask">✨ Ask the Match</h2>
      <form className="row" onSubmit={(e) => { e.preventDefault(); ask(q, false); }}>
        <input value={q} onChange={(e) => setQ(e.target.value)} aria-label="Question" placeholder="Who has scored the most runs?" maxLength={300} required />
        <button className="pri">Ask AI</button>
        {SR && <button type="button" className="out" onClick={listen} aria-label="Ask by voice">🎤</button>}
      </form>
      <div className="mut" aria-live="polite" style={{ marginTop: '.6rem' }}>{ans}</div>
    </section>
  );
}
