import { VenueDatePipe } from './venue-date.pipe';

describe('VenueDatePipe', () => {
  const pipe = new VenueDatePipe();

  it('formats a date-only string without shifting days due to local timezone', () => {
    const result = pipe.transform('2026-12-16');
    expect(result).toContain('Dec');
    expect(result).toContain('16');
    expect(result).toContain('2026');
  });

  it('returns an empty string for missing input', () => {
    expect(pipe.transform(null)).toBe('');
    expect(pipe.transform(undefined)).toBe('');
  });
});
