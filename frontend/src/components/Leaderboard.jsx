export default function Leaderboard({ rows }) {
  return (
    <section className="card" aria-labelledby="h-lb">
      <h2 id="h-lb">🏆 Leaderboard</h2>
      {rows.length === 0 && <p className="mut small">No scored predictions yet.</p>}
      <ol id="lb">
        {rows.map((r, i) => (
          <li key={r.user_id}><span>{i + 1}. {r.name}</span><b>{r.points} pts</b></li>
        ))}
      </ol>
    </section>
  );
}
