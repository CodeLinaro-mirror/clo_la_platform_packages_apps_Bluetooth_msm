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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.IBluetoothPreferredDeviceListCallback;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Binder;
import android.os.IBinder;
import android.os.ParcelUuid;
import android.util.Log;


public class HogpConnection {
    private final String TAG = "HogpConnection";
    private final boolean D = false;
    /* UUID */
    public static final String GAP_PROFILE_UUID     = "0000180000001000800000805f9b34fb";
    public static final String GATT_PROFILE_UUID     = "0000180100001000800000805f9b34fb";
    public static final String HID_SERVICE_UUID     = "0000181200001000800000805f9b34fb";
    public static final String BATTERY_SERVICE_UUID     = "0000180f00001000800000805f9b34fb";
    public static final String DEVICE_INFORMATION_SERVICE_UUID     = "0000180a00001000800000805f9b34fb";
    public static final String SCAN_PARAMETERS_SERVICE_UUID     = "0000181300001000800000805f9b34fb";

    public static final int STATE_DISCONNECTED         = 0;
    public static final int STATE_ACL_CONNECTED     =  1;
    public static final int STATE_CONNECTING_ACL    = 2;
    public static final int STATE_CONNECTING_SERVICE    = 3;
    public static final int STATE_CONNECTED_ACL_ACTIVE     = 4;
    public static final int STATE_CONNECTED_ACL_LOST     = 5;
    public static final int STATE_DISCONNECTING     = 6;

    public static final int STATE_MINOR_CONNECTING_PAIR_PENDING       = 0;
    public static final int STATE_MINOR_CONNECTING_HID_SERVICE     = 1;
    public static final int STATE_MINOR_CONNECTING_BATT_SERVICE    = 2;
    public static final int STATE_MINOR_CONNECTING_DI_SERVICE      = 3;
    public static final int STATE_MINOR_CONNECTING_SP_SERVICE      = 4;

    private ArrayList<HogpGattService> mServices = new ArrayList<HogpGattService>();;
    private int mState;
    private int mMinorState;
    private BluetoothDevice mDevice;
    private BluetoothAdapter mAdapter;
    private Context mContext;
    private Timer mTimer;
    private Timer mDisconnectionTimer;

    public HogpConnection(Context ctx, BluetoothDevice device, BluetoothAdapter adapter) {
         mContext = ctx;
         mDevice = device;
         mAdapter = adapter;
         mDisconnectionTimer = null;
    }

    public BluetoothDevice getBluetoothDevice() {
         return mDevice;
    }
    /* added for certification purpose */
     public ArrayList<HogpGattService> getHogpServices() {
        return mServices;
    }

    // called by Service thread
    public synchronized boolean connectHogpProfile() {
         int state = getState();

        if(mServices != null) {
                    mServices.clear();
        }

        // we only handle the HoGP connection for bonded device
        if((mDevice.getBondState() != BluetoothDevice.BOND_BONDED)) {
            return false;
        }
        if(mAdapter.getState() != BluetoothAdapter.STATE_ON) {
            return false;
        }

        Log.e(TAG, " state: " + mState);

        switch(state) {
            case STATE_DISCONNECTED:
                setState(STATE_CONNECTING_ACL);
                break;
            case STATE_ACL_CONNECTED:
                Log.d(TAG,"calling connect service state::" + state);
                setState(STATE_CONNECTING_SERVICE);
                connectServices();
                break;
            default:
                return false;
        }

        // always add it into auto connect list. If something happens like inCR#516319, we may renable it again.
        mAdapter.gattAutoConnect(mPreferredDeviceListCallback, mDevice);

        // we must clear previous timer if any.
        // At one time, there is at most one timer running. Otherwise, it may cause mess.
        // Imagine this scenario: connect, disconnect before the ACL link is set up, connect again
        if(mTimer != null) {
            mTimer.cancel();
            mTimer = null;
        }


        if(mDisconnectionTimer != null) {
            mDisconnectionTimer.cancel();
            mDisconnectionTimer = null;
        }
         mTimer = new Timer();
         mTimer.schedule(new ConnectionTimeoutTask(), 15 * 1000); // we will wait for 15 seconds
         return true;
    }

    public synchronized void onBondStateChanged() {
        int state = getState();
        Log.d(TAG,"state in onBondStateChanged::" + state);
        switch(state) {
        case STATE_CONNECTING_SERVICE:
            Log.d(TAG, "STATE_CONNECTING_SERVICE");
            if (getMinorState() == STATE_MINOR_CONNECTING_PAIR_PENDING) {
                connectServices();
            }
            break;
        default:
            break;
        }

        return;
    }
    // called by Service thread
    public synchronized boolean disconnectHogpProfile() {
        int oldState = getState();
        Log.d(TAG, "disconnectHogpProfile()" + oldState);
        switch(oldState) {
        case STATE_DISCONNECTED:
        case STATE_DISCONNECTING:
            mAdapter.gattAutoConnectCancel(mPreferredDeviceListCallback, mDevice);
            notifyConnectionState(false);
            return true;
        case STATE_ACL_CONNECTED:
            mAdapter.gattAutoConnectCancel(mPreferredDeviceListCallback, mDevice);
            notifyConnectionState(false);
            return true;
        case STATE_CONNECTING_ACL:
            mAdapter.gattAutoConnectCancel(mPreferredDeviceListCallback, mDevice);
            notifyConnectionState(false);
            return true;
        case STATE_CONNECTING_SERVICE:
        case STATE_CONNECTED_ACL_ACTIVE:
        case STATE_CONNECTED_ACL_LOST:
             setState(STATE_DISCONNECTING);
             mAdapter.gattAutoConnectCancel(mPreferredDeviceListCallback, mDevice);
             // close all services
             if(mServices != null) {
                 for(HogpGattService service : mServices) {
                     try {
                         service.close();
                      }catch(Exception e) {}
                 }
             }
            // if any of these conditions meet:
            // 1. ACL is already lost or
            // 2. it's not bonded
            // we report disconnected immediately; otherwise, wait for ACL disconnected
            if(oldState == STATE_CONNECTED_ACL_LOST || mDevice.getBondState() != BluetoothDevice.BOND_BONDED) {
                setState(STATE_DISCONNECTED);
                notifyConnectionState(false);
            } else {
                mDisconnectionTimer = new Timer();
                mDisconnectionTimer.schedule(new DisconnectionTask(), 15000); // wait for 15 seconds
            }
            break;
        }
        return true;
    }

   // called by Service thread
   public synchronized void onAclConnected() {

        int state = getState();
        switch(state) {

        case STATE_DISCONNECTED:
            setState(STATE_ACL_CONNECTED);
            break;
        case STATE_CONNECTED_ACL_LOST:
            Log.d(TAG,"STATE_CONNECTED_ACL_LOST");
            setState(STATE_CONNECTED_ACL_ACTIVE);
            for(HogpGattService service: mServices) {
                if(service.needRecover())
                    service.recover(mDevice);
            }
            break;
        case STATE_CONNECTING_ACL:
            Log.d(TAG,"STATE_CONNECTING_ACL");
            setState(STATE_CONNECTING_SERVICE);
            connectServices();
            break;
        default:
            Log.d(TAG, "we never expect it, just set it to be CONNECTED");
            setState(STATE_ACL_CONNECTED);
            break;
        }
    }

// called by Service thread
   public synchronized void onAclDisconnected() {
        int state = getState();
        Log.d(TAG,"state in OnAclDisConnected::" + state);

        switch(state) {

            case STATE_CONNECTING_ACL:
            Log.d(TAG,"STATE_CONNECTING_ACL");
            connectionFailed();
            break;
        case STATE_CONNECTING_SERVICE:
            Log.d(TAG,"STATE_CONNECTING_SERVICE");
            connectionFailed();
            break;

            case STATE_CONNECTED_ACL_ACTIVE:
                  Log.d(TAG,"STATE_CONNECTED_ACL_ACTIVE");
                  switch(mAdapter.getState()) {

                    case BluetoothAdapter.STATE_TURNING_OFF:
            // If it's caused by user turing off BT, we will disconnect this profile too
                       onBluetoothOff();
                       break;
                    case BluetoothAdapter.STATE_ON:
                       Log.d(TAG, "Need to reconnect ACL");
                       setState(STATE_CONNECTED_ACL_LOST);
                       break;
                  }
            break;
       case STATE_DISCONNECTING:
                Log.d(TAG,"STATE_DISCONNECTING");
                disconnectionFinished();
                break;
        case STATE_ACL_CONNECTED:
            Log.d(TAG,"STATE_ACL_CONNECTED");
            setState(STATE_DISCONNECTED);
            break;
        default:
            setState(STATE_DISCONNECTED);
            Log.d(TAG, "Default on ACL Disconnected");
            break;
        }
    }

// called by Service thread
   public synchronized void checkServices(ParcelUuid serviceUuid, String[] objectPathArray, int result) {

        // May need to check the value of "result"
        // actually the result is always 1. So we have to pretend this is normal....

        if (Utils.convertStrToParcelUUID(HID_SERVICE_UUID).equals(serviceUuid)) {
             Log.d(TAG, "HID_SERVICE_UUID");

             if (objectPathArray == null) {
                 Log.e(TAG, "No object paths in the ACTION GATT intent");
                 // report failure as we definitely need HID service which is mandatory
                 connectionFailed();
                 return;
             }
             for(String objPath :  Arrays.asList(objectPathArray)) {
                   BluetoothHidService service = new BluetoothHidService(mDevice, serviceUuid, objPath, mListener);
                   saveService(service);
             }
        } else if (Utils.convertStrToParcelUUID(BATTERY_SERVICE_UUID).equals(serviceUuid)) {
             Log.d(TAG, "BATTERY_SERVICE_UUID");
                   if (objectPathArray == null) {
                         Log.e(TAG, "No object paths in the ACTION GATT intent");
                        // move on to DI service discovery. Actually it's better to report failure since Battery service is mandatory
                         setMinorState(STATE_MINOR_CONNECTING_DI_SERVICE);
                         discoverService(DEVICE_INFORMATION_SERVICE_UUID);
                         return;
                        }
            for(String objPath :  Arrays.asList(objectPathArray)) {
                BluetoothBatteryService service = new BluetoothBatteryService(mDevice, serviceUuid, objPath, mListener);
                saveService(service);
            }
        } else if (Utils.convertStrToParcelUUID(DEVICE_INFORMATION_SERVICE_UUID).equals(serviceUuid)) {
            Log.d(TAG, "DEVICE_INFORMATION_SERVICE_UUID");

                if (objectPathArray == null) {
                     Log.e(TAG, "No object paths in the ACTION GATT intent");
                // move on to Scan Parameters service discovery. Actually it's better to report failure since DI service is mandatory
                     setMinorState(STATE_MINOR_CONNECTING_SP_SERVICE);
                     discoverService(SCAN_PARAMETERS_SERVICE_UUID);
                     return;
                   }
            BluetoothDeviceInformationService service = new BluetoothDeviceInformationService(mDevice, serviceUuid, objectPathArray[0], mListener);
            saveService(service);
        } else if (Utils.convertStrToParcelUUID(SCAN_PARAMETERS_SERVICE_UUID).equals(serviceUuid)) {
            Log.d(TAG, "SCAN_PARAMETERS_SERVICE_UUID");

            // this service is optional
            if(objectPathArray != null) {
                BluetoothScanParametersService service = new BluetoothScanParametersService(mDevice, serviceUuid, objectPathArray[0], mListener);
                saveService(service);
            } else {
                connectionSucceeded();
            }
        }
    }

    // GATT callback
    private synchronized void connectionFailed() {
        Log.d(TAG, "connectionFailed");
        // close all services
        if(mServices != null) {
            for(HogpGattService service : mServices) {
                try {
                    service.close();
                }catch(Exception e) {}
            }
        }

        setState(STATE_DISCONNECTED);
        notifyConnectionState(false);
    }

    // GATT callback
    private synchronized void connectionSucceeded() {
        setState(STATE_CONNECTED_ACL_ACTIVE);
        notifyConnectionState(true);
    }

    private synchronized void checkAndChangeConnectionParameters() {
        if(getState() == STATE_CONNECTING_ACL) {
            Log.d(TAG, "Change the connection parameters to relaxed one");
            connectAclByWhiteList(Constants.SCAN_INTERVAL, Constants.SCAN_WINDOW, Constants.INFINITE_CONNECTION_ATTEMPT_TIMEOUT);
        }
    }

    /**************** the below all helper methods and will not be called dirtectly by outer ********/
    private void disconnectionFinished() {
        setState(STATE_DISCONNECTED);
        notifyConnectionState(false);
    }

    private void connectServices() {
        if(mServices != null) {
            mServices.clear();
        }

        // If pairing is on-going, remote device will reply back error code - Insufficient Authentication
        // when DUT ask to discover characteristics to Nordic KeyBoard
        if (mDevice.getBondState() == BluetoothDevice.BOND_BONDING) {
            Log.d(TAG, "BOND_BONDING is on-going. Waiting for bond to be completed");
            setMinorState(STATE_MINOR_CONNECTING_PAIR_PENDING);
        } else {
            setMinorState(STATE_MINOR_CONNECTING_HID_SERVICE);
            discoverService(HID_SERVICE_UUID);
        }
    }

    private void onBluetoothOff() {
        // close all services
        if(mServices != null) {
            for(HogpGattService service : mServices) {
                try {
                    service.close();
                }catch(Exception e) {}
            }
        }

        setState(STATE_DISCONNECTED);
        notifyConnectionState(false);
    }


    private boolean connectAclByWhiteList(int scanInterval, int scanWindow, int timeout) {
        boolean result = false;

        // we need to cancel ongoing LE create connection if any
        mAdapter.gattCancelConnectToPreferredDeviceList(mPreferredDeviceListCallback);

        result = mDevice.setLEConnectionParams(
                Constants.PROHIBIT_REMOTE_CHG,
                Constants.FILTER_POLICY_WHITE_LIST,
                scanInterval,
                scanWindow,
                Constants.CONNECTION_INTERVAL_MIN, Constants.CONNECTION_INTERVAL_MAX,
                Constants.SLAVE_LATENCY,
                Constants.SUPERVISION_TIMEOUT,
                Constants.MIN_CE_LEN, Constants.MAX_CE_LEN,
                timeout);

        addToWhiteList();

        if (mAdapter != null) {
            result = mAdapter.gattConnectToPreferredDeviceList(mPreferredDeviceListCallback);
            Log.d(TAG, "connectToWhiteList: result = " + result);
        }

        return result;
    }

    final String ACTION_STATE_CHANGED = "android.bluetooth.hogp.profile.action.low.CONNECTION_STATE_CHANGED";

    private void notifyConnectionState(boolean connected) {
        Log.d(TAG, "notifyConnected(): " + mDevice.getAddress());

        Intent intent = new Intent(ACTION_STATE_CHANGED);
        intent.putExtra(BluetoothDevice.EXTRA_DEVICE, mDevice);
        intent.putExtra("CONNECTED", connected);

        mContext.sendBroadcast(intent);
    }

    private boolean discoverService(String uuidString) {
        ParcelUuid parcelUuid;

        // discover HID service. 1 or more instances
        parcelUuid = Utils.convertStrToParcelUUID(uuidString);

        Log.d(TAG, "Discover service: " + uuidString);
        return mDevice.getGattServices(parcelUuid.getUuid());
    }

    private int getState() {
        return mState;
    }

    private void setState(int state) {
        Log.d(TAG, "Device: " + mDevice + ", state: " + state);
        mState = state;
    }

    private int getMinorState() {
        return mMinorState;
    }

    private void setMinorState(int state) {
        Log.d(TAG, "Device: " + mDevice + ", minor state: " + state);
        mMinorState = state;
    }

    private boolean addToWhiteList() {
        boolean result = false;
        result = mDevice.addToPreferredDeviceList(mPreferredDeviceListCallback);
        Log.d(TAG, "addToWhiteList: result = " + result);
        return result;
   }

   private boolean removeFromWhiteList() {
       boolean result = false;

        result = mDevice.removeFromPreferredDeviceList(mPreferredDeviceListCallback);
        Log.d(TAG, "removeFromWhiteList: result = " + result);

        return result;
    }


    private void saveService(HogpGattService service) {
        mServices.add(service);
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

    private HogpServiceListener mListener = new HogpServiceListener() {
        public void onConnected(BluetoothDevice device) {
            int minorState = getMinorState();
            switch(minorState) {
            case STATE_MINOR_CONNECTING_HID_SERVICE:
                setMinorState(STATE_MINOR_CONNECTING_BATT_SERVICE);
                discoverService(BATTERY_SERVICE_UUID);
                break;
            case STATE_MINOR_CONNECTING_BATT_SERVICE:
                setMinorState(STATE_MINOR_CONNECTING_DI_SERVICE);
                discoverService(DEVICE_INFORMATION_SERVICE_UUID);
                break;
            case STATE_MINOR_CONNECTING_DI_SERVICE:
                setMinorState(STATE_MINOR_CONNECTING_SP_SERVICE);
                discoverService(SCAN_PARAMETERS_SERVICE_UUID);
                break;
            case STATE_MINOR_CONNECTING_SP_SERVICE:
                // note: this must be the last one to be checked as it's optional while others are mandatory
                // last one, do nothing
                connectionSucceeded();
                break;
            }
        }

        public void onDisconnected(BluetoothDevice device) {
            connectionFailed();
        }
    };

    class ChangeConnectionParametersTask extends Thread {
        @Override
        public void run() {
            try{
                Thread.sleep(30 * 1000);
            }catch(InterruptedException e) {}

            checkAndChangeConnectionParameters();
        }
    }
    synchronized void checkConnectionState() {
        int state = getState();
        switch(state) {
        case STATE_DISCONNECTED:
        case STATE_DISCONNECTING:
        //case STATE_ACL_CONNECTED:
            // we are connected or connecting, may be by user
            // do nothing
            break;
        case STATE_CONNECTED_ACL_ACTIVE:
        case STATE_CONNECTED_ACL_LOST:
        case STATE_CONNECTING_SERVICE:
            // we already connected, at least for ACL
            // do nothing
            break;
        case STATE_CONNECTING_ACL:
        case STATE_ACL_CONNECTED:
            // we have not made the connection ready! report failure
            Log.d(TAG, "Timeout. Disconnect it");
            mAdapter.gattAutoConnectCancel(mPreferredDeviceListCallback, mDevice);
            connectionFailed();
            break;
        }

        mTimer = null;
    }

    class ConnectionTimeoutTask extends TimerTask {
        @Override
        public void run() {
            checkConnectionState();
        }
    }

    class DisconnectionTask extends TimerTask {
        @Override
        public void run() {
            if(STATE_DISCONNECTING == getState()) {
                setState(STATE_DISCONNECTED);
                notifyConnectionState(false);
            }
        }
    }
}
