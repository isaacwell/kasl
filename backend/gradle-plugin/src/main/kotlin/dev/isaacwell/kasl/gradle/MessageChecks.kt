package dev.isaacwell.kasl.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SkipWhenEmpty
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * 문구 사전 파일(`messages/…properties`) 하나의 문제를 찾는다. 코어가 사전을 UTF-8로 읽으므로(`KaslI18nAutoConfiguration`)
 * 파일은 BOM 없는 UTF-8이고 한글을 글자 그대로 쓴다. 문제마다 "줄 번호: 설명"을 돌려준다(줄은 1부터).
 *
 * - 잘못된 UTF-8 바이트: IDE가 ISO-8859-1 등으로 저장한 파일이다. 처음 나온 곳 하나만 알린다
 * - BOM: UTF-8로 읽으면 첫 키 앞에 U+FEFF가 붙어 그 키를 찾지 못한다
 * - `\uXXXX` 이스케이프: IDE가 ISO-8859-1로 저장하며 바꾼 것이다. 읽는 데는 문제없지만 사람이 고칠 수 없다.
 *   `\\u`(역슬래시를 글자로 쓴 것)는 이스케이프가 아니다
 */
internal fun messageFileProblems(bytes: ByteArray): List<String> {
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return listOf("1: 파일 앞에 BOM이 있습니다. BOM 없는 UTF-8로 저장합니다")
    }
    val decoder =
        StandardCharsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    val input = ByteBuffer.wrap(bytes)
    val output = CharBuffer.allocate(bytes.size)
    val result = decoder.decode(input, output, true)
    if (result.isError) {
        val line = 1 + (0 until input.position()).count { bytes[it] == '\n'.code.toByte() }
        return listOf("$line: 올바른 UTF-8이 아닙니다(ISO-8859-1 등 다른 인코딩으로 저장한 파일). UTF-8로 다시 저장합니다")
    }
    val problems = mutableListOf<String>()
    String(bytes, StandardCharsets.UTF_8).lines().forEachIndexed { index, line ->
        if (UNICODE_ESCAPE.findAll(line).any { it.groupValues[1].length % 2 == 1 }) {
            problems += "${index + 1}: \\uXXXX 이스케이프가 있습니다. 한글 등은 UTF-8 글자 그대로 씁니다"
        }
    }
    return problems
}

/** 역슬래시 무리 뒤의 `uXXXX`. 역슬래시가 홀수 개일 때만 이스케이프다. */
private val UNICODE_ESCAPE = Regex("""(\\+)u[0-9A-Fa-f]{4}""")

/**
 * 문구 사전 파일의 키와 그 키가 시작하는 줄 번호(1부터). `java.util.Properties`와 같게 읽는다: 빈 줄과 주석(`#`, `!`)은 건너뛰고, 홀수 개의
 * 역슬래시로 끝나는 줄은 다음 줄로 이어지며, 키는 이스케이프되지 않은 `=`, `:`, 공백에서 끝난다.
 */
internal fun messageKeys(text: String): List<Pair<String, Int>> {
    val keys = mutableListOf<Pair<String, Int>>()
    val lines = text.split("\n")
    var index = 0
    while (index < lines.size) {
        val start = index
        val line = lines[index].trimStart(' ', '\t', '\u000C').removeSuffix("\r")
        index++
        if (line.isEmpty() || line[0] == '#' || line[0] == '!') {
            continue
        }
        var logical = line
        while (endsWithContinuation(logical) && index < lines.size) {
            logical = logical.dropLast(1) + lines[index].trimStart(' ', '\t', '\u000C').removeSuffix("\r")
            index++
        }
        keys += readKey(logical) to start + 1
    }
    return keys
}

private fun endsWithContinuation(line: String): Boolean = (line.length - line.trimEnd('\\').length) % 2 == 1

private fun readKey(line: String): String {
    val key = StringBuilder()
    var i = 0
    while (i < line.length) {
        val c = line[i]
        if (c == '\\' && i + 1 < line.length) {
            val next = line[i + 1]
            if (next == 'u' && i + 5 < line.length) {
                key.append(line.substring(i + 2, i + 6).toInt(16).toChar())
                i += 6
                continue
            }
            key.append(
                when (next) {
                    't' -> '\t'
                    'n' -> '\n'
                    'r' -> '\r'
                    'f' -> '\u000C'
                    else -> next
                },
            )
            i += 2
            continue
        }
        if (c == '=' || c == ':' || c == ' ' || c == '\t' || c == '\u000C') {
            break
        }
        key.append(c)
        i++
    }
    return key.toString()
}

/**
 * 값에 홑따옴표(`'`)를 쓴 줄을 찾는다. 자리 값을 넘겨 부르면 Spring이 `MessageFormat`으로 풀어 홑따옴표 하나를 지우고(`site's` → `sites`) 그 뒤의
 * 자리 값을 글자로 내며, 넘기지 않으면 적은 그대로 낸다. 어느 쪽인지 파일만 보고 알 수 없으므로 두 경우에 같게 나오는 `’`를 쓴다.
 *
 * 자리 값(`{0}`)이 있는 줄의 두 개짜리(`''`)는 받는다: 늘 자리 값을 넘겨 부르므로 언제나 홑따옴표 하나로 나온다(검색어를 감싼 제목 등).
 */
internal fun quoteProblems(text: String): List<String> {
    val lines = text.split("\n")
    val entries = messageKeys(text)
    val problems = mutableListOf<String>()
    entries.forEachIndexed { index, (_, start) ->
        val end = entries.getOrNull(index + 1)?.second ?: (lines.size + 1)
        // 이어진 줄까지 한 항목이다. 다음 항목 앞의 주석과 빈 줄은 값이 아니다
        var last = start
        while (last + 1 < end && endsWithContinuation(lines[last - 1].removeSuffix("\r"))) {
            last++
        }
        val entry = lines.subList(start - 1, last).joinToString("\n")
        val rest = if (PLACEHOLDER.containsMatchIn(entry)) entry.replace("''", "") else entry
        if ('\'' in rest) {
            problems += "$start: 값에 홑따옴표(')가 있습니다. ’(U+2019)를 씁니다"
        }
    }
    return problems
}

private val PLACEHOLDER = Regex("""\{\d+[,}]""")

/** 문구 사전 파일 하나. [path]는 모듈 폴더에서 본 경로(`/`로 구분)다. */
internal data class MessageFile(
    val path: String,
    val text: String,
)

/**
 * 같은 키가 여러 곳에 있는 문제를 찾는다. 사전 파일을 나누면 같은 키가 두 파일에 있을 때 앞에 찾는 파일이 말없이 이긴다.
 *
 * 묶음은 사전의 자리(`…/resources/messages/`)마다다(소스 세트마다, 템플릿 원본도 따로). 그 안에서 기본 이름(`messages/` 아래 경로에서 `.properties`와
 * 파일 이름의 첫 `_`부터의 언어 접미어를 뺀 것)이 같은 파일은 한 사전의 언어 변형이다.
 *
 * - 한 파일 안의 같은 키
 * - 한 키가 두 사전(기본 이름)에 있는 것. 언어가 달라도 막는다: 앞 사전에 그 언어의 파일이 없으면 기본 파일(한국어)의 값이 뒤 사전의 번역보다 먼저 쓰인다
 * - 기본 파일이 없는 언어 변형(`notice_en.properties`만 있음). 코어는 기본 파일로 사전을 찾으므로 읽히지 않는다. 기능 이름에 `_`를 쓴 파일도 여기에 걸린다.
 *   기본 파일은 같은 모듈의 다른 소스 세트에 있어도 된다(테스트 자원의 언어 변형)
 *
 * 다른 모듈의 사전(사이트가 코어 키를 덮어쓰는 것)은 보지 않는다.
 */
internal fun duplicateKeyProblems(files: List<MessageFile>): List<String> {
    val problems = mutableListOf<String>()
    val groups = files.groupBy { it.path.substring(0, it.path.lastIndexOf(MESSAGES_ROOT) + MESSAGES_ROOT.length) }
    // 기본 파일은 모듈의 어느 자리에 있어도 된다(테스트 자원의 site_en.properties는 main의 site.properties의 언어 변형이다)
    val baseFiles = groups.flatMap { (root, group) -> group.map { it.path.removePrefix(root).removeSuffix(PROPERTIES) } }.toSet()
    for ((root, group) in groups.toSortedMap()) {
        val bases = group.map { basenameOf(it.path.removePrefix(root)) to it }
        // 키 → (기본 이름, 파일, 줄)
        val seen = linkedMapOf<String, MutableList<Triple<String, String, Int>>>()
        for ((base, file) in bases.sortedBy { it.second.path }) {
            if (base !in baseFiles) {
                problems += "${file.path}:1: 기본 언어 파일(${root + base}.properties)이 없는 언어 변형입니다. " +
                    "기본 파일을 두거나, 파일 이름에 _를 쓰지 않습니다(_ 뒤는 언어로 읽습니다)"
            }
            val inFile = mutableMapOf<String, Int>()
            for ((key, line) in messageKeys(file.text)) {
                val first = inFile.putIfAbsent(key, line)
                if (first != null) {
                    problems += "${file.path}:$line: 키 $key 가 이 파일의 $first 번째 줄에도 있습니다"
                    continue
                }
                seen.getOrPut(key) { mutableListOf() } += Triple(base, file.path, line)
            }
        }
        for ((key, places) in seen) {
            if (places.map { it.first }.distinct().size > 1) {
                val (_, path, line) = places.first()
                val others = places.drop(1).joinToString(", ") { "${it.second}:${it.third}" }
                problems += "$path:$line: 키 $key 가 다른 사전 파일에도 있습니다($others)"
            }
        }
    }
    return problems
}

/** `site/notice_en.properties` → `site/notice`. 언어 접미어는 파일 이름의 첫 `_`부터다. */
private fun basenameOf(relative: String): String {
    val name = relative.removeSuffix(PROPERTIES)
    val slash = name.lastIndexOf('/')
    val underscore = name.indexOf('_', slash + 1)
    return if (underscore < 0) name else name.substring(0, underscore)
}

private const val MESSAGES_ROOT = "resources/messages/"
private const val PROPERTIES = ".properties"

/**
 * 모듈의 문구 사전(`src/<소스 세트>/resources/messages/` 아래 `.properties`)이 BOM 없는 올바른 UTF-8이고 `\uXXXX` 이스케이프가
 * 없는지, 같은 키가 여러 곳에 없는지([duplicateKeyProblems]), 값에 홑따옴표가 없는지([quoteProblems]) 본다. Eclipse·STS가 `.properties`를 ISO-8859-1로 열어
 * 저장하면 한글이 깨지거나 이스케이프로 바뀌는 것을 빌드에서 잡는다.
 */
@DisableCachingByDefault(because = "작은 글 파일 몇 개를 읽기만 합니다")
abstract class CheckKaslMessages : DefaultTask() {
    @get:InputFiles
    @get:SkipWhenEmpty
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val messageFiles: ConfigurableFileCollection

    /** 오류에 보일 경로의 기준(모듈 폴더). */
    @get:Internal
    abstract val baseDirectory: DirectoryProperty

    @TaskAction
    fun check() {
        val base = baseDirectory.get().asFile
        val encoding = mutableListOf<String>()
        val readable = mutableListOf<MessageFile>()
        val files = messageFiles.files.sortedBy { it.path }
        for (file in files) {
            val path = file.relativeToOrSelf(base).invariantSeparatorsPath
            val bytes = file.readBytes()
            val problems = messageFileProblems(bytes)
            problems.forEach { encoding += "  $path:$it" }
            if (problems.isEmpty()) {
                readable += MessageFile(path, String(bytes, StandardCharsets.UTF_8))
            }
        }
        val duplicates = duplicateKeyProblems(readable).map { "  $it" }
        val quotes = readable.flatMap { file -> quoteProblems(file.text).map { "  ${file.path}:$it" } }
        val sections = mutableListOf<String>()
        if (encoding.isNotEmpty()) {
            sections +=
                "문구 사전 파일이 BOM 없는 UTF-8이 아니거나 \\uXXXX 이스케이프가 있습니다:\n" + encoding.joinToString("\n") +
                "\n문구 사전은 UTF-8로 읽습니다. IDE에서 .properties의 기본 인코딩을 UTF-8로 맞추고" +
                "(Eclipse·STS는 Content Types의 Java Properties File), 파일을 UTF-8 글자 그대로 다시 저장합니다."
        }
        if (duplicates.isNotEmpty()) {
            sections +=
                "문구 사전에 같은 키가 여러 곳에 있거나(앞에 찾는 파일이 말없이 이깁니다), 기본 언어 파일이 없는 언어 변형이 있습니다:\n" + duplicates.joinToString("\n") +
                "\n키는 한 사전에 한 번만 둡니다. 다른 모듈(코어·선택 모듈)의 키를 바꾸려면 사이트의 messages/site.properties에 적습니다."
        }
        if (quotes.isNotEmpty()) {
            sections +=
                "문구 사전의 값에 홑따옴표(')가 있습니다:\n" + quotes.joinToString("\n") +
                "\n자리 값({0})을 넘겨 부르는 문구에서는 홑따옴표 하나가 사라지고 그 뒤의 자리 값이 채워지지 않습니다. 언제나 같게 나오는 ’(U+2019)를 씁니다."
        }
        if (sections.isNotEmpty()) {
            throw GradleException(sections.joinToString("\n"))
        }
        logger.info("문구 사전 {}개가 UTF-8이고 이스케이프, 같은 키, 홑따옴표가 없습니다", files.size)
    }

    companion object {
        /** 모듈 폴더에서 본 문구 사전의 자리. */
        const val PATTERN = "src/*/resources/messages/**/*.properties"
    }
}
