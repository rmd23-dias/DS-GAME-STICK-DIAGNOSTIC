/*
 * DS GAME Stick Diagnostic - native PS3 HDMI dashboard
 * Copyright (c) DS GAME - RMD
 * RSX/debug-font setup adapted from the PSL1GHT graphics samples.
 * Shader compilation uses the Cg toolkit supplied by the build runner.
 * The dashboard remains under hardware validation.
 */
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <malloc.h>
#include <ppu-types.h>
#include <sys/process.h>
#include <io/pad.h>
#include <rsx/rsx.h>
#include <sysutil/sysutil.h>
#include <sysutil/video.h>
#include "debugfont.h"
#include "rsxutil.h"

SYS_PROCESS_PARAM(1001, 0x100000);

#define PORTS 7
#define DRIFT_SAMPLES 180
#define DRIFT_LIMIT 18
#define VIBE_FRAMES 45

typedef struct {
    padData data;
    int connected;
    unsigned int samples;
    unsigned int peak;
    long sum_x, sum_y;
    int drift_ready;
    int drift_flag;
    int vibe_frames;
    int vibe_latched;
} Controller;

static Controller ctl[PORTS];
static volatile int running = 1;
static int nav_left_prev = 0, nav_right_prev = 0;

extern "C" {
static void sysutil_callback(u64 status, u64 param, void *userdata) {
    (void)param; (void)userdata;
    if (status == SYSUTIL_EXIT_GAME) running = 0;
}
}

static unsigned int abs_delta(int a, int b) {
    return (unsigned int)(a > b ? a-b : b-a);
}

static void stop_vibration(unsigned int port) {
    padActParam act;
    memset(&act, 0, sizeof(act));
    (void)ioPadSetActDirect(port, &act);
    ctl[port].vibe_frames = 0;
}

static void update_controller(unsigned int port, const padInfo2 *info) {
    Controller *p = &ctl[port];
    int connected = (info->port_status[port] & 1u) != 0;
    if (!connected) {
        if (p->connected) stop_vibration(port);
        p->connected = 0;
        p->samples = 0; p->sum_x = p->sum_y = 0; p->peak = 0;
        p->drift_ready = 0; p->drift_flag = 0; p->vibe_latched = 0;
        memset(&p->data, 0, sizeof(p->data));
        return;
    }

    padData fresh;
    memset(&fresh, 0, sizeof(fresh));
    if (ioPadGetData(port, &fresh) != 0 || fresh.len == 0) return;
    p->data = fresh;
    p->connected = 1;

    const int any_button = p->data.BTN_CROSS || p->data.BTN_CIRCLE ||
        p->data.BTN_SQUARE || p->data.BTN_TRIANGLE || p->data.BTN_UP ||
        p->data.BTN_DOWN || p->data.BTN_LEFT || p->data.BTN_RIGHT ||
        p->data.BTN_L1 || p->data.BTN_R1 || p->data.BTN_L2 ||
        p->data.BTN_R2 || p->data.BTN_L3 || p->data.BTN_R3 ||
        p->data.BTN_START || p->data.BTN_SELECT;

    const int lx = (int)p->data.ANA_L_H;
    const int ly = (int)p->data.ANA_L_V;
    const unsigned int dx = abs_delta(lx,128);
    const unsigned int dy = abs_delta(ly,128);
    const unsigned int peak = dx > dy ? dx : dy;

    if (!any_button && lx >= 80 && lx <= 176 && ly >= 80 && ly <= 176) {
        if (peak > p->peak) p->peak = peak;
        p->sum_x += lx; p->sum_y += ly; ++p->samples;
        if (p->samples >= DRIFT_SAMPLES) {
            int ax = (int)(p->sum_x / (long)p->samples);
            int ay = (int)(p->sum_y / (long)p->samples);
            unsigned int adx = abs_delta(ax,128), ady = abs_delta(ay,128);
            p->drift_flag = ((adx > ady ? adx : ady) > DRIFT_LIMIT) ||
                            (p->peak > DRIFT_LIMIT);
            p->drift_ready = 1;
            p->samples = 0; p->sum_x = p->sum_y = 0; p->peak = 0;
        }
    } else {
        p->samples = 0; p->sum_x = p->sum_y = 0; p->peak = 0;
    }

    const int test = p->data.BTN_L1 && p->data.BTN_R1 && p->data.BTN_CROSS;
    if (!test) p->vibe_latched = 0;
    if (test && !p->vibe_latched && p->vibe_frames == 0) {
        padActParam act;
        memset(&act,0,sizeof(act));
        act.small_motor = 1; act.large_motor = 180;
        p->vibe_latched = 1;
        if (ioPadSetActDirect(port,&act) == 0) p->vibe_frames = VIBE_FRAMES;
    }
}

/* Advance vibration timeout once per display loop, independent of pad-read success. */
static void tick_vibration(void) {
    for (unsigned int port = 0; port < PORTS; ++port) {
        Controller *p = &ctl[port];
        if (p->vibe_frames > 0 && --p->vibe_frames == 0)
            stop_vibration(port);
    }
}

static void set_draw_environment(void) {
    rsxSetColorMask(context, GCM_COLOR_MASK_B|GCM_COLOR_MASK_G|
                            GCM_COLOR_MASK_R|GCM_COLOR_MASK_A);
    rsxSetColorMaskMrt(context,0);
    u16 x=0,y=0,w=(u16)display_width,h=(u16)display_height;
    f32 scale[4]={w*0.5f,h*-0.5f,0.5f,0.0f};
    f32 offset[4]={w*0.5f,h*0.5f,0.5f,0.0f};
    rsxSetViewport(context,x,y,w,h,0.0f,1.0f,scale,offset);
    rsxSetScissor(context,x,y,w,h);
    rsxSetDepthTestEnable(context,GCM_TRUE);
    rsxSetDepthFunc(context,GCM_LESS);
    rsxSetDepthWriteEnable(context,1);
}

static void text_at(int x,int y,float r,float g,float b,const char *s) {
    /* Compact vertical layout keeps the dashboard inside 480-line modes. */
    if (display_height <= 480)
        y = (y * 3) / 4;
    DebugFont::setPosition(x,y);
    DebugFont::setColor(r,g,b,1.0f);
    DebugFont::print(s);
}

static void draw_dashboard(unsigned int selected) {
    char line[180];
    Controller *p = &ctl[selected];
    rsxSetClearColor(context,0x10152200);
    rsxSetClearDepthStencil(context,0xffffff00);
    rsxClearSurface(context,GCM_CLEAR_R|GCM_CLEAR_G|GCM_CLEAR_B|
                            GCM_CLEAR_A|GCM_CLEAR_Z);
    set_draw_environment();

    text_at(24,18,0.10f,0.78f,1.0f,"DS GAME  /  STICK DIAGNOSTIC");
    text_at(24,34,1.0f,0.20f,0.28f,"PLAYSTATION 3  -  RMD");
    text_at(24,58,0.95f,0.95f,0.98f,"CONTROLLER PORTS");
    for (unsigned int i=0;i<PORTS;i++) {
        sprintf(line,"P%u  %s",i,ctl[i].connected ? "CONNECTED" : "NOT CONNECTED");
        text_at(28+(int)(i%4)*150,76+(int)(i/4)*16,
                ctl[i].connected?0.10f:0.55f,
                ctl[i].connected?0.95f:0.55f,
                ctl[i].connected?0.55f:0.60f,line);
    }

    sprintf(line,"ACTIVE PORT: %u     %s",selected,p->connected?"DUALSHOCK / GAMEPAD READY":"WAITING FOR CONTROLLER");
    text_at(24,124,0.10f,0.78f,1.0f,line);
    text_at(24,148,0.95f,0.95f,0.98f,"DIGITAL BUTTON TEST");
    sprintf(line,"CROSS [%c]  CIRCLE [%c]  SQUARE [%c]  TRIANGLE [%c]",
        p->data.BTN_CROSS?'X':' ',p->data.BTN_CIRCLE?'X':' ',
        p->data.BTN_SQUARE?'X':' ',p->data.BTN_TRIANGLE?'X':' ');
    text_at(28,168,0.90f,0.90f,0.94f,line);
    sprintf(line,"UP [%c] DOWN [%c] LEFT [%c] RIGHT [%c]   L1 [%c] R1 [%c] L2 [%c] R2 [%c]",
        p->data.BTN_UP?'X':' ',p->data.BTN_DOWN?'X':' ',
        p->data.BTN_LEFT?'X':' ',p->data.BTN_RIGHT?'X':' ',
        p->data.BTN_L1?'X':' ',p->data.BTN_R1?'X':' ',
        p->data.BTN_L2?'X':' ',p->data.BTN_R2?'X':' ');
    text_at(28,184,0.90f,0.90f,0.94f,line);
    sprintf(line,"L3 [%c] R3 [%c] START [%c] SELECT [%c]",
        p->data.BTN_L3?'X':' ',p->data.BTN_R3?'X':' ',
        p->data.BTN_START?'X':' ',p->data.BTN_SELECT?'X':' ');
    text_at(28,200,0.90f,0.90f,0.94f,line);

    text_at(24,236,0.95f,0.95f,0.98f,"ANALOG STICK LIVE VALUES  (CENTER TARGET: 128,128)");
    sprintf(line,"LEFT  X:%3u  Y:%3u",p->data.ANA_L_H,p->data.ANA_L_V);
    text_at(28,256,0.10f,0.82f,1.0f,line);
    sprintf(line,"RIGHT X:%3u  Y:%3u",p->data.ANA_R_H,p->data.ANA_R_V);
    text_at(28,272,0.10f,0.82f,1.0f,line);

    text_at(24,310,0.95f,0.95f,0.98f,"LEFT STICK DRIFT OBSERVATION");
    if (p->drift_ready)
        text_at(28,330,p->drift_flag?1.0f:0.10f,p->drift_flag?0.25f:0.95f,0.55f,
                p->drift_flag?"CHECK STICK - OFFSET OBSERVED":"NO LARGE OFFSET OBSERVED");
    else {
        sprintf(line,"Sampling neutral reports: %u / %u  (release all buttons, leave stick untouched)",
                p->samples,DRIFT_SAMPLES);
        text_at(28,330,0.92f,0.78f,0.28f,line);
    }
    text_at(24,366,0.95f,0.95f,0.98f,"VIBRATION TEST");
    text_at(28,386,0.10f,0.82f,1.0f,"HOLD L1 + R1 + CROSS  /  MOTOR AUTO-STOPS AFTER ABOUT 0.75 SEC");
    sprintf(line,"Motor test: %s",p->vibe_frames?"ACTIVE":"READY");
    text_at(28,402,p->vibe_frames?0.10f:0.65f,p->vibe_frames?1.0f:0.85f,0.65f,line);

    text_at(24,452,0.95f,0.95f,0.98f,"PRESSURE / CAPABILITY");
    sprintf(line,"Pressure Cross:%3u Circle:%3u Square:%3u Triangle:%3u L2:%3u R2:%3u",
        p->data.PRE_CROSS,p->data.PRE_CIRCLE,p->data.PRE_SQUARE,
        p->data.PRE_TRIANGLE,p->data.PRE_L2,p->data.PRE_R2);
    text_at(28,472,0.85f,0.85f,0.90f,line);
    text_at(24,524,0.70f,0.72f,0.78f,"NOTE: DRIFT IS AN OBSERVATION, NOT A HARDWARE CALIBRATION OR FINAL DIAGNOSIS.");
    text_at(24,544,0.70f,0.72f,0.78f,"D-PAD LEFT/RIGHT: SELECT PORT   |   PS BUTTON: EXIT TO XMB");
    text_at(24,570,0.10f,0.78f,1.0f,"DS GAME  -  CREATED BY RMD");

    flip();
}

int main(void) {
    void *host_addr = memalign(HOST_ADDR_ALIGNMENT,HOSTBUFFER_SIZE);
    if (!host_addr) return 1;
    memset(ctl,0,sizeof(ctl));
    init_screen(host_addr,HOSTBUFFER_SIZE);
    DebugFont::init();
    DebugFont::setScreenRes(display_width,display_height);
    setRenderTarget(curr_fb);
    if (ioPadInit(PORTS) != 0) return 2;
    sysUtilRegisterCallback(0,sysutil_callback,NULL);

    unsigned int selected=0;
    while (running) {
        sysUtilCheckCallback();
        padInfo2 info;
        memset(&info,0,sizeof(info));
        if (ioPadGetInfo2(&info)==0) {
            for (unsigned int i=0;i<PORTS;i++) update_controller(i,&info);
        }
        /* Timeout advances even if ioPadGetInfo2/ioPadGetData temporarily fails. */
        tick_vibration();
        /* First connected pad controls the diagnostic port selector. */
        int nav_left = 0, nav_right = 0;
        for (unsigned int i=0;i<PORTS;i++) {
            if (ctl[i].connected) {
                nav_left = ctl[i].data.BTN_LEFT;
                nav_right = ctl[i].data.BTN_RIGHT;
                break;
            }
        }
        if (nav_left && !nav_left_prev && selected>0) selected--;
        else if (nav_right && !nav_right_prev && selected+1<PORTS) selected++;
        nav_left_prev = nav_left;
        nav_right_prev = nav_right;
        draw_dashboard(selected);
        usleep(16667);
    }
    for (unsigned int i=0;i<PORTS;i++) stop_vibration(i);
    ioPadEnd();
    DebugFont::shutdown();
    return 0;
}
