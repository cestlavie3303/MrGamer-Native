import React, { useState, useEffect, useRef } from "react";
import { QRCodeSVG } from "qrcode.react";
import { Html5Qrcode, Html5QrcodeSupportedFormats } from "html5-qrcode";
import { Capacitor } from "@capacitor/core";
import { X, RefreshCw, CheckCircle, Camera, Clipboard, Bluetooth, ArrowLeftRight } from "lucide-react";
import { decompressSyncState } from "../utils/syncUtils";
import { startTimeBeacon, stopTimeBeacon, scanTimeBeacon } from "../utils/bleSync";
import { getDeviceClockOffsetMs } from "../utils/clockSync";

interface SyncModalProps {
  isOpen: boolean;
  onClose: () => void;
  syncDataString: string;
  onSyncReceived: (remoteData: any) => void;
  onBleCalibrated: (offsetMs: number) => void;
}

export default function SyncModal({ isOpen, onClose, syncDataString, onSyncReceived, onBleCalibrated }: SyncModalProps) {
  const [mode, setMode] = useState<"choice" | "bleChoice" | "bleSend" | "bleReceive">("choice");
  const [scanResult, setScanResult] = useState<"success" | "error" | null>(null);
  const [manualText, setManualText] = useState("");
  const [showPaste, setShowPaste] = useState(false);
  const [bleCalibrated, setBleCalibrated] = useState(false);
  const [bleBusy, setBleBusy] = useState(false);
  const [bleError, setBleError] = useState("");
  const [bleBeaconOn, setBleBeaconOn] = useState(false);
  const qrRef = useRef<Html5Qrcode | null>(null);

  useEffect(() => {
    if (!isOpen) {
      setMode("choice");
      setScanResult(null);
      setShowPaste(false);
      setManualText("");
      setBleCalibrated(false);
      setBleBusy(false);
      setBleError("");
      setBleBeaconOn(false);
      stopScanner();
      stopTimeBeacon();
    }
  }, [isOpen]);

  // الجهاز الرئيسي: تشغيل بث البلوتوث عند فتح شاشة المزامنة بدون شبكة
  useEffect(() => {
    if (mode === "bleSend") {
      setBleError("");
      setBleBeaconOn(false);
      let cancelled = false;
      startTimeBeacon(getDeviceClockOffsetMs())
        .then(() => { if (!cancelled) setBleBeaconOn(true); })
        .catch((err) => {
          console.error("BLE beacon start failed:", err);
          if (!cancelled) setBleError(err?.message || "تعذر بدء بث البلوتوث — تأكد من تفعيل البلوتوث");
        });
      return () => { cancelled = true; };
    } else {
      stopTimeBeacon().catch(() => {});
      setBleBeaconOn(false);
    }
  }, [mode]);

  const stopScanner = async () => {
    try {
      if (qrRef.current) {
        if (qrRef.current.isScanning) {
          await qrRef.current.stop();
        }
        qrRef.current = null;
      }
    } catch (err) {
      // Force cleanup even if stop() fails
      qrRef.current = null;
    }
  };

  const startScanner = async () => {
    try {
      // Small delay to let the DOM container render fully (prevents black screen on Android)
      await new Promise(r => setTimeout(r, 500));

      const html5QrCode = new Html5Qrcode("qr-reader", {
        formatsToSupport: [Html5QrcodeSupportedFormats.QR_CODE],
        verbose: false
      });
      qrRef.current = html5QrCode;

      const config = {
        fps: 10,
        qrbox: (w: number) => ({ width: Math.min(w * 0.85, 300), height: Math.min(w * 0.85, 300) }),
        aspectRatio: 1.0,
      };

      const onDecode = (decodedText: string) => handleDataReceived(decodedText);
      const onErr = () => {};

      // html5-qrcode start() accepts cameraIdOrConfig as first arg.
      // When it's an object, it must have EXACTLY 1 key: "facingMode" or "deviceId"
      // (NOT wrapped in { video: ... } — the library handles that internally).
      const attempts: Array<string | { facingMode?: string | { exact: string }; deviceId?: { exact: string } }> = [];

      // On native, try to enumerate cameras and use back camera by device ID (most reliable)
      if (Capacitor.isNativePlatform()) {
        try {
          const stream = await navigator.mediaDevices.getUserMedia({ video: true });
          stream.getTracks().forEach(t => t.stop());
          const devices = await navigator.mediaDevices.enumerateDevices();
          const videoDevices = devices.filter(d => d.kind === "videoinput");
          const backCamera = videoDevices.find(d => {
            const label = (d.label || "").toLowerCase();
            return label.includes("back") || label.includes("rear") ||
                   label.includes("جهاز") || label.includes("خلف") ||
                   label.includes("camera 0") || label.includes("camera2");
          });
          if (backCamera) {
            attempts.push({ deviceId: { exact: backCamera.deviceId } });
          }
        } catch (enumErr) {
          console.warn("Device enumeration failed:", enumErr);
        }
      }

      // Fallback: facingMode as top-level key (html5-qrcode format)
      attempts.push({ facingMode: { exact: "environment" } });
      attempts.push({ facingMode: "environment" });

      let started = false;
      for (const constraint of attempts) {
        try {
          await html5QrCode.start(constraint as any, config, onDecode, onErr);
          started = true;
          break;
        } catch (innerErr) {
          console.warn("Camera attempt failed, trying next:", innerErr);
          try { await html5QrCode.stop(); } catch (_) {}
        }
      }
      if (!started) {
        setScanResult("error");
      }
    } catch (err) {
      console.error("Camera failed", err);
      setScanResult("error");
    }
  };

  const handleDataReceived = (data: string) => {
    const remoteData = decompressSyncState(data);
    if (remoteData) {
      onSyncReceived(remoteData);
      setScanResult("success");
      stopScanner();
      setTimeout(onClose, 2000);
    } else {
      setScanResult("error");
    }
  };

  // الجهاز المستقبل: قياس فرق الساعة عن الجهاز الرئيسي عبر البلوتوث (بدون شبكة)
  const handleBleCalibrate = async () => {
    setBleBusy(true);
    setBleError("");
    try {
      const offsetMs = await scanTimeBeacon();
      onBleCalibrated(offsetMs);
      setBleCalibrated(true);
    } catch (err: any) {
      setBleError(err?.message || "تعذر قياس الوقت بالبلوتوث");
    } finally {
      setBleBusy(false);
    }
  };

  const handlePasteSubmit = () => {
    if (manualText) handleDataReceived(manualText);
  };

  useEffect(() => {
    if (mode === "bleReceive" && bleCalibrated && !showPaste) {
      const timer = setTimeout(startScanner, 500);
      return () => {
        clearTimeout(timer);
        stopScanner();
      };
    }
  }, [mode, showPaste, bleCalibrated]);

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-[999] flex items-center justify-center bg-black/90 p-4" dir="rtl">
      <div className="bg-white w-full max-w-md rounded-3xl overflow-hidden flex flex-col shadow-2xl animate-fadeIn">

        {/* Header */}
        <div className="bg-indigo-600 p-5 flex items-center justify-between text-white">
          <div className="flex items-center gap-2">
            <RefreshCw className="w-5 h-5" />
            <span className="font-bold">مزامنة الورديات</span>
          </div>
          <button onClick={onClose} className="bg-white/20 p-2 rounded-full"><X className="w-5 h-5" /></button>
        </div>

        <div className="flex-1 p-6 bg-white overflow-y-auto">
          {mode === "choice" && (
            <div className="space-y-4 py-6">
              <button onClick={() => setMode("bleChoice")} className="w-full border-2 border-sky-600 p-6 rounded-2xl flex items-center gap-4 active:bg-sky-50 transition">
                <div className="bg-sky-600 text-white p-3 rounded-xl"><Bluetooth /></div>
                <div className="text-right">
                  <p className="font-bold text-gray-900">مزامنة بدون شبكة (بلوتوث)</p>
                  <p className="text-xs text-gray-500 font-sans">بدون راوتر ولا إنترنت — ضبط الوقت عبر البلوتوث + نقل البيانات بالكود</p>
                </div>
              </button>
            </div>
          )}

          {mode === "bleChoice" && (
            <div className="space-y-4 py-6">
              <p className="text-xs font-bold text-gray-600 text-center leading-relaxed">
                بدون راوتر ولا إنترنت — الجهاز الرئيسي يبث إشارة البلوتوث
                <br/>والجهاز المستقبِل يقيس الوقت منها ثم يمسح الكود
              </p>
              <button onClick={() => setMode("bleSend")} className="w-full border-2 border-sky-600 p-6 rounded-2xl flex items-center gap-4 active:bg-sky-50 transition">
                <div className="bg-sky-600 text-white p-3 rounded-xl"><Bluetooth /></div>
                <div className="text-right">
                  <p className="font-bold text-gray-900">الجهاز الرئيسي</p>
                  <p className="text-xs text-gray-500 font-sans">بث الوقت + عرض الكود للمسح</p>
                </div>
              </button>
              <button onClick={() => setMode("bleReceive")} className="w-full bg-sky-600 p-6 rounded-2xl flex items-center gap-4 active:bg-sky-700 text-white transition shadow-lg">
                <div className="bg-white text-sky-600 p-3 rounded-xl"><ArrowLeftRight /></div>
                <div className="text-right">
                  <p className="font-bold">الجهاز المستقبِل</p>
                  <p className="text-xs opacity-80 font-sans">قياس الوقت بالبلوتوث ثم مسح الكود</p>
                </div>
              </button>
              <button onClick={() => setMode("choice")} className="text-gray-400 font-bold text-xs w-full">رجوع</button>
            </div>
          )}

          {mode === "bleSend" && (
            <div className="flex flex-col items-center space-y-6">
              {bleError && (
                <div className="py-10 text-center space-y-4">
                  <p className="text-sm font-bold text-red-600">{bleError}</p>
                  <button onClick={() => setMode("bleChoice")} className="w-full bg-gray-900 text-white p-4 rounded-xl font-bold text-sm">رجوع</button>
                </div>
              )}
              {!bleError && !bleBeaconOn && (
                <div className="py-16 text-center space-y-3">
                  <RefreshCw className="w-10 h-10 text-sky-600 animate-spin mx-auto" />
                  <p className="text-sm font-bold text-gray-700">جاري تشغيل بث البلوتوث...</p>
                </div>
              )}
              {!bleError && bleBeaconOn && (
                <>
                  <div className="flex items-center gap-2 bg-sky-50 border border-sky-200 rounded-full px-4 py-2">
                    <span className="w-3 h-3 rounded-full bg-green-500 animate-pulse"></span>
                    <p className="text-xs font-bold text-sky-700">بث الوقت مفعّل ✓</p>
                  </div>
                  <div className="bg-white p-4 rounded-2xl border-4 border-sky-100 shadow-inner">
                    {syncDataString && <QRCodeSVG value={syncDataString} size={320} level="L" includeMargin={true} />}
                  </div>
                  <div className="text-center space-y-1">
                    <p className="font-bold text-gray-900">الكود جاهز</p>
                    <p className="text-[10px] text-gray-400 mt-1">من الجهاز الآخر: اختر الجهاز المستقبِل ← اضغط ضبط الوقت بالبلوتوث ← ثم امسح هذا الكود</p>
                  </div>
                  <button onClick={() => setMode("choice")} className="text-gray-400 font-bold text-sm">رجوع</button>
                </>
              )}
            </div>
          )}

          {mode === "bleReceive" && (
            <div className="flex flex-col items-center space-y-6">
              {scanResult === "success" ? (
                <div className="py-20 text-center space-y-4">
                  <div className="w-20 h-20 bg-emerald-100 text-emerald-600 rounded-full flex items-center justify-center mx-auto"><CheckCircle className="w-12 h-12" /></div>
                  <p className="text-lg font-bold text-gray-900">تم الاستلام بنجاح</p>
                  <p className="text-xs text-gray-500">الوقت مضبوط والبيانات محدثة</p>
                </div>
              ) : !bleCalibrated ? (
                <div className="py-8 text-center space-y-5 w-full">
                  <div className="bg-sky-100 text-sky-600 p-4 rounded-2xl inline-block mx-auto"><Bluetooth className="w-12 h-12" /></div>
                  <p className="text-sm font-bold text-gray-800 leading-relaxed">
                    اضغط الزر لقياس فرق الوقت عن الجهاز الرئيسي
                    <br/>عبر البلوتوث (بدون شبكة)
                  </p>
                  {bleError && <p className="text-xs font-bold text-red-600">{bleError}</p>}
                  <button
                    onClick={handleBleCalibrate}
                    disabled={bleBusy}
                    className="w-full bg-sky-600 text-white p-4 rounded-xl font-bold text-sm flex items-center justify-center gap-2 disabled:opacity-60"
                  >
                    {bleBusy ? (
                      <><RefreshCw className="w-4 h-4 animate-spin" /> جاري قياس الوقت...</>
                    ) : (
                      <><Bluetooth className="w-4 h-4" /> ضبط الوقت بالبلوتوث</>
                    )}
                  </button>
                  <button onClick={() => setMode("bleChoice")} className="text-gray-400 font-bold text-xs">رجوع</button>
                </div>
              ) : (
                <>
                  <div className="flex items-center gap-2 bg-emerald-50 border border-emerald-200 rounded-full px-4 py-2">
                    <CheckCircle className="w-4 h-4 text-green-600" />
                    <p className="text-xs font-bold text-emerald-700">تم ضبط الوقت — الآن امسح كود الجهاز الرئيسي</p>
                  </div>
                  {!showPaste ? (
                    <div className="w-full bg-black rounded-3xl overflow-hidden relative border-4 border-sky-600 shadow-2xl">
                      <div id="qr-reader" style={{ width: "100%", minHeight: 300 }}></div>
                    </div>
                  ) : (
                    <div className="w-full space-y-4">
                      <p className="text-xs font-bold text-gray-600">ألصق الكود المنسوخ هنا:</p>
                      <textarea
                        value={manualText}
                        onChange={(e) => setManualText(e.target.value)}
                        className="w-full h-40 p-4 border-2 border-sky-200 rounded-2xl text-xs font-mono break-all focus:border-sky-600 outline-none"
                        placeholder="لصق النص هنا..."
                      />
                      <button onClick={handlePasteSubmit} className="w-full bg-sky-600 text-white p-4 rounded-xl font-bold transition">تأكيد المزامنة</button>
                    </div>
                  )}

                  <div className="flex gap-2 w-full">
                    <button onClick={() => setShowPaste(!showPaste)} className="flex-1 bg-gray-100 text-gray-700 p-3 rounded-xl flex items-center justify-center gap-2 text-xs font-bold">
                      {showPaste ? <Camera className="w-4 h-4" /> : <Clipboard className="w-4 h-4" />}
                      {showPaste ? "فتح الكاميرا" : "لصق نص المزامنة"}
                    </button>
                  </div>

                  <button onClick={() => setMode("bleChoice")} className="text-gray-400 font-bold text-xs">إلغاء والرجوع</button>
                </>
              )}
            </div>
          )}
        </div>

        <div className="p-3 bg-gray-50 text-[9px] text-gray-400 text-center border-t font-sans">
          Ultra-Density Sync V3.0 - Professional Handover
        </div>
      </div>
    </div>
  );
}
