import { useEffect, useRef, useState } from 'react';
import { KeyRound, Lock, ShieldCheck } from 'lucide-react';
import useAppLock, {
  PIN_MAX_LENGTH,
  PIN_MIN_LENGTH,
  type AppLockController,
} from '../hooks/useAppLock';
import { authenticateWithBiometric, isBiometricAvailable, isBiometricEnabled } from '../utils/biometric';

interface AppLockProps {
  /**
   * Optional controller. Pass the value returned by useAppLock() from App.tsx
   * if the parent wants to share the exact same instance with SettingsPage.
   * When omitted the component creates its own (the store is shared anyway).
   */
  controller?: AppLockController;
}

/**
 * Full-screen privacy lock. Render it once near the root of App.tsx.
 *
 * Wiring (parent-side):
 *   const lock = useAppLock();
 *   // Settings toggle:
 *   <button onClick={lock.enabled ? lock.clearPin : lock.beginSetup}>…</button>
 *   // Root overlay:
 *   <AppLock controller={lock} />
 */
export default function AppLock({ controller }: AppLockProps) {
  const ownController = useAppLock();
  const lock = controller ?? ownController;

  const [pin, setPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [error, setError] = useState('');
  const [, setTick] = useState(0);
  const [biometricReady, setBiometricReady] = useState(false);
  const [biometricBusy, setBiometricBusy] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  const isSetup = lock.setup && !lock.locked;
  const cooldown = Math.ceil(lock.getCooldownMs() / 1000);

  useEffect(() => {
    setPin('');
    setConfirmPin('');
    setError('');
    inputRef.current?.focus();
  }, [lock.locked, lock.setup]);

  useEffect(() => {
    if (!lock.cooldownUntil) return;
    const timer = setInterval(() => setTick(value => value + 1), 1000);
    return () => clearInterval(timer);
  }, [lock.cooldownUntil]);

  useEffect(() => {
    let active = true;
    if (lock.locked && isBiometricEnabled()) {
      void isBiometricAvailable().then(ok => { if (active) setBiometricReady(ok); });
    } else {
      setBiometricReady(false);
    }
    return () => { active = false; };
  }, [lock.locked]);

  if (!lock.locked && !lock.setup) return null;

  const submit = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setError('');

    if (isSetup) {
      if (pin.length < PIN_MIN_LENGTH || pin.length > PIN_MAX_LENGTH) {
        setError(`El PIN debe tener entre ${PIN_MIN_LENGTH} y ${PIN_MAX_LENGTH} dígitos.`);
        return;
      }
      if (pin !== confirmPin) {
        setError('Los PIN no coinciden.');
        return;
      }
      if (!lock.setPin(pin)) setError('No se pudo guardar el PIN. Revisa el almacenamiento.');
      return;
    }

    if (cooldown > 0) {
      setError(`Demasiados intentos. Espera ${cooldown}s.`);
      return;
    }
    if (!lock.unlock(pin)) {
      const remaining = Math.ceil(lock.getCooldownMs() / 1000);
      setError(remaining > 0
        ? `PIN incorrecto. Bloqueado ${remaining}s.`
        : 'PIN incorrecto. Inténtalo de nuevo.');
      setPin('');
    }
  };

  const handleBiometric = async () => {
    setError('');
    setBiometricBusy(true);
    try {
      const ok = await authenticateWithBiometric();
      if (ok) lock.unlockWithBiometric();
      else setError('No se pudo verificar la biometría. Usa tu PIN.');
    } finally {
      setBiometricBusy(false);
    }
  };

  const handleForgot = () => {
    if (typeof window !== 'undefined' &&
        !window.confirm('¿Restablecer el PIN? Se desactivará el bloqueo de privacidad.')) {
      return;
    }
    lock.clearPin();
  };

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center bg-black/75 backdrop-blur-md p-4"
      role="dialog"
      aria-modal="true"
      aria-label={isSetup ? 'Crear PIN de privacidad' : 'Desbloquear Glucora'}
    >
      <form
        onSubmit={submit}
        className="w-full max-w-sm rounded-2xl bg-gray-800 p-6 shadow-2xl animate-[scaleIn_0.2s_ease-out]"
      >
        <div className="mb-5 flex items-center gap-3">
          <div className="flex h-11 w-11 flex-shrink-0 items-center justify-center rounded-xl bg-blue-500/15">
            {isSetup
              ? <ShieldCheck className="h-6 w-6 text-blue-400" />
              : <Lock className="h-6 w-6 text-blue-400" />}
          </div>
          <div>
            <h2 className="text-lg font-bold text-white">
              {isSetup ? 'Crear PIN de privacidad' : 'Glucora bloqueado'}
            </h2>
            <p className="text-xs text-gray-400">
              {isSetup
                ? `Elige ${PIN_MIN_LENGTH} a ${PIN_MAX_LENGTH} dígitos para bloquear el acceso.`
                : 'Introduce tu PIN para continuar.'}
            </p>
          </div>
        </div>

        <label className="mb-1 block text-xs font-medium text-gray-300" htmlFor="app-lock-pin">
          PIN
        </label>
        <div className="relative mb-3">
          <KeyRound className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-500" />
          <input
            ref={inputRef}
            id="app-lock-pin"
            type="password"
            inputMode="numeric"
            autoComplete="off"
            maxLength={PIN_MAX_LENGTH}
            value={pin}
            onChange={event => setPin(event.target.value.replace(/\D/g, ''))}
            placeholder={'•'.repeat(PIN_MIN_LENGTH)}
            className="w-full rounded-xl border border-gray-600 bg-gray-900 py-3 pl-10 pr-3 tracking-[0.4em] text-white outline-none focus:border-blue-500"
          />
        </div>

        {isSetup && (
          <>
            <label className="mb-1 block text-xs font-medium text-gray-300" htmlFor="app-lock-confirm">
              Confirmar PIN
            </label>
            <input
              id="app-lock-confirm"
              type="password"
              inputMode="numeric"
              autoComplete="off"
              maxLength={PIN_MAX_LENGTH}
              value={confirmPin}
              onChange={event => setConfirmPin(event.target.value.replace(/\D/g, ''))}
              placeholder={'•'.repeat(PIN_MIN_LENGTH)}
              className="mb-3 w-full rounded-xl border border-gray-600 bg-gray-900 px-3 py-3 tracking-[0.4em] text-white outline-none focus:border-blue-500"
            />
          </>
        )}

        {error && (
          <p className="mb-3 text-xs text-red-400" role="alert">{error}</p>
        )}

        <div className="flex gap-3">
          {isSetup && (
            <button
              type="button"
              onClick={lock.cancelSetup}
              className="flex-1 rounded-xl bg-gray-700 py-3 font-semibold text-gray-300 transition hover:bg-gray-600"
            >
              Cancelar
            </button>
          )}
          <button
            type="submit"
            disabled={cooldown > 0}
            className="flex flex-1 items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 py-3 font-semibold text-white shadow-lg transition hover:opacity-90 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Lock className="h-4 w-4" />
            {isSetup ? 'Guardar PIN' : cooldown > 0 ? `Espera ${cooldown}s` : 'Desbloquear'}
          </button>
        </div>

        {!isSetup && biometricReady && (
          <button
            type="button"
            onClick={handleBiometric}
            disabled={biometricBusy || cooldown > 0}
            className="mt-3 flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-600/20 py-3 text-sm font-semibold text-emerald-300 transition hover:bg-emerald-600/30 disabled:opacity-50"
          >
            <ShieldCheck className="h-4 w-4" />
            {biometricBusy ? 'Verificando…' : 'Desbloquear con huella/rostro'}
          </button>
        )}

        {!isSetup && (
          <button
            type="button"
            onClick={handleForgot}
            className="mt-4 w-full text-center text-xs text-gray-500 underline decoration-dotted hover:text-gray-300"
          >
            Olvidé mi PIN
          </button>
        )}
      </form>
    </div>
  );
}
