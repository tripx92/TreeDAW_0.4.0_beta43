// test_export_resample.cpp - проверка экспорта WAV в 44.1 кГц (длина, заголовок, anti-aliasing).
#include <cassert>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <vector>
#include <fcntl.h>
#include <unistd.h>
#include "../app/src/main/cpp/Engine.h"

using namespace mdaw;

static uint32_t rd32(const uint8_t* p) { return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24); }
static uint16_t rd16(const uint8_t* p) { return (uint16_t)p[0] | ((uint16_t)p[1] << 8); }

int main() {
    Engine eng;
    eng.cmd(OP_TRK_CREATE, 0, TT_AUDIO, -1, 0, 0);
    eng.cmd(OP_BPM, 0, 0, 0, 120.f, 0);
    float dummy[128];
    eng.renderBlock(dummy, 64);

    const int srIn = 48000;
    std::vector<float> pcm((size_t)srIn * 2);
    for (int i = 0; i < srIn; i++) {
        float t = (float)i / (float)srIn;
        float v = 0.45f * std::sin(2.f * (float)M_PI * 1000.f * t) + 0.45f * std::sin(2.f * (float)M_PI * 22500.f * t);
        pcm[i * 2] = v; pcm[i * 2 + 1] = v;
    }
    assert(eng.setClipAudio(0, 0, pcm.data(), srIn, 2, srIn, 0.5f));
    eng.renderBlock(dummy, 64);

    char path[] = "/tmp/treedaw_test_441_XXXXXX.wav";
    int fd = ::mkstemps(path, 4);
    assert(fd >= 0);

    RenderJob job; job.source = 0; job.startScene = 0; job.beats = 2.0; job.tailSec = 0.0;
    job.bits = 16; job.dither = false; job.normalize = false; job.sampleRate = 44100;

    int framesOut = eng.renderToFd(job, fd);
    ::lseek(fd, 0, SEEK_SET);
    std::vector<uint8_t> wav(44 + 44100 * 4 + 1024);
    ssize_t nRead = ::read(fd, wav.data(), wav.size());
    ::close(fd); ::unlink(path);

    assert(nRead > 44);
    assert(std::memcmp(wav.data(), "RIFF", 4) == 0);
    assert(std::memcmp(wav.data() + 8, "WAVE", 4) == 0);
    assert(rd16(wav.data() + 22) == 2);
    assert(rd32(wav.data() + 24) == 44100);
    assert(rd32(wav.data() + 28) == 44100 * 4);
    uint32_t dataBytes = rd32(wav.data() + 40);
    int actualFrames = (int)(dataBytes / 4);
    assert(framesOut == actualFrames);
    assert(std::abs(actualFrames - 44100) <= 32);

    const int16_t* samples = reinterpret_cast<const int16_t*>(wav.data() + 44);
    double sumSq = 0.0;
    int skip = 200, count = actualFrames - skip * 2;
    for (int i = skip; i < actualFrames - skip; i++) { double s = samples[i * 2] / 32768.0; sumSq += s * s; }
    double rms = std::sqrt(sumSq / std::max(1, count));
    assert(rms > 0.20 && rms < 0.40);
    std::printf("test_export_resample OK: frames=%d rms=%.4f\n", actualFrames, rms);
    return 0;
}
