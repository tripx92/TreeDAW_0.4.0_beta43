// Resampler.h - линейно-фазовый ресемплинг 48000 -> 44100 Гц для экспорта WAV.
#pragma once
#include <cmath>
#include <vector>
#include <algorithm>

namespace mdaw {
class ExportResampler441 {
public:
    static constexpr int TAPS = 32;
    static constexpr int HALF = TAPS / 2;
    static constexpr double RATIO = 48000.0 / 44100.0;

    ExportResampler441() {
        histL.assign(TAPS * 2, 0.f);
        histR.assign(TAPS * 2, 0.f);
    }

    template <typename Sink>
    void push(const float* interleaved, int frames, Sink&& sink) {
        if (frames <= 0) return;
        for (int i = 0; i < frames; i++) { histL.push_back(interleaved[i * 2]); histR.push_back(interleaved[i * 2 + 1]); }
        outChunk.clear();
        while (pos + HALF + 1 < histL.size()) {
            int i0 = (int)std::floor(pos);
            double frac = pos - (double)i0, accL = 0.0, accR = 0.0;
            for (int k = 0; k < TAPS; k++) {
                int idx = i0 - HALF + 1 + k;
                if (idx < 0 || idx >= (int)histL.size()) continue;
                double w0 = evalSinc(k - HALF + 0.5 - frac);
                accL += histL[(size_t)idx] * w0; accR += histR[(size_t)idx] * w0;
            }
            outChunk.push_back((float)accL); outChunk.push_back((float)accR);
            pos += RATIO;
        }
        if (!outChunk.empty()) sink(outChunk.data(), (int)(outChunk.size() / 2));
        size_t drop = (pos > (double)(HALF + 4)) ? (size_t)(pos - (double)(HALF + 4)) : 0;
        if (drop > 0 && drop < histL.size()) {
            histL.erase(histL.begin(), histL.begin() + (ptrdiff_t)drop);
            histR.erase(histR.begin(), histR.begin() + (ptrdiff_t)drop);
            pos -= (double)drop;
        }
    }

    template <typename Sink>
    void flush(Sink&& sink) { std::vector<float> pad((size_t)(HALF + 2) * 2, 0.f); push(pad.data(), HALF + 2, std::forward<Sink>(sink)); }

private:
    std::vector<float> histL, histR, outChunk;
    double pos = (double)HALF;

    static double bessel0(double x) {
        double sum = 1.0, y = x * x / 4.0, t = y;
        for (int k = 1; k <= 20; k++) { sum += t; t *= y / ((double)k * k); }
        return sum;
    }
    static double evalSinc(double x) {
        constexpr double fc = 20000.0 / 48000.0, beta = 6.0;
        if (std::fabs(x) > (double)HALF) return 0.0;
        double s = (std::fabs(x) < 1e-9) ? (2.0 * fc) : (std::sin(2.0 * M_PI * fc * x) / (M_PI * x));
        double u = x / (double)HALF;
        return s * (bessel0(beta * std::sqrt(std::max(0.0, 1.0 - u * u))) / bessel0(beta));
    }
};
}  // namespace mdaw
