# SenseCV

SenseCV is an Android application designed to support the collection of synchronized video and sensor data for research in indoor human navigation, obstacle avoidance, and assistive mobility scenarios.

The app records video from the smartphone camera together with internal sensor data. Each recording is saved in an organized folder structure and includes a `metadata.json` file describing the capture configuration.

## Purpose

SenseCV was developed to help build datasets for indoor navigation and collision avoidance research, especially in environments such as corridors, schools, supermarkets, and other indoor spaces.

The application focuses on collecting data that can later be used for machine learning tasks, including:

* Visual perception from video frames
* Human movement analysis
* Obstacle avoidance research
* Sensor-assisted dataset annotation
* Sequence-based models such as CNNs and LSTMs

## Main Features

* Video recording from the smartphone camera

* Support for selectable back camera lens when available

* Support for ultra-wide camera when exposed by the Android Camera2 API

* Configurable recording FPS: 15, 30, or 60 FPS

* Square video recording option

* Internal sensor recording:

  * Accelerometer
  * Gyroscope
  * Magnetometer
  * GPS/location data

* Recording orientation indicator:

  * Portrait
  * Landscape

* Bluetooth remote button support for start/stop recording

* Recorder name field saved in metadata

* Automatic next recording number suggestion

* Numeric recording naming for dataset organization

* Clean overlay panel with recording information

* Automatic `metadata.json` generation for each recording

## Recording Output

Each recording is saved inside the `SenseCV` folder on the device storage.

Example:

```text
SenseCV/
├── 01/
│   ├── video.mp4
│   ├── frames.json
│   ├── accelerations.json
│   ├── rotations.json
│   ├── magnetometer.json
│   ├── locations.json
│   ├── gps_status.json
│   └── metadata.json
├── 02/
│   └── ...
└── 03/
    └── ...
```

The folder name is defined by the user after each recording. The recommended naming pattern is numeric:

```text
01, 02, 03, 04...
```

When a recording stops, SenseCV suggests the next available recording number automatically. The user can still edit the number before saving.

Example:

```text
Existing folders: 01, 02, 03
Suggested next recording name: 04
```

## Metadata

Each recording includes a `metadata.json` file with information about the recording configuration.

Example:

```json
{
  "app_version": "0.2.5",
  "created_at": "2026-06-06 00:08:53",
  "video_file": "video.mp4",
  "recording_name": "206",
  "recorder_name": "Andre",
  "video_file_size_bytes": 1464962,
  "video_file_size_mb": 1.3970966339111328,
  "duration_seconds": 6.28,
  "device_manufacturer": "Xiaomi",
  "device_model": "M2102J20SG",
  "device_name": "vayu",
  "android_sdk": 31,
  "fps_selected": 30,
  "resolution_selected": "Square 480x480",
  "video_width_requested": 480,
  "video_height_requested": 480,
  "camera_id": "0",
  "camera_label": "Back camera 0 - focal 4.71mm",
  "phone_orientation": "portrait",
  "orientation_hint_degrees": 90,
  "autofocus_enabled": false,
  "digital_stabilization_enabled": false,
  "optical_stabilization_enabled": false,
  "fixed_iso_enabled": false,
  "whitebalance_mode": -1,
  "iso_value": -1
}
```

## Recorder Name

SenseCV includes a `Recorder name` field in the app settings.

This value identifies the person responsible for the recording and is saved in the metadata:

```json
"recorder_name": "Andre"
```

The recorder name is stored in the app preferences. After being configured once, it is automatically used in future recordings unless the app data is cleared or the value is changed.

## Bluetooth Remote Control

SenseCV supports Bluetooth remote buttons, such as selfie stick buttons, to start and stop recordings.

This makes the data collection process easier because the user can control the recording without touching the phone screen.

Supported key events may include:

```text
Camera button
Volume up
Volume down
Media play/pause
Headset hook
```

The exact behavior may depend on the Bluetooth remote device and the Android system.

## Camera Selection

The app lists available back cameras exposed by the Android Camera2 API.

Example:

```text
Back camera 0 - focal 4.71mm
Back camera 2 - focal 1.74mm
```

In many devices, a smaller focal length indicates an ultra-wide camera. However, availability depends on the smartphone and whether the manufacturer exposes the camera through Camera2.

## Recording Orientation

The app includes a visual orientation indicator in the recording screen:

```text
Orientation: Portrait
```

or:

```text
Orientation: Landscape
```

This value reflects the app’s recording orientation mode and is also saved in the metadata as:

```json
"phone_orientation": "portrait"
```

or:

```json
"phone_orientation": "landscape"
```

## Recommended Collection Procedure

Before starting a recording session:

1. Open the app settings.
2. Enter the recorder name.
3. Select the desired FPS.
4. Select the desired camera lens.
5. Select the desired resolution.
6. Confirm the orientation shown on screen.
7. Start recording using the screen button or Bluetooth remote button.
8. Stop recording.
9. Confirm or edit the suggested recording number.
10. Save the recording.

## Research Context

SenseCV is intended for academic and experimental use in indoor assistive navigation and obstacle avoidance research.

The collected data may support the development of models that analyze visual and sensor information to estimate movement decisions, detect obstacles, or assist navigation in indoor environments.

## Current Version

```text
v0.2.5
```

## Notes

* Ultra-wide camera support depends on the device.
* Some devices may not expose all physical cameras to third-party apps.
* Square recording may be limited by the resolutions supported by the device.
* Bluetooth remote button behavior may vary depending on the device.
* Metadata should always be checked after test recordings before starting a full dataset collection session.

## Credits

SenseCV is based on the original PilotGuru Recorder project:

```text
https://github.com/waiwnf/pilotguru
```

SenseCV repository:

```text
https://github.com/AndreAlbu/SenseCV
```

## License

This project is intended for academic and research use.
