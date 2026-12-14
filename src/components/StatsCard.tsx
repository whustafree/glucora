import type { DailyStats } from '../types';
import { getGlucoseStatus } from '../utils/helpers';
import { Activity, TrendingDown, TrendingUp } from 'lucide-react';
import { useUI } from '../contexts/UIContext';
import { formatGlucose } from '../utils/glucoseUnits';

interface StatsCardProps {
  stats: DailyStats;
  lastValue: number;
}

export default function StatsCard({ stats, lastValue }: StatsCardProps) {
  const { t, unit } = useUI();
  const status = getGlucoseStatus(lastValue);
  const empty = stats.entries === 0 || !Number.isFinite(lastValue) || lastValue <= 0;

  const cards = [
  {
  label: t('glucose.lastReading'),
  value: empty ? '—' : formatGlucose(lastValue, unit),
  sub: empty ? t('common.noData') : status.label,
  icon: Activity,
  color: status.color,
  bg: 'bg-gray-700',
  },
  {
  label: t('glucose.average7d'),
  value: empty ? '—' : formatGlucose(stats.average, unit),
  sub: empty ? t('common.noData') : `${stats.entries} ${t('common.readings').toLowerCase()}`,
  icon: TrendingDown,
  color: getGlucoseStatus(stats.average).color,
  bg: 'bg-gray-700',
  },
  {
  label: t('common.minimum'),
  value: empty ? '—' : formatGlucose(stats.min, unit),
  sub: '',
  icon: TrendingDown,
  color: 'text-blue-500',
  bg: 'bg-gray-700',
  },
  {
  label: t('common.maximum'),
  value: empty ? '—' : formatGlucose(stats.max, unit),
  sub: '',
  icon: TrendingUp,
  color: 'text-orange-500',
  bg: 'bg-gray-700',
  },
  ];

  return (
  <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
  {cards.map((card) => {
  const Icon = card.icon;
  return (
  <div
  key={card.label}
  className={`${card.bg} rounded-2xl p-5 shadow-sm border border-gray-700 hover:shadow-md transition-all duration-200 hover:-translate-y-0.5 motion-reduce:transition-none motion-reduce:hover:translate-y-0`}
  >
  <div className="flex items-start justify-between mb-3">
  <span className="text-xs font-semibold text-gray-400 uppercase tracking-wider">
  {card.label}
  </span>
  <Icon className={`w-5 h-5 ${card.color}`} aria-hidden="true" />
  </div>
  <div className={`text-2xl font-bold ${card.color}`}>{card.value}</div>
  {card.sub && (
  <p className="text-xs text-gray-400 mt-1 font-medium">{card.sub}</p>
  )}
  </div>
  );
  })}
  </div>
  );
}
