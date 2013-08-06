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

public class BluetoothDeviceInformationService implements HogpGattService{
    private static final String TAG = "BluetoothDeviceInformationService";

    /* UUID */
    public static final String HID_SERVICE_UUID = "0000181200001000800000805f9b34fb";

    public static final String HID_REPORT_UUID = "00002a4d00001000800000805f9b34fb";
    public static final String HID_INFORMATION_UUID = "00002a4a00001000800000805f9b34fb";


    private BluetoothDevice mDevice;
    private ParcelUuid mParcelUuid;
    private String mObjPath;
    private BluetoothGattService mGattService;
    private HogpServiceListener mListener;

    public BluetoothDeviceInformationService(BluetoothDevice device,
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
        return false;
    }

    public void recover(BluetoothDevice device) {
        // do nothing
    }

    // Parameters:
    // objPath - blueZ Object path corresponding to this service
    // uuid - uuid of the service. Why do we need them both??
    private void discoverCharacterisitcs() throws Exception {
        mGattService =
                new BluetoothGattService(mDevice, mParcelUuid, mObjPath, mGattCallback);
        // always discover characteristics
        mGattService.registerWatcher();

	mGattService.discoverCharacteristics();
    }

    private void checkCharacteristics() throws RemoteException {

        String[] charObjPathArray = mGattService.getCharacteristics();
        ParcelUuid[] uuids = mGattService.getCharacteristicUuids();

        Log.d (TAG, "UUID count : " + charObjPathArray.length);
        for(int i = 0; i< charObjPathArray.length; i++) {
            Log.d (TAG, "UUID: " + uuids[i]);
        }

        for(String objPath : Arrays.asList(charObjPathArray)) {
            ParcelUuid parcelUUID = mGattService.getCharacteristicUuid(objPath);
            if (parcelUUID == null) continue;

            /* to check PnP ID characteristics*/
        }
        mListener.onConnected(mDevice);
    }


    private final IBluetoothGattProfile.Stub mGattCallback = new IBluetoothGattProfile.Stub() {

        public void onDiscoverCharacteristicsResult(String path, boolean result) {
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
        }

        public void onUpdateCharacteristicValueResult(String arg0, boolean arg1) {
        }

    };

}
