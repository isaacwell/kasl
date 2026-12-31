package dev.isaacwell.kasl.gradle

import org.gradle.api.GradleException
import java.io.File

/**
 * 로그 전체 누출 검사.
 *
 * 테스트가 알린 표시 값(kasl-test의 `LogLeakMarkers`: 링크 토큰, 복구 코드, 세션 id, 가짜 개인정보)을
 * 테스트 작업의 출력 전체에서 찾는다. 출력은 Gradle이 테스트 결과 XML에 클래스마다 담아 둔 표준 출력·표준 오류다
 * (테스트에서 앱의 로그는 모두 콘솔로 나온다). 한 건이라도 나오면 작업이 실패한다.
 *
 * 값은 **부분 문자열**로 찾는다: 한글이나 빈칸이 든 값, 다른 글자에 붙어 찍힌 값도 잡힌다. 긴 값([HEAD_FROM]자 이상)은
 * 앞 [HEAD_LENGTH]자만 찍혀도 잡는다(잘라서 찍는 로그). 앞 네 글자만 보이게 가린 값은 누출이 아니다.
 * 값이 수천 개여도 출력을 한 번만 훑도록 여러 낱말을 한꺼번에 찾는 오토마타(Aho-Corasick)를 쓴다.
 *
 * 결과 XML은 글자 그대로 훑으므로 **XML이 바꿔 적는 글자**(`&`, `<`, `>`, `"`)가 든 값은 바꿔 적힌 형태로도 찾는다:
 * 테스트 이름·실패 메시지 같은 속성 값과 본문에서는 `&amp;`·`&lt;`·`&gt;`·`&quot;`로 적히고(Gradle 9의 결과 파일에서 확인.
 * `'`는 그대로다), 표준 출력을 담는 CDATA 안에서는 `]]>`만 `]]]]><![CDATA[>`로 쪼개진다.
 *
 * 테스트가 알리지 않은 값도 놓치지 않도록 **개인정보·비밀 값의 모양**(이메일, 주민등록·외국인등록번호, 전화번호, JWT, 인증 헤더,
 * `password=…` 형식)을 표준 출력·표준 오류에서 늘 찾는다(모양은 `log-leak-shapes.txt`). 표시 값이 없는 작업도 이 검사는 받는다.
 *
 * 표시 값 파일의 줄은 첫 글자가 종류다: `+`는 찾을 값, `!`는 일부러 내보낸 값(검사에서 뺀다). 값의 첫 글자와 종류
 * 표시가 겹치지 않는다(`!`로 시작하는 값도 찾는다). 다른 글자로 시작하는 줄이 있으면 검사가 실패한다.
 */
object LogLeakScan {
    /** 받는 값의 최소 길이(kasl-test의 `LogLeakMarkers.MIN_LENGTH`와 같다). 짧은 값은 우연히 겹친다. */
    const val MIN_LENGTH = 8

    /** 이 길이 이상인 값은 앞부분만 찍힌 것도 찾는다. */
    const val HEAD_FROM = 16

    /** 앞부분으로 보는 글자 수. */
    const val HEAD_LENGTH = 12

    private const val MARKER_PREFIX = "+"
    private const val ALLOWED_PREFIX = "!"
    private const val CDATA_END = "]]>"
    private const val CDATA_END_SPLIT = "]]]]><![CDATA[>"
    private const val HEAD_NOTE = "(앞 ${HEAD_LENGTH}자만)"

    /** 검사 결과. [scanned]가 false면 알린 표시 값이 없어 검사하지 않은 것이다. */
    data class Result(
        val scanned: Boolean,
        val markers: Int,
        val outputs: Int,
    ) {
        fun summary(): String =
            if (scanned) {
                "표시 값 ${markers}개와 개인정보·비밀 값의 형식을 출력 파일 ${outputs}개에서 검색했고 발견된 것이 없습니다"
            } else {
                "이 작업의 테스트가 알린 표시 값이 없어 검사하지 않았습니다(개인정보·비밀 값의 형식은 출력 파일 ${outputs}개에서 검색했고 발견된 것이 없습니다)"
            }
    }

    /** 여러 낱말을 한 번에 찾는 오토마타(Aho-Corasick). 낱말마다 번호를 돌려준다. */
    private class Matcher(
        patterns: List<String>,
    ) {
        private val next = ArrayList<HashMap<Char, Int>>()
        private val fail = ArrayList<Int>()
        private val hits = ArrayList<MutableList<Int>>()

        init {
            addNode()
            patterns.forEachIndexed { index, pattern ->
                var state = 0
                for (char in pattern) {
                    state = next[state].getOrPut(char) { addNode() }
                }
                hits[state].add(index)
            }
            val queue = ArrayDeque<Int>()
            next[0].values.forEach { queue.add(it) }
            while (queue.isNotEmpty()) {
                val state = queue.removeFirst()
                for ((char, child) in next[state]) {
                    var back = fail[state]
                    while (back != 0 && !next[back].containsKey(char)) {
                        back = fail[back]
                    }
                    val target = next[back][char]
                    fail[child] = if (target != null && target != child) target else 0
                    hits[child].addAll(hits[fail[child]])
                    queue.add(child)
                }
            }
        }

        private fun addNode(): Int {
            next.add(HashMap())
            fail.add(0)
            hits.add(mutableListOf())
            return next.size - 1
        }

        fun scan(
            text: String,
            onHit: (Int) -> Unit,
        ) {
            var state = 0
            for (char in text) {
                while (state != 0 && !next[state].containsKey(char)) {
                    state = fail[state]
                }
                state = next[state][char] ?: 0
                for (hit in hits[state]) {
                    onHit(hit)
                }
            }
        }
    }

    /**
     * 출력에 나온 표시 값을 돌려준다(값 → `파일 이름:줄 번호`들). 줄 번호는 그 파일에서 처음 나온 줄이다. 긴 값의 앞부분만 나온 파일은
     * 뒤에 "(앞 12자만)"이 붙는다.
     */
    fun find(
        markers: Collection<String>,
        outputs: Collection<File>,
    ): Map<String, Set<String>> {
        val values = markers.filter { it.length >= MIN_LENGTH }.distinct()
        val found = sortedMapOf<String, MutableSet<String>>()
        if (values.isEmpty()) {
            return found
        }
        // 낱말 목록: 값 전체와 긴 값의 앞부분, 그리고 그것들이 XML에서 바꿔 적힌 형태. 낱말마다 "어느 값의 전체/앞부분인지"를 둔다
        val patterns = ArrayList<String>()
        val owners = ArrayList<String>()
        val partial = ArrayList<Boolean>()
        for (value in values) {
            for (written in writtenForms(value)) {
                patterns.add(written)
                owners.add(value)
                partial.add(false)
            }
            if (value.length >= HEAD_FROM) {
                for (written in writtenForms(value.take(HEAD_LENGTH))) {
                    patterns.add(written)
                    owners.add(value)
                    partial.add(true)
                }
            }
        }
        val matcher = Matcher(patterns)
        for (output in outputs) {
            val whole = HashMap<String, Int>()
            val head = HashMap<String, Int>()
            output.useLines { lines ->
                lines.forEachIndexed { index, line ->
                    matcher.scan(line) { hit ->
                        (if (partial[hit]) head else whole).putIfAbsent(owners[hit], index + 1)
                    }
                }
            }
            whole.forEach { (value, line) -> found.getOrPut(value) { sortedSetOf() }.add("${output.name}:$line") }
            (head - whole.keys).forEach { (value, line) -> found.getOrPut(value) { sortedSetOf() }.add("${output.name}:$line$HEAD_NOTE") }
        }
        return found
    }

    /** 값이 결과 XML에 적힐 수 있는 형태들: 그대로, 속성 값(`& < > "`), 본문(`& < >`), CDATA(`]]>`를 쪼갬). */
    internal fun writtenForms(value: String): Set<String> {
        val text = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return linkedSetOf(value, text, text.replace("\"", "&quot;"), value.replace(CDATA_END, CDATA_END_SPLIT))
    }

    /**
     * 개인정보·비밀 값의 모양 하나(`log-leak-shapes.txt`의 한 줄). 테스트가 알리지 않은 값도 이 모양이면 누출로 본다.
     * [needsDigit]이면 값에 숫자가 있어야 잡는다(낱말을 비밀 값으로 잘못 보지 않게). 이름 있는 그룹 `v`가 있으면 그 부분이 값이다.
     */
    class Shape(
        val name: String,
        private val needsDigit: Boolean,
        private val regex: Regex,
    ) {
        private val valueGroup = regex.pattern.contains("(?<v>")

        /** 한 줄에서 이 모양인 값들. */
        fun values(line: String): List<String> =
            regex
                .findAll(line)
                .map { match -> if (valueGroup) match.groups["v"]?.value ?: match.value else match.value }
                .filter { value -> !needsDigit || value.any { it in '0'..'9' } }
                .toList()
    }

    /** 출력에서 찾은 모양 하나: 모양 이름, 값, 나온 파일 이름, 그 파일에서 처음 나온 줄 번호. */
    data class ShapeHit(
        val shape: String,
        val value: String,
        val file: String,
        val line: Int,
    )

    /** 결과 XML의 표준 출력·표준 오류 한 덩어리와 그 첫 줄의 줄 번호. */
    internal data class Block(
        val firstLine: Int,
        val text: String,
    )

    /** 플러그인에 든 모양 목록(`log-leak-shapes.txt`). kasl-devtools의 실제 서버 E2E 검사도 같은 파일을 쓴다. */
    val shapes: List<Shape> by lazy {
        val resource =
            LogLeakScan::class.java.getResource("log-leak-shapes.txt")
                ?: throw GradleException("로그 누출 검사: 플러그인에 log-leak-shapes.txt가 없습니다")
        parseShapes(resource.readText())
    }

    /** 모양 파일을 읽는다. 줄은 `이름<탭>조건<탭>정규식`이고 `#`으로 시작하는 줄과 빈 줄은 건너뛴다. */
    internal fun parseShapes(text: String): List<Shape> =
        text
            .lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val parts = line.split('\t')
                if (parts.size != 3 || parts[1] !in setOf("-", "digit")) {
                    throw GradleException("로그 누출 검사: 모양 파일의 줄이 틀렸습니다: ${line.take(40)}")
                }
                Shape(parts[0], parts[1] == "digit", Regex(parts[2]))
            }

    /**
     * 결과 XML에서 테스트 JVM의 표준 출력·표준 오류(`<system-out>`·`<system-err>`의 CDATA)만 꺼낸다. 모양 검사는 테스트 이름과
     * 실패 메시지를 보지 않는다(매개변수 테스트의 이름에 견본 값이 들어간다). CDATA 안에서 쪼개 적힌 `]]>`는 되돌린다.
     */
    internal fun standardStreams(xml: String): List<Block> {
        val blocks = ArrayList<Block>()
        for (tag in listOf("system-out", "system-err")) {
            val open = "<$tag><![CDATA["
            val close = "]]></$tag>"
            var from = 0
            while (true) {
                val start = xml.indexOf(open, from)
                if (start < 0) {
                    break
                }
                val end = xml.indexOf(close, start + open.length)
                if (end < 0) {
                    break
                }
                val firstLine = (0 until start).count { xml[it] == '\n' } + 1
                blocks.add(Block(firstLine, xml.substring(start + open.length, end).replace(CDATA_END_SPLIT, CDATA_END)))
                from = end + close.length
            }
        }
        return blocks
    }

    /**
     * 출력의 표준 출력·표준 오류에서 개인정보·비밀 값의 모양을 찾는다. 일부러 내보낸 값([allowed], `LogLeakMarkers.allowPrinted`)에
     * 든 값은 뺀다.
     */
    fun findShapes(
        outputs: Collection<File>,
        allowed: Collection<String>,
        shapeList: List<Shape> = shapes,
    ): List<ShapeHit> {
        // 같은 값은 파일마다 처음 나온 줄 하나만 알린다
        val hits = LinkedHashMap<Triple<String, String, String>, ShapeHit>()
        for (output in outputs) {
            for (block in standardStreams(output.readText())) {
                block.text.lineSequence().forEachIndexed { index, line ->
                    for (shape in shapeList) {
                        for (value in shape.values(line)) {
                            if (allowed.none { it.contains(value) }) {
                                hits.putIfAbsent(
                                    Triple(shape.name, value, output.name),
                                    ShapeHit(shape.name, value, output.name, block.firstLine + index),
                                )
                            }
                        }
                    }
                }
            }
        }
        return hits.values.toList()
    }

    /** 오류 메시지에 값 전체를 다시 찍지 않는다(그 메시지도 로그다). 앞 두 글자와 길이만 보인다. */
    internal fun masked(value: String): String = "${value.take(2)}…(${value.length}자)"

    /**
     * 표시 값 파일과 테스트 결과 폴더로 검사한다. 알린 표시 값을 찾고(없으면 결과의 `scanned`가 false), 표시 값이 없어도 개인정보·비밀 값의
     * 모양은 늘 찾는다. 누출이 있으면, 또는 검사할 수 없는 상태(너무 짧은 값, 표시 값이 있는데 훑을 출력 파일 없음)면 실패한다.
     */
    fun check(
        markersFile: File,
        resultsDir: File,
    ): Result {
        // 줄의 첫 글자가 종류다: "+"는 찾을 값, "!"는 표준 출력에 일부러 내보낸 값(LogLeakMarkers.allowPrinted. 검사에서 뺀다).
        // 종류를 값의 첫 글자로 가리지 않는다: "!"로 시작하는 값이 "일부러 내보낸 값"으로 읽혀 검사에서 빠지지 않게 한다
        val lines = if (markersFile.isFile) markersFile.readLines().filter { it.isNotBlank() } else emptyList()
        val unknown = lines.count { !it.startsWith(MARKER_PREFIX) && !it.startsWith(ALLOWED_PREFIX) }
        if (unknown > 0) {
            throw GradleException(
                "로그 누출 검사: 표시 값 파일에 종류 표시(+ 또는 !)로 시작하지 않는 줄이 ${unknown}개 있습니다(${markersFile.path}). " +
                    "kasl-test와 Gradle 플러그인의 버전이 서로 다르면 이렇게 됩니다. 두 버전을 맞춥니다.",
            )
        }
        val allowed = lines.filter { it.startsWith(ALLOWED_PREFIX) }.map { it.removePrefix(ALLOWED_PREFIX) }.toSet()
        val markers = lines.filter { it.startsWith(MARKER_PREFIX) }.map { it.removePrefix(MARKER_PREFIX) }.toSet() - allowed
        val short = markers.count { it.length < MIN_LENGTH }
        if (short > 0) {
            throw GradleException(
                "로그 누출 검사: ${MIN_LENGTH}자보다 짧은 표시 값이 ${short}개 있습니다(${markersFile.path}). " +
                    "짧은 값은 찾을 수 없어 조용히 빠집니다. 테스트의 값을 ${MIN_LENGTH}자 이상으로 바꿉니다.",
            )
        }
        val outputs = resultsDir.listFiles { file -> file.isFile && file.name.endsWith(".xml") }?.toList() ?: emptyList()
        if (markers.isNotEmpty() && outputs.isEmpty()) {
            throw GradleException(
                "로그 누출 검사: 표시 값이 ${markers.size}개 있는데 훑을 출력 파일이 없습니다(${resultsDir.path}). " +
                    "테스트 결과 XML(reports.junitXml)을 끄면 이 검사가 돌지 않습니다.",
            )
        }
        val found = if (markers.isEmpty()) emptyMap() else find(markers, outputs)
        val shaped = findShapes(outputs, allowed)
        if (found.isNotEmpty() || shaped.isNotEmpty()) {
            val report = StringBuilder()
            if (found.isNotEmpty()) {
                // 값 전체를 다시 찍지 않는다(이 메시지도 로그다). 앞 네 글자와 길이만 보인다.
                report.append("로그 누출: 테스트가 쓴 비밀스러운 값(토큰, 복구 코드, 세션 id, 가짜 개인정보)이 테스트 출력에 나왔습니다.\n")
                found.entries.forEach { (marker, files) ->
                    report.append("  ${marker.take(4)}…(${marker.length}자): ${files.joinToString(", ")}\n")
                }
            }
            if (shaped.isNotEmpty()) {
                report.append("로그 누출: 개인정보·비밀 값 모양(이메일, 주민등록번호, 전화번호, 토큰)이 테스트 출력에 나왔습니다.\n")
                shaped.take(SHAPE_REPORT_LIMIT).forEach { hit ->
                    report.append("  ${hit.shape} ${masked(hit.value)}: ${hit.file}:${hit.line}\n")
                }
                if (shaped.size > SHAPE_REPORT_LIMIT) {
                    report.append("  …그 밖에 ${shaped.size - SHAPE_REPORT_LIMIT}건\n")
                }
                report.append(
                    "  서버 명령처럼 출력이 곧 기능인 값만 그 테스트가 LogLeakMarkers.allowPrinted(값)으로 뺍니다. 로그에 찍힌 값을 덮는 데 쓰지 않습니다.\n",
                )
            }
            throw GradleException(
                report.toString() +
                    "콜론 뒤의 숫자는 그 출력 파일(${resultsDir.path})에서 값이 처음 나온 줄입니다. 그 줄을 열어 값을 남긴 로그를 찾아 수정합니다.\n" +
                    "값의 앞부분(${HEAD_LENGTH}자)만 나와도 누출로 봅니다. 그 줄에 폴더·패키지·계정 이름처럼 값과 앞부분만 같은 글자가 있으면 " +
                    "테스트에서 사용하는 값을 겹치지 않게 변경합니다.",
            )
        }
        return Result(scanned = markers.isNotEmpty(), markers = markers.size, outputs = outputs.size)
    }

    private const val SHAPE_REPORT_LIMIT = 20
}
