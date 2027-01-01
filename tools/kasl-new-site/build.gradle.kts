import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    id("dev.isaacwell.kasl.library")
}

// kasl-new-site: 새 사이트 템플릿을 만드는 생성기. 다른 KASL 모듈처럼 같은 버전으로 내보내고, 실행 jar 하나로 돈다:
//   java -jar kasl-new-site-<버전>.jar <폴더> [--set 이름=값 …] [--answers <파일>] [--yes] [--kasl-repo <폴더>] [--npm-dir <폴더>] [--no-git]
// jar 하나만 받아 돌리므로 실행 의존성을 두지 않는다. 생성 핵심(SiteRequest → 파일 목록)은 입출력과 떼어 두어 웹 생성기도 같은 코드를 쓴다.
// kasl-devtools가 이 모듈에 의존한다: site init(비밀 값 만들기)과 upgrade(KASL이 관리하는 파일)가 같은 원본과 코드를 쓴다.
description = "KASL 새 사이트 생성기(의존성 없는 실행 jar)"

dependencies {
    // @NullMarked/@Nullable은 실행할 때 없어도 되는 애너테이션이라 컴파일에만 쓴다(실행 의존성을 두지 않는다)
    compileOnly(platform(project(":kasl-bom")))
    compileOnly("org.jspecify:jspecify")
    testCompileOnly(platform(project(":kasl-bom")))
    testCompileOnly("org.jspecify:jspecify")

    testImplementation(platform(project(":kasl-bom")))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
}

// 템플릿 원본의 문구 사전(messages/ 아래 .properties)도 문구 사전 검사에 넣는다. 만든 사이트에서는 사이트의 빌드가 다시 본다
tasks.named<dev.isaacwell.kasl.gradle.CheckKaslMessages>("checkKaslMessages") {
    messageFiles.from(fileTree("src/main/site-template") { include("backend/" + dev.isaacwell.kasl.gradle.CheckKaslMessages.PATTERN) })
}

// 템플릿 원본(src/main/site-template)과 KASL 문서의 사본(docs/recipes, docs/site-guide → .claude/kasl/docs/)을 zip 하나로
// jar에 넣는다. 문서의 링크는 생성기(ManagedDocs)가 읽을 때 사본에 맞게 바꾼다.
// Gradle의 복사는 .gitignore·.gitattributes를 기본으로 빼므로(Ant 기본 제외) 직접 묶는다.
// 같은 원본이면 같은 바이트가 나오게 항목은 이름 순으로 넣고 시각은 고정한다.
abstract class PackSiteTemplate : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty

    /** KASL 저장소의 docs/ 폴더. sections의 폴더만 읽는다 */
    @get:Internal
    abstract val docs: DirectoryProperty

    @get:Input
    abstract val sections: ListProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val docFiles: FileCollection
        get() = docs.asFileTree.matching { sections.get().forEach { include("$it/**") } }

    @get:OutputFile
    abstract val zip: RegularFileProperty

    @TaskAction
    fun pack() {
        val entries = sortedMapOf<String, Path>()

        fun walk(
            root: Path,
            prefix: String,
        ) {
            Files.walk(root).use { stream ->
                stream.filter { Files.isRegularFile(it) }.forEach {
                    entries[prefix + root.relativize(it).toString().replace('\\', '/')] = it
                }
            }
        }
        walk(source.get().asFile.toPath(), "")
        val docsRoot = docs.get().asFile.toPath()
        for (section in sections.get()) {
            // ManagedDocs.PREFIX와 같다
            walk(docsRoot.resolve(section), ".claude/kasl/docs/$section/")
        }
        val out = zip.get().asFile
        out.parentFile.mkdirs()
        ZipOutputStream(out.outputStream()).use { zipOut ->
            for ((name, file) in entries) {
                val entry = ZipEntry(name)
                // 시간대를 타지 않게 현지 시각으로 준다: time에 준 순간은 빌드하는 PC의 시간대로 바뀌어 적힌다
                entry.timeLocal = LocalDateTime.of(1980, 2, 1, 0, 0)
                zipOut.putNextEntry(entry)
                Files.copy(file, zipOut)
                zipOut.closeEntry()
            }
        }
    }
}

val packSiteTemplate =
    tasks.register<PackSiteTemplate>("packSiteTemplate") {
        description = "사이트 템플릿 원본과 KASL 문서의 사본을 kasl/new-site/template.zip으로 묶습니다"
        source = layout.projectDirectory.dir("src/main/site-template")
        docs = layout.projectDirectory.dir("../../docs")
        // ManagedDocs.SECTIONS와 같다 (ManagedDocsTest가 본다)
        sections = listOf("recipes", "site-guide")
        zip = layout.buildDirectory.file("generated/site-template/template.zip")
    }

// 생성기가 읽을 자기 KASL 버전(만드는 사이트의 kaslVersion). kasl-devtools의 kasl-version.properties와 같은 값이다
val kaslVersionProperties =
    tasks.register<WriteProperties>("kaslVersionProperties") {
        description = "KASL 버전을 kasl-new-site-version.properties에 적습니다"
        destinationFile = layout.buildDirectory.file("generated/kasl-version/kasl-new-site-version.properties")
        property("version", project.version.toString())
    }

tasks.processResources {
    from(packSiteTemplate.flatMap { it.zip }) {
        into("kasl/new-site")
    }
    from(kaslVersionProperties) {
        into("dev/isaacwell/kasl/newsite")
    }
}

tasks.jar {
    manifest {
        attributes("Main-Class" to "dev.isaacwell.kasl.newsite.NewSiteCli")
    }
}
