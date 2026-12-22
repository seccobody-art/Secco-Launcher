#ifndef SECCO_LEAK_H
#define SECCO_LEAK_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

void secco_leak_init(void);
void secco_leak_context_lost(void);
void secco_leak_bulk_cleanup(void);
void secco_leak_texture_created(void);
void secco_leak_texture_deleted(void);
void secco_leak_buffer_created(void);
void secco_leak_buffer_deleted(void);
const char* mg_secco_get_leaks(void);

#ifdef __cplusplus
}
#endif

#endif // SECCO_LEAK_H