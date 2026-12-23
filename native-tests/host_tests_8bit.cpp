// Mega Den - host tests for the 8-bit core (Gearsystem) through the app's own frontend, with
// Mega Den's original homebrew test games. Also switches between both cores in one process,
// as the app does. Copyright (C) 2026 Quill and Cell LLC. Licensed under the GNU AGPL v3.
//
// Usage: den_host_tests_8bit <libgearsystem_libretro.so> <homebrew8 dir> <scratch dir>
//                            [<libclownmdemu_libretro.so> <den_test_pattern.gen>]
#include <sys/stat.h>

#include <cmath>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <functional>
#include <string>
#include <vector>

#include "libretro_host.h"

using namespace den;

namespace {
int g_failures = 0, g_checks = 0;
#define CHECK(cond, ...)                                                                   \
    do {                                                                                   \
        ++g_checks;                                                                        \
        if (!(cond)) {                                                                     \
            ++g_failures;                                                                  \
            std::fprintf(stderr, "  FAIL %s:%d: %s -- ", __FILE__, __LINE__, #cond);       \
            std::fprintf(stderr, __VA_ARGS__);                                             \
            std::fprintf(stderr, "\n");                                                    \
        }                                                                                  \
    } while (0)

void runTest(const char* name, const std::function<void()>& fn) {
    const int before = g_failures;
    std::fprintf(stderr, "[ RUN  ] %s\n", name);
    fn();
    std::fprintf(stderr, "[ %s ] %s\n", g_failures == before ? " OK " : "FAIL", name);
}

std::string g_gs, g_roms, g_scratch, g_md, g_mdRom;
LibretroHost& host() { return LibretroHost::get(); }

const Frame* frame() { return host().frames().newestPublished(); }

uint64_t frameHash() {
    const Frame* f = frame();
    if (!f) return 0;
    uint64_t h = 1469598103934665603ull;
    for (int i = 0; i < f->width * f->height; ++i) { h ^= f->pixels[i]; h *= 1099511628211ull; }
    return h;
}

int distinctColors() {
    const Frame* f = frame();
    if (!f) return 0;
    std::vector<bool> seen(65536, false);
    int n = 0;
    for (int i = 0; i < f->width * f->height; ++i)
        if (!seen[f->pixels[i]]) { seen[f->pixels[i]] = true; ++n; }
    return n;
}

void savePpm(const std::string& name) {
    const Frame* f = frame();
    if (!f) return;
    std::ofstream o(g_scratch + "/" + name + ".ppm", std::ios::binary);
    o << "P6\n" << f->width << " " << f->height << "\n255\n";
    for (int i = 0; i < f->width * f->height; ++i) {
        const uint16_t p = f->pixels[i];
        const unsigned char rgb[3] = {static_cast<unsigned char>(((p >> 11) & 31) * 255 / 31),
                                      static_cast<unsigned char>(((p >> 5) & 63) * 255 / 63),
                                      static_cast<unsigned char>((p & 31) * 255 / 31)};
        o.write(reinterpret_cast<const char*>(rgb), 3);
    }
}

double audioRms() {
    std::vector<int16_t> buf(4096 * 2);
    double sum = 0;
    size_t total = 0;
    for (;;) {
        const size_t n = host().audio().read(buf.data(), 4096);
        if (n == 0) break;
        for (size_t i = 0; i < n * 2; ++i) sum += double(buf[i]) * buf[i];
        total += n * 2;
    }
    return total ? std::sqrt(sum / total) : 0.0;
}

void run(int frames) { for (int i = 0; i < frames; ++i) host().runFrame(); }

void openGs() {
    std::string error;
    if (host().coreOpen() && host().corePath() != g_gs) host().closeCore();
    CHECK(host().openCore(g_gs, error), "%s", error.c_str());
}

bool load(const std::string& file, const char* system = "Auto") {
    openGs();
    host().setOption("gearsystem_system", system);
    std::string error;
    const bool ok = host().loadGame(g_roms + "/" + file, error);
    CHECK(ok, "%s: %s", file.c_str(), error.c_str());
    host().setButtons(0, 0);
    return ok;
}

uint8_t ram(unsigned offset) {  // Z80 work RAM ($C000 + offset)
    // The libretro API gives SYSTEM_RAM; host doesn't wrap it, so ask the core through
    // sramSnapshot()'s cousin: serialize is too opaque, so read via the test hook below.
    return 0;
}
}  // namespace

// Reads Z80 RAM through the core's libretro memory interface.
#include <dlfcn.h>
static uint8_t zram(unsigned offset) {
    static void* h = nullptr;
    static void* (*getData)(unsigned) = nullptr;
    if (!h) {
        h = dlopen(g_gs.c_str(), RTLD_NOW | RTLD_NOLOAD);
        if (h) getData = reinterpret_cast<void* (*)(unsigned)>(dlsym(h, "retro_get_memory_data"));
    }
    if (!getData) return 0;
    auto* p = static_cast<uint8_t*>(getData(RETRO_MEMORY_SYSTEM_RAM));
    return p ? p[offset] : 0;
}

int main(int argc, char** argv) {
    if (argc < 4) {
        std::fprintf(stderr, "usage: %s <gearsystem.so> <roms dir> <scratch> [<clownmdemu.so> <md rom>]\n", argv[0]);
        return 2;
    }
    g_gs = argv[1];
    g_roms = argv[2];
    g_scratch = argv[3];
    if (argc >= 6) { g_md = argv[4]; g_mdRom = argv[5]; }
    mkdir(g_scratch.c_str(), 0755);
    const std::string sys = g_scratch + "/system", saves = g_scratch + "/saves";
    mkdir(sys.c_str(), 0755);
    mkdir(saves.c_str(), 0755);
    host().setDirectories(sys, saves);
    (void)&ram;

    runTest("Master System homebrew boots (256x192, colourful, live)", [] {
        if (!load("lantern_hop.sms")) return;
        run(90);
        const Frame* f = frame();
        CHECK(f && f->width == 256 && f->height == 192, "size %dx%d", f ? f->width : 0, f ? f->height : 0);
        CHECK(distinctColors() >= 8, "colours %d", distinctColors());
        CHECK(host().fps() > 59 && host().fps() < 61, "fps %.2f", host().fps());
        const uint8_t fr = zram(3);
        run(10);
        CHECK(uint8_t(zram(3) - fr) == 10, "frame counter %d -> %d", fr, zram(3));
        savePpm("sms_lantern_hop");
    });

    runTest("d-pad moves the player; button 1 beeps (PSG)", [] {
        if (!load("lantern_hop.sms")) return;
        run(30);
        audioRms();
        const uint8_t x0 = zram(0);
        host().setButtons(0, kPadRight);
        run(20);
        host().setButtons(0, 0);
        CHECK(zram(0) > x0 + 20, "x %d -> %d", x0, zram(0));
        audioRms();
        host().setButtons(0, kPadB);   // libretro B = Master System button 1
        run(3);
        host().setButtons(0, 0);
        run(2);
        CHECK(audioRms() > 300, "beep too quiet");
        CHECK(zram(2) != 0 || zram(1) < 120, "didn't hop");
    });

    runTest("FM sound unit (YM2413 via emu2413): detected, plays, can be switched off", [] {
        host().setOption("gearsystem_ym2413", "Auto");
        if (!load("lantern_hop.sms")) return;
        run(30);
        CHECK(zram(8) == 1, "game didn't detect the FM unit");
        savePpm("sms_lantern_hop_fm");
        audioRms();
        run(30);
        const double quiet = audioRms();
        host().setButtons(0, kPadA);   // button 2 = FM note while held
        run(40);
        const double fm = audioRms();
        CHECK(fm > quiet + 500, "FM note too quiet: %.0f vs %.0f", fm, quiet);
        std::fprintf(stderr, "    FM rms %.0f (silence %.0f)\n", fm, quiet);
        // save state round trip with the FM chip playing
        std::vector<uint8_t> s;
        CHECK(host().serialize(s), "serialize");
        run(20);
        const uint64_t a = frameHash();
        audioRms();
        CHECK(host().unserialize(s.data(), s.size()), "unserialize");
        run(20);
        CHECK(frameHash() == a, "state didn't restore the same picture");
        CHECK(audioRms() > 500, "FM silent after loading a state");
        host().setButtons(0, 0);
        host().setOption("gearsystem_ym2413", "Disabled");
        if (!load("lantern_hop.sms")) return;
        run(30);
        CHECK(zram(8) == 0, "FM unit still present when disabled");
        host().setOption("gearsystem_ym2413", "Auto");
    });

    runTest("Pause button (NMI) pauses the game", [] {
        if (!load("lantern_hop.sms")) return;
        run(20);
        host().setButtons(0, kPadStart);   // Gearsystem: Start = Pause on Master System
        run(2);
        host().setButtons(0, 0);
        run(5);
        CHECK(zram(4) == 1, "not paused");
        const uint8_t fr = zram(3);
        run(20);
        CHECK(zram(3) == fr, "frame counter kept running while paused");
        savePpm("sms_paused");
    });

    runTest("save states: deterministic replay", [] {
        if (!load("lantern_hop.sms")) return;
        run(40);
        std::string err;
        const std::string path = g_scratch + "/lh.state";
        CHECK(host().saveStateFile(path, err), "%s", err.c_str());
        host().setButtons(0, kPadLeft);
        run(15);
        host().setButtons(0, 0);
        run(5);
        const uint64_t a = frameHash();
        CHECK(host().loadStateFile(path, err), "%s", err.c_str());
        host().setButtons(0, kPadLeft);
        run(15);
        host().setButtons(0, 0);
        run(5);
        CHECK(frameHash() == a, "replay differs");
    });

    runTest(".bin with a TMR SEGA header runs as a Master System game", [] {
        if (!load("lantern_hop.bin", "Master System / Mark III")) return;
        run(60);
        const Frame* f = frame();
        CHECK(f && f->width == 256 && f->height == 192, "size");
        CHECK(distinctColors() >= 8, "colours");
    });

    runTest("Game Gear homebrew: 160x144 screen, Start pauses", [] {
        if (!load("pocket_lantern.gg")) return;
        run(90);
        const Frame* f = frame();
        CHECK(f && f->width == 160 && f->height == 144, "size %dx%d", f ? f->width : 0, f ? f->height : 0);
        CHECK(distinctColors() >= 8, "colours %d", distinctColors());
        savePpm("gg_pocket_lantern");
        const uint8_t x0 = zram(0);
        host().setButtons(0, kPadLeft);
        run(10);
        host().setButtons(0, 0);
        CHECK(zram(0) < x0, "didn't move");
        host().setButtons(0, kPadStart);
        run(2);
        host().setButtons(0, 0);
        run(3);
        CHECK(zram(4) == 1, "Start didn't pause");
    });

    runTest("LCD ghosting blends with the previous frame", [] {
        uint16_t now[2] = {0xFFFF, 0x0000};
        const uint16_t before[2] = {0x0000, 0xFFFF};
        LibretroHost::blendFrames(now, before, 2, 50);
        CHECK(((now[0] >> 11) & 31) >= 15 && ((now[0] >> 11) & 31) <= 16, "r %d", (now[0] >> 11) & 31);
        CHECK(((now[1] >> 5) & 63) >= 31 && ((now[1] >> 5) & 63) <= 32, "g %d", (now[1] >> 5) & 63);
        if (!load("pocket_lantern.gg")) return;
        host().setFrameBlend(45);
        run(30);
        CHECK(distinctColors() >= 8, "blend broke the picture");
        savePpm("gg_ghosting");
        host().setFrameBlend(0);
    });

    for (const char* ext : {"sg", "sc", "mv"}) {
        std::string name = std::string("SG-1000 family homebrew runs (.") + ext + ")";
        runTest(name.c_str(), [ext] {
            if (!load(std::string("brick_garden.") + ext, "SG-1000 / Multivision")) return;
            run(60);
            const Frame* f = frame();
            CHECK(f && f->width == 256 && f->height == 192, "size %dx%d", f ? f->width : 0, f ? f->height : 0);
            CHECK(distinctColors() >= 5, "colours %d", distinctColors());
            const uint8_t x0 = zram(0);
            host().setButtons(0, kPadRight);
            run(10);
            audioRms();
            host().setButtons(0, kPadB);
            run(2);
            host().setButtons(0, 0);
            run(2);
            CHECK(zram(0) > x0, "bee didn't move");
            CHECK(audioRms() > 100, "no beep");
            savePpm(std::string("sg_brick_garden_") + ext);
        });
    }

    runTest("Light Phaser: tapping a target scores a hit", [] {
        host().setOption("gearsystem_lightgun_input", "Touchscreen");
        host().setOption("gearsystem_lightgun_crosshair", "Disabled");
        if (!load("target_den.sms")) return;
        host().setPortDevice(0, RETRO_DEVICE_SUBCLASS(RETRO_DEVICE_LIGHTGUN, 0));
        run(30);
        // Target at cells (14, 9): centre pixel (120, 80). Pointer units: -0x7FFF..0x7FFF.
        auto px = [](int x) { return x * 0xFFFE / 256 - 0x7FFF; };
        auto py = [](int y) { return y * 0xFFFE / 192 - 0x7FFF; };
        host().setPointer(px(120), py(80), true, 0);
        run(3);
        host().setPointer(px(120), py(80), false, 0);
        run(3);
        std::fprintf(stderr, "    shot at (120,80): game read x=%d y=%d hits=%d shots=%d\n", zram(2), zram(3), zram(0), zram(1));
        CHECK(zram(1) >= 1, "no shot registered");
        CHECK(zram(0) >= 1, "no hit");
        CHECK(std::abs(int(zram(2)) - 120) <= 8 && std::abs(int(zram(3)) - 80) <= 6, "aim off: %d,%d", zram(2), zram(3));
        savePpm("sms_target_den");
        // a shot at the empty sky misses
        host().setPointer(px(200), py(120), true, 0);
        run(3);
        host().setPointer(px(200), py(120), false, 0);
        run(3);
        CHECK(zram(0) == 1, "sky shot counted as a hit (%d)", zram(0));
        host().setPortDevice(0, RETRO_DEVICE_JOYPAD);
    });

    runTest("a normal game after the Light Phaser game", [] {
        if (!load("lantern_hop.sms")) return;
        run(30);
        std::fprintf(stderr, "    frame %d px %d\n", zram(3), zram(0));
        CHECK(zram(3) != 0, "game didn't run");
    });

    runTest("cheats: Pro Action Replay code writes RAM", [] {
        if (!load("lantern_hop.sms")) return;
        run(60);   // past the demo's start-up (it clears all of VRAM first)
        const uint8_t before = zram(0);
        host().cheatSet(0, true, "00C0-0010");   // px = 0x10 at every frame interrupt
        run(5);
        std::fprintf(stderr, "    px before %d after %d frame %d\n", before, zram(0), zram(3));
        CHECK(zram(0) == 0x10, "px %d", zram(0));
        host().cheatReset();
    });

    runTest("battery-save-less game: no .srm clutter", [] {
        if (!load("lantern_hop.sms")) return;
        run(20);
        host().unloadGame();
        struct stat st;
        CHECK(stat((g_scratch + "/saves/lantern_hop.srm").c_str(), &st) != 0, "unexpected .srm");
    });

    runTest("optional BIOS (homebrew test BIOS) runs first, then the game", [sys] {
        std::ifstream in(g_roms + "/den_test_bios.sms", std::ios::binary);
        std::ofstream out(sys + "/bios.sms", std::ios::binary);
        out << in.rdbuf();
        out.close();
        host().setOption("gearsystem_bios_sms", "Enabled");
        if (!load("lantern_hop.sms")) return;
        run(30);
        savePpm("sms_test_bios");
        CHECK(zram(3) == 0, "game started before the BIOS finished");
        run(150);
        CHECK(zram(3) != 0, "game never started after the BIOS");
        host().setOption("gearsystem_bios_sms", "Disabled");
        std::remove((sys + "/bios.sms").c_str());
    });

    if (!g_md.empty()) {
        runTest("switching cores: Mega Drive -> Master System -> Mega Drive", [] {
            std::string error;
            host().closeCore();
            CHECK(host().openCore(g_md, error), "%s", error.c_str());
            CHECK(host().loadGame(g_mdRom, error), "%s", error.c_str());
            run(30);
            CHECK(frame() && frame()->width >= 256, "MD picture");
            const uint64_t md = frameHash();
            CHECK(load("lantern_hop.sms"), "sms after md");
            run(30);
            CHECK(frame() && frame()->width == 256 && frame()->height == 192, "SMS picture");
            host().closeCore();
            CHECK(host().openCore(g_md, error), "%s", error.c_str());
            CHECK(host().loadGame(g_mdRom, error), "%s", error.c_str());
            run(30);
            CHECK(frameHash() == md, "MD differs after a round trip through the 8-bit core");
        });
    }

    host().closeCore();
    std::fprintf(stderr, "\n%d checks, %d failures\n", g_checks, g_failures);
    return g_failures == 0 ? 0 : 1;
}
