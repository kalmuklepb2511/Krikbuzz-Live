export default function Hero({ latest, conn, alerts }) {
  const b = latest;
  return (
    <section className="hero" aria-label="Scoreboard">
      <div>
        <div className="live">
          <i /> LIVE · DEMO MATCH {conn !== 'live' && <span className="mut" role="status">· {conn}…</span>}
        </div>
        <h1>India <small>vs</small> Australia</h1>
        <div className="mut small">Always-live simulated match · Ball updates every 3 seconds{b && ` · Innings ${b.innings}`}</div>
        <button className="out small" style={{ marginTop: '.7rem' }} onClick={alerts.toggle} aria-pressed={alerts.on}>
          🔔 Wicket alerts{alerts.on ? ' on' : ''}
        </button>
        {alerts.note && <div className="small err" role="status">{alerts.note}</div>}
      </div>
      <div className="sc" aria-live="polite">
        <div className="big">{b ? `${b.totalRuns}/${b.totalWickets}` : '0/0'}</div>
        <div>{b ? b.overs : '0.0'} overs</div>
        <div className="g">CRR {b ? b.runRate.toFixed(2) : '0.00'}</div>
      </div>
    </section>
  );
}
