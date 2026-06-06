package ru.pilotguru.recorder;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.Sensor;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.location.Criteria;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.CamcorderProfile;
import android.os.Bundle;
import android.os.Environment;
import android.preference.PreferenceManager;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.support.v4.app.ActivityCompat;
import android.support.v4.content.ContextCompat;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.TextureView.SurfaceTextureListener;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import ru.pilotguru.recorder.elm327.BluetoothELM327Connector;
import ru.pilotguru.recorder.elm327.ELM327LastPacketTimestampUpdater;
import ru.pilotguru.recorder.elm327.ELM327Receiver;
import ru.pilotguru.recorder.elm327.ELM327Settings;
import ru.pilotguru.recorder.elm327.ELM327StatusTextUpdater;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;

import android.content.pm.ActivityInfo;

import android.content.DialogInterface;

import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.util.List;



import static ru.pilotguru.recorder.SettingsConstants.PREF_LOG_PRESSURES;

public class MainActivity extends Activity {
  private static final int REQUEST_ALL_PERMISSIONS = 200;

  private static final String[] necessaryPermissions =
      {Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE,
          Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.BLUETOOTH};

  // UI - video preview panel.
  private TextureView videoPreviewTextureView;

  private TextView textViewCoords, textViewGpsStatus, textViewIMU, textViewElm327, textViewFps,
          textViewCamera, textViewRecordingTimer, textViewEsp32Status, textViewExternalButton,
          textViewOrientationStatus;
  private PreviewCoordinatesTextUpdater coordinatesTextUpdater;
  private GPSStatusTextUpdater gpsStatusTextUpdater;
  private PreviewImuTextUpdater imuTextUpdater;

  // UI - buttons.
  private ImageButton takePictureButton, settingsButton, rotateButton;

  // Status bits for camera connections.
  private boolean isPreviewTextureAvailable = false;
  private boolean isCameraOpened = false;

  private boolean isLandscapeMode = false;

  private ELM327Receiver elm327Receiver;
  private final LastPacketTimestamp elm327LastPacketTimestamp = new LastPacketTimestamp();
  private final ELM327LastPacketTimestampUpdater elm327LastPacketTimestampUpdater =
      new ELM327LastPacketTimestampUpdater(elm327LastPacketTimestamp);
  private ELM327StatusTextUpdater elm327StatusTextUpdater;

  private CameraDevice cameraDevice;
  private CameraCaptureSession cameraCaptureSession;

  private ExternalBluetoothSensorReceiver externalBluetoothSensorReceiver;

  private SensorAndVideoRecorder recorder = new SensorAndVideoRecorder(this,
      new File(Environment.getExternalStorageDirectory(), "SenseCV"));

  private final SurfaceTextureListener textureStatusListener = new SurfaceTextureListener() {
    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
      setPreviewTextureAvailable(true);
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
      setPreviewTextureAvailable(false);
      return false;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface) {
    }
  };

  private void startRecordingTimer() {
    recordingStartTimeMillis = SystemClock.elapsedRealtime();
    textViewRecordingTimer.setText("Tempo: 00:00");
    textViewRecordingTimer.setVisibility(View.VISIBLE);
    recordingTimerHandler.post(recordingTimerRunnable);
  }

  private void stopRecordingTimer() {
    recordingTimerHandler.removeCallbacks(recordingTimerRunnable);
    textViewRecordingTimer.setVisibility(View.GONE);
  }


  private final CameraDevice.StateCallback cameraStatePreviewCallback =
      new CameraDevice.StateCallback() {
        @Override
        public void onOpened(@NonNull CameraDevice camera) {
          cameraDevice = camera;
          createCameraSession(camera, Collections.<Surface>emptyList(), null);
          takePictureButton.setOnClickListener(recordButtonListener);
          isCameraOpened = true;
        }

        @Override
        public void onDisconnected(@NonNull CameraDevice camera) {
          cameraDevice = camera;
          closeCamera();
        }

        @Override
        public void onError(@NonNull CameraDevice camera, int error) {
          cameraDevice = camera;
          isCameraOpened = false;
        }
      };

  private CamcorderProfile effectiveCamcorderProfile() {
    final CaptureSettings captureSettings =
        new CaptureSettings(PreferenceManager.getDefaultSharedPreferences(this));
    return captureSettings.getSupportedQualityProfile();
  }

  private void maybeStopRecording() {
    if (recorder.isRecording()) {
      try {
        // Stop recording the video and sensors.
        cameraCaptureSession.stopRepeating();
        cameraCaptureSession.close();
        recorder.stop(this);
        //externalBluetoothSensorReceiver.stop();


        // Update buttons status.
        takePictureButton.setImageResource(R.mipmap.icon_rec);
        settingsButton.setEnabled(true);
        rotateButton.setEnabled(true);
        showRenameRecordingDialog();

        stopRecordingTimer();

      } catch (CameraAccessException e) {
        Errors.dieOnException(MainActivity.this, e, "Camera access exception, exiting.");
      }
    }
  }

  private String getNextRecordingNumber() {
    File storageDir = new File(Environment.getExternalStorageDirectory(), "SenseCV");

    if (!storageDir.exists()) {
      return "01";
    }

    File[] files = storageDir.listFiles();

    if (files == null || files.length == 0) {
      return "01";
    }

    int maxNumber = 0;

    for (File file : files) {
      if (!file.isDirectory()) {
        continue;
      }

      String name = file.getName();

      try {
        int number = Integer.parseInt(name);

        if (number > maxNumber) {
          maxNumber = number;
        }
      } catch (NumberFormatException e) {
        // Ignore folders that are not numeric.
      }
    }

    int nextNumber = maxNumber + 1;

    if (nextNumber < 10) {
      return "0" + nextNumber;
    }

    return String.valueOf(nextNumber);
  }

  private void showRenameRecordingDialog() {
    final EditText input = new EditText(this);
    input.setHint("Ex: 01");
    input.setInputType(InputType.TYPE_CLASS_NUMBER);
    input.setText(getNextRecordingNumber());
    input.setSelectAllOnFocus(true);

    new AlertDialog.Builder(this)
            .setTitle("Recording number")
            .setMessage("Enter the recording number.")
            .setView(input)
            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface dialog, int which) {
                String name = input.getText().toString();

                boolean renamed = recorder.renameLastRecording(MainActivity.this, name);

                if (renamed) {
                  Toast.makeText(MainActivity.this, "Recording saved successfully.", Toast.LENGTH_LONG).show();
                } else {
                  Toast.makeText(MainActivity.this, "Não foi possível renomear a gravação.", Toast.LENGTH_LONG).show();
                }
              }
            })
            .setNegativeButton("Cancel", null)
            .show();
  }

  private final View.OnClickListener recordButtonListener = new View.OnClickListener() {
    @Override
    public void onClick(View v) {
      if (recorder.isRecording()) {
        maybeStopRecording();
        // Recreate the preview-only capture session.
        createCameraSession(cameraDevice, Collections.<Surface>emptyList(), null);
      } else {
        // Update buttons status.
        Toast.makeText(getApplicationContext(), "Started", Toast.LENGTH_LONG).show();
        takePictureButton.setImageResource(R.mipmap.icon_rec_on);
        settingsButton.setEnabled(false);
        rotateButton.setEnabled(false);
        startRecordingTimer();


        try {
          // Stop preview-only capture session, replace it with video recording session.
          cameraCaptureSession.stopRepeating();
          cameraCaptureSession.close();

          final int orientationHintDegrees = isLandscapeMode ? 0 : 90;

          final CaptureSettings captureSettings =
                  new CaptureSettings(PreferenceManager.getDefaultSharedPreferences(MainActivity.this));

          final SharedPreferences prefs =
                  PreferenceManager.getDefaultSharedPreferences(MainActivity.this);

          final String selectedCameraId =
                  prefs.getString(SettingsConstants.PREF_CAMERA_ID, "0");

          final String selectedCameraLabel =
                  getSelectedCameraLabel(selectedCameraId);

          final String phoneOrientation =
                  isLandscapeMode ? "landscape" : "portrait";

          final String recorderName =
                  prefs.getString(SettingsConstants.PREF_RECORDER_NAME, "").trim();

          final boolean autofocusEnabled =
                  prefs.getBoolean(SettingsConstants.PREF_AUTOFOCUS, false);

          final boolean digitalStabilizationEnabled =
                  prefs.getBoolean(SettingsConstants.PREF_EIS, false);

          final boolean opticalStabilizationEnabled =
                  prefs.getBoolean(SettingsConstants.PREF_OIS, false);

          final boolean fixedIsoEnabled =
                  prefs.getBoolean(SettingsConstants.PREF_FIX_ISO, false);

          final int whiteBalanceMode =
                  Integer.parseInt(prefs.getString(
                          SettingsConstants.PREF_WHITE_BALANCE,
                          "-1"
                  ));

          final int isoValue =
                  Integer.parseInt(prefs.getString(
                          SettingsConstants.PREF_ISO,
                          "-1"
                  ));

          /*
          final String esp32StatusAtStart =
                  externalBluetoothSensorReceiver != null && externalBluetoothSensorReceiver.isConnected()
                          ? "connected"
                          : "disconnected";
           */
          final Surface videoRecorderSurface = recorder.start(effectiveCamcorderProfile(),
                  textViewFps,
                  textViewCamera,
                  orientationHintDegrees,
                  captureSettings.getVideoFps(),
                  captureSettings.isSquare720Selected(),
                  selectedCameraId,
                  selectedCameraLabel,
                  phoneOrientation,
                  recorderName,
                  autofocusEnabled,
                  digitalStabilizationEnabled,
                  opticalStabilizationEnabled,
                  fixedIsoEnabled,
                  whiteBalanceMode,
                  isoValue,
                  //esp32StatusAtStart,
                  getCameraCharacteristics());

          //externalBluetoothSensorReceiver.start();

          createCameraSession(cameraDevice,
                  Collections.singletonList(videoRecorderSurface),
              recorder.getSensorDataSaver());
        } catch (CameraAccessException e) {
          Errors.dieOnException(MainActivity.this, e, "Camer access exception, exiting.");
        } catch (IOException e) {
          Errors.dieOnException(MainActivity.this, e, "IO exception, exiting.");
        }
      }
    }
  };

  private final View.OnClickListener settingsButtonListener = new View.OnClickListener() {
    @Override
    public void onClick(View v) {
      Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
      // on android 6.0, camera needs to be closed before starting this new intent
      startActivity(intent);
    }
  };

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (event.getAction() != KeyEvent.ACTION_DOWN) {
      return super.dispatchKeyEvent(event);
    }

    int keyCode = event.getKeyCode();

    if (keyCode == KeyEvent.KEYCODE_CAMERA ||
            keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            keyCode == KeyEvent.KEYCODE_HEADSETHOOK) {

      if (takePictureButton != null && takePictureButton.isEnabled()) {
        takePictureButton.performClick();
      }

      return true;
    }

    return super.dispatchKeyEvent(event);
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    PreferenceManager.setDefaultValues(this, R.xml.preferences, false /* readAgain */);

    setContentView(R.layout.activity_main);

    videoPreviewTextureView = (TextureView) findViewById(R.id.video_preview_texture);
    if (videoPreviewTextureView == null) {
      throw new AssertionError("Preview texture not found in resources.");
    }

    takePictureButton = (ImageButton) findViewById(R.id.btn_takepicture);
    if (takePictureButton == null) {
      throw new AssertionError("Take picture button not found in resources.");
    }

    //novo
    //takePictureButton.setEnabled(false);

    settingsButton = (ImageButton) findViewById(R.id.btn_settings);
    if (settingsButton == null) {
      throw new AssertionError("Settings button not found in resources.");
    }

    rotateButton = (ImageButton) findViewById(R.id.btn_rotate);

    if (rotateButton == null) {
      throw new AssertionError("Rotate button not found in resources.");
    }

    rotateButton.setOnClickListener(rotateButtonListener);



    textViewCoords = (TextView) findViewById(R.id.textview_coords);
    coordinatesTextUpdater = new PreviewCoordinatesTextUpdater(textViewCoords);

    textViewGpsStatus = (TextView) findViewById(R.id.textview_gps_status);
    gpsStatusTextUpdater = new GPSStatusTextUpdater(textViewGpsStatus);

    textViewIMU = (TextView) findViewById(R.id.textview_imu);
    imuTextUpdater = new PreviewImuTextUpdater(TimeUnit.MILLISECONDS.toNanos(500), textViewIMU);


    textViewElm327 = (TextView) findViewById(R.id.textview_elm327);
    elm327StatusTextUpdater = new ELM327StatusTextUpdater(TimeUnit.MILLISECONDS.toNanos(500),
        TimeUnit.SECONDS.toNanos(1),
        elm327LastPacketTimestamp,
        textViewElm327);

    textViewFps = (TextView) findViewById(R.id.textview_fps);

    textViewCamera= (TextView) findViewById(R.id.textview_camera);

    textViewOrientationStatus = (TextView) findViewById(R.id.textview_orientation_status);
    updateOrientationStatusText();

    textViewRecordingTimer = (TextView) findViewById(R.id.textview_recording_timer);

    textViewEsp32Status = (TextView) findViewById(R.id.textview_esp32_status);
    textViewExternalButton = (TextView) findViewById(R.id.textview_external_button);
    //textViewFrontDistance = (TextView) findViewById(R.id.textview_front_distance);
    //textViewFrontObstacleAlert = (TextView) findViewById(R.id.textview_front_obstacle_alert);


    externalBluetoothSensorReceiver =
            new ExternalBluetoothSensorReceiver(
                    MainActivity.this,
                    recorder.getSensorDataSaver(),
                    textViewEsp32Status,
                    textViewExternalButton);

    //externalBluetoothSensorReceiver.start();
    //showAvailableCamerasToast();
  }

  @Override
  protected void onStart() {
    super.onStart();

    videoPreviewTextureView.setSurfaceTextureListener(textureStatusListener);

    // Check which of the necessary permissions we do not have yet.
    final List<String> lackingPermissions = new LinkedList<>();

    for (final String permission : necessaryPermissions) {

      if (ContextCompat.checkSelfPermission(this, permission) !=
          PackageManager.PERMISSION_GRANTED) {
        lackingPermissions.add(permission);
      }
    }

    if (!lackingPermissions.isEmpty()) {
      ActivityCompat.requestPermissions(this,
          lackingPermissions.toArray(new String[0]),
          REQUEST_ALL_PERMISSIONS);
      // The rest is in onRequestPermissionsResult().
    } else {
      // All permissions have been granted already.
      maybeConnectAllSensors();

      /*
      if (externalBluetoothSensorReceiver != null) {
        externalBluetoothSensorReceiver.start();
      }

       */
    }

  }

  @Override
  protected void onResume() {
    maybeConnectCamera();
    super.onResume();
  }

  @Override
  protected void onStop() {
    maybeStopRecording();
    disconnectSensors();
    if (cameraDevice != null) {
      closeCamera();
    }
    if (elm327Receiver != null) {
      elm327Receiver.stopMonitoring();
    }

    /*
    if (externalBluetoothSensorReceiver != null) {
      externalBluetoothSensorReceiver.stop();
    }

     */
    super.onStop();
  }

  @Override
  public void onRequestPermissionsResult(int requestCode,
      @NonNull String[] permissions,
      @NonNull int[] grantResults) {
    if (requestCode == REQUEST_ALL_PERMISSIONS) {
      for (int i = 0; i < permissions.length; ++i) {
        if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
          // close the app
          final String errorMessage = String.format(Locale.US,
              "Sorry, you can't use this app without granting permission %s",
              permissions[i]);
          Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
          finish();
          return;
        }
      }
    }

    maybeConnectAllSensors();

    /*
    if (externalBluetoothSensorReceiver != null) {
      externalBluetoothSensorReceiver.start();
    }

     */
  }

  private synchronized void setPreviewTextureAvailable(boolean isAvailable) {
    isPreviewTextureAvailable = isAvailable;
    if (isAvailable) {
      maybeConnectAllSensors();
    }
  }

  private synchronized void maybeConnectAllSensors() {
    if (isCameraOpened || !isPreviewTextureAvailable || !isHaveAllPermissions()) {
      return;
    }

    final SensorDataSaver dataSaver = recorder.getSensorDataSaver();

    final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
    final ELM327Settings elm327Settings = new ELM327Settings(prefs);
    final String elm327DeviceAddress = elm327Settings.getElm327DeviceName();
    // If a receiver connected to a different device is already open, stop it and close.
    if (elm327Receiver != null && !elm327Receiver.deviceAddress().equals(elm327DeviceAddress)) {
      elm327Receiver.stopMonitoring();
      elm327Receiver = null;
    }
    if (!elm327DeviceAddress.isEmpty()) {
      try {
        if (elm327Receiver == null) {
          // Either there was no receiver, or the old one was connected to a different device and
          // was cleaned up in the block above. Create a new one.
          elm327Receiver = new ELM327Receiver(new BluetoothELM327Connector(elm327DeviceAddress),
              elm327Settings.getCanIdFilter(),
              elm327Settings.getCanIdMask());
          elm327Receiver.addSubscriber(dataSaver);
          elm327Receiver.addSubscriber(elm327LastPacketTimestampUpdater);
        }
        elm327Receiver.startMonitoringAsync(-1 /* unlimited lines requested */);
      } catch (IOException e) {
        Log.w("PilotGuruELM327", "ELM327 connection error.");
      }
    }

    subscribeToLocationUpdates(dataSaver, 20 /* minTimeMsec */);
    subscribeToImuUpdates(dataSaver, SensorManager.SENSOR_DELAY_FASTEST);
    getLocationManager().registerGnssStatusCallback(dataSaver.gpsStatusSaver);
    subscribeToLocationUpdates(coordinatesTextUpdater, 500 /* minTimeMsec */);
    getLocationManager().registerGnssStatusCallback(gpsStatusTextUpdater);
    subscribeToImuUpdates(imuTextUpdater, SensorManager.SENSOR_DELAY_NORMAL);
    subscribeToImuUpdates(elm327StatusTextUpdater, SensorManager.SENSOR_DELAY_NORMAL);

    final boolean isLogPressures = prefs.getBoolean(PREF_LOG_PRESSURES, false);
    if (isLogPressures) {
      subscribeToPressureUpdates(dataSaver, SensorManager.SENSOR_DELAY_FASTEST);
    }

    maybeConnectCamera();
  }

  private synchronized void disconnectSensors() {
    final SensorManager sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
    final SensorDataSaver dataSaver = recorder.getSensorDataSaver();
    sm.unregisterListener(dataSaver);
    sm.unregisterListener(imuTextUpdater);
    sm.unregisterListener(elm327StatusTextUpdater);

    final LocationManager locationManager = getLocationManager();
    locationManager.removeUpdates(coordinatesTextUpdater);
    locationManager.unregisterGnssStatusCallback(gpsStatusTextUpdater);
    locationManager.removeUpdates(dataSaver);
    locationManager.unregisterGnssStatusCallback(dataSaver.gpsStatusSaver);
  }

  //remover depois - funcao para ver as cameras do celular.
  private void showAvailableCamerasToast() {
    try {
      CameraManager cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);

      StringBuilder builder = new StringBuilder();
      builder.append("Available cameras:\n");

      for (String id : cameraManager.getCameraIdList()) {
        CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(id);

        Integer lensFacing = characteristics.get(CameraCharacteristics.LENS_FACING);
        float[] focalLengths = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);

        String facingText = "UNKNOWN";

        if (lensFacing != null) {
          if (lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
            facingText = "BACK";
          } else if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            facingText = "FRONT";
          } else if (lensFacing == CameraCharacteristics.LENS_FACING_EXTERNAL) {
            facingText = "EXTERNAL";
          }
        }

        builder.append("ID: ")
                .append(id)
                .append(" | ")
                .append(facingText);

        if (focalLengths != null && focalLengths.length > 0) {
          builder.append(" | focal: ");

          for (int i = 0; i < focalLengths.length; i++) {
            builder.append(focalLengths[i]);

            if (i < focalLengths.length - 1) {
              builder.append(", ");
            }
          }
        }

        builder.append("\n");
      }

      Toast.makeText(this, builder.toString(), Toast.LENGTH_LONG).show();

    } catch (CameraAccessException e) {
      Toast.makeText(this, "Erro ao listar câmeras", Toast.LENGTH_LONG).show();
    }
  }

  private synchronized void maybeConnectCamera() {
    if (isCameraOpened || !isPreviewTextureAvailable || !isHaveAllPermissions()) {
      return;
    }

    try {
      final CameraManager cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);

      final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
      String cameraId = prefs.getString(SettingsConstants.PREF_CAMERA_ID, "0");

      if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
              != PackageManager.PERMISSION_GRANTED) {
        return;
      }

      cameraManager.openCamera(cameraId, cameraStatePreviewCallback, null);
      settingsButton.setOnClickListener(settingsButtonListener);
      isCameraOpened = true;
    } catch (CameraAccessException e) {
      Errors.dieOnException(this, e, "Camera access error occured, exiting.");
    }
  }

  private String getSelectedCameraLabel(String selectedCameraId) {
    try {
      final CameraManager cameraManager =
              (CameraManager) getSystemService(Context.CAMERA_SERVICE);

      CameraCharacteristics characteristics =
              cameraManager.getCameraCharacteristics(selectedCameraId);

      Integer lensFacing =
              characteristics.get(CameraCharacteristics.LENS_FACING);

      float[] focalLengths =
              characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);

      String facingText = "Camera";

      if (lensFacing != null) {
        if (lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
          facingText = "Back camera";
        } else if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
          facingText = "Front camera";
        } else if (lensFacing == CameraCharacteristics.LENS_FACING_EXTERNAL) {
          facingText = "External camera";
        }
      }

      String label = facingText + " " + selectedCameraId;

      if (focalLengths != null && focalLengths.length > 0) {
        label = label + " - focal " + focalLengths[0] + "mm";
      }

      return label;

    } catch (CameraAccessException e) {
      return "Camera " + selectedCameraId;
    }
  }

  private synchronized void closeCamera() {
    maybeStopRecording();
    takePictureButton.setOnClickListener(null);
    cameraDevice.close();
    isCameraOpened = false;
  }

  private synchronized boolean isHaveAllPermissions() {
    for (final String permission : necessaryPermissions) {
      if (ContextCompat.checkSelfPermission(this, permission) !=
          PackageManager.PERMISSION_GRANTED) {
        return false;
      }
    }
    return true;
  }

  protected void createCameraSession(@NonNull CameraDevice camera,
      @NonNull Collection<Surface> nonPreviewSurfaces,
      final @Nullable CameraCaptureSession.CaptureCallback captureListener) {
    final SurfaceTexture texture = videoPreviewTextureView.getSurfaceTexture();
    if (texture == null) {
      throw new AssertionError("Preview surface texture is null");
    }

    try {
      final CamcorderProfile camcorderProfile = effectiveCamcorderProfile();
      texture.setDefaultBufferSize(camcorderProfile.videoFrameWidth,
          camcorderProfile.videoFrameHeight);
      configureTransform(camcorderProfile, videoPreviewTextureView.getWidth(), videoPreviewTextureView.getHeight());
      // Non-preview surfaces are those used for video recording. When the video is not recorded,
      // the non-preview surfaces collection may be empty.
      final List<Surface> surfaces = new LinkedList(nonPreviewSurfaces);
      surfaces.add(new Surface(texture));  // Preview surface is always used.
      final CaptureSettings captureSettings =
          new CaptureSettings(PreferenceManager.getDefaultSharedPreferences(this));
      final CaptureRequest.Builder captureRequestBuilder =
          captureSettings.makeCaptureRequestBuilder(camera,
              surfaces,
              getWindowManager().getDefaultDisplay().getRotation());
      final CameraCaptureSession.StateCallback captureSessionStateCallback =
          new CameraCaptureSession.StateCallback() {
            @Override
            public void onConfigured(@NonNull CameraCaptureSession session) {
              try {
                cameraCaptureSession = session;
                session.setRepeatingRequest(captureRequestBuilder.build(), captureListener, null);
              } catch (CameraAccessException e) {
                Errors.dieOnException(MainActivity.this,
                    e,
                    "Camera access error occured, exiting.");
              }
            }

            @Override
            public void onConfigureFailed(@NonNull CameraCaptureSession cameraCaptureSession) {
              Toast.makeText(MainActivity.this, "Configuration change", Toast.LENGTH_SHORT).show();
            }
          };
      camera.createCaptureSession(surfaces, captureSessionStateCallback, null);
    } catch (CameraAccessException e) {
      Errors.dieOnException(this, e, "Camera access error occured, exiting.");
    }
  }

  private CameraCharacteristics getCameraCharacteristics() throws CameraAccessException {
    final String cameraId = cameraDevice.getId();
    final CameraManager cameraManager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
    return cameraManager.getCameraCharacteristics(cameraId);
  }

  private void configureTransform(CamcorderProfile camcorderProfile,
      int viewWidth,
      int viewHeight) {
    final int rotation = getWindowManager().getDefaultDisplay().getRotation();
    final Matrix transform = new Matrix();
    final RectF viewRect = new RectF(0, 0, viewWidth, viewHeight);
    final RectF bufferRect =
        new RectF(0, 0, camcorderProfile.videoFrameHeight, camcorderProfile.videoFrameWidth);
    if (Surface.ROTATION_90 == rotation || Surface.ROTATION_270 == rotation) {
      bufferRect.offset(viewRect.centerX() - bufferRect.centerX(),
          viewRect.centerY() - bufferRect.centerY());
      transform.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL);
      final float scale = Math.max((float) viewHeight / camcorderProfile.videoFrameHeight,
          (float) viewWidth / camcorderProfile.videoFrameWidth);
      transform.postScale(scale, scale, viewRect.centerX(), viewRect.centerY());
      transform.postRotate(90 * (rotation - 2), viewRect.centerX(), viewRect.centerY());
    } else if (Surface.ROTATION_180 == rotation) {
      transform.postRotate(180, viewRect.centerX(), viewRect.centerY());
    }
    videoPreviewTextureView.setTransform(transform);
  }

  private LocationManager getLocationManager() {
    return (LocationManager) getSystemService(LOCATION_SERVICE);
  }

  /*private void subscribeToLocationUpdates(LocationListener listener, long minTimeMsec) {
    final LocationManager locationManager = getLocationManager();
    final String bestProvider = locationManager.getBestProvider(new Criteria(), false);
    Log.d("GPS_DEBUG", "Chamando requestLocationUpdates com provider: " + bestProvider);
    locationManager.requestLocationUpdates(bestProvider, minTimeMsec, 0.01f, listener);
  }
*/

  private void subscribeToLocationUpdates(LocationListener listener, long minTimeMsec) {
    final LocationManager locationManager = getLocationManager();

    // 1) Quais providers existem e estão habilitados?
    List<String> enabledProviders = locationManager.getProviders(true);
    List<String> allProviders = locationManager.getAllProviders();
    Log.d("GPS_DEBUG", "Providers habilitados: " + enabledProviders);
    Log.d("GPS_DEBUG", "Todos providers: " + allProviders);

    // 2) Força um provider válido (evita "fused" aqui)
    String provider;
    if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
      provider = LocationManager.GPS_PROVIDER;
    } else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
      provider = LocationManager.NETWORK_PROVIDER;
    } else {
      provider = LocationManager.PASSIVE_PROVIDER; // último recurso
    }

    Log.d("GPS_DEBUG", "Chamando requestLocationUpdates com provider: " + provider);

    try {
      locationManager.requestLocationUpdates(provider, minTimeMsec, 0.01f, listener);
    } catch (SecurityException se) {
      Log.e("GPS_DEBUG", "Sem permissão de localização (SecurityException)", se);
    } catch (Exception e) {
      Log.e("GPS_DEBUG", "Erro ao chamar requestLocationUpdates", e);
    }
  }

  /*private void subscribeToImuUpdates(SensorEventListener listener, int delay) {
    final SensorManager sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
    if (sm == null) {
      return;
    }

    final Sensor gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    if (gyro != null) {
      sm.registerListener(listener, sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE), delay);
    }
    sm.registerListener(listener, sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), delay);
  }
   */

  private void subscribeToImuUpdates(SensorEventListener listener, int delay) {
    final SensorManager sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
    if (sm == null) {
      return;
    }

    final Sensor gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
    if (gyro != null) {
      sm.registerListener(listener, gyro, delay);
    }

    final Sensor magnetometer = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
    if (magnetometer != null) {
      sm.registerListener(listener, magnetometer, delay);
    }

    final Sensor accelerometer = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    if (accelerometer != null) {
      sm.registerListener(listener, accelerometer, delay);
    }
  }


  private void subscribeToPressureUpdates(SensorEventListener listener, int delay) {
    final SensorManager sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
    if (sm != null) {
      sm.registerListener(listener, sm.getDefaultSensor(Sensor.TYPE_PRESSURE), delay);
    }
  }

  private final View.OnClickListener rotateButtonListener = new View.OnClickListener() {
    @Override
    public void onClick(View v) {
      if (recorder.isRecording()) {
        Toast.makeText(MainActivity.this, "Pare a gravação antes de girar a câmera.", Toast.LENGTH_SHORT).show();
        return;
      }

      if (isLandscapeMode) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        isLandscapeMode = false;
      } else {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        isLandscapeMode = true;
      }

      updateOrientationStatusText();
    }
  };

  private final Handler recordingTimerHandler = new Handler();
  private long recordingStartTimeMillis = 0;

  private final Runnable recordingTimerRunnable = new Runnable() {
    @Override
    public void run() {
      long elapsedMillis = SystemClock.elapsedRealtime() - recordingStartTimeMillis;

      int totalSeconds = (int) (elapsedMillis / 1000);
      int minutes = totalSeconds / 60;
      int seconds = totalSeconds % 60;

      String timeText = String.format(Locale.US, "Tempo: %02d:%02d", minutes, seconds);
      textViewRecordingTimer.setText(timeText);

      recordingTimerHandler.postDelayed(this, 1000);
    }
  };

  private void updateOrientationStatusText() {
    if (textViewOrientationStatus == null) {
      return;
    }

    if (isLandscapeMode) {
      textViewOrientationStatus.setText("Orientation: Landscape");
    } else {
      textViewOrientationStatus.setText("Orientation: Portrait");
    }
  }
}
