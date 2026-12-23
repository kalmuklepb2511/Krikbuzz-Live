import { ballLabel } from '../lib';

export default function Feed({ balls, commentary, loading }) {
  return (
    <section className="card" aria-labelledby="h-feed">
      <div className="hd"><h2 id="h-feed">Ball-by-ball</h2><span className="pill">LIVE FEED</span></div>
      <ol id="feed">
        {loading && <li className="mut">Loading the match…</li>}
        {!loading && balls.length === 0 && <li className="mut">Waiting for the first ball…</li>}
        {balls.map((b) => {
          const l = ballLabel(b);
          return (
            <li key={b.seq}>
              <span className="bn">{b.over}.{b.ball}</span>
              <div>
                <span className={`chip ${l.c}`} aria-label={l.aria}>{l.t}</span>
                {b.bowler} to {b.batter}
                <div className="cm">{commentary[b.seq] || ''}</div>
              </div>
            </li>
          );
        })}
      </ol>
    </section>
  );
}
