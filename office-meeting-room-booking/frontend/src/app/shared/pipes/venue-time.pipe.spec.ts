import { VenueTimePipe } from './venue-time.pipe';

describe('VenueTimePipe', () => {
  const pipe = new VenueTimePipe();

  it('formats a UTC instant in the Los Angeles venue timezone, not the browser timezone', () => {
    // 2026-12-16T17:00:00Z is 09:00 PST (America/Los_Angeles, UTC-8 in December).
    const result = pipe.transform('2026-12-16T17:00:00Z', 'America/Los_Angeles');
    expect(result).toContain('9:00');
    expect(result).toContain('AM');
    expect(result).toContain('PST');
  });

  it('formats the same instant differently for a New York venue', () => {
    const result = pipe.transform('2026-12-16T17:00:00Z', 'America/New_York');
    expect(result).toContain('12:00');
    expect(result).toContain('PM');
    expect(result).toContain('EST');
  });

  it('omits the zone abbreviation when asked', () => {
    const result = pipe.transform('2026-12-16T17:00:00Z', 'America/Los_Angeles', false);
    expect(result).not.toContain('PST');
  });

  it('returns an empty string for missing input', () => {
    expect(pipe.transform(null, 'America/Los_Angeles')).toBe('');
    expect(pipe.transform('2026-12-16T17:00:00Z', '')).toBe('');
  });
});
