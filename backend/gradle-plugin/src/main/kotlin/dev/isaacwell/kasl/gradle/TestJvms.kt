package dev.isaacwell.kasl.gradle

import dev.isaacwell.kasl.devtools.core.HostResources
import org.gradle.api.invocation.Gradle
import org.gradle.api.logging.Logging
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Optional
import java.util.function.Function
import javax.inject.Inject

/**
 * 한 빌드에서 동시에 도는 테스트 JVM의 수.
 *
 * 모듈의 테스트 작업은 동시에 돌고(`org.gradle.parallel`) 테스트가 많은 모듈은 여러 JVM으로 나뉜다. 테스트 JVM마다
 * 힙([HEAP_MB], 기본 플러그인의 `maxHeapSize`)과 힙 밖의 메모리, PostgreSQL 컨테이너 하나를 쓰므로 PC에 맞춰 동시에 도는
 * 테스트 JVM의 총수 **예산**을 정한다:
 *
 * 예산 = min(CPU 수, (쓸 수 있는 메모리 − [RESERVE_MB]) / [PER_JVM_MB], VM의 CPU 수, (VM 메모리 − [VM_RESERVE_MB]) / [CONTAINER_MB]), 적어도 1.
 *
 * - 테스트 JVM 하나에 [PER_JVM_MB]MB를 잡는다: 힙 768MB, 힙 밖(메타스페이스, 코드 캐시, 스레드) 약 400MB, PostgreSQL 컨테이너 약 300MB.
 *   테스트 JVM 10개를 함께 돌려 잰 값은 하나에 약 1.2GB라 0.3GB의 여유가 있다.
 * - [RESERVE_MB]MB는 예산을 잰 뒤(빌드의 설정 단계) Gradle 데몬이 더 쓰는 몫이다. 그때 이미 쓰고 있는 메모리는 쓸 수 있는 메모리에서 빠져 있다.
 *   컴파일은 데몬 안에서 하므로 따로 도는 컴파일 프로세스는 없다. 새로 시작한 데몬(`--no-daemon`, CI의 첫 빌드)은 설정 단계의 RSS 약 0.5GB에서
 *   최고 약 2.7GB(힙 상한 3GB로 잰 값)까지 늘어 약 2.2GB를 더 쓴다. 이미 실행 중이던 데몬은 쉴 때 약 1.5GB라 더 쓰는 몫이 이보다 작다.
 *   넘치는 0.2GB 안팎은 테스트 JVM 몫의 여유가 덮으므로 2GB로 둔다.
 * - 쓸 수 있는 메모리는 kasl-devtools의 `HostResources`가 OS별로 잰다(리눅스 `MemAvailable`, macOS `vm_stat`, Windows 사용 가능 메모리,
 *   읽지 못하면 전체의 절반). check-all 대기열의 예산과 같은 코드다(빌드가 그 파일을 복사해 컴파일한다). 빌드를 시작할 때 한 번 잰다([Measured]).
 * - VM: macOS·Windows에서는 테스트 JVM마다 띄우는 컨테이너가 podman machine 안에서 돈다. `podman info`로 머신의 CPU 수와 메모리를 읽어
 *   상한으로 삼는다. 컨테이너 하나에 [CONTAINER_MB]MB(PostgreSQL 약 300MB에 여유), 머신의 OS와 Podman에 [VM_RESERVE_MB]MB를 잡는다.
 *   리눅스는 컨테이너가 이 PC에서 바로 돌아 위의 메모리에 이미 들어 있으므로 보지 않는다. 읽지 못하면 호스트 기준만 쓰고 그 사실을 알린다.
 *
 * 예산을 이렇게 나눈다. 여러 JVM으로 나누는 모듈([SPLIT])은 min(바라는 수, 예산 / 2)개로 나누고, 테스트 작업이 함께 쓰는
 * 빌드 서비스([Slots])가 동시에 도는 테스트 작업의 수를 예산 − (나눈 모듈이 더 쓰는 JVM 수)로 막는다. 그래서 어떤 작업들이
 * 함께 돌아도 테스트 JVM의 총수가 예산을 넘지 않는다. Gradle의 `--max-workers`(기본은 CPU 수)도 따로 지킨다(테스트 JVM마다
 * worker 하나를 쓴다).
 *
 * 바꾸기: 환경 변수 [ENV] 또는 Gradle 속성 [PROPERTY](`-Pkasl.testJvms=1`)에 예산을 준다. 1이면 테스트 작업을 하나씩,
 * 한 JVM으로 돌린다. CI 러너처럼 메모리를 다른 일과 나눠 쓰거나 측정이 맞지 않을 때 쓴다.
 */
object TestJvms {
    /** 예산을 바꾸는 환경 변수. check-all이 단계에 넘기는 변수다(CheckAllCommand.KEPT_ENV). */
    const val ENV = "KASL_TEST_JVMS"

    /** 예산을 바꾸는 Gradle 속성. 환경 변수보다 먼저다. */
    const val PROPERTY = "kasl.testJvms"

    /** 테스트 JVM의 힙(기본 플러그인의 `maxHeapSize`). */
    const val HEAP_MB = 768

    /** 테스트 JVM 하나(힙, 힙 밖, PostgreSQL 컨테이너)에 잡는 메모리. */
    const val PER_JVM_MB = 1536L

    /** 빌드하는 동안 Gradle 데몬이 더 쓰는 몫으로 남기는 메모리. */
    const val RESERVE_MB = 2048L

    /** 컨테이너 VM에서 테스트 JVM 하나의 컨테이너(PostgreSQL 약 300MB)에 잡는 메모리. */
    const val CONTAINER_MB = 384L

    /** 컨테이너 VM의 OS와 Podman에 남기는 메모리. */
    const val VM_RESERVE_MB = 1024L

    /** 여러 JVM으로 나누는 KASL 저장소의 모듈과 바라는 JVM 수(테스트가 가장 많은 두 모듈). 사이트에는 해당이 없다. */
    val SPLIT = mapOf(":kasl-core" to 3, ":kasl-member" to 2)

    /** 테스트 작업이 함께 쓰는 빌드 서비스의 이름. */
    const val SERVICE = "kaslTestJvms"

    private const val EXTRA = "kasl.testJvms.budget"

    private const val MB = 1024L * 1024

    /** 동시에 도는 테스트 작업의 수를 막는 빌드 서비스. 하는 일은 없고 `maxParallelUsages`만 쓴다. */
    abstract class Slots : BuildService<BuildServiceParameters.None>

    /** 컨테이너가 도는 VM의 CPU 수와 메모리(MB). */
    data class Vm(
        val cpus: Int,
        val memoryMb: Long,
    )

    /** CPU 수, 쓸 수 있는 메모리(MB), 컨테이너 VM(리눅스이거나 읽지 못하면 null)으로 정한 예산. */
    fun budget(
        cpus: Int,
        availableMb: Long,
        vm: Vm? = null,
    ): Int {
        var budget = minOf(cpus.toLong(), (availableMb - RESERVE_MB) / PER_JVM_MB)
        if (vm != null) {
            budget = minOf(budget, vm.cpus.toLong(), (vm.memoryMb - VM_RESERVE_MB) / CONTAINER_MB)
        }
        return budget.coerceAtLeast(1).toInt()
    }

    /** 바라는 수가 [wanted]인 모듈의 테스트 JVM 수. */
    fun forks(
        budget: Int,
        wanted: Int,
    ): Int = minOf(wanted, (budget / 2).coerceAtLeast(1))

    /** 동시에 도는 테스트 작업의 수: 나눈 모듈이 모두 함께 돌아도 총수가 예산을 넘지 않게 한다. */
    fun concurrentTasks(budget: Int): Int {
        val extra = SPLIT.values.sumOf { forks(budget, it) - 1 }
        return (budget - extra).coerceAtLeast(1)
    }

    /** 이 빌드의 예산. 처음 부를 때 한 번 재고(또는 바꾼 값을 읽고) 한 줄로 알린다. */
    fun budget(gradle: Gradle): Int {
        val root = gradle.rootProject
        val extra = root.extensions.extraProperties
        if (extra.has(EXTRA)) {
            return extra.get(EXTRA) as Int
        }
        val requested =
            root.providers
                .gradleProperty(PROPERTY)
                .orElse(root.providers.environmentVariable(ENV))
                .orNull
        val budget =
            if (requested != null) {
                val given =
                    requested.trim().toIntOrNull()?.takeIf { it >= 1 }
                        ?: throw IllegalArgumentException("$PROPERTY($ENV)에는 1 이상의 정수를 지정하세요: $requested")
                announce(given, "지정한 값")
                given
            } else {
                root.providers.of(Measured::class.java) {}.get()
            }
        extra.set(EXTRA, budget)
        return budget
    }

    /**
     * 이 PC를 재어 정한 예산. 재는 일을 값의 출처([ValueSource])로 두어 설정 캐시에는 정한 예산만 남긴다: 설정 단계에서 바로 재면
     * 늘 바뀌는 `/proc/meminfo`와 명령의 출력이 설정의 입력이 되어 설정 캐시가 버려진다. 설정 캐시를 다시 쓰는 빌드도 여기서 다시 재고,
     * 예산이 바뀌었을 때만 설정을 다시 한다.
     */
    abstract class Measured
        @Inject
        constructor(
            private val exec: ExecOperations,
        ) : ValueSource<Int, ValueSourceParameters.None> {
            override fun obtain(): Int {
                val run = commandRunner(exec)
                val cpus = HostResources.cpus()
                val memory = HostResources.availableMemory(run)
                val availableMb = memory.availableBytes() / MB
                val vm =
                    HostResources
                        .containerVm(run)
                        .map { Vm(it.cpus(), it.memoryBytes() / MB) }
                        .orElse(null)
                val budget = budget(cpus, availableMb, vm)
                announce(budget, "CPU $cpus, 쓸 수 있는 메모리 ${availableMb}MB(${memory.source()})" + vmReason(vm))
                return budget
            }
        }

    private fun announce(
        budget: Int,
        reason: String,
    ) = Logging.getLogger(TestJvms::class.java).lifecycle(
        "테스트 JVM: 동시에 ${budget}개까지($reason. 바꾸려면 $ENV 또는 -P$PROPERTY)",
    )

    private fun vmReason(vm: Vm?): String =
        when {
            HostResources.containersOnHost() -> ""
            vm != null -> ", 컨테이너 VM CPU ${vm.cpus}·메모리 ${vm.memoryMb}MB"
            else -> ", 컨테이너 VM을 읽지 못해(podman info) 이 PC 기준만"
        }

    /** 명령을 돌려 성공하면 표준 출력을 준다. 명령이 없거나 실패하면 빈 값이다. */
    private fun commandRunner(exec: ExecOperations): Function<List<String>, Optional<String>> =
        Function { command ->
            try {
                val output = ByteArrayOutputStream()
                val result =
                    exec.exec {
                        commandLine(command)
                        standardOutput = output
                        errorOutput = OutputStream.nullOutputStream()
                        isIgnoreExitValue = true
                    }
                if (result.exitValue == 0) Optional.of(output.toString(Charsets.UTF_8)) else Optional.empty()
            } catch (e: Exception) {
                Optional.empty()
            }
        }
}
