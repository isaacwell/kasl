# 사이트 테스트

사이트에서 무엇을 언제 돌리는지, 테스트마다 무엇을 보는지 적습니다. 명령만 한눈에 보려면 [commands.md](commands.md)를, 기능을 만든 뒤의 검사 순서는 [checks.md](../recipes/checks.md)를 봅니다.

## 검사 시점

| 언제 | 명령 | 보는 것 |
| --- | --- | --- |
| 고치는 중 | `./kasl test unit [backend\|frontend]` | 백엔드·프론트의 단위·통합 테스트만 |
| 커밋 전 | `./kasl format` → `./kasl build` | 포맷·린트·컴파일·테스트(계약 테스트 포함), 프론트 빌드와 그 검사, 실행 jar. 바뀐 생성 파일을 알립니다 |
| 화면이나 공개 주소를 바꾼 뒤 | `./kasl test e2e` | 사이트를 실제로 띄워 브라우저로 흐름을 끝까지 봅니다 |
| push 전, PR 전 | `./kasl check all` | 사이트 CI와 같은 검사 모두: 빌드(커밋된 생성 파일 비교 포함), 비밀 값 유출, 정적 분석, 이미지 |
| push 뒤 | 사이트 CI(`kaslCi`가 고른 곳: `github`면 `.github/workflows/ci.yml`, `forgejo`면 `.forgejo/workflows/ci.yml`) | 빌드와 테스트, 정적 분석. `main` 브랜치에서는 이미지 빌드와 취약점 검사도 합니다. `github`는 `main` push와 pull request에서, `forgejo`는 모든 push와 pull request에서 돕니다. `none`이면 KASL이 만든 CI가 없어, 직접 둔 CI가 없다면 push 전의 `./kasl check all`이 유일한 검사입니다 |
| 릴리스 태그 전 | `./kasl test e2e`, `./kasl check all --strict` | 위와 같고, 도구를 받지 못해 건너뛴 검사도 실패로 봅니다([release-deploy.md](release-deploy.md) 1단계) |
| 화면을 바꾼 브랜치를 합치기 전, 사이트를 열기 전 | `a11y-review` 스킬 → 사람이 보조기기로 판정 | 접근성(아래 "접근성 점검") |

Windows PowerShell에서는 `./kasl` 대신 `.\kasl.cmd`를 씁니다.

## 단위·통합 테스트

```
./kasl test unit              # 백엔드와 프론트
./kasl test unit backend      # 백엔드만(뒤의 인자는 Gradle에 넘긴다)
./kasl test unit frontend     # 프론트만
```

- 백엔드는 JUnit 5와 AssertJ입니다. 통합 테스트는 `kasl-test`가 Testcontainers로 띄우는 실제 PostgreSQL 18을 씁니다. 그래서 루트 없는 Podman 소켓이 있어야 합니다(리눅스는 빌드가 `DOCKER_HOST`를 잡습니다). DB 목과 H2는 쓰지 않고, 목은 외부 서비스 경계(메일 발송, 캐시 퍼지, 이미지 처리)에서만 씁니다.
- 테스트는 로그인을 우회하지 않습니다. 관리자 API는 권한을 준 계정으로 실제 로그인해 부릅니다(`AdminTestClient.loginWith("notice:VIEW")`). 시간은 기다리지 않고 `MutableClock`으로 옮깁니다.
- 개인정보를 흉내 낸 값을 넣는 테스트는 `LogLeakMarkers.register(값)`으로 알립니다. 그 값이 테스트 출력에 나오면 빌드가 실패합니다.
- 프론트는 Vitest입니다. `frontend/test/kasl.test.ts`의 `kaslSuites()`가 KASL 기본 테스트(사이트를 한 번 빌드해 빌드 결과와 공개 앱, `server` 라우트와 백엔드 주소 패턴의 대조)를 돌립니다.
- 테스트 문체(이름, `@Nested`, Given·When·Then)는 [레시피](../recipes/README.md) "테스트"를 따릅니다.

## 계약 테스트

표준 동작은 사이트가 테스트를 쓰지 않아도 KASL의 계약 테스트가 봅니다.

- **기능마다**: 기능의 테스트가 유형의 계약을 상속하고 주소와 요청 모양만 알려 줍니다. 게시물형은 `PublishableContractTest`, 정렬 목록형은 `OrderedContractTest`, 단일 페이지형은 `SinglePageContractTest`입니다. `./kasl new feature`가 견본의 테스트를 함께 복사합니다. 게시물형 기능이 계약을 상속하지 않으면 경계 규칙 테스트가 실패합니다.
- **사이트 전체에 한 번**: 앱 시작(`startup`), 경계 규칙(`architecture`), API 명세 내보내기(`openapi`), 관리자 API의 401·403(`permissions`), 개인정보 열람 기록(`personal-data`) 다섯 개는 빌드가 만들어 더합니다. `./kasl test unit backend`가 "KASL 계약 테스트 N개를 더함"을 알립니다. 빼거나 바꾸는 법은 [레시피](../recipes/README.md) "테스트"에 있습니다.
- 기능 고유의 규칙만 따로 테스트합니다. 계약 테스트를 지우거나 끄지 않습니다.

## 실제 서버 E2E

```
./kasl test e2e                              # 실행 → Chromium·Firefox로 확인 → 중지(실패해도 중지)
./kasl test e2e -- --project=webkit          # 기본 두 엔진에 WebKit을 더한다
./kasl test e2e -- site.spec.ts              # 파일 하나만(이름으로 거른다)
```

- 개발용 컨테이너(PostgreSQL 18, imgproxy, 이메일 수신 mailpit), 프론트 산출물을 넣은 실행 jar, 스키마 변경, 앱을 차례로 띄우고, 서버 명령으로 첫 관리자의 설정 링크를 받아 Playwright를 돌립니다. 매번 빈 DB로 시작합니다. `start`·`dev`의 컨테이너·데이터와는 따로입니다.
- 브라우저는 이 PC에 설치하지 않고 Playwright 공식 컨테이너 안에서 돕니다(처음 돌 때 이미지를 받습니다. 미리 받으려면 `./kasl pull images browsers`).
- 테스트는 `frontend/e2e/real/`에 있습니다. 새 사이트에는 첫 관리자 등록(`first-admin.setup.ts`), 첫 화면, 관리자 로그인, 팝업존 화면, 화면 몇 곳의 axe 접근성 검사가 들어 있습니다. 기능을 더하면 그 흐름을 `e2e/real/<기능>.spec.ts`로 더합니다. 본보기는 `./kasl extract samples`로 꺼낸 데모의 `build/kasl-samples/frontend/e2e/real/`입니다.
- 인증을 우회하지 않습니다: 첫 관리자는 설정 링크와 Playwright의 가상 인증기로 패스키를 등록하고, 다른 테스트는 그 패스키로 실제로 로그인합니다.
- 다시 시도하지 않습니다(`retries: 0`). 한 번이라도 실패하면 실패입니다.
- 모든 테스트는 CSP 위반, 잡히지 않은 예외, 5xx 응답이 없어야 끝납니다. 끝나면 앱 기록에 E2E가 알린 값(`registerLogLeakMarker(값)`)이나 개인정보·비밀 값의 모양이 나왔는지 보고, 나왔으면 실패합니다.
- 스모크에 넣을 것(키보드만으로 주요 흐름, 화면 구조 스냅샷, 320px에서 가로 스크롤, 누르는 크기)은 [checks.md](../recipes/checks.md) "E2E"에 있습니다.
- 화면을 더하면 `site.spec.ts`의 `PUBLIC_PAGES`나 `ADMIN_PAGES`에 주소를 한 줄 더합니다. axe 위반이 하나라도 있으면 실패합니다. 글을 만들거나 대화상자를 열어야 보이는 화면은 그 기능의 spec에서 `await expectNoViolationsInThemes(page)`(`@isaacwell/kasl/testing/axe`)를 부릅니다. 관리자 화면과 다크 모드를 켠 공개 화면은 밝은 테마와 어두운 테마를 모두 봅니다.
- E2E는 사이트 CI에 없습니다. axe 검사도 여기에만 있습니다. 화면을 바꿨거나 릴리스 태그를 붙이기 전에 직접 돌립니다.

화면을 손으로 보려면 `./kasl start`로 띄워 두고(끝에 주소와 첫 관리자 설정 링크가 있는 곳 `build/run-dev/setup-link`를 알립니다), 다 보면 `./kasl stop`.

## 정적 분석과 비밀 값 검사

```
./kasl check leaks           # git 기록의 비밀 값 유출(gitleaks)
./kasl check code            # semgrep(KASL 규칙: SQL·XSS·명령 실행), shellcheck, hadolint, actionlint, zizmor, squawk(스키마 변경 SQL)
./kasl check all             # 빌드, leaks, code, 이미지(빌드와 trivy 검사) 차례로
./kasl check all --only build,leaks
```

- 도구는 설치하지 않아도 됩니다. 이 PC에 같은 버전이 있으면 그것을, 없으면 고정 버전의 컨테이너 이미지를 씁니다(미리 받으려면 `./kasl pull images checks`).
- 개발 PC에서 도구를 준비하지 못한 검사는 실패로 세지 않고 "건너뛴 검사"로 적으며, 마지막 줄에 그렇게 알립니다. 이것도 실패로 보려면 `--strict`. CI(`CI=true`)에서는 늘 실패입니다.
- `check all`은 빌드·leaks·code가 하나 실패해도 끝까지 돌고, 이미지 단계는 앞 단계가 하나라도 실패하면 돌리지 않습니다.
- semgrep 예외는 그 줄이나 바로 윗줄에 `nosemgrep: <규칙 id> -- <이유>`로 적습니다. 이유가 없거나 더는 잡히지 않는 예외도 실패입니다.
- semgrep의 SQL 검사는 받은 값이 섞인 문자열이 한 메소드 안에서 SQL이 되는 것을 찾습니다. `StringBuilder`를 다른 메소드에 넘겨 만든 SQL과 `insert`로 끼워 넣은 값은 찾지 못합니다. 조건에 따라 달라지는 SQL은 `SqlFragment`(`dev.isaacwell.kasl.db`)로 만들고 값은 매개변수(`:name`)로 넘깁니다. `SqlFragment`에 상수가 아닌 글을 넣으면 컴파일 오류입니다.

## 접근성 점검

자동 검사와 사람의 확인을 나눠 합니다.

| 무엇이 | 무엇을 보나 |
| --- | --- |
| `./kasl build`(프론트 검사) | 토큰의 명도 대비(다크 모드를 켰으면 두 테마), 라우트의 제목 선언, ESLint `jsx-a11y`, stylelint의 초점 표시 규칙 |
| `./kasl test e2e`(CI에 없어 직접 돌립니다) | `site.spec.ts`의 목록에 적은 화면과 spec에서 부른 화면의 axe 위반(위 "실제 서버 E2E") |
| `a11y-review` 스킬 | 대상 화면의 코드와 문구를 KWCAG 2.2 33개 항목과 WCAG 2.2 AA 추가 기준으로 읽어 문제 후보와 확인 방법을 `docs/a11y/YYYY-MM-DD-<범위>.md`에 적습니다. 판정은 적지 않습니다 |
| 사람 | 점검표의 확인 방법대로 화면 낭독기 같은 보조기기와 키보드로 직접 확인하고 판정 칸을 채웁니다. 점검표를 사이트 소스와 함께 커밋합니다 |

- 범위는 화면을 바꾼 브랜치면 "변경", 사이트를 열기 전·큰 화면 변경 뒤·인증 신청 전이면 "전체"입니다([develop.md](develop.md) "`a11y-review` 스킬").
- axe 검사는 목록에 적은 화면만 봅니다. 스킬은 E2E를 돌리지 않았거나 대상 화면이 목록에 없으면 그렇게 적고 통과를 지어내지 않습니다.
- 점검 항목과 사람이 확인하는 방법의 자세한 것은 [접근성 점검표](../a11y-checklist.md)에 있습니다.
- 자동 검사와 이 점검은 접근성 인증을 대신하지 않습니다. 인증은 사이트가 따로 받습니다.

## 하지 말 것

- 인증을 우회하는 테스트 장치(로그인을 건너뛰는 설정, 테스트용 백도어)를 만들지 않습니다.
- 실패하는 테스트를 지우거나 끄거나(`@Disabled`, `test.skip`), 단언을 약하게 하거나, 시간 제한을 늘려 통과시키지 않습니다. 원인을 고치지 못했으면 무엇이 왜 실패하는지 알립니다.
- 다시 돌려서 통과시키지 않습니다. 가끔 실패하는 테스트는 실패로 보고 원인을 찾습니다.
