plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 코어: 인증, 감사 로그, 파일, 웹, 설정, 휴지통"

dependencies {
    api(platform(project(":kasl-bom")))
    api("org.jspecify:jspecify")
    // @CompileTimeConstant: SQL 조각(SqlFragment)과 상수만 받는 매개변수에 붙인다. 사이트의 Error Prone이 부르는 쪽을 검사하도록 공개 API로 둔다.
    api("com.google.errorprone:error_prone_annotations")
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.boot:spring-boot-starter-validation")
    // 웹과 보안의 기반: 경로 규칙, 보안 헤더, CSRF, 오류 응답. 사이트에는 보안 설정 클래스가 없다.
    api("org.springframework.boot:spring-boot-starter-webmvc")
    api("org.springframework.boot:spring-boot-starter-security")
    // 세션은 DB(kasl.spring_session)에 둔다. 앱 여러 개와 재시작에도 유지된다.
    api("org.springframework.boot:spring-boot-starter-session-jdbc")
    // Spring Boot의 Flyway 자동 구성(spring-boot-flyway)은 넣지 않는다. 스키마 변경은 migrate 모드에서 코어가 직접 실행한다.
    api("org.flywaydb:flyway-core")
    // 예약 작업이 앱 여러 개에서 한 번만 돌게 한다. 사이트와 선택 모듈도 @SchedulerLock을 쓴다.
    api("net.javacrumbs.shedlock:shedlock-spring")
    // 메일은 SMTP로 보낸다(AWS SES도 SMTP 접속). AWS SDK를 넣지 않는다.
    implementation("org.springframework.boot:spring-boot-starter-mail")
    // 위 스타터가 실행할 때 쓰는 구현. RCPT TO의 응답 코드로 받는 주소만의 거절을 가린다(SmtpMailSender).
    implementation("org.eclipse.angus:angus-mail")

    // 감사 로그의 detail, 내보내기 파일, 다시 적용 기록, 설정 값의 JSON.
    implementation("tools.jackson.core:jackson-databind")
    implementation("net.javacrumbs.shedlock:shedlock-provider-jdbc-template")
    // 서버 작업 결과 파일(status/<작업>.json)을 형식 정의(JSON 스키마)로 검증한다.
    implementation("com.networknt:json-schema-validator")
    // 본문 HTML을 읽는 파서. 허용 목록 규칙은 코어가 직접 구현한다.
    implementation("org.jsoup:jsoup")
    // 비밀번호 해시 Argon2id(Argon2Hashing). Spring Security의 Argon2PasswordEncoder가 이 구현을 쓴다. 회원 비밀번호와
    // 비회원 댓글 비밀번호가 함께 쓴다.
    implementation("org.bouncycastle:bcprov-jdk18on")
    // 패스키 서명 검증. Spring Security의 내장 패스키 기능은 로그인 뒤 세션 ID를 바꾸지 않고 user handle을 대조하지 않아 쓰지 않는다.
    implementation("com.webauthn4j:webauthn4j-core")
    // WebAuthn4J의 API에 붙은 null 표시(컴파일 때만 읽는다). 없으면 NullAway가 그 클래스를 읽지 못한다.
    compileOnly("org.jetbrains:annotations")

    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(project(":kasl-test"))
    // 옛 형식(OLE2) 문서의 매크로·암호 견본을 테스트가 만든다(clamdTest). 운영 코드에는 넣지 않는다
    testImplementation(libs.poi)
}

// 코어 API의 OpenAPI 명세. OpenApiExportTest가 테스트 단계에서 이 파일을 쓴다. 프론트의 타입 생성이 입력으로 쓴다.
val openApiFile = layout.buildDirectory.file("openapi/kasl-core.json")

// 실제 clamd 컨테이너에 붙는 테스트(@Tag("clamd")). 서명을 올리는 데 메모리 1GB 안팎과 수십 초가 들어
// 기본 test(build)에서는 빼고 따로 돌린다: ./gradlew :kasl-core:clamdTest
// ClamdScanner나 clamd 이미지를 바꿀 때, 그리고 릴리스 전에 돌린다. CI(.github/workflows/ci.yml)에는 아직 이 작업이 없다.
val clamdTest by tasks.registering(Test::class) {
    description = "실제 clamd 컨테이너로 ClamdScanner를 테스트합니다"
    group = "verification"
    testClassesDirs =
        sourceSets.test
            .get()
            .output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("clamd")
    }
}

// 실제 imgproxy 컨테이너에 붙는 테스트(@Tag("imaging")). 가볍고(메모리 256MB, 2초 안팎) 기본 test에도 들어 있다.
// imgproxy 이미지를 바꿀 때 이것만 빨리 돌려 보는 용도다: ./gradlew :kasl-core:imagingTest
val imagingTest by tasks.registering(Test::class) {
    description = "실제 imgproxy 컨테이너로 ImgproxyImageProcessor를 테스트합니다"
    group = "verification"
    testClassesDirs =
        sourceSets.test
            .get()
            .output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("imaging")
    }
}

tasks.test {
    useJUnitPlatform {
        excludeTags("clamd")
    }
    outputs.file(openApiFile)
    // 프론트의 붙여넣기 견본(한글, 워드, 엑셀 등의 클립보드 HTML). 정화기 테스트가 읽기만 한다.
    val pasteFixtures = rootProject.layout.projectDirectory.dir("frontend/packages/kasl/test/fixtures/paste")
    inputs.dir(pasteFixtures).withPropertyName("pasteFixtures").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.paste-fixtures", pasteFixtures.asFile.absolutePath)
    // 에디터의 실제 저장본 견본(프론트의 editor-output.test.ts가 만들고 지킨다). 복사하지 않고 같은 파일을 읽어
    // "에디터가 낸 저장본은 정화해도 그대로"를 확인한다.
    val editorFixtures = rootProject.layout.projectDirectory.dir("frontend/packages/kasl/test/fixtures/editor-output")
    inputs.dir(editorFixtures).withPropertyName("editorFixtures").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.editor-fixtures", editorFixtures.asFile.absolutePath)
    // 한국어 조사 고르기의 사례 표. 프론트의 i18n-josa.test.ts와 같은 파일을 읽어 두 쪽 규칙이 같음을 확인한다.
    val josaCases = rootProject.layout.projectDirectory.file("frontend/packages/kasl/test/fixtures/korean-josa.json")
    inputs.file(josaCases).withPropertyName("josaCases").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.josa-cases", josaCases.asFile.absolutePath)
    // 처리방침의 작성할 자리 세기의 사례 표. 프론트의 policy-fill-in.test.ts와 같은 파일을 읽는다.
    val fillInCases = rootProject.layout.projectDirectory.file("frontend/packages/kasl/test/fixtures/policy-fill-in.json")
    inputs.file(fillInCases).withPropertyName("fillInCases").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.fill-in-cases", fillInCases.asFile.absolutePath)
    // 공개 처리방침의 자동 목차 사례 표. 프론트의 policy-contents.test.ts(가짜 서버)와 같은 파일을 읽는다.
    val contentsCases = rootProject.layout.projectDirectory.file("frontend/packages/kasl/test/fixtures/policy-contents.json")
    inputs.file(contentsCases).withPropertyName("contentsCases").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.contents-cases", contentsCases.asFile.absolutePath)
    // 화면이 고르게 하는 선택지의 사례 표. 프론트의 save-choices.test.ts와 같은 파일을 읽어, 화면의 선택지가 저장되는지 본다.
    val saveChoices = rootProject.layout.projectDirectory.file("frontend/packages/kasl/test/fixtures/save-choices.json")
    inputs.file(saveChoices).withPropertyName("saveChoices").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.save-choices", saveChoices.asFile.absolutePath)
    // 관리자 화면의 토큰. 대표 색 계산(AdminTheme)이 기대는 바탕·글자 값과 같은지 본다.
    val adminTokens = rootProject.layout.projectDirectory.file("frontend/packages/kasl/styles/admin-tokens.css")
    inputs.file(adminTokens).withPropertyName("adminTokens").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.admin-tokens", adminTokens.asFile.absolutePath)
    // 배포 템플릿과 서버 도구가 앱에 주는 환경 변수의 이름이 앱의 설정에 있는지 본다.
    inputs
        .dir(rootProject.layout.projectDirectory.dir("infra/server/deploy/quadlet"))
        .withPropertyName("deployUnits")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .files(
            listOf("deploy/app.env.example", "tools/kasl-render", "tools/kasl-cmd", "tools/kasl-deploy", "restore").map {
                rootProject.layout.projectDirectory.file("infra/server/$it")
            },
        ).withPropertyName("deployEnvironment")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty(
        "kasl.openapi.output",
        openApiFile
            .get()
            .asFile.absolutePath,
    )
}
