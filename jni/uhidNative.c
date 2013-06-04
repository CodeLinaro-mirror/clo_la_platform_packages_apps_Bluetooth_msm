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

//#define LOGD(fmt, args...) __android_log_print(ANDROID_LOG_DEBUG, "uhidNative", fmt, ##args)
#define LOGD(fmt, args...)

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

void Java_com_android_bluetooth_hogp_UhidDevice2_reportNative(JNIEnv* env, jobject thiz, jint fd, jint id, jbyteArray reportArray) {
    unsigned char report[1000];
    int length;

    length = (*env)->GetArrayLength(env, reportArray);
    (*env)->GetByteArrayRegion(env, reportArray, 0, length, (jbyte*)(&report[0]));

    uhid_send_event(fd,  id, report, length);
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

static void handleOutputEvent(JNIEnv* env, jobject thiz, struct uhid_event *ev) {
    jclass clazz = (*env)->GetObjectClass(env, thiz);
    jmethodID methodId = (*env)->GetMethodID(env, clazz, "onOutputEvent", "(III)V");

    (*env)->CallVoidMethod(env, thiz, methodId, ev->u.output_ev.type, ev->u.output_ev.code, ev->u.output_ev.value);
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
        fprintf(stderr, "UHID_OUTPUT_EV from uhid-dev\n");
        break;
    default:
        fprintf(stderr, "Invalid event from uhid-dev: %u\n", ev.type);
    }

    return 0;
}
