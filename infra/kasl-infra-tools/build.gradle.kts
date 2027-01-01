plugins {
    id("dev.isaacwell.kasl.library")
}

// kasl-infra-tools: 권장 인프라의 운영자 PC 명령(ops deploy, ops push secrets, ops install server-tools, ops prepare server, ops add server, ops check site-conf)과 릴리스 확장(pgaudit DB 이미지).
// KASL과 같은 버전으로 내보낸다. 사이트 Gradle 플러그인의 installKaslDev가 kaslInfra=recommended일 때만 받는다.
// 명령은 kasl-devtools의 CommandProvider, 릴리스 확장은 ReleaseExtension으로 등록한다(META-INF/services). 프레임워크는 이 모듈에 기대지 않는다.
description = "KASL 권장 인프라 도구: 운영자 PC의 배포·비밀 값·서버 도구, 릴리스의 pgaudit DB 이미지"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-devtools"))
    // 터미널 안내의 줄 만들기(newsite.text)만 쓴다. 모든 명령이 같은 도우미를 쓰게 가장 아래 모듈에 있다
    implementation(project(":kasl-new-site"))
    // 이미지 전송의 zstd 압축(운영자 PC의 deploy). zstd 명령이 없는 PC(Windows)에서도 돌게 넣어 둔다
    implementation("com.github.luben:zstd-jni")

    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.assertj:assertj-core")
    // 모듈의 경계(kasl-devtools의 core·release 패키지와 kasl-new-site의 text 패키지에만 의존한다)를 테스트로 지킨다
    testImplementation("com.tngtech.archunit:archunit-junit5")
}

// site.conf는 새 사이트 생성기가 만든다. 검사 테스트는 그 템플릿 원본으로 만든 값을 본다
tasks.processTestResources {
    from(layout.projectDirectory.file("../../tools/kasl-new-site/src/main/site-template/deploy/site.conf.tmpl")) {
        into("dev/isaacwell/kasl/infra/site")
    }
    // ops prepare server가 채우는 원본. 값의 형식이 서버 쪽 검사와 같은지 테스트가 대조한다
    from(layout.projectDirectory.file("../server/server/user-data.sh")) {
        into("dev/isaacwell/kasl/infra/servers")
    }
}

tasks.test {
    // zstd-jni가 네이티브 라이브러리를 읽을 때의 JDK 경고를 끈다(실행 스크립트의 JVM 옵션과 같다)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// 운영자 PC의 명령이라 의존성(zstd-jni)이 사이트의 실행 jar에 들어가지 않는다: 고지에 실을 원문이 필요 없다
tasks.checkKaslLicenseTexts {
    enabled = false
}
