plugins {
    id("dev.isaacwell.kasl.library")
}

description = "KASL 댓글 (선택 모듈)"

dependencies {
    api(platform(project(":kasl-bom")))
    api(project(":kasl-core"))
    // 신고·임시조치·불법촬영물 기능. 댓글을 종류 comment로 등록한다
    api(project(":kasl-moderation"))

    // 회원 모듈·기본 게시판이 함께 있을 때만 켜지는 연결(@ConditionalOnClass). 사이트가 넣지 않으면 클래스패스에 없다.
    compileOnly(project(":kasl-member"))
    compileOnly(project(":kasl-board"))

    testImplementation(project(":kasl-test"))
    testImplementation(project(":kasl-member"))
    testImplementation(project(":kasl-board"))
}

// 코어 OpenAPI처럼 댓글 API의 명세를 테스트 단계에서 쓴다(CommentOpenApiExportTest). 프론트의 타입 생성이 입력으로 쓴다.
// 링크 찾기의 테스트 표는 프론트와 같은 파일을 읽는다(같은 입력, 같은 결과).
tasks.test {
    outputs.file(layout.buildDirectory.file("openapi/kasl-comment.json"))
    val linkFixtures = rootProject.layout.projectDirectory.file("frontend/packages/kasl/test/fixtures/comment-links.json")
    inputs.file(linkFixtures).withPropertyName("commentLinkFixtures").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("kasl.comment-link-fixtures", linkFixtures.asFile.absolutePath)
}
