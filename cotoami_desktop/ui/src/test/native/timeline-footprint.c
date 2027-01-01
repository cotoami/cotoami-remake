// Test-only macOS sampler. Keep private attribution out of the application.
// Supply the dedicated check process and its WebContent PID, not a name match.
#include <libproc.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/resource.h>
#include <sys/time.h>
#include <unistd.h>

extern pid_t responsibility_get_pid_responsible_for_pid(pid_t) __attribute__((weak_import));

int main(int argc, char **argv) {
    if ((argc != 3 && argc != 4) || !responsibility_get_pid_responsible_for_pid) return 1;
    int limit = 1800;
    int inspect = argc == 4 && !strcmp(argv[3], "--inspect");
    if (inspect) {
        limit = 18000; // Includes two post-workload Inspector recordings.
    } else if (argc == 4) {
        if (strcmp(argv[3], "--soak")) return 1;
        limit = 9000; // 15 minutes at 10 Hz, including idle and pressure controls.
    }
    pid_t host = atoi(argv[1]), pid = atoi(argv[2]);
    char path[PROC_PIDPATHINFO_MAXSIZE];
    if (host <= 0 || pid <= 0 ||
        proc_pidpath(host, path, sizeof path) <= 0 ||
        !strstr(path, "/Readiness Checks ") || !strstr(path, ".app/Contents/MacOS/Cotoami") ||
        proc_pidpath(pid, path, sizeof path) <= 0 ||
        !strrchr(path, '/') || strcmp(strrchr(path, '/'), "/com.apple.WebKit.WebContent"))
        return 2;
    puts(inspect ? "timeMs,footprint,lifetimePeak,resident,wired" :
                   "timeMs,footprint,lifetimePeak");
    for (int i = 0; i < limit; i++) {
        struct rusage_info_v4 usage;
        struct timeval time;
        if (responsibility_get_pid_responsible_for_pid(pid) != host ||
            proc_pid_rusage(pid, RUSAGE_INFO_V4, (rusage_info_t *)&usage)) return 3;
        gettimeofday(&time, NULL);
        printf("%ld%03d,%llu,%llu", time.tv_sec, time.tv_usec / 1000,
               usage.ri_phys_footprint, usage.ri_lifetime_max_phys_footprint);
        if (inspect) printf(",%llu,%llu", usage.ri_resident_size, usage.ri_wired_size);
        putchar('\n');
        fflush(stdout);
        usleep(100000);
    }
}
