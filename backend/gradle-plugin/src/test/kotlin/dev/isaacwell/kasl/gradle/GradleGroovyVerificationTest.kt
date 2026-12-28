package dev.isaacwell.kasl.gradle

import groovy.lang.GroovySystem
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * STS·IntelliJ는 저장소를 가져올 때 Gradle에 든 Groovy의 소스를 찾으며 그 버전의 groovy-bom도 받는다. 빌드는 그 버전을 받지 않아 검증 파일을
 * 다시 만들어도 들어오지 않으므로, Gradle을 올려 Groovy 버전이 바뀌면 IDE를 열기 전에 여기서 알린다.
 */
class GradleGroovyVerificationTest {
    @Test
    @DisplayName("두 검증 파일에 Gradle에 든 Groovy 버전의 groovy-bom 체크섬이 있다")
    fun verificationMetadata_gradleGroovyBom_hasChecksums() {
        // Given: 이 테스트는 backend/gradle-plugin에서 돈다
        val version = GroovySystem.getVersion()
        val files = listOf("../../gradle/verification-metadata.xml", "gradle/verification-metadata.xml")

        for (file in files) {
            // When
            val artifacts = checkedArtifacts(File(file), "org.apache.groovy", "groovy-bom", version)

            // Then
            assertThat(artifacts)
                .`as`(
                    "%s에 org.apache.groovy:groovy-bom:%s의 sha256을 넣으세요. IDE가 저장소를 가져올 때 받는 파일입니다. " +
                        "https://repo1.maven.org/maven2/org/apache/groovy/groovy-bom/%s/ 에서 파일을 받아 낸 sha256이 " +
                        "같은 곳의 .sha256과 같은지 대조한 뒤 넣습니다",
                    File(file).canonicalPath,
                    version,
                    version,
                ).contains("groovy-bom-$version.module", "groovy-bom-$version.pom")
        }
    }

    /** 검증 파일에서 그 구성 요소의 산출물 가운데 sha256이 적힌 것의 이름. */
    private fun checkedArtifacts(
        file: File,
        group: String,
        name: String,
        version: String,
    ): List<String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        return factory
            .newDocumentBuilder()
            .parse(file)
            .getElementsByTagName("component")
            .elements()
            .filter { it.getAttribute("group") == group && it.getAttribute("name") == name && it.getAttribute("version") == version }
            .flatMap { it.getElementsByTagName("artifact").elements() }
            .filter { it.getElementsByTagName("sha256").length > 0 }
            .map { it.getAttribute("name") }
    }

    private fun NodeList.elements(): List<Element> = (0 until length).map { item(it) as Element }
}
