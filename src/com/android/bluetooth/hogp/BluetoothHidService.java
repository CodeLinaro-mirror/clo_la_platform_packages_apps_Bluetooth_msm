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
import java.util.Timer;
import java.util.TimerTask;
import java.util.UUID;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.IBluetoothGattProfile;

import android.os.ParcelUuid;
import android.os.RemoteException;
import android.util.Log;

public class BluetoothHidService implements HogpGattService {
    private static final String TAG = "BluetoothHidService";
    private static final boolean BootModeSelected = false;    /* UUID */
    public static final String HID_SERVICE_UUID = "0000181200001000800000805f9b34fb";

    public static final String HID_REPORT_UUID = "00002a4d00001000800000805f9b34fb";
    public static final String HID_INFORMATION_UUID = "00002a4a00001000800000805f9b34fb";
    public static final String HID_PROTOCOL_MODE_UUID = "00002a4e00001000800000805f9b34fb";
    public static final String HID_CONTROL_POINT_UUID = "00002a4c00001000800000805f9b34fb";
    public static final String HID_REPORT_MAP_UUID = "00002a4b00001000800000805f9b34fb";
    public static final String HID_BOOT_KEYBOARD_INPUT_UUID = "00002a2200001000800000805f9b34fb";
    public static final String HID_BOOT_KEYBOARD_OUTPUT_UUID = "00002a3200001000800000805f9b34fb";
    public static final String HID_BOOT_MOUSE_INPUT_UUID = "00002a3200001000800000805f9b34fb";//TBD
    private final int REPORT_TYPE_INPUT     = 1;
    private final int REPORT_TYPE_OUTPUT    = 2;
    private final int REPORT_TYPE_FEATURE   = 3;
    /* HIDP protocol header parameters */
    private static final int HIDP_PROTO_BOOT = 0x00;
    private static final int HIDP_PROTO_REPORT = 0x01;


    private BluetoothDevice mDevice = null;
    private HogpConnectionListener mListener = null;
    private byte[] mReportMap;
    private UhidDevice2 mUhidDevice;
    private BluetoothGattService mGattService;
    private ParcelUuid mServiceUuid;
    private String mServiceObjPath;
    private ArrayList<String> mReportObjPathes;
    private boolean mRemoteWake;
    private boolean mNormallyConnectable;
    private boolean mEnabled;
    public BluetoothHidService(BluetoothDevice device,
                                  ParcelUuid uuid, String objPath, HogpConnectionListener listener) {
        mDevice = device;
        mServiceUuid = uuid;
        mServiceObjPath = objPath;
        mListener = listener;
        mReportObjPathes = new ArrayList<String>();
        mGattService = new BluetoothGattService(mDevice, uuid, objPath, mHidGattCallback);
        //always discover characteristics. This does not work.
        //mGattService.discoverCharacteristics();
        mEnabled = false;

        // let's delay the real start, waitting for report reference.
        new MonitorThread().start();
    }

    public synchronized void recover(BluetoothDevice device) {
        /*device.setLEConnectionParams(PROHIBIT_REMOTE_CHG, FILTER_POLICY,
                AGRESSIVE_SCAN_INTERVAL, AGRESSIVE_SCAN_WINDOW,
                CONNECTION_INTERVAL_MIN, CONNECTION_INTERVAL_MAX,
                LATENCY,
                SUPERVISION_TIMEOUT,
                MIN_CE_LEN, MAX_CE_LEN, CONNECTION_ATTEMPT_TIMEOUT);
        */
        // to check if this is the optimized parameters, though they do work.
        /*boolean result = mGattService.gattConnect(Constants.PROHIBIT_REMOTE_CHG,
                Constants.FILTER_POLICY_WHITE_LIST,
                Constants.SCAN_INTERVAL,
                Constants.SCAN_WINDOW,
                Constants.CONNECTION_INTERVAL_MIN, Constants.CONNECTION_INTERVAL_MAX,
                Constants.SLAVE_LATENCY,
                Constants.SUPERVISION_TIMEOUT,
                Constants.MIN_CE_LEN, Constants.MAX_CE_LEN,
                Constants.INFINITE_CONNECTION_ATTEMPT_TIMEOUT);
                Log.d(TAG, "gattConnect result: " + result);
        */
        // we need to set up the client configuration.
        // Otherwise, it will fail with Smart Remote 2.
        // Per spec, once the configuration is enabled, it should always be there, no matter link loss or termination.
        setHidReportEnabled(true);
    }

    public synchronized void close() {
        if ((mDevice != null)) {
            Log.d(TAG, "close HID gattService");
            try {
                // disable notification on remote device
                if(mEnabled) {
                    setHidReportEnabled(false);
                    mEnabled = false;
                }
                else {
                    //mGattService.gattConnectCancel();
                }
                mGattService.deregisterWatcher();
                mGattService.close();
                mDevice = null;
            } catch (Exception e) {
                // TODO Auto-generated catch block
                e.printStackTrace();
            }
        }
        if(mUhidDevice != null) {
            mUhidDevice.close();
            mUhidDevice = null;
        }
    }

    public boolean needRecover() {
        return true;
    }

    private synchronized void checkCharacteristics(ParcelUuid srvUUID) throws RemoteException {
        Log.d(TAG, "checkCharacteristics");
        String[] charObjPathArray = mGattService.getCharacteristics();
        ParcelUuid[] uuids = mGattService.getCharacteristicUuids();
        if (charObjPathArray == null) {
            Log.d(TAG, "BlueZ object path array is null!");
            return;
        }

        Log.d (TAG, "UUID count : " + charObjPathArray.length);
        for(int i = 0; i< charObjPathArray.length; i++) {
            Log.d (TAG, "UUID: " + uuids[i]);
        }

        mReportObjPathes.clear();
        for(String objPath : Arrays.asList(charObjPathArray)) {
            ParcelUuid parcelUUID = mGattService.getCharacteristicUuid(objPath);
            if (parcelUUID == null) continue;
            String description = mGattService.getCharacteristicDescription(objPath);
            Log.d(TAG, "Characteristic Description : " + description);

            if (Utils.convertStrToParcelUUID(HID_REPORT_UUID).equals(parcelUUID)) {
                mReportObjPathes.add(objPath);
                showProperty(objPath);
            } else if(Utils.convertStrToParcelUUID(HID_REPORT_MAP_UUID).equals(parcelUUID)) {
                Log.d(TAG, "HID_REPORT_MAP_UUID : ");
                storeReportMap(objPath);
            } else if(Utils.convertStrToParcelUUID(HID_INFORMATION_UUID).equals(parcelUUID)) {
                Log.d(TAG, "HID_REPORT_MAP_UUID : ");
                getHidInformation(objPath);
            }
        }
    }

    private void getHidInformation(String objPath) {
        byte[] value = mGattService.readCharacteristicRaw(objPath);
        if(value == null) {
            Log.d(TAG, "Information is null");
            return;
        }
        byte[] information = Utils.convertAsciiStrToByteArray(value);
        Log.d(TAG, "HID Information: " + information.length);
        int flags = information[3];
        mRemoteWake = ((flags & 0x01) == 0x01);
        mNormallyConnectable = ((flags & 0x02) == 0x02);
        Log.d(TAG, "RemoteWake: " + mRemoteWake + ", Normally connectable: " + mNormallyConnectable);
    }

    private void setHidReportEnabled(boolean enabled) {
        Log.d(TAG, "setHidReportEnabled: " + enabled);
        int config = (enabled)?0x0100 : 0x0000;
        Boolean result;
        // should only do this for input reports. To change...
        for(String objPath: mReportObjPathes) {
            if (objPath == null) {
                Log.e(TAG, "Object is null objPath : " + objPath);
                continue;
            }

            Log.d(TAG, "Set Client Characteristic Configuration with uuid : " + Utils.convertStrToParcelUUID(HID_REPORT_UUID)
                  + " and objPath : " + objPath );
            try {
                result = mGattService.setCharacteristicClientConf(objPath, config);
                Log.d(TAG, "gattService.setCharacteristicClientConf : " + result);
            } catch (Exception e) {
                result = false;
                e.printStackTrace();
            }
        }
    }

    private String readCharacteristic(String objPath, ParcelUuid charUUID) {
        Log.d(TAG, "Reading characterisitcs with uuid : " + charUUID
              + " and objPath : " + objPath);
        byte[] rawValue = mGattService.readCharacteristicRaw(objPath);
        Log.d(TAG, "Raw characteristic byte arr length : " + rawValue.length);
        String value = new String(rawValue);
        Log.d(TAG, "String characteristic value : " + value);
        return value;
    }

    private void processReport(String objPath, String report)
    {   int handle = getReportReference(objPath);
        int type = (handle >> 8) & 0xFF;
        int id = handle & 0xFF;
        byte[] value = Utils.convertAsciiStrToByteArray(report.getBytes());
        Log.d(TAG, "type=" + type + ", id=" + id);
        mUhidDevice.onReport(id, value);
    }

    private void showProperty(String objPath) {
        int handle = getReportReference(objPath);
        int type = (handle >> 8) & 0xFF;
        int id = handle & 0xFF;
        Log.d(TAG, "property: type=" + type +", id=" + id);
    }
    private int getReportReference(String path) {
        String repRef =    mGattService.getCharacteristicReportRef(path);
        if(repRef == null) {
            return 0;
        }

        int refVal;

        try {
            refVal = Integer.parseInt(repRef);
        }catch(NumberFormatException e) {
            return 0;        };

        Log.d(TAG, "getReportReference: refVal=" + refVal + ", path=" + path);
        return refVal;
    }

    public void storeReportMap(String objPath) {
        Log.d(TAG, "getReportMap");
        byte[] rawValue = mGattService.readCharacteristicRaw(objPath);
        if(rawValue == null) {
            Log.d(TAG, "report map is NULL");
            return;
        }
        // the raw value is expressed in format like BCD
        // example: 0x05 will be encoded as 0x30 0x35 // '05'
        // Very strange. Anyway, we need to decode it
        mReportMap = Utils.convertAsciiStrToByteArray(rawValue);
    }

    private final IBluetoothGattProfile.Stub mHidGattCallback = new IBluetoothGattProfile.Stub() {
        @Override
        public void onDiscoverCharacteristicsResult(String path, boolean result) {
            Log.d(TAG, "callback onDiscoverCharacteristicsResult : path = " + path + ", result = " + result);
            ParcelUuid srvUUID = mGattService.getServiceUuid();
            if (result) {
                Log.d(TAG, "gattService.getServiceUuid() ======= "
                        + srvUUID.toString());
                try {
                    mGattService.registerWatcher();
                    checkCharacteristics(srvUUID);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            } else {
                Log.e(TAG, "Discover characterisitcs failed ");
                mListener.onDisconnected(mDevice);
            }
        }

        @Override
        public void onSetCharacteristicValueResult(String path, boolean result) {
            ParcelUuid uuid = mGattService.getCharacteristicUuid(path);

            Log.d(TAG, "callback onSetCharacteristicValueResult : path = " + path + ", result = " + result);

        }

        @Override
        public void onSetCharacteristicCliConfResult(String path, boolean result) {
            ParcelUuid uuid = mGattService.getCharacteristicUuid(path);
            Log.d(TAG, "callback onSetCharacteristicCliConfResult : path = " + path + ", result = " + result);
            if(result && !mEnabled) {
                mUhidDevice = new UhidDevice2(mDeviceListener);
                mUhidDevice.open(mReportMap);
                mEnabled = true;
                mListener.onConnected(mDevice);
            }
        }

        @Override
        public void onValueChanged(String path, String value) {
            ParcelUuid uuid = mGattService.getCharacteristicUuid(path);
            //Log.d(TAG, "callback onValueChanged, uuid: " + uuid.toString() + " value : " + value);
            if (Utils.convertStrToParcelUUID(HID_REPORT_UUID).toString().equals(uuid.toString())) {
                processReport(path, value);
            }
        }

        @Override
        public void onUpdateCharacteristicValueResult(String objPath, boolean arg1) {
            Log.d(TAG, "callback onUpdateCharacteristicValueResult: ");
            Log.d(TAG, "arg0 : " + objPath);
            Log.d(TAG, "arg1 : " + arg1);
            ParcelUuid uuid = mGattService.getCharacteristicUuid(objPath);
            Log.d(TAG, "uuid : " + uuid);
            if (arg1) {
                if (Utils.convertStrToParcelUUID(HID_REPORT_UUID).toString().equals(uuid.toString())) {
                    Log.d(TAG, "HID Report");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else if (Utils.convertStrToParcelUUID(HID_INFORMATION_UUID).toString()
                           .equals(uuid.toString())) {
                    Log.d(TAG, "read characteristic: HID_INFORMATION_UUID");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else if (Utils.convertStrToParcelUUID(HID_PROTOCOL_MODE_UUID).toString()
                           .equals(uuid.toString())) {
                    Log.d(TAG, "read characteristic: HID_PROTOCOL_MODE_UUID");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else if (Utils.convertStrToParcelUUID(HID_CONTROL_POINT_UUID)
                            .toString().equals(uuid.toString())) {
                    Log.d(TAG, "read characteristic: HID_CONTROL_POINT_UUID");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else if (Utils.convertStrToParcelUUID(HID_REPORT_MAP_UUID)
                            .toString().equals(uuid.toString())) {
                    Log.d(TAG, "read characteristic: HID_REPORT_MAP_UUID");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else if (Utils.convertStrToParcelUUID(HID_BOOT_KEYBOARD_INPUT_UUID)
                            .toString().equals(uuid.toString())) {
                    Log.d(TAG, "read characteristic: HID_BOOT_KEYBOARD_INPUT_UUID");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else if (Utils.convertStrToParcelUUID(HID_BOOT_KEYBOARD_OUTPUT_UUID)
                            .toString().equals(uuid.toString())) {
                    Log.d(TAG, "read characteristic: HID_BOOT_KEYBOARD_OUTPUT_UUID");
                    String value = readCharacteristic(objPath, uuid);
                    Log.d(TAG, "value = " + value);
                } else {
                    Log.d(TAG, "Character cannot be updated");
                }
            } else {
                Log.e(TAG, "onUpdateCharacteristicValueResult : " + arg1);
            }
        }
    };

    private UhidDeviceListener mDeviceListener = new UhidDeviceListener() {
             public void onOutputReport(byte[] data) {
                for(String path: mReportObjPathes) {
                    int ref = getReportReference(path);
                    int type = (ref >> 8) & 0xFF;
                    if(type == REPORT_TYPE_OUTPUT) {
                        try {
                            mGattService.writeCharacteristicRaw(path, data, false);
                        }catch(Exception e) {
                            Log.d(TAG, e.toString());
                        }
                        break;
                    }
                }
            }
            public void onFeatureReport(byte[] data) {
            }
    };

    class MonitorThread extends Thread {
        @Override
        public void run() {
            while(mDevice != null) {
                try {
                    Thread.sleep(1000);
                }catch(InterruptedException e) {}

                if(checkState()) {
                   setHidReportEnabled(true);
                    return;
                }

                if(mGattService.isDiscoveryDone()) {
                    mGattService.discoverCharacteristics();
                }
            }
        };
    }

    // If we already got all necessary information, it will return true; oterwise, false
    private synchronized boolean checkState() {
        // check if any report reference we already received
        int count = 0;

        if(mReportObjPathes == null)
            return false;

        if(mReportMap == null)
            return false;

        for(String path: mReportObjPathes) {
            if(getReportReference(path) != 0) {
                count++;
                break;
            }
         }
         // if report reference has not been ready, discover another time.
         // This is mainly the case for that phone just rebooted
         // Shall we set one limit to this repeat to avoid infinite loop? To do...
         return (count > 0);
    }
}

