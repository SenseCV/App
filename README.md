# SenseCV

SenseCV is an Android application designed to support the collection of synchronized video and sensor data for research in indoor human navigation, obstacle avoidance, and assistive mobility scenarios.

The app records video from the smartphone camera together with internal sensor data and optional external button data from an ESP32 device. Each recording is saved in an organized folder structure and includes a `metadata.json` file describing the capture configuration.

## Purpose

SenseCV was developed to help build datasets for indoor navigation and collision avoidance research, especially in environments such as corridors, schools, supermarkets, and other indoor spaces.

The application focuses on collecting data that can later be used for machine learning tasks, including:

* Visual perception from video frames
* Human movement analysis
* Obstacle avoidance labeling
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
* Optional ESP32 Bluetooth button integration
* ESP32 status display on the recording screen
* Recording orientation indicator:

  * Portrait
  * Landscape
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
│   ├── external_sensors.json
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

## Metadata

Each recording includes a `metadata.json` file with information about the recording configuration.

Example:

```json
{
  "app_version": "0.3.1",
  "created_at": "2026-06-02 00:35:08",
  "video_file": "video.mp4",
  "recording_name": "105",
  "video_file_size_bytes": 2160312,
  "video_file_size_mb": 2.0602340698242188,
  "duration_seconds": 13.752,
  "device_manufacturer": "Xiaomi",
  "device_model": "M2102J20SG",
  "device_name": "vayu",
  "android_sdk": 31,
  "fps_selected": 30,
  "resolution_selected": "720x480",
  "video_width_requested": 720,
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
  "iso_value": -1,
  "esp32_status_at_start": "connected"
}
```

## ESP32 External Button

SenseCV can connect to an ESP32 device via Bluetooth.

The ESP32 is used to send button values during the recording. These values can later be used as labels or event markers during dataset processing.

The app records whether the ESP32 was connected when the recording started:

```json
"esp32_status_at_start": "connected"
```

or:

```json
"esp32_status_at_start": "disconnected"
```

External button values are saved in:

```text
external_sensors.json
```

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

1. Select the desired FPS.
2. Select the desired camera lens.
3. Select the desired resolution.
4. Confirm the orientation shown on screen.
5. Check whether the ESP32 status is correct.
6. Start recording.
7. Stop recording.
8. Enter the recording number, such as `01`, `02`, or `03`.

## Research Context

SenseCV is intended for academic and experimental use in indoor assistive navigation and obstacle avoidance research.

The collected data may support the development of models that analyze visual and sensor information to estimate movement decisions, detect obstacles, or assist navigation in indoor environments.

## Current Version

```text
v0.2.4
```

## Notes

* Ultra-wide camera support depends on the device.
* Some devices may not expose all physical cameras to third-party apps.
* Square recording may be limited by the resolutions supported by the device.
* Metadata should always be checked after test recordings before starting a full dataset collection session.

## License

This project is intended for academic and research use.
