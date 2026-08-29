/* AndMTR - probe engine, free of any JNI so it can be built and exercised on a plain host. */
#ifndef ANDMTR_CORE_H
#define ANDMTR_CORE_H

#include <stdint.h>

/* Probe outcomes, kept in sync with NativeProbe.kt */
#define ANDMTR_ST_TIMEOUT       0
#define ANDMTR_ST_TTL_EXPIRED   1
#define ANDMTR_ST_REPLY         2
#define ANDMTR_ST_UNREACHABLE   3
#define ANDMTR_ST_LOCAL_ERROR   4

#define ANDMTR_MODE_ICMP 0
#define ANDMTR_MODE_UDP  1

typedef struct andmtr_sock andmtr_sock;

typedef struct {
    int status;        /* ANDMTR_ST_* */
    int rtt_us;
    int icmp_type;
    int icmp_code;
    int addr_len;      /* 0, 4 or 16 */
    uint8_t addr[16];  /* the hop that answered */
} andmtr_result;

/* ipv6: 0 for IPv4. mode: ANDMTR_MODE_*. Returns NULL on failure and sets *err to errno. */
andmtr_sock *andmtr_open(int ipv6, int mode, int *err);
void andmtr_close(andmtr_sock *sock);

/* Sends one probe and waits for the answer. Returns the status, or -errno on a hard failure. */
int andmtr_probe(andmtr_sock *sock, const uint8_t *dest, int ttl, int seq,
                 int payload_size, int timeout_ms, andmtr_result *out);

/* 1 = unprivileged ICMP socket available, 2 = raw only, -errno = neither. */
int andmtr_self_test(int ipv6);

#endif /* ANDMTR_CORE_H */
