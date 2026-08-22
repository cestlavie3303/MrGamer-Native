import React, { useState, useMemo } from "react";
import { LoggedSession, Expense, DeviceType } from "../types";
import { 
  History, 
  TrendingUp, 
  ShoppingBag, 
  BadgeDollarSign,
  FileText, 
  Clock, 
  Search, 
  ArrowDownCircle, 
  Monitor,
  Gamepad,
  X,
  Users,
  ChevronLeft,
  ChevronRight,
  ChevronsLeft,
  ChevronsRight,
  Eye
} from "lucide-react";
import { formatCurrency } from "../utils/calculations";

interface LogsViewProps {
  logs: LoggedSession[];
  expenses: Expense[];
  shiftDate: string;
}

type FilterPeriod = "today" | "week" | "month" | "custom";

const PAGE_SIZE = 10;

export default function LogsView({ logs, expenses, shiftDate }: LogsViewProps) {
  const [period, setPeriod] = useState<FilterPeriod>("today");
  const [selectedCustomDate, setSelectedCustomDate] = useState<string>(shiftDate);
  const [searchTerm, setSearchTerm] = useState("");
  const [sessionPage, setSessionPage] = useState(1);
  const [expensePage, setExpensePage] = useState(1);
  const [selectedSessionLog, setSelectedSessionLog] = useState<LoggedSession | null>(null);

  // ── Date helpers ──
  const getPeriodStartTimestamp = (periodType: FilterPeriod): number => {
    const now = new Date();
    now.setHours(0, 0, 0, 0);
    if (periodType === "today") return now.getTime();
    if (periodType === "week") {
      const d = new Date(now); d.setDate(now.getDate() - 7); return d.getTime();
    }
    if (periodType === "month") {
      const d = new Date(now); d.setMonth(now.getMonth() - 1); return d.getTime();
    }
    return 0;
  };

  const isDateMatch = (itemDate: string, timestamp: number): boolean => {
    if (period === "custom") return itemDate === selectedCustomDate;
    if (period === "today") return itemDate === shiftDate;
    return timestamp >= getPeriodStartTimestamp(period);
  };

  // ── Filtered data ──
  const filteredLogs = useMemo(() =>
    logs.filter(log => {
      if (!isDateMatch(log.shiftDate, log.endTime)) return false;
      if (searchTerm) {
        const s = searchTerm.toLowerCase();
        return log.deviceName.toLowerCase().includes(s) || log.customerName.toLowerCase().includes(s);
      }
      return true;
    }).sort((a, b) => (b.endTime || 0) - (a.endTime || 0)),
    [logs, period, selectedCustomDate, shiftDate, searchTerm]
  );

  const filteredExpenses = useMemo(() =>
    expenses.filter(e => isDateMatch(e.date, e.timestamp)).sort((a, b) => b.timestamp - a.timestamp),
    [expenses, period, selectedCustomDate, shiftDate]
  );

  // ── KPIs ──
  const totalPlayEarnings = filteredLogs.reduce((s, l) => s + l.playCost, 0);
  const totalProductEarnings = filteredLogs.reduce((s, l) => s + l.productsCost, 0);
  const totalExpenses = filteredExpenses.reduce((s, e) => s + e.amount, 0);
  const netIncome = totalPlayEarnings + totalProductEarnings - totalExpenses;

  // ── Pagination: sessions ──
  const totalSessionPages = Math.max(1, Math.ceil(filteredLogs.length / PAGE_SIZE));
  const safeSessionPage = Math.min(sessionPage, totalSessionPages);
  const paginatedLogs = filteredLogs.slice((safeSessionPage - 1) * PAGE_SIZE, safeSessionPage * PAGE_SIZE);

  // ── Pagination: expenses ──
  const totalExpensePages = Math.max(1, Math.ceil(filteredExpenses.length / PAGE_SIZE));
  const safeExpensePage = Math.min(expensePage, totalExpensePages);
  const paginatedExpenses = filteredExpenses.slice((safeExpensePage - 1) * PAGE_SIZE, safeExpensePage * PAGE_SIZE);

  // Reset pages on filter change
  const handlePeriodChange = (p: FilterPeriod) => { setPeriod(p); setSessionPage(1); setExpensePage(1); };
  const handleSearch = (v: string) => { setSearchTerm(v); setSessionPage(1); };

  // ── Page number buttons ──
  const getPageNumbers = (current: number, total: number): (number | "...")[] => {
    if (total <= 5) return Array.from({ length: total }, (_, i) => i + 1);
    const pages: (number | "...")[] = [];
    pages.push(1);
    if (current > 3) pages.push("...");
    for (let i = Math.max(2, current - 1); i <= Math.min(total - 1, current + 1); i++) pages.push(i);
    if (current < total - 2) pages.push("...");
    pages.push(total);
    return pages;
  };

  return (
    <div className="space-y-5" id="logs-view-container">
      {/* ═══ HEADER ═══ */}
      <div className="bg-white p-5 rounded-2xl shadow-sm border border-gray-100 flex flex-col md:flex-row md:items-center md:justify-between gap-4">
        <div>
          <h2 className="text-lg font-extrabold text-gray-900 flex items-center gap-2">
            <div className="p-1.5 bg-indigo-600 rounded-lg">
              <History className="w-4 h-4 text-white" />
            </div>
            سجل العمليات المكتملة
          </h2>
          <p className="text-[11px] text-gray-400 mt-1">مراجعة تفاصيل الجلسات والمصروفات</p>
        </div>
        <div className="flex flex-wrap items-center gap-2" dir="rtl">
          {[
            { id: "today", label: "اليوم" },
            { id: "week", label: "الأسبوع" },
            { id: "month", label: "الشهر" },
            { id: "custom", label: "محدد" },
          ].map((p) => (
            <button
              key={p.id}
              onClick={() => handlePeriodChange(p.id as FilterPeriod)}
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
            <input type="date" value={selectedCustomDate} onChange={e => { setSelectedCustomDate(e.target.value); setSessionPage(1); setExpensePage(1); }}
              className="px-2 py-1 border border-gray-200 focus:border-indigo-400 rounded-lg text-[10px] outline-hidden font-mono text-gray-600" />
          )}
        </div>
      </div>

      {/* ═══ KPI CARDS ═══ */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3" dir="rtl">
        <div className="bg-white p-4 rounded-xl border border-gray-100 shadow-sm flex items-center gap-3">
          <div className="p-2 bg-indigo-50 rounded-xl shrink-0"><Clock className="w-4 h-4 text-indigo-600" /></div>
          <div>
            <span className="text-[9px] text-gray-400 font-bold block">إيراد ألعاب</span>
            <span className="font-mono text-sm font-extrabold text-gray-900">{formatCurrency(totalPlayEarnings)}</span>
          </div>
        </div>
        <div className="bg-white p-4 rounded-xl border border-gray-100 shadow-sm flex items-center gap-3">
          <div className="p-2 bg-emerald-50 rounded-xl shrink-0"><ShoppingBag className="w-4 h-4 text-emerald-600" /></div>
          <div>
            <span className="text-[9px] text-gray-400 font-bold block">إيراد منتجات</span>
            <span className="font-mono text-sm font-extrabold text-gray-900">{formatCurrency(totalProductEarnings)}</span>
          </div>
        </div>
        <div className="bg-white p-4 rounded-xl border border-gray-100 shadow-sm flex items-center gap-3">
          <div className="p-2 bg-rose-50 rounded-xl shrink-0"><ArrowDownCircle className="w-4 h-4 text-rose-600" /></div>
          <div>
            <span className="text-[9px] text-gray-400 font-bold block">المصروفات</span>
            <span className="font-mono text-sm font-extrabold text-rose-600">{formatCurrency(totalExpenses)}</span>
          </div>
        </div>
        <div className="bg-gray-900 p-4 rounded-xl border border-gray-800 flex items-center gap-3">
          <div className="p-2 bg-white/10 rounded-xl shrink-0"><TrendingUp className="w-4 h-4 text-amber-400" /></div>
          <div>
            <span className="text-[9px] text-gray-400 font-bold block">صافي الدخل</span>
            <span className="font-mono text-sm font-extrabold text-amber-400">{formatCurrency(netIncome)}</span>
          </div>
        </div>
      </div>

      {/* ═══ MAIN GRID ═══ */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-5" dir="rtl">

        {/* ═══ SESSIONS TABLE ═══ */}
        <div className="lg:col-span-2 bg-white rounded-2xl border border-gray-100 shadow-sm">
          {/* Table header */}
          <div className="p-5 pb-0">
            <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 mb-4">
              <div>
                <h3 className="text-sm font-bold text-gray-900 flex items-center gap-1.5">
                  <FileText className="w-4 h-4 text-indigo-600" />
                  جلسات اللعب
                  <span className="text-[10px] font-normal text-gray-400 mr-1">({filteredLogs.length} سجل)</span>
                </h3>
              </div>
              <div className="relative">
                <span className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400"><Search className="w-3.5 h-3.5" /></span>
                <input type="text" placeholder="بحث..." value={searchTerm} onChange={e => handleSearch(e.target.value)}
                  className="bg-gray-50 border border-gray-200 focus:border-indigo-500 focus:bg-white rounded-lg pr-9 pl-3 py-1.5 text-[11px] text-gray-800 outline-hidden w-44" />
              </div>
            </div>
          </div>

          {filteredLogs.length > 0 ? (
            <>
              {/* Table */}
              <div className="overflow-x-auto">
                <table className="w-full text-[11px]">
                  <thead>
                    <tr className="bg-gray-50/80 border-y border-gray-100">
                      <th className="py-2.5 px-3 text-right font-bold text-gray-500 w-8">#</th>
                      <th className="py-2.5 px-3 text-right font-bold text-gray-500">النوع</th>
                      <th className="py-2.5 px-3 text-right font-bold text-gray-500">الزبون</th>
                      <th className="py-2.5 px-3 text-center font-bold text-gray-500 hidden sm:table-cell">اللاعبون</th>
                      <th className="py-2.5 px-3 text-center font-bold text-gray-500">الإيراد</th>
                      <th className="py-2.5 px-3 text-center font-bold text-gray-500 w-10"></th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-50">
                    {paginatedLogs.map((log, idx) => {
                      const totalDue = (log.playCost || 0) + (log.productsCost || 0);
                      const lastPlayers = log.playersHistory?.length > 0
                        ? log.playersHistory[log.playersHistory.length - 1].playersCount : 0;
                      const rowNum = (safeSessionPage - 1) * PAGE_SIZE + idx + 1;
                      const isDirectSale = log.deviceName === "بيع مباشر";
                      const productsSummary = (log.products && log.products.length > 0)
                        ? log.products.map(p => `${p.name} × ${p.quantity}`).join("  |  ")
                        : null;
                      return (
                        <tr key={log.id} className="hover:bg-indigo-50/30 transition-colors">
                          <td className="py-3 px-3 text-gray-300 font-mono text-[10px]">{rowNum}</td>
                          <td className="py-3 px-3">
                            <div className="flex flex-col gap-1">
                              <div className="flex items-center gap-1.5">
                                {isDirectSale ? (
                                  <>
                                    <div className="w-6 h-6 rounded-lg bg-emerald-100 flex items-center justify-center shrink-0">
                                      <BadgeDollarSign className="w-3 h-3 text-emerald-600" />
                                    </div>
                                    <span className="font-bold text-emerald-700">بيع مباشر</span>
                                  </>
                                ) : (
                                  <>
                                    <div className={`w-6 h-6 rounded-lg flex items-center justify-center shrink-0 ${
                                      log.deviceType === DeviceType.PLAYSTATION ? "bg-indigo-100" : "bg-blue-100"
                                    }`}>
                                      {log.deviceType === DeviceType.PLAYSTATION
                                        ? <Gamepad className="w-3 h-3 text-indigo-600" />
                                        : <Monitor className="w-3 h-3 text-blue-600" />}
                                    </div>
                                    <span className="font-bold text-gray-800 truncate max-w-[100px]">{log.deviceName}</span>
                                  </>
                                )}
                              </div>
                              {productsSummary && (
                                <span className="text-[10px] text-gray-500 font-medium truncate max-w-[160px] mr-7.5" dir="rtl">{productsSummary}</span>
                              )}
                            </div>
                          </td>
                          <td className="py-3 px-3 text-gray-600 truncate max-w-[80px]">{log.customerName || "—"}</td>
                          <td className="py-3 px-3 text-center hidden sm:table-cell">
                            {isDirectSale ? (
                              <span className="inline-flex items-center justify-center min-w-[20px] h-5 bg-emerald-50 text-emerald-600 rounded-md text-[10px] font-bold">م</span>
                            ) : (
                              <span className="inline-flex items-center justify-center min-w-[20px] h-5 bg-indigo-50 text-indigo-600 rounded-md text-[10px] font-bold">{lastPlayers}</span>
                            )}
                          </td>
                          <td className="py-3 px-3 text-center font-mono font-extrabold text-indigo-600">{formatCurrency(totalDue)}</td>
                          <td className="py-3 px-3 text-center">
                            {!isDirectSale && (
                              <button onClick={() => setSelectedSessionLog(log)}
                                className="p-1.5 rounded-lg hover:bg-indigo-100 transition text-gray-400 hover:text-indigo-600 cursor-pointer">
                                <Eye className="w-3.5 h-3.5" />
                              </button>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              {/* Pagination */}
              <div className="px-5 py-3 border-t border-gray-100 flex items-center justify-between">
                <span className="text-[10px] text-gray-400 font-mono">
                  {(safeSessionPage - 1) * PAGE_SIZE + 1}–{Math.min(safeSessionPage * PAGE_SIZE, filteredLogs.length)} من {filteredLogs.length}
                </span>
                <div className="flex items-center gap-1">
                  <button onClick={() => setSessionPage(1)} disabled={safeSessionPage <= 1}
                    className="p-1.5 rounded-lg hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition text-gray-500 cursor-pointer">
                    <ChevronsRight className="w-3.5 h-3.5" />
                  </button>
                  <button onClick={() => setSessionPage(p => Math.max(1, p - 1))} disabled={safeSessionPage <= 1}
                    className="p-1.5 rounded-lg hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition text-gray-500 cursor-pointer">
                    <ChevronRight className="w-3.5 h-3.5" />
                  </button>
                  {getPageNumbers(safeSessionPage, totalSessionPages).map((p, i) =>
                    p === "..." ? (
                      <span key={`e${i}`} className="px-1 text-gray-300 text-[10px]">...</span>
                    ) : (
                      <button key={p} onClick={() => setSessionPage(p as number)}
                        className={`min-w-[28px] h-7 rounded-lg text-[11px] font-bold transition cursor-pointer ${
                          safeSessionPage === p
                            ? "bg-indigo-600 text-white shadow-sm"
                            : "hover:bg-gray-100 text-gray-500"
                        }`}>
                        {p}
                      </button>
                    )
                  )}
                  <button onClick={() => setSessionPage(p => Math.min(totalSessionPages, p + 1))} disabled={safeSessionPage >= totalSessionPages}
                    className="p-1.5 rounded-lg hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition text-gray-500 cursor-pointer">
                    <ChevronLeft className="w-3.5 h-3.5" />
                  </button>
                  <button onClick={() => setSessionPage(totalSessionPages)} disabled={safeSessionPage >= totalSessionPages}
                    className="p-1.5 rounded-lg hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition text-gray-500 cursor-pointer">
                    <ChevronsLeft className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            </>
          ) : (
            <div className="text-center py-12">
              <FileText className="w-8 h-8 text-gray-200 mx-auto mb-2" />
              <p className="text-gray-400 text-[11px]">لا توجد جلسات مطابقة</p>
            </div>
          )}
        </div>

        {/* ═══ EXPENSES ═══ */}
        <div className="bg-white rounded-2xl border border-gray-100 shadow-sm flex flex-col">
          <div className="p-5 pb-0">
            <h3 className="text-sm font-bold text-gray-900 pb-3 border-b border-gray-50 flex items-center gap-1.5">
              <ArrowDownCircle className="w-4 h-4 text-rose-500" />
              المصروفات
              <span className="text-[10px] font-normal text-gray-400 mr-1">({filteredExpenses.length})</span>
            </h3>
          </div>

          {filteredExpenses.length > 0 ? (
            <>
              <div className="p-5 space-y-2 flex-1">
                {paginatedExpenses.map((exp) => {
                  const catLabel = exp.category === "fawateer" ? "فواتير"
                    : exp.category === "purchases" ? "مشتريات"
                    : exp.category === "maintenance" ? "صيانة" : "أخرى";
                  return (
                    <div key={exp.id} className="p-3 bg-gray-50 rounded-xl border border-gray-100">
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2 mb-1">
                            <span className="text-[8px] bg-rose-100 text-rose-700 px-1.5 py-0.5 rounded font-bold shrink-0">{catLabel}</span>
                            <span className="text-[8px] text-gray-400 font-mono shrink-0">
                              {new Date(exp.timestamp).toLocaleTimeString("ar-JO", { hour: "2-digit", minute: "2-digit" })}
                            </span>
                          </div>
                          <p className="text-[11px] text-gray-700 font-medium truncate">{exp.description}</p>
                          <span className="text-[8px] text-gray-300 font-mono block mt-0.5">{exp.date}</span>
                        </div>
                        <span className="font-mono text-xs font-extrabold text-rose-600 shrink-0">{formatCurrency(exp.amount)}</span>
                      </div>
                    </div>
                  );
                })}
              </div>

              {/* Expense Pagination */}
              {totalExpensePages > 1 && (
                <div className="px-5 py-3 border-t border-gray-100 flex items-center justify-between">
                  <span className="text-[10px] text-gray-400 font-mono">
                    {safeExpensePage}/{totalExpensePages}
                  </span>
                  <div className="flex items-center gap-1">
                    <button onClick={() => setExpensePage(p => Math.min(totalExpensePages, p + 1))} disabled={safeExpensePage >= totalExpensePages}
                      className="p-1.5 rounded-lg hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition text-gray-500 cursor-pointer">
                      <ChevronRight className="w-3.5 h-3.5" />
                    </button>
                    <button onClick={() => setExpensePage(p => Math.max(1, p - 1))} disabled={safeExpensePage <= 1}
                      className="p-1.5 rounded-lg hover:bg-gray-100 disabled:opacity-30 disabled:cursor-not-allowed transition text-gray-500 cursor-pointer">
                      <ChevronLeft className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              )}
            </>
          ) : (
            <div className="text-center py-12 flex-1 flex flex-col items-center justify-center">
              <ArrowDownCircle className="w-8 h-8 text-gray-200 mx-auto mb-2" />
              <p className="text-gray-400 text-[11px]">لا توجد مصروفات</p>
            </div>
          )}
        </div>
      </div>

      {/* ═══ SESSION DETAIL MODAL ═══ */}
      {selectedSessionLog && (
        <div className="fixed inset-0 bg-gray-950/40 backdrop-blur-sm flex items-center justify-center z-50 p-4" onClick={() => setSelectedSessionLog(null)}>
          <div className="bg-white rounded-3xl shadow-2xl w-full max-w-md overflow-hidden" onClick={e => e.stopPropagation()}>
            {/* Header */}
            <div className="bg-gray-900 text-white p-5 flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <div className={`p-2 rounded-xl ${selectedSessionLog.deviceType === DeviceType.PLAYSTATION ? "bg-indigo-500/20" : "bg-blue-500/20"}`}>
                  {selectedSessionLog.deviceType === DeviceType.PLAYSTATION
                    ? <Gamepad className="w-4 h-4 text-indigo-400" />
                    : <Monitor className="w-4 h-4 text-blue-400" />}
                </div>
                <div>
                  <h3 className="font-bold text-sm">{selectedSessionLog.deviceName}</h3>
                  <p className="text-[9px] text-gray-400">{selectedSessionLog.customerName || "زبون"}</p>
                </div>
              </div>
              <button onClick={() => setSelectedSessionLog(null)} className="p-2 rounded-xl hover:bg-gray-800 transition cursor-pointer">
                <X className="w-4 h-4 text-gray-400" />
              </button>
            </div>

            <div className="p-5 space-y-4 text-right" dir="rtl">
              {/* Time */}
              <div className="grid grid-cols-2 gap-2">
                <div className="p-3 bg-gray-50 rounded-xl border border-gray-100">
                  <span className="text-[8px] text-gray-400 font-bold block mb-0.5">بداية اللعب</span>
                  <span className="text-[11px] font-mono font-bold text-gray-800">
                    {new Date(selectedSessionLog.startTime).toLocaleTimeString("ar-JO", { hour: "2-digit", minute: "2-digit" })}
                  </span>
                </div>
                <div className="p-3 bg-gray-50 rounded-xl border border-gray-100">
                  <span className="text-[8px] text-gray-400 font-bold block mb-0.5">نهاية اللعب</span>
                  <span className="text-[11px] font-mono font-bold text-gray-800">
                    {new Date(selectedSessionLog.endTime).toLocaleTimeString("ar-JO", { hour: "2-digit", minute: "2-digit" })}
                  </span>
                </div>
              </div>

              {/* Duration + Players */}
              <div className="grid grid-cols-3 gap-2">
                <div className="p-3 bg-indigo-50 rounded-xl border border-indigo-100 text-center">
                  <Clock className="w-3.5 h-3.5 text-indigo-500 mx-auto mb-1" />
                  <p className="font-mono text-sm font-extrabold text-indigo-700">{Math.round(selectedSessionLog.totalDurationMinutes)}د</p>
                  <p className="text-[8px] text-indigo-400">المدة</p>
                </div>
                <div className="p-3 bg-violet-50 rounded-xl border border-violet-100 text-center">
                  <Users className="w-3.5 h-3.5 text-violet-500 mx-auto mb-1" />
                  <p className="font-mono text-sm font-extrabold text-violet-700">
                    {selectedSessionLog.playersHistory?.length > 0
                      ? selectedSessionLog.playersHistory[selectedSessionLog.playersHistory.length - 1].playersCount : 0}
                  </p>
                  <p className="text-[8px] text-violet-400">لاعب</p>
                </div>
                <div className="p-3 bg-amber-50 rounded-xl border border-amber-100 text-center">
                  <Gamepad className="w-3.5 h-3.5 text-amber-500 mx-auto mb-1" />
                  <p className="text-[10px] font-bold text-amber-700">{selectedSessionLog.deviceType === DeviceType.PLAYSTATION ? "PS" : "PC"}</p>
                  <p className="text-[8px] text-amber-400">الجهاز</p>
                </div>
              </div>

              {/* Player Segments */}
              {selectedSessionLog.playersHistory && selectedSessionLog.playersHistory.length > 0 && (
                <div>
                  <span className="text-[10px] font-bold text-gray-700 block mb-1.5">تفصيل الفترات</span>
                  <div className="bg-indigo-50/50 rounded-xl p-3 border border-indigo-100/50 space-y-1.5">
                    {selectedSessionLog.playersHistory.map((seg, idx) => (
                      <div key={idx} className="flex justify-between items-center text-[10px] border-b border-indigo-100/30 pb-1 last:border-0 last:pb-0">
                        <span className="text-gray-600">{seg.playersCount} لاعب — {Math.round(seg.minutes)} دقيقة</span>
                        <span className="font-mono font-bold text-indigo-700">{formatCurrency(seg.cost)}</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* Products */}
              {selectedSessionLog.products.length > 0 && (
                <div>
                  <span className="text-[10px] font-bold text-gray-700 block mb-1.5">المنتجات المباعة</span>
                  <div className="bg-gray-50 rounded-xl p-3 border border-gray-100 space-y-1.5">
                    {selectedSessionLog.products.map((p, idx) => (
                      <div key={idx} className="flex justify-between items-center text-[10px] border-b border-gray-100/50 pb-1 last:border-0 last:pb-0">
                        <span className="text-gray-700">{p.name} × {p.quantity}</span>
                        <span className="font-mono font-bold text-gray-800">{formatCurrency(p.sellPrice * p.quantity)}</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* Financial Summary */}
              <div className="bg-gray-900 text-white p-4 rounded-xl space-y-2">
                <div className="flex justify-between text-[11px]">
                  <span className="text-gray-400">تكلفة اللعب</span>
                  <span className="font-mono">{formatCurrency(selectedSessionLog.playCost)} {selectedSessionLog.isPlayPrepaid ? "(مدفوع)" : ""}</span>
                </div>
                <div className="flex justify-between text-[11px]">
                  <span className="text-gray-400">المنتجات</span>
                  <span className="font-mono">{formatCurrency(selectedSessionLog.productsCost)} {selectedSessionLog.isProductsPrepaid ? "(مدفوع)" : ""}</span>
                </div>
                <div className="flex justify-between border-t border-gray-800 pt-2 text-sm font-bold text-amber-300">
                  <span>الإجمالي</span>
                  <span className="font-mono">{formatCurrency(selectedSessionLog.grandTotal)}</span>
                </div>
              </div>
            </div>

            <div className="p-4 bg-gray-50 border-t border-gray-100 flex justify-end">
              <button onClick={() => setSelectedSessionLog(null)}
                className="bg-gray-900 text-white text-[11px] font-bold px-5 py-2 rounded-xl transition cursor-pointer hover:bg-gray-800">
                إغلاق
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
