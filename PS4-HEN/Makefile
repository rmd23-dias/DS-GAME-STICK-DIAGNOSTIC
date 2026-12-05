TITLE := DS GAME PS4 HEN Controller Tester
VERSION := 1.00
TITLE_ID := DSGM00001
CONTENT_ID := IV0000-DSGM00001_00-DSGAMEPADTEST0001
PROJDIR := src
TOOLCHAIN := $(OO_PS4_TOOLCHAIN)
INTDIR := build
LIBS := -lc -lkernel -lc++ -lSceUserService -lSceVideoOut -lScePad -lSceSysmodule -lSDL2
CFLAGS := --target=x86_64-pc-freebsd12-elf -fPIC -funwind-tables -c -O2 -I$(TOOLCHAIN)/include
CXXFLAGS := $(CFLAGS) -std=c++17 -isystem $(TOOLCHAIN)/include/c++/v1
LDFLAGS := -m elf_x86_64 -pie --script $(TOOLCHAIN)/link.x --eh-frame-hdr -L$(TOOLCHAIN)/lib $(LIBS) $(TOOLCHAIN)/lib/crt1.o
CC := $(TOOLCHAIN)/bin/linux/clang
CXX := $(TOOLCHAIN)/bin/linux/clang++
LD := $(TOOLCHAIN)/bin/linux/ld.lld

all: eboot.bin

$(INTDIR):
	mkdir -p $(INTDIR)

$(INTDIR)/main.o: $(PROJDIR)/main.cpp | $(INTDIR)
	$(CXX) $(CXXFLAGS) -o $@ $<

eboot.bin: $(INTDIR)/main.o
	$(LD) $^ -o $(INTDIR)/app.elf $(LDFLAGS)
	$(TOOLCHAIN)/bin/linux/create-fself -in=$(INTDIR)/app.elf -out=$(INTDIR)/app.oelf --eboot eboot.bin --paid 0x3800000000000011

clean:
	rm -rf $(INTDIR) eboot.bin
