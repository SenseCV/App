package ru.pilotguru.recorder;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.CamcorderProfile;
import android.os.Bundle;
import android.preference.CheckBoxPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.util.Pair;
import android.util.Range;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES;
import static android.hardware.camera2.CameraMetadata.CONTROL_AWB_MODE_AUTO;

import static ru.pilotguru.recorder.SettingsConstants.PREF_FIX_ISO;
import static ru.pilotguru.recorder.SettingsConstants.PREF_ISO;
import static ru.pilotguru.recorder.SettingsConstants.PREF_WHITE_BALANCE;

/**
 * Created by weis on 27.12.16.
 */

public class SettingsFragment extends PreferenceFragment implements
    SharedPreferences.OnSharedPreferenceChangeListener {
  CameraCharacteristics characteristics = null;

  private void hidePreference(String key) {
    Preference preference = findPreference(key);

    if (preference != null) {
      getPreferenceScreen().removePreference(preference);
    }
  }

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);

    // Load the preferences from an XML resource
    addPreferencesFromResource(R.xml.preferences);

    hidePreference("pref_elm327_devices");
    hidePreference("pref_can_id_filter");
    hidePreference("pref_can_id_mask");
    hidePreference("pref_log_pressures");
    hidePreference("probe");

    getPreferenceScreen().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);

    Preference frontThresholdPreference =
            findPreference(SettingsConstants.PREF_FRONT_OBSTACLE_THRESHOLD_CM);

    if (frontThresholdPreference != null) {
      String value = getPreferenceScreen()
              .getSharedPreferences()
              .getString(SettingsConstants.PREF_FRONT_OBSTACLE_THRESHOLD_CM, "150");

      frontThresholdPreference.setSummary(value + " cm");
    }

    final CameraManager manager =
        (CameraManager) getActivity().getSystemService(Context.CAMERA_SERVICE);
    try {
      final String cameraId = manager.getCameraIdList()[0];
      characteristics = manager.getCameraCharacteristics(cameraId);
    } catch (CameraAccessException e) {
      e.printStackTrace();
    }

    final CheckBoxPreference prefFixedIso = (CheckBoxPreference) findPreference(PREF_FIX_ISO);
    prefFixedIso.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
      @Override
      public boolean onPreferenceChange(Preference preference, Object newValue) {
        populateIsoList(newValue);
        return true;
      }
    });

    populateResolutionList((ListPreference) findPreference(SettingsConstants.PREF_RESOLUTIONS));
    populateCameraList((ListPreference) findPreference(SettingsConstants.PREF_CAMERA_ID));
    //populateObdiiDeviceList((ListPreference) findPreference(SettingsConstants.PREF_ELM327_DEVICES));
    populateWhitebalanceList();
    populateIsoList(null);

    // initial summary setting
    final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(getActivity());
    findPreference(PREF_WHITE_BALANCE).setSummary(StringConverters
        .whiteBalanceModeToString(Integer.parseInt(prefs.getString(PREF_WHITE_BALANCE, "-1"))));
  }

  public void populateIsoList(Object val) {
    final ListPreference prefIso = (ListPreference) findPreference(PREF_ISO);
    CheckBoxPreference pref_fix_iso = (CheckBoxPreference) findPreference(PREF_FIX_ISO);

    try {
      //FIXME: find a way to check if manual_sensor is in capabilities instead of catching this
      Range<Integer> sensitivityRange =
          characteristics.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
      final int maxIsoSensitivity = sensitivityRange.getUpper();//10000
      final int minIsoSensitivity = sensitivityRange.getLower();//100
      final List<String> isoSensitivities = new ArrayList<>();
      for (int i = minIsoSensitivity; i < maxIsoSensitivity; i += 50) {
        isoSensitivities.add(Integer.toString(i));
      }
      final CharSequence[] isoSensitivitiesArray = isoSensitivities.toArray(new CharSequence[0]);

      prefIso.setEnabled(true);
      prefIso.setEntries(isoSensitivitiesArray);
      prefIso.setDefaultValue(isoSensitivitiesArray[0]);
      prefIso.setEntryValues(isoSensitivitiesArray);
    } catch (Exception e) {
      pref_fix_iso.setEnabled(false);
      prefIso.setSummary("Not available on device");
      prefIso.setEnabled(false);
      prefIso.setDefaultValue("-1");
    }
  }

  public void populateWhitebalanceList() {
    int[] awbAvailableModes = characteristics.get(CONTROL_AWB_AVAILABLE_MODES);

    // List dialog to select resolution
    final CharSequence[] entries = new CharSequence[awbAvailableModes.length];
    final CharSequence[] entryValues = new CharSequence[awbAvailableModes.length];
    for (int awbModeIndex = 0; awbModeIndex < awbAvailableModes.length; ++awbModeIndex) {
      final int awbMode = awbAvailableModes[awbModeIndex];
      entries[awbModeIndex] = StringConverters.whiteBalanceModeToString(awbMode);
      entryValues[awbModeIndex] = Integer.toString(awbMode);
    }

    final ListPreference prefWhiteBalance = (ListPreference) findPreference(PREF_WHITE_BALANCE);
    prefWhiteBalance.setEntries(entries);
    prefWhiteBalance.setDefaultValue(Integer.toString(CONTROL_AWB_MODE_AUTO));
    prefWhiteBalance.setEntryValues(entryValues);
  }

  public static void populateResolutionList(ListPreference prefResolutions) {
    // All the possible profiles that we may be interested in.
    final List<Pair<Integer, String>> possibleProfiles = Arrays
            .asList(new Pair<>(CamcorderProfile.QUALITY_480P, "480p"),
                    new Pair<>(CamcorderProfile.QUALITY_720P, "720p"),
                    new Pair<>(CaptureSettings.QUALITY_SQUARE_720, "Square 480x480"),
                    new Pair<>(CamcorderProfile.QUALITY_1080P, "1080p"),
                    new Pair<>(CamcorderProfile.QUALITY_2160P, "2160p"),
                    new Pair<>(CamcorderProfile.QUALITY_CIF, "CIF (352 x 288)"),
                    new Pair<>(CamcorderProfile.QUALITY_QVGA, "QVGA (320x240)"),
                    new Pair<>(CamcorderProfile.QUALITY_QCIF, "QCIF (176 x 144)"));

    final List<CharSequence> supportedProfileIds = new ArrayList<>();
    final List<CharSequence> supportedProfileLabels = new ArrayList<>();

    for (Pair<Integer, String> profile : possibleProfiles) {
      if (profile.first == CaptureSettings.QUALITY_SQUARE_720 ||
              CamcorderProfile.hasProfile(profile.first)) {
        supportedProfileIds.add(Integer.toString(profile.first));
        supportedProfileLabels.add(profile.second);
      }
    }

    if (supportedProfileIds.isEmpty()) {
      throw new AssertionError("Could not find a supported video recording profile.");
    }

    prefResolutions.setEntries(supportedProfileLabels.toArray(new CharSequence[0]));
    prefResolutions.setEntryValues(supportedProfileIds.toArray(new CharSequence[0]));
    prefResolutions.setDefaultValue(supportedProfileIds.get(0));
  }

  public static void populateObdiiDeviceList(ListPreference prefObdiiDevices) {
    BluetoothAdapter btAdapter = BluetoothAdapter.getDefaultAdapter();
    Set<BluetoothDevice> pairedDevices = btAdapter.getBondedDevices();
    final List<CharSequence> deviceNames = new ArrayList<>();
    final List<CharSequence> deviceAddresses = new ArrayList<>();
    deviceNames.add("None");
    deviceAddresses.add("");
    for (BluetoothDevice device : pairedDevices) {
      deviceNames.add(device.getName());
      deviceAddresses.add(device.getAddress());
    }
    prefObdiiDevices.setEntries(deviceNames.toArray(new CharSequence[0]));
    prefObdiiDevices.setEntryValues(deviceAddresses.toArray(new CharSequence[0]));
    // Not connecting to OBD-II device by default.
    prefObdiiDevices.setDefaultValue("");
  }

  @Override
  public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
    updatePreference(findPreference(key), key);
  }

  private void updatePreference(Preference preference, String key) {
    if (preference == null) {
      return;
    }

    if (preference instanceof ListPreference) {
      final ListPreference listPreference = (ListPreference) preference;
      listPreference.setSummary(listPreference.getEntry());
    } else if (preference instanceof CheckBoxPreference) {
      return;
    } else {
      final SharedPreferences sharedPrefs = getPreferenceManager().getSharedPreferences();
      String value = sharedPrefs.getString(key, "Default");

      if (SettingsConstants.PREF_FRONT_OBSTACLE_THRESHOLD_CM.equals(key)) {
        preference.setSummary(value + " cm");
      } else {
        preference.setSummary(value);
      }
    }
  }

  public void populateCameraList(ListPreference prefCameraId) {
    if (prefCameraId == null || characteristics == null) {
      return;
    }

    final CameraManager manager =
            (CameraManager) getActivity().getSystemService(Context.CAMERA_SERVICE);

    final List<CharSequence> cameraEntries = new ArrayList<>();
    final List<CharSequence> cameraValues = new ArrayList<>();

    try {
      for (String cameraId : manager.getCameraIdList()) {
        CameraCharacteristics cameraCharacteristics =
                manager.getCameraCharacteristics(cameraId);

        Integer lensFacing = cameraCharacteristics.get(CameraCharacteristics.LENS_FACING);

        if (lensFacing == null || lensFacing != CameraCharacteristics.LENS_FACING_BACK) {
          continue;
        }

        float[] focalLengths =
                cameraCharacteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);

        String label = "Back camera " + cameraId;

        if (focalLengths != null && focalLengths.length > 0) {
          label = label + " - focal " + focalLengths[0] + "mm";
        }

        cameraEntries.add(label);
        cameraValues.add(cameraId);
      }

      if (cameraEntries.isEmpty()) {
        cameraEntries.add("Back camera 0");
        cameraValues.add("0");
      }

      prefCameraId.setEntries(cameraEntries.toArray(new CharSequence[0]));
      prefCameraId.setEntryValues(cameraValues.toArray(new CharSequence[0]));
      prefCameraId.setDefaultValue(cameraValues.get(0));

      String currentValue = PreferenceManager
              .getDefaultSharedPreferences(getActivity())
              .getString(SettingsConstants.PREF_CAMERA_ID, cameraValues.get(0).toString());

      prefCameraId.setValue(currentValue);
      prefCameraId.setSummary(prefCameraId.getEntry());

    } catch (CameraAccessException e) {
      e.printStackTrace();
    }
  }
}
