plugins {
    `java-platform`
    `maven-publish`
}

description = "KASL BOM: KASL 모듈과 함께 쓰는 라이브러리의 버전"

// kasl-bom: Spring Boot BOM을 포함하고 kasl 모듈과 추가 라이브러리의 버전을 고정한다.
javaPlatform {
    allowDependencies()
}

dependencies {
    api(platform(libs.spring.boot.dependencies))

    constraints {
        api(project(":kasl-core"))
        api(project(":kasl-board"))
        api(project(":kasl-moderation"))
        api(project(":kasl-member"))
        api(project(":kasl-comment"))
        api(project(":kasl-commerce"))
        api(project(":kasl-commerce-mock"))
        api(project(":kasl-ai"))
        api(project(":kasl-ai-anthropic"))
        api(project(":kasl-ai-openai"))
        api(project(":kasl-test"))
        api(project(":kasl-devtools"))
        api(project(":kasl-new-site"))
        // 권장 인프라의 도구. 같은 버전으로 내보낸다. 사이트는 kaslInfra=recommended일 때만 받는다
        api(project(":kasl-infra-tools"))
        api(libs.shedlock.spring)
        api(libs.shedlock.jdbc)
        api(libs.webauthn4j.core)
        api(libs.jetbrains.annotations)
        api(libs.errorprone.annotations)
        api(libs.archunit.junit5)
        api(libs.springdoc.webmvc.api)
        api(libs.json.schema.validator)
        api(libs.jsoup)
        api(libs.bouncycastle.provider)
        api(libs.guava)
        api(libs.anthropic.java)
        api(libs.openai.java)
        api(libs.zstd.jni)
    }
}

// POM 정보와 서명(키가 환경에 있을 때만)
apply(from = rootProject.file("gradle/kasl-publishing.gradle.kts"))

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["javaPlatform"])
        }
    }
    repositories {
        maven {
            name = "local"
            url = uri(rootProject.layout.buildDirectory.dir("repo"))
        }
    }
}
