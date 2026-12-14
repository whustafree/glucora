import { useEffect, useMemo, useSyncExternalStore } from 'react';

/**
 * Opt-in privacy lock for Glucora.
 *
 * Storage / security model (intentional trade-off):
 *  - The PIN is stored in localStorage as a salted FNV-1a 32-bit hash. This is
 *    NOT cryptography: it only stops casual shoulder-surfing / someone opening
 *    the app briefly. It is deliberately cheap, dependency-free and reversible
 *    only by knowing the PIN. Do not reuse this hash for account security or
 *    to protect the health data itself (Firestore rules / auth do that).
 *  - Nothing is enabled until the user explicitly configures a PIN in
 *    Settings, so existing installs are unaffected.
 *  - Auto-lock on app background is active only while a PIN is configured.
 */

const PIN_KEY = 'diabetes-app-app-lock-pin';
export const PIN_MIN_LENGTH = 4;
export const PIN_MAX_LENGTH = 6;
const MAX_ATTEMPTS = 5;
const COOLDOWN_MS = 30_000;

export interface AppLockSnapshot {
  /** A PIN has been configured (the lock is opt-in). */
  enabled: boolean;
  /** The unlock screen must be shown. */
  locked: boolean;
  /** The "create PIN" screen must be shown. */
  setup: boolean;
  attempts: number;
  /** Timestamp (ms) until which unlock attempts are paused. */
  cooldownUntil: number;
}

export interface AppLockController extends AppLockSnapshot {
  /** Validates (4-6 digits) and stores the PIN. Returns false if invalid. */
  setPin: (pin: string) => boolean;
  /** Removes the PIN and disables the lock completely. */
  clearPin: () => void;
  /** Open the PIN creation UI (called from Settings). */
  beginSetup: () => void;
  /** Close the PIN creation UI without saving. */
  cancelSetup: () => void;
  /** Immediately show the unlock screen (if a PIN is configured). */
  lock: () => void;
  /** Try a PIN. Returns true on success. */
  unlock: (pin: string) => boolean;
  /** Unlock after a successful native biometric prompt. */
  unlockWithBiometric: () => void;
  /** Milliseconds left in the temporary lockout (0 when none). */
  getCooldownMs: () => number;
}

function readStoredHash(): string | null {
  try {
    if (typeof localStorage === 'undefined') return null;
    return localStorage.getItem(PIN_KEY);
  } catch {
    return null;
  }
}

/** Simple, non-cryptographic hash — sufficient for a local privacy screen only. */
export function hashPin(pin: string): string {
  const input = `glucora-app-lock-v1:${pin}`;
  let hash = 2166136261;
  for (let i = 0; i < input.length; i += 1) {
    hash = Math.imul(hash ^ input.charCodeAt(i), 16777619);
  }
  return (hash >>> 0).toString(16).padStart(8, '0');
}

function isValidPin(pin: string): boolean {
  return new RegExp(`^\\d{${PIN_MIN_LENGTH},${PIN_MAX_LENGTH}}$`).test(pin);
}

function initialSnapshot(): AppLockSnapshot {
  const enabled = readStoredHash() !== null;
  return { enabled, locked: enabled, setup: false, attempts: 0, cooldownUntil: 0 };
}

// One shared store, so App.tsx and SettingsPage can each call useAppLock()
// without prop-drilling the controller through the component tree.
let snapshot: AppLockSnapshot = initialSnapshot();
const listeners = new Set<() => void>();

function commit(patch: Partial<AppLockSnapshot>): void {
  snapshot = { ...snapshot, ...patch };
  listeners.forEach(listener => listener());
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
}

function getSnapshot(): AppLockSnapshot {
  return snapshot;
}

function setPin(pin: string): boolean {
  if (!isValidPin(pin)) return false;
  try {
    localStorage.setItem(PIN_KEY, hashPin(pin));
  } catch {
    return false;
  }
  commit({ enabled: true, locked: false, setup: false, attempts: 0, cooldownUntil: 0 });
  return true;
}

function clearPin(): void {
  try {
    localStorage.removeItem(PIN_KEY);
  } catch {
    /* almacenamiento no disponible */
  }
  commit({ enabled: false, locked: false, setup: false, attempts: 0, cooldownUntil: 0 });
}

function beginSetup(): void {
  commit({ setup: true, locked: false, attempts: 0, cooldownUntil: 0 });
}

function cancelSetup(): void {
  commit({ setup: false });
}

function lock(): void {
  if (snapshot.enabled) commit({ locked: true, attempts: 0, cooldownUntil: 0 });
}

function unlock(pin: string): boolean {
  if (!snapshot.enabled) {
    commit({ locked: false, setup: false });
    return true;
  }

  const now = Date.now();
  let attempts = snapshot.cooldownUntil && now >= snapshot.cooldownUntil
    ? 0
    : snapshot.attempts;

  if (snapshot.cooldownUntil && now < snapshot.cooldownUntil) return false;

  if (readStoredHash() === hashPin(pin)) {
    commit({ locked: false, setup: false, attempts: 0, cooldownUntil: 0 });
    return true;
  }

  attempts += 1;
  const cooldownUntil = attempts >= MAX_ATTEMPTS ? now + COOLDOWN_MS : 0;
  commit({ attempts, cooldownUntil });
  return false;
}

function unlockWithBiometric(): void {
  if (snapshot.enabled) commit({ locked: false, setup: false, attempts: 0, cooldownUntil: 0 });
}

function getCooldownMs(): number {
  return Math.max(0, snapshot.cooldownUntil - Date.now());
}

const actions = {
  setPin,
  clearPin,
  beginSetup,
  cancelSetup,
  lock,
  unlock,
  unlockWithBiometric,
  getCooldownMs,
};

export function useAppLock(): AppLockController {
  const state = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);

  // Private-by-default behaviour: backgrounding the app hides the screen.
  useEffect(() => {
    if (typeof document === 'undefined') return;
    const onVisibilityChange = () => {
      if (document.visibilityState === 'hidden' && snapshot.enabled) lock();
    };
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => document.removeEventListener('visibilitychange', onVisibilityChange);
  }, []);

  return useMemo(() => ({ ...state, ...actions }), [state]);
}

export default useAppLock;
