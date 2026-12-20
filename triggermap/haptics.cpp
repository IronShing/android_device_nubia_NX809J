// trigger_map haptics: buzz the phone's vibrator when a shoulder trigger taps.
//
// The stock vibrator HAL here offers plain timed pulses only (no predefined effects, no
// amplitude control), so the strength setting is the pulse length.

#include "haptics.h"

#include <aidl/android/hardware/vibrator/IVibrator.h>
#include <android/binder_manager.h>

#include <condition_variable>
#include <memory>
#include <mutex>
#include <string>
#include <thread>

#define LOG_TAG "trigger_map"
#include <log/log.h>

using aidl::android::hardware::vibrator::IVibrator;

namespace {

constexpr int kMaxMs = 60;

struct Worker {
    std::mutex lock;
    std::condition_variable cv;
    int pending = 0;   // ms of the next pulse, 0 = none. A newer press replaces an unsent one.

    Worker() { std::thread([this] { run(); }).detach(); }

    void run() {
        std::shared_ptr<IVibrator> hal;
        for (;;) {
            int ms;
            {
                std::unique_lock<std::mutex> l(lock);
                cv.wait(l, [this] { return pending > 0; });
                ms = pending;
                pending = 0;
            }
            if (!hal) {
                const std::string name = std::string(IVibrator::descriptor) + "/default";
                hal = IVibrator::fromBinder(
                        ndk::SpAIBinder(AServiceManager_checkService(name.c_str())));
                if (!hal) { ALOGW("haptics: vibrator HAL not available"); continue; }
            }
            const ndk::ScopedAStatus st = hal->on(ms, nullptr);
            if (!st.isOk()) {
                ALOGW("haptics: on(%d): %s", ms, st.getDescription().c_str());
                hal.reset();   // HAL restarted? look it up again on the next press
            }
        }
    }
};

}  // namespace

extern "C" void trig_haptic_pulse(int ms) {
    if (ms <= 0) return;
    // Created on the first buzz, so nothing is started while the option is off. Never freed:
    // its thread lives as long as the process.
    static Worker* const w = new Worker();
    {
        std::lock_guard<std::mutex> l(w->lock);
        w->pending = ms > kMaxMs ? kMaxMs : ms;
    }
    w->cv.notify_one();
}
