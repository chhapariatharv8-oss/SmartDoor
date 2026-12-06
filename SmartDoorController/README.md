# SMART HOME – Smart Door Controller

Android app (Kotlin + Jetpack Compose) that locks and unlocks a model door over Bluetooth Classic (SPP) through an **HC-05** module and an **Arduino Uno**.

```
SmartDoorController/
├── app/                      Android Studio module (the app)
├── arduino/SmartDoorLock/    Arduino sketch (upload this to the Uno)
├── gradlew, gradlew.bat      Gradle wrapper (command-line builds)
└── README.md                 this file
```

---

## 1. Arduino side

### Wiring

| Part | Connects to |
|---|---|
| HC-05 VCC / GND | Arduino 5V / GND |
| HC-05 TXD | Arduino **D2** |
| HC-05 RXD | Arduino **D3** through a voltage divider (**1 kΩ** from D3 to RXD, **2 kΩ** from RXD to GND). The HC-05 data pins are 3.3 V. |
| Servo signal | D10 (power from 5 V; use a separate 5 V supply if it twitches; share GND) |
| 4×4 keypad rows | D4, D5, D6, D7 |
| 4×4 keypad columns | D8, D9, D11, D12 |

If your lock is a relay or solenoid instead of a servo, change `moveServo()` in the sketch.

### Upload

1. Arduino IDE → **Tools → Manage Libraries** → install **Keypad** (Mark Stanley, Alexander Brevig).
2. Open `arduino/SmartDoorLock/SmartDoorLock.ino`.
3. Select **Arduino Uno** and the right port → **Upload**. (The HC-05 uses D2/D3, not D0/D1, so it doesn't interfere with uploading.)
4. Adjust `LOCKED_ANGLE` / `UNLOCKED_ANGLE` at the top so the servo matches your model.

The HC-05 must be in normal data mode at **9600 baud** (the factory default). Its LED blinks quickly when waiting for a connection.

---

## 2. Build the APK

### Option A – Android Studio (easiest)

1. Install **Android Studio** (latest stable) from developer.android.com/studio.
2. **File → Open** → choose the `SmartDoorController` folder.
3. Wait for **Gradle sync** to finish (needs internet the first time; Studio will offer to install any missing SDK parts. Accept).
4. **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Click **locate** in the popup. The file is:
   `app/build/outputs/apk/debug/app-debug.apk`

### Option B – command line

You need JDK 17 and the Android SDK (`ANDROID_HOME` set).

```bash
cd SmartDoorController
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

---

## 3. Install on your phone

**Straight from Android Studio:** enable *Developer options → USB debugging* on the phone, plug it in, press ▶ Run.

**By copying the APK:**
1. Copy `app-debug.apk` to the phone (USB cable, Drive, WhatsApp-to-self, etc.).
2. Open it from the Files app. If asked, allow **Install unknown apps** for that app.
3. Tap **Install**.

Requires Android 8.0 (API 26) or newer.

---

## 4. First use

1. Power the Arduino. The door moves to the locked position and the Arduino sends `SMART DOOR READY`.
2. In your phone's **Settings → Bluetooth**, pair with **HC-05** (pairing code **1234** or **0000**). You can also do this inside the app's Bluetooth tab with **SCAN**.
3. Open the app and allow the **Nearby devices** permission.
4. **Bluetooth** tab → select **HC-05** → **CONNECT**.
5. **Dashboard** → enter PIN **2580** → **UNLOCK DOOR**. The ring counts down from 30 s and the Arduino locks the door by itself.

Keypad on the model: type the PIN and press `#` (lock/unlock), `*` clears.

---

## 5. Protocol (9600 baud, every line ends with `\n`)

| App sends | Meaning |
|---|---|
| `U2580` | Unlock |
| `L2580` | Lock |
| `C2580,7391` | Change PIN (old,new) |

| Arduino replies | App does |
|---|---|
| `DOOR UNLOCKED` | Shows UNLOCKED, starts the 30 s countdown |
| `DOOR LOCKED` | Shows LOCKED (or **AUTOMATICALLY LOCKED** if the app didn't ask for it) |
| `WRONG PIN` | Shows an error; door state unchanged |
| `WRONG OLD PIN` | Shows an error on the Change Password screen |
| `PIN CHANGED SUCCESSFULLY` | Shows success |
| `SMART DOOR READY` | Arduino just started; shows LOCKED |

## 6. How the security rules are handled

- **The real PIN lives only in the Arduino's EEPROM.** The app never stores any PIN, anywhere (not on disk, not in cloud backup: `allowBackup` is off). PIN boxes are wiped after every send and on disconnect.
- **The app never sends a malformed command.** A command is built only from a connected link and exactly 4 digits. A *wrong but well-formed* PIN is sent to the Arduino, which is the only one that knows the PIN, and it answers `WRONG PIN`.
- **No false success.** After sending, the app shows "Waiting for the door controller…" and reports success only when the Arduino's reply arrives. No reply in 6 s → clear error.
- **The 30 s lock is the Arduino's.** The phone countdown is just a display; at 0 the app keeps showing UNLOCKED until the Arduino reports `DOOR LOCKED`.
- **Changing the PIN requires the old PIN.** The Arduino checks it; the app also checks formatting, that the confirmation matches, and that the new PIN differs.
- **Disconnections** are detected, the door state goes to UNKNOWN, and a pending PIN change is flagged as unconfirmed.

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| "Could not connect" | HC-05 powered? Paired with this phone? Not connected to another phone? Wait for the LED to blink fast and retry. |
| HC-05 not in the list | Pair it first in system Bluetooth settings, then reopen the Bluetooth tab. Android 11 or older also needs **Location** switched on to scan. |
| Connected but no reply | Check D2/D3 wiring (TXD→D2, RXD←D3) and that the HC-05 is at 9600 baud. |
| Garbled replies | Baud mismatch. Set the HC-05 to 9600 (AT mode: `AT+UART=9600,0,0`). |
| Servo twitches or Arduino resets | Give the servo its own 5 V supply, with common GND. |
| Door moves the wrong way | Swap `LOCKED_ANGLE` and `UNLOCKED_ANGLE`. |
