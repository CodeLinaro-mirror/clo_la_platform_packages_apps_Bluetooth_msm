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

#include <errno.h>
#include <fcntl.h>
#include <poll.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <termios.h>
#include <unistd.h>
#include <string.h>
#include <sys/types.h>
#include <sys/stat.h>
#include "uhid.h"

int uhid_event(int fd)
{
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


int uhid_write(int fd, const struct uhid_event *ev)
{
    ssize_t ret;

    ret = write(fd, ev, sizeof(*ev));
    if (ret < 0) {
        fprintf(stderr, "Cannot write to uhid: %m\n");
        return -errno;
    } else if (ret != sizeof(*ev)) {
        fprintf(stderr, "Wrong size written to uhid: %ld != %lu\n",
            ret, sizeof(ev));
        return -EFAULT;
    } else {
        return 0;
    }
}

/**
 * all information should be passed in, instead of fixed
    - name
    - vendor
    - vendor
    - product
    - version
    - country
    To do ...
 */
int uhid_create(int fd, int length, unsigned char *rdesc)
{
    struct uhid_event ev;

    memset(&ev, 0, sizeof(ev));
    ev.type = UHID_CREATE;
    strcpy((char*)ev.u.create.name, "test-uhid-device");
    ev.u.create.rd_data = rdesc;
    ev.u.create.rd_size = length;
    ev.u.create.bus = BUS_BLUETOOTH;
    ev.u.create.vendor = 0x15d9;
    ev.u.create.product = 0x0a37;
    ev.u.create.version = 0;
    ev.u.create.country = 0;

    return uhid_write(fd, &ev);
}

void uhid_destroy(int fd)
{
    struct uhid_event ev;

    memset(&ev, 0, sizeof(ev));
    ev.type = UHID_DESTROY;

    uhid_write(fd, &ev);
}

int uhid_send_event(int fd, int type, int rid, unsigned char *buf, int length)
{
    struct uhid_event ev;

    memset(&ev, 0, sizeof(ev));
    ev.type = type;
    ev.u.input.size = length + 1;

    ev.u.input.data[0] = rid;
    memcpy(&(ev.u.input.data[1]), buf, length);

    return uhid_write(fd, &ev);
}

