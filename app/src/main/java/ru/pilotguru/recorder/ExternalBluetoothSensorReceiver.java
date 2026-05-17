package ru.pilotguru.recorder;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.support.annotation.NonNull;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Set;
import java.util.UUID;

public class ExternalBluetoothSensorReceiver {
    private static final String TAG = "EXT_BT_SENSOR";
    private static final String DEVICE_NAME = "SenseCV_ESP32";

    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final SensorDataSaver sensorDataSaver;

    private BluetoothSocket socket;
    private Thread receiverThread;
    private boolean isRunning = false;

    public ExternalBluetoothSensorReceiver(@NonNull SensorDataSaver sensorDataSaver) {
        this.sensorDataSaver = sensorDataSaver;
    }

    public void start() {
        if (isRunning) {
            return;
        }

        isRunning = true;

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
            return;
        }

        BluetoothDevice device = findPairedDevice(adapter);

        if (device == null) {
            Log.e(TAG, "ESP32 não encontrado. Faça o pareamento com SenseCV_ESP32 primeiro.");
            return;
        }

        try {
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
            adapter.cancelDiscovery();
            socket.connect();

            Log.d(TAG, "Conectado ao ESP32");

            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(socket.getInputStream()));

            String line;

            while (isRunning && (line = reader.readLine()) != null) {
                line = line.trim();

                Log.d(TAG, "Recebido do ESP32: " + line);

                try {
                    int buttonValue = Integer.parseInt(line);

                    sensorDataSaver.writeExternalButtonValue(buttonValue);

                } catch (NumberFormatException e) {
                    Log.e(TAG, "Valor inválido recebido do ESP32: " + line);
                }
            }

        } catch (IOException e) {
            Log.e(TAG, "Erro na conexão Bluetooth com ESP32", e);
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