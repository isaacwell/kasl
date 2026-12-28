package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HostResourcesTest {

    private static final long GIB = 1024L * 1024 * 1024;

    /** Apple Silicon(페이지 16KB)의 vm_stat 견본. */
    private static final String VM_STAT = """
            Mach Virtual Memory Statistics: (page size of 16384 bytes)
            Pages free:                                4096.
            Pages active:                            600000.
            Pages inactive:                          500000.
            Pages speculative:                        20000.
            Pages throttled:                              0.
            Pages wired down:                        200000.
            Pages purgeable:                          10000.
            "Translation faults":                 123456789.
            Pages copy-on-write:                    1234567.
            Pages zero filled:                    987654321.
            Pages reactivated:                       123456.
            Pages purged:                             12345.
            File-backed pages:                       400000.
            Anonymous pages:                         720000.
            Pages stored in compressor:              300000.
            Pages occupied by compressor:            100000.
            Decompressions:                          111111.
            Compressions:                            222222.
            Pageins:                                 333333.
            Pageouts:                                  4444.
            Swapins:                                      0.
            Swapouts:                                     0.
            """;

    /** podman machine(CPU 7, 메모리 6144MiB) 안의 podman info --format json 견본(줄임). */
    private static final String PODMAN_INFO = """
            {
              "host": {
                "arch": "arm64",
                "buildahVersion": "1.41.0",
                "cgroupControllers": [ "cpu", "memory" ],
                "cpuUtilization": { "userPercent": 1.2, "systemPercent": 0.8, "idlePercent": 98 },
                "cpus": 7,
                "distribution": { "distribution": "fedora", "version": "42" },
                "memFree": 5100000000,
                "memTotal": 6203000832,
                "os": "linux"
              },
              "store": { "graphRoot": "/var/lib/containers/storage" },
              "version": { "Version": "5.6.0" }
            }
            """;

    @Nested
    @DisplayName("parseMemAvailable 테스트")
    class ParseMemAvailableTest {

        @Test
        @DisplayName("/proc/meminfo의 MemAvailable(kB)을 바이트로 읽는다")
        void parseMemAvailable_meminfo_returnsBytes() {
            // Given
            String meminfo = "MemTotal:       16000000 kB\nMemFree:  1000 kB\nMemAvailable:    8000000 kB\n";

            // When
            OptionalLong available = HostResources.parseMemAvailable(meminfo);

            // Then
            assertThat(available).hasValue(8_000_000L * 1024);
        }

        @Test
        @DisplayName("MemAvailable 줄이 없으면 빈 값이다")
        void parseMemAvailable_noLine_returnsEmpty() {
            // Given
            String meminfo = "MemTotal:       16000000 kB\n";

            // When
            OptionalLong available = HostResources.parseMemAvailable(meminfo);

            // Then
            assertThat(available).isEmpty();
        }
    }

    @Nested
    @DisplayName("parseVmStat 테스트")
    class ParseVmStatTest {

        @Test
        @DisplayName("free, inactive, speculative, purgeable 페이지를 더해 페이지 크기를 곱한다")
        void parseVmStat_sample_sumsReclaimablePages() {
            // When
            OptionalLong available = HostResources.parseVmStat(VM_STAT);

            // Then
            assertThat(available).hasValue((4096L + 500_000 + 20_000 + 10_000) * 16384);
        }

        @Test
        @DisplayName("페이지 크기 줄이 없으면 빈 값이다")
        void parseVmStat_noPageSize_returnsEmpty() {
            // Given
            String output = "Pages free: 4096.\nPages inactive: 500000.\n";

            // When
            OptionalLong available = HostResources.parseVmStat(output);

            // Then
            assertThat(available).isEmpty();
        }

        @Test
        @DisplayName("오류 문구처럼 free 줄이 없는 출력은 빈 값이다")
        void parseVmStat_noFreeLine_returnsEmpty() {
            // Given
            String output = "Mach Virtual Memory Statistics: (page size of 16384 bytes)\n";

            // When
            OptionalLong available = HostResources.parseVmStat(output);

            // Then
            assertThat(available).isEmpty();
        }
    }

    @Nested
    @DisplayName("parsePodmanInfo 테스트")
    class ParsePodmanInfoTest {

        @Test
        @DisplayName("podman info JSON의 host.cpus와 host.memTotal을 읽는다")
        void parsePodmanInfo_podmanJson_returnsVm() {
            // When
            Optional<HostResources.Vm> vm = HostResources.parsePodmanInfo(PODMAN_INFO);

            // Then
            assertThat(vm).contains(new HostResources.Vm(7, 6_203_000_832L));
        }

        @Test
        @DisplayName("docker info JSON의 NCPU와 MemTotal도 읽는다")
        void parsePodmanInfo_dockerJson_returnsVm() {
            // Given
            String json = "{\"ID\":\"x\",\"NCPU\":8,\"MemTotal\":8233000000,\"OSType\":\"linux\"}";

            // When
            Optional<HostResources.Vm> vm = HostResources.parsePodmanInfo(json);

            // Then
            assertThat(vm).contains(new HostResources.Vm(8, 8_233_000_000L));
        }

        @Test
        @DisplayName("cgroupControllers에 cpu가 있으면 컨테이너에 CPU 상한을 줄 수 있다고 본다(cpuset만 있거나 목록이 없으면 아니다)")
        void parseCpuController_controllers_cpuOnly() {
            // When / Then
            assertThat(HostResources.parseCpuController(
                    "{\"host\":{\"cgroupControllers\":[\"cpuset\",\"cpu\",\"io\",\"memory\",\"pids\"],\"cpus\":16}}"))
                    .isTrue();
            assertThat(HostResources.parseCpuController(
                    "{\"host\":{\"cgroupControllers\": [ \"cpuset\", \"memory\", \"pids\" ],\"cpus\":16}}")).isFalse();
            assertThat(HostResources.parseCpuController("{\"host\":{\"cgroupControllers\":[],\"cpus\":16}}"))
                    .isFalse();
            assertThat(HostResources.parseCpuController("{\"NCPU\":8,\"MemTotal\":8233000000}")).isFalse();
        }

        @Test
        @DisplayName("머신에 닿지 못한 출력은 빈 값이다")
        void parsePodmanInfo_error_returnsEmpty() {
            // Given
            String output = "Cannot connect to Podman. Please verify your connection to the Linux system";

            // When
            Optional<HostResources.Vm> vm = HostResources.parsePodmanInfo(output);

            // Then
            assertThat(vm).isEmpty();
        }
    }

    @Nested
    @DisplayName("availableMemory 테스트")
    class AvailableMemoryTest {

        @Test
        @DisplayName("리눅스는 MemAvailable을 쓴다")
        void availableMemory_linux_usesMemAvailable() {
            // When
            HostResources.Memory memory = HostResources.availableMemory("Linux",
                    Optional.of("MemAvailable:    8000000 kB\n"), Optional.empty(), 1, 16 * GIB);

            // Then
            assertThat(memory).isEqualTo(new HostResources.Memory(8_000_000L * 1024, "MemAvailable"));
        }

        @Test
        @DisplayName("macOS는 JVM의 빈 메모리 대신 vm_stat의 값을 쓴다")
        void availableMemory_mac_usesVmStat() {
            // When
            HostResources.Memory memory = HostResources.availableMemory("Mac OS X", Optional.empty(),
                    Optional.of(VM_STAT), 68L * 1024 * 1024, 36 * GIB);

            // Then
            assertThat(memory).isEqualTo(
                    new HostResources.Memory((4096L + 500_000 + 20_000 + 10_000) * 16384, "vm_stat"));
        }

        @Test
        @DisplayName("macOS에서 vm_stat이 전체 메모리보다 크게 나오면 전체 메모리로 자른다")
        void availableMemory_macOverTotal_capsAtTotal() {
            // When
            HostResources.Memory memory = HostResources.availableMemory("Mac OS X", Optional.empty(),
                    Optional.of(VM_STAT), 1, 4 * GIB);

            // Then
            assertThat(memory.availableBytes()).isEqualTo(4 * GIB);
        }

        @Test
        @DisplayName("macOS에서 vm_stat을 읽지 못하면 전체 메모리의 절반으로 잡고 까닭을 적는다")
        void availableMemory_macWithoutVmStat_usesHalfOfTotal() {
            // When
            HostResources.Memory memory = HostResources.availableMemory("Mac OS X", Optional.empty(),
                    Optional.empty(), 68L * 1024 * 1024, 36 * GIB);

            // Then
            assertThat(memory).isEqualTo(new HostResources.Memory(18 * GIB, "vm_stat을 읽지 못해 전체 메모리의 절반으로 잡음"));
        }

        @Test
        @DisplayName("Windows는 JVM이 보는 사용 가능 메모리(대기 목록 포함)를 쓴다")
        void availableMemory_windows_usesJvmFree() {
            // When
            HostResources.Memory memory = HostResources.availableMemory("Windows 11", Optional.empty(),
                    Optional.empty(), 12 * GIB, 32 * GIB);

            // Then
            assertThat(memory).isEqualTo(new HostResources.Memory(12 * GIB, "Windows 사용 가능 메모리"));
        }

        @Test
        @DisplayName("리눅스에서 /proc/meminfo를 읽지 못하면 전체 메모리의 절반으로 잡는다")
        void availableMemory_linuxWithoutMeminfo_usesHalfOfTotal() {
            // When
            HostResources.Memory memory = HostResources.availableMemory("Linux", Optional.empty(),
                    Optional.empty(), 1, 16 * GIB);

            // Then
            assertThat(memory.availableBytes()).isEqualTo(8 * GIB);
        }
    }
}
