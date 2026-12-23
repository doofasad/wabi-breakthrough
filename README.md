# Breakthrough

Breakthrough Android app — smart silent mode that lets VIP and repeat callers ring through.

> **Spike status:** this is the Phase 1 spike build, not the final app. Its only job is
> to prove three behaviours on a real phone before any larger build is committed to:
>
> - [ ] An unknown caller is silenced while focus is on.
> - [ ] A VIP caller rings through while focus is on.
> - [ ] The same non-VIP number calling again within 3 minutes rings through on the second call.
>
> None of these is claimed done until tested on the phone and checked in the in-app decision log.

## How the spike works

- **Decision rule (pure Kotlin, unit tested):** focus off = ring normally. Focus on =
  VIP rings, a repeat call from the same number within 3 minutes rings, everything else
  (including withheld numbers) is silenced.
- **Call screening service:** Android's `CallScreeningService` runs before the phone rings.
  It applies the decision: allowed calls ring normally; silenced calls are not allowed to
  ring, are not rejected outright (the caller can reach voicemail), and still appear in the
  call log and missed-call notification.
- **Watchdog service (diagnostic):** while focus is on, a small foreground service logs
  incoming-call sightings from telephony. It never changes a call. Its log entries tell a
  missing screening role apart from a killed background app:
  - log entry from *call screening* = the screening service ran;
  - log entry from *telephony observer* only = the call was seen, but screening is not active;
  - no entry at all = the app process was killed (check battery settings).
- **On-device only:** VIP numbers, last-call times, and the decision log live in the app's
  private storage on the phone. No account, no server, no analytics, no contacts access
  in the spike (VIP numbers are typed in manually).

## Permissions the spike asks for

| Permission / role | Why |
|---|---|
| Call screening role (Android 10+) | Required before Android lets any app screen a call before it rings. Requested from the in-app setup checklist. |
| Do Not Disturb access | Checked in setup; later builds use it for focus/DND control. The spike's silencing comes from call screening. |
| Phone state (`READ_PHONE_STATE`) | Lets the watchdog log incoming numbers so test results are visible in the decision log. |
| Notifications (Android 13+) | Shows the focus watchdog notification while focus is on. |
| Battery settings (Nothing OS) | OEM battery savers can kill background components; the setup checklist links to the system battery screen. |

## Test it on the phone

1. Install the debug APK (`app-debug.apk` from the spike build).
2. Open Breakthrough and complete the setup checklist:
   - set Breakthrough as the **call screening** app,
   - allow Do Not Disturb access,
   - grant the phone-state and notification permissions,
   - set battery to **unrestricted** for Breakthrough if Nothing OS offers it.
3. Add the test phone's number (the second phone you will call from) as a **VIP**.
4. Turn **focus on** in the app. A small "Breakthrough focus is on" notification appears.
5. From the second phone, run the three tests and check the **decision log** after each:
   - call from a number that is **not** a VIP and has not called recently — expect **SILENCE / unknown** and no ring;
   - call from the **VIP** number — expect **RING / vip**;
   - call **twice within 3 minutes** from a non-VIP number — first **SILENCE / unknown**, second **RING / repeat**.
6. Turn focus off when done. The watchdog notification stops.

The app also has **simulation buttons** (unknown / VIP / repeat). Simulations run the same
decision rule and write to the same log, but they do not place a real call and prove nothing
about Android call screening. They only check the rule logic.

## Build

Requirements: JDK 17 and the Android SDK (API 35). This repo was built with
Gradle 8.7, Android Gradle Plugin 8.6.1, Kotlin 2.0.21, and Jetpack Compose
(Material 3) on compile SDK 35 / min SDK 26.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
`local.properties` (SDK path) is git-ignored and must be created locally or by Android Studio.

## Layout

- `app/src/main/java/com/wabi/breakthrough/BreakthroughDecider.kt` — pure decision rules + number matching.
- `.../BreakthroughCallScreeningService.kt` — applies decisions to real calls.
- `.../WatchdogService.kt` — foreground observer used for spike diagnostics.
- `.../BreakthroughStore.kt` — VIPs, focus flag, last-call times, decision log (on-device).
- `.../MainActivity.kt` — setup checklist, focus toggle, VIP list, simulations, decision log.
- `app/src/test/.../BreakthroughDeciderTest.kt` — JVM unit tests for the decision rules.

## Known limitations of the spike

- Call screening needs the user-granted screening role; if the phone does not offer it to a
  sideloaded debug build, the three test behaviours cannot pass yet and the log will show why.
- Silencing here means "not allowed to ring, not rejected" via call screening. If a phone
  still shows a silent incoming-call screen, the next build should switch that branch to
  `setSilenceCall(true)` or to disallow/reject and re-test. The verdict comes from the phone.
- Do Not Disturb itself is not driven by the spike. If system DND is set to block everyone,
  it can also silence VIP rings; during tests, leave system DND off and use Breakthrough focus.
- No calendar modes, app rules, contacts picker, quick-settings tile, reboot restore, or
  billing yet. Those belong to the MVP only if the spike passes on the phone.
- Debug builds are unsigned for release purposes and are for sideload testing only, not Play Store release.
