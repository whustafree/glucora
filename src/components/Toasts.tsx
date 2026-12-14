import { useSyncExternalStore } from 'react';
import { AlertCircle, CheckCircle2, Info, X } from 'lucide-react';
import { useUI } from '../contexts/UIContext';

export type ToastKind = 'success' | 'error' | 'info';

export interface ToastMessage {
  id: number;
  kind: ToastKind;
  message: string;
}

type Listener = () => void;

// Tiny external store. Keeping the state outside React lets any module fire a
// toast (event handlers, async callbacks, utils) without prop drilling.
let messages: readonly ToastMessage[] = [];
const listeners = new Set<Listener>();
const timers = new Map<number, ReturnType<typeof setTimeout>>();
let nextId = 0;

const AUTO_DISMISS_MS = 4500;

function subscribe(listener: Listener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

// Must return a stable reference between changes for useSyncExternalStore.
function getSnapshot(): readonly ToastMessage[] {
  return messages;
}

function notify(): void {
  listeners.forEach(listener => listener());
}

function remove(id: number): void {
  const timer = timers.get(id);
  if (timer) {
    clearTimeout(timer);
    timers.delete(id);
  }
  if (!messages.some(message => message.id === id)) return;
  messages = messages.filter(message => message.id !== id);
  notify();
}

function push(kind: ToastKind, message: string): number {
  const id = ++nextId;
  messages = [...messages, { id, kind, message }];
  notify();
  timers.set(id, setTimeout(() => remove(id), AUTO_DISMISS_MS));
  return id;
}

export const toast = {
  success: (message: string) => push('success', message),
  error: (message: string) => push('error', message),
  info: (message: string) => push('info', message),
  dismiss: remove,
};

const kindStyles: Record<ToastKind, {
  Icon: typeof CheckCircle2;
  container: string;
  icon: string;
  bar: string;
}> = {
  success: {
    Icon: CheckCircle2,
    container: 'border-green-700/70',
    icon: 'text-green-400',
    bar: 'bg-green-500',
  },
  error: {
    Icon: AlertCircle,
    container: 'border-red-700/70',
    icon: 'text-red-400',
    bar: 'bg-red-500',
  },
  info: {
    Icon: Info,
    container: 'border-blue-700/70',
    icon: 'text-blue-400',
    bar: 'bg-blue-500',
  },
};

/** Render once near the app root; toasts are emitted through `toast.*`. */
export function ToastProvider() {
  const { t } = useUI();
  const items = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);

  if (items.length === 0) return null;

  return (
    <div
      role="region"
      aria-label={t('common.notifications')}
      aria-live="polite"
      className="pointer-events-none fixed inset-x-0 bottom-20 z-[70] flex flex-col items-center gap-2 px-3 sm:inset-x-auto sm:bottom-4 sm:right-4 sm:items-end sm:px-0"
    >
      {items.map(item => {
        const { Icon, container, icon, bar } = kindStyles[item.kind];
        return (
          <div
            key={item.id}
            role={item.kind === 'error' ? 'alert' : 'status'}
            className={`pointer-events-auto relative flex w-full max-w-sm items-start gap-3 overflow-hidden rounded-2xl border bg-gray-800 p-3.5 shadow-2xl animate-[slideInUp_0.25s_ease-out] ${container}`}
          >
            <span aria-hidden="true" className={`absolute inset-y-0 left-0 w-1 ${bar}`} />
            <Icon className={`mt-0.5 h-5 w-5 flex-shrink-0 ${icon}`} aria-hidden="true" />
            <p className="min-w-0 flex-1 text-sm font-medium leading-snug text-white">{item.message}</p>
            <button
              type="button"
              onClick={() => remove(item.id)}
              aria-label={t('common.close')}
              className="focus-ring -mr-1 -mt-1 flex-shrink-0 rounded-lg p-1.5 text-gray-400 transition-colors hover:bg-gray-700 hover:text-white"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        );
      })}
    </div>
  );
}

export default ToastProvider;
