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

import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;

import android.util.Log;

public class UhidDevice2 {
    final String TAG = "UhidDevice2";
    final boolean DEBUG = true;

    private int fd;
    private UhidDeviceListener mListener;
    private final int EV_LED     = 0x11;

    public UhidDevice2(UhidDeviceListener listener) {
        fd = -1;
        mListener = listener;
    }

    public boolean open(byte[] reportDesc) {
        if(reportDesc == null)
            return false;
        fd = openNative(reportDesc);
        if(fd == -1) {
            Log.e(TAG, "Failed to create UHID device");
            return false;        }

        new ReadingTask().start();

        return true;
    }

    public void onReport(int reportId, byte[] value) {
        Utils.printArray(value);
        Log.d(TAG, "id=" + reportId);
        reportNative(fd, reportId, value);
    }

    public void close() {
        closeNative(fd);
        fd = -1;
    }

    protected void onOutputReport(byte[] data) {
        Log.d(TAG, "onOutputReport: " + data.length);
        mListener.onOutputReport(data);
    }

    protected void onFeatureReport(byte[] data) {
        Log.d(TAG, "onFeatureReport");
        mListener.onFeatureReport(data);
    }

    class ReadingTask extends Thread {
        public void run() {
            while(fd != -1)
                readEventNative(fd);
        }
    }

    static {
        System.loadLibrary("uhid_jni");
    }

    private native int openNative(byte[] descriptor);
    private native void reportNative(int fd, int id, byte[] value);
    private native void closeNative(int fd);
    private native int readEventNative(int fd);
}
