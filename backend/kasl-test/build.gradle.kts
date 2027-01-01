plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 테스트 지원: 계약 테스트, 테스트용 인증기, 데이터 빌더"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))
    api("org.springframework.boot:spring-boot-starter-test")
    // MockMvc와 그 자동 구성(@AutoConfigureMockMvc).
    api("org.springframework.boot:spring-boot-starter-webmvc-test")
    api("org.testcontainers:testcontainers-postgresql")
    // 테스트에서 앱을 띄워 openapi.json을 뽑는다. 테스트 의존성으로만 쓰므로 운영 jar에 들어가지 않는다.
    api("org.springdoc:springdoc-openapi-starter-webmvc-api")
    // 사이트의 경계 규칙(KaslArchitectureRules)과 그것을 켜는 SiteArchitectureTest.
    api("com.tngtech.archunit:archunit-junit5")
    // 저장본 검사(HtmlAllowlist)가 HTML을 읽는 데 쓴다.
    implementation("org.jsoup:jsoup")
    // 테스트 클래스마다 로그 출력을 복원하는 LogOutputRestorer가 구현하는 인터페이스. 실행할 때는 테스트를 시작하는 쪽(Gradle, IDE)이 제공한다.
    compileOnly("org.junit.platform:junit-platform-launcher")
    testCompileOnly("org.junit.platform:junit-platform-launcher")
    // 시작 계약 테스트가 사이트의 신고 대상에 계약 테스트가 있는지 본다(KaslContractCoverage). 신고 모듈이 없는 사이트에서는 그 부분을 읽지 않는다.
    compileOnly(project(":kasl-moderation"))
    // 비회원에게 공개하는 회원 글의 계약 테스트(MemberPublicContentContractTest)가 탈퇴와 보호자 동의의 처리를 호출한다. 회원 모듈이 없는 사이트는 읽지 않는다.
    compileOnly(project(":kasl-member"))
    // 결제대행 업체 구현의 계약 테스트(PaymentProviderContractTest). 주문·결제 모듈이 없는 사이트는 읽지 않는다.
    compileOnly(project(":kasl-commerce"))
}

// 테스트 때만 쓰는 모듈이라 의존성이 사이트의 실행 jar에 들어가지 않는다: 고지에 실을 원문이 필요 없다
tasks.checkKaslLicenseTexts {
    enabled = false
}
