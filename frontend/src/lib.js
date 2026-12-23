export const MATCH = 'demo';
export const OVERS = 5;

/** The over fans can predict right after this ball (mirrors the server's rule: open until the first delivery of an over). */
export function nextOpen(b) {
  if (b.inningsEnd) return { innings: b.innings + 1, over: 0 };
  const overDone = b.legal && b.totalLegalBalls % 6 === 0;
  if (overDone) return { innings: b.innings, over: b.over + 1 };
  return b.over + 1 >= OVERS ? { innings: b.innings + 1, over: 0 } : { innings: b.innings, over: b.over + 1 };
}

/** Text + css class for the chip on each ball (never colour alone). */
export function ballLabel(b) {
  if (b.wicket) return { t: 'W', c: 'w', aria: 'wicket' };
  if (b.kind === 'wide') return { t: 'Wd', c: 'x', aria: 'wide' };
  if (b.kind === 'noball') return { t: 'Nb', c: 'x', aria: 'no ball' };
  if (b.batterRuns === 6) return { t: '6', c: 's', aria: 'six' };
  if (b.batterRuns === 4) return { t: '4', c: 'f', aria: 'four' };
  return { t: String(b.runs), c: '', aria: `${b.runs} runs` };
}
