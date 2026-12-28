// 사이트의 백엔드. 아래는 모두 플러그인이 하므로 여기에 적지 않는다: 공통 규칙(Java toolchain, 포맷, Error Prone + NullAway, 의존성 잠금),
// 의존성(kasl-bom, 코어 kasl-core, 테스트 지원 kasl-test), 실행 jar, OpenAPI 명세 추출, 프론트용 사이트 설정 파일, 프론트 산출물 포함.
plugins {
    id("dev.isaacwell.kasl")
}

group = providers.gradleProperty("group").get()
version = providers.gradleProperty("version").get()

dependencies {
    // 선택 모듈은 여기에 더한다. 버전은 kasl-bom이 정한다.
    // implementation("dev.isaacwell.kasl:kasl-board")
    // implementation("dev.isaacwell.kasl:kasl-member")
    // 댓글 모듈. 기능마다 CommentTarget 빈으로 켠다(.claude/kasl/docs/recipes/post.md "댓글"). 회원 모듈이 없으면 비회원 댓글만 받는다
    // implementation("dev.isaacwell.kasl:kasl-comment")
    // 회원·댓글 모듈을 넣으면 신고 모듈(kasl-moderation)도 함께 들어온다: frontend/src/site.ts의 modules에 moderation()을 함께 넣는다
    // implementation("dev.isaacwell.kasl:kasl-ai")
    // AI 모듈을 켜는 사이트는 쓰는 공급자의 모듈 하나만 더한다. application.yaml의 kasl.ai.provider와 같아야 한다(다르면 앱이 시작하지 않는다).
    // 권장 인프라를 쓰면 deploy/site.conf의 AI_PROVIDER도 같게 적는다
    // implementation("dev.isaacwell.kasl:kasl-ai-anthropic")
    // implementation("dev.isaacwell.kasl:kasl-ai-openai")
}
