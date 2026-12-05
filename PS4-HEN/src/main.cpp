#include <SDL2/SDL.h>
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>

static constexpr int W = 1280, H = 720;
static constexpr float DZ = 0.12f;
static constexpr float DRIFT = 0.03f;
static SDL_Window* window = nullptr;
static SDL_Renderer* renderer = nullptr;
static SDL_GameController* pad = nullptr;
static bool running = true;
static bool rumbleActive = false;
static Uint32 rumbleUntil = 0;
static int page = 0;
static bool leftSectors[36] = {};
static bool rightSectors[36] = {};
static float leftMaxRadius = 0.0f, rightMaxRadius = 0.0f;

static void color(Uint8 r, Uint8 g, Uint8 b, Uint8 a=255) { SDL_SetRenderDrawColor(renderer,r,g,b,a); }
static void rect(int x,int y,int w,int h, Uint8 r,Uint8 g,Uint8 b, bool fill=true) {
    color(r,g,b); SDL_Rect q{x,y,w,h}; if(fill) SDL_RenderFillRect(renderer,&q); else SDL_RenderDrawRect(renderer,&q);
}
static void line(int x1,int y1,int x2,int y2, Uint8 r,Uint8 g,Uint8 b) {
    color(r,g,b); SDL_RenderDrawLine(renderer,x1,y1,x2,y2);
}
// Tiny 5x7 uppercase font: enough for a legible, asset-free homebrew UI.
static const unsigned char* glyph(char c) {
    static const unsigned char blank[7]={0,0,0,0,0,0,0};
    static const unsigned char font[][7]={
      {14,17,17,31,17,17,17},{30,17,17,30,17,17,30},{14,17,16,16,16,17,14},
      {30,17,17,17,17,17,30},{31,16,16,30,16,16,31},{31,16,16,30,16,16,16},
      {14,17,16,23,17,17,15},{17,17,17,31,17,17,17},{14,4,4,4,4,4,14},
      {7,2,2,2,18,18,12},{17,18,20,24,20,18,17},{16,16,16,16,16,16,31},
      {17,27,21,21,17,17,17},{17,25,21,19,17,17,17},{14,17,17,17,17,17,14},
      {30,17,17,30,16,16,16},{14,17,17,17,21,18,13},{30,17,17,30,20,18,17},
      {15,16,16,14,1,1,30},{31,4,4,4,4,4,4},{17,17,17,17,17,17,14},
      {17,17,17,17,17,10,4},{17,17,17,21,21,21,10},{17,17,10,4,10,17,17},
      {17,17,10,4,4,4,4},{31,1,2,4,8,16,31},
      {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},
      {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
      {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
      {14,17,17,15,1,1,14}
    };
    if(c>='A'&&c<='Z') return font[c-'A'];
    if(c>='0'&&c<='9') return font[26+c-'0'];
    return blank;
}
static void text(int x,int y,const char* s,int scale, Uint8 r,Uint8 g,Uint8 b) {
    color(r,g,b);
    for(;*s;++s,x+=6*scale) {
      const auto* p=glyph(*s);
      for(int row=0;row<7;++row) for(int col=0;col<5;++col)
        if(p[row]&(1<<(4-col))) { SDL_Rect q{x+col*scale,y+row*scale,scale,scale}; SDL_RenderFillRect(renderer,&q); }
    }
}
static void panel(int x,int y,int w,int h,const char* title) {
    rect(x,y,w,h,20,32,52); rect(x,y,w,h,36,104,150,false);
    text(x+18,y+16,title,2,80,220,255);
}
static float axis(SDL_GameControllerAxis a) {
    if(!pad) return 0.0f;
    return std::max(-1.0f, std::min(1.0f, SDL_GameControllerGetAxis(pad,a)/32767.0f));
}
static void trackSweep(float x, float y, bool sectors[36], float& maxRadius) {
    const float mag = std::min(1.0f, std::sqrt(x*x + y*y));
    maxRadius = std::max(maxRadius, mag);
    if (mag > DZ) {
        float angle = std::atan2(y, x);
        if (angle < 0.0f) angle += 6.28318530718f;
        int sector = (int)(angle * (36.0f / 6.28318530718f));
        if (sector < 0) sector = 0;
        if (sector > 35) sector = 35;
        sectors[sector] = true;
    }
}
static int sectorCount(const bool sectors[36]) {
    int count = 0;
    for (int i=0;i<36;++i) if (sectors[i]) ++count;
    return count;
}
static void stick(int cx,int cy,int radius, SDL_GameControllerAxis ax, SDL_GameControllerAxis ay, const char* title, bool sectors[36], float& maxRadius) {
    panel(cx-radius-34,cy-radius-52,2*radius+68,2*radius+110,title);
    color(70,95,120);
    int lastX=cx+radius, lastY=cy;
    for(int i=1;i<=96;++i) {
      float a=i*6.28318530718f/96.0f;
      int nx=cx+(int)(std::cos(a)*radius), ny=cy+(int)(std::sin(a)*radius);
      SDL_RenderDrawLine(renderer,lastX,lastY,nx,ny); lastX=nx; lastY=ny;
    }
    color(52,72,92); SDL_RenderDrawLine(renderer,cx-radius,cy,cx+radius,cy); SDL_RenderDrawLine(renderer,cx,cy-radius,cx,cy+radius);
    float x=axis(ax), y=axis(ay); float mag=std::sqrt(x*x+y*y); trackSweep(x,y,sectors,maxRadius);
    color(30,130,160); SDL_Rect dz{cx-(int)(radius*DZ),cy-(int)(radius*DZ),(int)(2*radius*DZ),(int)(2*radius*DZ)}; SDL_RenderDrawRect(renderer,&dz);
    float shown=mag<=DZ?0.0f:(mag-DZ)/(1.0f-DZ);
    float px=cx+x*radius*shown, py=cy+y*radius*shown;
    color(30,220,255); SDL_Rect dot{(int)px-8,(int)py-8,16,16}; SDL_RenderFillRect(renderer,&dot);
    char buf[96]; std::snprintf(buf,sizeof(buf),"X %+.2f  Y %+.2f",x,y); text(cx-radius,cy+radius+20,buf,1,220,235,245);
    std::snprintf(buf,sizeof(buf),"DRIFT %s  R %.2f",mag>=DRIFT?"YES":"NO",mag); text(cx-radius,cy-radius-34,buf,1,mag>=DRIFT?255:110,mag>=DRIFT?190:220,220);
    std::snprintf(buf,sizeof(buf),"SWEEP %d/36  MAX %.0f%%",sectorCount(sectors),(int)(maxRadius*100.0f));
    text(cx-radius,cy+radius+36,buf,1,120,220,245);
}
static void buttonBox(int x,int y,const char* label, SDL_GameControllerButton b) {
    bool on=pad&&SDL_GameControllerGetButton(pad,b);
    rect(x,y,112,52,on?18:35,on?150:52,on?190:72);
    rect(x,y,112,52,65,135,165,false); text(x+12,y+20,label,2,245,250,255);
}
static void bar(int x,int y,const char* label, SDL_GameControllerAxis a) {
    int16_t raw=pad?SDL_GameControllerGetAxis(pad,a):0;
    float v=std::max(0.0f,raw/32767.0f);
    text(x,y,label,2,210,230,245); rect(x,y+25,260,18,35,53,72);
    rect(x,y+25,(int)(260*v),18,30,190,225);
    char n[32]; std::snprintf(n,sizeof(n),"%d%%",(int)(v*100)); text(x+278,y+28,n,1,255,255,255);
}
static void draw() {
    color(7,13,25); SDL_RenderClear(renderer);
    text(42,28,"DS GAME",4,55,205,255);
    text(42,76,"PS4 HEN CONTROLLER TESTER",2,225,240,255);
    text(900,38,pad?"CONTROLLER CONNECTED":"WAITING FOR CONTROLLER",2,pad?80:255,pad?230:180,130);
    const char* tabs[]={"BUTTON TEST","ANALOG TEST","L2 R2 TEST","TOUCHPAD","VIBRATION"};
    for(int i=0;i<5;++i) {
      int x=42+i*238; rect(x,125,220,48,page==i?25:18,page==i?110:42,page==i?145:62);
      text(x+16,143,tabs[i],1,245,250,255);
    }
    if(page==0) {
      panel(42,205,1196,450,"BUTTON INPUT");
      buttonBox(160,290,"CROSS",SDL_CONTROLLER_BUTTON_A); buttonBox(290,290,"CIRCLE",SDL_CONTROLLER_BUTTON_B);
      buttonBox(420,290,"SQUARE",SDL_CONTROLLER_BUTTON_X); buttonBox(550,290,"TRIANGLE",SDL_CONTROLLER_BUTTON_Y);
      buttonBox(160,380,"L1",SDL_CONTROLLER_BUTTON_LEFTSHOULDER); buttonBox(290,380,"R1",SDL_CONTROLLER_BUTTON_RIGHTSHOULDER);
      buttonBox(420,380,"L3",SDL_CONTROLLER_BUTTON_LEFTSTICK); buttonBox(550,380,"R3",SDL_CONTROLLER_BUTTON_RIGHTSTICK);
      buttonBox(680,290,"UP",SDL_CONTROLLER_BUTTON_DPAD_UP); buttonBox(810,290,"DOWN",SDL_CONTROLLER_BUTTON_DPAD_DOWN);
      buttonBox(680,380,"LEFT",SDL_CONTROLLER_BUTTON_DPAD_LEFT); buttonBox(810,380,"RIGHT",SDL_CONTROLLER_BUTTON_DPAD_RIGHT);
      buttonBox(940,290,"BACK",SDL_CONTROLLER_BUTTON_BACK); buttonBox(1070,290,"START",SDL_CONTROLLER_BUTTON_START);
      buttonBox(940,380,"PS",SDL_CONTROLLER_BUTTON_GUIDE);
      text(160,500,"PRESS EACH BUTTON TO CHECK THE LIVE RESPONSE",2,160,205,225);
    } else if(page==1) {
      stick(345,390,125,SDL_CONTROLLER_AXIS_LEFTX,SDL_CONTROLLER_AXIS_LEFTY,"LEFT STICK",leftSectors,leftMaxRadius);
      stick(930,390,125,SDL_CONTROLLER_AXIS_RIGHTX,SDL_CONTROLLER_AXIS_RIGHTY,"RIGHT STICK",rightSectors,rightMaxRadius);
      text(420,650,"SWEEP COUNTS REAL INPUT DIRECTIONS ONLY - PRESS R TO RESET",1,170,210,230);
    } else if(page==2) {
      panel(90,230,1100,370,"TRIGGER INPUT");
      bar(180,340,"L2",SDL_CONTROLLER_AXIS_TRIGGERLEFT); bar(180,440,"R2",SDL_CONTROLLER_AXIS_TRIGGERRIGHT);
      text(180,530,"PERCENTAGE IS AVAILABLE ONLY WHEN THE CONTROLLER REPORTS ANALOG VALUES",1,170,210,230);
    } else if(page==3) {
      panel(90,230,1100,370,"TOUCHPAD");
      text(160,340,"TOUCHPAD CONTACT DATA DEPENDS ON THE CONTROLLER API",2,220,235,245);
      text(160,400,"IF THIS CONTROLLER DOES NOT EXPOSE IT, THE DATA IS UNAVAILABLE",1,160,205,225);
      text(160,470,"TOUCHPAD CLICK MAY APPEAR AS A STANDARD BUTTON ON SOME DEVICES",1,160,205,225);
    } else {
      panel(90,230,1100,370,"VIBRATION TEST");
      text(160,330,"PRESS X TO TEST A SHORT VIBRATION",2,220,235,245);
      text(160,390,"VIBRATION SUPPORT DEPENDS ON CONTROLLER AND SYSTEM API",1,160,205,225);
      text(160,470,rumbleActive?"VIBRATION ACTIVE":"READY",2,rumbleActive?80:150,rumbleActive?230:210,230);
    }
    text(42,680,"DEVELOPED BY DS GAME  |  CREATED BY RMD",1,105,145,175);
    SDL_RenderPresent(renderer);
}
int main(int argc,char** argv) {
    if(SDL_Init(SDL_INIT_VIDEO|SDL_INIT_GAMECONTROLLER|SDL_INIT_HAPTIC)<0) return 1;
    window=SDL_CreateWindow("DS GAME PS4 HEN Controller Tester",SDL_WINDOWPOS_CENTERED,SDL_WINDOWPOS_CENTERED,W,H,SDL_WINDOW_SHOWN);
    if(!window) return 2;
    renderer=SDL_CreateRenderer(window,-1,SDL_RENDERER_ACCELERATED|SDL_RENDERER_PRESENTVSYNC);
    if(!renderer) renderer=SDL_CreateRenderer(window,-1,SDL_RENDERER_SOFTWARE);
    if(!renderer) return 3;
    for(int i=0;i<SDL_NumJoysticks();++i) if(SDL_IsGameController(i)){ pad=SDL_GameControllerOpen(i); if(pad) break; }
    while(running) {
      SDL_Event e;
      while(SDL_PollEvent(&e)) {
        if(e.type==SDL_QUIT) running=false;
        if(e.type==SDL_CONTROLLERDEVICEADDED&&!pad) pad=SDL_GameControllerOpen(e.cdevice.which);
        if(e.type==SDL_CONTROLLERDEVICEREMOVED&&pad) { SDL_GameControllerClose(pad); pad=nullptr; }
        if(e.type==SDL_KEYDOWN) {
          if(e.key.keysym.sym==SDLK_ESCAPE) running=false;
          if(e.key.keysym.sym==SDLK_r&&page==1) { std::fill(leftSectors,leftSectors+36,false); std::fill(rightSectors,rightSectors+36,false); leftMaxRadius=rightMaxRadius=0.0f; }
          if(e.key.keysym.sym>=SDLK_1&&e.key.keysym.sym<=SDLK_5) page=e.key.keysym.sym-SDLK_1;
          if(e.key.keysym.sym==SDLK_x&&pad&&page==4) {
            if(SDL_GameControllerRumble(pad,0x6000,0x6000,700)==0){rumbleActive=true;rumbleUntil=SDL_GetTicks()+700;}
          }
        }
        if(e.type==SDL_CONTROLLERBUTTONDOWN&&e.cbutton.button==SDL_CONTROLLER_BUTTON_A&&pad&&page==4) {
          if(SDL_GameControllerRumble(pad,0x6000,0x6000,700)==0){rumbleActive=true;rumbleUntil=SDL_GetTicks()+700;}
        }
      }
      if(rumbleActive&&SDL_GetTicks()>rumbleUntil) rumbleActive=false;
      draw();
    }
    if(pad) SDL_GameControllerClose(pad);
    SDL_DestroyRenderer(renderer); SDL_DestroyWindow(window); SDL_Quit(); return 0;
}
