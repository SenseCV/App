package ru.pilotguru.recorder;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.media.CamcorderProfile;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.support.annotation.NonNull;
import android.view.Surface;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;



public class SensorAndVideoRecorder {
  private final File storageDir;
  private final MediaRecorder videoRecorder = new MediaRecorder();
  private final SensorDataSaver sensorRecorder;
  private File videoFile;

  private final Activity parentActivity;

  public SensorAndVideoRecorder(@NonNull Activity parentActivity, @NonNull File storageDir) {
    this.parentActivity = parentActivity;
    this.storageDir = storageDir;
    this.sensorRecorder = new SensorDataSaver(parentActivity);
  }

  public Surface start(@NonNull CamcorderProfile profile, TextView textViewFps,
                       TextView textViewCamera, int orientationHintDegrees,
                       int videoFps,
                       boolean isSquare720,
                       CameraCharacteristics cameraCharacteristics) throws IOException {
    if (sensorRecorder.isRecording()) {
      throw new AssertionError(
          "Attempted to start recording, but recording is already in progress");
    }

    final long sequenceStartMillis = System.currentTimeMillis();
    @SuppressLint("SimpleDateFormat") final DateFormat dateFormat = new SimpleDateFormat("yyyy_MM_dd-HH_mm_ss");
    /*final File recordingDir =
        new File(storageDir, dateFormat.format(new Date(sequenceStartMillis)));
*/
    recordingDir = new File(storageDir, dateFormat.format(new Date(sequenceStartMillis)));
    recordingDir.mkdirs();
    sensorRecorder.start(recordingDir, textViewFps, textViewCamera, cameraCharacteristics);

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
    }

    return renamed;
  }
}


