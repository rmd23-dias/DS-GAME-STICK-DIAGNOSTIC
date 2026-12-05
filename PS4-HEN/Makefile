TITLE := DS GAME PS4 HEN Controller Tester
VERSION := 1.00
TITLE_ID := DSGM00001
CONTENT_ID := IV0000-DSGM00001_00-DSGAMEPADTEST000
PROJDIR := src
TOOLCHAIN := $(OO_PS4_TOOLCHAIN)
INTDIR := build
BIN := $(TOOLCHAIN)/bin/linux
LIBS := -lc -lkernel -lc++ -lSceUserService -lSceVideoOut -lSceAudioOut -lScePad -lSceSysmodule -lSDL2
CFLAGS := --target=x86_64-pc-freebsd12-elf -fPIC -funwind-tables -c -O2 -isysroot $(TOOLCHAIN) -isystem $(TOOLCHAIN)/include
CXXFLAGS := $(CFLAGS) -std=c++17 -isystem $(TOOLCHAIN)/include/c++/v1
LDFLAGS := -m elf_x86_64 -pie --script $(TOOLCHAIN)/link.x --eh-frame-hdr -L$(TOOLCHAIN)/lib $(LIBS) $(TOOLCHAIN)/lib/crt1.o
CC := clang
CXX := clang++
LD := ld.lld

.PHONY: all clean pkg check-toolchain
all: pkg

check-toolchain:
	@test -n "$(OO_PS4_TOOLCHAIN)" || (echo "OO_PS4_TOOLCHAIN is not set"; exit 1)
	@test -f "$(TOOLCHAIN)/link.x" || (echo "OpenOrbis link.x not found"; exit 1)
	@test -x "$(BIN)/create-fself" || (echo "create-fself not found in $(BIN)"; exit 1)
	@test -x "$(BIN)/create-gp4" || (echo "create-gp4 not found in $(BIN)"; exit 1)
	@test -x "$(BIN)/PkgTool.Core" || (echo "PkgTool.Core not found in $(BIN)"; exit 1)
	@test -s "sce_module/libSceFios2.prx" || (echo "Missing libSceFios2.prx runtime module"; exit 1)
	@test -s "sce_module/libc.prx" || (echo "Missing libc.prx runtime module"; exit 1)
	@test -s "sce_sys/about/right.sprx" || (echo "Missing right.sprx package metadata module"; exit 1)

$(INTDIR):
	mkdir -p $(INTDIR)

$(INTDIR)/main.o: $(PROJDIR)/main.cpp | $(INTDIR)
	$(CXX) $(CXXFLAGS) -o $@ $<

eboot.bin: check-toolchain $(INTDIR)/main.o
	$(LD) $(INTDIR)/main.o -o $(INTDIR)/app.elf $(LDFLAGS)
	$(BIN)/create-fself -in=$(INTDIR)/app.elf -out=$(INTDIR)/app.oelf --eboot eboot.bin --paid 0x3800000000000011

sce_sys/param.sfo: Makefile
	mkdir -p sce_sys
	$(BIN)/PkgTool.Core sfo_new $@
	$(BIN)/PkgTool.Core sfo_setentry $@ APP_TYPE --type Integer --maxsize 4 --value 1
	$(BIN)/PkgTool.Core sfo_setentry $@ APP_VER --type Utf8 --maxsize 8 --value '$(VERSION)'
	$(BIN)/PkgTool.Core sfo_setentry $@ ATTRIBUTE --type Integer --maxsize 4 --value 0
	$(BIN)/PkgTool.Core sfo_setentry $@ CATEGORY --type Utf8 --maxsize 4 --value 'gd'
	$(BIN)/PkgTool.Core sfo_setentry $@ CONTENT_ID --type Utf8 --maxsize 48 --value '$(CONTENT_ID)'
	$(BIN)/PkgTool.Core sfo_setentry $@ DOWNLOAD_DATA_SIZE --type Integer --maxsize 4 --value 0
	$(BIN)/PkgTool.Core sfo_setentry $@ SYSTEM_VER --type Integer --maxsize 4 --value 0
	$(BIN)/PkgTool.Core sfo_setentry $@ TITLE --type Utf8 --maxsize 128 --value '$(TITLE)'
	$(BIN)/PkgTool.Core sfo_setentry $@ TITLE_ID --type Utf8 --maxsize 12 --value '$(TITLE_ID)'
	$(BIN)/PkgTool.Core sfo_setentry $@ VERSION --type Utf8 --maxsize 8 --value '$(VERSION)'

pkg.gp4: eboot.bin sce_sys/about/right.sprx sce_sys/param.sfo sce_sys/icon0.png sce_module/libc.prx sce_module/libSceFios2.prx
	$(BIN)/create-gp4 -out $@ --content-id=$(CONTENT_ID) --files "$^"

pkg: pkg.gp4
	rm -rf dist
	mkdir -p dist
	$(BIN)/PkgTool.Core pkg_build pkg.gp4 .
	test -s "$(CONTENT_ID).pkg"
	mv "$(CONTENT_ID).pkg" dist/
	test -s "dist/$(CONTENT_ID).pkg"

clean:
	rm -rf $(INTDIR) eboot.bin pkg.gp4 dist sce_sys/param.sfo
