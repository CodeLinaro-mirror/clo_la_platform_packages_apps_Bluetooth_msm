 /*
 * Copyright (c) 2013, The Linux Foundation. All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *        * Redistributions of source code must retain the above copyright
 *          notice, this list of conditions and the following disclaimer.
 *        * Redistributions in binary form must reproduce the above copyright
 *          notice, this list of conditions and the following disclaimer in the
 *          documentation and/or other materials provided with the distribution.
 *        * Neither the name of The Linux Foundation nor
 *          the names of its contributors may be used to endorse or promote
 *          products derived from this software without specific prior written
 *          permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NON-INFRINGEMENT ARE DISCLAIMED.    IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 * CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 * EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 * PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS;
 * OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR
 * OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF
 * ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package com.android.bluetooth.hogp;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import java.util.Timer;
import java.util.TimerTask;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Service;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothDevicePicker;
import android.bluetooth.IBluetoothGattProfile;
import android.bluetooth.IBluetoothPreferredDeviceListCallback;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.IBinder;
import android.os.ParcelUuid;
import android.os.RemoteException;
import android.util.Log;
import android.server.IHogpDevice;


public class BluetoothHogpManager extends Service {
    private static final String TAG = "BluetoothHogpManager";

    /* UUID */
    public static final String GAP_PROFILE_UUID                 = "0000180000001000800000805f9b34fb";
    public static final String GATT_PROFILE_UUID                 = "0000180100001000800000805f9b34fb";
    public static final String HID_SERVICE_UUID                 = "0000181200001000800000805f9b34fb";
    public static final String BATTERY_SERVICE_UUID             = "0000180f00001000800000805f9b34fb";
    public static final String DEVICE_INFORMATION_SERVICE_UUID     = "0000180a00001000800000805f9b34fb";
    public static final String SCAN_PARAMETERS_SERVICE_UUID     = "0000181300001000800000805f9b34fb";

    public static final int STATE_DISCONNECTED         = 0;
    public static final int STATE_CONNECTING         = 1;
    public static final int STATE_CONNECTED         = 2;
    public static final int STATE_CONNECTED2         = 3;
    public static final int STATE_DISCONNECTING     = 4;

    private BluetoothAdapter mAdapter;

    private static HashMap<BluetoothDevice, ArrayList<HogpGattService>> mMapAllServices = new HashMap<BluetoothDevice, ArrayList<HogpGattService>>();
    private static HashMap<BluetoothDevice, Integer> mMapStates = new HashMap<BluetoothDevice, Integer>();

    private Timer mTimer;


    /**
     * Class used for the client Binder.  Because we know this service always
     * runs in the same process as its clients, we don't need to deal with IPC.
     */
    public class LocalBinder extends Binder {
        public BluetoothHogpManager getService() {
            // Return this instance of LocalService so clients can call public methods
            return BluetoothHogpManager.this;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    //@TargetApi(Build.VERSION_CODES.JELLY_BEAN)
    @Override
    public void onCreate() {
        //setContentView(R.layout.activity_bluetooth_hogp);

        Log.d(TAG, "register msg handler");
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_GATT);
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);

        Log.d(TAG, "register msg receiver");
        registerReceiver(mReceiver, filter);

        mAdapter = BluetoothAdapter.getDefaultAdapter();

        Log.d(TAG, "onCreate()");
    }

    @Override    public void onDestroy() {
        super.onDestroy();
        // close all
        Set<BluetoothDevice> set=mMapAllServices.keySet();
        BluetoothDevice[] devices = (BluetoothDevice[])set.toArray();
        for(BluetoothDevice device: devices) {
            close(device);
        }

        unregisterReceiver(mReceiver);
    }
    private void close(BluetoothDevice device) {
        Log.d(TAG, "close()");

        // cancel the monitoring task
        if(mTimer != null) {
            mTimer.cancel();
            mTimer = null;
        }
        removeFromWhiteList(device);

        ArrayList<HogpGattService> serviceList = mMapAllServices.get(device);
        if(serviceList != null) {
            for(HogpGattService service : serviceList) {
                try {
                    service.close();
                }catch(Exception e) {}
            }
        }

        mMapAllServices.remove(device);

        // we will wait to report DISCONNECTED until the ALC connection with remote devices terminates.
        // Pre-condition for that: only HID profile exists on that device.
    }

    private void notifyConnected(BluetoothDevice device) {
        Log.d(TAG, "notifyConnected(): " + device.getAddress());

        setState(device,  STATE_CONNECTED);

        Intent intent = new Intent(ACTION_STATE_CHANGED);
        intent.putExtra(BluetoothDevice.EXTRA_DEVICE, device);
        intent.putExtra("CONNECTED", true);

        sendBroadcast(intent);
    }

    private void notifyDisconnected(BluetoothDevice device) {
        Log.d(TAG, "notifyDisconnected(): " + device.getAddress());

        mMapStates.remove(device);

        Intent intent = new Intent(ACTION_STATE_CHANGED);
        intent.putExtra(BluetoothDevice.EXTRA_DEVICE, device);
        intent.putExtra("CONNECTED", false);

        sendBroadcast(intent);
    }

    private boolean discoverService(BluetoothDevice device, String uuidString) {
        ParcelUuid parcelUuid;

        // discover HID service. 1 or more instances
        parcelUuid = Utils.convertStrToParcelUUID(uuidString);

        Log.d(TAG, "Discover service: " + uuidString);
        return device.getGattServices(parcelUuid.getUuid());
    }


    private void checkServices(BluetoothDevice device, ParcelUuid serviceUuid, String[] objectPathArray, int result) {

        // May need to check the value of "result"
        // actually the result is always 1. So we have to pretend this is normal....

        Log.d(TAG, "Service UUID: " + serviceUuid);

        if (Utils.convertStrToParcelUUID(HID_SERVICE_UUID).equals(serviceUuid)) {
            Log.d(TAG, "HID_SERVICE_UUID");

            for(String objPath :  Arrays.asList(objectPathArray)) {
                BluetoothHidService service = new BluetoothHidService(device, serviceUuid, objPath, mListener);
                saveService(device,  service);
            }

            discoverService(device, BATTERY_SERVICE_UUID);
        } else if (Utils.convertStrToParcelUUID(BATTERY_SERVICE_UUID).equals(serviceUuid)) {
            Log.d(TAG, "BATTERY_SERVICE_UUID");

            for(String objPath :  Arrays.asList(objectPathArray)) {
                BluetoothBatteryService service = new BluetoothBatteryService(device, serviceUuid, objPath);
                saveService(device,  service);
            }

            discoverService(device, DEVICE_INFORMATION_SERVICE_UUID);
        } else if (Utils.convertStrToParcelUUID(DEVICE_INFORMATION_SERVICE_UUID).equals(serviceUuid)) {
            Log.d(TAG, "DEVICE_INFORMATION_SERVICE_UUID");

            BluetoothDeviceInformationService service = new BluetoothDeviceInformationService(device, serviceUuid, objectPathArray[0]);
            saveService(device,  service);

            discoverService(device, SCAN_PARAMETERS_SERVICE_UUID);
        } else if (Utils.convertStrToParcelUUID(SCAN_PARAMETERS_SERVICE_UUID).equals(serviceUuid)) {
            Log.d(TAG, "SCAN_PARAMETERS_SERVICE_UUID");

            // this service is optional
            if(objectPathArray != null) {
                BluetoothScanParametersService service = new BluetoothScanParametersService(device, serviceUuid, objectPathArray[0]);
                saveService(device,  service);
            }        }    }


    private int getState(BluetoothDevice device) {
        Integer obj = mMapStates.get(device);
        if(obj == null) {
            return STATE_DISCONNECTED;
        }

        return obj.intValue();
    }

    private void setState(BluetoothDevice device, int state) {
        mMapStates.put(device, Integer.valueOf(state));
    }

    private void reconnect(BluetoothDevice device) {
        ArrayList<HogpGattService> services = mMapAllServices.get(device);

        for(HogpGattService service: services) {
            if(service.needRecover())
                service.recover(device);
        }
    }

    private boolean addToWhiteList(BluetoothDevice device) {
        boolean result = false;

        if (device != null) {
            result = device.addToPreferredDeviceList(mPreferredDeviceListCallback);
            Log.d(TAG, "addToWhiteList: result = " + result);
        }

        return result;
    }

    private boolean connectToWhiteList(BluetoothDevice device) {
        boolean result = false;

        addToWhiteList(device);

        device.setLEConnectionParams(
                Constants.PROHIBIT_REMOTE_CHG,
                Constants.FILTER_POLICY_WHITE_LIST,
                Constants.SCAN_INTERVAL,
                Constants.SCAN_WINDOW,
                Constants.CONNECTION_INTERVAL_MIN, Constants.CONNECTION_INTERVAL_MAX,
                Constants.SLAVE_LATENCY,
                Constants.SUPERVISION_TIMEOUT,
                Constants.MIN_CE_LEN, Constants.MAX_CE_LEN,
                Constants.INFINITE_CONNECTION_ATTEMPT_TIMEOUT);

        if (mAdapter != null) {
            result = mAdapter.gattConnectToPreferredDeviceList(mPreferredDeviceListCallback);
            Log.d(TAG, "connectToWhiteList: result = " + result);
        }

        return result;
    }

    private boolean removeFromWhiteList(BluetoothDevice device) {
        boolean result = false;

        if (device != null) {
            result = device.removeFromPreferredDeviceList(mPreferredDeviceListCallback);
            Log.d(TAG, "removeFromWhiteList: result = " + result);
        }

        return result;
    }

    private void saveService(BluetoothDevice device, HogpGattService service) {
        ArrayList<HogpGattService> serviceList = mMapAllServices.get(device);
        if(serviceList == null) {
            Log.e(TAG, "we are never expecting to be here! Somethign wrong?");
            return;
        }

        serviceList.add(service);
    }

    private final IBluetoothPreferredDeviceListCallback.Stub mPreferredDeviceListCallback = new IBluetoothPreferredDeviceListCallback.Stub() {
        public void onAddDeviceToPreferredList(int result) {
            if (result == 0) {
                Log.d(TAG, "callback onAddDeviceToPreferredList : success");
            } else {
                Log.d(TAG, "callback onAddDeviceToPreferredList : failed");
            }
        }

        public void onRemoveDeviceFromPreferredList(int result) {
            Log.d(TAG, "callback onRemoveDeviceFromPreferredList : result = " + result);
        }

        public void onClearPreferredDeviceList(int result) {
            Log.d(TAG, "callback onClearPreferredDeviceList : result = " + result);
        }

        public void onGattConnectToPreferredDeviceList(int result) {
            Log.d(TAG, "callback onGattConnectToPreferredDeviceList : result = " + result);
        }

        public void onGattCancelConnectToPreferredDeviceList(int result) {
            Log.d(TAG, "callback onGattCancelConnectToPreferredDeviceList : result = " + result);
        }

        public void onGattAutoConnect(int result){
            Log.d(TAG, "callback onGattAutoConnect : result = " + result);
        }

        public void onGattAutoConnectCancel(int result){
            Log.d(TAG, "callback onGattAutoConnectCancel : result = " + result);
        }

    };


    final String ACTION_STATE_CHANGED = "android.bluetooth.hogp.profile.action.low.CONNECTION_STATE_CHANGED";

    private final IHogpDevice.Stub mBinder = new IHogpDevice.Stub() {
        public boolean connect(BluetoothDevice device) {
            ArrayList<HogpGattService> a = new ArrayList<HogpGattService>();
            mMapAllServices.put(device, a);

            setState(device, STATE_CONNECTING);

            device.setLEConnectionParams(
                    Constants.PROHIBIT_REMOTE_CHG,
                    Constants.FILTER_POLICY_ALL,
                    Constants.SCAN_INTERVAL,
                    Constants.SCAN_WINDOW,
                    Constants.CONNECTION_INTERVAL_MIN, Constants.CONNECTION_INTERVAL_MAX,
                    Constants.SLAVE_LATENCY,
                    Constants.SUPERVISION_TIMEOUT,
                    Constants.MIN_CE_LEN, Constants.MAX_CE_LEN,
                    Constants.INFINITE_CONNECTION_ATTEMPT_TIMEOUT);

            //device.updateLEConnectionParams(Constants.PROHIBIT_REMOTE_CHG,
            //        Constants.CONNECTION_INTERVAL_MIN, Constants.CONNECTION_INTERVAL_MAX,
            //        Constants.SLAVE_LATENCY,
            //        Constants.SUPERVISION_TIMEOUT);

            discoverService(device, HID_SERVICE_UUID);

            return true;
        }

        public boolean disconnect(BluetoothDevice device) {
            setState(device, STATE_DISCONNECTING);

            close(device);

            return true;
        }
    };


    private HogpConnectionListener mListener = new HogpConnectionListener() {
        public void onConnected(BluetoothDevice device) {
            // cancel the monitoring task
            if(mTimer != null) {
                mTimer.cancel();
                mTimer = null;
            }

            notifyConnected(device);
        }

        public void onDisconnected(BluetoothDevice device) {
            close(device);
            notifyDisconnected(device);
        }
    };

    BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {

            String action = intent.getAction();
            Log.d(TAG, "Received " + action);

            if (action.equals(BluetoothDevice.ACTION_GATT)) {
                int result = intent.getIntExtra(BluetoothDevice.EXTRA_GATT_RESULT, BluetoothDevice.GATT_RESULT_FAIL);
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                Log.d(TAG, "Remote Device: " + device.getAddress() + ", result: " + result);

                ParcelUuid uuid = (ParcelUuid) intent.getExtra(BluetoothDevice.EXTRA_UUID);
                Log.d(TAG, "UUID: " + uuid);

                String[] objectPathArray = (String[]) intent.getExtra(BluetoothDevice.EXTRA_GATT);

                checkServices(device, uuid, objectPathArray, result);
            } else if (action.equals(BluetoothDevice.ACTION_ACL_DISCONNECTED)) {
                Log.d(TAG, "Received ACTION_ACL_DISCONNECTED intent");

                // once the connection terminates, we need to add the device into white list so that
                // the HID device can initiate the connection if there is notification. Per the spec, we also need
                // to send one connection command to the controller.
                BluetoothDevice device = (BluetoothDevice)intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int state = getState(device);
                switch(state) {
                case STATE_CONNECTING:
                    close(device);
                    notifyDisconnected(device);
                    break;
                case STATE_CONNECTED:
                    connectToWhiteList(device);
                    setState(device, STATE_CONNECTED2);
                    break;
                case STATE_DISCONNECTING:
                    notifyDisconnected(device);
                    break;
                default:
                    break;
                }
            } else if (action.equals(BluetoothDevice.ACTION_ACL_CONNECTED)) {
                Log.d(TAG, "Received ACTION_ACL_CONNECTED intent");
                BluetoothDevice device = (BluetoothDevice)intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int state = getState(device);
                if(state == STATE_CONNECTED2) {
                    setState(device, STATE_CONNECTED);
                    removeFromWhiteList(device);
                    reconnect(device);
                } else if(state == STATE_CONNECTING) {
                    // update LE parameters to use fast connection
                    device.updateLEConnectionParams(Constants.PROHIBIT_REMOTE_CHG,
                        Constants.CONNECTION_INTERVAL_MIN, Constants.CONNECTION_INTERVAL_MAX,
                        Constants.SLAVE_LATENCY,
                        Constants.SUPERVISION_TIMEOUT);
                }

           }
     }
};

    class CheckConnectionTask extends TimerTask {
        public CheckConnectionTask(BluetoothDevice device) {
            mDevice = device;
        }

        public void run() {
            // If we have not set it up successfully, close it
            int state = getState(mDevice);
            if(state != STATE_CONNECTED && state != STATE_CONNECTED2) {
                Log.d(TAG, "Timer expires!");
                //mAdapter.gattCancelConnectToPreferredDeviceList(mPreferredDeviceListCallback);
                close(mDevice);
                notifyDisconnected(mDevice);
            }
        }

        private BluetoothDevice mDevice;
    };
}

