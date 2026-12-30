import java.nio.file.Files
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    id("dev.isaacwell.kasl.library")
}

// kasl-devtools: 개발용 명령의 Java 도구 가운데 배포하는 모듈. 리눅스·macOS·Windows에서 같게 돈다.
// 공통 부품(core), 사이트 개발 명령(site), 릴리스·이미지·정적 분석(release). 프레임워크에 속하고 모든 사이트가 받는다.
// 권장 인프라의 명령(배포, 비밀 값, 서버 도구)은 다른 모듈에 있고 명령 제공자(CommandProvider, ServiceLoader)로 붙는다.
// KASL 저장소의 검사는 kasl-repo-tools에 있다.
description = "KASL 개발 도구: 공통 부품, 사이트의 개발용 컨테이너·실제 서버 E2E, 릴리스와 이미지"

dependencies {
    api(platform(project(":kasl-bom")))
    api("org.jspecify:jspecify")
    // JSON(package.json, 작업 결과 파일, 배포 기록) 읽고 쓰기
    api("tools.jackson.core:jackson-databind")
    // 새 사이트 생성기: init(비밀 값 채우기)과 sync(KASL이 관리하는 파일)가 같은 원본과 코드를 쓴다. 실행 의존성이 없는 모듈이다
    implementation(project(":kasl-new-site"))

    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    // 패키지의 경계(core ← site, release)를 지킨다
    testImplementation("com.tngtech.archunit:archunit-junit5")
}

// 도구가 자기 KASL 버전을 안다(core.KaslVersion). 권장 인프라의 배포가 서버 도구의 버전과 비교하고, 서버 도구 번들을 만드는
// ./kasl-repo build server-tools가 번들에 적는다
val kaslVersionProperties =
    tasks.register<WriteProperties>("kaslVersionProperties") {
        description = "KASL 버전을 kasl-version.properties에 적습니다"
        destinationFile = layout.buildDirectory.file("generated/kasl-version/kasl-version.properties")
        property("version", project.version.toString())
    }
// 업그레이드 안내(kasl/upgrade/<버전>.txt)의 목록. jar 안의 리소스는 나열할 수 없어서 빌드가 적는다
val upgradeNotesDir = layout.projectDirectory.dir("src/main/resources/kasl/upgrade")
val upgradeNotesIndex =
    tasks.register("upgradeNotesIndex") {
        description = "업그레이드 안내 파일의 목록을 kasl/upgrade/index.txt에 적습니다"
        val notes = fileTree(upgradeNotesDir) { include("*.txt") }
        val index = layout.buildDirectory.file("generated/upgrade-notes/index.txt")
        inputs.files(notes)
        outputs.file(index)
        doLast {
            val versions = notes.files.map { it.name.removeSuffix(".txt") }.sorted()
            index.get().asFile.writeText(versions.joinToString("") { "$it\n" })
        }
    }

// 견본 기능: 데모 사이트의 소스를 kasl/samples/samples.zip으로 묶어 넣는다. 사이트의 ./kasl extract samples가 build/kasl-samples/에 꺼내고,
// ./kasl new feature가 유형의 견본을 복사해 이름을 바꾼다. 도구와 같은 jar라 견본이 사이트의 KASL 버전과 맞는다.
// 빌드 산출물, 잠금 파일, 생성한 API 타입(크고 사이트에서 다시 만든다), 스킬 사본(사이트에는 KASL이 관리하는 파일이 있다)은 넣지 않는다.
// 항목은 이름 순, 시각은 고정이라 같은 원본이면 같은 바이트가 나온다.
abstract class PackSamples : DefaultTask() {
    @get:Internal
    abstract val source: DirectoryProperty

    @get:Input
    abstract val includes: ListProperty<String>

    @get:Input
    abstract val excludes: ListProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val files: FileTree
        get() {
            // 아래 블록 안에서는 includes·excludes가 PatternFilterable의 것을 가리키므로 먼저 꺼내 둔다
            val included = includes.get()
            val excluded = excludes.get()
            return source.asFileTree.matching {
                include(included)
                exclude(excluded)
            }
        }

    @get:OutputFile
    abstract val zip: RegularFileProperty

    @TaskAction
    fun pack() {
        val names = sortedMapOf<String, File>()
        files.visit { if (!isDirectory) names[relativePath.pathString] = file }
        val out = zip.get().asFile
        out.parentFile.mkdirs()
        ZipOutputStream(out.outputStream()).use { zipOut ->
            for ((name, file) in names) {
                val entry = ZipEntry(name)
                // 시간대를 타지 않게 현지 시각으로 준다: time에 준 순간은 빌드하는 PC의 시간대로 바뀌어 적힌다
                entry.timeLocal = LocalDateTime.of(1980, 2, 1, 0, 0)
                zipOut.putNextEntry(entry)
                Files.copy(file.toPath(), zipOut)
                zipOut.closeEntry()
            }
        }
    }
}

val packSamples =
    tasks.register<PackSamples>("packSamples") {
        description = "데모 사이트의 견본 소스를 kasl/samples/samples.zip으로 묶습니다"
        source = layout.projectDirectory.dir("../../examples/demo-site")
        includes =
            listOf(
                "backend/build.gradle.kts",
                "backend/gradle.properties",
                "backend/src/**",
                "frontend/src/**",
                "frontend/test/**",
                "frontend/e2e/**",
                "frontend/*.ts",
                "frontend/*.js",
                "frontend/*.json",
            )
        excludes =
            listOf(
                "**/node_modules/**",
                "**/build/**",
                "**/dist/**",
                "**/test-results/**",
                "**/playwright-report/**",
                "frontend/src/generated/site-api.ts",
            )
        zip = layout.buildDirectory.file("generated/samples/samples.zip")
    }

tasks.processResources {
    from(packSamples.flatMap { it.zip }) {
        into("kasl/samples")
    }
    from(kaslVersionProperties) {
        into("dev/isaacwell/kasl/devtools")
    }
    from(upgradeNotesIndex) {
        into("kasl/upgrade")
    }
}
