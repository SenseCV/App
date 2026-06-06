package ru.pilotguru.recorder;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.media.CamcorderProfile;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.support.annotation.NonNull;
import android.util.JsonWriter;
import android.view.Surface;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import android.os.Build;
import android.os.SystemClock;



public class SensorAndVideoRecorder {
  private final File storageDir;
  private final MediaRecorder videoRecorder = new MediaRecorder();
  private final SensorDataSaver sensorRecorder;
  private File videoFile;

  private final Activity parentActivity;

  private CamcorderProfile lastProfile;
  private int lastVideoFps;
  private boolean lastIsSquareMode;
  private String lastCameraId;
  private String lastCameraLabel;
  private String lastPhoneOrientation;
  private int lastOrientationHintDegrees;
  private long recordingStartElapsedMillis;
  private double lastDurationSeconds;
  private String lastRecorderName;
  private boolean lastAutofocusEnabled;
  private boolean lastDigitalStabilizationEnabled;
  private boolean lastOpticalStabilizationEnabled;
  private boolean lastFixedIsoEnabled;
  private int lastWhiteBalanceMode;
  private int lastIsoValue;

  //private String lastEsp32StatusAtStart;


  public SensorAndVideoRecorder(@NonNull Activity parentActivity, @NonNull File storageDir) {
    this.parentActivity = parentActivity;
    this.storageDir = storageDir;
    this.sensorRecorder = new SensorDataSaver(parentActivity);
  }

  public Surface start(@NonNull CamcorderProfile profile, TextView textViewFps,
                       TextView textViewCamera, int orientationHintDegrees,
                       int videoFps,
                       boolean isSquare720,
                       @NonNull String cameraId,
                       @NonNull String cameraLabel,
                       @NonNull String phoneOrientation,
                       @NonNull String recorderName,
                       boolean autofocusEnabled,
                       boolean digitalStabilizationEnabled,
                       boolean opticalStabilizationEnabled,
                       boolean fixedIsoEnabled,
                       int whiteBalanceMode,
                       int isoValue,
                       //@NonNull String esp32StatusAtStart,
                       CameraCharacteristics cameraCharacteristics) throws IOException {

    if (sensorRecorder.isRecording()) {
      throw new AssertionError(
          "Attempted to start recording, but recording is already in progress");
    }

    final long sequenceStartMillis = System.currentTimeMillis();
    recordingStartElapsedMillis = SystemClock.elapsedRealtime();
    lastDurationSeconds = 0.0;
    @SuppressLint("SimpleDateFormat") final DateFormat dateFormat = new SimpleDateFormat("yyyy_MM_dd-HH_mm_ss");
    /*final File recordingDir =
        new File(storageDir, dateFormat.format(new Date(sequenceStartMillis)));
*/
    recordingDir = new File(storageDir, dateFormat.format(new Date(sequenceStartMillis)));
    recordingDir.mkdirs();
    sensorRecorder.start(recordingDir, textViewFps, textViewCamera, cameraCharacteristics);

    lastProfile = profile;
    lastVideoFps = videoFps;
    lastIsSquareMode = isSquare720;
    lastCameraId = cameraId;
    lastCameraLabel = cameraLabel;
    lastPhoneOrientation = phoneOrientation;
    lastOrientationHintDegrees = orientationHintDegrees;
    lastRecorderName = recorderName;
    lastAutofocusEnabled = autofocusEnabled;
    lastDigitalStabilizationEnabled = digitalStabilizationEnabled;
    lastOpticalStabilizationEnabled = opticalStabilizationEnabled;
    lastFixedIsoEnabled = fixedIsoEnabled;
    lastWhiteBalanceMode = whiteBalanceMode;
    lastIsoValue = isoValue;
    //lastEsp32StatusAtStart = esp32StatusAtStart;

    writeMetadata(
            recordingDir,
            profile,
            videoFps,
            isSquare720,
            cameraId,
            cameraLabel,
            phoneOrientation,
            recorderName,
            orientationHintDegrees,
            "",
            0,
            0.0,
            0.0,
            autofocusEnabled,
            digitalStabilizationEnabled,
            opticalStabilizationEnabled,
            fixedIsoEnabled,
            whiteBalanceMode,
            isoValue
            //esp32StatusAtStart
    );

    videoFile = new File(recordingDir, "video.mp4");
    videoRecorder.reset();
    videoRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
    videoRecorder.setOutputFormat(profile.fileFormat);
    //videoRecorder.setVideoFrameRate(profile.videoFrameRate);
    videoRecorder.setVideoFrameRate(videoFps);

    if (isSquare720) {
      videoRecorder.setVideoSize(720, 720);
    } else {
      videoRecorder.setVideoSize(profile.videoFrameWidth, profile.videoFrameHeight);
    }

    videoRecorder.setVideoEncodingBitRate(profile.videoBitRate);
    videoRecorder.setVideoEncoder(profile.videoCodec);
    videoRecorder.setOutputFile(videoFile.getAbsolutePath());

    videoRecorder.setOrientationHint(orientationHintDegrees);
    videoRecorder.prepare();
    videoRecorder.start();

    return videoRecorder.getSurface();
  }

  public void stop(@NonNull Context context) {
    if (!sensorRecorder.isRecording()) {
      throw new AssertionError("Attempted to stop recording, but no recording is in progress");
    }
    sensorRecorder.stop(context);
    try {
      videoRecorder.stop();
    } catch (RuntimeException e) {
      Toast.makeText(
          context,
          "Exception occurred on stopping video recording. Last video is likely lost.",
          Toast.LENGTH_LONG).show();
    }
    videoRecorder.reset();
    long recordingEndElapsedMillis = SystemClock.elapsedRealtime();
    lastDurationSeconds = (recordingEndElapsedMillis - recordingStartElapsedMillis) / 1000.0;
    MediaScannerConnection.scanFile(context, new String[]{videoFile.toString()}, null, null);
  }

  public boolean isRecording() {
    return sensorRecorder.isRecording();
  }

  public SensorDataSaver getSensorDataSaver() {
    return sensorRecorder;
  }

  private File recordingDir;

  /* novo andre*/
  public boolean renameLastRecording(@NonNull Context context, @NonNull String newName) {
    if (recordingDir == null || !recordingDir.exists()) {
      return false;
    }

    String safeName = newName.trim()
            .replaceAll("[^a-zA-Z0-9_\\-]", "_");

    if (safeName.isEmpty()) {
      return false;
    }

    File newDir = new File(storageDir, safeName);

    if (newDir.exists()) {
      Toast.makeText(context, "Já existe uma pasta com esse nome.", Toast.LENGTH_LONG).show();
      return false;
    }

    boolean renamed = recordingDir.renameTo(newDir);

    if (renamed) {
      recordingDir = newDir;
      videoFile = new File(recordingDir, "video.mp4");
      updateMetadataAfterRename(safeName);
    }

    return renamed;

  }

  private void updateMetadataAfterRename(@NonNull String recordingName) {
    if (recordingDir == null || lastProfile == null || videoFile == null) {
      return;
    }

    File currentVideoFile = new File(recordingDir, "video.mp4");

    long videoSizeBytes = 0;

    if (currentVideoFile.exists()) {
      videoSizeBytes = currentVideoFile.length();
    }

    double videoSizeMb = videoSizeBytes / (1024.0 * 1024.0);

    writeMetadata(
            recordingDir,
            lastProfile,
            lastVideoFps,
            lastIsSquareMode,
            lastCameraId,
            lastCameraLabel,
            lastPhoneOrientation,
            lastRecorderName,
            lastOrientationHintDegrees,
            recordingName,
            videoSizeBytes,
            videoSizeMb,
            lastDurationSeconds,
            lastAutofocusEnabled,
            lastDigitalStabilizationEnabled,
            lastOpticalStabilizationEnabled,
            lastFixedIsoEnabled,
            lastWhiteBalanceMode,
            lastIsoValue
            //lastEsp32StatusAtStart
    );
  }

  private void writeMetadata(
          @NonNull File recordingDir,
          @NonNull CamcorderProfile profile,
          int videoFps,
          boolean isSquareMode,
          @NonNull String cameraId,
          @NonNull String cameraLabel,
          @NonNull String phoneOrientation,
          @NonNull String recorderName,
          int orientationHintDegrees,
          @NonNull String recordingName,
          long videoSizeBytes,
          double videoSizeMb,
          double durationSeconds,
          boolean autofocusEnabled,
          boolean digitalStabilizationEnabled,
          boolean opticalStabilizationEnabled,
          boolean fixedIsoEnabled,
          int whiteBalanceMode,
          int isoValue
          //@NonNull String esp32StatusAtStart
          ) {

    File metadataFile = new File(recordingDir, "metadata.json");

    try {
      JsonWriter writer = new JsonWriter(
              new BufferedWriter(new FileWriter(metadataFile))
      );

      int requestedWidth = isSquareMode ? 480 : profile.videoFrameWidth;
      int requestedHeight = isSquareMode ? 480 : profile.videoFrameHeight;

      writer.setIndent("  ");
      writer.beginObject();

      writer.name("app_version").value(BuildConfig.VERSION_NAME);
      writer.name("created_at").value(
              new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())
      );

      writer.name("video_file").value("video.mp4");

      writer.name("recording_name").value(recordingName);
      writer.name("recorder_name").value(recorderName);
      writer.name("video_file_size_bytes").value(videoSizeBytes);
      writer.name("video_file_size_mb").value(videoSizeMb);
      writer.name("duration_seconds").value(durationSeconds);

      writer.name("device_manufacturer").value(Build.MANUFACTURER);
      writer.name("device_model").value(Build.MODEL);
      writer.name("device_name").value(Build.DEVICE);
      writer.name("android_sdk").value(Build.VERSION.SDK_INT);

      writer.name("fps_selected").value(videoFps);

      writer.name("resolution_selected").value(
              isSquareMode ? "Square 480x480" : profile.videoFrameWidth + "x" + profile.videoFrameHeight
      );

      writer.name("video_width_requested").value(requestedWidth);
      writer.name("video_height_requested").value(requestedHeight);

      writer.name("camera_id").value(cameraId);
      writer.name("camera_label").value(cameraLabel);

      writer.name("phone_orientation").value(phoneOrientation);
      writer.name("orientation_hint_degrees").value(orientationHintDegrees);

      writer.name("autofocus_enabled").value(autofocusEnabled);
      writer.name("digital_stabilization_enabled").value(digitalStabilizationEnabled);
      writer.name("optical_stabilization_enabled").value(opticalStabilizationEnabled);
      writer.name("fixed_iso_enabled").value(fixedIsoEnabled);
      writer.name("whitebalance_mode").value(whiteBalanceMode);
      writer.name("iso_value").value(isoValue);

      //writer.name("esp32_status_at_start").value(esp32StatusAtStart);

      writer.endObject();
      writer.close();

    } catch (IOException e) {
      Toast.makeText(
              parentActivity,
              "Error writing metadata.json",
              Toast.LENGTH_LONG
      ).show();
    }
  }
}


