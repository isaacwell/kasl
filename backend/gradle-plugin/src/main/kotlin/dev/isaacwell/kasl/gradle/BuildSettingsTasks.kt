package dev.isaacwell.kasl.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

/**
 * yaml에서 만든 프론트 빌드 설정을 프론트의 `src/generated/build-settings.ts`에 쓴다.
 * 내용이 이미 같으면 파일을 건드리지 않는다(수정 시각이 바뀌면 켜 둔 Vite가 다시 읽는다). 다시 썼으면 Gradle 출력에 알린다:
 * 커밋하는 파일이라 `./kasl build`가 끝에 다시 알리고, 커밋에서 빠지면 `./kasl check all`(CI)이 실패한다.
 */
@DisableCachingByDefault(because = "파일 하나를 옮겨 쓰는 작업입니다")
abstract class GenerateBuildSettings : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:OutputFile
    abstract val target: RegularFileProperty

    /** 알림에 적을 경로의 기준(사이트 저장소의 루트). */
    @get:Internal
    abstract val displayRoot: DirectoryProperty

    @TaskAction
    fun generate() {
        val content = source.get().asFile.readText()
        val file = target.get().asFile
        if (file.exists() && file.readText() == content) {
            return
        }
        file.parentFile.mkdirs()
        file.writeText(content)
        logger.lifecycle("다시 만들었습니다: ${displayPath(file, displayRoot.get().asFile)}")
    }
}

/** 알림에 적는 경로: 기준 폴더 아래면 `/`로 이은 상대 경로, 아니면 절대 경로. */
internal fun displayPath(
    file: File,
    root: File,
): String {
    val relative = file.absoluteFile.relativeToOrNull(root.absoluteFile)
    return if (relative == null || relative.path.startsWith("..")) file.absolutePath else relative.invariantSeparatorsPath
}
