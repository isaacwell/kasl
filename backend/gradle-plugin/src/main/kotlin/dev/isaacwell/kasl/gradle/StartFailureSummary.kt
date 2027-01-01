package dev.isaacwell.kasl.gradle

import org.gradle.api.logging.Logging
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult

/**
 * 앱(Spring 컨텍스트)이 시작하지 못해 실패한 테스트의 원인을 테스트 작업의 끝에 모아 알린다.
 *
 * 설정이나 문구가 하나 빠지면 앱을 띄우는 테스트가 모두 같은 이유로 실패하고, 테스트마다 스택이 길게 나와 원인인 마지막 `Caused by`가 묻힌다.
 * 그 줄만 중복 없이 적는다. 새로 내보내는 내용은 없다: 원인의 글은 실패한 테스트의 출력(`exceptionFormat = FULL`)에 이미 모두 나온다.
 */
class StartFailureSummary(
    private val taskPath: String,
) : TestListener {
    private val roots = linkedMapOf<String, Int>()
    private var skipped = 0

    override fun beforeSuite(suite: TestDescriptor) = Unit

    override fun beforeTest(testDescriptor: TestDescriptor) = Unit

    override fun afterTest(
        testDescriptor: TestDescriptor,
        result: TestResult,
    ) {
        result.exceptions.forEach(::add)
    }

    override fun afterSuite(
        suite: TestDescriptor,
        result: TestResult,
    ) {
        // 맨 위 묶음(테스트 작업 전체)이 끝났을 때 한 번
        if (suite.parent == null) {
            text()?.let { Logging.getLogger(StartFailureSummary::class.java).error(it) }
        }
    }

    internal fun add(failure: Throwable) {
        // 원인이 서로를 가리켜도 끝나게 이미 본 것에서 멈춘다
        val seen = linkedSetOf<Throwable>()
        generateSequence(failure) { it.cause }.takeWhile { seen.add(it) }.count()
        val messages = seen.map { it.message.orEmpty() }
        if (messages.any { it.startsWith(LOAD_FAILED) }) {
            roots.merge(shorten(seen.last().toString()), 1, Int::plus)
        } else if (messages.any { it.startsWith(THRESHOLD) }) {
            skipped++
        }
    }

    /** 알릴 글. 시작 실패가 없었으면 `null`. */
    internal fun text(): String? {
        if (roots.isEmpty()) return null
        val total = roots.values.sum() + skipped
        val lines = mutableListOf("", "앱이 시작하지 못해 실패한 테스트가 ${total}개입니다($taskPath). 원인:")
        roots.entries.take(MAX_ROOTS).forEach { (root, count) ->
            lines += "  - " + root.replace("\n", "\n    ") + " (테스트 ${count}개)"
        }
        if (roots.size > MAX_ROOTS) lines += "  - 그 밖의 원인 ${roots.size - MAX_ROOTS}가지는 위의 출력에 있습니다"
        if (skipped > 0) lines += "  나머지 ${skipped}개는 같은 설정의 앱이 이미 시작에 실패해 다시 시작하지 않았습니다"
        return lines.joinToString("\n")
    }

    companion object {
        /** Spring TestContext가 컨텍스트를 띄우지 못했을 때의 글(`DefaultCacheAwareContextLoaderDelegate`). */
        private const val LOAD_FAILED = "Failed to load ApplicationContext"

        /** 같은 설정의 컨텍스트가 이미 실패해 다시 띄우지 않았을 때의 글. 원인이 붙지 않는다. */
        private const val THRESHOLD = "ApplicationContext failure threshold"

        internal const val MAX_ROOTS = 5
        internal const val MAX_LINES = 10
        internal const val MAX_LENGTH = 1000

        private fun shorten(text: String): String {
            val lines = text.trim().lines()
            val kept = lines.take(MAX_LINES).joinToString("\n").take(MAX_LENGTH)
            return if (lines.size > MAX_LINES || kept.length == MAX_LENGTH) "$kept …" else kept
        }
    }
}
