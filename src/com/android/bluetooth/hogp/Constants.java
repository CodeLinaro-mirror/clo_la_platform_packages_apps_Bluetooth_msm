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

public class Constants {
    public static final byte PROHIBIT_REMOTE_CHG = 0;
    public static final byte FILTER_POLICY_ALL = 0x00;
    public static final byte FILTER_POLICY_WHITE_LIST = 0x01;
    public static final int SCAN_INTERVAL = 2048;
    public static final int SCAN_WINDOW = 18;
    public static final int SCAN_INTERVAL_HOST = 96;
    public static final int SCAN_WINDOW_HOST = 48;
    public static final int CONNECTION_INTERVAL_MIN = 6;
    public static final int CONNECTION_INTERVAL_MAX = 6;
    public static final int SUPERVISION_TIMEOUT = 1000; // * 10msec
    public static final int MIN_CE_LEN = 1;
    public static final int MAX_CE_LEN = 1;
    public static final int CONNECTION_ATTEMPT_TIMEOUT_LIMITED = 1800;	// * 30 second?
    public static final int INFINITE_CONNECTION_ATTEMPT_TIMEOUT = 0;
    public static final int SLAVE_LATENCY = 0;
}
