import { useEffect, useRef, useState } from 'react';
import { ArrowLeft, ArrowRight, X } from 'lucide-react';
import { useUI } from '../contexts/UIContext';

interface OnboardingProps {
  open: boolean;
  onDismiss: () => void;
}

type IllustrationKind = 'glucose' | 'log' | 'sync';

const STEPS: { titleKey: string; descKey: string; illustration: IllustrationKind }[] = [
  {
    titleKey: 'onboarding.step1Title',
    descKey: 'onboarding.step1Desc',
    illustration: 'glucose',
  },
  {
    titleKey: 'onboarding.step2Title',
    descKey: 'onboarding.step2Desc',
    illustration: 'log',
  },
  {
    titleKey: 'onboarding.step3Title',
    descKey: 'onboarding.step3Desc',
    illustration: 'sync',
  },
];

function Illustration({ kind }: { kind: IllustrationKind }) {
  if (kind === 'glucose') {
    return (
      <svg viewBox="0 0 240 140" className="h-32 w-full" aria-hidden="true" focusable="false">
        <defs>
          <linearGradient id="ob-drop-gradient" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stopColor="#60a5fa" />
            <stop offset="100%" stopColor="#4f46e5" />
          </linearGradient>
        </defs>
        <circle cx="120" cy="72" r="58" fill="#1e3a8a" opacity="0.3" />
        <path
          d="M120 22 C120 22 78 74 78 96 a42 42 0 0 0 84 0 C162 74 120 22 120 22 Z"
          fill="url(#ob-drop-gradient)"
        />
        <path
          d="M96 96 h10 l8 -20 10 32 8 -16 h12"
          fill="none"
          stroke="#ffffff"
          strokeWidth="4"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    );
  }

  if (kind === 'log') {
    return (
      <svg viewBox="0 0 240 140" className="h-32 w-full" aria-hidden="true" focusable="false">
        <circle cx="106" cy="70" r="54" fill="#334155" />
        <circle cx="106" cy="70" r="42" fill="#f8fafc" />
        <circle cx="106" cy="70" r="30" fill="#dbeafe" />
        <path d="M96 84 c-12 -10 -10 -28 4 -34 12 -5 24 4 22 18 -2 10 -12 16 -26 16 Z" fill="#22c55e" />
        <path d="M100 70 l16 -12" stroke="#166534" strokeWidth="3" strokeLinecap="round" />
        <rect x="150" y="78" width="56" height="22" rx="11" transform="rotate(-28 150 78)" fill="#f43f5e" />
        <path d="M177 64 l0 22" transform="rotate(-28 150 78)" stroke="#ffffff" strokeWidth="2" opacity="0.8" />
        <path d="M176 28 v22 M170 28 v22 M182 28 v22" stroke="#94a3b8" strokeWidth="3" strokeLinecap="round" />
      </svg>
    );
  }

  return (
    <svg viewBox="0 0 240 140" className="h-32 w-full" aria-hidden="true" focusable="false">
      <rect x="84" y="14" width="72" height="112" rx="12" fill="#0f172a" stroke="#60a5fa" strokeWidth="3" />
      <rect x="93" y="30" width="54" height="80" rx="6" fill="#1e293b" />
      <path
        d="M92 80 a14 14 0 0 1 4 -27 a20 20 0 0 1 37 5 a13 13 0 0 1 -3 25 Z"
        fill="#3b82f6"
      />
      <path d="M108 66 l8 8 15 -17" fill="none" stroke="#ffffff" strokeWidth="4" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M112 118 h16" stroke="#64748b" strokeWidth="3" strokeLinecap="round" />
    </svg>
  );
}

/** First-run, three-card visual carousel. Dismissible with the close button,
 *  "Got it" on the last card, Escape, or by clicking a step indicator. */
export default function Onboarding({ open, onDismiss }: OnboardingProps) {
  const { t } = useUI();
  const [step, setStep] = useState(0);
  const dialogRef = useRef<HTMLDivElement>(null);
  const lastStep = STEPS.length - 1;

  useEffect(() => {
    if (!open) return;
    setStep(0);
    dialogRef.current?.focus();
  }, [open]);

  useEffect(() => {
    if (!open) return;

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        event.preventDefault();
        onDismiss();
        return;
      }
      if (event.key === 'ArrowRight') {
        event.preventDefault();
        setStep(current => Math.min(current + 1, lastStep));
        return;
      }
      if (event.key === 'ArrowLeft') {
        event.preventDefault();
        setStep(current => Math.max(current - 1, 0));
        return;
      }
      if (event.key === 'Tab') {
        const focusable = dialogRef.current?.querySelectorAll<HTMLElement>(
          'button:not([disabled])',
        );
        if (!focusable || focusable.length === 0) return;
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }
    }

    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [open, onDismiss, lastStep]);

  if (!open) return null;

  const current = STEPS[step];

  return (
    <div className="fixed inset-0 z-[80] flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm">
      <div
        ref={dialogRef}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-labelledby="onboarding-title"
        aria-describedby="onboarding-desc"
        className="focus-ring w-full max-w-md rounded-3xl border border-gray-700 bg-gray-800 p-6 shadow-2xl"
      >
        <div className="mb-3 flex items-center justify-between gap-3">
          <span className="text-xs font-semibold uppercase tracking-wider text-blue-400">
            {t('onboarding.title')}
          </span>
          <button
            type="button"
            onClick={onDismiss}
            aria-label={t('common.dismiss')}
            className="focus-ring rounded-lg p-1.5 text-gray-400 transition-colors hover:bg-gray-700 hover:text-white"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <div aria-live="polite" className="text-center">
          <div className="mx-auto flex h-32 items-center justify-center rounded-2xl bg-blue-900/20">
            <Illustration kind={current.illustration} />
          </div>
          <h2 id="onboarding-title" className="mt-4 text-lg font-bold text-white">
            {t(current.titleKey)}
          </h2>
          <p id="onboarding-desc" className="mt-2 text-sm leading-relaxed text-gray-300">
            {t(current.descKey)}
          </p>
        </div>

        <div className="mt-6 flex items-center justify-between gap-3">
          <div className="flex items-center gap-1.5" role="group" aria-label={t('onboarding.title')}>
            {STEPS.map((_, index) => (
              <button
                key={index}
                type="button"
                onClick={() => setStep(index)}
                aria-label={`${t('onboarding.step')} ${index + 1} / ${STEPS.length}`}
                aria-current={index === step ? 'step' : undefined}
                className={`focus-ring h-2.5 rounded-full transition-all ${
                  index === step ? 'w-6 bg-blue-500' : 'w-2.5 bg-gray-600 hover:bg-gray-500'
                }`}
              />
            ))}
          </div>

          <div className="flex items-center gap-2">
            {step > 0 && (
              <button
                type="button"
                onClick={() => setStep(currentStep => currentStep - 1)}
                aria-label={t('onboarding.back')}
                className="focus-ring rounded-xl p-2.5 text-gray-300 transition-colors hover:bg-gray-700 hover:text-white"
              >
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              </button>
            )}
            {step < lastStep ? (
              <button
                type="button"
                onClick={() => setStep(currentStep => currentStep + 1)}
                className="focus-ring flex items-center gap-2 rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-blue-500"
              >
                {t('onboarding.next')}
                <ArrowRight className="h-4 w-4" aria-hidden="true" />
              </button>
            ) : (
              <button
                type="button"
                onClick={onDismiss}
                className="focus-ring rounded-xl bg-blue-600 px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-blue-500"
              >
                {t('onboarding.gotIt')}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
