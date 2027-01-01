// 데모 사이트의 백엔드: 기능 유형별 견본(example-post, example-ordered, example-page), 첫 화면·문의하기, 기본 게시판, 회원, 댓글, AI 연계.
// 빌드 파일은 템플릿으로 만든 사이트와 같은 모양이다(tools/kasl-new-site/src/main/site-template/backend/build.gradle.kts). kasl-bom, 코어, 테스트 지원은
// 사이트용 플러그인이 넣는다. KASL 저장소 안에서는 플러그인이 같은 빌드의 프로젝트로 바꿔 쓴다.
plugins {
    id("dev.isaacwell.kasl")
}

description = "KASL 데모 사이트의 백엔드 (기능 유형별 견본)"

kasl {
    // 데모의 프론트(../frontend)는 KASL 저장소의 npm workspace에 들어 있어 npm이 따로 빌드한다.
    // 여기서는 빌드하지 않고, 이미 만든 dist/가 있으면 jar에 넣기만 한다.
    frontendBuild = false
}

dependencies {
    // 선택 모듈: 기본 게시판. 의존성에 넣으면 메뉴, API, 첫 HTML, 스키마 변경(db/kasl-board)이 함께 켜진다.
    implementation("dev.isaacwell.kasl:kasl-board")
    // 선택 모듈: 회원. 의존성에 넣으면 /api/member/**, 회원 관리 메뉴, 스키마 변경(db/kasl-member)이 함께 켜진다.
    implementation("dev.isaacwell.kasl:kasl-member")
    // 선택 모듈: 댓글. 견본 게시물과 기본 게시판(게시판마다 켠다)에 댓글을 붙인다. 회원 모듈이 있으면 회원 댓글과 답글 알림도 켜진다.
    // 신고 모듈(kasl-moderation)은 회원·댓글 모듈이 데려온다.
    implementation("dev.isaacwell.kasl:kasl-comment")
    // 선택 모듈: AI 연계. 의존성에 넣어도 kasl.ai.enabled를 켜기 전에는 공급자를 부르지 않는다.
    implementation("dev.isaacwell.kasl:kasl-ai")
    // 선택 모듈: 주문·결제. 데모는 판매하는 사이트로 실행할 때(프로필 selling)만 활성화한다(application.yaml의 spring.autoconfigure.exclude).
    implementation("dev.isaacwell.kasl:kasl-commerce")
    // 모의 결제. 개발용 실행 jar(bootDevJar)와 테스트에만 포함되고 배포하는 실행 jar(bootJar)에는 포함되지 않는다
    testAndDevelopmentOnly("dev.isaacwell.kasl:kasl-commerce-mock")
}
