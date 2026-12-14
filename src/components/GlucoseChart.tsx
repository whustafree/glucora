import { useMemo } from 'react';
import {
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
  ReferenceLine,
  Area,
  AreaChart,
} from 'recharts';
import type { GlucoseEntry } from '../types';
import { formatTime } from '../utils/helpers';
import { TrendingUp } from 'lucide-react';
import { useUI } from '../contexts/UIContext';
import { convertGlucose, formatGlucose } from '../utils/glucoseUnits';

interface GlucoseChartProps {
  entries: GlucoseEntry[];
}

export default function GlucoseChart({ entries }: GlucoseChartProps) {
  const { t, unit } = useUI();

  const chartData = useMemo(() => {
  const last7 = entries.filter(
  (e) => new Date(e.date) >= new Date(Date.now() - 7 * 24 * 60 * 60 * 1000)
  );
  return last7
  .slice()
  .reverse()
  .map((e) => ({
  time: formatTime(e.date),
  // Los datos se guardan en mg/dL; solo se convierten para dibujarlos.
  value: Math.round(convertGlucose(e.value, unit) * 10) / 10,
  date: new Date(e.date).toLocaleDateString('es-ES', {
  day: 'numeric',
  month: 'short',
  }),
  }));
  }, [entries, unit]);

  const stats = useMemo(() => {
  if (entries.length === 0) return null;
  const values = entries.map(e => e.value);
  return {
  avg: Math.round(values.reduce((a, b) => a + b, 0) / values.length),
  min: Math.min(...values),
  max: Math.max(...values),
  inRange: values.filter(v => v >= 70 && v <= 140).length,
  total: values.length,
  };
  }, [entries]);

  const inRangePercent = stats ? Math.round((stats.inRange / stats.total) * 100) : 0;
  // Umbrales de referencia convertidos a la unidad elegida.
  const lowRef = Math.round(convertGlucose(70, unit) * 10) / 10;
  const highRef = Math.round(convertGlucose(140, unit) * 10) / 10;
  const yDomain: [number, number] = unit === 'mmol/L' ? [2, 17] : [40, 300];

  if (entries.length === 0) {
  return (
  <div className="bg-gray-800 rounded-2xl p-8 shadow-sm border border-gray-700 text-center">
  <TrendingUp className="w-12 h-12 text-gray-300 text-gray-400 mx-auto mb-3" aria-hidden="true"/>
  <p className="text-gray-400 font-medium">{t('glucose.noChartData')}</p>
  <p className="text-gray-300 text-gray-400 text-sm mt-1">{t('glucose.noChartDataDesc')}</p>
  </div>
  );
  }

  return (
  <div className="bg-gray-800 rounded-2xl p-6 shadow-sm border border-gray-700">
  <div className="flex items-center justify-between mb-6">
  <h3 className="text-lg font-bold text-white flex items-center gap-2">
  <TrendingUp className="w-5 h-5 text-blue-500" aria-hidden="true"/>
  {t('glucose.trend7d')}
  </h3>
  {stats && (
  <div className="flex items-center gap-4 text-sm">
  <span className="text-green-400 font-medium">
  {t('common.inRange')}: {inRangePercent}%
  </span>
  <span className="text-gray-400" aria-hidden="true">|</span>
  <span className="text-blue-400 font-medium">
  {t('common.average')}: {formatGlucose(stats.avg, unit, false)}
  </span>
  </div>
  )}
  </div>

  <ResponsiveContainer width="100%"height={280}>
  <AreaChart data={chartData} margin={{ top: 5, right: 5, left: -20, bottom: 5 }}>
  <defs>
  <linearGradient id="glucoseGradient"x1="0"y1="0"x2="0"y2="1">
  <stop offset="5%"stopColor="#3b82f6"stopOpacity={0.15} />
  <stop offset="95%"stopColor="#3b82f6"stopOpacity={0} />
  </linearGradient>
  </defs>
  <CartesianGrid strokeDasharray="3 3"stroke="currentColor"className="text-gray-100 text-gray-700"/>
  <XAxis
  dataKey="time"
  tick={{ fontSize: 11, fill: '#9ca3af' }}
  axisLine={false}
  tickLine={false}
  />
  <YAxis
  domain={yDomain}
  tick={{ fontSize: 11, fill: '#9ca3af' }}
  axisLine={false}
  tickLine={false}
  />
  <Tooltip
  contentStyle={{
  borderRadius: '12px',
  border: '1px solid #e5e7eb',
  boxShadow: '0 4px 12px rgba(0,0,0,0.08)',
  }}
  formatter={(value: number) => [formatGlucose(value, unit), t('common.glucora')]}
  labelFormatter={(label, payload) => {
  if (payload?.[0]?.payload?.date) {
  return `${payload[0].payload.date} - ${label}`;
  }
  return label;
  }}
  />
  <ReferenceLine
  y={lowRef}
  stroke="#60a5fa"
  strokeDasharray="4 4"
  strokeWidth={1.5}
  label={{
  value: String(lowRef),
  position: 'insideBottomRight',
  fill: '#60a5fa',
  fontSize: 11,
  }}
  />
  <ReferenceLine
  y={highRef}
  stroke="#eab308"
  strokeDasharray="4 4"
  strokeWidth={1.5}
  label={{
  value: String(highRef),
  position: 'insideTopRight',
  fill: '#eab308',
  fontSize: 11,
  }}
  />
  <Area
  type="monotone"
  dataKey="value"
  stroke="#3b82f6"
  strokeWidth={2.5}
  fill="url(#glucoseGradient)"
  dot={{ r: 4, fill: '#3b82f6', strokeWidth: 2, stroke: '#fff' }}
  activeDot={{ r: 6, fill: '#3b82f6', strokeWidth: 2, stroke: '#fff' }}
  />
  </AreaChart>
  </ResponsiveContainer>

  <div className="flex items-center justify-center gap-6 mt-4 pt-4 border-t border-gray-700">
  <div className="flex items-center gap-2">
  <div className="w-3 h-3 rounded-full bg-blue-500"/>
  <span className="text-xs text-gray-400 text-gray-500">{t('glucose.rangeLow')} (&lt;{formatGlucose(70, unit, false)})</span>
  </div>
  <div className="flex items-center gap-2">
  <div className="w-3 h-3 rounded-full bg-yellow-500"/>
  <span className="text-xs text-gray-400 text-gray-500">{t('glucose.rangeHigh')} (&gt;{formatGlucose(140, unit, false)})</span>
  </div>
  <div className="flex items-center gap-2">
  <div className="w-3 h-3 rounded-full bg-green-500"/>
  <span className="text-xs text-gray-400 text-gray-500">{t('glucose.rangeNormal')}</span>
  </div>
  </div>
  </div>
  );
}
