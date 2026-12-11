#pragma once

#include <condition_variable>
#include <mutex>
#include <pthread.h>
#include <system_error>
#include <thread>
#include "pcm.h"

class PcmWorker {
    struct Batch {
        uint64_t first = 0;
        unsigned period = 0;
        unsigned ticks = 0;

        void run() const {
            auto cycle = first;
            for (unsigned tick = 0; tick < ticks; ++tick, cycle += period)
                PCM_Update(cycle);
        }
    };

    static constexpr unsigned BATCH_TICKS = 8;
    Batch pending;
    Batch job;
    std::mutex mutex;
    std::condition_variable changed;
    std::thread thread;
    bool submitted = false;
    bool attempted = false;
    bool busy = false;
    bool stopping = false;

public:
    ~PcmWorker() { stop(); }

    void start() {
        if (attempted) return;
        attempted = true;
        if (std::thread::hardware_concurrency() < 2) return;
        try {
            thread = std::thread([this] { work(); });
        } catch (const std::system_error &) {
            // Advance PCM inline when the worker cannot be started.
        }
    }

    void schedule(uint64_t cycle, unsigned period) {
        if (!thread.joinable()) {
            PCM_Update(cycle);
            return;
        }
        if (pending.ticks == 0) pending = {cycle, period, 0};
        if (++pending.ticks < BATCH_TICKS) return;

        std::unique_lock lock(mutex);
        changed.wait(lock, [this] { return !busy; });
        job = pending;
        pending = {};
        busy = true;
        submitted = true;
        changed.notify_all();
    }

    void flush() {
        if (submitted) {
            std::unique_lock lock(mutex);
            changed.wait(lock, [this] { return !busy; });
            submitted = false;
        }
        pending.run();
        pending = {};
    }

    void stop() {
        attempted = false;
        if (!thread.joinable()) return;
        flush();
        {
            std::lock_guard lock(mutex);
            stopping = true;
            changed.notify_all();
        }
        thread.join();
        stopping = false;
    }

private:
    void work() {
        pthread_setname_np(pthread_self(), "SC-55 PCM");
        std::unique_lock lock(mutex);
        for (;;) {
            changed.wait(lock, [this] { return busy || stopping; });
            if (stopping) return;
            lock.unlock();
            job.run();
            lock.lock();
            busy = false;
            changed.notify_all();
        }
    }
};
