import { fmtDateTime, fmtDuration, fmtFromNow, fmtTime } from './format';

// Built from local parts, so the tests pass in any time zone.
const at = (h: number, m: number, day = 26) => new Date(2026, 11, day, h, m).toISOString();

describe('fmtDateTime', () => {
  it('shows the local date and time', () => {
    expect(fmtDateTime(at(7, 30))).toBe('26 Dec 2026, 07:30');
  });
  it('leaves out the year when asked', () => {
    expect(fmtDateTime(at(13, 5), { year: false })).toBe('26 Dec, 13:05');
  });
  it('is empty without a time', () => {
    expect(fmtDateTime(undefined)).toBe('');
    expect(fmtTime(undefined)).toBe('');
  });
});

describe('fmtFromNow', () => {
  const now = new Date(at(9, 30));
  it('says how far ahead', () => {
    expect(fmtFromNow(at(13, 30), now)).toBe('in 4 hours');
    expect(fmtFromNow(at(10, 30), now)).toBe('in 1 hour');
    expect(fmtFromNow(at(9, 35), now)).toBe('in 5 minutes');
    expect(fmtFromNow(at(9, 30, 28), now)).toBe('in 2 days');
  });
  it('says how long ago', () => {
    expect(fmtFromNow(at(9, 29), now)).toBe('1 minute ago');
    expect(fmtFromNow(at(7, 30), now)).toBe('2 hours ago');
  });
  it('has words for under a minute', () => {
    expect(fmtFromNow(new Date(now.getTime() + 20_000).toISOString(), now)).toBe('in under a minute');
    expect(fmtFromNow(new Date(now.getTime() - 20_000).toISOString(), now)).toBe('just now');
  });
});

describe('fmtDuration', () => {
  it('uses seconds, minutes and hours', () => {
    expect(fmtDuration(400)).toBe('under 1 sec');
    expect(fmtDuration(12_000)).toBe('12 sec');
    expect(fmtDuration(185_000)).toBe('3 min 5 sec');
    expect(fmtDuration(120_000)).toBe('2 min');
    expect(fmtDuration(3_840_000)).toBe('1 hr 4 min');
    expect(fmtDuration(7_200_000)).toBe('2 hr');
  });
});
