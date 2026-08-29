/*
 * AndMTR - native probe engine.
 *
 * One probe = one packet sent with a fixed TTL, plus the wait for whatever comes back:
 *
 *   - an ICMP "time exceeded" from a router along the path (that is the hop address);
 *   - an ICMP echo reply / "port unreachable" from the target (the path ends here);
 *   - nothing at all before the timeout (packet loss).
 *
 * Routers answer with ICMP errors, and an unprivileged Android app cannot open a raw socket to
 * read those.  The way around it is the Linux error queue: both the unprivileged ICMP socket
 * (SOCK_DGRAM/IPPROTO_ICMP, allowed by net.ipv4.ping_group_range which Android sets wide open)
 * and a plain UDP socket deliver incoming ICMP errors through recvmsg(MSG_ERRQUEUE) when
 * IP_RECVERR is set, and the router address rides along in the SO_EE_OFFENDER control message.
 * That is exactly how modern unprivileged traceroute works, and it needs no root here either.
 *
 * Each hop worker owns its own socket, so replies never have to be demultiplexed across hops:
 * the kernel already delivers to the socket that sent the offending packet.
 */

#include <errno.h>
#include <netinet/in.h>
#include <netinet/ip.h>
#include <netinet/ip_icmp.h>
#include <netinet/icmp6.h>
#include <poll.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <time.h>
#include <unistd.h>

#include <linux/errqueue.h>

#include "andmtr_core.h"

#define UDP_PORT_BASE 33434
#define UDP_PORT_SPAN 64

#define MAX_PACKET 1500

struct andmtr_sock {
    int fd;
    int family;   /* AF_INET | AF_INET6 */
    int mode;     /* ANDMTR_ANDMTR_MODE_ICMP | ANDMTR_ANDMTR_MODE_UDP */
    int raw;      /* 1 when the socket is SOCK_RAW: IPv4 reads then carry the IP header */
    uint16_t ident;
};

typedef struct andmtr_sock probe_sock;

static uint16_t checksum16(const void *data, size_t len) {
    const uint8_t *p = (const uint8_t *) data;
    uint32_t sum = 0;
    while (len > 1) {
        sum += (uint32_t) ((p[0] << 8) | p[1]);
        p += 2;
        len -= 2;
    }
    if (len == 1) sum += (uint32_t) (p[0] << 8);
    while (sum >> 16) sum = (sum & 0xffff) + (sum >> 16);
    return (uint16_t) ~sum;
}

static int64_t now_micros(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t) ts.tv_sec * 1000000LL + ts.tv_nsec / 1000LL;
}

static uint16_t udp_port_for(int seq) {
    return (uint16_t) (UDP_PORT_BASE + (seq % UDP_PORT_SPAN));
}

/* ------------------------------------------------------------------ helpers */

static socklen_t build_dest(probe_sock *ps, const uint8_t *addr, int seq,
                            struct sockaddr_storage *out) {
    memset(out, 0, sizeof(*out));
    if (ps->family == AF_INET) {
        struct sockaddr_in *sin = (struct sockaddr_in *) out;
        sin->sin_family = AF_INET;
        sin->sin_port = ps->mode == ANDMTR_MODE_UDP ? htons(udp_port_for(seq)) : 0;
        memcpy(&sin->sin_addr, addr, 4);
        return sizeof(*sin);
    }
    struct sockaddr_in6 *sin6 = (struct sockaddr_in6 *) out;
    sin6->sin6_family = AF_INET6;
    sin6->sin6_port = ps->mode == ANDMTR_MODE_UDP ? htons(udp_port_for(seq)) : 0;
    memcpy(&sin6->sin6_addr, addr, 16);
    return sizeof(*sin6);
}

static int addr_of(const struct sockaddr *sa, uint8_t *out) {
    if (sa == NULL) return 0;
    if (sa->sa_family == AF_INET) {
        memcpy(out, &((const struct sockaddr_in *) sa)->sin_addr, 4);
        return 4;
    }
    if (sa->sa_family == AF_INET6) {
        memcpy(out, &((const struct sockaddr_in6 *) sa)->sin6_addr, 16);
        return 16;
    }
    return 0;
}

/*
 * An ICMP error quotes the packet that triggered it.  For an ICMP probe the quote starts at the
 * echo header we sent, so the sequence number identifies the probe; for a UDP probe the kernel
 * hands us the original destination in msg_name instead, and the port carries the sequence.
 */
static int quote_matches(probe_sock *ps, const uint8_t *data, ssize_t len,
                         const struct sockaddr_storage *from, socklen_t fromlen, int seq) {
    if (ps->mode == ANDMTR_MODE_UDP) {
        if (fromlen == 0) return 1; /* nothing to check against - accept */
        uint16_t want = htons(udp_port_for(seq));
        if (from->ss_family == AF_INET) return ((const struct sockaddr_in *) from)->sin_port == want;
        if (from->ss_family == AF_INET6) return ((const struct sockaddr_in6 *) from)->sin6_port == want;
        return 1;
    }
    if (len < 8) return 1; /* the router quoted less than the echo header - accept */
    uint16_t got = (uint16_t) ((data[6] << 8) | data[7]);
    return got == (uint16_t) seq;
}

static int classify_icmp(int family, int type, int code) {
    if (family == AF_INET) {
        if (type == ICMP_TIME_EXCEEDED) return ANDMTR_ST_TTL_EXPIRED;
        if (type == ICMP_ECHOREPLY) return ANDMTR_ST_REPLY;
        if (type == ICMP_DEST_UNREACH) {
            /* Port unreachable from the target is how a UDP traceroute learns it arrived. */
            return code == ICMP_PORT_UNREACH ? ANDMTR_ST_REPLY : ANDMTR_ST_UNREACHABLE;
        }
        return ANDMTR_ST_UNREACHABLE;
    }
    if (type == ICMP6_TIME_EXCEEDED) return ANDMTR_ST_TTL_EXPIRED;
    if (type == ICMP6_ECHO_REPLY) return ANDMTR_ST_REPLY;
    if (type == ICMP6_DST_UNREACH) {
        return code == ICMP6_DST_UNREACH_NOPORT ? ANDMTR_ST_REPLY : ANDMTR_ST_UNREACHABLE;
    }
    return ANDMTR_ST_UNREACHABLE;
}

/* Returns a ST_* status, 0 when the datagram was not ours, or -errno. */
static int drain_errqueue(probe_sock *ps, int seq, uint8_t *out_addr, int *out_len,
                          int *out_type, int *out_code) {
    uint8_t data[MAX_PACKET];
    char control[512];
    struct sockaddr_storage from;
    struct iovec iov = {.iov_base = data, .iov_len = sizeof(data)};
    struct msghdr msg;

    memset(&msg, 0, sizeof(msg));
    msg.msg_name = &from;
    msg.msg_namelen = sizeof(from);
    msg.msg_iov = &iov;
    msg.msg_iovlen = 1;
    msg.msg_control = control;
    msg.msg_controllen = sizeof(control);
    memset(&from, 0, sizeof(from));

    ssize_t n = recvmsg(ps->fd, &msg, MSG_ERRQUEUE);
    if (n < 0) return errno == EAGAIN ? 0 : -errno;
    if (!quote_matches(ps, data, n, &from, msg.msg_namelen, seq)) return 0;

    for (struct cmsghdr *cm = CMSG_FIRSTHDR(&msg); cm != NULL; cm = CMSG_NXTHDR(&msg, cm)) {
        int is_err = (cm->cmsg_level == IPPROTO_IP && cm->cmsg_type == IP_RECVERR) ||
                     (cm->cmsg_level == IPPROTO_IPV6 && cm->cmsg_type == IPV6_RECVERR);
        if (!is_err) continue;

        struct sock_extended_err *ee = (struct sock_extended_err *) CMSG_DATA(cm);
        if (ee->ee_origin == SO_EE_ORIGIN_ICMP || ee->ee_origin == SO_EE_ORIGIN_ICMP6) {
            *out_len = addr_of(SO_EE_OFFENDER(ee), out_addr);
            *out_type = ee->ee_type;
            *out_code = ee->ee_code;
            int family = ee->ee_origin == SO_EE_ORIGIN_ICMP ? AF_INET : AF_INET6;
            return classify_icmp(family, ee->ee_type, ee->ee_code);
        }
        if (ee->ee_origin == SO_EE_ORIGIN_LOCAL) {
            /* No route, MTU problems, network down: a local failure, not a hop answering. */
            *out_type = 0;
            *out_code = 0;
            *out_len = 0;
            return ANDMTR_ST_LOCAL_ERROR;
        }
    }
    return 0;
}

/* Returns a ST_* status, or 0 when the datagram was not a reply to this probe. */
static int read_reply(probe_sock *ps, int seq, uint8_t *out_addr, int *out_len,
                      int *out_type, int *out_code) {
    uint8_t buf[MAX_PACKET];
    struct sockaddr_storage from;
    socklen_t fromlen = sizeof(from);
    memset(&from, 0, sizeof(from));

    ssize_t n = recvfrom(ps->fd, buf, sizeof(buf), 0, (struct sockaddr *) &from, &fromlen);
    if (n < 0) return errno == EAGAIN ? 0 : -errno;
    if (ps->mode == ANDMTR_MODE_UDP) return 0; /* a UDP probe only ever hears back through the error queue */

    const uint8_t *icmp = buf;
    ssize_t len = n;
    if (ps->raw && ps->family == AF_INET) { /* raw IPv4 reads still carry the IP header */
        if (n < 20) return 0;
        size_t ihl = (size_t) (buf[0] & 0x0f) * 4;
        if ((size_t) n <= ihl) return 0;
        icmp = buf + ihl;
        len = n - (ssize_t) ihl;
    }
    if (len < 8) return 0;

    int type = icmp[0];
    int code = icmp[1];
    int is_echo_reply = (ps->family == AF_INET) ? type == ICMP_ECHOREPLY : type == ICMP6_ECHO_REPLY;

    if (is_echo_reply) {
        uint16_t got = (uint16_t) ((icmp[6] << 8) | icmp[7]);
        if (got != (uint16_t) seq) return 0;
        *out_len = addr_of((struct sockaddr *) &from, out_addr);
        *out_type = type;
        *out_code = code;
        return ANDMTR_ST_REPLY;
    }

    /*
     * A raw socket also sees the router errors directly.  The quoted packet sits behind the
     * 8 byte ICMP header plus the quoted IP header; match it on the echo sequence number.
     */
    const uint8_t *quote = icmp + 8;
    ssize_t quote_len = len - 8;
    if (ps->family == AF_INET) {
        if (quote_len < 20) return 0;
        size_t ihl = (size_t) (quote[0] & 0x0f) * 4;
        if ((size_t) quote_len <= ihl) return 0;
        quote += ihl;
        quote_len -= (ssize_t) ihl;
    } else {
        if (quote_len < 40) return 0;
        quote += 40;
        quote_len -= 40;
    }
    if (quote_len >= 8) {
        uint16_t got = (uint16_t) ((quote[6] << 8) | quote[7]);
        if (got != (uint16_t) seq) return 0;
    }
    *out_len = addr_of((struct sockaddr *) &from, out_addr);
    *out_type = type;
    *out_code = code;
    return classify_icmp(ps->family, type, code);
}

/* ------------------------------------------------------------------ lifecycle */

andmtr_sock *andmtr_open(int ipv6, int mode, int *err) {
    int family = ipv6 ? AF_INET6 : AF_INET;
    int raw = 0;
    int fd;

    if (mode == ANDMTR_MODE_UDP) {
        fd = socket(family, SOCK_DGRAM, IPPROTO_UDP);
    } else {
        /* Unprivileged ICMP socket first; SOCK_RAW only ever succeeds on a rooted device. */
        fd = socket(family, SOCK_DGRAM, ipv6 ? IPPROTO_ICMPV6 : IPPROTO_ICMP);
        if (fd < 0) {
            fd = socket(family, SOCK_RAW, ipv6 ? IPPROTO_ICMPV6 : IPPROTO_ICMP);
            raw = 1;
        }
    }
    if (fd < 0) {
        if (err) *err = errno;
        return NULL;
    }

    int on = 1;
    if (family == AF_INET) {
        setsockopt(fd, IPPROTO_IP, IP_RECVERR, &on, sizeof(on));
    } else {
        setsockopt(fd, IPPROTO_IPV6, IPV6_RECVERR, &on, sizeof(on));
    }

    andmtr_sock *sock = (andmtr_sock *) calloc(1, sizeof(andmtr_sock));
    if (sock == NULL) {
        close(fd);
        if (err) *err = ENOMEM;
        return NULL;
    }
    sock->fd = fd;
    sock->family = family;
    sock->mode = mode;
    sock->raw = raw;
    sock->ident = (uint16_t) (getpid() ^ (fd << 8));
    return sock;
}

void andmtr_close(andmtr_sock *sock) {
    if (sock == NULL) return;
    if (sock->fd >= 0) close(sock->fd);
    free(sock);
}

int andmtr_self_test(int ipv6) {
    int family = ipv6 ? AF_INET6 : AF_INET;
    int fd = socket(family, SOCK_DGRAM, ipv6 ? IPPROTO_ICMPV6 : IPPROTO_ICMP);
    if (fd < 0) {
        int saved = errno;
        fd = socket(family, SOCK_RAW, ipv6 ? IPPROTO_ICMPV6 : IPPROTO_ICMP);
        if (fd < 0) return -saved;
        close(fd);
        return 2; /* raw only: the device is rooted or unusually permissive */
    }
    close(fd);
    return 1;
}

/* ------------------------------------------------------------------- probing */

int andmtr_probe(andmtr_sock *ps, const uint8_t *addr, int ttl, int seq,
                 int payload_size, int timeout_ms, andmtr_result *out) {
    if (ps == NULL || out == NULL) return -EINVAL;

    memset(out, 0, sizeof(*out));
    out->status = ANDMTR_ST_TIMEOUT;

    if (ps->family == AF_INET) {
        if (setsockopt(ps->fd, IPPROTO_IP, IP_TTL, &ttl, sizeof(ttl)) < 0) return -errno;
    } else {
        if (setsockopt(ps->fd, IPPROTO_IPV6, IPV6_UNICAST_HOPS, &ttl, sizeof(ttl)) < 0) {
            return -errno;
        }
    }

    struct sockaddr_storage dst;
    socklen_t dst_len = build_dest(ps, addr, seq, &dst);

    uint8_t packet[MAX_PACKET];
    size_t packet_len;
    if (payload_size < 0) payload_size = 0;
    if (payload_size > MAX_PACKET - 8) payload_size = MAX_PACKET - 8;

    if (ps->mode == ANDMTR_MODE_ICMP) {
        memset(packet, 0, 8);
        packet[0] = (uint8_t) (ps->family == AF_INET ? ICMP_ECHO : ICMP6_ECHO_REQUEST);
        packet[4] = (uint8_t) (ps->ident >> 8);
        packet[5] = (uint8_t) (ps->ident & 0xff);
        packet[6] = (uint8_t) ((seq >> 8) & 0xff);
        packet[7] = (uint8_t) (seq & 0xff);
        for (int i = 0; i < payload_size; i++) packet[8 + i] = (uint8_t) (0x40 + (i % 0x40));
        packet_len = 8 + (size_t) payload_size;
        if (ps->family == AF_INET) {
            /* Ping sockets recompute this, raw sockets do not. */
            uint16_t sum = checksum16(packet, packet_len);
            packet[2] = (uint8_t) (sum >> 8);
            packet[3] = (uint8_t) (sum & 0xff);
        }
    } else {
        packet_len = payload_size > 0 ? (size_t) payload_size : 1;
        for (size_t i = 0; i < packet_len; i++) packet[i] = (uint8_t) (0x40 + (i % 0x40));
    }

    int64_t sent_at = now_micros();
    if (sendto(ps->fd, packet, packet_len, 0, (struct sockaddr *) &dst, dst_len) < 0) {
        return -errno;
    }

    int64_t deadline = sent_at + (int64_t) timeout_ms * 1000LL;
    for (;;) {
        int64_t remaining_us = deadline - now_micros();
        if (remaining_us <= 0) return ANDMTR_ST_TIMEOUT;

        struct pollfd pfd;
        pfd.fd = ps->fd;
        pfd.events = POLLIN | POLLERR;
        pfd.revents = 0;

        int ready = poll(&pfd, 1, (int) ((remaining_us + 999) / 1000));
        if (ready == 0) return ANDMTR_ST_TIMEOUT;
        if (ready < 0) {
            if (errno == EINTR) continue;
            return -errno;
        }

        int status = 0;
        if (pfd.revents & (POLLERR | POLLHUP)) {
            status = drain_errqueue(ps, seq, out->addr, &out->addr_len,
                                    &out->icmp_type, &out->icmp_code);
            if (status < 0) return status;
        }
        if (status == 0 && (pfd.revents & POLLIN)) {
            status = read_reply(ps, seq, out->addr, &out->addr_len,
                                &out->icmp_type, &out->icmp_code);
            if (status < 0) return status;
        }
        if (status == 0) continue;

        out->status = status;
        out->rtt_us = (int) (now_micros() - sent_at);
        return status;
    }
}
