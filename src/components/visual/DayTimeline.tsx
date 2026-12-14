import { useMemo, useState } from 'react';
import type { LucideIcon } from 'lucide-react';
import {
  Activity,
  Apple,
  ChevronLeft,
  ChevronRight,
  Droplets,
  Footprints,
  Pill,
  PlusCircle,
} from 'lucide-react';
import type { GlucoseEntry, Medication, Reminder } from '../../types';
import {
  foodLogMealIcons,
  foodLogMealLabels,
  mealLabels,
  reminderTypeLabels,
} from '../../types';
import { formatTime } from '../../utils/helpers';
import { loadFoodLog } from '../../utils/foodLog';
import { getActivityLog } from '../../utils/activityLog';
import { doseKey, loadAdherence } from '../../utils/medicationAdherence';
import { formatGlucose } from '../../utils/glucoseUnits';
import { useUI } from '../../contexts/UIContext';
import EmptyState from '../EmptyState';
import { useVisualText } from './useVisualText';

interface DayTimelineProps {
  /** The currently selected day; a time during that day is enough. */
  entries: GlucoseEntry[];
  medications?: Medication[];
  reminders?: Reminder[];
  /** ISO date of the glucose point hovered in the chart (correlation). */
  hoveredReadingDate?: string | null;
  onLogReading?: () => void;
  className?: string;
}

type EventKind = 'glucose' | 'food' | 'med' | 'activity';

interface TimelineEvent {
  id: string;
  time: Date;
  kind: EventKind;
  title: string;
  detail: string;
  icon: LucideIcon;
}

const KIND_STYLES: Record<EventKind, { badge: string; dot: string; labelEs: string; labelEn: string }> = {
  glucose: { badge: 'bg-blue-500/15 text-blue-300', dot: 'bg-blue-500', labelEs: 'Glucosa', labelEn: 'Glucose' },
  food: { badge: 'bg-amber-500/15 text-amber-300', dot: 'bg-amber-500', labelEs: 'Comida', labelEn: 'Food' },
  med: { badge: 'bg-emerald-500/15 text-emerald-300', dot: 'bg-emerald-500', labelEs: 'Medicamento', labelEn: 'Medication' },
  activity: { badge: 'bg-purple-500/15 text-purple-300', dot: 'bg-purple-500', labelEs: 'Actividad', labelEn: 'Activity' },
};

const NEARBY_WINDOW_MS = 90 * 60 * 1000;
const HOUR_MS = 60 * 60 * 1000;

function dateKey(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

/** Scheduled doses of one medication that fall on `day` (local time). */
function scheduledDosesForDay(med: Medication, day: Date): Date[] {
  if (!med.enabled) return [];
  const start = new Date(day);
  start.setHours(0, 0, 0, 0);
  const end = new Date(start);
  end.setDate(end.getDate() + 1);

  if (med.scheduleMode === 'fixed' && med.times && med.times.length > 0) {
    return med.times
      .map((time) => {
        const [hours, minutes] = time.split(':').map(Number);
        const dose = new Date(start);
        dose.setHours(hours, minutes, 0, 0);
        return dose;
      })
      .filter((dose) => dose >= start && dose < end);
  }

  const [hours, minutes] = med.startTime.split(':').map(Number);
  const frequency = med.frequencyHours;
  if (!Number.isFinite(hours) || !Number.isFinite(minutes) || !Number.isFinite(frequency) || frequency <= 0) {
    return [];
  }

  const anchor = new Date(start);
  anchor.setHours(hours, minutes, 0, 0);
  let cursor = anchor;
  let guard = 0;
  while (cursor >= start && guard < 10) {
    cursor = new Date(cursor.getTime() - frequency * HOUR_MS);
    guard += 1;
  }

  const doses: Date[] = [];
  cursor = new Date(cursor.getTime() + frequency * HOUR_MS);
  guard = 0;
  while (cursor < end && guard < 24) {
    doses.push(cursor);
    cursor = new Date(cursor.getTime() + frequency * HOUR_MS);
    guard += 1;
  }
  return doses;
}

/**
 * Unified day timeline: glucose readings, food entries, medication doses and
 * activity for one day. Hovering a chart point highlights the events around
 * that reading so the food → glucose relationship is easy to spot.
 */
export default function DayTimeline({
  entries,
  medications = [],
  reminders = [],
  hoveredReadingDate,
  onLogReading,
  className = '',
}: DayTimelineProps) {
  const { t, language, unit } = useUI();
  const vt = useVisualText();
  const [selectedDay, setSelectedDay] = useState<Date>(() => new Date());

  const selectedKey = dateKey(selectedDay);
  const hoveredTime = useMemo(() => {
    if (!hoveredReadingDate) return null;
    const parsed = new Date(hoveredReadingDate).getTime();
    return Number.isFinite(parsed) ? parsed : null;
  }, [hoveredReadingDate]);

  const events = useMemo<TimelineEvent[]>(() => {
    const result: TimelineEvent[] = [];

    for (const entry of entries) {
      if (dateKey(new Date(entry.date)) !== selectedKey) continue;
      result.push({
        id: `glucose-${entry.id}`,
        time: new Date(entry.date),
        kind: 'glucose',
        title: formatGlucose(entry.value, unit),
        detail: [
          entry.meal ? mealLabels[entry.meal] : '',
          entry.insulin ? `${entry.insulin} U` : '',
          entry.notes || '',
        ].filter(Boolean).join(' · '),
        icon: Droplets,
      });
    }

    for (const food of loadFoodLog()) {
      if (dateKey(new Date(food.date)) !== selectedKey) continue;
      result.push({
        id: `food-${food.id}`,
        time: new Date(food.date),
        kind: 'food',
        title: food.foods,
        detail: [
          `${foodLogMealIcons[food.mealType] ?? ''} ${foodLogMealLabels[food.mealType] ?? ''}`.trim(),
          food.carbs !== undefined ? `${food.carbs} g ${vt('carbos', 'carbs')}` : '',
          food.notes || '',
        ].filter(Boolean).join(' · '),
        icon: Apple,
      });
    }

    const adherence = loadAdherence();
    for (const med of medications) {
      for (const dose of scheduledDosesForDay(med, selectedDay)) {
        const status = adherence[doseKey(med.id, dose)]?.status;
        const statusText = status === 'taken'
          ? vt('Tomada', 'Taken')
          : status === 'skipped'
            ? vt('Omitida', 'Skipped')
            : '';
        result.push({
          id: `med-${med.id}-${dose.getTime()}`,
          time: dose,
          kind: 'med',
          title: `${med.name} · ${med.dosage}`,
          detail: statusText,
          icon: Pill,
        });
      }
    }

    for (const entry of getActivityLog()) {
      if (dateKey(new Date(entry.timestamp)) !== selectedKey) continue;
      result.push({
        id: `activity-${entry.id}`,
        time: new Date(entry.timestamp),
        kind: 'activity',
        title: entry.label,
        detail: entry.detail || '',
        icon: Activity,
      });
    }

    for (const reminder of reminders) {
      if (!reminder.enabled || !reminder.days.includes(selectedDay.getDay())) continue;
      if (reminder.type !== 'exercise' && reminder.type !== 'water') continue;
      const time = new Date(selectedDay);
      const [hours, minutes] = reminder.time.split(':').map(Number);
      if (!Number.isFinite(hours) || !Number.isFinite(minutes)) continue;
      time.setHours(hours, minutes, 0, 0);
      result.push({
        id: `reminder-${reminder.id}-${selectedKey}`,
        time,
        kind: 'activity',
        title: reminder.title,
        detail: reminder.description || reminderTypeLabels[reminder.type],
        icon: reminder.type === 'exercise' ? Footprints : Droplets,
      });
    }

    return result
      .filter((event) => Number.isFinite(event.time.getTime()))
      .sort((a, b) => a.time.getTime() - b.time.getTime() || a.kind.localeCompare(b.kind));
  }, [entries, medications, reminders, selectedDay, selectedKey, unit, vt]);

  const nearbyCount = hoveredTime === null
    ? 0
    : events.filter((event) => Math.abs(event.time.getTime() - hoveredTime) <= NEARBY_WINDOW_MS).length;

  function shiftDay(delta: number) {
    setSelectedDay((previous) => {
      const next = new Date(previous);
      next.setDate(next.getDate() + delta);
      return next;
    });
  }

  const dayLabel = selectedDay.toLocaleDateString(language === 'en' ? 'en-GB' : 'es-ES', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  });

  return (
    <section
      aria-label={vt('Línea de tiempo del día', 'Day timeline')}
      className={`card-enter motion-reduce:!animate-none rounded-2xl border border-gray-700 bg-gray-800 p-5 shadow-sm sm:p-6 ${className}`}
    >
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <Activity className="h-5 w-5 text-purple-500" aria-hidden="true" />
            {vt('Línea del día', 'Day timeline')}
          </h3>
          <p className="mt-0.5 text-xs capitalize text-gray-400">{dayLabel}</p>
        </div>

        <div className="flex items-center gap-2">
          {hoveredTime !== null && (
            <span className="rounded-lg bg-blue-500/15 px-2 py-1 text-[10px] font-semibold text-blue-300">
              {nearbyCount} {vt('eventos cerca de la medición', 'events near this reading')}
            </span>
          )}
          <button
            type="button"
            onClick={() => shiftDay(-1)}
            className="rounded-lg border border-gray-600 p-2 text-gray-300 transition-colors hover:border-blue-400 hover:text-blue-300 motion-reduce:transition-none"
            aria-label={vt('Día anterior', 'Previous day')}
          >
            <ChevronLeft className="h-4 w-4" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={() => setSelectedDay(new Date())}
            className="rounded-lg bg-gray-700 px-3 py-2 text-xs font-semibold text-gray-200 transition-colors hover:bg-gray-600 motion-reduce:transition-none"
          >
            {vt('Hoy', 'Today')}
          </button>
          <button
            type="button"
            onClick={() => shiftDay(1)}
            className="rounded-lg border border-gray-600 p-2 text-gray-300 transition-colors hover:border-blue-400 hover:text-blue-300 motion-reduce:transition-none"
            aria-label={vt('Día siguiente', 'Next day')}
          >
            <ChevronRight className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>
      </div>

      {events.length === 0 ? (
        <EmptyState
          icon={Activity}
          title={vt('Sin registros este día', 'Nothing logged on this day')}
          description={vt(
            'Aquí aparecerán tus mediciones, comidas, medicamentos y actividad.',
            'Your readings, meals, medications and activity will appear here.',
          )}
          primaryCta={onLogReading ? {
            label: vt('Registrar medición', 'Log a reading'),
            onClick: onLogReading,
            icon: PlusCircle,
          } : undefined}
        />
      ) : (
        <ol className="relative space-y-1.5">
          {events.map((event) => {
            const Icon = event.icon;
            const style = KIND_STYLES[event.kind];
            const highlighted = hoveredTime !== null &&
              Math.abs(event.time.getTime() - hoveredTime) <= NEARBY_WINDOW_MS;
            return (
              <li
                key={event.id}
                data-highlighted={highlighted ? 'true' : undefined}
                className={`flex items-center gap-3 rounded-xl border px-3 py-2.5 transition-all duration-200 motion-reduce:transition-none ${
                  highlighted
                    ? 'border-blue-400/70 bg-blue-500/15 ring-1 ring-blue-400/60'
                    : 'border-transparent bg-gray-700/40'
                }`}
              >
                <span className="w-12 flex-shrink-0 text-right font-mono text-[11px] font-semibold text-gray-400">
                  {formatTime(event.time.toISOString())}
                </span>
                <span className={`relative flex h-9 w-9 flex-shrink-0 items-center justify-center rounded-xl ${style.badge}`}>
                  <span className={`absolute -left-2 h-2 w-2 rounded-full ${style.dot}`} aria-hidden="true" />
                  <Icon className="h-4 w-4" aria-hidden="true" />
                </span>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <span className="text-[10px] font-bold uppercase tracking-wider text-gray-400">
                      {language === 'en' ? style.labelEn : style.labelEs}
                    </span>
                    {highlighted && (
                      <span className="text-[10px] font-bold text-blue-300">
                        {vt('cerca', 'nearby')}
                      </span>
                    )}
                  </div>
                  <p className="truncate text-sm font-semibold text-gray-100">{event.title}</p>
                  {event.detail && (
                    <p className="truncate text-[11px] text-gray-400">{event.detail}</p>
                  )}
                </div>
              </li>
            );
          })}
        </ol>
      )}

      <p className="mt-3 text-[10px] text-gray-500">
        {t('settings.disclaimer')}
      </p>
    </section>
  );
}
