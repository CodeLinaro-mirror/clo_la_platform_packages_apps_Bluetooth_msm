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
    final boolean DEBUG = false;

    private int fd;
    private UhidDeviceListener mListener;
    private int mOutputReportSize;
    private int mLeds;
    private final int EV_LED     = 0x11;

    public UhidDevice2(UhidDeviceListener listener) {
        fd = -1;
        mListener = listener;
        mOutputReportSize = 0;
        mLeds = 0;
    }

    public boolean open(byte[] reportDesc) {
        if(reportDesc == null)
            return false;
        if(DEBUG)
            Utils.printArray(reportDesc);
        mOutputReportSize = getOutputReportSizeByParser(reportDesc);
        fd = openNative(reportDesc);
        if(fd == -1) {
            Log.e(TAG, "Failed to create UHID device");
            return false;
        }

        new ReadingTask().start();

        return true;
    }

    public void onReport(int type, int reportId, byte[] value) {
        Utils.printArray(value);
        Log.d(TAG, "type = " + type + ", id=" + reportId);
        reportNative(fd, type, reportId, value);
    }

    public void close() {
        closeNative(fd);
        fd = -1;
    }

    protected void onOutputReport(byte[] data) {
       if (mListener == null)
          return;
       Log.d(TAG, "onOutputReport: " + data.length);
       mListener.onOutputReport(data);
    }

    private void onOutputReportEv(int type, int code, int value) {
       if (mListener == null)
          return;
       if(type != EV_LED) {
           Log.d(TAG, "We only handle LED event: " + type);
           return;    // we only handle LED indicators
       }
       int size = getOutputReportSize();
       if(size <= 0 || size > 4) {
           Log.e(TAG, "Invalid report size: " + size);
           return;
       }
       // zeror the "code" bit
       mLeds &= ~(1 << code);
       mLeds |= (value << code);
       Log.d(TAG, "new LED status :" + mLeds);

       byte[] report = new byte[size];
       // report data is stored as little-endian

       int i, k;
       for(i = 0, k = 0; i < size; i++) {
           report[i] =(byte)((mLeds >> k) & 0xFF);
           k += 8;
       }
       mListener.onOutputReport(report);
    }

    protected void onFeatureReport(byte[] data) {
       if (mListener == null)
           return;
       Log.d(TAG, "onFeatureReport");
       mListener.onFeatureReport(data);
    }

    private int getOutputReportSize() {
       return mOutputReportSize;
    }

    private int getOutputReportSizeByParser(byte[] reportDesc) {
        HidParser hidparser = new HidParser(reportDesc);
        HidData data = new HidData();
        int count = 0;

        try {
            count = 0;
            while (hidparser.parse(data)) {
                if (data.mType == HidParser.OUTPUT) {
                    Log.d(TAG,"type: " + data.mType + ", id: "
                         + data.mReportID + ", size: " + data.mSize +
                         ", attribute: " + data.mAttribute + "\n");
                    count += data.mSize;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "parser error");
            count = 1;
            e.printStackTrace();
        }
        // well, conver it to be size in bytes
        count = (count + 7) / 8;

        Log.d(TAG, "count = " + count);

        return count;
    }

    class ReadingTask extends Thread {
       public void run() {
       while(fd != -1)
          readEventNative(fd);
       }
    }

    static {
       System.loadLibrary("uhid_jni");
       UhidDevice2 device = new UhidDevice2(null);
       device.onFeatureReport(null);
       device.onOutputReport(null);
       device.onOutputReportEv(0, 0, 0);
    }

    private native int openNative(byte[] descriptor);
    private native void reportNative(int fd, int type, int id, byte[] value);
    private native void closeNative(int fd);
    private native int readEventNative(int fd);
    private native int getOutputReportSizeNative(byte[] descriptor);
}
