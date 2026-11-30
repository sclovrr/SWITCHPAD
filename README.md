# SWITCHPAD Android project

A native Android Studio starter project for a monochrome, customizable Bluetooth gamepad.

## Included
- Landscape controller screen inspired by the supplied ZController reference, restyled in black, white and charcoal.
- Two analog sticks and A/B/X/Y, L1/R1, Start/Select controls.
- Five selectable profiles: PPSSPP, Switch, Stardew Valley, MLBB and Roblox.
- EDIT mode: drag controls to place them freely; select a control and resize it.
- Basic Android Bluetooth HID Device registration and gamepad report sending.
- Local profile selection persistence.

## Build
1. Open this folder in Android Studio (recent version).
2. Let Gradle sync and install the app on an Android phone.
3. Grant Bluetooth permissions and enable Bluetooth.
4. On the target host (PC / supported Android device / console), open Bluetooth pairing and look for `SWITCHPAD Gamepad`.
5. Tap CONNECT in the app.

## Important limitations
- This is an initial source project, not a tested APK. It must be built and tested on real hardware.
- Bluetooth HID Device support depends on the phone's Android build and vendor implementation. Some phones expose the API but restrict HID registration.
- A phone generally cannot Bluetooth-pair to itself as a gamepad. This app is intended to send input to a separate host device.
- Nintendo Switch compatibility and pairing behavior must be tested; the Switch may not accept a generic Android HID gamepad without additional compatibility work.
- Android games running on the same phone cannot receive Bluetooth HID input from that same phone. MLBB and Roblox may require game-specific supported controller input or a separate approved input method.
- The current prototype saves selected profile, but does not yet persist each profile's individual control positions/sizes. Profile-specific layout persistence and per-button remapping are next implementation steps.
- Button and axis HID report packing is an early implementation and needs validation against each host's expected report descriptor.

## Reference design
The app follows the supplied ZController layout-editor idea: freely movable controls, resizing, custom layouts, and saved game profiles, with a minimalist monochrome controller aesthetic.
