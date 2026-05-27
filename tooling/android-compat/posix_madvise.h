/*
 * Compatibility shim for posix_madvise on Android NDK 26.
 *
 * Android Bionic exposes madvise(2) but not posix_madvise(3). The POSIX
 * advisory values map directly to Linux MADV_* constants (same integers),
 * so this shim wraps madvise() under the POSIX name.
 *
 * Injected via -include in CMAKE_CXX_FLAGS when cross-compiling for Android.
 */
#pragma once
#ifdef __ANDROID__
#ifndef _POSIX_MADVISE_COMPAT_H
#define _POSIX_MADVISE_COMPAT_H

#include <sys/mman.h>

/* Map POSIX advisory names to Linux equivalents */
#ifndef POSIX_MADV_NORMAL
#  define POSIX_MADV_NORMAL     MADV_NORMAL     /* 0 */
#endif
#ifndef POSIX_MADV_SEQUENTIAL
#  define POSIX_MADV_SEQUENTIAL MADV_SEQUENTIAL /* 2 */
#endif
#ifndef POSIX_MADV_RANDOM
#  define POSIX_MADV_RANDOM     MADV_RANDOM     /* 1 */
#endif
#ifndef POSIX_MADV_WILLNEED
#  define POSIX_MADV_WILLNEED   MADV_WILLNEED   /* 3 */
#endif
#ifndef POSIX_MADV_DONTNEED
#  define POSIX_MADV_DONTNEED   MADV_DONTNEED   /* 4 */
#endif

/* Provide posix_madvise as an inline wrapper around madvise */
#ifndef posix_madvise
static inline int posix_madvise(void* addr, size_t len, int advice) {
    return madvise(addr, len, advice);
}
#endif

#endif /* _POSIX_MADVISE_COMPAT_H */
#endif /* __ANDROID__ */
