plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 모의 결제 (선택 모듈 kasl-commerce의 개발·테스트용 결제대행 구현. 운영 환경에서는 사용할 수 없음)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-commerce"))

    testImplementation(project(":kasl-test"))
    testImplementation(project(":kasl-member"))
}
