import React from 'react';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import RateChartHeader from './RateChartHeader';
import type { EhrScatterPoint } from '../../types/clinical';

type Props = { title: string; points: EhrScatterPoint[]; minimum: number; onMinimumChange: (value: number) => void; kind: string };

export default function ExposureComparison({ title, points, minimum, onMinimumChange, kind }: Props) {
  const starts = Array.from(new Set(points.map(point => point.x))).sort((a, b) => a - b);
  const rows = starts.map(start => {
    const same = points.find(point => point.x === start && point.exposureType !== 'different');
    const different = points.find(point => point.x === start && point.exposureType === 'different');
    return {
      interval: String(start),
      same: same && same.totalCount >= minimum ? same.y : null,
      different: different && different.totalCount >= minimum ? different.y : null,
      sameCount: same?.totalCount ?? 0, differentCount: different?.totalCount ?? 0,
    };
  }).filter(row => row.same !== null || row.different !== null);

  return <div className="ehr-chart-card">
    <RateChartHeader title={title} titleClassName="ehr-chart-title" minimum={minimum} onMinimumChange={onMinimumChange} />
    <p className="ehr-section-subtitle">Prior exposure within 200 days · resistance among tested readings</p>
    {!rows.length ? <div className="ehr-empty">No exposure groups meet the minimum test count.</div> :
      <ResponsiveContainer width="100%" height={280}>
        <BarChart data={rows} margin={{ top: 8, right: 8, bottom: 20, left: 0 }}>
          <CartesianGrid vertical={false} strokeDasharray="3 3" stroke="#e0e0eb" />
          <XAxis dataKey="interval" tick={{ fill: '#505081', fontSize: 11 }} label={{ value: 'Exposure window start (days)', position: 'insideBottom', offset: -10, fill: '#8686AC', fontSize: 12 }} />
          <YAxis domain={[0, 100]} width={45} tickFormatter={value => `${value}%`} tick={{ fill: '#505081', fontSize: 11 }} />
          <Tooltip content={({ active, payload }) => !active || !payload?.length ? null :
            <div className="ehr-chart-tooltip"><strong>Window starting at day {payload[0].payload.interval}</strong>
              {payload.filter(entry => entry.value != null).map(entry => <div key={String(entry.dataKey)}>
                {entry.name}: {Number(entry.value).toFixed(1)}% · {Number(entry.payload[`${entry.dataKey}Count`]).toLocaleString()} tested
              </div>)}
            </div>} />
          <Legend verticalAlign="top" wrapperStyle={{ fontSize: 12, paddingBottom: 12 }} />
          <Bar dataKey="same" name={`Same ${kind}`} fill="#505081" radius={[4, 4, 0, 0]} />
          <Bar dataKey="different" name={`Different ${kind}`} fill="#8686AC" radius={[4, 4, 0, 0]} />
        </BarChart>
      </ResponsiveContainer>}
  </div>;
}
