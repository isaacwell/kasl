pluginManagement {
    // kasl Gradle 플러그인은 이 저장소 안에서 포함 빌드로 쓴다. 사이트는 배포된 플러그인을 쓴다.
    includeBuild("backend/gradle-plugin")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "kasl"

listOf("kasl-bom", "kasl-core", "kasl-board", "kasl-moderation", "kasl-member", "kasl-comment", "kasl-commerce", "kasl-commerce-mock", "kasl-ai", "kasl-ai-anthropic", "kasl-ai-openai", "kasl-test").forEach { name ->
    include(name)
    project(":$name").projectDir = file("backend/$name")
}

// 데모 사이트의 견본 기능(백엔드)
include("demo-site")
project(":demo-site").projectDir = file("examples/demo-site/backend")

// 개발용 명령(Java). kasl-devtools는 사이트에 내보내는 부분(공통 부품, 사이트 개발 명령, 릴리스)이고,
// kasl-repo-tools는 이 저장소에서만 쓰는 명령과 검사다(내보내지 않는다). 루트의 실행 스크립트 kasl-repo가 kasl-repo-tools를 installDist로 설치해 부른다.
// kasl-new-site는 새 사이트를 만드는 의존성 없는 실행 jar다. kasl-devtools의 init·sync가 같은 템플릿 원본과 코드를 쓴다.
listOf("kasl-devtools", "kasl-new-site", "kasl-repo-tools").forEach { name ->
    include(name)
    project(":$name").projectDir = file("tools/$name")
}

// 권장 인프라: 서버 구성의 참고 구현. 프레임워크는 여기에 의존하지 않고, 사이트가 kaslInfra=recommended일 때만 받는다.
// kasl-infra-tools는 운영자 PC 명령(ops …)과 릴리스의 pgaudit DB 이미지다. kasl-devtools에 의존한다.
// kasl-infra-server는 코드가 없는 모듈로, 서버 도구 번들(tar.gz, 원본 infra/server)을 같은 버전의 산출물로 내보낸다.
listOf("kasl-infra-tools", "kasl-infra-server").forEach { name ->
    include(name)
    project(":$name").projectDir = file("infra/$name")
}
