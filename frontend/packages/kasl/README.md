# @isaacwell/kasl

KASL의 프론트엔드 코어입니다. KASL은 국내 기업·기관·단체의 웹사이트를 만들기 위한 Spring Boot + React 코어이고, 이 패키지는 그 화면 쪽입니다.

> **지금은 0.1.0이고, 실제 사이트 개발에 써 보기 위한 사전 릴리스입니다. 1.0.0 전에는 운영하는 사이트에 쓰지 마세요.** 버전 사이에 호환성이 깨질 수 있습니다. 자세한 것은 KASL 저장소의 README(`https://github.com/isaacwell/kasl`)에 있습니다.

## 들어 있는 것

| 가져오는 경로                                                       | 내용                                                            |
| ------------------------------------------------------------------- | --------------------------------------------------------------- |
| `@isaacwell/kasl/api`                                               | 코어 API 클라이언트와 타입                                      |
| `@isaacwell/kasl/headless`                                          | 스타일 없는 동작 부품(접근성 동작을 갖춘 대화상자, 메뉴, 탭 등) |
| `@isaacwell/kasl/ui`, `@isaacwell/kasl/site-ui`                     | 기본 UI 부품                                                    |
| `@isaacwell/kasl/site`, `@isaacwell/kasl/site/admin`                | 기본 화면 레이아웃과 사이트 연결                                |
| `@isaacwell/kasl/admin`                                             | 관리자 화면                                                     |
| `@isaacwell/kasl/board`, `member`, `comment`, `moderation`, `ai` 등 | 선택 모듈의 화면(백엔드에 그 모듈을 넣은 사이트만 씁니다)       |
| `@isaacwell/kasl/vite`, `@isaacwell/kasl/prerender`                 | Vite 플러그인, 첫 HTML 만들기                                   |
| `@isaacwell/kasl/testing`, `testing/e2e-real`, `testing/axe`        | 사이트 테스트를 위한 도우미(테스트 묶음, E2E, axe 검사)         |

전체 목록은 `package.json`의 `exports`에 있습니다.

## 사용법

이 패키지는 KASL의 새 사이트 생성기가 만든 사이트에서 쓰는 것을 전제로 합니다. 백엔드(KASL의 Gradle 모듈)와 같은 버전을 써야 하고, 생성기가 버전을 맞춰 넣습니다. 사이트를 만드는 법은 KASL 저장소의 `docs/site-guide/`에, 기능을 더하는 법은 `docs/recipes/`에 있습니다.

필요한 것: Node.js 22.12 이상(KASL은 24 LTS로 개발합니다), React 19.

## 라이선스

Apache License 2.0. [LICENSE](LICENSE)를 봅니다.
