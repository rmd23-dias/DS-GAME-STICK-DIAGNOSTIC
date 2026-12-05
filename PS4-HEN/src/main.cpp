#include <time.h>
#include <orbis/Pad.h>
#include <orbis/UserService.h>
#include <SDL2/SDL.h>
#include <cmath>
#include <cstdio>
#include <cstring>

static constexpr int W=1280,H=720;
static constexpr float DZ=0.12f,DRIFT=0.03f;
static SDL_Window* window=nullptr;
static SDL_Renderer* renderer=nullptr;
static int padHandle=-1;
static int userId=-1;
static int lastPadOpenResult=-999,lastPadReadResult=-999;
static unsigned int padReadOkCount=0,padReadFailCount=0,consecutiveReadFails=0;
static OrbisPadData padData{};
static bool padConnected=false,running=true,rumbleActive=false;
static Uint32 rumbleUntil=0,lastOpenAttempt=0;
static uint32_t previousButtons=0;
static int page=0;
static bool leftSectors[36]={},rightSectors[36]={};
static float leftMaxRadius=0.0f,rightMaxRadius=0.0f;

static void color(Uint8 r,Uint8 g,Uint8 b,Uint8 a=255){SDL_SetRenderDrawColor(renderer,r,g,b,a);}
static void rect(int x,int y,int w,int h,Uint8 r,Uint8 g,Uint8 b,bool fill=true){
 color(r,g,b);SDL_Rect q{x,y,w,h};if(fill)SDL_RenderFillRect(renderer,&q);else SDL_RenderDrawRect(renderer,&q);
}
static const unsigned char* glyph(char c){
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
 {14,17,17,15,1,1,14}};
 if(c>='A'&&c<='Z')return font[c-'A'];
 if(c>='0'&&c<='9')return font[26+c-'0'];
 return blank;
}
static void text(int x,int y,const char*s,int scale,Uint8 r,Uint8 g,Uint8 b){
 color(r,g,b);for(;*s;++s,x+=6*scale){const auto*p=glyph(*s);
  for(int row=0;row<7;++row)for(int col=0;col<5;++col)if(p[row]&(1<<(4-col))){
   SDL_Rect q{x+col*scale,y+row*scale,scale,scale};SDL_RenderFillRect(renderer,&q);
  }}
}
static void panel(int x,int y,int w,int h,const char*title){
 rect(x,y,w,h,20,32,52);rect(x,y,w,h,36,104,150,false);text(x+18,y+16,title,2,80,220,255);
}
static float axis(uint8_t raw){float v=(static_cast<float>(raw)-128.0f)/127.0f; if(v>1.0f)v=1.0f; if(v< -1.0f)v=-1.0f; return v;}
static void trackSweep(float x,float y,bool sectors[36],float&maxRadius){
 float mag=static_cast<float>(std::sqrt(x*x+y*y)); if(mag>1.0f)mag=1.0f; if(mag>maxRadius)maxRadius=mag;
 if(mag>DZ){float a=std::atan2(y,x);if(a<0)a+=6.28318530718f;
  int s=static_cast<int>(a*(36.0f/6.28318530718f));if(s<0)s=0; if(s>35)s=35;sectors[s]=true;}
}
static int sectorCount(const bool sectors[36]){int n=0;for(int i=0;i<36;++i)if(sectors[i])++n;return n;}
static void drawStick(int cx,int cy,int radius,uint8_t rawX,uint8_t rawY,const char*title,bool sectors[36],float&maxRadius){
 panel(cx-radius-34,cy-radius-52,2*radius+68,2*radius+110,title);
 color(70,95,120);int lx=cx+radius,ly=cy;
 for(int i=1;i<=96;++i){float a=i*6.28318530718f/96.0f;
  int nx=cx+static_cast<int>(std::cos(a)*radius),ny=cy+static_cast<int>(std::sin(a)*radius);
  SDL_RenderDrawLine(renderer,lx,ly,nx,ny);lx=nx;ly=ny;}
 color(52,72,92);SDL_RenderDrawLine(renderer,cx-radius,cy,cx+radius,cy);SDL_RenderDrawLine(renderer,cx,cy-radius,cx,cy+radius);
 const float x=padConnected?axis(rawX):0.0f,y=padConnected?axis(rawY):0.0f,mag=static_cast<float>(std::sqrt(x*x+y*y));if(padConnected)trackSweep(x,y,sectors,maxRadius);
 color(30,130,160);SDL_Rect dz{cx-static_cast<int>(radius*DZ),cy-static_cast<int>(radius*DZ),static_cast<int>(2*radius*DZ),static_cast<int>(2*radius*DZ)};SDL_RenderDrawRect(renderer,&dz);
 const float shown=mag<=DZ?0.0f:(mag-DZ)/(1.0f-DZ);
 SDL_Rect dot{static_cast<int>(cx+x*radius*shown)-8,static_cast<int>(cy+y*radius*shown)-8,16,16};
 color(30,220,255);SDL_RenderFillRect(renderer,&dot);
 char b[96];std::snprintf(b,sizeof(b),"X %+.2f  Y %+.2f",x,y);text(cx-radius,cy+radius+20,b,1,220,235,245);
 std::snprintf(b,sizeof(b),"DRIFT %s  RAW R %.2f",mag>=DRIFT?"YES":"NO",mag);text(cx-radius,cy-radius-34,b,1,mag>=DRIFT?255:110,mag>=DRIFT?190:220,220);
 std::snprintf(b,sizeof(b),"SWEEP %d/36  MAX %d%%",sectorCount(sectors),static_cast<int>(maxRadius*100.0f));text(cx-radius,cy+radius+36,b,1,120,220,245);
}
static bool pressed(uint32_t mask){return padConnected&&(padData.buttons&mask)!=0;}
static void buttonBox(int x,int y,const char*label,uint32_t mask){
 const bool on=pressed(mask);
 rect(x,y,112,58,on?0:5,on?105:28,on?210:58);
 rect(x,y,112,58,on?0:65,on?225:135,on?255:165,false);
 text(x+14,y+13,label,2,245,250,255);
 text(x+14,y+42,on?"PRESSED":"RELEASED",1,on?120:145,on?245:165,on?255:190);
}
static void triggerBox(int x,int y,const char*label,uint8_t raw){
 const bool on=padConnected&&raw>0;
 rect(x,y,112,58,on?0:5,on?105:28,on?210:58);
 rect(x,y,112,58,40,145,255,false);
 text(x+14,y+10,label,2,245,250,255);
 rect(x+12,y+39,88,7,30,50,75);
 if(padConnected)rect(x+12,y+39,static_cast<int>(88.0f*raw/255.0f),7,20,220,255);
 char value[16];std::snprintf(value,sizeof(value),"%u%%",static_cast<unsigned>(raw)*100u/255u);text(x+76,y+9,value,1,130,225,255);
}
static void buttonBoxCompact(int x,int y,const char*label,uint32_t mask){
 const bool on=pressed(mask);
 rect(x,y,112,46,on?0:5,on?105:28,on?210:58);
 rect(x,y,112,46,on?0:65,on?225:135,on?255:165,false);
 text(x+14,y+18,label,2,245,250,255);
 text(x+76,y+19,on?"ON":"OFF",1,on?120:145,on?245:165,on?255:190);
}
static void triggerBoxCompact(int x,int y,const char*label,uint8_t raw){
 const bool on=padConnected&&raw>0;
 rect(x,y,112,46,on?0:5,on?105:28,on?210:58);
 rect(x,y,112,46,40,145,255,false);
 text(x+14,y+5,label,2,245,250,255);
 rect(x+12,y+32,88,6,30,50,75);
 if(padConnected)rect(x+12,y+32,static_cast<int>(88.0f*raw/255.0f),6,20,220,255);
 char value[16];std::snprintf(value,sizeof(value),"%u%%",static_cast<unsigned>(raw)*100u/255u);text(x+76,y+6,value,1,130,225,255);
}
static void unavailableBoxCompact(int x,int y,const char*label){
 rect(x,y,112,46,28,34,48);
 rect(x,y,112,46,75,85,100,false);
 text(x+14,y+8,label,2,150,165,180);
 text(x+14,y+29,"N/A",1,150,165,180);
}
static void bar(int x,int y,const char*label,uint8_t raw,bool available){
 text(x,y,label,2,210,230,245);rect(x,y+25,260,18,35,53,72);
 if(available){float v=raw/255.0f;rect(x,y+25,static_cast<int>(260*v),18,30,190,225);
  char n[32];std::snprintf(n,sizeof(n),"%d%%",static_cast<int>(v*100));text(x+278,y+28,n,1,255,255,255);
 }else{text(x+278,y+28,"N/A",1,255,190,120);}
}
static void draw(){
 color(4,8,22);SDL_RenderClear(renderer);
 rect(0,0,W,118,8,18,48);rect(0,0,W,118,0,120,255,false);
 text(38,24,"DS GAME",5,45,195,255);
 text(40,82,"PS4 HEN CONTROLLER TESTER",2,235,245,255);
 text(500,82,"CREDIT: DS GAME - RMD",1,130,210,235);
 rect(760,24,390,70,padConnected?0:65,padConnected?55:38,padConnected?18:48);
 rect(760,24,390,70,padConnected?0:75,padConnected?230:70,padConnected?30:90,false);
 text(790,43,padConnected?"CONTROLLER CONNECTED":"WAITING FOR CONTROLLER",2,padConnected?90:255,padConnected?255:190,140);
 text(790,73,padConnected?"1 / 1 WIRELESS":"CONNECT CONTROLLER",1,220,240,255);
 const char*tabs[]={"BUTTON TEST","ANALOG TEST","L2 R2 TEST","TOUCHPAD","VIBRATION"};
 for(int i=0;i<5;++i){int x=22+i*248;rect(x,132,232,58,i==page?0:10,i==page?95:28,i==page?180:60);rect(x,132,232,58,20,145,255,false);text(x+22,155,tabs[i],2,245,250,255);}
 if(page==0){
  rect(18,205,1244,440,5,13,34);rect(18,205,1244,440,0,145,255,false);
  rect(18,205,460,48,0,100,220);text(42,222,"CONTROLLER BUTTON INPUT",2,255,255,255);
  panel(28,265,630,310,"FACE BUTTONS");
  buttonBox(50,330,"CROSS",ORBIS_PAD_BUTTON_CROSS);
  buttonBox(195,330,"CIRCLE",ORBIS_PAD_BUTTON_CIRCLE);
  buttonBox(340,330,"SQUARE",ORBIS_PAD_BUTTON_SQUARE);
  buttonBox(485,330,"TRIANGLE",ORBIS_PAD_BUTTON_TRIANGLE);
  panel(675,265,245,310,"D PAD");
  buttonBox(742,322,"UP",ORBIS_PAD_BUTTON_UP);
  buttonBox(690,400,"LEFT",ORBIS_PAD_BUTTON_LEFT);
  buttonBox(795,400,"RIGHT",ORBIS_PAD_BUTTON_RIGHT);
  buttonBox(742,478,"DOWN",ORBIS_PAD_BUTTON_DOWN);
  panel(938,265,312,310,"ANALOG STICK");
  drawStick(1018,420,57,padData.leftStick.x,padData.leftStick.y,"LEFT STICK",leftSectors,leftMaxRadius);
  drawStick(1165,420,57,padData.rightStick.x,padData.rightStick.y,"RIGHT STICK",rightSectors,rightMaxRadius);
  rect(28,578,1222,80,20,32,52);rect(28,578,1222,80,36,104,150,false);
  text(46,584,"SHOULDER AND SYSTEM BUTTONS",2,80,220,255);
  buttonBoxCompact(42,606,"L1",ORBIS_PAD_BUTTON_L1);triggerBoxCompact(160,606,"L2",padData.analogButtons.l2);
  buttonBoxCompact(278,606,"R1",ORBIS_PAD_BUTTON_R1);triggerBoxCompact(396,606,"R2",padData.analogButtons.r2);
  buttonBoxCompact(514,606,"L3",ORBIS_PAD_BUTTON_L3);buttonBoxCompact(632,606,"R3",ORBIS_PAD_BUTTON_R3);
  unavailableBoxCompact(750,606,"PS");unavailableBoxCompact(868,606,"SHARE");
  buttonBoxCompact(986,606,"OPTIONS",ORBIS_PAD_BUTTON_OPTIONS);buttonBoxCompact(1104,606,"TOUCH",ORBIS_PAD_BUTTON_TOUCH_PAD);
 }else if(page==1){
  drawStick(345,390,125,padData.leftStick.x,padData.leftStick.y,"LEFT STICK",leftSectors,leftMaxRadius);
  drawStick(930,390,125,padData.rightStick.x,padData.rightStick.y,"RIGHT STICK",rightSectors,rightMaxRadius);
  text(420,650,"SWEEP COUNTS REAL INPUT ONLY - PRESS R TO RESET",1,170,210,230);
 }else if(page==2){
  panel(90,230,1100,370,"TRIGGER INPUT");
  bar(180,340,"L2",padData.analogButtons.l2,padConnected);bar(180,440,"R2",padData.analogButtons.r2,padConnected);
  text(180,530,"ANALOG PRESSURE 0-255 FROM LIBSCEPAD",1,170,210,230);
 }else if(page==3){
  panel(90,230,1100,370,"TOUCHPAD");
  if(padConnected){
   char b[96];std::snprintf(b,sizeof(b),"FINGERS %u",static_cast<unsigned>(padData.touch.fingers));text(160,320,b,2,220,235,245);
   for(unsigned i=0;i<2;++i){if(i<padData.touch.fingers){
    std::snprintf(b,sizeof(b),"FINGER %u  X %u  Y %u",i+1,static_cast<unsigned>(padData.touch.touch[i].x),static_cast<unsigned>(padData.touch.touch[i].y));
    text(160,385+static_cast<int>(i)*55,b,2,120,220,245);
   }else{text(160,385+static_cast<int>(i)*55,i==0?"FINGER 1 NOT ACTIVE":"FINGER 2 NOT ACTIVE",1,145,165,185);}}
   text(160,520,pressed(ORBIS_PAD_BUTTON_TOUCH_PAD)?"TOUCHPAD CLICK / CONTACT BUTTON: ON":"TOUCHPAD BUTTON: OFF",1,180,220,235);
  }else{text(160,350,"TOUCHPAD DATA UNAVAILABLE - CONTROLLER NOT CONNECTED",1,255,190,120);}
  text(160,570,"COORDINATES ARE RAW CONTROLLER VALUES",1,160,205,225);
 }else{
  panel(90,230,1100,370,"VIBRATION TEST");
  text(160,330,"PRESS CROSS TO TEST A SHORT VIBRATION",2,220,235,245);
  text(160,390,"VIBRATION SUPPORT DEPENDS ON CONTROLLER AND SYSTEM",1,160,205,225);
  text(160,470,rumbleActive?"VIBRATION ACTIVE":"READY",2,rumbleActive?80:150,rumbleActive?230:210,230);
 }
 rect(18,660,1244,45,0,30,80);rect(18,660,1244,45,0,145,255,false);
 char stats[100];std::snprintf(stats,sizeof(stats),"READ OK %u  READ FAIL %u  PAD %u",padReadOkCount,padReadFailCount,padConnected?1:0);
 text(38,677,stats,2,215,235,255);
 text(820,677,padConnected?"ALL BUTTONS READY":"WAITING FOR PAD",2,padConnected?70:255,padConnected?255:185,120);
 SDL_RenderPresent(renderer);
}
static void startRumble(){
 if(!padConnected)return;OrbisPadVibeParam v{};v.lgMotor=0x60;v.smMotor=0x60;
 if(scePadSetVibration(padHandle,&v)==0){rumbleActive=true;rumbleUntil=SDL_GetTicks()+700;}
}
static void stopRumble(){
 if(padHandle>=0){OrbisPadVibeParam v{};scePadSetVibration(padHandle,&v);}rumbleActive=false;
}
static void pollPad(){
 if(padHandle<0){
  const Uint32 now=SDL_GetTicks();if(userId>=0&&now-lastOpenAttempt>1000){
   lastOpenAttempt=now;padHandle=scePadOpen(userId,ORBIS_PAD_PORT_TYPE_STANDARD,0,nullptr);lastPadOpenResult=padHandle;
   consecutiveReadFails=0;
  }
 }
 if(padHandle>=0){
  OrbisPadData nextData{};
  // Use ReadState as the primary live-input path. It is commonly used by
  // PS4 homebrew for controller state and avoids the intermittent Read result
  // observed on this console. Keep the handle through brief transient failures.
  lastPadReadResult=scePadReadState(padHandle,&nextData);
  if(lastPadReadResult==0){
   padData=nextData;
   padConnected=true;
   consecutiveReadFails=0;
   ++padReadOkCount;
  }else{
   ++padReadFailCount;
   ++consecutiveReadFails;
   if(consecutiveReadFails>=8){
    padConnected=false;
    stopRumble();
    scePadClose(padHandle);
    padHandle=-1;
    previousButtons=0;
    consecutiveReadFails=0;
   }
  }
 }
}
int main(int argc,char**argv){
 if(SDL_Init(SDL_INIT_VIDEO)<0)return 1;
 window=SDL_CreateWindow("DS GAME PS4 HEN Controller Tester",SDL_WINDOWPOS_CENTERED,SDL_WINDOWPOS_CENTERED,W,H,SDL_WINDOW_SHOWN);
 if(!window)return 2;renderer=SDL_CreateRenderer(window,-1,SDL_RENDERER_ACCELERATED|SDL_RENDERER_PRESENTVSYNC);
 if(!renderer)renderer=SDL_CreateRenderer(window,-1,SDL_RENDERER_SOFTWARE);if(!renderer)return 3;
 sceUserServiceInitialize(nullptr);if(sceUserServiceGetInitialUser(&userId)<0)userId=-1;
 scePadInit();
 while(running){
  pollPad();SDL_Event e;while(SDL_PollEvent(&e)){
   if(e.type==SDL_QUIT)running=false;
   if(e.type==SDL_KEYDOWN){
    if(e.key.keysym.sym==SDLK_ESCAPE)running=false;
    if(e.key.keysym.sym==SDLK_r&&page==1){for(int i=0;i<36;++i){leftSectors[i]=false;rightSectors[i]=false;}leftMaxRadius=rightMaxRadius=0.0f;}
    if(e.key.keysym.sym>=SDLK_1&&e.key.keysym.sym<=SDLK_5)page=e.key.keysym.sym-SDLK_1;
    if(e.key.keysym.sym==SDLK_x&&page==4)startRumble();
   }
  }
  if(padConnected){
   const uint32_t now=padData.buttons,edges=now&~previousButtons;
   if(edges&ORBIS_PAD_BUTTON_R1)page=(page+1)%5;
   if(edges&ORBIS_PAD_BUTTON_L1)page=(page+4)%5;
   if(page==4&&(edges&ORBIS_PAD_BUTTON_CROSS))startRumble();
   previousButtons=now;
  }else previousButtons=0;
  if(rumbleActive&&SDL_GetTicks()>=rumbleUntil)stopRumble();
  draw();
 }
 stopRumble();if(padHandle>=0)scePadClose(padHandle);
 SDL_DestroyRenderer(renderer);SDL_DestroyWindow(window);SDL_Quit();sceUserServiceTerminate();return 0;
}
