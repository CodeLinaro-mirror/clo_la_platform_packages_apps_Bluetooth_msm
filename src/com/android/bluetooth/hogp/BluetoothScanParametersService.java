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

import java.util.Arrays;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.IBluetoothGattProfile;

import android.os.ParcelUuid;
import android.os.RemoteException;
import android.util.Log;

public class BluetoothScanParametersService implements HogpGattService {
    private static final String TAG = "BluetoothScanParametersService";

    /* UUID */
    public static final String CHAR_UUID_SCAN_INTERVAL_WINDOW = "00002A4F00001000800000805f9b34fb";
    // uint16 (interval), uint16 (window)
    public static final String CHAR_UUID_SCAN_REFRESH         = "00002A3100001000800000805f9b34fb";
    public static int BATTERY_LEVEL_MAX = 100;
    public static int BATTERY_LEVEL_MIN = 0;
    private BluetoothDevice mDevice;
    private ParcelUuid mParcelUuid;
    private String mObjPath;
    private BluetoothGattService mGattService;
    private String mScanIntevalWindowCharPath;
    private String mScanrefreshCharpath;
    private int mScanInterval, mScanWindow;
    private HogpServiceListener mListener;
    public BluetoothScanParametersService(BluetoothDevice device,
            ParcelUuid uuid, String objPath,
            HogpServiceListener listener) {

        mDevice = device;
        mParcelUuid = uuid;
        mObjPath = objPath;
        mListener = listener;

        try {
            discoverCharacterisitcs();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        }
        mScanInterval = Constants.SCAN_INTERVAL;
        mScanWindow = Constants.SCAN_WINDOW;
    }

    public void close() {
        if (mDevice != null) {
            Log.d(TAG, "close gattService");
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

         mGattService = null;
         mDevice = null;
        }
    }

    public boolean needRecover() {
        return true;
    }

    public void recover(BluetoothDevice device) {
        enableScanRefreshNotification();
    }
    // Parameters:
    // objPath - blueZ Object path corresponding to this service
    // uuid - uuid of the service. Why do we need them both??
    private void discoverCharacterisitcs() throws Exception {
        mGattService = new BluetoothGattService(mDevice, mParcelUuid, mObjPath, mGattCallback);
        mGattService.registerWatcher();
        // always discover characteristics
        mGattService.discoverCharacteristics();
    }

    private void checkCharacteristics() throws RemoteException {

        String[] charObjPathArray = mGattService.getCharacteristics();

        for(String objPath : Arrays.asList(charObjPathArray)) {
            ParcelUuid parcelUuid = mGattService.getCharacteristicUuid(objPath);
            if (parcelUuid == null) continue;

            if(parcelUuid.equals(Utils.convertStrToParcelUUID(CHAR_UUID_SCAN_REFRESH))) {
                mScanrefreshCharpath = objPath;
                // enable notification
                enableScanRefreshNotification();
            } else if(parcelUuid.equals(Utils.convertStrToParcelUUID(CHAR_UUID_SCAN_INTERVAL_WINDOW))) {
                mScanIntevalWindowCharPath = objPath;
                writeScanIntervalWindow();
            }
        }
      mListener.onConnected(mDevice);
    }

    private void enableScanRefreshNotification() {
        if(mScanrefreshCharpath == null)
            return;
        // enable notification
        int config = 0x0100;
        try {
            mGattService.setCharacteristicClientConf(mScanrefreshCharpath, config);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void writeScanIntervalWindow() {
        byte[] data = new byte[4];

        data[0] = (byte)(mScanInterval & 0xFF);
        data[1] = (byte)((mScanInterval >> 8) & 0xFF);
        data[2] = (byte)(mScanWindow & 0xFF);
        data[3] = (byte)((mScanWindow >> 8) & 0xFF);

        try {
            mGattService.writeCharacteristicRaw(mScanIntevalWindowCharPath, data, false);
        }catch(Exception e) {}
    }

    private final IBluetoothGattProfile.Stub mGattCallback = new IBluetoothGattProfile.Stub() {
        public void onDiscoverCharacteristicsResult(String path, boolean result) {
            Log.d(TAG, "callback onDiscoverCharacteristicsResult : path = " + path + ", result = " + result);
            if (result) {
                try {
                    if (mGattService != null) {
                        mGattService.registerWatcher();
                        checkCharacteristics();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            } else {
                Log.e(TAG, "Discover characterisitcs failed ");
            }
        }

        public void onSetCharacteristicValueResult(String path, boolean result) {
            Log.d(TAG, "callback onSetCharacteristicValueResult : path = " + path + ", result = " + result);
        }

        public void onSetCharacteristicCliConfResult(String path, boolean result) {
            Log.d(TAG, "callback onSetCharacteristicCliConfResult : path = " + path + ", result = " + result);
        }

        public void onValueChanged(String path, String value) {
         if(mGattService == null) return;

         if(path.equals(mScanrefreshCharpath)) {
                Log.d(TAG, "on Scan Refresh notification: " + value);
                writeScanIntervalWindow();
            }
        }

        public void onUpdateCharacteristicValueResult(String arg0, boolean arg1) {
        }
    };
}
