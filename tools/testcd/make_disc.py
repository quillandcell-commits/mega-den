"""Den CD Test Disc image builder (CC0): .iso (2048-byte sectors), .bin/.cue (MODE1/2352)."""
import struct
ip = open('ip.bin','rb').read(); sp = open('sp.bin','rb').read()
S = 2048
SP_START = 40 * S
disc = bytearray(64 * S)
def put(off, b): disc[off:off+len(b)] = b
put(0x00, b'SEGADISCSYSTEM  ')
put(0x10, b'DENCDTEST  '); put(0x1C, struct.pack('>HH', 0x0100, 1))
put(0x20, b'DENCDTEST  '); put(0x2C, struct.pack('>HH', 0, 0))
ip_extra = ip[0x600:]
put(0x30, struct.pack('>IIII', 0x800 if ip_extra else 0x200, 0x7800 if ip_extra else 0x600, 0, 0))
put(0x40, struct.pack('>IIII', SP_START, len(sp), 0, 0))
put(0x100, b'SEGA MEGA DRIVE ')
put(0x110, b'(C)QNC 2026.DEC ')
put(0x120, b'DEN CD TEST DISC'.ljust(48))
put(0x150, b'DEN CD TEST DISC'.ljust(48))
put(0x180, b'GM 00000000-00')
put(0x190, b'J'.ljust(16))
put(0x1F0, b'JUE'.ljust(16))
put(0x200, ip[:0x600])
if ip_extra: put(0x800, ip_extra)
put(SP_START, sp)
open('den_cd_test.iso','wb').write(disc)
# raw MODE1/2352 track
def msf(lba):
    lba += 150; return bytes([((v//10)<<4)|(v%10) for v in (lba//4500, (lba//75)%60, lba%75)])
raw = bytearray()
for i in range(len(disc)//S):
    raw += b'\x00' + b'\xff'*10 + b'\x00' + msf(i) + b'\x01' + disc[i*S:(i+1)*S] + bytes(288)
open('den_cd_test.bin','wb').write(raw)
open('den_cd_test.cue','w').write('FILE "den_cd_test.bin" BINARY\r\n  TRACK 01 MODE1/2352\r\n    INDEX 01 00:00:00\r\n')
print(len(disc), len(raw))
