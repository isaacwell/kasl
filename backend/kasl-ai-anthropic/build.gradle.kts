plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL AI 공급자: Anthropic(Claude) (선택 모듈 kasl-ai의 공급자 구현)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-ai"))

    // 공급자의 공식 Java SDK. 사이트 코드는 이 SDK를 직접 쓰지 않는다(ArchUnit).
    implementation(libs.anthropic.java)

    testImplementation(project(":kasl-test"))
}
