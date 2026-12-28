package dev.isaacwell.kasl.gradle

import org.gradle.api.Project
import java.io.File

/**
 * 플러그인 안에 든 Eclipse 포매터 프로필을 빌드 폴더에 꺼내 준다.
 * 사이트 저장소가 프로필 파일을 따로 갖지 않아도 코어와 같은 포맷이 적용된다.
 * IDE(STS)에는 이 파일을 가져와 쓴다.
 */
object KaslFormatter {
    private const val RESOURCE = "/kasl/eclipse-formatter.xml"

    fun profile(project: Project): File {
        val target = project.rootProject.layout.buildDirectory.file("kasl/eclipse-formatter.xml").get().asFile
        val content =
            requireNotNull(KaslFormatter::class.java.getResourceAsStream(RESOURCE)) { "포매터 프로필이 없습니다: $RESOURCE" }
                .use { it.readBytes() }
        if (!target.exists() || !target.readBytes().contentEquals(content)) {
            target.parentFile.mkdirs()
            target.writeBytes(content)
        }
        return target
    }
}
