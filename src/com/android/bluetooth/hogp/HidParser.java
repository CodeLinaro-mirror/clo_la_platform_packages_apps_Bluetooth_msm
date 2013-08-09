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

import java.nio.ByteBuffer;

import android.util.Log;

public class HidParser {
    final String TAG = "HidParser";
    final boolean DEBUG = true;

    public static final char COLLECTION = 0xA0;
    public static final char END_COLLECTION = 0xC0;
    public static final char FEATURE = 0xB0;
    public static final char INPUT = 0x80;
    public static final char OUTPUT = 0x90;
    public static final char UPAGE = 0x04;
    public static final char LOG_MIN = 0x14;
    public static final char LOG_MAX = 0x24;
    public static final char PHY_MIN = 0x34;
    public static final char PHY_MAX = 0x44;
    public static final char UNIT_EXP = 0x54;
    public static final char UNIT = 0x64;
    public static final char REPORT_SIZE = 0x74;
    public static final char REPORT_ID = 0x84;
    public static final char REPORT_COUNT = 0x94;
    public static final char USAGE = 0x08;
    public static final char STRING = 0x78;
    public static final char LONG = 0xFC;

    public static final char ITEM_MASK = 0xFC;
    public static final char SIZE_MASK = 0x03;

    private int mReportCount;
    private int mCount;
    private int mItem;
    private int mValue;
    private ByteBuffer mReportBuffer;

    public HidParser(byte[] buffer) {
        mReportBuffer = ByteBuffer.wrap(buffer);
        mReportCount = 0;
        mCount = 0;
        mItem = 0;
        mValue = 0;
    }

    public boolean parse(HidData data) {
        boolean found = false;

        while (!found && mReportBuffer.hasRemaining()) {
            if (mCount == 0) {
                mItem = (mReportBuffer.get() & 0xff);
                switch(mItem & SIZE_MASK) {
                    case 0: // 0 byte
                        break;

                    case 1: // 1 byte
                        mValue = (mReportBuffer.get() & 0xff);
                        break;

                    case 2: // 2 byte
                        mValue = (mReportBuffer.get() & 0xff);
                        mValue += (mReportBuffer.get() & 0xff) << 8;
                        break;

                    case 3: // 4 byte
                        mValue = (mReportBuffer.get() & 0xff);
                        mValue += (mReportBuffer.get() & 0xff) << 8;
                        mValue += (mReportBuffer.get() & 0xff) << 16;
                        mValue += (mReportBuffer.get() & 0xff) << 32;
                        break;

                    default:
                        break;
                }
            }

            if (DEBUG) Log.d(TAG, "item " + mItem + ", value " + mValue + ", mCount " + mCount);

            switch(mItem & ITEM_MASK) {
                case FEATURE:
                case INPUT:
                case OUTPUT:
                    found = true;
                    if (mCount == 0) {
                        mCount = mReportCount;
                        Log.d(TAG,  "report count: " + mCount);
                    }
                    data.mType = mItem & ITEM_MASK;
                    data.mAttribute = mValue;
                    if(mCount > 0) mCount--;
                    break;

                case REPORT_ID:
                    data.mReportID = mValue;
                    break;

                case REPORT_SIZE:
                    data.mSize = mValue;
                    break;

                case REPORT_COUNT:
                    mReportCount = mValue;
                    break;

                case LONG :
                    /* can't handle long items, but should at least skip them */
                    int sizeOfLongItem = mValue & 0xFF;
                    for(int i = 0; i < sizeOfLongItem; i++) {
                         mReportBuffer.get();
                    }

                default:
                    break;
            }
        }

        return found;
    }
}
