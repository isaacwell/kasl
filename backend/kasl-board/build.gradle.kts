plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 기본 게시판 (선택 모듈)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))

    testImplementation(project(":kasl-test"))
}
