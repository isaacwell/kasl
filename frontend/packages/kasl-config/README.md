# @isaacwell/kasl-config

KASL로 만든 사이트의 프론트가 함께 쓰는 설정입니다. KASL은 국내 기업·기관·단체의 웹사이트를 만들기 위한 Spring Boot + React 코어입니다.

> **지금은 0.1.0이고, 실제 사이트 개발에 써 보기 위한 사전 릴리스입니다. 1.0.0 전에는 운영하는 사이트에 쓰지 마세요.** 버전 사이에 호환성이 깨질 수 있습니다. 자세한 것은 KASL 저장소의 README(`https://github.com/isaacwell/kasl`)에 있습니다.

## 들어 있는 것

| 가져오는 경로                               | 내용                                                                              |
| ------------------------------------------- | --------------------------------------------------------------------------------- |
| `@isaacwell/kasl-config/eslint`             | ESLint 설정(접근성 규칙, React hooks, KASL 내부 경로를 가져오지 못하게 하는 규칙) |
| `@isaacwell/kasl-config/prettier`           | Prettier 설정(Tailwind 클래스 정렬 포함)                                          |
| `@isaacwell/kasl-config/stylelint`          | stylelint 설정                                                                    |
| `@isaacwell/kasl-config/tsconfig.base.json` | TypeScript 기본 설정                                                              |
| `@isaacwell/kasl-config/vitest`             | Vitest 설정                                                                       |
| `@isaacwell/kasl-config/playwright`         | 실제 서버 E2E의 Playwright 설정                                                   |
| `kasl-gen-api` (명령)                       | 백엔드의 API 명세로 TypeScript 타입을 만듭니다                                    |

## 사용법

KASL의 새 사이트 생성기가 만든 사이트에는 이 설정이 이미 연결되어 있습니다. `@isaacwell/kasl`과 같은 버전을 씁니다. 사이트를 만드는 법은 KASL 저장소의 `docs/site-guide/`에 있습니다.

## 라이선스

Apache License 2.0. [LICENSE](LICENSE)를 봅니다.
