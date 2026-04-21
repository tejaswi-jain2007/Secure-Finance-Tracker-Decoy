import { 
  BarChart, 
  Bar, 
  XAxis, 
  YAxis, 
  CartesianGrid, 
  Tooltip, 
  ResponsiveContainer,
  Cell
} from 'recharts';
import { motion } from 'framer-motion';
import { Moon, Star, RefreshCw } from 'lucide-react';

interface SleepRecord {
  date: string;
  duration: number;
  qualityScore: number;
  deepSleepMinutes: number;
  lightSleepMinutes: number;
  remSleepMinutes: number;
}

interface SleepDashboardProps {
  data: SleepRecord[];
  onRefresh?: () => void;
}

export function SleepDashboard({ data, onRefresh }: SleepDashboardProps) {
  const latest = data[0] || {
    duration: 0,
    qualityScore: 0,
    deepSleepMinutes: 0,
    lightSleepMinutes: 0,
    remSleepMinutes: 0
  };

  const chartData = [...data].reverse().map(d => ({
    name: new Date(d.date).toLocaleDateString('en-US', { weekday: 'short' }),
    duration: d.duration,
    quality: d.qualityScore,
  }));

  const stageData = [
    { name: 'Deep', value: latest.deepSleepMinutes, color: '#4d7cfe' },
    { name: 'Light', value: latest.lightSleepMinutes, color: '#8ab4f8' },
    { name: 'REM', value: latest.remSleepMinutes, color: '#c2d9ff' },
  ].filter(s => s.value > 0);

  return (
    <div className="w-full space-y-6 pb-20">
      {/* Top Section: Daily Score Circle */}
      <div className="grid grid-cols-2 gap-4">
        <motion.div 
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          className="bg-[#121212] border border-gray-800/50 p-4 rounded-3xl flex flex-col items-center justify-center relative overflow-hidden"
        >
          <div className="text-gray-400 text-xs font-medium uppercase tracking-wider mb-2">Sleep Score</div>
          <div className="relative w-24 h-24">
            <svg className="w-full h-full" viewBox="0 0 100 100">
              <circle
                cx="50"
                cy="50"
                r="45"
                fill="none"
                stroke="#1f1f1f"
                strokeWidth="8"
              />
              <motion.circle
                cx="50"
                cy="50"
                r="45"
                fill="none"
                stroke="#8ab4f8"
                strokeWidth="8"
                strokeLinecap="round"
                strokeDasharray="283"
                initial={{ strokeDashoffset: 283 }}
                animate={{ strokeDashoffset: 283 - (283 * latest.qualityScore / 100) }}
                transition={{ duration: 1.5, ease: "easeOut" }}
              />
            </svg>
            <div className="absolute inset-0 flex items-center justify-center text-2xl font-light">
              {latest.qualityScore}
            </div>
          </div>
        </motion.div>

        <motion.div 
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.1 }}
          className="bg-[#121212] border border-gray-800/50 p-4 rounded-3xl flex flex-col justify-center gap-1"
        >
          <div className="text-gray-400 text-xs font-medium uppercase tracking-wider mb-1">Duration</div>
          <div className="text-3xl font-light text-[#8ab4f8]">
            {Math.floor(latest.duration)}h {Math.round((latest.duration % 1) * 60)}m
          </div>
          <div className="text-xs text-green-500/80 mt-1 flex items-center gap-1">
            <Star className="w-3 h-3" />
            Great consistency
          </div>
        </motion.div>
      </div>

      {/* Weekly Trend Chart */}
      <motion.div 
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ delay: 0.2 }}
        className="bg-[#121212] border border-gray-800/50 p-6 rounded-3xl"
      >
        <div className="flex items-center justify-between mb-6">
          <div className="text-sm font-medium text-gray-300">Weekly Sleep Trend</div>
          {onRefresh && (
            <button onClick={onRefresh} className="text-gray-500 hover:text-[#8ab4f8]">
              <RefreshCw className="w-4 h-4" />
            </button>
          )}
        </div>
        <div className="h-48 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={chartData}>
              <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#1f1f1f" />
              <XAxis 
                dataKey="name" 
                axisLine={false} 
                tickLine={false} 
                tick={{ fill: '#666', fontSize: 12 }} 
                dy={10}
              />
              <Tooltip 
                contentStyle={{ backgroundColor: '#121212', border: '1px solid #333', borderRadius: '12px' }}
                itemStyle={{ color: '#8ab4f8' }}
              />
              <Bar 
                dataKey="duration" 
                radius={[4, 4, 0, 0]} 
                fill="#8ab4f8"
                barSize={20}
              >
                {chartData.map((entry, index) => (
                  <Cell key={`cell-${index}`} fill={entry.duration >= 7 ? '#8ab4f8' : '#4d7cfe'} opacity={0.8} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </motion.div>

      {/* Sleep Stages Breakdown */}
      <motion.div 
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ delay: 0.3 }}
        className="bg-[#121212] border border-gray-800/50 p-6 rounded-3xl"
      >
        <div className="text-sm font-medium text-gray-300 mb-6">Sleep Stages</div>
        <div className="flex items-center gap-4">
          <div className="flex-1 h-3 flex rounded-full overflow-hidden bg-gray-900">
            {stageData.map((stage, i) => (
              <div 
                key={i}
                style={{ 
                  width: `${(stage.value / (latest.duration * 60)) * 100}%`,
                  backgroundColor: stage.color 
                }}
              />
            ))}
          </div>
        </div>
        <div className="grid grid-cols-3 gap-2 mt-4">
          {stageData.map((stage, i) => (
            <div key={i} className="flex flex-col">
              <span className="text-[10px] text-gray-500 uppercase tracking-tighter">{stage.name}</span>
              <span className="text-xs font-medium" style={{ color: stage.color }}>
                {Math.floor(stage.value / 60)}h {stage.value % 60}m
              </span>
            </div>
          ))}
        </div>
      </motion.div>
    </div>
  );
}
