import { Capacitor, registerPlugin } from '@capacitor/core';

/**
 * Bridge al plugin nativo `Biometric` (android/app/.../BiometricPlugin.java).
 *En web no existe el plugin: se usa el PIN como único mecanismo.
 */
interface BiometricPlugin {
  isAvailable(): Promise<{ available: boolean; status: number }>;
  authenticate(options: { title: string; subtitle?: string }): Promise<{ success: boolean }>;
}

const Biometric = registerPlugin<BiometricPlugin>('Biometric');
const ENABLED_KEY = 'diabetes-app-biometric-lock';

export function isBiometricEnabled(): boolean {
  try {
    return localStorage.getItem(ENABLED_KEY) === '1';
  } catch {
    return false;
  }
}

export function setBiometricEnabled(enabled: boolean): void {
  try {
    if (enabled) localStorage.setItem(ENABLED_KEY, '1');
    else localStorage.removeItem(ENABLED_KEY);
  } catch {
    // almacenamiento no disponible: el PIN sigue funcionando
  }
}

export async function isBiometricAvailable(): Promise<boolean> {
  if (!Capacitor.isNativePlatform()) return false;
  try {
    const result = await Biometric.isAvailable();
    return result.available === true;
  } catch {
    return false;
  }
}

export async function authenticateWithBiometric(): Promise<boolean> {
  if (!Capacitor.isNativePlatform()) return false;
  try {
    const result = await Biometric.authenticate({
      title: 'Desbloquear Glucora',
      subtitle: 'Verifica tu identidad para acceder a tus registros',
    });
    return result.success === true;
  } catch {
    return false;
  }
}
