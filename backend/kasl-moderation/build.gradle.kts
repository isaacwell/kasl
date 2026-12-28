plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 신고·임시조치·불법촬영물 (선택 모듈)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))

    testImplementation(project(":kasl-test"))
}
