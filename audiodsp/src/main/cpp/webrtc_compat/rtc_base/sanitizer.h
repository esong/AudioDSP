#ifndef RTC_BASE_SANITIZER_H_
#define RTC_BASE_SANITIZER_H_

#include <stddef.h>

#if defined(__clang__)
#define RTC_NO_SANITIZE(label) __attribute__((no_sanitize(label)))
#else
#define RTC_NO_SANITIZE(label)
#endif

static inline void rtc_MsanCheckInitialized(const void* data,
                                            size_t element_size,
                                            size_t element_count) {
  (void)data;
  (void)element_size;
  (void)element_count;
}

#endif  // RTC_BASE_SANITIZER_H_
