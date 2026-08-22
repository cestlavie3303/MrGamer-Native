/**
 * Device-level clock offset.
 *
 * Both devices must display the exact same elapsed/remaining time for every session.
 * The only way to achieve that is to measure and compensate the clock difference
 * between the two devices. The "master" device (the one running the LAN time server)
 * keeps offset 0; the other device stores (its local clock − master clock) and applies
 * it to every session time computation via getSessionNow().
 *
 * All session times (startTime / lastTickTimestamp) are stored on the master clock,
 * so this offset is the single conversion used everywhere.
 */

const STORAGE_KEY = "cyber_clock_offset";

let deviceClockOffsetMs = 0;

export function getDeviceClockOffsetMs(): number {
  return deviceClockOffsetMs;
}

export function setDeviceClockOffsetMs(offsetMs: number): void {
  deviceClockOffsetMs = offsetMs;
  try {
    localStorage.setItem(STORAGE_KEY, String(offsetMs));
  } catch (e) {
    console.error("Failed to persist clock offset:", e);
  }
}

/** Loads the persisted offset at app startup (no-op in non-browser environments). */
export function loadDeviceClockOffset(): void {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    const parsed = raw ? Number(raw) : 0;
    if (Number.isFinite(parsed)) {
      deviceClockOffsetMs = parsed;
    }
  } catch (e) {
    deviceClockOffsetMs = 0;
  }
}

/** Converts a local clock reading to the session (master) clock. */
export function toSessionNow(localNow: number = Date.now()): number {
  return localNow - deviceClockOffsetMs;
}
