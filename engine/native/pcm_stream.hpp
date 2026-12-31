#pragma once
#include <algorithm>
#include <array>
#include <atomic>
#include <cerrno>
#include <cstdint>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <vector>

namespace pocket {
// One monotonically advancing clip per reader. Page numbers keep increasing
// through loop wraps. The producer never reuses a slot until the consumer has
// advanced past it, including when the disk is behind the playback cursor.
class PcmStream {
public:
    static constexpr int framesPerPage=16384;
    static constexpr int depth=4;
private:
    static_assert(std::atomic<int64_t>::is_always_lock_free);
    struct Slot {
        std::vector<int16_t> pcm;
        std::atomic<int64_t> ready{-1};
    };
    std::array<Slot,depth> slots;
    const int channels,frames,pages;
    const bool reverse,loop,offline;
    const int64_t offset;
    int fd=-1;
    std::atomic<int64_t> wanted{0};
    int64_t next=0;
    int64_t reading=-1;
    const int16_t* cached=nullptr;
    std::atomic<bool> failed{false};
    std::atomic<int> misses{0};

    bool fill(int64_t sequence) noexcept {
        const int start=int(sequence%pages)*framesPerPage;
        // One overlap frame preserves linear interpolation at page boundaries.
        const int count=std::min(frames-start,framesPerPage+1);
        const int physical=reverse?frames-start-count:start;
        auto& slot=slots[offline?0:sequence%depth];
        const int bytes=count*channels*2;
        auto* dst=reinterpret_cast<unsigned char*>(slot.pcm.data());
        for(int done=0;done<bytes;) {
            auto n=pread(fd,dst+done,bytes-done,offset+physical*channels*2LL+done);
            if(n<0 && errno==EINTR) continue;
            if(n<=0) { failed.store(true); return false; }
            done+=int(n);
        }
        if(reverse) {
            for(int i=0;i<count/2;++i)
                for(int c=0;c<channels;++c)
                    std::swap(slot.pcm[i*channels+c],slot.pcm[(count-1-i)*channels+c]);
        }
        slot.ready.store(sequence,std::memory_order_release);
        return true;
    }
public:
    PcmStream(const char* path,int64_t start,int bytes,int ch,bool backwards,bool repeat,bool render)
        :channels(ch),frames(ch==1 || ch==2 ? bytes/(ch*2) : 0),
         pages((frames+framesPerPage-1)/framesPerPage),reverse(backwards),loop(repeat),
         offline(render),offset(start) {
        if(frames<=0 || start<0 || bytes!=frames*ch*2) return;
        for(int i=0;i<(offline?1:depth);++i) slots[i].pcm.resize((framesPerPage+1)*channels);
        fd=open(path,O_RDONLY|O_CLOEXEC);
        struct stat st{};
        if(fd>=0 && (fstat(fd,&st)!=0 || !S_ISREG(st.st_mode) || start>st.st_size-bytes)) {
            close(fd); fd=-1;
        }
    }
    ~PcmStream() { if(fd>=0) close(fd); }
    int size() const noexcept { return frames; }
    size_t memory() const noexcept { return slots[0].pcm.capacity()*sizeof(int16_t)*(offline?1:depth); }
    bool error() const noexcept { return failed.load(); }
    int latePages() const noexcept { return misses.load(std::memory_order_relaxed); }
    bool prime() noexcept {
        if(fd<0) return false;
        if(!offline) refill();
        return !error();
    }
    // Called by the sole background producer, never the renderer.
    void refill() noexcept {
        if(offline || error()) return;
        const auto current=wanted.load(std::memory_order_acquire);
        next=std::max(next,current);
        const auto limit=loop?current+depth:std::min<int64_t>(pages,current+depth);
        while(next<limit) {
            if(!fill(next)) return;
            ++next;
        }
    }
    // Return the current frame and its neighbor. The caller clamps at file end.
    const int16_t* at(int frame,int64_t cycle) noexcept {
        const int64_t seq=cycle*pages+frame/framesPerPage;
        if(reading!=seq || !cached) {
            const bool changed=reading!=seq;
            if(seq<reading && !offline) return nullptr;
            reading=seq;
            cached=nullptr;
            if(offline) {
                // The offline graph has no producer. Only its render worker enters here.
                if(error() || !fill(seq)) return nullptr;
                cached=slots[0].pcm.data();
            } else {
                if(changed) wanted.store(seq,std::memory_order_release);
                auto& slot=slots[seq%depth];
                if(slot.ready.load(std::memory_order_acquire)!=seq) {
                    if(changed) misses.fetch_add(1,std::memory_order_relaxed);
                    return nullptr;
                }
                cached=slot.pcm.data();
            }
        }
        return cached+(frame%framesPerPage)*channels;
    }
};
}
