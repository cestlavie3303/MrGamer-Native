import React, { useState, useMemo } from "react";
import { LoggedSession, Expense, DeviceType } from "../types";
import { 
  TrendingUp, 
  TrendingDown, 
  DollarSign, 
  ArrowDownRight, 
  PieChart, 
  Gamepad, 
  Monitor,
  FileSpreadsheet,
  FileText,
  Loader2,
  Clock,
  Users,
  BarChart3,
  Zap,
  Target,
  Activity,
  X,
  ChevronLeft,
  Flame,
  CalendarDays,
  Timer,
  Trophy,
  BadgeDollarSign
} from "lucide-react";
import { formatCurrency } from "../utils/calculations";
import { exportReportToExcel, exportReportToPdf } from "../utils/exportReports";

interface ReportsViewProps {
  logs: LoggedSession[];
  expenses: Expense[];
  shiftDate: string;
}

type ReportPeriod = "today" | "month" | "year" | "custom";

// ─── SVG Donut Chart Component ───────────────────────────────────────────────
function DonutChart({ segments, size = 140, strokeWidth = 18 }: {
  segments: { value: number; color: string; label: string }[];
  size?: number;
  strokeWidth?: number;
}) {
  const total = segments.reduce((s, seg) => s + seg.value, 0);
  if (total === 0) return (
    <div className="flex items-center justify-center" style={{ width: size, height: size }}>
      <div className="text-center">
        <div className="w-16 h-16 rounded-full border-4 border-gray-100 mx-auto"></div>
      </div>
    </div>
  );

  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const cx = size / 2;
  const cy = size / 2;
  let offset = 0;

  return (
    <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`}>
      {segments.filter(s => s.value > 0).map((seg, i) => {
        const pct = seg.value / total;
        const dashLength = pct * circumference;
        const dashOffset = -offset;
        offset += dashLength;
        return (
          <circle
            key={i}
            cx={cx}
            cy={cy}
            r={radius}
            fill="none"
            stroke={seg.color}
            strokeWidth={strokeWidth}
            strokeDasharray={`${dashLength} ${circumference - dashLength}`}
            strokeDashoffset={dashOffset}
            strokeLinecap="round"
            className="transition-all duration-700"
            style={{ transformOrigin: "center", transform: "rotate(-90deg)" }}
          />
        );
      })}
      <text x={cx} y={cy - 6} textAnchor="middle" className="fill-gray-900 font-mono font-bold" fontSize="16">
        {total > 0 ? `${Math.round((segments[0]?.value || 0) / total * 100)}%` : "—"}
      </text>
      <text x={cx} y={cy + 10} textAnchor="middle" className="fill-gray-400" fontSize="8">
        {segments[0]?.label || ""}
      </text>
    </svg>
  );
}

// ─── SVG Sparkline Component ─────────────────────────────────────────────────
function Sparkline({ data, color = "#4f46e5", height = 32, width = 80 }: {
  data: number[];
  color?: string;
  height?: number;
  width?: number;
}) {
  if (data.length < 2) return <div style={{ width, height }} />;
  const max = Math.max(...data, 1);
  const min = Math.min(...data, 0);
  const range = max - min || 1;
  const step = width / (data.length - 1);

  const points = data.map((v, i) => {
    const x = i * step;
    const y = height - ((v - min) / range) * (height - 4) - 2;
    return `${x},${y}`;
  }).join(" ");

  const areaPoints = `0,${height} ${points} ${width},${height}`;

  return (
    <svg width={width} height={height} className="block">
      <defs>
        <linearGradient id={`spark-${color.replace("#", "")}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={color} stopOpacity="0.15" />
          <stop offset="100%" stopColor={color} stopOpacity="0" />
        </linearGradient>
      </defs>
      <polygon points={areaPoints} fill={`url(#spark-${color.replace("#", "")})`} />
      <polyline points={points} fill="none" stroke={color} strokeWidth="1.5" strokeLinejoin="round" strokeLinecap="round" />
      <circle cx={width} cy={data[data.length - 1] !== undefined ? height - ((data[data.length - 1] - min) / range) * (height - 4) - 2 : height / 2} r="2" fill={color} />
    </svg>
  );
}

// ─── Device Detail Modal ─────────────────────────────────────────────────────
function DeviceDetailModal({ 
  device, sessions, allLogs, onClose 
}: { 
  device: { name: string; type: DeviceType; duration: number; sessions: number; playCost: number; productsCost?: number };
  sessions: LoggedSession[];
  allLogs: LoggedSession[];
  onClose: () => void;
}) {
  // Per-device hourly heatmap
  const hourlyData = useMemo(() => {
    const hours: { [h: number]: { revenue: number; sessions: number; minutes: number } } = {};
    for (let i = 0; i < 24; i++) hours[i] = { revenue: 0, sessions: 0, minutes: 0 };
    sessions.forEach(l => {
      if (!l.startTime) return;
      const h = new Date(l.startTime).getHours();
      hours[h].revenue += (l.playCost || 0);
      hours[h].sessions += 1;
      hours[h].minutes += (l.totalDurationMinutes || 0);
    });
    const maxRev = Math.max(...Object.values(hours).map(h => h.revenue), 1);
    return { hours, maxRev };
  }, [sessions]);

  // Per-device daily breakdown (last 14 days with data)
  const dailyData = useMemo(() => {
    const map: { [date: string]: { sessions: number; minutes: number; revenue: number } } = {};
    sessions.forEach(l => {
      if (!l.shiftDate) return;
      if (!map[l.shiftDate]) map[l.shiftDate] = { sessions: 0, minutes: 0, revenue: 0 };
      map[l.shiftDate].sessions += 1;
      map[l.shiftDate].minutes += (l.totalDurationMinutes || 0);
      map[l.shiftDate].revenue += (l.playCost || 0);
    });
    return Object.entries(map)
      .map(([date, data]) => ({ date, ...data }))
      .sort((a, b) => a.date.localeCompare(b.date))
      .slice(-14);
  }, [sessions]);

  // Day-of-week breakdown
  const dayOfWeekData = useMemo(() => {
    const days = ["الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"];
    const stats: { [d: number]: { sessions: number; minutes: number; revenue: number } } = {};
    for (let i = 0; i < 7; i++) stats[i] = { sessions: 0, minutes: 0, revenue: 0 };
    sessions.forEach(l => {
      if (!l.startTime) return;
      const dow = new Date(l.startTime).getDay();
      stats[dow].sessions += 1;
      stats[dow].minutes += (l.totalDurationMinutes || 0);
      stats[dow].revenue += (l.playCost || 0);
    });
    return days.map((name, i) => ({ name, ...stats[i] }));
  }, [sessions]);

  // Peak hours and days
  const peakHour = useMemo(() => {
    let best = { h: 0, rev: 0 };
    Object.entries(hourlyData.hours).forEach(([h, d]) => {
      const entry = d as { revenue: number; sessions: number; minutes: number };
      if (entry.revenue > best.rev) best = { h: parseInt(h), rev: entry.revenue };
    });
    return best;
  }, [hourlyData]);

  const peakDay = useMemo(() => {
    return dayOfWeekData.reduce((best, d) => d.revenue > best.revenue ? d : best, dayOfWeekData[0]);
  }, [dayOfWeekData]);

  const avgSessionDuration = sessions.length > 0 
    ? sessions.reduce((s, l) => s + (l.totalDurationMinutes || 0), 0) / sessions.length 
    : 0;

  const totalRev = sessions.reduce((s, l) => s + (l.playCost || 0), 0);
  const maxDailyRev = Math.max(...dailyData.map(d => d.revenue), 1);
  const maxDowRev = Math.max(...dayOfWeekData.map(d => d.revenue), 1);
  const maxHourRev = hourlyData.maxRev;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-sm" onClick={onClose}>
      <div className="bg-white rounded-3xl shadow-2xl w-full max-w-md mx-4 max-h-[85vh] overflow-y-auto" onClick={e => e.stopPropagation()}>
        {/* Header */}
        <div className="sticky top-0 bg-white border-b border-gray-100 p-5 rounded-t-3xl z-10">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-3">
              <div className={`p-2.5 rounded-xl ${device.type === DeviceType.PLAYSTATION ? "bg-indigo-100" : "bg-blue-100"}`}>
                {device.type === DeviceType.PLAYSTATION 
                  ? <Gamepad className="w-5 h-5 text-indigo-600" /> 
                  : <Monitor className="w-5 h-5 text-blue-600" />}
              </div>
              <div>
                <h3 className="font-extrabold text-gray-900 text-sm">{device.name}</h3>
                <p className="text-[9px] text-gray-400">{device.sessions} جلسة — {Math.round(device.duration)} دقيقة</p>
              </div>
            </div>
            <button onClick={onClose} className="p-2 rounded-xl hover:bg-gray-100 transition">
              <X className="w-4 h-4 text-gray-400" />
            </button>
          </div>
        </div>

        <div className="p-5 space-y-5">
          {/* Quick Stats */}
          <div className="grid grid-cols-3 gap-2">
            {[
              { label: "إجمالي الإيراد", value: formatCurrency(totalRev), icon: <DollarSign className="w-3 h-3" />, color: "text-emerald-600 bg-emerald-50" },
              { label: "متوسط الجلسة", value: `${Math.round(avgSessionDuration)}د`, icon: <Timer className="w-3 h-3" />, color: "text-blue-600 bg-blue-50" },
              { label: "ساعات اللعب", value: `${Math.round(device.duration / 60 * 10) / 10}س`, icon: <Clock className="w-3 h-3" />, color: "text-purple-600 bg-purple-50" },
            ].map((stat, i) => (
              <div key={i} className="text-center p-3 rounded-xl bg-gray-50 border border-gray-100">
                <div className={`w-6 h-6 rounded-lg mx-auto mb-1.5 flex items-center justify-center ${stat.color}`}>
                  {stat.icon}
                </div>
                <p className="font-mono text-xs font-extrabold text-gray-900">{stat.value}</p>
                <p className="text-[8px] text-gray-400 mt-0.5">{stat.label}</p>
              </div>
            ))}
          </div>

          {/* Peak Info */}
          <div className="flex gap-2">
            <div className="flex-1 p-3 bg-amber-50 rounded-xl border border-amber-100">
              <div className="flex items-center gap-1.5 mb-1">
                <Flame className="w-3 h-3 text-amber-500" />
                <span className="text-[8px] font-bold text-amber-600">أكثر ساعة نشاطاً</span>
              </div>
              <p className="font-mono text-sm font-extrabold text-amber-700">
                {peakHour.h % 12 || 12}:00 {peakHour.h >= 12 ? "م" : "ص"}
              </p>
              <p className="text-[8px] text-amber-500 mt-0.5">{formatCurrency(peakHour.rev)} إيراد</p>
            </div>
            <div className="flex-1 p-3 bg-violet-50 rounded-xl border border-violet-100">
              <div className="flex items-center gap-1.5 mb-1">
                <Trophy className="w-3 h-3 text-violet-500" />
                <span className="text-[8px] font-bold text-violet-600">أكثر يوم نشاطاً</span>
              </div>
              <p className="font-mono text-sm font-extrabold text-violet-700">{peakDay.name}</p>
              <p className="text-[8px] text-violet-500 mt-0.5">{peakDay.sessions} جلسة</p>
            </div>
          </div>

          {/* Hourly Heatmap */}
          <div>
            <h4 className="text-[10px] font-bold text-gray-700 mb-2 flex items-center gap-1.5">
              <Clock className="w-3 h-3 text-indigo-500" />
              نشاط الساعات
            </h4>
            <div className="grid grid-cols-8 gap-1">
              {Array.from({ length: 24 }, (_, h) => {
                const d = hourlyData.hours[h];
                const intensity = maxHourRev > 0 ? d.revenue / maxHourRev : 0;
                const h12 = h % 12 || 12;
                const period = h >= 12 ? "م" : "ص";
                let bg = "bg-gray-50 border-gray-100 text-gray-400";
                if (intensity > 0.8) bg = "bg-indigo-600 border-indigo-600 text-white";
                else if (intensity > 0.6) bg = "bg-indigo-500 border-indigo-500 text-white";
                else if (intensity > 0.4) bg = "bg-indigo-400 border-indigo-400 text-white";
                else if (intensity > 0.2) bg = "bg-indigo-200 border-indigo-200 text-indigo-700";
                else if (intensity > 0.05) bg = "bg-indigo-100 border-indigo-100 text-indigo-600";
                return (
                  <div key={h} className={`rounded-md p-1 text-center border ${bg}`}
                    title={`${h12} ${period}: ${d.sessions} جلسة — ${formatCurrency(d.revenue)}`}>
                    <span className="text-[7px] font-mono font-bold block leading-none">{h12}</span>
                    <span className="text-[5px] block leading-none mt-0.5">{period}</span>
                    {d.sessions > 0 && <span className="text-[5px] font-mono block leading-none mt-0.5">{d.sessions}</span>}
                  </div>
                );
              })}
            </div>
          </div>

          {/* Day of Week Breakdown */}
          <div>
            <h4 className="text-[10px] font-bold text-gray-700 mb-2 flex items-center gap-1.5">
              <CalendarDays className="w-3 h-3 text-indigo-500" />
              نشاط الأيام
            </h4>
            <div className="space-y-1.5">
              {dayOfWeekData.map((d, i) => (
                <div key={i} className="flex items-center gap-2">
                  <span className="text-[9px] font-bold text-gray-600 w-16 text-right">{d.name}</span>
                  <div className="flex-1 h-5 bg-gray-100 rounded-md overflow-hidden relative">
                    <div className="absolute inset-y-0 right-0 bg-indigo-500 rounded-md transition-all duration-500"
                      style={{ width: `${maxDowRev > 0 ? (d.revenue / maxDowRev) * 100 : 0}%` }}></div>
                  </div>
                  <span className="font-mono text-[8px] text-gray-500 w-8 text-left">{d.sessions}</span>
                </div>
              ))}
            </div>
          </div>

          {/* Daily Trend */}
          {dailyData.length > 0 && (
            <div>
              <h4 className="text-[10px] font-bold text-gray-700 mb-2 flex items-center gap-1.5">
                <Activity className="w-3 h-3 text-indigo-500" />
                آخر {dailyData.length} يوم
              </h4>
              <div className="space-y-1">
                {dailyData.map((d, i) => (
                  <div key={i} className="flex items-center gap-2 py-1 border-b border-gray-50 last:border-0">
                    <span className="font-mono text-[8px] text-gray-400 w-16">{d.date.substring(5)}</span>
                    <div className="flex-1 h-3 bg-gray-100 rounded overflow-hidden">
                      <div className="h-full bg-indigo-500 rounded" style={{ width: `${(d.revenue / maxDailyRev) * 100}%` }}></div>
                    </div>
                    <span className="font-mono text-[8px] text-gray-500 w-6 text-center">{d.sessions}</span>
                    <span className="font-mono text-[8px] font-bold text-indigo-600 w-14 text-left">{formatCurrency(d.revenue)}</span>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

// ─── Main Component ──────────────────────────────────────────────────────────
export default function ReportsView({ logs, expenses, shiftDate }: ReportsViewProps) {
  const [period, setPeriod] = useState<ReportPeriod>("today");
  const [customStart, setCustomStart] = useState<string>(shiftDate);
  const [customEnd, setCustomEnd] = useState<string>(shiftDate);
  const [isExporting, setIsExporting] = useState<"excel" | "pdf" | null>(null);
  const [selectedDevice, setSelectedDevice] = useState<string | null>(null);

  const periodLabel =
    period === "today" ? `اليوم (${shiftDate})` :
    period === "month" ? `شهر ${shiftDate.substring(0, 7)}` :
    period === "year" ? `سنة ${shiftDate.substring(0, 4)}` :
    `من ${customStart} إلى ${customEnd}`;

  const isMatch = (itemDate: string): boolean => {
    if (!itemDate) return false;
    if (period === "today") return itemDate === shiftDate;
    if (period === "month") return itemDate.startsWith(shiftDate.substring(0, 7));
    if (period === "year") return itemDate.startsWith(shiftDate.substring(0, 4));
    if (period === "custom") return itemDate >= customStart && itemDate <= customEnd;
    return false;
  };

  const filteredLogs = logs.filter(l => l && isMatch(l.shiftDate));
  const filteredExpenses = expenses.filter(e => e && isMatch(e.date));

  // Core Metrics
  const totalPlayRevenue = filteredLogs.reduce((s, l) => s + (l.playCost || 0), 0);
  const totalProductRevenue = filteredLogs.reduce((s, l) => s + (l.productsCost || 0), 0);
  const grossRevenue = totalPlayRevenue + totalProductRevenue;
  const totalExpenses = filteredExpenses.reduce((s, e) => s + (e.amount || 0), 0);
  const netProfit = grossRevenue - totalExpenses;
  const totalSessions = filteredLogs.length;
  const totalPlayMinutes = filteredLogs.reduce((s, l) => s + (l.totalDurationMinutes || 0), 0);
  const totalPlayHours = totalPlayMinutes / 60;
  const avgRevenuePerSession = totalSessions > 0 ? grossRevenue / totalSessions : 0;
  const avgPlayMinutes = totalSessions > 0 ? totalPlayMinutes / totalSessions : 0;
  const profitMarginPercent = grossRevenue > 0 ? Math.round((netProfit / grossRevenue) * 100) : 0;

  // Device Stats — play time only
  const deviceStats: { [name: string]: { duration: number; sessions: number; type: DeviceType; playCost: number; productsCost: number } } = {};
  filteredLogs.forEach(l => {
    if (!l.deviceName) return;
    if (!deviceStats[l.deviceName]) {
      deviceStats[l.deviceName] = { duration: 0, sessions: 0, type: l.deviceType, playCost: 0, productsCost: 0 };
    }
    deviceStats[l.deviceName].duration += (l.totalDurationMinutes || 0);
    deviceStats[l.deviceName].playCost += (l.playCost || 0);
    deviceStats[l.deviceName].productsCost += (l.productsCost || 0);
    deviceStats[l.deviceName].sessions += 1;
  });
  const sortedDevices = Object.entries(deviceStats).map(([name, stats]) => ({ name, ...stats }))
    .sort((a, b) => b.playCost - a.playCost);
  const maxDeviceRevenue = Math.max(...sortedDevices.map(d => d.playCost), 1);

  // Expense Categories
  const expenseCategories: { [cat: string]: number } = {};
  const categoryLabels: { [cat: string]: string } = {
    fawateer: "فواتير", purchases: "مشتريات", rent: "إيجار", maintenance: "صيانة", other: "أخرى"
  };
  const categoryColors: { [cat: string]: string } = {
    fawateer: "#f59e0b", purchases: "#8b5cf6", rent: "#06b6d4", maintenance: "#ef4444", other: "#6b7280"
  };
  filteredExpenses.forEach(e => {
    const cat = e.category || "other";
    expenseCategories[cat] = (expenseCategories[cat] || 0) + (e.amount || 0);
  });
  const sortedExpenseCategories = Object.entries(expenseCategories)
    .map(([cat, amount]) => ({ cat, amount, label: categoryLabels[cat] || cat, color: categoryColors[cat] || "#6b7280" }))
    .sort((a, b) => b.amount - a.amount);

  // Daily Trend Data
  const dailyData = useMemo(() => {
    const map: { [date: string]: { revenue: number; expenses: number; sessions: number; minutes: number } } = {};
    (logs || []).forEach(l => {
      if (!l.shiftDate) return;
      if (!map[l.shiftDate]) map[l.shiftDate] = { revenue: 0, expenses: 0, sessions: 0, minutes: 0 };
      map[l.shiftDate].revenue += (l.playCost || 0) + (l.productsCost || 0);
      map[l.shiftDate].sessions += 1;
      map[l.shiftDate].minutes += (l.totalDurationMinutes || 0);
    });
    (expenses || []).forEach(e => {
      if (!e.date) return;
      if (!map[e.date]) map[e.date] = { revenue: 0, expenses: 0, sessions: 0, minutes: 0 };
      map[e.date].expenses += (e.amount || 0);
    });
    return Object.entries(map)
      .map(([date, data]) => ({ date, displayDate: date.substring(5), ...data, profit: data.revenue - data.expenses }))
      .sort((a, b) => a.date.localeCompare(b.date))
      .slice(-14);
  }, [logs, expenses]);

  const totalPlayHoursRounded = Math.round(totalPlayHours * 10) / 10;

  const donutSegments = [
    { value: totalPlayRevenue, color: "#4f46e5", label: "ألعاب" },
    { value: totalProductRevenue, color: "#10b981", label: "منتجات" },
  ];

  const expenseDonutSegments = sortedExpenseCategories.map(c => ({
    value: c.amount, color: c.color, label: c.label
  }));

  const handleExportExcel = async () => {
    if (isExporting) return;
    setIsExporting("excel");
    try {
      await exportReportToExcel({
        periodLabel, generatedAt: new Date().toLocaleString("ar-EG"),
        totalPlayRevenue, totalProductRevenue, grossRevenue, totalExpenses, netProfit, profitMarginPercent,
        devices: sortedDevices.map(d => ({ ...d, revenue: d.playCost, productCost: 0 })),
        products: [],
      });
    } catch (e) { console.error(e); alert("تعذّر التصدير."); }
    finally { setIsExporting(null); }
  };

  const handleExportPdf = async () => {
    if (isExporting) return;
    setIsExporting("pdf");
    try { await exportReportToPdf("printable-report-template"); }
    catch (e) { console.error(e); alert("تعذّر التصدير."); }
    finally { setIsExporting(null); }
  };

  // SVG Line Chart for trend
  const CHART_W = 600, CHART_H = 160, PAD_T = 10, PAD_B = 24, PAD_L = 45, PAD_R = 10;
  const innerW = CHART_W - PAD_L - PAD_R;
  const innerH = CHART_H - PAD_T - PAD_B;

  const trendMax = Math.max(...dailyData.map(d => Math.max(d.revenue, d.expenses, d.profit)), 10);
  const trendMin = Math.min(0, ...dailyData.map(d => d.profit));
  const trendRange = trendMax - trendMin || 1;

  const trendX = (i: number) => dailyData.length > 1 ? PAD_L + (i / (dailyData.length - 1)) * innerW : PAD_L + innerW / 2;
  const trendY = (v: number) => PAD_T + innerH - ((v - trendMin) / trendRange) * innerH;

  const trendLineRev = dailyData.map((d, i) => `${trendX(i)},${trendY(d.revenue)}`).join(" ");
  const trendLineExp = dailyData.map((d, i) => `${trendX(i)},${trendY(d.expenses)}`).join(" ");
  const trendLineProfit = dailyData.map((d, i) => `${trendX(i)},${trendY(d.profit)}`).join(" ");

  const trendAreaRev = dailyData.length > 0
    ? `M${trendX(0)},${trendY(0)} ` + dailyData.map((d, i) => `L${trendX(i)},${trendY(d.revenue)}`).join(" ") + ` L${trendX(dailyData.length - 1)},${trendY(0)} Z`
    : "";

  // Selected device for detail modal
  const selectedDeviceData = selectedDevice ? sortedDevices.find(d => d.name === selectedDevice) : null;
  const selectedDeviceSessions = selectedDevice ? filteredLogs.filter(l => l.deviceName === selectedDevice) : [];

  return (
    <div className="space-y-5" id="reports-view">
      
      {/* ═══ HEADER ═══ */}
      <div className="bg-white p-5 rounded-2xl shadow-sm border border-gray-100 flex flex-col md:flex-row md:items-center md:justify-between gap-4">
        <div>
          <h2 className="text-lg font-extrabold text-gray-900 flex items-center gap-2">
            <div className="p-1.5 bg-indigo-600 rounded-lg">
              <BarChart3 className="w-4 h-4 text-white" />
            </div>
            التقارير المالية
          </h2>
          <p className="text-[11px] text-gray-400 mt-1">تحليل شامل للأرباح والمصروفات وأداء الصالة</p>
        </div>

        <div className="flex flex-wrap items-center gap-2" dir="rtl">
          {[
            { id: "today", label: "اليوم" },
            { id: "month", label: "الشهر" },
            { id: "year", label: "السنة" },
            { id: "custom", label: "مخصص" },
          ].map((p) => (
            <button
              key={p.id}
              onClick={() => setPeriod(p.id as ReportPeriod)}
              className={`px-3.5 py-1.5 rounded-lg text-[11px] font-bold transition cursor-pointer border ${
                period === p.id
                  ? "bg-indigo-600 text-white border-indigo-600 shadow-sm"
                  : "bg-gray-50 text-gray-500 border-gray-200 hover:bg-gray-100"
              }`}
            >
              {p.label}
            </button>
          ))}
          {period === "custom" && (
            <div className="flex items-center gap-1">
              <input type="date" value={customStart} onChange={e => setCustomStart(e.target.value)}
                className="px-2 py-1 border border-gray-200 focus:border-indigo-400 rounded-lg text-[10px] outline-hidden font-mono text-gray-600" />
              <span className="text-[9px] text-gray-400">—</span>
              <input type="date" value={customEnd} onChange={e => setCustomEnd(e.target.value)}
                className="px-2 py-1 border border-gray-200 focus:border-indigo-400 rounded-lg text-[10px] outline-hidden font-mono text-gray-600" />
            </div>
          )}
          <span className="text-[9px] text-gray-300 mr-1">|</span>
          <button onClick={handleExportExcel} disabled={!!isExporting}
            className="flex items-center gap-1 bg-emerald-50 hover:bg-emerald-100 text-emerald-700 text-[10px] font-bold px-2.5 py-1.5 rounded-lg transition cursor-pointer border border-emerald-200">
            {isExporting === "excel" ? <Loader2 className="w-3 h-3 animate-spin" /> : <FileSpreadsheet className="w-3 h-3" />}
            Excel
          </button>
          <button onClick={handleExportPdf} disabled={!!isExporting}
            className="flex items-center gap-1 bg-rose-50 hover:bg-rose-100 text-rose-700 text-[10px] font-bold px-2.5 py-1.5 rounded-lg transition cursor-pointer border border-rose-200">
            {isExporting === "pdf" ? <Loader2 className="w-3 h-3 animate-spin" /> : <FileText className="w-3 h-3" />}
            PDF
          </button>
        </div>
      </div>

      {/* ═══ KPI CARDS ═══ */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3" dir="rtl">
        <div className="bg-white rounded-2xl border border-gray-100 p-4 shadow-sm relative overflow-hidden">
          <div className="absolute top-0 left-0 w-full h-0.5 bg-emerald-500"></div>
          <div className="flex items-center justify-between mb-3">
            <div className="p-2 bg-emerald-50 rounded-xl">
              <DollarSign className="w-4 h-4 text-emerald-600" />
            </div>
            <Sparkline data={dailyData.slice(-7).map(d => d.revenue)} color="#10b981" />
          </div>
          <p className="text-[9px] text-gray-400 font-bold uppercase tracking-wider">إجمالي الدخل</p>
          <p className="font-mono text-xl font-extrabold text-gray-900 mt-0.5">{formatCurrency(grossRevenue)}</p>
          <div className="flex items-center gap-1 mt-2">
            {totalSessions > 0 ? (
              <span className="text-[9px] text-emerald-600 font-bold bg-emerald-50 px-1.5 py-0.5 rounded-full">{totalSessions} جلسة</span>
            ) : (
              <span className="text-[9px] text-gray-400">—</span>
            )}
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-gray-100 p-4 shadow-sm relative overflow-hidden">
          <div className="absolute top-0 left-0 w-full h-0.5 bg-rose-500"></div>
          <div className="flex items-center justify-between mb-3">
            <div className="p-2 bg-rose-50 rounded-xl">
              <ArrowDownRight className="w-4 h-4 text-rose-600" />
            </div>
            <Sparkline data={dailyData.slice(-7).map(d => d.expenses)} color="#f43f5e" />
          </div>
          <p className="text-[9px] text-gray-400 font-bold uppercase tracking-wider">المصاريف</p>
          <p className="font-mono text-xl font-extrabold text-rose-600 mt-0.5">{formatCurrency(totalExpenses)}</p>
          <div className="flex items-center gap-1 mt-2">
            <span className="text-[9px] text-gray-400">{filteredExpenses.length} فاتورة</span>
          </div>
        </div>

        <div className={`rounded-2xl border p-4 shadow-sm relative overflow-hidden ${netProfit >= 0 ? "bg-gradient-to-br from-indigo-900 to-indigo-950 border-indigo-800" : "bg-gradient-to-br from-rose-900 to-rose-950 border-rose-800"}`}>
          <div className={`absolute top-0 left-0 w-full h-0.5 ${netProfit >= 0 ? "bg-amber-400" : "bg-rose-400"}`}></div>
          <div className="flex items-center justify-between mb-3">
            <div className={`p-2 rounded-xl ${netProfit >= 0 ? "bg-white/10" : "bg-white/10"}`}>
              {netProfit >= 0 ? <TrendingUp className="w-4 h-4 text-amber-400" /> : <TrendingDown className="w-4 h-4 text-rose-300" />}
            </div>
            <Sparkline data={dailyData.slice(-7).map(d => d.profit)} color={netProfit >= 0 ? "#fbbf24" : "#fb7185"} />
          </div>
          <p className="text-[9px] text-indigo-300 font-bold uppercase tracking-wider">صافي الربح</p>
          <p className="font-mono text-xl font-extrabold text-amber-400 mt-0.5">{formatCurrency(netProfit)}</p>
          <div className="flex items-center gap-1 mt-2">
            <span className={`text-[9px] font-bold px-1.5 py-0.5 rounded-full ${netProfit >= 0 ? "text-amber-300 bg-white/10" : "text-rose-300 bg-white/10"}`}>
              {profitMarginPercent}% هامش الربح
            </span>
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-gray-100 p-4 shadow-sm relative overflow-hidden">
          <div className="absolute top-0 left-0 w-full h-0.5 bg-blue-500"></div>
          <div className="flex items-center justify-between mb-3">
            <div className="p-2 bg-blue-50 rounded-xl">
              <Activity className="w-4 h-4 text-blue-600" />
            </div>
            <Sparkline data={dailyData.slice(-7).map(d => d.sessions)} color="#3b82f6" />
          </div>
          <p className="text-[9px] text-gray-400 font-bold uppercase tracking-wider">الجلسات</p>
          <p className="font-mono text-xl font-extrabold text-gray-900 mt-0.5">{totalSessions}</p>
          <div className="flex items-center gap-2 mt-2">
            <span className="text-[9px] text-gray-400">{totalPlayHoursRounded}س لعب</span>
            <span className="text-[9px] text-gray-300">|</span>
            <span className="text-[9px] text-gray-400">{Math.round(avgPlayMinutes)}د متوسط</span>
          </div>
        </div>
      </div>

      {/* ═══ REVENUE BREAKDOWN + EXPENSE CATEGORIES ═══ */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4" dir="rtl">
        <div className="bg-white rounded-2xl border border-gray-100 p-5 shadow-sm">
          <h3 className="text-xs font-bold text-gray-900 mb-4 flex items-center gap-1.5">
            <PieChart className="w-3.5 h-3.5 text-indigo-600" />
            مصادر الدخل
          </h3>
          <div className="flex items-center gap-5">
            <DonutChart segments={donutSegments} size={120} strokeWidth={16} />
            <div className="space-y-3 flex-1">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <span className="w-2.5 h-2.5 rounded-sm bg-indigo-600 block"></span>
                  <span className="text-[10px] text-gray-600">ألعاب</span>
                </div>
                <span className="font-mono text-[11px] font-bold text-gray-800">{formatCurrency(totalPlayRevenue)}</span>
              </div>
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <span className="w-2.5 h-2.5 rounded-sm bg-emerald-500 block"></span>
                  <span className="text-[10px] text-gray-600">منتجات</span>
                </div>
                <span className="font-mono text-[11px] font-bold text-gray-800">{formatCurrency(totalProductRevenue)}</span>
              </div>
              <div className="border-t border-gray-100 pt-2 flex items-center justify-between">
                <span className="text-[10px] text-gray-400 font-bold">المجموع</span>
                <span className="font-mono text-[11px] font-extrabold text-gray-900">{formatCurrency(grossRevenue)}</span>
              </div>
            </div>
          </div>
        </div>

        <div className="bg-white rounded-2xl border border-gray-100 p-5 shadow-sm">
          <h3 className="text-xs font-bold text-gray-900 mb-4 flex items-center gap-1.5">
            <ArrowDownRight className="w-3.5 h-3.5 text-rose-500" />
            تصنيف المصروفات
          </h3>
          {expenseDonutSegments.length > 0 ? (
            <div className="flex items-center gap-5">
              <DonutChart segments={expenseDonutSegments} size={120} strokeWidth={16} />
              <div className="space-y-2 flex-1">
                {sortedExpenseCategories.map((c, i) => (
                  <div key={i} className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <span className="w-2.5 h-2.5 rounded-sm block" style={{ backgroundColor: c.color }}></span>
                      <span className="text-[10px] text-gray-600">{c.label}</span>
                    </div>
                    <span className="font-mono text-[11px] font-bold text-gray-800">{formatCurrency(c.amount)}</span>
                  </div>
                ))}
              </div>
            </div>
          ) : (
            <div className="flex items-center justify-center h-[120px]">
              <p className="text-gray-300 text-[10px]">لا توجد مصروفات</p>
            </div>
          )}
        </div>

        <div className="bg-white rounded-2xl border border-gray-100 p-5 shadow-sm">
          <h3 className="text-xs font-bold text-gray-900 mb-4 flex items-center gap-1.5">
            <Target className="w-3.5 h-3.5 text-indigo-600" />
            ملخص الأداء
          </h3>
          <div className="space-y-3">
            {[
              { icon: <Users className="w-3 h-3" />, label: "إجمالي الجلسات", value: `${totalSessions}`, color: "text-indigo-600" },
              { icon: <Clock className="w-3 h-3" />, label: "ساعات اللعب", value: `${totalPlayHoursRounded}س`, color: "text-blue-600" },
              { icon: <DollarSign className="w-3 h-3" />, label: "متوسط الدخل/جلسة", value: formatCurrency(avgRevenuePerSession), color: "text-emerald-600" },
              { icon: <Zap className="w-3 h-3" />, label: "متوسط مدة الجلسة", value: `${Math.round(avgPlayMinutes)} دقيقة`, color: "text-amber-600" },
              { icon: <PieChart className="w-3 h-3" />, label: "عدد الأجهزة النشطة", value: `${sortedDevices.length}`, color: "text-purple-600" },
            ].map((item, i) => (
              <div key={i} className="flex items-center justify-between py-1.5 border-b border-gray-50 last:border-0">
                <div className="flex items-center gap-2">
                  <span className={`${item.color}`}>{item.icon}</span>
                  <span className="text-[10px] text-gray-500">{item.label}</span>
                </div>
                <span className="font-mono text-[11px] font-bold text-gray-800">{item.value}</span>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* ═══ TREND LINE CHART ═══ */}
      {dailyData.length > 0 && (
        <div className="bg-white rounded-2xl border border-gray-100 p-5 shadow-sm" dir="rtl">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h3 className="text-xs font-bold text-gray-900 flex items-center gap-1.5">
                <Activity className="w-3.5 h-3.5 text-indigo-600" />
                المنحنى المالي — آخر {dailyData.length} يوم
              </h3>
              <p className="text-[9px] text-gray-400 mt-0.5">الإيرادات والمصروفات وصافي الأرباح</p>
            </div>
            <div className="flex items-center gap-3">
              <div className="flex items-center gap-1"><span className="w-2 h-0.5 bg-emerald-500 rounded"></span><span className="text-[8px] text-gray-400">إيراد</span></div>
              <div className="flex items-center gap-1"><span className="w-2 h-0.5 bg-rose-400 rounded"></span><span className="text-[8px] text-gray-400">مصروف</span></div>
              <div className="flex items-center gap-1"><span className="w-2 h-0.5 bg-indigo-600 rounded"></span><span className="text-[8px] text-gray-400">صافي</span></div>
            </div>
          </div>

          <div className="overflow-x-auto">
            <svg viewBox={`0 0 ${CHART_W} ${CHART_H}`} className="w-full min-w-[400px]" style={{ height: 160 }}>
              {[0, 0.25, 0.5, 0.75, 1].map((pct, i) => {
                const y = PAD_T + innerH * (1 - pct);
                const val = trendMin + trendRange * pct;
                return (
                  <g key={i}>
                    <line x1={PAD_L} y1={y} x2={CHART_W - PAD_R} y2={y} stroke="#f3f4f6" strokeWidth="1" />
                    <text x={PAD_L - 4} y={y + 3} textAnchor="end" className="fill-gray-300" fontSize="8" fontFamily="monospace">
                      {Math.round(val)}
                    </text>
                  </g>
                );
              })}

              {trendMin < 0 && (
                <line x1={PAD_L} y1={trendY(0)} x2={CHART_W - PAD_R} y2={trendY(0)} stroke="#e5e7eb" strokeWidth="1" strokeDasharray="4,3" />
              )}

              {dailyData.length > 1 && <path d={trendAreaRev} fill="url(#revGrad)" opacity="0.3" />}

              <defs>
                <linearGradient id="revGrad" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="0%" stopColor="#10b981" stopOpacity="0.2" />
                  <stop offset="100%" stopColor="#10b981" stopOpacity="0" />
                </linearGradient>
              </defs>

              {dailyData.length > 1 && (
                <>
                  <polyline points={trendLineExp} fill="none" stroke="#fb7185" strokeWidth="1.5" strokeLinejoin="round" opacity="0.7" />
                  <polyline points={trendLineProfit} fill="none" stroke="#4f46e5" strokeWidth="2" strokeLinejoin="round" strokeDasharray="6,3" />
                  <polyline points={trendLineRev} fill="none" stroke="#10b981" strokeWidth="2" strokeLinejoin="round" />
                </>
              )}

              {dailyData.map((d, i) => (
                <g key={i}>
                  <circle cx={trendX(i)} cy={trendY(d.revenue)} r="3" fill="#10b981" stroke="white" strokeWidth="1.5" />
                  <circle cx={trendX(i)} cy={trendY(d.profit)} r="2.5" fill="#4f46e5" stroke="white" strokeWidth="1.5" />
                  <text x={trendX(i)} y={CHART_H - 2} textAnchor="middle" className="fill-gray-300" fontSize="7" fontFamily="monospace">
                    {d.displayDate}
                  </text>
                </g>
              ))}
            </svg>
          </div>
        </div>
      )}

      {/* ═══ DEVICE PERFORMANCE (Professional — Play Time Only) ═══ */}
      <div className="bg-white rounded-2xl border border-gray-100 p-5 shadow-sm" dir="rtl">
        <h3 className="text-xs font-bold text-gray-900 mb-1 flex items-center gap-1.5">
          <Gamepad className="w-3.5 h-3.5 text-indigo-600" />
          أداء الأجهزة
        </h3>
        <p className="text-[9px] text-gray-400 mb-4">اضغط على أي جهاز لعرض التفاصيل</p>
        {sortedDevices.length > 0 ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
            {sortedDevices.map((dev, i) => {
              const playPct = maxDeviceRevenue > 0 ? (dev.playCost / maxDeviceRevenue) * 100 : 0;
              const deviceSessions = filteredLogs.filter(l => l.deviceName === dev.name);
              // Compute peak hour for this device
              const deviceHours: { [h: number]: number } = {};
              deviceSessions.forEach(l => {
                if (!l.startTime) return;
                const h = new Date(l.startTime).getHours();
                deviceHours[h] = (deviceHours[h] || 0) + (l.playCost || 0);
              });
              const peakH = Object.entries(deviceHours).sort((a, b) => b[1] - a[1])[0];
              const peakHourStr = peakH ? `${parseInt(peakH[0]) % 12 || 12}:00 ${parseInt(peakH[0]) >= 12 ? "م" : "ص"}` : "—";

              return (
                <button
                  key={dev.name}
                  onClick={() => setSelectedDevice(dev.name)}
                  className="p-4 bg-gray-50 rounded-xl border border-gray-100 hover:border-indigo-300 hover:bg-indigo-50/30 transition-all cursor-pointer text-right group"
                >
                  <div className="flex items-center justify-between mb-3">
                    <div className="flex items-center gap-2">
                      <div className={`w-7 h-7 rounded-lg flex items-center justify-center ${dev.name === "بيع مباشر" ? "bg-emerald-100" : dev.type === DeviceType.PLAYSTATION ? "bg-indigo-100" : "bg-blue-100"}`}>
                        {dev.name === "بيع مباشر"
                          ? <BadgeDollarSign className="w-3.5 h-3.5 text-emerald-600" />
                          : dev.type === DeviceType.PLAYSTATION 
                          ? <Gamepad className="w-3.5 h-3.5 text-indigo-600" /> 
                          : <Monitor className="w-3.5 h-3.5 text-blue-600" />}
                      </div>
                      <div>
                        <span className="text-[11px] font-bold text-gray-800 block">{dev.name}</span>
                        <span className="text-[8px] text-gray-400">#{i + 1} الأعلى إيراداً</span>
                      </div>
                    </div>
                    <ChevronLeft className="w-4 h-4 text-gray-300 group-hover:text-indigo-500 transition" />
                  </div>

                  {/* Revenue */}
                  <div className="mb-3">
                    <div className="flex items-center justify-between mb-1">
                      <span className="font-mono text-lg font-extrabold text-indigo-600">{formatCurrency(dev.playCost + (dev.productsCost || 0))}</span>
                    </div>
                    <div className="h-1.5 bg-gray-200 rounded-full overflow-hidden">
                      <div className="h-full bg-indigo-500 rounded-full transition-all" style={{ width: `${playPct}%` }}></div>
                    </div>
                  </div>

                  {/* Mini stats */}
                  <div className="grid grid-cols-3 gap-1.5">
                    <div className="text-center p-1.5 bg-white rounded-lg border border-gray-100">
                      <p className="font-mono text-[10px] font-bold text-gray-800">{dev.sessions}</p>
                      <p className="text-[7px] text-gray-400">جلسة</p>
                    </div>
                    <div className="text-center p-1.5 bg-white rounded-lg border border-gray-100">
                      <p className="font-mono text-[10px] font-bold text-gray-800">{Math.round(dev.duration)}د</p>
                      <p className="text-[7px] text-gray-400">وقت</p>
                    </div>
                    <div className="text-center p-1.5 bg-white rounded-lg border border-gray-100">
                      <p className="font-mono text-[10px] font-bold text-amber-600">{peakHourStr}</p>
                      <p className="text-[7px] text-gray-400">ذروة</p>
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        ) : (
          <div className="text-center py-10">
            <Gamepad className="w-8 h-8 text-gray-200 mx-auto mb-2" />
            <p className="text-gray-400 text-[10px]">لا توجد بيانات أجهزة</p>
          </div>
        )}
      </div>

      {/* ═══ PDF PRINT TEMPLATE ═══ */}
      <div id="printable-report-template" dir="rtl"
        style={{ position: "absolute", top: "-9999px", left: "-9999px", width: "800px", background: "#fff", color: "#000", padding: "40px", fontFamily: "Arial, sans-serif" }}>
        <div style={{ textAlign: "center", borderBottom: "3px solid #4f46e5", paddingBottom: "16px", marginBottom: "24px" }}>
          <h1 style={{ fontSize: "24px", fontWeight: "bold", color: "#1e1b4b", margin: 0 }}>Mr.Gamer — تقرير مالي</h1>
          <p style={{ fontSize: "12px", color: "#6b7280", marginTop: "8px" }}>الفترة: {periodLabel} | تاريخ الإصدار: {new Date().toLocaleString("ar-EG")}</p>
        </div>
        <table style={{ width: "100%", borderCollapse: "collapse", marginBottom: "24px", fontSize: "12px" }}>
          <tbody>
            {[["إجمالي الدخل", formatCurrency(grossRevenue)], ["إيرادات الألعاب", formatCurrency(totalPlayRevenue)], ["إيرادات المنتجات", formatCurrency(totalProductRevenue)],
              ["المصروفات", formatCurrency(totalExpenses)], ["صافي الربح", formatCurrency(netProfit)], ["نسبة الربح", `${profitMarginPercent}%`],
              ["الجلسات", `${totalSessions}`], ["ساعات اللعب", `${totalPlayHoursRounded}س`]].map(([l, v], i) => (
              <tr key={i} style={{ background: i % 2 === 0 ? "#f9fafb" : "#fff" }}>
                <td style={{ padding: "8px 12px", border: "1px solid #e5e7eb", fontWeight: "bold", color: "#374151" }}>{l}</td>
                <td style={{ padding: "8px 12px", border: "1px solid #e5e7eb", fontWeight: "bold" }}>{v}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {dailyData.length > 0 && <>
          <h2 style={{ fontSize: "14px", fontWeight: "bold", color: "#1e1b4b", marginBottom: "8px" }}>الملخص اليومي</h2>
          <table style={{ width: "100%", borderCollapse: "collapse", marginBottom: "24px", fontSize: "10px" }}>
            <thead><tr style={{ background: "#4f46e5", color: "#fff" }}>
              <th style={{ padding: "6px", border: "1px solid #4338ca" }}>التاريخ</th>
              <th style={{ padding: "6px", border: "1px solid #4338ca" }}>جلسات</th>
              <th style={{ padding: "6px", border: "1px solid #4338ca" }}>الوقت</th>
              <th style={{ padding: "6px", border: "1px solid #4338ca" }}>الإيراد</th>
              <th style={{ padding: "6px", border: "1px solid #4338ca" }}>المصروف</th>
              <th style={{ padding: "6px", border: "1px solid #4338ca" }}>الصافي</th>
            </tr></thead>
            <tbody>
              {dailyData.map((d, i) => (
                <tr key={i} style={{ background: i % 2 === 0 ? "#f9fafb" : "#fff" }}>
                  <td style={{ padding: "6px", border: "1px solid #e5e7eb", fontWeight: "bold" }}>{d.date}</td>
                  <td style={{ padding: "6px", border: "1px solid #e5e7eb", textAlign: "center" }}>{d.sessions}</td>
                  <td style={{ padding: "6px", border: "1px solid #e5e7eb", textAlign: "center" }}>{Math.round(d.minutes)}د</td>
                  <td style={{ padding: "6px", border: "1px solid #e5e7eb", color: "#059669", fontWeight: "bold" }}>{formatCurrency(d.revenue)}</td>
                  <td style={{ padding: "6px", border: "1px solid #e5e7eb", color: "#e11d48", fontWeight: "bold" }}>{formatCurrency(d.expenses)}</td>
                  <td style={{ padding: "6px", border: "1px solid #e5e7eb", fontWeight: "bold" }}>{formatCurrency(d.profit)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </>}
        <h2 style={{ fontSize: "14px", fontWeight: "bold", color: "#1e1b4b", marginBottom: "8px" }}>الأجهزة</h2>
        <table style={{ width: "100%", borderCollapse: "collapse", marginBottom: "24px", fontSize: "11px" }}>
          <thead><tr style={{ background: "#4f46e5", color: "#fff" }}>
            <th style={{ padding: "6px", border: "1px solid #4338ca" }}>الجهاز</th>
            <th style={{ padding: "6px", border: "1px solid #4338ca" }}>جلسات</th>
            <th style={{ padding: "6px", border: "1px solid #4338ca" }}>الوقت</th>
            <th style={{ padding: "6px", border: "1px solid #4338ca" }}>الإيراد</th>
          </tr></thead>
          <tbody>
            {sortedDevices.map((d, i) => (
              <tr key={i} style={{ background: i % 2 === 0 ? "#f9fafb" : "#fff" }}>
                <td style={{ padding: "6px", border: "1px solid #e5e7eb" }}>{d.name}</td>
                <td style={{ padding: "6px", border: "1px solid #e5e7eb", textAlign: "center" }}>{d.sessions}</td>
                <td style={{ padding: "6px", border: "1px solid #e5e7eb", textAlign: "center" }}>{Math.round(d.duration)}د</td>
                <td style={{ padding: "6px", border: "1px solid #e5e7eb", fontWeight: "bold" }}>{formatCurrency(d.playCost)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <p style={{ textAlign: "center", fontSize: "9px", color: "#9ca3af", marginTop: "20px" }}>تم إنشاء هذا التقرير تلقائياً بواسطة تطبيق Mr.Gamer</p>
      </div>

      {/* ═══ DEVICE DETAIL MODAL ═══ */}
      {selectedDeviceData && (
        <DeviceDetailModal
          device={selectedDeviceData}
          sessions={selectedDeviceSessions}
          allLogs={filteredLogs}
          onClose={() => setSelectedDevice(null)}
        />
      )}
    </div>
  );
}
