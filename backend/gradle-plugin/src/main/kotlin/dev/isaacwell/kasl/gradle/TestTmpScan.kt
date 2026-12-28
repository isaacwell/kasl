package dev.isaacwell.kasl.gradle

import org.gradle.api.GradleException
import java.io.File
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.LinkOption
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale

/**
 * 테스트 임시 폴더 검사.
 *
 * 테스트 작업마다 `build/tmp/test-tmp/<작업 이름>`을 `java.io.tmpdir`로 주고, 작업 앞에서 비우고([reset]) 작업이 끝난 뒤
 * 그 폴더에 남은 것이 있으면 실패한다([check]). 테스트 코드든 운영 코드든 임시 폴더에 쓰고 지우지 않은 것은 실행해 봐야만
 * 드러나므로, 남은 것을 직접 본다. 항목 수를 앞뒤로 비교하지 않는다: 빈 폴더 하나, 기존 폴더 아래의 파일 하나도 남은 것이다.
 *
 * 남은 것은 폴더를 끝까지 훑어 찾는다. 파일, 링크(따라가지 않는다), 빈 폴더가 하나씩 센다. 메시지는 남은 것을 앞 두 단계
 * 경로로 묶고 UUID·긴 숫자는 `*`로 접어, 묶음마다 개수와 크기를 적는다.
 *
 * 예외([ALLOWED])는 이유와 함께만 둔다. 이 OS에서 쓰이지 않은 예외도 실패다(고친 뒤 남은 예외가 다른 누수를 덮지 않게).
 */
object TestTmpScan {
    /** 남겨도 되는 것: 작업 폴더 기준 경로의 glob(`/`로 나눈다), OS(null이면 모두, 아니면 `windows`·`linux`·`mac`), 이유. */
    data class Allowed(
        val glob: String,
        val os: String?,
        val reason: String,
    )

    /** 남은 것 하나: 작업 폴더 기준 경로(`/`로 나눈다), 크기(바이트, 폴더는 0), 빈 폴더인지. */
    data class Entry(
        val path: String,
        val size: Long,
        val directory: Boolean,
    )

    /** 묶음: 앞 두 단계 경로(UUID·긴 숫자는 `*`), 개수, 크기, 보기로 든 경로 하나. */
    data class Group(
        val key: String,
        val count: Int,
        val size: Long,
        val example: String,
    )

    /** 예외 목록. 비워 둔다: 넣을 때는 실제로 남는 것을 확인하고 이유를 적는다. */
    val ALLOWED: List<Allowed> = emptyList()

    /**
     * 라이브러리가 JVM이 끝날 때까지 열어 두는 파일: 작업 폴더 바로 아래 파일 이름의 glob과 이유. 라이브러리가 `deleteOnExit`로
     * 지우게 했지만 Windows는 열린 파일을 지우지 못해 남는다(리눅스·macOS는 열린 파일도 지워져 남지 않는다). 테스트 JVM이 모두 끝나
     * 파일이 닫힌 뒤 검사 앞에서 이 이름만 지운다([check]). 지우지 못하면 남은 것으로 센다. OS를 가리지 않고, 쓰이지 않아도 실패로
     * 보지 않는다(그 라이브러리를 쓰지 않는 모듈도 있다).
     */
    data class HeldUntilExit(
        val glob: String,
        val reason: String,
    )

    val HELD_UNTIL_EXIT: List<HeldUntilExit> =
        listOf(
            HeldUntilExit(
                "mockitoboot*.jar",
                "Mockito inline mock maker(InlineDelegateByteBuddyMockMaker)가 File.createTempFile(\"mockitoboot\", \".jar\")로 만들어 " +
                    "부트스트랩 클래스패스에 붙이고(Instrumentation.appendToBootstrapClassLoaderSearch) deleteOnExit를 겁니다. JVM이 끝날 때까지 " +
                    "열려 있어 Windows에서는 지워지지 않습니다(Mockito를 쓰는 모듈마다 1개, 1.9KB)",
            ),
            HeldUntilExit(
                "libzstd-jni-*.dll",
                "zstd-jni(배포의 이미지 압축)가 네이티브 라이브러리를 File.createTempFile(\"libzstd-jni-<버전>\", \".dll\")로 " +
                    "이 플러그인이 테스트 JVM에 준 ZstdTempFolder(작업 폴더) 바로 아래에 풀어 System.load하고 곧바로 지우려 하며 deleteOnExit도 겁니다. 불러온 DLL은 JVM이 끝날 " +
                    "때까지 잠겨 Windows에서는 지워지지 않고, 다음 JVM이 치우지도 않습니다(zstd-jni 1.5.7-29 Native.load로 확인. " +
                    "배포 도구 테스트에서 1개, 1.0MB). 리눅스·macOS는 불러온 파일도 바로 지워져 남지 않습니다",
            ),
        )

    private const val GROUP_LIMIT = 20
    private const val LOCKED_LIMIT = 20
    private val UUID = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private val LONG_NUMBER = Regex("[0-9]{5,}")
    private val STARS = Regex("\\*+")

    /** 이 JVM의 OS 이름(`windows`·`mac`·`linux`). */
    fun currentOs(): String {
        val name = System.getProperty("os.name").lowercase(Locale.ROOT)
        return when {
            name.startsWith("windows") -> "windows"
            name.startsWith("mac") -> "mac"
            else -> "linux"
        }
    }

    /** 폴더에 남은 것을 모두 돌려준다(경로 순). 링크는 따라가지 않고 링크 자체를 남은 것으로 센다. 폴더가 없으면 비어 있다. */
    fun leftovers(dir: File): List<Entry> {
        val root = dir.toPath()
        if (!Files.isDirectory(root)) {
            return emptyList()
        }
        val entries = ArrayList<Entry>()
        Files.walkFileTree(
            root,
            object : SimpleFileVisitor<Path>() {
                private val childCounts = ArrayDeque<Int>()

                override fun preVisitDirectory(
                    path: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    childCounts.addLast(0)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(
                    path: Path,
                    attrs: BasicFileAttributes,
                ): FileVisitResult {
                    countChild()
                    entries.add(Entry(relative(root, path), if (attrs.isRegularFile) attrs.size() else 0, false))
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(
                    path: Path,
                    exc: IOException,
                ): FileVisitResult {
                    countChild()
                    entries.add(Entry(relative(root, path), 0, false))
                    return FileVisitResult.CONTINUE
                }

                override fun postVisitDirectory(
                    path: Path,
                    exc: IOException?,
                ): FileVisitResult {
                    val children = childCounts.removeLast()
                    if (path != root) {
                        countChild()
                        if (children == 0) {
                            entries.add(Entry(relative(root, path), 0, true))
                        }
                    }
                    return FileVisitResult.CONTINUE
                }

                private fun countChild() {
                    if (childCounts.isNotEmpty()) {
                        childCounts.addLast(childCounts.removeLast() + 1)
                    }
                }
            },
        )
        return entries.sortedBy { it.path }
    }

    private fun relative(
        root: Path,
        path: Path,
    ): String = root.relativize(path).joinToString("/") { it.toString() }

    /** glob이 경로에 맞는지. `*`는 한 단계 안, `**`는 여러 단계에 맞는다(`/`로 나눈 경로를 `/` 그대로 본다). */
    internal fun matches(
        glob: String,
        path: String,
    ): Boolean {
        // 경로는 `/`로 나눈 문자열이다. 기본 파일 시스템의 Path로 다시 이어 맞춘다(Windows의 glob도 `/`를 구분자로 읽는다)
        val matcher = FileSystems.getDefault().getPathMatcher("glob:$glob")
        val parts = path.split('/')
        return matcher.matches(Paths.get(parts.first(), *parts.drop(1).toTypedArray()))
    }

    /** 경로 한 단계의 UUID와 다섯 자리 이상의 숫자를 `*`로 접는다. */
    internal fun fold(segment: String): String =
        segment.replace(UUID, "*").replace(LONG_NUMBER, "*").replace(STARS, "*")

    /** 남은 것을 앞 두 단계 경로로 묶는다(개수가 많은 순). */
    fun groups(entries: List<Entry>): List<Group> =
        entries
            .groupBy { entry -> entry.path.split('/').take(2).joinToString("/") { fold(it) } }
            .map { (key, list) -> Group(key, list.size, list.sumOf { it.size }, list.first().path) }
            .sortedWith(compareByDescending<Group> { it.count }.thenBy { it.key })

    /** 바이트를 사람이 읽는 크기로. */
    internal fun human(bytes: Long): String {
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.size - 1) {
            value /= 1024
            unit++
        }
        return if (unit == 0) "${bytes}B" else String.format(Locale.ROOT, "%.1f%s", value, units[unit])
    }

    /**
     * 작업이 끝난 뒤의 검사. 남은 것이 없으면 결과 한 줄을 돌려주고, 남은 것이 있거나 쓰이지 않은 예외가 있으면 실패한다.
     * [task]는 메시지에 쓰는 작업 경로다.
     */
    fun check(
        dir: File,
        task: String,
        allowed: List<Allowed> = ALLOWED,
        os: String = currentOs(),
        heldUntilExit: List<HeldUntilExit> = HELD_UNTIL_EXIT,
    ): String {
        val active = allowed.filter { it.os == null || it.os == os }
        val removed = removeHeldUntilExit(dir, heldUntilExit)
        val removedNote = if (removed.isEmpty()) "" else ", JVM이 끝날 때까지 열려 있던 라이브러리 파일 ${removed.size}개를 지움: ${removed.joinToString()}"
        val all = leftovers(dir)
        val used = HashSet<Allowed>()
        val left =
            all.filter { entry ->
                val hit = active.firstOrNull { matches(it.glob, entry.path) }
                if (hit != null) used.add(hit)
                hit == null
            }
        val unused = active.filter { it !in used }
        if (left.isEmpty() && unused.isEmpty()) {
            return (if (used.isEmpty()) "남은 것 없음" else "남은 것 없음(예외 ${used.size}개에 맞는 ${all.size}개는 셈에서 뺌)") +
                removedNote
        }
        val report = StringBuilder()
        if (left.isNotEmpty()) {
            val grouped = groups(left)
            report.append(
                "임시 폴더 검사($task): 테스트가 끝났는데 임시 폴더에 ${left.size}개(${human(left.sumOf { it.size })})가 남았습니다.\n",
            )
            report.append("  폴더: ${dir.absolutePath}\n")
            grouped.take(GROUP_LIMIT).forEach { group ->
                report.append("  ${group.key} ${group.count}개 ${human(group.size)} (예: ${group.example})\n")
            }
            if (grouped.size > GROUP_LIMIT) {
                report.append("  …그 밖에 묶음 ${grouped.size - GROUP_LIMIT}개\n")
            }
            report.append(
                "  이 작업의 테스트(또는 테스트가 부른 코드)가 java.io.tmpdir에 만들고 지우지 않은 것입니다. 경로 이름으로 만든 곳을 찾아 고칩니다:\n" +
                    "  - 테스트가 쓰는 폴더는 JUnit의 @TempDir로 받습니다(끝나면 JUnit이 지웁니다).\n" +
                    "  - 클래스 전체가 함께 쓰는 폴더는 @AfterAll에서 FileSystemUtils.deleteRecursively로 지웁니다.\n" +
                    "  - Spring 컨텍스트가 만든 폴더는 컨텍스트가 닫힐 때 지웁니다(ContextClosedEvent 리스너, kasl-test의 KaslPostgresInitializer 방식).\n" +
                    "  - 운영 코드가 임시 폴더에 쓰는 것이면 테스트 설정에서 그 경로를 @TempDir 아래로 돌리거나, 운영 코드가 다 쓴 뒤 지우게 고칩니다.\n" +
                    "  예외(TestTmpScan.ALLOWED)는 고칠 수 없는 라이브러리의 잔재만, 실제로 남는 것을 확인하고 이유와 함께 넣습니다.\n",
            )
        }
        if (unused.isNotEmpty()) {
            report.append("임시 폴더 검사($task): 쓰이지 않은 예외가 있습니다. 고쳐서 더는 남지 않으면 예외를 지웁니다.\n")
            unused.forEach { report.append("  ${it.glob} (${it.os ?: "모든 OS"}): ${it.reason}\n") }
        }
        throw GradleException(report.toString().trimEnd())
    }

    /** 작업 폴더 바로 아래에서 [held]의 이름에 맞는 파일을 지우고 지운 이름을 돌려준다. 지우지 못한 것은 그대로 두어 남은 것으로 센다. */
    internal fun removeHeldUntilExit(
        dir: File,
        held: List<HeldUntilExit>,
    ): List<String> {
        val root = dir.toPath()
        if (held.isEmpty() || !Files.isDirectory(root)) {
            return emptyList()
        }
        val removed = ArrayList<String>()
        Files.newDirectoryStream(root).use { children ->
            for (child in children.sortedBy { it.fileName.toString() }) {
                val name = child.fileName.toString()
                if (Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS) &&
                    held.any { matches(it.glob, name) }
                ) {
                    try {
                        Files.delete(child)
                        removed.add(name)
                    } catch (e: IOException) {
                        // 남은 것으로 센다
                    }
                }
            }
        }
        return removed
    }

    /**
     * 작업 앞에서 폴더를 비우고 다시 만든다. 지난 실행이 실패하거나 끊겨 남은 것도 여기서 지워져 쌓이지 않는다.
     * 지우지 못한 것이 있으면(Windows에서 남은 프로세스나 백신이 파일을 열어 둔 경우) 그 경로를 알려 주고 실패한다.
     */
    fun reset(dir: File) {
        val root = dir.toPath()
        val failed = ArrayList<String>()
        val failedPaths = ArrayList<Path>()
        if (Files.exists(root)) {
            Files.walkFileTree(
                root,
                object : SimpleFileVisitor<Path>() {
                    override fun visitFile(
                        path: Path,
                        attrs: BasicFileAttributes,
                    ): FileVisitResult {
                        delete(path)
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(
                        path: Path,
                        exc: IOException,
                    ): FileVisitResult {
                        fail(path, exc)
                        return FileVisitResult.CONTINUE
                    }

                    override fun postVisitDirectory(
                        path: Path,
                        exc: IOException?,
                    ): FileVisitResult {
                        // 안에서 지우지 못한 것이 있으면 폴더도 지우지 못한다. 그 폴더는 따로 적지 않는다(안의 파일이 원인이다)
                        if (path != root && failedPaths.none { it.startsWith(path) }) {
                            delete(path)
                        }
                        return FileVisitResult.CONTINUE
                    }

                    private fun delete(path: Path) {
                        try {
                            Files.delete(path)
                        } catch (e: IOException) {
                            fail(path, e)
                        }
                    }

                    private fun fail(
                        path: Path,
                        e: IOException,
                    ) {
                        failedPaths.add(path)
                        failed.add("${path.toAbsolutePath()} (${e.javaClass.simpleName}: ${e.message})")
                    }
                },
            )
        }
        if (failed.isNotEmpty()) {
            val report = StringBuilder()
            report.append(
                "임시 폴더 검사: 테스트 앞에서 지난 실행의 임시 폴더(${dir.absolutePath})를 비우지 못했습니다. " +
                    "${failed.size}개를 지우지 못했습니다.\n",
            )
            failed.take(LOCKED_LIMIT).forEach { report.append("  $it\n") }
            if (failed.size > LOCKED_LIMIT) {
                report.append("  …그 밖에 ${failed.size - LOCKED_LIMIT}개\n")
            }
            report.append(
                "  다른 프로그램이 파일을 열어 두면 이렇게 됩니다(Windows: 끝나지 않은 테스트 JVM·Gradle 데몬, 백신, 탐색기). " +
                    "그 프로그램을 닫거나 기다린 뒤 다시 돌립니다. 그래도 남으면 위 경로를 직접 지웁니다.",
            )
            throw GradleException(report.toString())
        }
        Files.createDirectories(root)
    }
}
