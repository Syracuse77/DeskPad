// Modified by Syracuse77 for DeX Touch Pro.
// Copyright 2026 Paul Gratz
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// Modifications Copyright 2026 Tohya Sugano.

// Modified for DeX Touch Pro mouse validation.

#include <jni.h>
#include <android/log.h>
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <linux/uhid.h>
#include <linux/uinput.h>
#include <poll.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <unistd.h>

namespace {
int mouseFd = -1;
bool useUhid = false;
uint8_t hidButtons = 0;
constexpr char mouseName[] = "DeX Touch Pro uinput";
constexpr char hidName[] = "DeX Touch Pro UHID";
constexpr char portFormat[] = "dextouchpro:%d";
constexpr uint16_t vendor = 0x1234;

// Three buttons, 16-bit relative X/Y, and 8-bit vertical and horizontal wheels.
constexpr uint8_t mouseDescriptor[] = {
    0x05, 0x01, 0x09, 0x02, 0xa1, 0x01, 0x09, 0x01, 0xa1, 0x00,
    0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01,
    0x95, 0x03, 0x75, 0x01, 0x81, 0x02, 0x95, 0x01, 0x75, 0x05, 0x81, 0x03,
    0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x16, 0x01, 0x80, 0x26, 0xff, 0x7f,
    0x75, 0x10, 0x95, 0x02, 0x81, 0x06,
    0x09, 0x38, 0x15, 0x81, 0x25, 0x7f, 0x75, 0x08, 0x95, 0x01, 0x81, 0x06,
    0x05, 0x0c, 0x0a, 0x38, 0x02, 0x81, 0x06, 0xc0, 0xc0,
};

int writeExact(int fd, const void* bytes, size_t length) {
    ssize_t result;
    do {
        result = write(fd, bytes, length);
    } while (result < 0 && errno == EINTR);
    if (result < 0) return -errno;
    return static_cast<size_t>(result) == length ? 0 : -EIO;
}

int setupUinput(int fd) {
    char port[64];
    snprintf(port, sizeof(port), portFormat, getpid());
    if (ioctl(fd, UI_SET_PHYS, port) < 0) return -errno;

    const unsigned int caps[][2] = {
        {UI_SET_EVBIT, EV_KEY}, {UI_SET_EVBIT, EV_REL},
        {UI_SET_RELBIT, REL_X}, {UI_SET_RELBIT, REL_Y},
        {UI_SET_RELBIT, REL_WHEEL}, {UI_SET_RELBIT, REL_HWHEEL},
        {UI_SET_KEYBIT, BTN_LEFT}, {UI_SET_KEYBIT, BTN_RIGHT}, {UI_SET_KEYBIT, BTN_MIDDLE},
    };
    for (const auto& cap : caps) {
        if (ioctl(fd, cap[0], cap[1]) < 0) return -errno;
    }

    uinput_user_dev device{};
    memcpy(device.name, mouseName, sizeof(mouseName));
    device.id = {BUS_USB, vendor, 0x4458, 1};
    int result = writeExact(fd, &device, sizeof(device));
    if (result != 0) return result;
    return ioctl(fd, UI_DEV_CREATE) < 0 ? -errno : 0;
}

int setupUhid(int fd) {
    uhid_event event{};
    event.type = UHID_CREATE2;
    auto& device = event.u.create2;
    memcpy(device.name, hidName, sizeof(hidName));
    snprintf(reinterpret_cast<char*>(device.phys), sizeof(device.phys), portFormat, getpid());
    device.rd_size = sizeof(mouseDescriptor);
    device.bus = BUS_VIRTUAL;
    device.vendor = vendor;
    device.product = 0x4459;
    device.version = 1;
    memcpy(device.rd_data, mouseDescriptor, sizeof(mouseDescriptor));
    return writeExact(fd, &event, sizeof(event));
}

constexpr input_event inputEvent(uint16_t type, uint16_t code, int32_t value) {
    input_event event{};
    event.type = type;
    event.code = code;
    event.value = value;
    return event;
}

int sendHidReport(int dx, int dy, int horizontal = 0, int vertical = 0) {
    uint16_t x = static_cast<uint16_t>(dx);
    uint16_t y = static_cast<uint16_t>(dy);
    uhid_event event{};
    event.type = UHID_INPUT2;
    auto& report = event.u.input2;
    report.size = 7;
    report.data[0] = hidButtons;
    report.data[1] = static_cast<uint8_t>(x);
    report.data[2] = static_cast<uint8_t>(x >> 8);
    report.data[3] = static_cast<uint8_t>(y);
    report.data[4] = static_cast<uint8_t>(y >> 8);
    report.data[5] = static_cast<uint8_t>(vertical);
    report.data[6] = static_cast<uint8_t>(horizontal);
    return writeExact(mouseFd, &event, sizeof(event));
}

void closeMouse() {
    if (mouseFd < 0) return;
    if (!useUhid) ioctl(mouseFd, UI_DEV_DESTROY);
    close(mouseFd);
    mouseFd = -1;
    hidButtons = 0;
}
}

extern "C" {
JNIEXPORT jint JNICALL Java_com_tohyas_deskpad_UinputNative_openMouse(JNIEnv*, jclass, jboolean uhid) {
    closeMouse();
    const int flags = uhid ? O_RDWR : O_WRONLY;
    const char* path = uhid ? "/dev/uhid" : "/dev/uinput";
    int fd = open(path, flags | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) {
        const int error = errno;
        __android_log_print(ANDROID_LOG_ERROR, "DeXTouchPro", "open %s: errno=%d", path, error);
        return -error;
    }
    const int result = uhid ? setupUhid(fd) : setupUinput(fd);
    if (result != 0) {
        __android_log_print(ANDROID_LOG_ERROR, "DeXTouchPro", "setup %s: errno=%d", path, -result);
        close(fd);
        return result;
    }
    mouseFd = fd;
    useUhid = uhid;
    return 0;
}

JNIEXPORT jint JNICALL Java_com_tohyas_deskpad_UinputNative_moveMouse(JNIEnv*, jclass, jint dx, jint dy) {
    if (mouseFd < 0) return -ENODEV;
    if (useUhid) return sendHidReport(dx, dy);
    const input_event events[] = {
        inputEvent(EV_REL, REL_X, dx), inputEvent(EV_REL, REL_Y, dy),
        inputEvent(EV_SYN, SYN_REPORT, 0),
    };
    return writeExact(mouseFd, events, sizeof(events));
}

JNIEXPORT jint JNICALL Java_com_tohyas_deskpad_UinputNative_scrollMouse(JNIEnv*, jclass, jint horizontal, jint vertical) {
    if (mouseFd < 0) return -ENODEV;
    if (useUhid) return sendHidReport(0, 0, horizontal, vertical);
    const input_event events[] = {
        inputEvent(EV_REL, REL_HWHEEL, horizontal), inputEvent(EV_REL, REL_WHEEL, vertical),
        inputEvent(EV_SYN, SYN_REPORT, 0),
    };
    return writeExact(mouseFd, events, sizeof(events));
}

JNIEXPORT jint JNICALL Java_com_tohyas_deskpad_UinputNative_button(JNIEnv*, jclass, jboolean right, jboolean down) {
    if (mouseFd < 0) return -ENODEV;
    if (useUhid) {
        const uint8_t mask = right ? 2 : 1;
        hidButtons = down ? (hidButtons | mask) : (hidButtons & ~mask);
        return sendHidReport(0, 0);
    }
    const input_event events[] = {
        inputEvent(EV_KEY, right ? BTN_RIGHT : BTN_LEFT, down ? 1 : 0),
        inputEvent(EV_SYN, SYN_REPORT, 0),
    };
    return writeExact(mouseFd, events, sizeof(events));
}

JNIEXPORT void JNICALL Java_com_tohyas_deskpad_UinputNative_closeMouse(JNIEnv*, jclass) {
    closeMouse();
}

JNIEXPORT jint JNICALL Java_com_tohyas_deskpad_UinputNative_openTouch(
        JNIEnv* env, jclass, jstring path, jstring name, jint vendorId, jint productId, jintArray axes, jboolean exclusive) {
    if (env->GetArrayLength(axes) != 5) return -EINVAL;
    const char* devicePath = env->GetStringUTFChars(path, nullptr);
    if (devicePath == nullptr) return -ENOMEM;
    const int fd = open(devicePath, O_RDONLY | O_NONBLOCK | O_CLOEXEC | O_NOFOLLOW);
    const int openError = errno;
    env->ReleaseStringUTFChars(path, devicePath);
    if (fd < 0) return -openError;

    auto fail = [fd](int error) {
        close(fd);
        return -error;
    };
    input_id identity{};
    unsigned char properties[(INPUT_PROP_MAX + 8) / 8]{};
    char actualName[256]{};
    if (ioctl(fd, EVIOCGID, &identity) < 0 ||
            ioctl(fd, EVIOCGPROP(sizeof(properties)), properties) < 0 ||
            ioctl(fd, EVIOCGNAME(sizeof(actualName) - 1), actualName) < 0) return fail(errno);

    const char* expectedName = env->GetStringUTFChars(name, nullptr);
    if (expectedName == nullptr) return fail(ENOMEM);
    const bool matches = strcmp(actualName, expectedName) == 0;
    env->ReleaseStringUTFChars(name, expectedName);
    const bool direct = (properties[INPUT_PROP_DIRECT / 8] & (1u << (INPUT_PROP_DIRECT % 8))) != 0;
    if (!matches || !direct || identity.bustype != BUS_USB ||
            identity.vendor != vendorId || identity.product != productId) return fail(ENODEV);

    input_absinfo x{}, y{}, slots{}, tracking{};
    if (ioctl(fd, EVIOCGABS(ABS_MT_POSITION_X), &x) < 0 ||
            ioctl(fd, EVIOCGABS(ABS_MT_POSITION_Y), &y) < 0 ||
            ioctl(fd, EVIOCGABS(ABS_MT_SLOT), &slots) < 0 ||
            ioctl(fd, EVIOCGABS(ABS_MT_TRACKING_ID), &tracking) < 0) return fail(ENOTSUP);
    if (x.maximum <= x.minimum || y.maximum <= y.minimum ||
            slots.minimum != 0 || slots.maximum < 1 || slots.maximum >= 32) return fail(ENOTSUP);

    // Start from a quiescent device so the system gets the final lift of any previous touch.
    int32_t ids[33]{ABS_MT_TRACKING_ID};
    const size_t bytes = static_cast<size_t>(slots.maximum + 2) * sizeof(ids[0]);
    if (ioctl(fd, EVIOCGMTSLOTS(bytes), ids) < 0) return fail(errno);
    for (int index = 1; index <= slots.maximum + 1; ++index) {
        if (ids[index] >= 0) return fail(EBUSY);
    }
    if (exclusive && ioctl(fd, EVIOCGRAB, 1) < 0) return fail(errno);
    const jint limits[] = {x.minimum, x.maximum, y.minimum, y.maximum, slots.value};
    env->SetIntArrayRegion(axes, 0, 5, limits);
    return fd;
}

JNIEXPORT jint JNICALL Java_com_tohyas_deskpad_UinputNative_readTouch(
        JNIEnv* env, jclass, jint fd, jintArray values) {
    pollfd source{fd, POLLIN, 0};
    const int result = poll(&source, 1, 25);
    if (result < 0) return errno == EINTR ? 0 : -errno;
    if (result == 0) return 0;
    if (source.revents & (POLLERR | POLLHUP | POLLNVAL)) return -ENODEV;
    input_event events[32];
    const jint capacity = env->GetArrayLength(values) / 3;
    const size_t count = capacity < 32 ? static_cast<size_t>(capacity) : 32;
    if (count == 0) return -EINVAL;
    const ssize_t bytes = read(fd, events, sizeof(input_event) * count);
    if (bytes < 0) return errno == EAGAIN || errno == EINTR ? 0 : -errno;
    if (bytes == 0 || bytes % sizeof(input_event) != 0) return -EIO;
    const int items = bytes / sizeof(input_event);
    jint packed[96];
    for (int index = 0; index < items; ++index) {
        packed[index * 3] = events[index].type;
        packed[index * 3 + 1] = events[index].code;
        packed[index * 3 + 2] = events[index].value;
    }
    env->SetIntArrayRegion(values, 0, items * 3, packed);
    return items;
}

JNIEXPORT void JNICALL Java_com_tohyas_deskpad_UinputNative_closeTouch(JNIEnv*, jclass, jint fd) {
    close(fd);
}
}
