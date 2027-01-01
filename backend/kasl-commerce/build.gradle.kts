plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 주문·결제 (선택 모듈)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))

    // 회원의 주문과 내 주문 화면의 연결(@ConditionalOnClass). 사이트가 의존성에 추가하지 않으면 클래스패스에 없다.
    compileOnly(project(":kasl-member"))

    testImplementation(project(":kasl-test"))
    testImplementation(project(":kasl-member"))
}

// 주문·결제 API의 명세를 테스트 단계에서 내보낸다(CommerceOpenApiExportTest). 프론트의 타입 생성이 입력으로 사용한다.
tasks.test {
    outputs.file(layout.buildDirectory.file("openapi/kasl-commerce.json"))
}
