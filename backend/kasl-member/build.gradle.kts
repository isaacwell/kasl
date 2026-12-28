plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 회원 (선택 모듈)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))
    // 신고·임시조치·불법촬영물 기능. 회원 글의 신고 접수와 신고한 회원의 기록에 쓴다
    api(project(":kasl-moderation"))

    // 공개 접미사 목록(PSL)으로 등록 도메인(eTLD+1)을 구한다: 회원 업로드의 media 도메인 검사.
    implementation("com.google.guava:guava")

    testImplementation(project(":kasl-test"))
}
