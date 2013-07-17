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
    private BluetoothAdapter mAdapter;
    private static ArrayList<HogpConnection> mDevices = new ArrayList<HogpConnection>();
    private static HashMap<String, String> devConnectMap = new HashMap<String, String>();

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

        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_GATT);
        filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        filter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);

        Log.d(TAG, "register msg receiver");
        registerReceiver(mReceiver, filter);

        mAdapter = BluetoothAdapter.getDefaultAdapter();

        Log.d(TAG, "onCreate()");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        unregisterReceiver(mReceiver);
    }

    private HogpConnection findConnection(BluetoothDevice bDevice) {
        for(HogpConnection hDevice : mDevices) {
            if(hDevice.getBluetoothDevice().equals(bDevice)) {
                return hDevice;
            }
        }

        // we didn't find it, create one
        HogpConnection d = new HogpConnection(this, bDevice, mAdapter);
        mDevices.add(d);

        return d;
    }

    private final IHogpDevice.Stub mBinder = new IHogpDevice.Stub() {
        public boolean connect(BluetoothDevice device) {
            HogpConnection connection = findConnection(device);
            if((device.getBondState() == BluetoothDevice.BOND_BONDED)) {
                if(mDevices != null && (mDevices.size() > 0)) {
                    for(HogpConnection hDevice : mDevices) {
                        if(hDevice.getBluetoothDevice().getAddress().equalsIgnoreCase(device.getAddress())) {
                            if(!hDevice.isConnected) {
                                mAdapter.gattAutoConnect(mPreferredDeviceListCallback, device);
                            }
                        }
                    }
                }
                else if(mDevices != null && (mDevices.size() == 0)) {
                    mAdapter.gattAutoConnect(mPreferredDeviceListCallback, device);
                }
            }
            return connection.connectHogpProfile();
        }

        public boolean disconnect(BluetoothDevice device) {
            mAdapter.gattAutoConnectCancel(mPreferredDeviceListCallback, device);
            HogpConnection connection = findConnection(device);
            return connection.disconnectHogpProfile();
        }
    };

    public static IBluetoothPreferredDeviceListCallback mPreferredDeviceListCallback =
            new IBluetoothPreferredDeviceListCallback.Stub() {

            @Override
            public void onAddDeviceToPreferredList(int result) {

                Log.d(TAG, "onAddDeviceToPreferredList" +result);
            }

            @Override
            public void onRemoveDeviceFromPreferredList(int result) {

                Log.d(TAG, "onRemoveDeviceFromPreferredList" +result);
            }

            @Override
            public void onClearPreferredDeviceList(int result) {

                Log.d(TAG, "onClearPreferredDeviceList::" +result);
            }

            @Override
            public void onGattConnectToPreferredDeviceList(int result) {

                Log.d(TAG, "onGattConnectToPreferredDeviceList::"+result);
            }

             @Override
             public void onGattCancelConnectToPreferredDeviceList(int result) {

                  Log.d(TAG, "onGattCancelConnectToPreferredDeviceList::"+result);
             }

             public void onGattAutoConnect(int result) {

                 Log.d(TAG, "onGattAutoConnect::"+result);
             }
             public void onGattAutoConnectCancel(int result) {

                 Log.d(TAG, "onGattAutoConnectCancel::"+result);
             }
    };


    BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {

            String action = intent.getAction();

            if (action.equals(BluetoothDevice.ACTION_GATT)) {
                int result = intent.getIntExtra(BluetoothDevice.EXTRA_GATT_RESULT, BluetoothDevice.GATT_RESULT_FAIL);
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                Log.d(TAG, "Remote Device: " + device.getAddress() + ", result: " + result);

                ParcelUuid uuid = (ParcelUuid) intent.getExtra(BluetoothDevice.EXTRA_UUID);

                String[] objectPathArray = (String[]) intent.getExtra(BluetoothDevice.EXTRA_GATT);
                HogpConnection connection = findConnection(device);
                connection.checkServices(uuid, objectPathArray, result);
            } else if (action.equals(BluetoothDevice.ACTION_ACL_DISCONNECTED)) {

                BluetoothDevice device = (BluetoothDevice)intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                HogpConnection connection = findConnection(device);
                connection.onAclDisconnected();
            } else if (action.equals(BluetoothDevice.ACTION_ACL_CONNECTED)) {
                BluetoothDevice device = (BluetoothDevice)intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                HogpConnection connection = findConnection(device);
                connection.onAclConnected();

            } else if(action.equals(BluetoothAdapter.ACTION_STATE_CHANGED)) {
                       int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF);
                       switch(state) {
                          case BluetoothAdapter.STATE_TURNING_OFF:
                               for(HogpConnection connection: mDevices) {
                                   connection.disconnectHogpProfile();
                               }
                               break;
                          case BluetoothAdapter.STATE_OFF:
                               mDevices.clear();
                               break;
                             }
                      }

        }
    };
}
