package dev.isaacwell.kasl.gradle

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 서버 고지의 구조와 평문·JSON. */
class NoticesTest {
    private val apache = "Apache License\nVersion 2.0, January 2004\nhttp://www.apache.org/licenses/"

    private val components =
        listOf(
            SbomComponent("dev.isaacwell.kasl", "kasl-core", "1.0.0", emptyList(), null),
            SbomComponent("org.example", "lib", "2.0", listOf(LicensePolicy.id("Apache-2.0")), "https://example.org"),
            SbomComponent("org.example", "bare", "3.0", listOf(LicensePolicy.id("MIT")), null),
        )

    private val dataFile =
        DataNoticeFile(
            "dev.isaacwell.kasl:kasl-member:1.0.0",
            "흔한 비밀번호 목록\n만든 날짜: 2026-12-03\n\n라이선스 원문: https://example.org/LICENSE\n\nMIT License\n\nCopyright (c) 2018 누군가\n",
        )

    private fun notices(): Notices =
        buildNotices(
            components,
            listOf(dataFile),
            listOf(
                LicenseFile("dev.isaacwell.kasl:kasl-core:1.0.0", "LICENSE", apache),
                LicenseFile("org.example:lib:2.0", "LICENSE.txt", "$apache\n"),
                LicenseFile("org.example:lib:2.0", "NOTICE", "lib\nCopyright 2020 Example"),
            ),
        )

    @Test
    @DisplayName("같은 원문은 한 번만 싣고 쓰는 구성 요소를 이름과 버전으로 모은다(KASL 모듈 포함)")
    fun build_sameText_mergesOwners() {
        // When
        val notices = notices()

        // Then
        val apacheText = notices.texts.single { it.kind == "Apache-2.0" }
        assertThat(apacheText.owners).containsExactly("dev.isaacwell.kasl:kasl-core 1.0.0", "org.example:lib 2.0")
        assertThat(notices.texts.single { it.kind == "NOTICE" }.owners).containsExactly("org.example:lib 2.0")
        val core = notices.components.single { it.name == "dev.isaacwell.kasl:kasl-core" }
        assertThat(core.license).isEqualTo("Apache-2.0")
        assertThat(core.texts).containsExactly(apacheText.id)
        assertThat(notices.components.single { it.name == "org.example:bare" }.texts).isEmpty()
    }

    @Test
    @DisplayName("SBOM에 라이선스가 없고 원문도 없는 구성 요소(kasl-bom)는 알려 준 그룹의 라이선스로 적는다")
    fun build_noLicenseNoText_usesGroupLicense() {
        // Given
        val bom = SbomComponent("dev.isaacwell.kasl", "kasl-bom", "1.0.0", emptyList(), null)

        // When
        val notices = buildNotices(listOf(bom), emptyList(), emptyList(), mapOf("dev.isaacwell.kasl" to "Apache-2.0"))

        // Then
        assertThat(notices.components.single().license).isEqualTo("Apache-2.0")
    }

    @Test
    @DisplayName("데이터 출처는 이름·설명과 원문으로 나누고, 원문은 같은 원문 묶음에 들어간다")
    fun build_dataNotice_splitsLicenses() {
        // When
        val notices = notices()

        // Then
        val source = notices.dataSources.single()
        assertThat(source.name).isEqualTo("흔한 비밀번호 목록")
        assertThat(source.provider).isEqualTo("dev.isaacwell.kasl:kasl-member")
        assertThat(source.description).isEqualTo("만든 날짜: 2026-12-03")
        val text = notices.texts.single { it.id == source.texts.single() }
        assertThat(text.kind).isEqualTo("MIT")
        assertThat(text.text).isEqualTo("MIT License\n\nCopyright (c) 2018 누군가")
        assertThat(text.owners).containsExactly("흔한 비밀번호 목록")
    }

    @Test
    @DisplayName("평문과 JSON은 같은 구조에서 나온다: 평문에 든 원문과 이름이 JSON에도 있다")
    fun render_textAndJson_agree() {
        // Given
        val notices = notices()

        // When
        val text = renderNotices(notices)
        val json = groovy.json.JsonSlurper().parseText(renderNoticesJson(notices)) as Map<*, *>

        // Then
        assertThat(text)
            .contains("==== 구성 요소 (3개) ====")
            .contains("org.example:lib 2.0 — Apache-2.0 <https://example.org>")
            .contains("---- 흔한 비밀번호 목록 (dev.isaacwell.kasl:kasl-member) ----")
            .contains("---- dev.isaacwell.kasl:kasl-core 1.0.0, org.example:lib 2.0 ----")
            .doesNotContain("project ':")
        val texts = json["texts"] as List<*>
        assertThat(texts).hasSize(notices.texts.size)
        for (item in texts) {
            assertThat(text).contains((item as Map<*, *>)["text"] as String)
        }
        assertThat((json["components"] as List<*>).map { (it as Map<*, *>)["name"] })
            .containsExactly("dev.isaacwell.kasl:kasl-core", "org.example:lib", "org.example:bare")
    }

    @Test
    @DisplayName("고지의 사람용 문구는 합니다체이고 결정 번호와 KASL(구성 요소 이름 밖)이 없다")
    fun render_humanText_followsStyle() {
        // Given
        val notices = notices()

        // When
        val human = humanText(renderNotices(notices), notices)

        // Then
        assertThat(NoticeStyle.problems(human)).isEmpty()
    }

    @Test
    @DisplayName("원문 종류: 파일 이름 NOTICE, 본문의 특징 문구, 밝힌 라이선스 순으로 고른다")
    fun licenseKind_picksKind() {
        assertThat(licenseKind("anything", "NOTICE.txt", emptyList())).isEqualTo("NOTICE")
        assertThat(licenseKind("Permission is hereby granted, free of charge, to any person obtaining a copy", "LICENSE", emptyList()))
            .isEqualTo("MIT")
        assertThat(licenseKind("Redistribution and use in source and binary forms ... Neither the name", "LICENSE", emptyList()))
            .isEqualTo("BSD-3-Clause")
        assertThat(licenseKind("custom words", "LICENSE", listOf("Zlib"))).isEqualTo("Zlib")
        assertThat(licenseKind("custom words", "LICENSE", listOf("Zlib", "MIT"))).isEqualTo("other")
    }

    @Test
    @DisplayName("원문 종류: 특징 문구가 여럿이면 앞에 나온 것이다(이중 라이선스의 다른 쪽, 묶은 의존성의 원문이 뒤에 붙은 파일)")
    fun licenseKind_severalLicenses_picksFirst() {
        val dual =
            "Eclipse Public License v. 2.0 or the Eclipse Distribution License v. 1.0\n\n" +
                "Eclipse Public License - v 2.0 ...\n\nEclipse Distribution License - v 1.0 ..."
        val bundled = "MIT License ...\n\n# Licenses of bundled dependencies\n\nApache License, Version 2.0"

        assertThat(licenseKind(dual, "LICENSE.md", emptyList())).isEqualTo("EPL-2.0")
        assertThat(licenseKind(bundled, "LICENSE.md", emptyList())).isEqualTo("MIT")
        assertThat(licenseKind("Apache License Version 2.0 ... MIT License", "LICENSE", emptyList())).isEqualTo("Apache-2.0")
    }

    @Test
    @DisplayName("문체 검사는 평서체, 결정 번호, KASL을 잡는다")
    fun noticeStyle_findsProblems() {
        assertThat(NoticeStyle.problems("이 파일은 빌드가 만들었다.")).hasSize(1)
        assertThat(NoticeStyle.problems("흔한 목록 (M70)")).hasSize(1)
        assertThat(NoticeStyle.problems("KASL 목록")).hasSize(1)
        assertThat(NoticeStyle.problems("이 파일은 빌드할 때 만들었습니다. SHA-256, UTF-8")).isEmpty()
    }

    /** 평문에서 원문 본문과 구성 요소 이름을 뺀 것(사람용 문구). */
    private fun humanText(
        text: String,
        notices: Notices,
    ): String {
        var rest = text
        for (item in notices.texts) {
            rest = rest.replace(item.text, "")
        }
        for (component in notices.components) {
            rest = rest.replace(component.name, "")
        }
        for (source in notices.dataSources) {
            rest = rest.replace(source.provider, "")
        }
        return rest
    }

    @Test
    @DisplayName("jar에 원문이 없으면 플러그인에 둔 그 버전의 원문을 싣고, 버전이 다르거나 jar에 원문이 있으면 싣지 않는다")
    fun supplementaryLicenses_onlySameVersionWithoutOwnText() {
        // Given
        val bsd = listOf(LicensePolicy.id("BSD-3-Clause"))
        val antlr = SbomComponent("org.antlr", "antlr4-runtime", licenseTextEntries().single { it.file == "antlr4.txt" }.version, bsd, null)
        val coordinate = "${antlr.key}:${antlr.version}"

        // When
        val found = supplementaryLicenses(listOf(antlr), emptySet())
        val otherVersion = supplementaryLicenses(listOf(antlr.copy(version = "0.0.1")), emptySet())
        val alreadyOwned = supplementaryLicenses(listOf(antlr), setOf(coordinate))

        // Then
        assertThat(found.single().owner).isEqualTo(coordinate)
        assertThat(found.single().text).contains("Copyright (c) 2012-2022 The ANTLR Project")
        val notices = buildNotices(listOf(antlr), emptyList(), found)
        assertThat(notices.texts.single().kind).isEqualTo("BSD-3-Clause")
        assertThat(notices.components.single().texts).hasSize(1)
        assertThat(otherVersion).isEmpty()
        assertThat(alreadyOwned).isEmpty()
    }

    @Test
    @DisplayName("플러그인에 둔 원문은 받은 그대로다(sha256이 같다). 목록에 없는 파일도, 주소 없는 줄도 없다")
    fun licenseTextEntries_matchChecksum() {
        // When
        val entries = licenseTextEntries()

        // Then
        assertThat(entries).isNotEmpty().allSatisfy { entry ->
            assertThat(entry.kind).isIn("LICENSE", "NOTICE")
            assertThat(entry.source).startsWith("https://")
            val digest = MessageDigest.getInstance("SHA-256").digest(entry.text().toByteArray())
            assertThat(HexFormat.of().formatHex(digest)).describedAs(entry.file).isEqualTo(entry.sha256)
        }
        val files = File("src/main/resources/kasl/license-texts").list().orEmpty().toSet()
        assertThat(files).isEqualTo(entries.map { it.file }.toSet() + "index.tsv")
    }

    @Test
    @DisplayName("원문이 빠진 의존성 찾기: jar에 원문이 있거나 플러그인에 같은 버전의 원문이 있으면 넘기고, 나머지는 모두 알린다")
    fun missingLicenseTexts_reportsEveryJarWithoutText(
        @TempDir dir: File,
    ) {
        // Given
        fun jar(
            name: String,
            entry: String,
        ): File =
            dir.resolve(name).also { file ->
                ZipOutputStream(file.outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry(entry))
                    zip.closeEntry()
                }
            }
        val antlr = licenseTextEntries().single { it.file == "antlr4.txt" }
        val artifacts =
            mapOf(
                jar("own.jar", "META-INF/LICENSE.txt") to "org.example:own:1.0",
                jar("notice.jar", "META-INF/NOTICE") to "org.example:notice-only:1.0",
                jar("bare.jar", "org/example/A.class") to "org.example:bare:1.0",
                jar("antlr.jar", "org/antlr/A.class") to "${antlr.component}:${antlr.version}",
                jar("antlr-other.jar", "org/antlr/A.class") to "${antlr.component}:0.0.1",
            )

        // When
        val missing = missingLicenseTexts(artifacts)

        // Then
        assertThat(missing).containsExactly("${antlr.component}:0.0.1", "org.example:bare:1.0", "org.example:notice-only:1.0")
    }

    @Test
    @DisplayName("jar 루트와 licenses 폴더, META-INF 바로 아래 폴더의 원문도 찾고 클래스 파일은 넘긴다")
    fun isLicenseFile_places() {
        assertThat(
            listOf(
                "META-INF/LICENSE",
                "META-INF/NOTICE.txt",
                "META-INF/jsoup/LICENSE",
                "META-INF/licenses/com.example/lib-1.0/META-INF/LICENSE",
                "LICENSE-AspectJ.adoc",
                "licenses/LICENSE-EPL-2.0.txt",
            ),
        ).allMatch { GenerateThirdPartyNotices.isLicenseFile(it) }
        assertThat(
            listOf("META-INF/MANIFEST.MF", "org/example/LICENSE", "org/example/License.class", "License.class", "META-INF/a/b/LICENSE"),
        ).noneMatch { GenerateThirdPartyNotices.isLicenseFile(it) }
    }
}

/** 고지 문구의 문체 검사. 원문과 구성 요소 이름을 뺀 글에 쓴다. */
internal object NoticeStyle {
    private val decision = Regex("(?<![A-Za-z0-9])[A-Z]{1,2}[0-9]{1,3}(?![A-Za-z0-9-])")
    private val plain = Regex("[가-힣]다\\.")

    fun problems(text: String): List<String> =
        buildList {
            decision.findAll(text).forEach { add("결정 번호: ${it.value}") }
            if ("KASL" in text) add("KASL")
            plain.findAll(text).filterNot { it.value.startsWith("니") }.forEach { add("평서체: ${it.value}") }
        }
}
