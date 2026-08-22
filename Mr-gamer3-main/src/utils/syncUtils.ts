import { AppState } from "./store";
import { getDeviceClockOffsetMs } from "./clockSync";
import { encodeToBase64, decodeFromBase64 } from "./lzCompress";

/**
 * ULTRA-SAFE HIGH-DENSITY COMPRESSION (V5)
 * Extremely defensive coding to prevent crashes on older devices or with corrupted data.
 */
export function compressSyncState(state: any): string {
  try {
    if (!state || !state.shift) throw new Error("بيانات الوردية مفقودة");

    const today = state.shift.currentDate;
    const statusMap: Record<string, number> = { "available": 0, "active": 1, "paused": 2 };

    const syncData = [
      state.shift.currentDate || "", // [0]
      state.shift.isOpen ? 1 : 0,    // [1]
      // [2] Products — send essential data only (no images — they're base64 and bloat the QR)
      (state.products || []).map((p: any) => [p.id, p.name, p.category || "", p.buyPrice, p.sellPrice, p.currentStock, p.minStock || p.minStockThreshold || 0]),
      // [3] Active Devices
      (state.devices || []).filter((d: any) => d.status !== "available").map((d: any) => [
        d.id,
        statusMap[d.status] || 0,
        d.activeSession ? [
          d.activeSession.customerName || "زبون", // [0]
          d.activeSession.startTime || Date.now(), // [1]
          d.activeSession.selectedDurationMinutes || 0, // [2]
          d.activeSession.targetAmount || 0, // [3]
          (d.activeSession.addedProducts || []).map((ap: any) => [ap.productId, ap.quantity]), // [4]
          (d.activeSession.segments || []).map((seg: any) => [seg.playersCount, seg.ratePerHour, seg.accumulatedMs]), // [5]
          d.activeSession.isPlayPrepaid ? 1 : 0, // [6]
          d.activeSession.isProductsPrepaid ? 1 : 0, // [7]
          d.activeSession.lastTickTimestamp || Date.now(), // [8] last tick on the session's own clock
          d.activeSession.clockOffsetMs || 0, // [9] reserved (always 0)
          d.activeSession.endTime || (d.activeSession.selectedDurationMinutes > 0
            ? (d.activeSession.startTime || Date.now()) + d.activeSession.selectedDurationMinutes * 60000
            : 0) // [10] absolute end time of timed sessions (0 for open sessions)
        ] : null
      ]),
      // [4] Today's Expenses
      (state.expenses || []).filter((e: any) => e && e.date === today).map((e: any) => [
        e.id, e.category, e.description || "", e.amount || 0, e.timestamp || Date.now()
      ]),
      // [5] Today's Full Logs
      (state.logs || []).filter((l: any) => l && l.shiftDate === today).map((l: any) => [
        l.id,           // [0]
        l.deviceId,     // [1]
        l.deviceName || "جهاز",   // [2]
        l.deviceType || "PS4",   // [3]
        l.customerName || "زبون", // [4]
        l.startTime || 0,    // [5]
        l.endTime || 0,      // [6]
        l.totalDurationMinutes || 0, // [7]
        l.playCost || 0,     // [8]
        l.productsCost || 0, // [9]
        l.grandTotal || 0,   // [10]
        l.isPlayPrepaid ? 1 : 0, // [11]
        l.isProductsPrepaid ? 1 : 0, // [12]
        (l.products || []).map((p: any) => [p.productId, p.quantity, p.sellPrice || 0]), // [13]
        (l.playersHistory || []).map((ph: any) => [ph.playersCount, ph.minutes, ph.cost]) // [14]
      ]),
      // [6] Sender's local device time at compression (used to align clocks between devices)
      Date.now()
    ];

    const jsonStr = JSON.stringify(syncData);
    return encodeToBase64(jsonStr);
  } catch (err: any) {
    console.error("Compression failed:", err);
    throw new Error(`خطأ في ضغط البيانات: ${err.message}`);
  }
}

/**
 * DECOMPRESSION (V5)
 */
export function decompressSyncState(compressed: string): any {
  try {
    // Try new compact format first, fall back to legacy base64
    let jsonStr: string;
    try {
      jsonStr = decodeFromBase64(compressed);
      // If decoding doesn't produce valid JSON, try legacy format
      if (!jsonStr.startsWith('[') && !jsonStr.startsWith('{')) throw new Error('not json');
    } catch {
      // Legacy format: encodeURIComponent + btoa
      jsonStr = decodeURIComponent(
        Array.from(atob(compressed))
          .map(c => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
          .join('')
      );
    }
    const raw = JSON.parse(jsonStr);

    if (!Array.isArray(raw) || raw.length < 6) throw new Error("تنسيق الكود غير صحيح");

    const [shiftDate, shiftOpen, prods, devs, exps, logs, deviceTime] = raw;

    return {
      shift: { currentDate: shiftDate, isOpen: shiftOpen === 1 },
      products: (prods || []).map((p: any) => ({
        id: p[0],
        name: p[1] || "",
        category: p[2] || "",
        buyPrice: p[3] || 0,
        sellPrice: p[4] || 0,
        currentStock: p[5] || 0,
        minStock: p[6] || 0,
        image: ""
      })),
      devices: (devs || []).map((d: any) => ({
        id: d[0],
        status: d[1] === 1 ? "active" : "paused",
        activeSession: d[2] ? (() => {
          // The session's times (startTime/lastTickTimestamp) stay on the SENDER's clock and are
          // kept exactly as-is. The receiving device measures elapsed with its own clock from the
          // sender's last tick, so the time between generating the QR and scanning it is irrelevant
          // and both devices show the exact same elapsed/remaining time (device clocks must be in
          // sync, e.g. automatic network time — which Android does by default).
          return {
            customerName: d[2][0],
            startTime: d[2][1],
            selectedDurationMinutes: d[2][2],
            targetAmount: d[2][3],
            addedProducts: (d[2][4] || []).map((ap: any) => ({ productId: ap[0], quantity: ap[1] })),
            segments: (d[2][5] || []).map((seg: any) => ({ playersCount: seg[0], ratePerHour: seg[1], accumulatedMs: seg[2] })),
            isPlayPrepaid: d[2][6] === 1,
            isProductsPrepaid: d[2][7] === 1,
            lastTickTimestamp: d[2][8] || Date.now(),
            clockOffsetMs: 0,
            endTime: d[2][10] || (d[2][2] > 0 ? (d[2][1] || 0) + d[2][2] * 60000 : 0),
            isPaused: d[1] === 2
          };
        })() : null
      })),
      expenses: (exps || []).map((e: any) => ({ id: e[0], category: e[1], description: e[2], amount: e[3], date: shiftDate, timestamp: e[4] })),
      logs: (logs || []).map((l: any) => ({
        id: l[0],
        deviceId: l[1],
        deviceName: l[2],
        deviceType: l[3],
        customerName: l[4],
        startTime: l[5],
        endTime: l[6],
        totalDurationMinutes: l[7],
        playCost: l[8],
        productsCost: l[9],
        grandTotal: l[10],
        isPlayPrepaid: l[11] === 1,
        isProductsPrepaid: l[12] === 1,
        products: (l[13] || []).map((p: any) => ({ productId: p[0], quantity: p[1], sellPrice: p[2], name: "", isPrepaid: false })),
        playersHistory: (l[14] || []).map((ph: any) => ({ playersCount: ph[0], minutes: ph[1], cost: ph[2] })),
        shiftDate: shiftDate
      }))
    };
  } catch (e: any) {
    console.error("Decompression failed", e);
    return null;
  }
}

/**
 * Live elapsed playtime of a session measured at this moment, on the session's own clock.
 * Used to compare sessions across devices fairly.
 */
function getLiveElapsedMs(session: any, localNow: number): number {
  const sessionNow = localNow - getDeviceClockOffsetMs();
  let total = 0;
  (session.segments || []).forEach((seg: any, idx: number) => {
    let ms = seg.accumulatedMs || 0;
    if (idx === session.segments.length - 1 && !session.isPaused) {
      const elapsed = sessionNow - (session.lastTickTimestamp || 0);
      if (elapsed > 0) ms += elapsed;
    }
    total += ms;
  });
  return total;
}

/**
 * Merges remote state into local state
 */
export function mergeAppState(local: AppState, remote: any): AppState {
  if (!remote) return local;

  const mergedDevices = local.devices.map(ld => {
    const rd = (remote.devices || []).find((d: any) => d.id === ld.id);
    if (!rd) return { ...ld, status: "available", activeSession: null };
    if (!rd.activeSession) return { ...ld, status: "available", activeSession: null };

    const decorateRemoteSession = (remoteSession: any) => ({
      ...remoteSession,
      addedProducts: (remoteSession.addedProducts || []).map((rp: any) => {
        const catalogItem = local.products.find(p => p.id === rp.productId);
        return {
          ...rp,
          name: catalogItem?.name || "منتج",
          sellPrice: catalogItem?.sellPrice || 0,
          buyPrice: catalogItem?.buyPrice || 0,
          addedTime: Date.now(),
          isPrepaid: remoteSession.isProductsPrepaid
        };
      })
    });

    // Local device is free → adopt the remote session as-is
    if (!ld.activeSession) {
      return { ...ld, status: rd.status, activeSession: decorateRemoteSession(rd.activeSession) };
    }

    // Both devices have a session for this device: never roll back the more advanced one,
    // otherwise a stale/frozen sync would make the receiving device's time jump backwards.
    const localStart = ld.activeSession.startTime || 0;
    const remoteStart = rd.activeSession.startTime || 0;
    const sameSession = Math.abs(remoteStart - localStart) < 5 * 60 * 1000;

    if (sameSession) {
      const localElapsed = getLiveElapsedMs(ld.activeSession, Date.now());
      const remoteElapsed = getLiveElapsedMs(rd.activeSession, Date.now());
      if (remoteElapsed > localElapsed) {
        return { ...ld, status: rd.status, activeSession: decorateRemoteSession(rd.activeSession) };
      }
      return ld;
    }

    // Different sessions for the same device → keep the one that started later
    if (remoteStart > localStart) {
      return { ...ld, status: rd.status, activeSession: decorateRemoteSession(rd.activeSession) };
    }
    return ld;
  });

  // Merge products: update stock for existing, add new products from remote
  const localProductIds = new Set(local.products.map(p => p.id));
  const mergedProducts = [
    // Update existing products' stock
    ...local.products.map(lp => {
      const rp = (remote.products || []).find((p: any) => p.id === lp.id);
      if (rp) return { ...lp, currentStock: rp.currentStock };
      return lp;
    }),
    // Add products from remote that don't exist locally
    ...(remote.products || []).filter((rp: any) => !localProductIds.has(rp.id)).map((rp: any) => ({
      id: rp.id,
      name: rp.name || "",
      category: rp.category || "",
      buyPrice: rp.buyPrice || 0,
      sellPrice: rp.sellPrice || 0,
      currentStock: rp.currentStock || 0,
      minStock: rp.minStock || 0,
      image: rp.image || ""
    }))
  ];

  const logIds = new Set(local.logs.map(l => l.id));
  const newLogs = (remote.logs || []).filter((rl: any) => !logIds.has(rl.id)).map((nl: any) => ({
    ...nl,
    products: (nl.products || []).map((p: any) => ({
      ...p,
      name: local.products.find(cp => cp.id === p.productId)?.name || "منتج"
    }))
  }));

  const expIds = new Set(local.expenses.map(e => e.id));
  const newExps = (remote.expenses || []).filter((re: any) => !expIds.has(re.id));

  return {
    ...local,
    devices: mergedDevices,
    products: mergedProducts,
    logs: [...newLogs, ...local.logs].sort((a, b) => (b.endTime || 0) - (a.endTime || 0)),
    expenses: [...newExps, ...local.expenses].sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)),
    shift: remote.shift || local.shift
  };
}
