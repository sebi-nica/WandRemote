# WandRemote

WandRemote turns an Android phone into a motion-controlled remote for a PC. Point the phone and the cursor
follows your hand. You can click, scroll with an on-screen knob, flip through slides with arrow keys, show a laser
dot on the PC screen, or rotate 3D models by turning the phone.

The project has three parts:

| Module    | What it is                                                                 |
|-----------|----------------------------------------------------------------------------|
| `app`     | The Android app (Kotlin, Jetpack Compose).                                 |
| `desktop` | The PC companion app (Kotlin, Compose Multiplatform Desktop).              |
| `shared`  | The protocol both apps speak: packet format, ports, pairing link (pure Kotlin). |

## Sensors and actuators used

| Hardware                            | Used for                                                              |
|-------------------------------------|-----------------------------------------------------------------------|
| Gyroscope                           | Moving the cursor (turn the phone left/right, tilt it up/down).       |
| Game rotation vector (gyro + accelerometer) | The laser pointer and the 3D mode (the phone's full orientation). |
| Magnetometer (rotation vector)      | Compass accuracy check and calibration on the Calibration screen.    |
| Vibration motor                     | Feedback on clicks, knob notches, arrow keys and layout editing.      |
| Volume keys                         | Physical left/right click buttons.                                    |
| Camera                              | Scanning the PC's pairing QR code.                                    |
| Touchscreen (multi-touch)           | The Touchpad tab and all on-screen controls.                          |
| Microphone                          | Voice typing (through Android's speech recognizer).                   |
| Accelerometer (screen orientation)  | Turning the touchpad between portrait and landscape.                  |
| Bluetooth                           | Acting as a Bluetooth mouse/keyboard, or linking to the PC app.       |

## Screens (phone)

- **Connect**: find PCs on the network, scan the pairing QR code, connect over Bluetooth, or reopen a recent PC.
- **Pointer**: the main remote.
  - **Movement toggle**: turns the cursor on or off.
  - **Scroll knob**: spin it to scroll.
  - **Left and right click buttons**.
  - **Arrow keys**: for slides.
  - **Laser button**: hold it to show a laser dot on the PC screen.
  - **Voice typing button**: speak, and what you said is typed on the PC.
  - **Edit layout** (in the ⋮ menu): lets you move, reshape, resize, hide or flip every button.
- **Touchpad**: the screen works like a laptop touchpad: move, tap to click, tap-and-drag, two-finger tap for
  right click, two-finger scroll with momentum, pinch to zoom, and three-finger swipes (task view, desktop, switch
  apps). Only the pad turns with the phone (portrait or landscape); tap the phone symbol to lock its orientation.
- **3D**: turn the phone to rotate a model in the PC app's 3D viewer. Hold to zoom, and recenter. The viewer tab always shows the phone's live orientation and its current mode (Pointer / Laser / 3D control).
- **Config**: cursor range and laser range (shown as how far you turn your hand to cross the screen), acceleration, smoothing, dead zone, touchpad and scroll speed, plus links to Calibration and Sensor debug.
- **Calibration** (from Config): measure the gyroscope's drift while the phone lies still; check and improve the compass accuracy.
- **Settings**: theme (Dark, Light, AMOLED dark, Cream), vibration strength, and where to find the layout editor.
- **Sensor debug** (from Config): live readings and graphs of every sensor the app uses.

## Ways to connect

1. **Wi-Fi (UDP)**: the phone and the PC must be on the same network. The phone finds the PC automatically, or you
   can scan the QR code in the PC app. All features work.
2. **Bluetooth link to the PC app**: pair the phone with the PC in Windows first, then pick the PC under
   "Bluetooth" on the Connect screen. All features work.
3. **Bluetooth mouse (no PC app needed)**: the phone shows up as a Bluetooth mouse and keyboard. The cursor, clicks,
   scrolling and arrow keys work. The laser and 3D mode need the PC app.

## Running it

**Requirements:** Android Studio (recent), JDK 17, and an Android phone (Android 9 or newer) with a gyroscope.
The emulator has no real gyroscope, so use a real phone with USB debugging turned on.

- **Phone app**: open the project in Android Studio, select the `app` configuration and your phone, and press Run.
- **PC app**: run the `desktop` configuration in Android Studio, or from a terminal:

  ```
  ./gradlew :desktop:run
  ```

  The PC app opens a status window (with the pairing QR code) and a tray icon. On Windows, the network must be
  set to **Private**, or the firewall will block the phone.
- **Tests**:

  ```
  ./gradlew :shared:test :app:testDebugUnitTest :desktop:test
  ```

## Network protocol (short)

- **Discovery**: the phone broadcasts `WANDREMOTE_DISCOVER` to UDP port 47800. The PC answers
  `WANDREMOTE_HERE|version|name|port`.
- **Data**: small binary packets on UDP port 47801. Each packet is a magic byte `0x57`, then a type byte, then a
  little-endian payload: move, button, scroll, key, text, laser, orientation, zoom, mode, ping/pong, hello/bye
  or screen info.
- **Over Bluetooth (RFCOMM)**: the same packets, each with a 1-byte length prefix.
- **Pairing QR code**: `wandremote://<pc-address>:<port>`. The phone's camera app can open it directly.
