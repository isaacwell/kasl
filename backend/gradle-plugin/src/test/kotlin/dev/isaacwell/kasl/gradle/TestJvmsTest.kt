package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/** 동시에 도는 테스트 JVM의 예산과 나누기. */
class TestJvmsTest {
    /** CPU 수, 쓸 수 있는 메모리(MB), 컨테이너 VM → 예산, kasl-core·kasl-member의 JVM 수, 동시에 도는 테스트 작업의 수. */
    @TestFactory
    fun machines(): List<DynamicTest> =
        listOf(
            // 메모리 19GB인 리눅스 개발 PC: 빌드만 돌릴 때와 check-all 안에서 돌릴 때(실행 스크립트의 Gradle 데몬도 메모리를 쓴다)
            Machine("리눅스 개발 PC", 10, 16_000, 9, 3, 2, 6),
            Machine("리눅스 개발 PC, check-all 안", 10, 15_300, 8, 3, 2, 5),
            // GitHub 공개 저장소의 러너(4 vCPU, 16GB)
            Machine("공개 저장소 러너", 4, 15_000, 4, 2, 2, 2),
            // GitHub 비공개 저장소의 러너(2 vCPU, 8GB)
            Machine("비공개 저장소 러너", 2, 7_000, 2, 1, 1, 2),
            Machine("메모리가 모자란 PC", 8, 3_000, 1, 1, 1, 1),
            // macOS(Apple Silicon CPU 14)에 podman machine(CPU 7, 메모리 6144MiB, 머신 안에서 약 5900MB로 보인다): 머신의 CPU가 상한
            Machine("맥, 메모리 넉넉", 14, 20_000, 7, 3, 2, 4, TestJvms.Vm(7, 5_900)),
            Machine("맥, 메모리를 다른 앱이 씀", 14, 10_000, 5, 2, 2, 3, TestJvms.Vm(7, 5_900)),
            // 머신 메모리가 작으면 컨테이너 몫((2048 − 1024) / 384 = 2)이 상한
            Machine("작은 podman machine", 14, 20_000, 2, 1, 1, 2, TestJvms.Vm(4, 2_048)),
        ).map { machine ->
            DynamicTest.dynamicTest(machine.name) {
                val budget = TestJvms.budget(machine.cpus, machine.availableMb, machine.vm)
                assertThat(budget).isEqualTo(machine.budget)
                assertThat(TestJvms.forks(budget, 3)).isEqualTo(machine.core)
                assertThat(TestJvms.forks(budget, 2)).isEqualTo(machine.member)
                assertThat(TestJvms.concurrentTasks(budget)).isEqualTo(machine.tasks)
            }
        }

    @Test
    fun `나눈 모듈이 모두 함께 돌아도 테스트 JVM의 총수가 예산을 넘지 않는다`() {
        for (budget in 1..32) {
            val extra = TestJvms.SPLIT.values.sumOf { TestJvms.forks(budget, it) - 1 }
            assertThat(TestJvms.concurrentTasks(budget) + extra).isLessThanOrEqualTo(budget)
        }
    }

    private data class Machine(
        val name: String,
        val cpus: Int,
        val availableMb: Long,
        val budget: Int,
        val core: Int,
        val member: Int,
        val tasks: Int,
        val vm: TestJvms.Vm? = null,
    )
}
