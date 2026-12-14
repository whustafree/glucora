import { Droplets, Minus, Target, TrendingDown, TrendingUp } from 'lucide-react';
import { useUI } from '../../contexts/UIContext';
import { classifyGlucose, type GlucoseStatus, type GlucoseTargets } from '../../utils/glucoseTargets';
import { formatGlucose, formatGlucoseRange, type GlucoseUnit } from '../../utils/glucoseUnits';
import { useVisualText } from './useVisualText';

export type GlucoseTrend = 'up' | 'down' | 'flat';

interface GlucoseHeroProps {
  /** Current reading in mg/dL (the unit conversion is display-only). */
  value: number;
  unit: GlucoseUnit;
  targets: GlucoseTargets;
  status?: GlucoseStatus;
  trend?: GlucoseTrend;
  /** Difference in mg/dL versus the previous reading. */
  trendDelta?: number;
  updatedAt?: number;
  countdown?: number;
  onAdjustTargets?: () => void;
  className?: string;
}

interface Tone {
  ring: string;
  text: string;
  soft: string;
  es: string;
  en: string;
}

const TONES: Record<GlucoseStatus, Tone> = {
  'critical-low': { ring: '#1d4ed8', text: 'text-blue-300', soft: 'bg-blue-500/15', es: 'Muy bajo', en: 'Very low' },
  low: { ring: '#60a5fa', text: 'text-blue-300', soft: 'bg-blue-500/15', es: 'Bajo', en: 'Low' },
  'in-range': { ring: '#22c55e', text: 'text-emerald-400', soft: 'bg-emerald-500/15', es: 'En objetivo', en: 'In target' },
  high: { ring: '#f97316', text: 'text-orange-400', soft: 'bg-orange-500/15', es: 'Alto', en: 'High' },
  'very-high': { ring: '#ef4444', text: 'text-red-400', soft: 'bg-red-500/15', es: 'Muy alto', en: 'Very high' },
  unknown: { ring: '#6b7280', text: 'text-gray-400', soft: 'bg-gray-500/15', es: 'Sin dato', en: 'No data' },
};

const RADIUS = 52;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;

/**
 * "Hoy" hero: a single, glanceable glucose reading with a color-coded status
 * ring, a trend arrow and the configured target range always visible.
 */
export default function GlucoseHero({
  value,
  unit,
  targets,
  status,
  trend = 'flat',
  trendDelta = 0,
  updatedAt,
  countdown,
  onAdjustTargets,
  className = '',
}: GlucoseHeroProps) {
  const { t, language } = useUI();
  const vt = useVisualText();

  const resolvedStatus = status ?? classifyGlucose(value, targets, 'fasting');
  const tone = TONES[resolvedStatus];

  // Inside the target band the arc shows where the value sits; outside it the
  // ring is complete so the color alone carries the alert.
  const span = Math.max(1, targets.fastingMax - targets.fastingMin);
  const ratio = resolvedStatus === 'in-range'
    ? Math.min(1, Math.max(0.08, (value - targets.fastingMin) / span))
    : 1;
  const dashOffset = CIRCUMFERENCE * (1 - ratio);

  const TrendIcon = trend === 'up' ? TrendingUp : trend === 'down' ? TrendingDown : Minus;
  const trendColor = trend === 'down'
    ? 'text-emerald-400'
    : trend === 'up'
      ? 'text-orange-400'
      : 'text-gray-400';
  const trendText = trendDelta === 0
    ? vt('estable', 'steady')
    : `${trendDelta > 0 ? '+' : '−'}${formatGlucose(Math.abs(trendDelta), unit, false)}`;

  const updatedText = updatedAt
    ? new Date(updatedAt).toLocaleTimeString(language === 'en' ? 'en-GB' : 'es-ES', {
        hour: '2-digit',
        minute: '2-digit',
      })
    : null;

  return (
    <section
      aria-label={vt('Glucosa de hoy', "Today's glucose")}
      className={`card-enter motion-reduce:!animate-none relative overflow-hidden rounded-3xl border border-gray-700 bg-gray-800 p-5 shadow-sm sm:p-6 ${className}`}
    >
      <div className={`absolute inset-x-0 top-0 h-1 ${tone.soft}`} aria-hidden="true" />

      <div className="flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-5">
          <div className={`relative h-32 w-32 flex-shrink-0 rounded-full ${tone.soft}`}>
            <svg
              viewBox="0 0 132 132"
              className="h-32 w-32 -rotate-90 motion-reduce:transition-none"
              role="img"
              aria-label={`${vt('Estado', 'Status')}: ${tone.es === tone.en ? tone.es : (language === 'en' ? tone.en : tone.es)}`}
            >
              <circle
                cx="66"
                cy="66"
                r={RADIUS}
                fill="none"
                stroke="currentColor"
                strokeWidth="9"
                className="text-gray-700"
              />
              <circle
                cx="66"
                cy="66"
                r={RADIUS}
                fill="none"
                stroke={tone.ring}
                strokeWidth="9"
                strokeLinecap="round"
                strokeDasharray={CIRCUMFERENCE}
                strokeDashoffset={dashOffset}
                className="transition-[stroke-dashoffset] duration-700 motion-reduce:transition-none"
              />
            </svg>
            <div className="absolute inset-0 flex flex-col items-center justify-center">
              <Droplets className={`mb-0.5 h-5 w-5 ${tone.text}`} aria-hidden="true" />
              <span className={`text-3xl font-extrabold leading-none ${tone.text}`}>
                {formatGlucose(value, unit, false)}
              </span>
              <span className="mt-0.5 text-[10px] font-semibold text-gray-400">{unit}</span>
            </div>
          </div>

          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <span className="text-[10px] font-bold uppercase tracking-widest text-blue-400">
                {vt('Hoy', 'Today')}
              </span>
              <span className="relative flex h-2 w-2" aria-hidden="true">
                <span className={`absolute inline-flex h-full w-full rounded-full opacity-60 ${tone.ring === '#22c55e' ? 'bg-emerald-400' : 'bg-orange-400'} animate-ping motion-reduce:!animate-none`} />
                <span className="relative inline-flex h-2 w-2 rounded-full" style={{ backgroundColor: tone.ring }} />
              </span>
            </div>

            <h2 className="mt-1 text-xl font-extrabold text-white sm:text-2xl">
              {formatGlucose(value, unit)}
            </h2>
            <p className={`mt-0.5 text-sm font-bold ${tone.text}`}>
              {language === 'en' ? tone.en : tone.es}
            </p>

            <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
              <span className={`inline-flex items-center gap-1.5 font-semibold ${trendColor}`}>
                <TrendIcon className="h-4 w-4" aria-hidden="true" />
                {trendText}
              </span>
              <span className="inline-flex items-center gap-1.5 text-gray-300">
                <Target className="h-4 w-4 text-emerald-500" aria-hidden="true" />
                {t('common.goal')}: {formatGlucoseRange(targets.fastingMin, targets.fastingMax, unit)}
              </span>
            </div>
          </div>
        </div>

        <div className="flex flex-col items-start gap-2 sm:items-end">
          <button
            type="button"
            onClick={onAdjustTargets}
            className="rounded-xl border border-gray-600 px-3 py-2 text-xs font-semibold text-blue-300 transition-colors hover:border-blue-400 hover:text-blue-200 motion-reduce:transition-none"
          >
            {t('common.adjustTargets')}
          </button>
          {(updatedText || countdown !== undefined) && (
            <p className="text-[11px] text-gray-400">
              {updatedText ? `${t('common.lastUpdated')} ${updatedText}` : null}
              {countdown !== undefined && (
                <span className="ml-2 font-mono" title={vt('Actualización automática', 'Auto refresh')}>
                  {Math.floor(countdown / 60)}:{String(countdown % 60).padStart(2, '0')}
                </span>
              )}
            </p>
          )}
        </div>
      </div>
    </section>
  );
}
