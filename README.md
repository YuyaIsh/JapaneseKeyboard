# PR 29 emulator evidence

Source HEAD: 2c5266acd2767015514939a04c2211c6992f6825. Product code unchanged from b88827a8fdc53e67d2d7e5f62876ca4994feda6b; final commit fixes/extends device instrumentation only.

Windows DESKTOP-MAIN, Training152 AVD, emulator-5554. APKs installed with E:\Android\Sdk\platform-tools\adb.exe. Screenshots are unmodified captures from the running Android UI.

- Manual ADB tap at (331,1523): empty local practice field -> あ.
- Manual right flick from (331,1523) to (481,1523),120ms: あ -> あえ.
- Focus sensitivity, clear100, tap displayed local digit keys 1,5,0: sensitivity150, slider follows; あえ retained; practice keyboard remains visible.
- Effective threshold100:73.5px/28.0dp;150:81.4px/31.0dp. scaledTouchSlop stays21px/8.0dp. XML snapshots provide exact text.
- Corrected realKeyboardDraftSaveResetAndRecreationStayLocal device test: OK(1 test),7.676s. Covers real screen tap/flick, numeric keyboard entry, live threshold, invalid input, no external IME, draft/save/reset, clear and activity recreation.
- Original test failed because relative coordinates were passed as raw display coordinates. FlickKeyboardView resolves targets with MotionEvent.getRawX/getRawY. Corrected test injects via Instrumentation.sendPointerSync at actual display coordinates. Numeric key labels have multiple lines; key lookup now matches first line. Product event handling was not changed.
- Shake setting defaults OFF, threshold12 and local test dialog visually inspected.
- One bounded final sensor attempt: adb emu sensor set acceleration0:0:30 held1s, restored0:0:9.8. Commands returned OK. Detection was not confirmed; no detection-success claim.

Earlier combined sensor test missed its injection window while Sumire key lookup was waiting; it failed and is not counted as successful validation. Actual shake-to-hide on a running IME with another editor, folded/unfolded input and rotation are not device-verified by this evidence. The controller lifecycle and existing fold-preference JVM tests passed separately. No merge was performed.

## Targeted final sensor validation

After the failed constant-value trial, one user-requested targeted test waited for the local test-dialog screenshot file created after ShakeMonitor.start, and confirmed its active SensorService registration before injecting9.8→30→31→9.8 with150ms host delays. Commands returned OK; shakeSettingsAndLocalIndicator PASSED in6.641s. shake-test-detected.png visibly shows Shake detected. This is the real monitor callback and UI; no product code or detector threshold/filter was changed.

SensorService after-snapshot contains10 events at30.00 with timestamps834.280959000..834.460959000 and10 events at31.00 with timestamps834.480959000..834.660959000, at20ms intervals. ShakeMonitor registration uses20000us sampling and is active in both before/after dumps. These are system-stream event counts, not directly instrumented per-listener callback counts. The successful UI result demonstrates delivery through the production monitor.

The hypothesis that unchanged emulator values emit only one event is contradicted by these records. Readiness-synchronized injection succeeds, so the previous fixed5-second host delay is a likely startup race; the original injection timestamp was not recorded and that precise cause is not proven. Its failed result is retained in instrumentation-shake.txt; it is not silently replaced with a pass.

Actual IME requestHideSelf while editing another app and folded/unfolded input remain outside this local-dialog evidence. PR remains Draft for ChatGPT review, with no merge or release performed.
