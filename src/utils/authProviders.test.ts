import { describe, expect, it } from 'vitest';
import { shouldShowGoogleSignIn } from './authProviders';

describe('shouldShowGoogleSignIn', () => {
  it('muestra el botón en la web', () => {
    expect(shouldShowGoogleSignIn(false)).toBe(true);
  });

  it('oculta el botón en la APK (el redirect pierde el estado)', () => {
    expect(shouldShowGoogleSignIn(true)).toBe(false);
  });
});
