import { type ReactNode } from 'react';
import { Inbox, type LucideIcon } from 'lucide-react';

interface EmptyStateAction {
  label: string;
  onClick: () => void;
  icon?: LucideIcon;
}

interface EmptyStateProps {
  /** Icon component (Lucide icon) shown inside the illustration */
  icon?: LucideIcon;
  /** Emoji or custom icon badge */
  emoji?: string;
  /** Title text */
  title: string;
  /** Description / subtitle */
  description?: string;
  /** Primary call to action */
  primaryCta?: EmptyStateAction;
  /** Legacy action button (rendered as a secondary link when primaryCta exists) */
  action?: EmptyStateAction;
  /** Optional secondary content below */
  children?: ReactNode;
  /** Additional className */
  className?: string;
}

/**
 * EmptyState — friendly empty state with an inline SVG illustration, message
 * and a primary call to action. Use it wherever a list or view has no data.
 */
export default function EmptyState({
  icon: Icon = Inbox,
  emoji,
  title,
  description,
  primaryCta,
  action,
  children,
  className = '',
}: EmptyStateProps) {
  const primary = primaryCta ?? action;
  const secondary = primaryCta ? action : undefined;

  return (
    <div
      className={`bg-gray-800 rounded-2xl p-8 sm:p-12 shadow-sm border border-gray-700 text-center animate-[fadeIn_0.3s_ease-out] motion-reduce:!animate-none ${className}`}
    >
      {/* Inline SVG illustration — no external asset / dependency. */}
      <div className="relative mx-auto mb-5 h-28 w-28">
        <svg viewBox="0 0 120 120" className="h-full w-full" aria-hidden="true">
          <circle cx="60" cy="60" r="54" fill="currentColor" className="text-gray-700/60" />
          <circle
            cx="60"
            cy="60"
            r="46"
            fill="none"
            stroke="currentColor"
            strokeWidth="1.5"
            strokeDasharray="4 5"
            className="text-blue-400/50"
          />
          <rect x="27" y="39" width="66" height="48" rx="11" fill="currentColor" className="text-gray-800" />
          <path
            d="M34 72 L48 60 L57 67 L70 52 L86 70"
            fill="none"
            stroke="currentColor"
            strokeWidth="3.5"
            strokeLinecap="round"
            strokeLinejoin="round"
            className="text-blue-400"
          />
          <circle cx="48" cy="60" r="3" fill="currentColor" className="text-blue-300" />
          <circle cx="70" cy="52" r="3" fill="currentColor" className="text-emerald-400" />
          <path
            d="M60 93 C55 88 49 84 49 78 A6 6 0 0 1 60 76 A6 6 0 0 1 71 78 C71 84 65 88 60 93 Z"
            fill="currentColor"
            className="text-rose-400/80"
          />
        </svg>
        {emoji ? (
          <span className="absolute -right-1 top-1 flex h-10 w-10 items-center justify-center rounded-full bg-gray-700 text-xl shadow-lg">
            {emoji}
          </span>
        ) : (
          <span className="absolute -right-1 top-1 flex h-10 w-10 items-center justify-center rounded-full bg-blue-500/20 shadow-lg">
            <Icon className="h-5 w-5 text-blue-300" aria-hidden="true" />
          </span>
        )}
      </div>

      {/* Title */}
      <h3 className="text-lg font-bold text-white mb-2">{title}</h3>

      {/* Description */}
      {description && (
        <p className="text-sm text-gray-400 max-w-sm mx-auto mb-5 leading-relaxed">
          {description}
        </p>
      )}

      {/* Primary action */}
      {primary && (
        <button
          onClick={primary.onClick}
          className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 text-white font-semibold hover:from-blue-700 hover:to-indigo-700 shadow-lg shadow-blue-900/50 transition-all active:scale-95 motion-reduce:transition-none motion-reduce:active:scale-100 text-sm"
        >
          {primary.icon && <primary.icon className="w-4 h-4" aria-hidden="true" />}
          {primary.label}
        </button>
      )}

      {/* Secondary action */}
      {secondary && (
        <button
          onClick={secondary.onClick}
          className="ml-3 inline-flex items-center gap-1.5 text-xs font-semibold text-blue-300 hover:text-blue-200 transition-colors motion-reduce:transition-none"
        >
          {secondary.icon && <secondary.icon className="w-3.5 h-3.5" aria-hidden="true" />}
          {secondary.label}
        </button>
      )}

      {/* Extra children */}
      {children}
    </div>
  );
}
