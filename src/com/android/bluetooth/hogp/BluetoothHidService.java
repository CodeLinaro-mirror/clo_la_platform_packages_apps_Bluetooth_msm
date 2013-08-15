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

import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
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

    private final int MSG_CHARS_DISCOVERED         = 0;
    private final int MSG_CHAR_VALUE_CHANGED     = 1;

    private final String DATA_NAME_PATH     = "path";
    private final String DATA_NAME_VALUE     = "value";

    private BluetoothDevice mDevice = null;
    private HogpServiceListener mListener = null;
    private byte[] mReportMap;
    private UhidDevice2 mUhidDevice;
    private BluetoothGattService mGattService;
    private ParcelUuid mServiceUuid;
    private String mServiceObjPath;
    private ArrayList<String> mReportObjPathes;
    private boolean mRemoteWake;
    private boolean mNormallyConnectable;
    private boolean mEnabled;
    private HashMap<String, Integer> mRefCache = new HashMap<String, Integer>();
    public BluetoothHidService(BluetoothDevice device, ParcelUuid uuid,
           String objPath, HogpServiceListener listener) {
        mDevice = device;
        mServiceUuid = uuid;
        mServiceObjPath = objPath;
        mListener = listener;
        mReportObjPathes = new ArrayList<String>();
        mRefCache = new HashMap<String, Integer>();
        discoverChars();
    }

   private void discoverChars() {
        try {
         mGattService = new BluetoothGattService(mDevice, mServiceUuid, mServiceObjPath, mHidGattCallback);
         mEnabled = false;
        }catch(Exception e) {
            e.printStackTrace();
        }

        // let's delay the real start, waitting for report reference.
        new MonitorThread().start();
    }

    public synchronized void recover(BluetoothDevice device) {
        // we need to set up the client configuration.
        // Otherwise, it will fail with Smart Remote 2.
        // Per spec, once the configuration is enabled, it should always be there, no matter link loss or termination.
        setHidReportEnabled(true);
    }

    public synchronized void close() {
        if ((mDevice != null)) {
            try {
                mGattService.deregisterWatcher();
            } catch (Exception e) {
                // TODO Auto-generated catch block
                e.printStackTrace();
            }

         try {
                mGattService.close();
            } catch (Exception e) {
                // TODO Auto-generated catch block
                e.printStackTrace();
            }

         mDevice = null;
         //mGattService = null;
        }
        if(mUhidDevice != null) {
            mUhidDevice.close();
            mUhidDevice = null;
        }
    }

    public boolean needRecover() {
        return true;
    }

    private void checkCharacteristics(ParcelUuid srvUUID) throws RemoteException {
        String[] charObjPathArray = mGattService.getCharacteristics();
        ParcelUuid[] uuids = mGattService.getCharacteristicUuids();
        if (charObjPathArray == null)
            return;

        for(int i = 0; i< charObjPathArray.length; i++) {
        }

        mReportObjPathes.clear();
        for(String objPath : Arrays.asList(charObjPathArray)) {
            ParcelUuid parcelUUID = mGattService.getCharacteristicUuid(objPath);
            if (parcelUUID == null) continue;
            String description = mGattService.getCharacteristicDescription(objPath);

            if (Utils.convertStrToParcelUUID(HID_REPORT_UUID).equals(parcelUUID)) {
                mReportObjPathes.add(objPath);
            } else if(Utils.convertStrToParcelUUID(HID_REPORT_MAP_UUID).equals(parcelUUID)) {
                storeReportMap(objPath);
            } else if(Utils.convertStrToParcelUUID(HID_INFORMATION_UUID).equals(parcelUUID)) {
                getHidInformation(objPath);
            }
        }
    }

    private void getHidInformation(String objPath) {
        byte[] value = mGattService.readCharacteristicRaw(objPath);
        if(value == null) {
            Log.e(TAG, "Information is null");
            return;
        }
        byte[] information = Utils.convertAsciiStrToByteArray(value);
        int flags = information[3];
        mRemoteWake = ((flags & 0x01) == 0x01);
        mNormallyConnectable = ((flags & 0x02) == 0x02);
    }

    private synchronized void setHidReportEnabled(boolean enabled) {
        int config = (enabled)?0x0100 : 0x0000;
        Boolean result;
        // should only do this for input reports. To change...
        for(String objPath: mReportObjPathes) {
            if (objPath == null) {
                Log.e(TAG, "Object is null objPath : " + objPath);
                continue;
            }

            int handle = getReportRefFromCache(objPath);
            int type = (handle >> 8) & 0xFF;
            int id = handle & 0xFF;
            if(type == REPORT_TYPE_INPUT) {
            // configure them to be notified
               try {
                    result = mGattService.setCharacteristicClientConf(objPath, config);
                    Log.d(TAG, "configure notified : " + result);
                   } catch (Exception e) {
                       result = false;
                       e.printStackTrace();
                   }
            }
        }
    }

    private String readCharacteristic(String objPath, ParcelUuid charUUID) {
        byte[] rawValue = mGattService.readCharacteristicRaw(objPath);
        String value = new String(rawValue);
        return value;
    }

    private void processReport(String objPath, String report)
    {
        // Somtimes we always get 0 even it may have succeeded before by calling getReportReference()
        // So we just get it from cache
        int handle = getReportRefFromCache(objPath);
        int type = (handle >> 8) & 0xFF;
        int id = handle & 0xFF;
        byte[] value = Utils.convertAsciiStrToByteArray(report.getBytes());
        Log.d(TAG, "type=" + type + ", id=" + id);
        if(mUhidDevice == null) {
           return;
        }
        if(type == REPORT_TYPE_INPUT)
            mUhidDevice.onReport(REPORT_TYPE_INPUT, id, value);
    }

    private void showProperty(String objPath) {
        int handle = getReportRefFromCache(objPath);
        int type = (handle >> 8) & 0xFF;
        int id = handle & 0xFF;
    }

    private void putReportRefToChache(String path, int ref) {
        mRefCache.put(path, ref);
    }

    public int getReportRefFromCache(String path) {
        Integer val = mRefCache.get(path);
        return (val == null) ? 0 : val.intValue();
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
            Log.e(TAG, e.toString() + ", repRef: " + repRef);
            return 0;
        };
        return refVal;
    }

    public void storeReportMap(String objPath) {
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
            Message msg = mHandler.obtainMessage();
            msg.what = MSG_CHARS_DISCOVERED;
            msg.arg1 = result ? 1 : 0;
            mHandler.sendMessage(msg);
        }

        @Override
        public void onSetCharacteristicValueResult(String path, boolean result) {
            if (mDevice == null) return;
              //ParcelUuid uuid = mGattService.getCharacteristicUuid(path);
              Log.d(TAG, "callback onSetCharacteristicValueResult : path = " + path + ", result = " + result);
        }

        @Override
        public void onSetCharacteristicCliConfResult(String path, boolean result) {
            if (mDevice == null) return;
               //ParcelUuid uuid = mGattService.getCharacteristicUuid(path);
            }

        @Override
        public void onValueChanged(String path, String value) {
            Message msg = mHandler.obtainMessage();
            msg.what = MSG_CHAR_VALUE_CHANGED;
            Bundle bundle = new Bundle();
            bundle.putString(DATA_NAME_PATH, path);
            bundle.putString(DATA_NAME_VALUE, value);
            msg.setData(bundle);
            mHandler.sendMessage(msg);
        }

        @Override
        public void onUpdateCharacteristicValueResult(String objPath, boolean arg1) {
            if (mDevice == null) return;

         Log.d(TAG, "callback onUpdateCharacteristicValueResult: ");

        }
    };

    private UhidDeviceListener mDeviceListener = new UhidDeviceListener() {
           public void onOutputReport(byte[] data) {
                for(String path: mReportObjPathes) {
                    int ref = getReportRefFromCache(path);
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
              for(String path: mReportObjPathes) {
                  int ref = getReportRefFromCache(path);
                  int type = (ref >> 8) & 0xFF;
                  if(type == REPORT_TYPE_FEATURE) {
                      try {
                          Log.d(TAG, "to write feature report without response");
                          mGattService.writeCharacteristicRaw(path, data, false);
                      }catch(Exception e) {
                          Log.d(TAG, e.toString());
                      }

                 break;
                 }
              }
           }
    };

    class MonitorThread extends Thread {
        @Override
        public void run() {
            while(mDevice != null) {
                try {
                    Thread.sleep(1000);
                }catch(InterruptedException e) {}
                if(checkAndNotify())
                   break;
            }
        };
    }

    private synchronized boolean checkAndNotify() {

        if(mDevice == null) return false;
        if(!mGattService.isDiscoveryDone()) {
            return false;
        }
        if(!checkState()) {
            mGattService.discoverCharacteristics();
            return false;
        }

        // we must not enclosed this part into
         setHidReportEnabled(true);
         mUhidDevice = new UhidDevice2(mDeviceListener);
         mUhidDevice.open(mReportMap);
         mEnabled = true;

        try {
            // only at this time, prepare to receive notifications
            mGattService.registerWatcher();
        }catch(Exception e) {
            Log.e(TAG, "Failed to register watcher");
            // we do nothing here. just wait for timeout in HogpConnection
        }
        mListener.onConnected(mDevice);
        return true;
    }

    // If we already got all necessary information, it will return true; oterwise, false
    private synchronized boolean checkState() {
        // check if any report reference we already received
        int count = 0;

        if(mReportObjPathes == null || mReportObjPathes.size() == 0)
            return false;

        if(mReportMap == null)
            return false;

        for(String path: mReportObjPathes) {
            int ref = getReportReference(path);
            putReportRefToChache(path,  ref);
            if(ref != 0) {
                count++;
            }
         }

        Log.d(TAG, "count = " + count);
         // if report reference has not been ready, discover another time.
         // This is mainly the case for that phone just rebooted
         // Shall we set one limit to this repeat to avoid infinite loop? To do...
         return (count == mReportObjPathes.size());
    }

    private synchronized void onCharsDiscovered(boolean result) {
        if (result) {
            try {
                if (mDevice != null) {
                    ParcelUuid srvUUID = mGattService.getServiceUuid();
                    Log.d(TAG, "gattService.getServiceUuid() ======= "+ srvUUID.toString());

                    checkCharacteristics(srvUUID);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            Log.e(TAG, "Discover characterisitcs failed ");
            //mListener.onDisconnected(mDevice);
        }
    }

    private synchronized void onCharValueChanged(String path, String value) {
        if (mDevice == null) return;

        if(path == null) return;
        ParcelUuid uuid = mGattService.getCharacteristicUuid(path);
        if(uuid == null) return;
        Log.d(TAG, "callback onValueChanged, uuid: " + uuid.toString() + " value : " + value);
        if (Utils.convertStrToParcelUUID(HID_REPORT_UUID).toString().equals(uuid.toString())) {
            processReport(path, value);
        }
    }

    Handler mHandler = new Handler() {
        @Override
        public void handleMessage(Message msg) {
            switch(msg.what) {
            case MSG_CHARS_DISCOVERED:
                onCharsDiscovered(msg.arg1 == 1);
                break;
            case MSG_CHAR_VALUE_CHANGED:
                Bundle bundle = msg.getData();
                String path = bundle.getString(DATA_NAME_PATH);
                String value = bundle.getString(DATA_NAME_VALUE);

                onCharValueChanged(path, value);

                break;
            }
        }
    };

}

