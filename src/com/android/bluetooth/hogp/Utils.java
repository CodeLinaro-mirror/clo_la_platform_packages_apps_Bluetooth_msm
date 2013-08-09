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

import java.io.OutputStream;
import java.util.UUID;

import android.os.ParcelUuid;
import android.util.Log;

public class Utils {
    static final String TAG = "Utils";
    public static byte[] convertAsciiStrToByteArray(byte[] ascii) {
        int len = ascii.length;
        byte[] buf = new byte[len / 2];
        int lo;
        int hi;

        for (int i=0; i<len; ) {
            //Log.d(TAG, "hexCharArray[" + i +"] = " + hexCharArray[i]);
            if (ascii[i] >= '0' && ascii[i] <= '9')
                hi = ascii[i] - '0';
            else if (ascii[i] >= 'a' && ascii[i] <= 'f')
                hi = ascii[i] - 'a' + 10;
            else
                hi = 0;
            i++;
            //Log.d(TAG, "hexCharArray[" + i +"] = " + hexCharArray[i]);
            if (ascii[i] >= '0' && ascii[i] <= '9')
                lo = ascii[i] - '0';
            else if (ascii[i] >= 'a' && ascii[i] <= 'f')
                lo = ascii[i] - 'a' + 10;
            else
                lo = 0;
            i++;
            buf[i/2-1] = (byte)((hi << 4) | lo);
        }

        return buf;
    }

    public static UUID convertUUIDStringToUUID(String UUIDStr) {
        if (UUIDStr.length() != 32) {
            return null;
        }
        String uuidMsB = UUIDStr.substring(0, 16);
        String uuidLsB = UUIDStr.substring(16, 32);

        if (uuidLsB.equals("800000805f9b34fb")) {
            // TODO Long is represented as two complement. Fix this later.
            UUID uuid = new UUID(Long.valueOf(uuidMsB, 16), 0x800000805f9b34fbL);
            return uuid;
        } else {
            UUID uuid = new UUID(Long.valueOf(uuidMsB, 16),
                                 Long.valueOf(uuidLsB));
            return uuid;
        }
    }

    public static ParcelUuid convertStrToParcelUUID(String uuidStr) {
        return new ParcelUuid(convertUUIDStringToUUID(uuidStr));
    }

    public static void printArray(byte[] a) {
        int total, count;
        StringBuffer buf;
        int tmp;
        for(total =0; total < a.length; ) {
            buf = new StringBuffer();
            for(count = 0; count < 16 && total < a.length; count++, total++) {
                buf.append(a[total]);
                buf.append(' ');
                tmp = a[total] & 0xFF;
                buf.append(Integer.toString((tmp >>4), 16)); // hi part
                buf.append(Integer.toString(tmp & 0x0F, 16)); // lo part
                buf.append(' ');

            }

            Log.d(TAG, buf.toString());
        }
    }
}
