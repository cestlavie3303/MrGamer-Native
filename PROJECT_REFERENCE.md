# Mr.Gamer - Gaming Lounge Management App - Complete Reference

## Project Overview
A native Android gaming lounge management app that manages PlayStation/PC gaming sessions, tracks time, calculates costs, manages inventory/products, handles expenses, and generates financial reports. Originally built as a React+Capacitor web app, being rebuilt as a pure native Android app.

## Package: `com.mrgamer.app`
## App Name: `Mr.Gamer`

---

## 1. DATA MODELS

### DeviceType Enum
- `PLAYSTATION` ("PS4")
- `PC` ("PC")

### SessionType Enum
- `HALF_HOUR` (30 min)
- `ONE_HOUR` (60 min)
- `TWO_HOURS` (120 min)
- `OPEN` (unlimited time)
- `CUSTOM` (user-defined minutes)
- `BY_AMOUNT` (paid amount → calculates time)

### PlaySegment
- `playersCount: Int` (1-4)
- `ratePerHour: Double` (rate for this period)
- `accumulatedMs: Long` (actual playtime accumulated)

### ActiveSession
- `deviceId: String`
- `customerName: String`
- `sessionType: SessionType`
- `selectedDurationMinutes: Int` (30, 60, 120, -1 for open, custom)
- `targetAmount: Double` (for BY_AMOUNT type)
- `isPlayPrepaid: Boolean`
- `isProductsPrepaid: Boolean`
- `segments: List<PlaySegment>` (multiple segments for player count changes)
- `addedProducts: List<SessionProduct>` (products added to session)
- `startTime: Long` (timestamp)
- `endTime: Long?` (absolute end time for timed sessions)
- `isPaused: Boolean`
- `lastTickTimestamp: Long` (timestamp of last update)

### SessionProduct
- `productId: String`
- `name: String`
- `quantity: Int`
- `sellPrice: Double`
- `buyPrice: Double`
- `addedTime: Long`
- `isPrepaid: Boolean`

### Device
- `id: String` (e.g., "PS4-1", "PC-2")
- `name: String` (e.g., "بلايستيشن 1")
- `type: DeviceType`
- `status: "available" | "active" | "paused"`
- `activeSession: ActiveSession?`

### Product
- `id: String`
- `name: String`
- `buyPrice: Double`
- `sellPrice: Double`
- `currentStock: Int`
- `minStockThreshold: Int`

### Expense
- `id: String`
- `category: "fawateer" | "purchases" | "rent" | "maintenance" | "other"`
- `description: String`
- `amount: Double`
- `date: String` (YYYY-MM-DD)
- `timestamp: Long`

### LoggedSession
- `id: String`
- `deviceId: String`
- `deviceName: String`
- `deviceType: DeviceType`
- `customerName: String`
- `startTime: Long`
- `endTime: Long`
- `totalDurationMinutes: Double`
- `playCost: Double`
- `isPlayPrepaid: Boolean`
- `isProductsPrepaid: Boolean`
- `productsCost: Double`
- `grandTotal: Double`
- `playersHistory: List<PlayerSegmentSummary>`
- `products: List<LogProduct>`
- `shiftDate: String`

### PlayerSegmentSummary
- `playersCount: Int`
- `minutes: Double`
- `cost: Double`

### LogProduct
- `productId: String`
- `name: String`
- `quantity: Int`
- `sellPrice: Double`
- `isPrepaid: Boolean`

### Settings
- PS4 rates: `ps4Rate1_2`, `ps4Rate3`, `ps4Rate4`
- PC rates: `pcRate1`, `pcRate2`, `pcRate3_4`
- Sound: `soundAlertName`, `soundEnabled`, `soundVolume`
- PS4 offers: `ps4OffersEnabled`, `ps4OffersStart`, `ps4OffersEnd`, `ps4OffersRate1_2`, `ps4OffersRate3`, `ps4OffersRate4`
- PC offers: `pcOffersEnabled`, `pcOffersStart`, `pcOffersEnd`, `pcOffersRate1`, `pcOffersRate2`, `pcOffersRate3_4`
- `darkMode: Boolean`

### ShiftState
- `currentDate: String` (YYYY-MM-DD business day)
- `isOpen: Boolean`

---

## 2. DEFAULT DEVICES
```
PS4-1: بلايستيشن 1
PS4-2: بلايستيشن 2
PS4-3: بلايستيشن 3
PS4-4: بلايستيشن 4
PC-1: كومبيوتر 1
PC-2: كومبيوتر 2
PC-3: كومبيوتر 3
PC-4: كومبيوتر 4
```

## 3. DEFAULT SETTINGS
```
ps4Rate1_2: 2.0 JD/hr
ps4Rate3: 3.0 JD/hr
ps4Rate4: 4.0 JD/hr
pcRate1: 1.5 JD/hr
pcRate2: 2.0 JD/hr
pcRate3_4: 3.0 JD/hr
soundAlertName: "retro_arcade"
soundEnabled: true
soundVolume: 0.8
All offers disabled by default
darkMode: false
```

---

## 4. CORE BUSINESS LOGIC

### Session Start
1. Create ActiveSession with initial PlaySegment (1 player, rate from settings)
2. Set start time to current time
3. Set end time if duration specified: `startTime + durationMinutes * 60000`
4. Schedule alarm for timed sessions

### Game Loop (every 1 second)
1. For each active device:
   - Calculate elapsed since last tick
   - Add to last segment's accumulatedMs
   - If session has time limit and time is up: play alert every 12 seconds
2. Live update UI cost and elapsed time

### Play Cost Calculation
- Sum across all segments: `(accumulatedMs / 3600000) * ratePerHour`
- Last segment includes live elapsed time if not paused

### Rate Determination
- Check if offer/happy hour is active for device type
- Return rate based on player count:
  - PS4: 1-2 players → ps4Rate1_2, 3 players → ps4Rate3, 4 players → ps4Rate4
  - PC: 1 player → pcRate1, 2 players → pcRate2, 3-4 players → pcRate3_4

### Player Count Change
1. **Without retroactivity**: Save current segment, create new segment with new rate
2. **Reduce time**: Keep same total cost by shortening remaining time at higher rate

### Session End
1. Finalize last segment's accumulatedMs
2. Calculate final play cost from all segments
3. Calculate products cost from added products
4. Create LoggedSession record
5. Free device (status → available, activeSession → null)
6. Cancel alarm

### Cancel Session
1. Restore all product stock
2. Free device
3. Cancel alarm

### End Day (Password: "0000")
1. Verify all devices are available
2. Increment shift date by 1 day

### Direct Sale
1. Decrement stock
2. Log as DirectSale LoggedSession

### Restock Product
1. Increase stock
2. Update buyPrice if provided
3. Register expense record

---

## 5. PRICING & OFFERS LOGIC

### Offer/Happy Hour Check
- Check current time (HH:MM) against offer start/end
- Support over-midnight ranges (e.g., 22:00 to 02:00)
- If active, use offer rates instead of regular rates

---

## 6. NOTIFICATION SYSTEM (Android Native)

### Foreground Service
- Shows persistent notification with active device timers
- Updates every 1 second
- Groups devices by type (PS4 first, then PC)
- Shows remaining time, elapsed time, or "time up" status
- Urgency color: red if < 5 minutes remaining

### Session End Alarm (AlarmManager)
- Uses `setAlarmClock` (highest priority, exempt from Doze)
- Falls back to `setExactAndAllowWhileIdle`
- Repeats every 12 seconds (up to 25 times)
- Plays WAV file from res/raw via MediaPlayer on STREAM_ALARM
- Uses WakeLock + goAsync() in BroadcastReceiver

### Notification Channels
- `session_end_retro_arcade` → retro_arcade.wav
- `session_end_high_pitch` → high_pitch.wav
- `session_end_soft_chime` → soft_chime.wav
- `session_end_double_beep` → double_beep.wav
- `session_end_custom` → custom uploaded sound

### ToneCoordinator
- Prevents double sound from background service and alarm receiver
- 11-second minimum gap between beeps

### TonePlayer
- Plays WAV files from res/raw via MediaPlayer on STREAM_ALARM
- Volume: 0.65 max with fade-in
- Fallback: Programmatic sine wave tones

### Required Permissions
- POST_NOTIFICATIONS
- FOREGROUND_SERVICE + FOREGROUND_SERVICE_SPECIAL_USE
- SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM
- REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
- WAKE_LOCK

---

## 7. BLE TIME SYNC (No Network)

### Master Device
- Broadcasts BLE advertising with ManufacturerData 0xFFFF
- Payload: [M, G, version=1, sessionClockMs(8 bytes BE)]
- sessionClockMs = System.currentTimeMillis() - clockOffsetMs

### Receiver Device
- Scans BLE advertisements with filter for 0xFFFF
- Calculates offset: localWallMs - masterSessionClockMs
- Takes best (lowest delay) sample
- Duration: 4500ms scan

### Required Permissions
- Android 12+: BLUETOOTH_SCAN, BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT
- Android 11-: ACCESS_FINE_LOCATION

---

## 8. QR CODE SYNC

### Compression (V5)
- Ultra-safe high-density compression
- Array format: [shiftDate, shiftOpen, products, devices, expenses, logs, deviceTime]
- Products: [id, name, category, buyPrice, sellPrice, currentStock, minStock]
- Active sessions include: customerName, startTime, duration, targetAmount, products, segments, prepaid flags, lastTickTimestamp, endTime

### Encoding
- UTF-8 → URI-safe Base64 (+ → -, / → $, strip =)

### Merge Logic
- Devices: keep most advanced session (never roll back)
- Products: update stock for existing, add new ones
- Logs: add new (deduplicate by id), sort by endTime descending
- Expenses: add new (deduplicate by id), sort by timestamp descending

---

## 9. UI STRUCTURE

### Navigation (Bottom Tab Bar)
1. **Dashboard (الأجهزة)** - Device grid with session management
2. **Logs (السجلات)** - Completed session history
3. **Expenses (المخزن والمصروفات)** - Inventory + expenses
4. **Reports (التقارير المالية)** - Financial reports
5. **Settings (الإعدادات)** - Configuration

### Dashboard View
- Device cards in responsive grid (2-10 columns)
- Card states: available (green), active (indigo), paused (amber), time up (red)
- Available: shows "Start Session" button
- Active: shows customer name, players count, timer, cost, progress bar, pause/resume
- Start Session Modal: customer name, player count, session type, duration, prepaid toggle
- Details Modal: session info, add products, change players, extend session, end/cancel

### Logs View
- Filter: today/week/month/custom date
- Search by device name or customer name
- KPI cards: play earnings, product earnings, expenses, net income
- Session table with pagination (10 per page)
- Expense list with pagination
- Session detail modal: times, duration, players, segments, products, financial summary

### Expenses View
- Two tabs: Inventory & Sales | Expenses & Bills
- Product cards with stock indicator, buy/sell prices
- Actions: Add product, Edit, Delete, Restock, Direct Sale
- Expense list with category badges
- Add expense modal: description, amount, category

### Reports View
- Period: today/month/year/custom
- KPI cards with sparklines: gross revenue, expenses, net profit, margin
- Device performance bars
- Donut charts: revenue by type, expenses by category
- Daily trend line chart (SVG)
- Export to Excel and PDF
- Device detail modal: hourly heatmap, daily trend, day-of-week breakdown

### Settings View
- PS4 pricing (3 tiers)
- PC pricing (3 tiers)
- Offers/happy hour (PS4 + PC, enable/disable, time range, offer rates)
- Sound settings: preset tones, custom sound upload, volume slider, test button
- Dark mode toggle
- Save button

### Sync Modal
- Choice: BLE sync (no network)
- BLE Send (master): start beacon + show QR code
- BLE Receive (receiver): calibrate time via BLE + scan QR code
- Success confirmation

---

## 10. DARK MODE
- Follows system theme by default
- Manual override persists
- Adds/removes "dark" class on HTML root
- Listens for system theme changes

---

## 11. CURRENCY
- Syrian Pounds (ل.س / L.S.)
- Rounded to nearest integer
- Formatted with thousands separators

---

## 12. ANDROID SPECIFIC (for native rebuild)

### Notifications
- Use AlarmManager with setAlarmClock for session end (highest priority)
- Foreground service for persistent device status notification
- Notification channels per sound type
- WAKE_LOCK for background alarm execution
- REQUEST_IGNORE_BATTERY_OPTIMIZATIONS for reliable background operation

### Data Persistence
- Room Database (replaces localStorage)
- SharedPreferences for settings and clock offset

### UI Framework
- Jetpack Compose (modern Android UI)
- Material 3 design
- RTL support (Arabic)
- Bottom navigation with 5 tabs

### File Export
- Excel export using Apache POI (replaces xlsx.js)
- PDF export using Android native PDF generation
- Share via Intent

### BLE
- Android BLE API for time synchronization
- BLE advertising and scanning

### Sound
- MediaPlayer for WAV playback on STREAM_ALARM
- AudioTrack as fallback for sine wave generation
- Custom sound file storage in app's internal storage
