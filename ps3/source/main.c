/*
 * DS GAME Stick Diagnostic - PS3 native input prototype
 * Copyright (c) DS GAME - RMD
 *
 * Uses PSL1GHT libio pad APIs. This is an input/runtime foundation,
 * not yet the final on-screen dashboard or a verified release PKG.
 */
#include <io/pad.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

#define PORT_COUNT MAX_PORT_NUM
#define DRIFT_LIMIT 18
#define DRIFT_SAMPLE_FRAMES 180
#define VIBRATION_FRAMES 45

typedef struct {
    padData data;
    int valid;
    unsigned int drift_samples;
    long drift_sum_x;
    long drift_sum_y;
    unsigned int drift_peak;
    unsigned int vibration_frames;
    int vibration_latched;
} PadState;

static PadState pads[PORT_COUNT];

static unsigned int abs_delta(int a, int b) {
    return (unsigned int)(a > b ? a - b : b - a);
}

static void stop_vibration(unsigned int port) {
    padActParam act;
    memset(&act, 0, sizeof(act));
    (void)ioPadSetActDirect(port, &act);
    pads[port].vibration_frames = 0;
}

static void update_vibration(unsigned int port) {
    PadState *p = &pads[port];
    const int test_combo = p->data.BTN_L1 && p->data.BTN_R1 &&
                           p->data.BTN_CROSS;
    if (!test_combo)
        p->vibration_latched = 0;
    if (test_combo && !p->vibration_latched && p->vibration_frames == 0) {
        padActParam act;
        memset(&act, 0, sizeof(act));
        act.small_motor = 1;
        act.large_motor = 180;
        p->vibration_latched = 1;
        if (ioPadSetActDirect(port, &act) == 0)
            p->vibration_frames = VIBRATION_FRAMES;
    }
    if (p->vibration_frames > 0) {
        --p->vibration_frames;
        if (p->vibration_frames == 0)
            stop_vibration(port);
    }
    if (!p->valid)
        stop_vibration(port);
}

static void sample_drift(PadState *p) {
    const int x = (int)p->data.ANA_L_H;
    const int y = (int)p->data.ANA_L_V;
    const unsigned int dx = abs_delta(x, 128);
    const unsigned int dy = abs_delta(y, 128);
    const unsigned int peak = dx > dy ? dx : dy;

    if (peak > p->drift_peak)
        p->drift_peak = peak;
    p->drift_sum_x += x;
    p->drift_sum_y += y;
    ++p->drift_samples;

    if (p->drift_samples >= DRIFT_SAMPLE_FRAMES) {
        const int avg_x = (int)(p->drift_sum_x / p->drift_samples);
        const int avg_y = (int)(p->drift_sum_y / p->drift_samples);
        const unsigned int avg_delta = abs_delta(avg_x, 128) >
            abs_delta(avg_y, 128) ? abs_delta(avg_x, 128) :
                                    abs_delta(avg_y, 128);
        printf("[DS GAME] Drift observation PPU %u: center avg=(%d,%d), peak=%u, %s\n",
               (unsigned int)(p - pads), avg_x, avg_y, p->drift_peak,
               (avg_delta > DRIFT_LIMIT || p->drift_peak > DRIFT_LIMIT)
                   ? "CHECK STICK" : "within observation range");
        p->drift_samples = 0;
        p->drift_sum_x = 0;
        p->drift_sum_y = 0;
        p->drift_peak = 0;
    }
}

static void print_state(unsigned int port, const PadState *p,
                        unsigned int capability) {
    const padData *d = &p->data;
    printf("[DS GAME] Port %u | connected | X:%u O:%u SQ:%u TRI:%u "
           "Dpad:%u%u%u%u | L1:%u R1:%u L2:%u R2:%u L3:%u R3:%u "
           "Start:%u Select:%u\n",
           port, d->BTN_CROSS, d->BTN_CIRCLE, d->BTN_SQUARE,
           d->BTN_TRIANGLE, d->BTN_UP, d->BTN_RIGHT, d->BTN_DOWN,
           d->BTN_LEFT, d->BTN_L1, d->BTN_R1, d->BTN_L2, d->BTN_R2,
           d->BTN_L3, d->BTN_R3, d->BTN_START, d->BTN_SELECT);
    printf("[DS GAME] Analog L=(%u,%u) R=(%u,%u) | pressure:%s | rumble:%s\n",
           (unsigned int)d->ANA_L_H, (unsigned int)d->ANA_L_V,
           (unsigned int)d->ANA_R_H, (unsigned int)d->ANA_R_V,
           (capability & (1u << 1)) ? "available" : "not reported",
           (capability & (1u << 4)) ? "available" : "not reported");
    if (capability & (1u << 1))
        printf("[DS GAME] Pressure Cross:%u Circle:%u Square:%u Triangle:%u L2:%u R2:%u\\n",
               (unsigned int)d->PRE_CROSS, (unsigned int)d->PRE_CIRCLE,
               (unsigned int)d->PRE_SQUARE, (unsigned int)d->PRE_TRIANGLE,
               (unsigned int)d->PRE_L2, (unsigned int)d->PRE_R2);
}

int main(void) {
    padInfo2 info;
    unsigned int port;
    unsigned int frame = 0;

    memset(&info, 0, sizeof(info));
    memset(pads, 0, sizeof(pads));
    printf("\nDS GAME STICK DIAGNOSTIC - PS3\n");
    printf("DS GAME | Created by RMD\n");
    printf("Input prototype: DualShock 3 / PSL1GHT libpad\n");
    printf("Vibration test: hold L1 + R1 + CROSS (auto stop)\n");

    if (ioPadInit(PORT_COUNT) != 0) {
        printf("[ERROR] ioPadInit failed.\n");
        return 1;
    }

    for (;;) {
        if (ioPadGetInfo2(&info) == 0) {
            for (port = 0; port < PORT_COUNT; ++port) {
                const int connected = (info.port_status[port] & 1u) != 0;
                PadState *p = &pads[port];

                if (!connected) {
                    if (p->valid)
                        printf("[DS GAME] Controller disconnected on port %u\n", port);
                    p->valid = 0;
                    p->vibration_latched = 0;
                    p->drift_samples = 0;
                    p->drift_sum_x = 0;
                    p->drift_sum_y = 0;
                    p->drift_peak = 0;
                    stop_vibration(port);
                    continue;
                }

                {
                    padData fresh;
                    memset(&fresh, 0, sizeof(fresh));
                    if (ioPadGetData(port, &fresh) == 0 && fresh.len > 0) {
                        p->data = fresh;
                        if (!p->valid) {
                            p->valid = 1;
                            printf("[DS GAME] Controller connected on port %u\n", port);
                        }
                        print_state(port, p, info.device_capability[port]);
                        /* Count only fresh near-center reports with all digital
                           buttons released; never reuse a stale cached sample. */
                        if (!(p->data.BTN_CROSS || p->data.BTN_CIRCLE ||
                              p->data.BTN_SQUARE || p->data.BTN_TRIANGLE ||
                              p->data.BTN_UP || p->data.BTN_DOWN ||
                              p->data.BTN_LEFT || p->data.BTN_RIGHT ||
                              p->data.BTN_L1 || p->data.BTN_R1 ||
                              p->data.BTN_L2 || p->data.BTN_R2 ||
                              p->data.BTN_L3 || p->data.BTN_R3 ||
                              p->data.BTN_START || p->data.BTN_SELECT) &&
                            p->data.ANA_L_H >= 80 && p->data.ANA_L_H <= 176 &&
                            p->data.ANA_L_V >= 80 && p->data.ANA_L_V <= 176)
                            sample_drift(p);
                        else {
                            p->drift_samples = 0;
                            p->drift_sum_x = 0;
                            p->drift_sum_y = 0;
                            p->drift_peak = 0;
                        }
                    }
                }

                if (p->valid)
                    update_vibration(port);
            }
        }

        ++frame;
        (void)frame;
        usleep(16667);
    }

    /* Kept for completeness; normal runtime exits through the PS3 system menu. */
    for (port = 0; port < PORT_COUNT; ++port)
        stop_vibration(port);
    (void)ioPadEnd();
    return 0;
}
