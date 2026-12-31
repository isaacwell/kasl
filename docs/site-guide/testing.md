# 사이트 테스트

사이트에서 어떤 검사를 언제 실행하는지 설명합니다. 검사마다 무엇을 확인하는지, 실패했을 때 어디를 확인하는지, E2E를 작성하는 방법 같은 참고 자료는 [checks.md](../recipes/checks.md)에 있습니다. 명령만 확인하려면 [commands.md](commands.md)를 참고합니다.

## 검사 시점

| 언제 | 명령 | 확인하는 것 |
| --- | --- | --- |
| 수정하는 중 | `./kasl test unit [backend\|frontend]` | 백엔드·프론트의 단위·통합 테스트만 |
| 커밋 전 | `./kasl format` → `./kasl build` | 포맷·린트·컴파일·테스트(계약 테스트 포함), 프론트 빌드와 그 검사, 실행 jar. 변경된 생성 파일을 알립니다 |
| 화면이나 공개 주소를 변경한 뒤 | `./kasl test e2e` | 사이트를 실제로 실행해 브라우저로 흐름을 끝까지 확인합니다 |
| push 전, PR 전 | `./kasl check all` | 사이트 CI와 같은 검사 모두: 빌드(커밋된 생성 파일 비교 포함), 비밀 값 유출, 정적 분석, 이미지 |
| push 뒤 | 사이트 CI(`kaslCi`가 선택한 곳: `github`면 `.github/workflows/ci.yml`, `forgejo`면 `.forgejo/workflows/ci.yml`) | 빌드와 테스트, 정적 분석. `main` 브랜치에서는 이미지 빌드와 취약점 검사도 합니다. `github`는 `main` push와 pull request에서, `forgejo`는 모든 push와 pull request에서 실행됩니다. `none`이면 KASL이 만든 CI가 없어, 직접 둔 CI가 없다면 push 전의 `./kasl check all`이 유일한 검사입니다 |
| 릴리스 태그 전 | `./kasl test e2e`, `./kasl check all --strict` | 위와 같고, 도구를 받지 못해 건너뛴 검사도 실패로 처리합니다([release-deploy.md](release-deploy.md) 1단계) |
| 화면을 변경한 브랜치를 합치기 전, 사이트를 열기 전 | `a11y-review` 스킬 → 사람이 보조기기로 판정 | 접근성(아래 "접근성 점검") |

Windows PowerShell에서는 `./kasl` 대신 `.\kasl.cmd`를 사용합니다.

## 단위·통합 테스트

```
./kasl test unit              # 백엔드와 프론트
./kasl test unit backend      # 백엔드만(뒤의 인자는 Gradle에 넘긴다)
./kasl test unit frontend     # 프론트만
```

- 백엔드는 JUnit 5와 AssertJ입니다. 통합 테스트는 `kasl-test`가 Testcontainers로 실행하는 실제 PostgreSQL 18을 사용합니다. 그래서 루트 없는 Podman 소켓이 있어야 합니다(리눅스는 빌드가 `DOCKER_HOST`를 잡습니다). DB 목과 H2는 사용하지 않고, 목은 외부 서비스 경계(메일 발송, 캐시 퍼지, 이미지 처리)에서만 사용합니다.
- 테스트는 로그인을 우회하지 않습니다. 관리자 API는 권한을 부여한 계정으로 실제 로그인해 호출합니다(`AdminTestClient.loginWith("notice:VIEW")`). 시간은 기다리지 않고 `MutableClock`으로 옮깁니다.
- 테스트가 실패해도 MockMvc의 요청과 응답 내용은 출력하지 않습니다. 세션 쿠키와 본문이 CI 기록에 남지 않게 하기 위해서입니다. 원인을 찾을 때만 그 테스트에 `@KaslIntegrationTest(properties = "spring.test.mockmvc.print=default")`를 지정하면 실패한 요청의 내용이 표준 출력에 나옵니다. 확인한 뒤에는 되돌립니다.
- 개인정보를 흉내 낸 값을 사용하는 테스트는 `LogLeakMarkers.register(값)`으로 알립니다. 그 값이 테스트 출력에 포함되면 빌드가 실패합니다.
- 프론트는 Vitest입니다. `frontend/test/kasl.test.ts`의 `kaslSuites()`가 KASL 기본 테스트(사이트를 한 번 빌드해 빌드 결과와 공개 앱, `server` 라우트와 백엔드가 담당하는 공개 주소의 대조)를 실행합니다.
- 테스트 문체(이름, `@Nested`, Given·When·Then)는 [레시피](../recipes/README.md) "테스트"를 따릅니다.

## 계약 테스트

표준 동작은 사이트가 테스트를 작성하지 않아도 KASL의 계약 테스트가 확인합니다.

- **기능마다**: 기능의 테스트가 유형의 계약을 상속하고 주소와 요청 형식만 지정합니다. 게시물형은 `PublishableContractTest`, 정렬 목록형은 `OrderedContractTest`, 단일 페이지형은 `SinglePageContractTest`입니다. `./kasl new feature`가 샘플의 테스트를 함께 복사합니다. 게시물형 기능이 계약을 상속하지 않으면 경계 규칙 테스트가 실패합니다.
- **사이트 전체에 한 번**: 앱 시작(`startup`), 경계 규칙(`architecture`), API 명세 내보내기(`openapi`), 관리자 API의 401·403(`permissions`), 개인정보 열람 기록(`personal-data`) 다섯 개는 빌드가 만들어 추가합니다. `./kasl test unit backend`가 "KASL 계약 테스트 N개를 더함"을 알립니다. 제외하거나 변경하는 법은 [레시피](../recipes/README.md) "테스트"에 있습니다.
- 기능 고유의 규칙만 따로 테스트합니다. 계약 테스트를 삭제하거나 비활성화하지 않습니다.

## 실제 서버 E2E

```
./kasl test e2e                              # 실행 → Chromium·Firefox로 확인 → 중지(실패해도 중지)
./kasl test e2e --only-browser=chromium      # 엔진 하나만. 실행하지 않은 엔진은 끝에 표시한다
```

- 사이트 CI에는 E2E가 없고, axe 접근성 검사도 여기에만 있습니다. 화면을 변경했을 때와 릴리스 태그를 붙이기 전에 직접 실행합니다.
- 사이트를 빈 DB로 실제로 실행해 브라우저로 확인합니다. `start`·`dev`의 컨테이너·데이터와는 분리되어 있습니다.
- `./kasl start`로 실행한 서버에 Playwright를 직접 연결할 수는 없습니다. 접속 정보 파일(`KASL_E2E_STACK`)을 `./kasl test e2e`만 만들기 때문입니다. `./kasl start`는 화면을 직접 확인할 때 사용합니다.
- 기능을 추가하면 그 흐름의 테스트를 `frontend/e2e/real/<기능>.spec.ts`에 추가하고, 화면을 추가하면 `site.spec.ts`의 목록에 주소를 추가합니다.

테스트를 작성하는 방법, 데모의 도우미를 복사하는 방법, 브라우저와 파일을 지정하는 인자는 [checks.md](../recipes/checks.md) "E2E"에 있습니다.

## 정적 분석과 비밀 값 검사

```
./kasl check leaks           # git 기록의 비밀 값 유출
./kasl check code            # 정적 분석(SQL·XSS·명령 실행, 셸 스크립트, Containerfile, CI 워크플로, 스키마 변경 SQL)
./kasl check all             # 빌드, leaks, code, 이미지(빌드와 취약점 검사)를 차례로
```

- 도구는 설치하지 않아도 됩니다. 도구를 준비하지 못한 검사는 개발 PC에서는 "건너뛴 검사"로 표시되고, `--strict`를 붙이거나 CI(`CI=true`)에서 실행하면 실패합니다.
- 도구의 목록, 예외를 작성하는 방법, 찾지 못하는 것은 [checks.md](../recipes/checks.md) "정적 분석과 비밀 값"에 있습니다.

## 접근성 점검

자동 검사와 사람의 확인을 나눠 합니다.

| 무엇이 | 무엇을 보나 |
| --- | --- |
| `./kasl build`(프론트 검사) | 토큰의 명도 대비(다크 모드를 켰으면 두 테마), 라우트의 제목 선언, ESLint `jsx-a11y`, stylelint의 초점 표시 규칙 |
| `./kasl test e2e`(CI에 없어 직접 실행합니다) | `site.spec.ts`의 목록에 추가한 화면과 spec에서 호출한 화면의 axe 위반(위 "실제 서버 E2E") |
| `a11y-review` 스킬 | 대상 화면의 코드와 문구를 KWCAG 2.2 33개 항목과 WCAG 2.2 AA 추가 기준으로 읽어 문제 후보와 확인 방법을 `docs/a11y/YYYY-MM-DD-<범위>.md`에 작성합니다. 판정은 기재하지 않습니다 |
| 사람 | 점검표의 확인 방법대로 화면 낭독기 같은 보조기기와 키보드로 직접 확인하고 판정란을 채웁니다. 점검표를 사이트 소스와 함께 커밋합니다 |

- 범위는 화면을 변경한 브랜치면 "변경", 사이트를 열기 전·큰 화면 변경 뒤·인증 신청 전이면 "전체"입니다([develop.md](develop.md) "`a11y-review` 스킬").
- axe 검사는 목록에 추가한 화면만 확인합니다. 스킬은 E2E를 실행하지 않았거나 대상 화면이 목록에 없으면 그렇게 기록하고 통과를 지어내지 않습니다.
- 점검 항목과 사람이 확인하는 방법의 자세한 것은 [접근성 점검표](../a11y-checklist.md)에 있습니다.
- 자동 검사와 이 점검은 접근성 인증을 대신하지 않습니다. 인증은 사이트가 따로 받습니다.

## 하지 말 것

- 인증을 우회하는 테스트 장치(로그인을 건너뛰는 설정, 테스트용 백도어)를 만들지 않습니다.
- 실패하는 테스트를 삭제하거나 비활성화하거나(`@Disabled`, `test.skip`), 단언을 약하게 하거나, 시간 제한을 늘려 통과시키지 않습니다. 원인을 해결하지 못했으면 무엇이 왜 실패하는지 알립니다.
- 다시 실행해서 통과시키지 않습니다. 가끔 실패하는 테스트는 실패로 처리하고 원인을 찾습니다.
