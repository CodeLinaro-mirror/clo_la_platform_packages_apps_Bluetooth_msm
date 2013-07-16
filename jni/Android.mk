LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)

LOCAL_C_INCLUDES += $(LOCAL_PATH)/include
LOCAL_SRC_FILES := uhidNative.c \
                   uhid.c

LOCAL_SHARED_LIBRARIES := \
    libandroid_runtime \
    libnativehelper \
    libcutils \
    libutils \
    libhardware

LOCAL_LDLIBS := -llog

LOCAL_MODULE := libuhid_jni
LOCAL_MODULE_TAGS := optional

include $(BUILD_SHARED_LIBRARY)
