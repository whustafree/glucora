import { useState, useEffect } from 'react';
import { getAuth } from 'firebase/auth';
import { getFirebaseApp, isFirebaseConfigured } from '../firebase/config';
import { getPendingCount, replayOfflineQueue } from './offlineQueue';

function currentUid(): string | null {
  try {
    if (!isFirebaseConfigured()) return null;
    return getAuth(getFirebaseApp()).currentUser?.uid ?? null;
  } catch {
    return null;
  }
}

// ─── Network Status Hook ───

export function useNetworkStatus() {
  const [isOnline, setIsOnline] = useState(navigator.onLine);
  const [pendingCount, setPendingCount] = useState(getPendingCount());

  useEffect(() => {
    const handleOnline = () => {
      setIsOnline(true);
      setPendingCount(getPendingCount());
      // Replay de escrituras pendientes con last-write-wins al recuperar conexión.
      const uid = currentUid();
      if (uid && getPendingCount() > 0) {
        void replayOfflineQueue(uid)
          .then(() => setPendingCount(getPendingCount()))
          .catch(() => setPendingCount(getPendingCount()));
      }
    };
    const handleOffline = () => {
      setIsOnline(false);
    };

    // Listen for storage events (changes from other tabs)
    const handleStorage = (e: StorageEvent) => {
      if (e.key === 'diabetes-app-offline-queue') {
        setPendingCount(getPendingCount());
      }
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    window.addEventListener('storage', handleStorage);

    // Poll for queue changes every 2s (catches local changes)
    const interval = setInterval(() => {
      setPendingCount(getPendingCount());
    }, 2000);

    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
      window.removeEventListener('storage', handleStorage);
      clearInterval(interval);
    };
  }, []);

  return { isOnline, pendingCount };
}

// ─── Simple status helpers ───

export function isNavigatorOnline(): boolean {
  return navigator.onLine;
}
