import { describe, expect, it } from 'vitest';
import { sanitizeRedirectPath } from './createPortalRouter';

describe('sanitizeRedirectPath', () => {
  const fallback = '/workspace';

  it('rejects non-strings, empty strings, relative paths, and external/protocol-relative URLs', () => {
    expect(sanitizeRedirectPath(undefined, fallback)).toBe(fallback);
    expect(sanitizeRedirectPath(null, fallback)).toBe(fallback);
    expect(sanitizeRedirectPath(123, fallback)).toBe(fallback);
    expect(sanitizeRedirectPath(['/timetable'], fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('   ', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('workspace', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('//evil.example.com/steal', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath(' //evil.example.com', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('https://evil.example.com/login', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('/login', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('/login?redirect=/admin', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('/register', fallback)).toBe(fallback);
    expect(sanitizeRedirectPath('/forgot-password', fallback)).toBe(fallback);
  });

  it('accepts and trims valid internal portal paths', () => {
    expect(sanitizeRedirectPath('/timetable?termId=2', fallback)).toBe('/timetable?termId=2');
    expect(sanitizeRedirectPath('  /progress#results  ', fallback)).toBe('/progress#results');
  });
});
