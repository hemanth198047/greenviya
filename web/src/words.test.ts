import { describe, expect, it } from 'vitest';
import { MORE } from './words';

describe('translations', () => {
  it('has Hindi and Kannada for every entry, in the right script', () => {
    for (const [english, [hi, kn]] of Object.entries(MORE)) {
      expect(hi, english).toBeTruthy();
      expect(kn, english).toBeTruthy();
      expect(/[\u0C80-\u0CFF]/.test(hi), english).toBe(false);
      expect(/[\u0904-\u0963]/.test(kn), english).toBe(false);
    }
  });
});
