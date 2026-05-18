package ru.pilotguru.recorder;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.graphics.Color;
import android.support.annotation.NonNull;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Set;
import java.util.UUID;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import static ru.pilotguru.recorder.SettingsConstants.PREF_FRONT_OBSTACLE_THRESHOLD_CM;

public class ExternalBluetoothSensorReceiver {
    private static final String TAG = "EXT_BT_SENSOR";
    private static final String DEVICE_NAME = "SenseCV_ESP32";

    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final Activity activity;
    private final SensorDataSaver sensorDataSaver;
    private final TextView textViewEsp32Status;
    private final TextView textViewExternalButton;

    private final TextView textViewFrontDistance;
    private final TextView textViewFrontObstacleAlert;

    private BluetoothSocket socket;
    private Thread receiverThread;
    private boolean isRunning = false;

    public ExternalBluetoothSensorReceiver(
            @NonNull Activity activity,
            @NonNull SensorDataSaver sensorDataSaver,
            @NonNull TextView textViewEsp32Status,
            @NonNull TextView textViewExternalButton,
            @NonNull TextView textViewFrontDistance,
            @NonNull TextView textViewFrontObstacleAlert) {

        this.activity = activity;
        this.sensorDataSaver = sensorDataSaver;
        this.textViewEsp32Status = textViewEsp32Status;
        this.textViewExternalButton = textViewExternalButton;
        this.textViewFrontDistance = textViewFrontDistance;
        this.textViewFrontObstacleAlert = textViewFrontObstacleAlert;
    }

    public void start() {
        if (isRunning) {
            return;
        }

        isRunning = true;
        setEsp32Status(false);

        receiverThread = new Thread(new Runnable() {
            @Override
            public void run() {
                connectAndRead();
            }
        });

        receiverThread.start();
    }

    public void stop() {
        isRunning = false;
        setEsp32Status(false);

        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException e) {
            Log.e(TAG, "Erro ao fechar conexão Bluetooth", e);
        }
    }

    private void connectAndRead() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();

        if (adapter == null) {
            Log.e(TAG, "Bluetooth não disponível neste aparelho");
            setEsp32Status(false);
            return;
        }

        BluetoothDevice device = findPairedDevice(adapter);

        if (device == null) {
            Log.e(TAG, "ESP32 não encontrado. Faça o pareamento com SenseCV_ESP32 primeiro.");
            setEsp32Status(false);
            return;
        }

        try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
            adapter.cancelDiscovery();
            socket.connect();

            Log.d(TAG, "Conectado ao ESP32");
            setEsp32Status(true);

            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(socket.getInputStream()));

            String line;

            while (isRunning && (line = reader.readLine()) != null) {
                line = line.trim();

                Log.d(TAG, "Recebido do ESP32: " + line);

                try {
                    String[] parts = line.split(";");

                    if (parts.length == 4) {
                        int buttonValue = Integer.parseInt(parts[0]);
                        double distanceFrontCm = Double.parseDouble(parts[1]);
                        double distanceLeftCm = Double.parseDouble(parts[2]);
                        double distanceRightCm = Double.parseDouble(parts[3]);

                        sensorDataSaver.writeExternalSensorValues(
                                buttonValue,
                                distanceFrontCm,
                                distanceLeftCm,
                                distanceRightCm
                        );

                        setExternalButtonValue(buttonValue);
                        updateFrontDistanceAlert(distanceFrontCm);

                    } else {
                        Log.e(TAG, "Formato inválido recebido do ESP32: " + line);
                    }

                } catch (NumberFormatException e) {
                    Log.e(TAG, "Valor inválido recebido do ESP32: " + line);
                }
            }

        } catch (IOException e) {
            Log.e(TAG, "Erro na conexão Bluetooth com ESP32", e);
            setEsp32Status(false);
        }
    }

    private void setEsp32Status(final boolean connected) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (connected) {
                    textViewEsp32Status.setText("ESP32: ON");
                    textViewEsp32Status.setTextColor(Color.GREEN);
                    textViewExternalButton.setVisibility(View.VISIBLE);
                } else {
                    textViewEsp32Status.setText("ESP32: OFF");
                    textViewEsp32Status.setTextColor(Color.RED);
                    textViewExternalButton.setVisibility(View.GONE);
                    textViewExternalButton.setText("Obstacle: 0");
                    textViewFrontDistance.setVisibility(View.GONE);
                    textViewFrontObstacleAlert.setVisibility(View.GONE);
                    textViewFrontDistance.setText("Front: -- cm");
                }
            }
        });
    }

    private void setExternalButtonValue(final int buttonValue) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                textViewExternalButton.setText("Obstacle: " + buttonValue);
            }
        });
    }

    private void updateFrontDistanceAlert(final double distanceFrontCm) {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                double thresholdCm = getFrontObstacleThresholdCm();

                if (distanceFrontCm < 0) {
                    textViewFrontDistance.setText("Front: no reading");
                    textViewFrontDistance.setVisibility(View.VISIBLE);
                    textViewFrontObstacleAlert.setVisibility(View.GONE);
                    return;
                }

                textViewFrontDistance.setText(
                        String.format(java.util.Locale.US, "Front: %.0f cm", distanceFrontCm)
                );

                textViewFrontDistance.setVisibility(View.VISIBLE);

                if (distanceFrontCm <= thresholdCm) {
                    textViewFrontObstacleAlert.setVisibility(View.VISIBLE);
                } else {
                    textViewFrontObstacleAlert.setVisibility(View.GONE);
                }
            }
        });
    }

    private double getFrontObstacleThresholdCm() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);

        String value = prefs.getString(PREF_FRONT_OBSTACLE_THRESHOLD_CM, "150");

        try {
            double threshold = Double.parseDouble(value);

            if (threshold <= 0) {
                return 150.0;
            }

            return threshold;

        } catch (NumberFormatException e) {
            return 150.0;
        }
    }

    private BluetoothDevice findPairedDevice(BluetoothAdapter adapter) {
        Set<BluetoothDevice> pairedDevices = adapter.getBondedDevices();

        for (BluetoothDevice device : pairedDevices) {
            if (DEVICE_NAME.equals(device.getName())) {
                return device;
            }
        }

        return null;
    }
}