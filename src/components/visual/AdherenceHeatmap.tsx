import { useMemo } from 'react';
import { CalendarDays, CheckCircle2 } from 'lucide-react';
import type { GlucoseEntry } from '../../types';
import { loadEntries } from '../../utils/helpers';
import { loadAdherence } from '../../utils/medicationAdherence';
import { getActivityLog } from '../../utils/activityLog';
import { useUI } from '../../contexts/UIContext';
import { useVisualText } from './useVisualText';

interface AdherenceHeatmapProps {
  /** Entries owned by the dashboard; falls back to localStorage when absent. */
  entries?: GlucoseEntry[];
  className?: string;
}

interface DayCell {
  key: string;
  date: Date;
  readings: number;
  taken: number;
  skipped: number;
  activity: number;
  level: number;
}

const WEEKS = 12;
const DAYS = WEEKS * 7;
const DAY_MS = 24 * 60 * 60 * 1000;

const LEVEL_CLASSES = [
  'bg-gray-200 dark:bg-gray-700/60',
  'bg-blue-200 dark:bg-blue-900/60',
  'bg-blue-400 dark:bg-blue-700/70',
  'bg-emerald-400/80 dark:bg-emerald-600/80',
  'bg-emerald-500 dark:bg-emerald-400',
];

function dayKey(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

function levelFor(readings: number, taken: number, skipped: number, activity: number): number {
  if (readings + taken + skipped + activity === 0) return 0;
  if (readings === 0 && taken === 0 && activity === 0) return 1;
  return Math.min(4, 2 + Math.floor((readings + taken + activity) / 2));
}

/**
 * GitHub-style consistency grid for the last 12 weeks: each square mixes
 * glucose readings, medication adherence and logged activity for one day.
 */
export default function AdherenceHeatmap({ entries, className = '' }: AdherenceHeatmapProps) {
  const { t, language } = useUI();
  const vt = useVisualText();

  const { cells, monthLabels, activeDays, totalReadings, adherencePercent } = useMemo(() => {
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    const mondayOffset = (today.getDay() + 6) % 7;
    const firstMonday = new Date(today.getTime() - mondayOffset * DAY_MS);
    const start = new Date(firstMonday.getTime() - (WEEKS - 1) * 7 * DAY_MS);

    const readingsByDay: Record<string, number> = {};
    const source = entries ?? loadEntries();
    for (const entry of source) {
      const key = dayKey(new Date(entry.date));
      readingsByDay[key] = (readingsByDay[key] ?? 0) + 1;
    }

    const takenByDay: Record<string, number> = {};
    const skippedByDay: Record<string, number> = {};
    for (const record of Object.values(loadAdherence())) {
      const at = new Date(record.at);
      if (!Number.isFinite(at.getTime())) continue;
      const key = dayKey(at);
      if (record.status === 'taken') takenByDay[key] = (takenByDay[key] ?? 0) + 1;
      else skippedByDay[key] = (skippedByDay[key] ?? 0) + 1;
    }

    const activityByDay: Record<string, number> = {};
    for (const item of getActivityLog()) {
      const key = dayKey(new Date(item.timestamp));
      activityByDay[key] = (activityByDay[key] ?? 0) + 1;
    }

    const grid: DayCell[] = [];
    for (let index = 0; index < DAYS; index += 1) {
      const date = new Date(start.getTime() + index * DAY_MS);
      const key = dayKey(date);
      const readings = readingsByDay[key] ?? 0;
      const taken = takenByDay[key] ?? 0;
      const skipped = skippedByDay[key] ?? 0;
      const activity = activityByDay[key] ?? 0;
      grid.push({
        key,
        date,
        readings,
        taken,
        skipped,
        activity,
        level: levelFor(readings, taken, skipped, activity),
      });
    }

    const labels: string[] = [];
    let previousMonth = -1;
    for (let week = 0; week < WEEKS; week += 1) {
      const date = grid[week * 7].date;
      if (date.getMonth() !== previousMonth) {
        previousMonth = date.getMonth();
        labels.push(date.toLocaleDateString(language === 'en' ? 'en-GB' : 'es-ES', { month: 'short' }));
      } else {
        labels.push('');
      }
    }

    const taken = Object.values(takenByDay).reduce((sum, count) => sum + count, 0);
    const skipped = Object.values(skippedByDay).reduce((sum, count) => sum + count, 0);
    return {
      cells: grid,
      monthLabels: labels,
      activeDays: grid.filter((cell) => cell.level > 0).length,
      totalReadings: grid.reduce((sum, cell) => sum + cell.readings, 0),
      adherencePercent: taken + skipped > 0 ? Math.round((taken / (taken + skipped)) * 100) : 0,
    };
  }, [entries, language]);

  const weekdayLabels = language === 'en' ? ['M', 'T', 'W', 'T', 'F', 'S', 'S'] : ['L', 'M', 'X', 'J', 'V', 'S', 'D'];

  return (
    <section
      aria-label={vt('Mapa de adherencia y constancia', 'Adherence and consistency heatmap')}
      className={`card-enter motion-reduce:!animate-none rounded-2xl border border-gray-700 bg-gray-800 p-5 shadow-sm sm:p-6 ${className}`}
    >
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <CalendarDays className="h-5 w-5 text-emerald-500" aria-hidden="true" />
            {vt('Constancia', 'Consistency')}
          </h3>
          <p className="mt-0.5 text-xs text-gray-400">
            {vt('Últimas 12 semanas', 'Last 12 weeks')} · {t('common.readings').toLowerCase()}: {totalReadings}
          </p>
        </div>
        <div className="flex items-center gap-3 text-right">
          <div>
            <p className="text-sm font-bold text-blue-300">{activeDays}</p>
            <p className="text-[10px] text-gray-400">{vt('días activos', 'active days')}</p>
          </div>
          <div>
            <p className="flex items-center gap-1 text-sm font-bold text-emerald-400">
              <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
              {adherencePercent}%
            </p>
            <p className="text-[10px] text-gray-400">{vt('adherencia', 'adherence')}</p>
          </div>
        </div>
      </div>

      <div className="overflow-x-auto pb-1">
        <div className="min-w-max">
          <div className="mb-1 flex gap-1">
            <div className="w-5 flex-shrink-0" />
            <div className="grid grid-cols-12 gap-1">
              {monthLabels.map((label, index) => (
                <span key={index} className="w-3 text-[9px] font-medium text-gray-400">
                  {label}
                </span>
              ))}
            </div>
          </div>

          <div className="flex gap-1">
            <div className="grid w-5 flex-shrink-0 grid-rows-7 gap-1">
              {weekdayLabels.map((label, index) => (
                <span key={index} className="flex h-3 items-center text-[9px] text-gray-500">
                  {index % 2 === 0 ? label : ''}
                </span>
              ))}
            </div>
            <div className="grid grid-flow-col grid-rows-7 gap-1">
              {cells.map((cell) => {
                const title = `${cell.date.toLocaleDateString(language === 'en' ? 'en-GB' : 'es-ES', {
                  day: 'numeric', month: 'long', year: 'numeric',
                })} — ${cell.readings} ${t('common.readings').toLowerCase()}, ${cell.taken} ${vt('tomadas', 'taken')}, ${cell.skipped} ${vt('omitidas', 'skipped')}`;
                return (
                  <span
                    key={cell.key}
                    data-level={cell.level}
                    title={title}
                    className={`h-3 w-3 rounded-[3px] transition-colors motion-reduce:transition-none ${LEVEL_CLASSES[cell.level]}`}
                  />
                );
              })}
            </div>
          </div>
        </div>
      </div>

      <div className="mt-4 flex items-center justify-end gap-2 text-[10px] text-gray-400">
        <span>{vt('Menos', 'Less')}</span>
        {LEVEL_CLASSES.map((classes, index) => (
          <span key={index} className={`h-3 w-3 rounded-[3px] ${classes}`} />
        ))}
        <span>{vt('Más', 'More')}</span>
      </div>
    </section>
  );
}
