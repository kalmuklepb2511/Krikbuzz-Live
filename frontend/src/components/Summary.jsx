export default function Summary({ summaries }) {
  return (
    <section className="card" aria-labelledby="h-sum">
      <h2 id="h-sum">📋 Innings summary</h2>
      {summaries.length === 0 && <p className="mut small">Available when an innings ends.</p>}
      <ul>
        {summaries.map((s) => (
          <li key={s.innings}>
            <b>Innings {s.innings}</b>
            <ul>{s.lines.map((l, i) => <li className="cm" key={i}>• {l}</li>)}</ul>
          </li>
        ))}
      </ul>
    </section>
  );
}
