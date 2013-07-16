/*
 * Copyright (c) 2013, The Linux Foundation. All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *        * Redistributions of source code must retain the above copyright
 *            notice, this list of conditions and the following disclaimer.
 *        * Redistributions in binary form must reproduce the above copyright
 *            notice, this list of conditions and the following disclaimer in the
 *            documentation and/or other materials provided with the distribution.
 *        * Neither the name of The Linux Foundation nor
 *            the names of its contributors may be used to endorse or promote
 *            products derived from this software without specific prior written
 *            permission.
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

#include <jni.h>
#include <malloc.h>
#include <android/log.h>

#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/types.h>
#include <sys/stat.h>
#include "uhid.h"

#define LOGD(fmt, args...) __android_log_print(ANDROID_LOG_DEBUG, "uhidNative", fmt, ##args)
//#define LOGD(fmt, args...)

jint Java_com_android_bluetooth_hogp_UhidDevice2_openNative(JNIEnv* env, jobject thiz, jbyteArray descArray) {
    unsigned char desc[1000];
    int length;

    length = (*env)->GetArrayLength(env, descArray);
    (*env)->GetByteArrayRegion(env, descArray, 0, length, (jbyte*)(&desc[0]));

    int fd = open(UHID_FILE, O_RDWR | O_CLOEXEC);
    if (fd < 0) {
        LOGD("Cannot open uhid-cdev %s\n", UHID_FILE);
        return -1;
    }

    uhid_create(fd, length, desc);

    return fd;
}

// return size of output report in bytes
jint Java_com_android_bluetooth_hogp_UhidDevice2_getOutputReportSizeNative(JNIEnv* env, jobject thiz, jbyteArray descArray) {

    return 1;
}


void Java_com_android_bluetooth_hogp_UhidDevice2_reportNative(JNIEnv* env, jobject thiz, jint fd, jint type, jint id, jbyteArray reportArray) {
    unsigned char report[1000];
    int length;
    int uhidType;

    length = (*env)->GetArrayLength(env, reportArray);
    (*env)->GetByteArrayRegion(env, reportArray, 0, length, (jbyte*)(&report[0]));

    switch(type) {
    case 1:
        uhidType = UHID_INPUT;
        break;
    case 2:
        uhidType = UHID_OUTPUT;
        break;
    case 3:
        uhidType = UHID_FEATURE;
        break;
    default:
        LOGD("Invalid type!");
        return;
    }

    uhid_send_event(fd,  uhidType, id, report, length);
    LOGD("Finsiehd to send.");
}

void Java_com_android_bluetooth_hogp_UhidDevice2_closeNative(JNIEnv* env, jobject thiz, jint fd) {
    uhid_destroy(fd);
    close(fd);
}

static void handleOutputReport(JNIEnv* env, jobject thiz, struct uhid_event *ev) {
    jclass clazz = (*env)->GetObjectClass(env, thiz);

    jbyteArray dataArray = (*env)->NewByteArray(env, ev->u.output.size);
    (*env)->SetByteArrayRegion(env, dataArray, 0, ev->u.output.size, &(ev->u.output.data[0]));

    jmethodID methodId;
    if(ev->u.output.rtype == UHID_FEATURE_REPORT)
        methodId = (*env)->GetMethodID(env, clazz, "onFeatureReport", "([B)V");
    else
        methodId = (*env)->GetMethodID(env, clazz, "onOutputReport", "([B)V");

    (*env)->CallVoidMethod(env, thiz, methodId, dataArray);
}


/**
 *  event type:    <linux/include.h>
 *        #define EV_SYN    0x00
 *        #define EV_KEY    0x01
 *        #define EV_REL    0x02
 *        #define EV_ABS    0x03
 *        #define EV_MSC    0x04
 *        #define EV_SW    0x05
 *        #define EV_LED    0x11
 *        #define EV_SND    0x12
 *        #define EV_REP    0x14
 *        #define EV_FF    0x15
 *        #define EV_PWR    0x16
 *        ...
 *    code:
 *        code define the precise type of event.
 *        EV_SYN:    event values are undefined
 *        EV_KEY:
 *        EV_LED:
 *            #define LED_NUML    0x00
 *            #define LED_CAPSL    0x01
 *            #define LED_SCROLL    0x02
 *            #define LED_COMPOSE    0x03
 *            #define LED_KAMA    0x04
 *            #define LED_SLEEP    0x05
 *            #define LED_SUSPEND    0x06
 *            #define LED_MUTE    0x07
 *            #define LED_MISC    0x08
 *            #define LED_MAIL    0x09
 *            #define LED_CHARGING    0x0A
 *            #define LED_MAX        0x0F
 */
static void handleOutputEvent(JNIEnv* env, jobject thiz, struct uhid_event *ev) {
    jclass clazz = (*env)->GetObjectClass(env, thiz);
    jmethodID methodId = (*env)->GetMethodID(env, clazz, "onOutputReportEv", "(III)V");
    LOGD("methodID: %x", methodId);

    int type = ev->u.output_ev.type;
    int code = ev->u.output_ev.code;
    int value = ev->u.output_ev.value;
    LOGD("type: %x, code: %x, value: %x", type, code, value);

    (*env)->CallVoidMethod(env, thiz, methodId, type, code, value);
}

jint Java_com_android_bluetooth_hogp_UhidDevice2_readEventNative(JNIEnv* env, jobject thiz, jint fd) {
    struct uhid_event ev;
    ssize_t ret;

    memset(&ev, 0, sizeof(ev));
    ret = read(fd, &ev, sizeof(ev));

    if (ret == 0) {
        fprintf(stderr, "Read HUP on uhid-cdev\n");
        return -EFAULT;
    } else if (ret < 0) {
        fprintf(stderr, "Cannot read uhid-cdev: %m\n");
        return -errno;
    } else if (ret != sizeof(ev)) {
        fprintf(stderr, "Invalid size read from uhid-dev: %ld != %lu\n",
            ret, sizeof(ev));
        return -EFAULT;
    }

    switch (ev.type) {
    case UHID_START:
        fprintf(stderr, "UHID_START from uhid-dev\n");
        break;
    case UHID_STOP:
        fprintf(stderr, "UHID_STOP from uhid-dev\n");
        break;
    case UHID_OPEN:
        fprintf(stderr, "UHID_OPEN from uhid-dev\n");
        break;
    case UHID_CLOSE:
        fprintf(stderr, "UHID_CLOSE from uhid-dev\n");
        break;
    case UHID_OUTPUT:
        handleOutputReport(env, thiz, &ev);
        fprintf(stderr, "UHID_OUTPUT from uhid-dev\n");
        break;
    case UHID_OUTPUT_EV:
        LOGD("UHID_OUTPUT_EV");
        handleOutputEvent(env, thiz, &ev);
        break;
    default:
        fprintf(stderr, "Invalid event from uhid-dev: %u\n", ev.type);
    }

    return 0;
}
