import { describe, expect, it } from 'vitest';
import { ballLabel, nextOpen } from './lib';

const ball = (o) => ({ innings: 1, over: 0, legal: true, totalLegalBalls: 1, inningsEnd: false, kind: 'run', runs: 1, batterRuns: 1, wicket: false, ...o });

describe('nextOpen', () => {
  it('mid-over: the following over is the next open one', () => expect(nextOpen(ball({ over: 2, totalLegalBalls: 15 }))).toEqual({ innings: 1, over: 3 }));
  it('after the 6th legal ball the upcoming over is open right away', () => expect(nextOpen(ball({ over: 2, totalLegalBalls: 18 }))).toEqual({ innings: 1, over: 3 }));
  it('a wide on the 6th delivery does not complete the over', () => expect(nextOpen(ball({ over: 2, legal: false, totalLegalBalls: 18 }))).toEqual({ innings: 1, over: 3 }));
  it('last over, mid-over: next open is over 0 of the next innings', () => expect(nextOpen(ball({ over: 4, totalLegalBalls: 27 }))).toEqual({ innings: 2, over: 0 }));
  it('innings end moves to the next innings', () => expect(nextOpen(ball({ over: 4, totalLegalBalls: 30, inningsEnd: true }))).toEqual({ innings: 2, over: 0 }));
});

describe('ballLabel', () => {
  it('labels wickets, extras and boundaries with text', () => {
    expect(ballLabel(ball({ wicket: true })).t).toBe('W');
    expect(ballLabel(ball({ kind: 'wide' })).t).toBe('Wd');
    expect(ballLabel(ball({ kind: 'noball' })).t).toBe('Nb');
    expect(ballLabel(ball({ batterRuns: 6 })).t).toBe('6');
    expect(ballLabel(ball({ batterRuns: 4 })).t).toBe('4');
    expect(ballLabel(ball({ runs: 2, batterRuns: 2 })).t).toBe('2');
  });
});
