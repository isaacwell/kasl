package dev.isaacwell.kasl.gradle

import groovy.json.JsonGenerator
import groovy.json.JsonOutput
import java.security.MessageDigest

// 서버 고지의 구조. 같은 구조에서 평문 고지 파일(법적 고지 원본)과 관리자 화면이 그리는 JSON을 함께 만든다.
// 화면 쪽은 Vite 플러그인의 licenses.ts가 같은 모양의 JSON을 쓴다.

/**
 * 고지의 구조.
 *
 * @property components 구성 요소(이름, 버전, 라이선스, 원문 id)
 * @property dataSources 구성 요소 목록(SBOM)에 나오지 않는 데이터의 출처
 * @property texts 라이선스·NOTICE 원문. 같은 글은 한 번만 싣고 쓰는 구성 요소를 모은다
 */
internal data class Notices(
    val components: List<Component>,
    val dataSources: List<DataSource>,
    val texts: List<Text>,
) {
    data class Component(
        val name: String,
        val version: String,
        val license: String,
        val website: String?,
        val texts: List<String>,
    )

    /**
     * @property provider 데이터를 담은 구성 요소 이름
     * @property description 원문을 뺀 설명(출처, 만든 날짜 등)
     * @property texts 원문의 id
     * @property textSources 원문마다 받은 주소(`texts`와 같은 차례). 평문 고지 파일에만 쓴다
     */
    data class DataSource(
        val name: String,
        val provider: String,
        val description: String,
        val texts: List<String>,
        val textSources: List<String> = emptyList(),
    )

    /**
     * @property kind 라이선스 종류(SPDX 식별자, `NOTICE`, 모르면 `other`). 화면이 종류별로 묶는다
     * @property owners 이 글을 담은 구성 요소(이름과 버전)나 데이터 출처 이름
     */
    data class Text(
        val id: String,
        val kind: String,
        val text: String,
        val owners: List<String>,
    )
}

/** 데이터 출처 고지 파일 하나: 담은 구성 요소의 좌표(`group:name:version`)와 내용. */
internal data class DataNoticeFile(
    val owner: String,
    val text: String,
)

/** 구성 요소 jar의 라이선스·NOTICE 파일 하나: 담은 구성 요소의 좌표(`group:name:version`), 파일 이름, 내용. */
internal data class LicenseFile(
    val owner: String,
    val fileName: String,
    val text: String,
)

/** jar에 원문을 담지 않은 구성 요소의 원문 목록 한 줄(`kasl/license-texts/index.tsv`). */
internal data class LicenseTextEntry(
    val component: String,
    val version: String,
    val kind: String,
    val file: String,
    val source: String,
    val sha256: String,
) {
    /** 원문. 이 플러그인의 자원이다. */
    fun text(): String = licenseTextResource(file)
}

private fun licenseTextResource(file: String): String =
    checkNotNull(LicenseTextEntry::class.java.getResource("/kasl/license-texts/$file")) { "라이선스 원문이 없습니다: $file" }.readText()

/** 플러그인에 둔 라이선스 원문의 목록. */
internal fun licenseTextEntries(): List<LicenseTextEntry> =
    licenseTextResource("index.tsv").lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
        val (component, version, kind, file, source) = line.split('\t')
        LicenseTextEntry(component, version, kind, file, source, line.substringAfterLast('\t'))
    }

/**
 * jar에 라이선스 원문이 없는 구성 요소의 원문. 저작권 고지를 요구하는 라이선스(BSD, MIT 등)는 배포물에 원문이 있어야 한다.
 * 버전까지 같을 때만 싣는다: 다른 버전의 원문을 그 버전의 것으로 적지 않는다.
 *
 * @param owned 원문을 이미 찾은 구성 요소의 좌표(`group:name:version`)
 */
internal fun supplementaryLicenses(
    components: List<SbomComponent>,
    owned: Set<String>,
): List<LicenseFile> {
    val missing = components.map { "${it.key}:${it.version ?: ""}" }.toSet() - owned
    return licenseTextEntries()
        .filter { "${it.component}:${it.version}" in missing }
        .map { LicenseFile("${it.component}:${it.version}", it.kind, it.text()) }
}

/** 데이터 출처 고지 파일에서 원문 하나가 시작되는 줄(`라이선스 원문: <주소>`). 그 앞까지가 설명이다. */
internal val DATA_LICENSE_MARKER = Regex("^라이선스 원문: (.+)$")

/**
 * 구조를 만든다. 순서가 고정이라 같은 의존성이면 같은 결과다.
 *
 * @param components SBOM의 구성 요소
 * @param dataFiles 모듈 jar의 `META-INF/kasl/third-party/` 아래 `.txt`. 첫 줄이 이름, 그 뒤가 설명, `라이선스 원문: <주소>` 줄 뒤가 원문이다
 * @param licenseFiles 구성 요소 jar의 `LICENSE*`·`NOTICE*`와 플러그인에 둔 원문
 */
internal fun buildNotices(
    components: List<SbomComponent>,
    dataFiles: List<DataNoticeFile>,
    licenseFiles: List<LicenseFile>,
    groupLicenses: Map<String, String> = emptyMap(),
): Notices {
    val byCoordinate = components.associateBy { "${it.key}:${it.version ?: ""}" }

    // 원문 → (첫 파일 이름, 소유자들)
    class Collected(
        val fileName: String,
        val owners: MutableSet<String>,
        val declared: MutableSet<String>,
    )
    val collected = linkedMapOf<String, Collected>()

    fun add(
        text: String,
        fileName: String,
        owner: String,
        declared: String?,
    ) {
        val body = text.trim()
        if (body.isEmpty()) {
            return
        }
        val entry = collected.getOrPut(body) { Collected(fileName, sortedSetOf(), sortedSetOf()) }
        entry.owners += owner
        if (declared != null) {
            entry.declared += declared
        }
    }

    for (file in licenseFiles) {
        val component = byCoordinate[file.owner]
        add(file.text, file.fileName, ownerLabel(file.owner), component?.takeIf { it.licenses.isNotEmpty() }?.judgement?.label)
    }
    val sources =
        dataFiles.map { file ->
            val parsed = parseDataNotice(file.text)
            for (license in parsed.licenses) {
                add(license, "LICENSE", parsed.name, null)
            }
            parsed to providerLabel(file.owner)
        }

    val texts =
        collected
            .map { (body, entry) ->
                Notices.Text(
                    id = textId(body),
                    kind = licenseKind(body, entry.fileName, entry.declared),
                    text = body,
                    owners = entry.owners.toList(),
                )
            }.sortedWith(compareBy({ kindOrder(it.kind) }, { it.kind }, { it.owners.first() }, { it.id }))
    val idOf = texts.associate { it.text to it.id }
    val ownedBy = mutableMapOf<String, MutableList<Notices.Text>>()
    for (text in texts) {
        for (owner in text.owners) {
            ownedBy.getOrPut(owner) { mutableListOf() } += text
        }
    }

    return Notices(
        components =
            components.map { component ->
                val owned = ownedBy[ownerLabel("${component.key}:${component.version ?: ""}")].orEmpty()
                val license =
                    if (component.licenses.isNotEmpty()) {
                        component.judgement.label
                    } else {
                        // SBOM에 라이선스가 없으면(같은 빌드의 모듈 등) 알려 준 그룹의 라이선스, 그것도 없으면 담긴 원문의 종류로 적는다
                        groupLicenses[component.group]
                            ?: owned
                                .map { it.kind }
                                .filter { it != NOTICE_KIND && it != OTHER_KIND }
                                .distinct()
                                .joinToString(" / ")
                                .ifEmpty { component.judgement.label }
                    }
                Notices.Component(
                    name = component.key,
                    version = component.version ?: "",
                    license = license,
                    website = component.website,
                    texts = owned.map { it.id },
                )
            },
        dataSources =
            sources.map { (parsed, provider) ->
                Notices.DataSource(
                    name = parsed.name,
                    provider = provider,
                    description = parsed.description,
                    texts = parsed.licenses.map { idOf.getValue(it) },
                    textSources = parsed.licenseSources,
                )
            },
        texts = texts,
    )
}

/** 데이터 출처 고지 파일을 나눈 것. `licenses`와 `licenseSources`(원문을 받은 주소)는 같은 차례다. */
internal data class ParsedDataNotice(
    val name: String,
    val description: String,
    val licenses: List<String>,
    val licenseSources: List<String>,
)

/** 데이터 출처 고지 파일을 이름(첫 줄), 설명, 원문들로 나눈다. */
internal fun parseDataNotice(text: String): ParsedDataNotice {
    val lines = text.trim().lines()
    val name = lines.firstOrNull()?.trim().orEmpty()
    val description = mutableListOf<String>()
    val licenses = mutableListOf<Pair<String, MutableList<String>>>()
    for (line in lines.drop(1)) {
        val marker = DATA_LICENSE_MARKER.matchEntire(line)
        if (marker != null) {
            licenses += marker.groupValues[1].trim() to mutableListOf()
        } else if (licenses.isEmpty()) {
            description += line
        } else {
            licenses.last().second += line
        }
    }
    val kept = licenses.map { (source, body) -> source to body.joinToString("\n").trim() }.filter { it.second.isNotEmpty() }
    return ParsedDataNotice(
        name = name,
        description = description.joinToString("\n").trim(),
        licenses = kept.map { it.second },
        licenseSources = kept.map { it.first },
    )
}

/** 원문의 id: 본문의 SHA-256 앞 16자. 같은 글이면 같은 id다. */
internal fun textId(text: String): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(16)

/** 좌표(`group:name:version`)를 사람이 읽는 이름(`group:name version`)으로. 좌표가 아니면 그대로. */
internal fun ownerLabel(coordinate: String): String {
    val parts = coordinate.split(':')
    return if (parts.size == 3) "${parts[0]}:${parts[1]} ${parts[2]}".trimEnd() else coordinate
}

/** 데이터를 담은 구성 요소 이름(버전 없이). */
internal fun providerLabel(coordinate: String): String {
    val parts = coordinate.split(':')
    return if (parts.size == 3) "${parts[0]}:${parts[1]}" else coordinate
}

internal const val NOTICE_KIND = "NOTICE"

internal const val OTHER_KIND = "other"

private fun kindOrder(kind: String): Int =
    when (kind) {
        NOTICE_KIND -> 1
        OTHER_KIND -> 2
        else -> 0
    }

private val SIMPLE_ID = Regex("^[A-Za-z0-9.+-]+$")

/**
 * 원문의 라이선스 종류. 파일 이름이 NOTICE면 `NOTICE`, 아니면 본문의 특징 문구로 고른다. 고르지 못하면 담은 구성 요소가 밝힌
 * 라이선스(모두 같고 식별자 하나일 때), 그것도 없으면 `other`. 특징 문구가 여럿이면 가장 앞에 나온 것이다: 자기 라이선스를 먼저 적고
 * 뒤에 묶은 의존성의 원문이나 이중 라이선스의 다른 쪽을 붙인 파일이 있다. 화면(licenses.ts의 `licenseKind`)과 같은 규칙이다.
 */
internal fun licenseKind(
    text: String,
    fileName: String,
    declared: Collection<String>,
): String {
    if (fileName.uppercase().startsWith("NOTICE")) {
        return NOTICE_KIND
    }
    val body = text.lowercase().replace(Regex("\\s+"), " ")
    // 특징 문구 → 종류. 종류가 null이면 이 문구로는 고르지 않는다
    val candidates =
        listOf(
            "apache license" to if ("version 2.0" in body) "Apache-2.0" else null,
            "mit license" to "MIT",
            "permission is hereby granted, free of charge, to any person obtaining a copy" to "MIT",
            "eclipse distribution license" to "EDL-1.0",
            "eclipse public license" to if ("2.0" in body) "EPL-2.0" else "EPL-1.0",
            "mozilla public license" to if ("2.0" in body) "MPL-2.0" else null,
            "sil open font license" to "OFL-1.1",
            "universal permissive license" to "UPL-1.0",
            "blue oak model license" to "BlueOak-1.0.0",
            "this is free and unencumbered software released into the public domain" to "Unlicense",
            "cc0" to "CC0-1.0",
            "permission to use, copy, modify, and/or distribute this software for any purpose" to
                if ("provided that the above copyright notice" in body) "ISC" else "0BSD",
            "redistribution and use in source and binary forms" to
                if ("neither the name" in body || "endorse or promote" in body) "BSD-3-Clause" else "BSD-2-Clause",
            "gnu lesser general public license" to "LGPL",
            "gnu general public license" to "GPL",
        )
    val found =
        candidates
            .filter { (phrase, kind) -> kind != null && phrase in body }
            .minByOrNull { (phrase, _) -> body.indexOf(phrase) }
            ?.second
    if (found != null) {
        return found
    }
    val single = declared.distinct().singleOrNull()
    return if (single != null && SIMPLE_ID.matches(single)) single else OTHER_KIND
}

/** 평문 고지 파일(`META-INF/THIRD-PARTY-NOTICES.txt`)의 내용. 법적 고지의 원본이다. */
internal fun renderNotices(notices: Notices): String =
    buildString {
        appendLine("사용한 오픈소스와 라이선스 (서버)")
        appendLine("Third-party software notices (server)")
        appendLine()
        appendLine("이 파일은 빌드할 때 서버 구성 요소 목록(SBOM)에서 만들었습니다. 화면(브라우저)에 쓰인 오픈소스는 /assets/licenses.txt에 있습니다.")
        appendLine()
        appendLine("==== 구성 요소 (${notices.components.size}개) ====")
        appendLine()
        for (component in notices.components) {
            append("${component.name} ${component.version} — ${component.license}")
            if (component.website != null) {
                append(" <${component.website}>")
            }
            appendLine()
        }
        val textById = notices.texts.associateBy { it.id }
        if (notices.dataSources.isNotEmpty()) {
            appendLine()
            appendLine("==== 데이터 출처 ====")
            for (source in notices.dataSources) {
                appendLine()
                appendLine("---- ${source.name} (${source.provider}) ----")
                appendLine()
                appendLine(source.description)
                source.texts.forEachIndexed { index, id ->
                    appendLine()
                    appendLine("라이선스 원문: ${source.textSources.getOrElse(index) { "" }}".trimEnd())
                    appendLine()
                    appendLine(textById.getValue(id).text)
                }
            }
        }
        val componentTexts = notices.texts.filter { text -> notices.dataSources.none { it.name in text.owners && text.owners.size == 1 } }
        if (componentTexts.isNotEmpty()) {
            appendLine()
            appendLine("==== 구성 요소에 든 라이선스·NOTICE 원문 ====")
            for (text in componentTexts) {
                appendLine()
                appendLine("---- ${text.owners.joinToString(", ")} ----")
                appendLine()
                appendLine(text.text)
            }
        }
    }

private val JSON = JsonGenerator.Options().disableUnicodeEscaping().build()

/** 관리자 화면이 그리는 JSON. 평문 고지 파일과 같은 구조에서 만든다. */
internal fun renderNoticesJson(notices: Notices): String =
    JsonOutput.prettyPrint(
        JSON.toJson(
            mapOf(
                "components" to
                    notices.components.map {
                        mapOf("name" to it.name, "version" to it.version, "license" to it.license, "texts" to it.texts)
                    },
                "dataSources" to
                    notices.dataSources.map {
                        mapOf("name" to it.name, "provider" to it.provider, "description" to it.description, "texts" to it.texts)
                    },
                "texts" to
                    notices.texts.map {
                        mapOf("id" to it.id, "kind" to it.kind, "text" to it.text, "owners" to it.owners)
                    },
            ),
        ),
        true,
    ) + "\n"
