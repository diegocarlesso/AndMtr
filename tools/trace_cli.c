/*
 * Host-side harness for the probe engine: builds andmtr_core.c on a normal Linux box and runs a
 * real trace, so the socket, TTL and error-queue paths can be exercised without a device.
 *
 *   cc -O2 -o trace_cli tools/trace_cli.c app/src/main/cpp/andmtr_core.c -Iapp/src/main/cpp
 *   ./trace_cli 1.1.1.1 [icmp|udp] [max_hops]
 */

#include <arpa/inet.h>
#include <netdb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>

#include "andmtr_core.h"

int main(int argc, char **argv) {
    if (argc < 2) {
        fprintf(stderr, "usage: %s <host> [icmp|udp] [max_hops]\n", argv[0]);
        return 2;
    }
    int mode = (argc > 2 && strcmp(argv[2], "udp") == 0) ? ANDMTR_MODE_UDP : ANDMTR_MODE_ICMP;
    int max_hops = argc > 3 ? atoi(argv[3]) : 30;

    struct addrinfo hints, *res;
    memset(&hints, 0, sizeof(hints));
    hints.ai_family = AF_INET;
    if (getaddrinfo(argv[1], NULL, &hints, &res) != 0) {
        fprintf(stderr, "cannot resolve %s\n", argv[1]);
        return 1;
    }
    uint8_t dest[4];
    memcpy(dest, &((struct sockaddr_in *) res->ai_addr)->sin_addr, 4);
    freeaddrinfo(res);

    char shown[64];
    inet_ntop(AF_INET, dest, shown, sizeof(shown));
    printf("self test: %d\n", andmtr_self_test(0));
    printf("trace to %s (%s), %s probes\n\n", argv[1], shown,
           mode == ANDMTR_MODE_UDP ? "UDP" : "ICMP");

    for (int ttl = 1; ttl <= max_hops; ttl++) {
        int err = 0;
        andmtr_sock *sock = andmtr_open(0, mode, &err);
        if (sock == NULL) {
            fprintf(stderr, "open failed: errno %d\n", err);
            return 1;
        }
        printf("%2d ", ttl);
        int done = 0;
        for (int probe = 0; probe < 3; probe++) {
            andmtr_result result;
            int status = andmtr_probe(sock, dest, ttl, ttl * 100 + probe, 56, 2000, &result);
            if (status < 0) {
                printf(" error(%d)", -status);
                continue;
            }
            if (status == ANDMTR_ST_TIMEOUT) {
                printf(" *");
                continue;
            }
            char hop[64] = "?";
            if (result.addr_len == 4) inet_ntop(AF_INET, result.addr, hop, sizeof(hop));
            printf(" %s %.1fms%s", hop, result.rtt_us / 1000.0,
                   status == ANDMTR_ST_REPLY ? " (target)" : "");
            if (status == ANDMTR_ST_REPLY) done = 1;
        }
        printf("\n");
        andmtr_close(sock);
        if (done) break;
    }
    return 0;
}
