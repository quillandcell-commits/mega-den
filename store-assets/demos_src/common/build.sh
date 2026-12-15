#!/bin/sh
# usage: build.sh <gamedir> <title> <serial> <io>
set -e
G=$1; C=$(dirname $0)
cd $G && python3 assets.py
CF="-m68000 -O2 -fomit-frame-pointer -ffreestanding -nostdlib -fno-builtin -fno-pic -fno-pie -I$C -I."
m68k-linux-gnu-gcc $CF -c $C/crt0.s -o crt0.o
m68k-linux-gnu-gcc $CF -c $C/md.c -o md.o
m68k-linux-gnu-gcc $CF -c main.c -o main.o
m68k-linux-gnu-gcc $CF -c assets.c -o assets.o
m68k-linux-gnu-ld -T $C/md.ld crt0.o md.o main.o assets.o -o game.elf
m68k-linux-gnu-objcopy -O binary game.elf game.bin
python3 -c "import sys; sys.path.insert(0,'$C'); import kit; kit.fix_header('game.bin', '$2', '$3', '$4')"
ls -l game.bin
