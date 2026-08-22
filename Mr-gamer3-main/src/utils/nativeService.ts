import { registerPlugin, Capacitor } from "@capacitor/core";
import { Device, Settings } from "../types";
import { getDeviceClockOffsetMs } from "./clockSync";

export interface ActiveDevicesPluginInterface {
  updateActiveDevices(options: { devices: string }): Promise<void>;
  stopService(): Promise<void>;
}

const ActiveDevices = registerPlugin<ActiveDevicesPluginInterface>("ActiveDevices");

let lastSyncedJson = "";

/**
 * إرسال بيانات الأجهزة النشطة وإعدادات التنبيه الصوتي الناتيف
 * إلى خدمة الأندرويد الناتيف (Native Foreground Service)
 */
export async function syncActiveDevicesToNative(devices: Device[], settings?: Settings) {
  if (!Capacitor.isNativePlatform()) return;

  try {
    const soundAlertName = settings?.soundAlertName || "double_beep";
    const soundEnabled = settings?.soundEnabled !== false;

    const activeList = devices
      .filter((d) => (d.status === "active" || d.status === "paused") && d.activeSession)
      .map((d) => {
        const s = d.activeSession!;
        const totalAccumulatedMs = (s.segments || []).reduce(
          (acc, seg) => acc + (seg.accumulatedMs || 0),
          0
        );

        const localOffset = getDeviceClockOffsetMs();
        const endTimeLocal = s.endTime
          ? s.endTime + localOffset  // convert master-clock end time to this device's local clock
          : s.selectedDurationMinutes && s.selectedDurationMinutes > 0
            ? (s.startTime || Date.now()) + localOffset + s.selectedDurationMinutes * 60000
            : 0;

        return {
          id: d.id,
          name: d.name,
          sessionType: s.sessionType,
          selectedDurationMinutes: s.selectedDurationMinutes || 0,
          accumulatedMs: totalAccumulatedMs,
          // The native service measures elapsed with this device's own clock, so convert the
          // session's last tick from the master clock back to this device's local clock.
          lastTickTimestamp: (s.lastTickTimestamp || Date.now()) + localOffset,
          // Absolute session end time on this device's local clock — lets the native service
          // detect time-up EXACTLY when it happens, even if the WebView is dead and
          // lastTickTimestamp is stale (previously caused a ~20s late beep).
          endTimeMs: endTimeLocal,
          isPaused: s.isPaused || d.status === "paused",
          soundAlertName,
          soundEnabled
        };
      });

    const payload = JSON.stringify(activeList);
    
    if (payload === lastSyncedJson) return;
    lastSyncedJson = payload;

    if (activeList.length === 0) {
      await ActiveDevices.stopService();
    } else {
      await ActiveDevices.updateActiveDevices({
        devices: payload
      });
    }
  } catch (error) {
    console.error("Failed to sync active devices with native Android service:", error);
  }
}
