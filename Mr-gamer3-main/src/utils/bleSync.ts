import { Capacitor, registerPlugin } from "@capacitor/core";

interface BleSyncPluginApi {
  startTimeBeacon(options: { sessionOffsetMs: number }): Promise<{ success: boolean; error?: string }>;
  stopTimeBeacon(): Promise<{ success: boolean }>;
  scanTimeBeacon(options?: { durationMs?: number }): Promise<{
    success: boolean;
    offsetMs?: number;
    samples?: number;
    error?: string;
  }>;
  checkBlePermission(): Promise<{ granted: boolean }>;
  requestBlePermission(): Promise<{ granted: boolean }>;
}

const ActiveDevices = registerPlugin<BleSyncPluginApi>("ActiveDevices");

export const BLE_SCAN_DURATION_MS = 4500;

/**
 * الجهاز الرئيسي: يبدأ بث إشارة البلوتوث التي تحمل وقت جلساته (ساعة الجلسة).
 * sessionOffsetMs هو فرق ساعة هذا الجهاز عن ساعة الجلسة (من clockSync) حتى
 * تكون الإشارة دائماً على ساعة الجلسة نفسها مهما كان فرق ساعة الجهاز.
 */
export async function startTimeBeacon(sessionOffsetMs: number): Promise<void> {
  if (!Capacitor.isNativePlatform()) {
    throw new Error("المزامنة بدون شبكة تعمل فقط على أجهزة الأندرويد");
  }
  await ensureBlePermission();
  const result = await ActiveDevices.startTimeBeacon({ sessionOffsetMs });
  if (!result?.success) {
    throw new Error(result?.error || "تعذر بدء بث البلوتوث");
  }
}

export async function stopTimeBeacon(): Promise<void> {
  if (!Capacitor.isNativePlatform()) return;
  try {
    await ActiveDevices.stopTimeBeacon();
  } catch (e) {
    console.error("Failed to stop BLE beacon:", e);
  }
}

/**
 * الجهاز المستقبل: يمسح إشارة البلوتوث من الجهاز الرئيسي ويرجع فرق الساعة
 * (localNow − masterSessionClock) بدقة ميلي ثانية.
 */
export async function scanTimeBeacon(durationMs?: number): Promise<number> {
  if (!Capacitor.isNativePlatform()) {
    throw new Error("المزامنة بدون شبكة تعمل فقط على أجهزة الأندرويد");
  }
  await ensureBlePermission();
  const result = await ActiveDevices.scanTimeBeacon({ durationMs });
  if (!result?.success) {
    throw new Error(result?.error || "تعذر قياس الوقت بالبلوتوث");
  }
  return Number(result.offsetMs) || 0;
}

export async function ensureBlePermission(): Promise<void> {
  if (!Capacitor.isNativePlatform()) return;
  const state = await ActiveDevices.checkBlePermission();
  if (state?.granted) return;
  const result = await ActiveDevices.requestBlePermission();
  if (!result?.granted) {
    throw new Error("يجب قبول صلاحية البلوتوث حتى تعمل المزامنة بدون شبكة");
  }
}
