package dev.isaacwell.kasl.gradle

import groovy.json.JsonGenerator
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileTreeElement
import org.gradle.api.specs.Spec
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/** 설정 속성의 설명 파일이 jar에 놓이는 자리. IDE와 코어의 조건 보고가 읽는다. */
internal const val METADATA_PATH = "META-INF/spring-configuration-metadata.json"

/** `@ConfigurationProperties`를 붙인 줄. 주석(`* @Configuration…`)과 import는 걸리지 않는다. */
private val DECLARATION =
    Regex("""^[ \t]*(?:@[\w.]+(?:\([^()\n]*\))?[ \t]+)*@(?:[\w.]+\.)?ConfigurationProperties\b""", RegexOption.MULTILINE)

private val PACKAGE = Regex("""^[ \t]*package[ \t]+([\w.]+)[ \t]*;""", RegexOption.MULTILINE)

internal fun declaresConfigurationProperties(source: String): Boolean = DECLARATION.containsMatchIn(source)

/** 설정 속성을 선언한 Java 파일만 고른다. 파일 이름의 규칙(`*Properties`)에 기대지 않는다. */
class DeclaresConfigurationProperties : Spec<FileTreeElement> {
    override fun isSatisfiedBy(element: FileTreeElement): Boolean =
        element.isDirectory || (element.name.endsWith(".java") && declaresConfigurationProperties(element.file.readText()))
}

private val HTML_TAG = Regex("""</?(?:b|i|em|strong|p|br|code)\s*/?>""")
private val LINK_TAGS = setOf("link", "linkplain")
private val TEXT_TAGS = setOf("code", "literal")

/**
 * 설명에 남은 Javadoc 표기를 글로 푼다. 설정 설명 생성기는 `@param`의 글을 그대로 옮겨 IDE에 `{@code MM-dd}`처럼 보인다.
 *
 * - `{@code X}`, `{@literal X}` → `X`
 * - `{@link #X}`, `{@link T#X}` → `X`, `{@link T}` → `T`, `{@link T 글}` → `글`
 * - 표기 밖의 꾸밈 태그(`<b>` 등) → 지움. `<사이트>`처럼 글로 쓴 것은 그대로 둔다
 *
 * 모르는 표기는 그대로 두어 [metadataProblems]가 잡게 한다.
 */
internal fun plainDescription(javadoc: String): String {
    val result = StringBuilder()
    var position = 0
    while (position < javadoc.length) {
        val start = javadoc.indexOf("{@", position)
        val end = if (start < 0) -1 else closingBrace(javadoc, start)
        if (end < 0) {
            result.append(javadoc.substring(position).replace(HTML_TAG, ""))
            break
        }
        result.append(javadoc.substring(position, start).replace(HTML_TAG, ""))
        val tag = javadoc.substring(start, end + 1)
        result.append(plainTag(tag) ?: tag)
        position = end + 1
    }
    return result.toString()
}

private fun closingBrace(
    text: String,
    start: Int,
): Int {
    var depth = 0
    for (i in start until text.length) {
        when (text[i]) {
            '{' -> depth++
            '}' -> if (--depth == 0) return i
        }
    }
    return -1
}

private fun plainTag(tag: String): String? {
    val parts = tag.substring(2, tag.length - 1).split(Regex("""\s+"""), 2)
    val body = parts.getOrElse(1) { "" }.trim()
    return when (parts[0]) {
        in TEXT_TAGS -> body
        in LINK_TAGS -> {
            val target = Regex("""^[^\s(]+(?:\([^)]*\))?""").find(body)?.value ?: return null
            body
                .removePrefix(target)
                .trim()
                .ifEmpty { target.substringBefore('(').let { it.substringAfter('#', it.substringAfterLast('.')) } }
        }

        else -> null
    }
}

/** 설정 속성을 선언한 소스 파일 하나. [typeName]은 파일의 바깥 타입이다(패키지와 파일 이름). */
internal data class PropertiesSource(
    val path: String,
    val typeName: String,
)

internal fun propertiesSource(file: File): PropertiesSource? {
    val text = file.readText()
    if (!declaresConfigurationProperties(text)) {
        return null
    }
    val prefix = PACKAGE.find(text)?.let { it.groupValues[1] + "." } ?: ""
    return PropertiesSource(file.name, prefix + file.nameWithoutExtension)
}

@Suppress("UNCHECKED_CAST")
private fun entries(
    metadata: Map<String, Any?>,
    key: String,
): List<MutableMap<String, Any?>> = metadata[key] as? List<MutableMap<String, Any?>> ?: emptyList()

/** 설명 파일의 모든 설명에서 Javadoc 표기를 푼다([plainDescription]). 받은 것을 그 자리에서 고친다. */
internal fun plainDescriptions(metadata: Map<String, Any?>) {
    for (entry in entries(metadata, "groups") + entries(metadata, "properties")) {
        (entry["description"] as? String)?.let { entry["description"] = plainDescription(it) }
    }
}

/**
 * 설명 파일의 문제. 비어 있으면 통과다.
 *
 * - 설정 속성을 선언한 소스([sources])의 묶음이 설명 파일에 없다: 생성기가 그 파일을 처리하지 않았다. 접두어가 상수일 수 있어 타입 이름으로 맞춘다
 * - `kasl.*` 속성에 설명이 없다. 사이트가 만든 속성은 실패가 아니라 경고다([undescribedSiteProperties])
 * - 풀지 못한 Javadoc 표기(`{@`)가 남아 있다
 */
internal fun metadataProblems(
    metadata: Map<String, Any?>,
    sources: List<PropertiesSource>,
): List<String> {
    val problems = mutableListOf<String>()
    val groupTypes = entries(metadata, "groups").mapNotNull { it["sourceType"] as? String }
    for (source in sources) {
        if (groupTypes.none { it == source.typeName || it.startsWith(source.typeName + "$") || it.startsWith(source.typeName + ".") }) {
            problems += "${source.path}: 이 파일의 설정 묶음이 설명 파일에 없습니다"
        }
    }
    for (property in entries(metadata, "properties")) {
        val name = property["name"] as String
        if (isKasl(name) && isUndescribed(property)) {
            problems += "$name: 설명이 없습니다(${property["sourceType"]})"
        }
    }
    for (entry in entries(metadata, "groups") + entries(metadata, "properties")) {
        if ((entry["description"] as? String)?.contains("{@") == true) {
            problems += "${entry["name"]}: 설명에 풀지 못한 Javadoc 표기({@…)가 남아 있습니다"
        }
    }
    return problems
}

internal fun undescribedSiteProperties(metadata: Map<String, Any?>): List<String> =
    entries(metadata, "properties").filter { !isKasl(it["name"] as String) && isUndescribed(it) }.map { it["name"] as String }

private fun isKasl(name: String) = name.startsWith("kasl.")

private fun isUndescribed(property: Map<String, Any?>) = (property["description"] as? String).isNullOrBlank()

/**
 * 설정 설명 생성기가 만든 파일([raw])의 Javadoc 표기를 풀어 jar에 넣을 설명 파일을 쓰고, 빠진 것이 있으면 실패한다([metadataProblems]).
 * main의 출력에 이 작업의 결과가 들어 있으므로 설명이 빠진 jar는 만들어지지 않는다.
 */
@CacheableTask
abstract class KaslConfigurationMetadata : DefaultTask() {
    /** 생성기의 출력 폴더. */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val raw: ConfigurableFileCollection

    /** 설정 속성을 선언한 소스([DeclaresConfigurationProperties]). */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val output = outputDir.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        val declared = sources.files.sortedBy { it.path }.mapNotNull { propertiesSource(it) }
        if (declared.isEmpty()) {
            return
        }
        val rawFile = raw.asFileTree.files.singleOrNull { it.invariantSeparatorsPath.endsWith("/$METADATA_PATH") }

        @Suppress("UNCHECKED_CAST")
        val metadata = rawFile?.let { JsonSlurper().parse(it, "UTF-8") as Map<String, Any?> } ?: emptyMap()
        plainDescriptions(metadata)
        val problems = metadataProblems(metadata, declared)
        if (problems.isNotEmpty()) {
            throw GradleException(
                "설정 속성의 설명 파일($METADATA_PATH)에 빠진 것이 있습니다:\n" + problems.joinToString("\n") { "  $it" } +
                    "\n설명은 설정 record의 Javadoc에 @param <이름>으로 적습니다. 표기는 {@code}·{@literal}·{@link}만 쓸 수 있습니다.",
            )
        }
        val undescribed = undescribedSiteProperties(metadata)
        if (undescribed.isNotEmpty()) {
            logger.warn("설명이 없는 설정 속성이 있습니다(설정 record의 Javadoc에 @param으로 적으면 IDE가 보입니다): {}", undescribed.joinToString(", "))
        }
        val target = File(output, METADATA_PATH)
        target.parentFile.mkdirs()
        val json = JsonGenerator.Options().disableUnicodeEscaping().build()
        target.writeText(JsonOutput.prettyPrint(json.toJson(metadata), true) + "\n")
    }
}
