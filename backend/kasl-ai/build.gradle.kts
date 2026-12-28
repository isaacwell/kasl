plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL AI 연계 (선택 모듈)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))

    // 구조화 출력, 도구 인자, 서명된 대화의 JSON. 공급자의 SDK는 공급자 모듈(kasl-ai-anthropic, kasl-ai-openai)에만 있다.
    implementation("tools.jackson.core:jackson-databind")
    // 구조화 출력을 작업이 정한 JSON 스키마로 검증한다.
    implementation("com.networknt:json-schema-validator")

    testImplementation(project(":kasl-test"))
}
