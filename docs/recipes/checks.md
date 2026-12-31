# 타입 생성과 검사

기능을 만든 뒤의 검사 순서와 검사마다의 참고 자료입니다. 어떤 검사를 언제(커밋 전, push 전, 릴리스 전) 실행하는지는 [testing.md](../site-guide/testing.md)에 있습니다. 사이트 프로젝트 기준입니다. KASL 저장소(데모 사이트)에서 같은 검사를 실행하는 법은 [docs/dev-setup/daily-work.md](../dev-setup/daily-work.md) "레시피의 검사를 KASL 저장소에서 돌리기"에 있습니다.

## API 타입 (`gen:api`)

프론트의 API 타입은 직접 작성하지 않습니다. 백엔드의 API 명세에서 만듭니다. ①②는 `./kasl build`가 합니다.

| 단계 | 하는 일 | 결과 |
| --- | --- | --- |
| ① 명세 뽑기 | 백엔드 테스트가 사용합니다 | `backend/build/openapi/site.json`. 코어 API와 사이트 API(와 추가한 선택 모듈의 API)가 함께 있습니다 |
| ② 타입 만들기 | 명세로 타입 파일을 다시 만듭니다 | `frontend/src/generated/site-api.ts`. 직접 수정하지 않고 함께 커밋합니다 |
| ③ 이름 붙이기 | 기능의 `types.ts` | `export type Notice = components['schemas']['NoticeAdminDetail'];`. 화면은 생성 파일을 바로 사용하지 않고 이 별칭을 사용합니다 |
| ④ 커밋과 비교 | 커밋된 생성 파일이 다시 만든 것과 다르면 `./kasl check all`(CI의 build 작업)과 릴리스 빌드가 실패합니다 | 변경된 생성 파일을 커밋에서 누락하지 않게 합니다 |

- 명세는 백엔드의 테스트(`SiteOpenApiExportTest`를 상속한 테스트 하나. 사이트 플러그인이 `KaslOpenApiExportTest`로 만들어 추가합니다, [README.md](README.md#테스트) "테스트")가 사용합니다. 그래서 **백엔드가 먼저입니다.**
- API를 변경하면 `./kasl build`가 타입을 다시 만들고, 끝에 "생성 파일이 변경되었습니다. 커밋에 추가하세요"와 파일 목록을 알립니다. 커밋에 포함하지 않으면 CI가 실패합니다. 테스트를 건너뛰면(`-x test`) 타입을 다시 만들지 않습니다.
- 응답 record의 `@Nullable`이 아닌 항목은 타입에서 꼭 있는 값이고, `@Nullable` 항목은 `값 | null`입니다(생략되지 않습니다). 요청(이름이 `Request`로 끝나는 타입)의 `@Nullable` 항목은 보내지 않아도 됩니다.
- 요청과 응답 record의 이름은 사이트 전체에서 겹치지 않게 지정합니다(`Item`이 아니라 `NoticeItem`). 명세는 패키지를 제외한 클래스 이름만 사용하므로, 이름이 같으면 하나만 남아 다른 API의 타입이 틀리게 됩니다. 겹치면 명세를 만드는 테스트가 두 클래스의 이름을 알리고 실패합니다. KASL의 클래스와 겹쳐도 사이트 쪽의 이름을 변경합니다.
- 화면에 HTML로 표시할 본문은 백엔드에서 `RenderedHtml`로 냅니다. 화면의 타입도 `string`이 아니라 `RenderedHtml`이 되어 `Prose`와 `BodyHtml`에 넣을 수 있습니다([README.md](README.md#html은-renderedhtml로만-내보냅니다)). 편집기에 넣는 저장본은 `string`입니다.
- 값의 목록이 정해진 응답 항목은 백엔드에서 `String`이 아니라 enum으로 냅니다. 그래야 화면의 타입이 값마다 구분됩니다.
- 파일 끝의 `publicPages`는 타입이 아니라 백엔드의 `PublicPageProvider`가 담당하는 공개 주소의 목록입니다. KASL 기본 테스트가 프론트의 라우트와 비교합니다([public-screen.md](public-screen.md)).
- 타입을 만드는 것은 `@isaacwell/kasl-config`의 `kasl-gen-api`(사이트 `package.json`의 `gen:api` 스크립트)입니다. 사이트에 스크립트 파일은 없습니다.
- 예시: `examples/demo-site/frontend/src/features/example-post/types.ts`.

`src/generated/build-settings.ts`(언어 목록, 공개 다크 모드, 이미지 슬롯, 게시판 목록)는 다른 파일입니다. `application.yaml`의 그 값을 변경하면 `./kasl build`(또는 `dev`·`start`)가 다시 만듭니다. 함께 커밋합니다.

## 검사 순서

| 순서 | 명령 | 확인하는 것 |
| --- | --- | --- |
| 1 | `./kasl format` | 포맷 맞추기(커밋 전) |
| 2 | `./kasl build` | 버전과 관리하는 파일의 검사, 백엔드와 프론트의 모든 검사와 빌드(아래 "`./kasl build`가 보는 것") |
| 3 | `./kasl build frontend` | 프론트만 다시 확인할 때(아래 "`./kasl build frontend`가 보는 것") |
| 4 | 새 기능의 파일에서 `example`과 샘플의 글(게시물형 `행사 안내`·`Events`, 정렬 목록형 `사업`·`Business area`, 단일 페이지형 `인사말`·`Greeting`) 찾기 | 0건이어야 합니다(샘플의 이름과 글이 남지 않았는지. 그 단어가 기능의 진짜 이름이면 둡니다). `./kasl new feature`가 샘플의 글이 남은 파일을 알립니다 |

### `./kasl build`가 보는 것

1. **KASL 버전 검사**: `kaslVersion`과 npm 버전이 같은지 `checkKaslNpmVersions`, 백엔드 모듈과 `site.ts`의 `modules`가 같은지 `checkKaslModules`, Gradle 최소 버전, KASL이 관리하는 파일이 이 버전의 원본과 같은지 `checkKaslManagedFiles`
2. **백엔드**: 포맷 검사, 컴파일(Error Prone, NullAway), 플러그인이 추가한 계약 테스트 다섯(앱 시작, 권한 표 검사, 경계 규칙(ArchUnit), 개인정보 열람 기록 검사, API 명세 내보내기), 기능의 테스트, 로그 누출 검사
3. **프론트**: `npm ci` → `npm run check` → `npm run build`
4. 끝에 프론트 산출물을 포함한 실행 jar

### 백엔드 테스트가 한꺼번에 실패할 때

설정, 문구, 선언이 빠져 앱이 시작하지 않으면 `KaslOpenApiExportTest`, `KaslPermissionTableTest`, `KaslStartupTest` 등이 함께 실패합니다. 원인은 하나입니다. 뒤쪽의 `ApplicationContext failure threshold (1) exceeded`는 앞의 실패 때문에 건너뛰었다는 뜻이므로 읽지 않습니다. 기록에서 **처음 실패한 테스트의 마지막 `Caused by:`** 아래 줄에 누락된 것과 수정할 방법이 있습니다. `backend/build/reports/tests/test/index.html`에서 처음 실패한 테스트를 열어도 같습니다. 시작 검사는 처음 찾은 문제에서 중단되므로, 수정한 뒤 다른 문제가 이어서 표시될 수 있습니다.

### `./kasl build frontend`가 보는 것

프론트만 다시 확인할 때 사용합니다(`npm run check` 뒤 `npm run build`).

- 타입 검사, 린트(ESLint, Prettier, stylelint)
- 단위 테스트와 KASL 기본 테스트(`test/kasl.test.ts`의 `kaslSuites()`: 사이트를 한 번 빌드해 빌드 결과와 공개 앱, `server` 라우트와 백엔드가 담당하는 공개 주소의 대조를 확인합니다)
- 이어서 프리렌더(고정 페이지가 Node에서 그려지는지), 토큰 대비, 공개 번들에 관리자 코드와 관리자 주소, 관리자 문구가 없는지, 서버가 읽는 `dist/kasl-manifest.json`

### 검사할 때 지킬 것

- `./kasl build frontend`는 API 명세 없이 실행됩니다. API 타입은 다시 만들지 않으므로 백엔드 API를 변경했으면 `./kasl build`.
- 프론트 포맷만 맞추려면 `./kasl format frontend`.
- 의존성을 변경했으면 `./kasl update dependency-locks`(백엔드 `./gradlew backend:dependencies --write-locks`, 프론트 `npm install`)로 잠금 파일을 갱신해 커밋합니다. `./gradlew build --write-locks`는 빌드가 끝까지 통과해야 잠금 파일을 작성하므로 사용하지 않습니다(선택 모듈 추가, KASL 버전 올리기처럼 빌드가 중간에 실패하기 쉬운 변경에서 잠금 파일이 그대로 남습니다).
- 실패한 검사를 수정하지 못했으면 숨기지 말고 무엇이 왜 실패하는지 알립니다. 테스트를 삭제하거나 비활성화하지 않습니다. 다시 시도해서 통과시키지 않습니다(재시도 0회).

## 정적 분석과 비밀 값

`./kasl check leaks`는 git 기록에서 비밀 값의 유출을 찾고(gitleaks), `./kasl check code`는 semgrep(KASL 규칙: SQL·XSS·명령 실행), shellcheck, hadolint, actionlint, zizmor, squawk(스키마 변경 SQL)를 실행합니다. `./kasl check all --only build,leaks`처럼 단계를 지정할 수 있습니다.

- 도구는 설치하지 않아도 됩니다. 이 PC에 같은 버전이 있으면 그것을, 없으면 고정 버전의 컨테이너 이미지를 사용합니다(미리 받으려면 `./kasl pull images checks`).
- 개발 PC에서 도구를 준비하지 못한 검사는 실패로 세지 않고 "건너뛴 검사"로 기록하며, 마지막 줄에 그렇게 알립니다. 이것도 실패로 처리하려면 `--strict`를 붙입니다. CI(`CI=true`)에서는 항상 실패입니다.
- `check all`은 빌드·leaks·code가 하나 실패해도 끝까지 실행하고, 이미지 단계는 앞 단계가 하나라도 실패하면 실행하지 않습니다.
- semgrep 예외는 그 줄이나 바로 윗줄에 `nosemgrep: <규칙 id> -- <이유>`로 작성합니다. 이유가 없거나 더는 잡히지 않는 예외도 실패입니다.
- semgrep의 SQL 검사는 받은 값이 섞인 문자열이 한 메소드 안에서 SQL이 되는 것을 찾습니다. `StringBuilder`를 다른 메소드에 넘겨 만든 SQL과 `insert`로 이어 붙인 값은 찾지 못합니다. 조건에 따라 달라지는 SQL은 `SqlFragment`(`dev.isaacwell.kasl.db`)로 만들고 값은 매개변수(`:name`)로 넘깁니다. `SqlFragment`에 상수가 아닌 문자열을 추가하면 컴파일 오류입니다.

## 띄워서 확인

백엔드 테스트는 프론트 빌드 산출물 없이 실행됩니다. 프론트의 라우트와 백엔드의 `PublicPageProvider`가 맞는지, 첫 HTML에 초기 데이터가 실리는지는 실행 jar를 실행해야 드러납니다.

```
./kasl start      # 빌드하고 개발용 컨테이너, 스키마 변경, 실행 jar의 앱을 실행해 둔다
./kasl status     # 주소
./kasl stop       # 다 보면 멈춘다(데이터는 남는다)
```

- 주소와 관리자 화면(`/admin`), 첫 관리자 설정 링크가 있는 곳은 [사이트 안내](../site-guide/new-site.md#개발-pc에서-띄우기) "개발 PC에서 띄우기"에 있습니다. Windows는 `.\kasl.cmd start`.
- 첫 관리자는 `start`가 만든 설정 링크(`build/run-dev/setup-link`)로 패스키를 등록합니다. 로그인을 건너뛰는 장치는 없습니다.
- 확인할 것: 새 기능의 공개 주소가 200이고 HTML에 제목과 본문이 있는지(`curl`), 없는 글의 주소가 404 상태 코드인지, 화면을 열었을 때 그 API를 다시 호출하지 않는지, 관리자 메뉴가 정한 순서에 있는지.
- 화면만 수정할 때는 `./kasl dev`(화면을 수정하면 바로 반영됩니다). 백엔드를 IDE에서 실행하면 `./kasl dev --no-app`.

## E2E

### 사이트의 실제 서버 E2E

```
./kasl test e2e                              # 실행 → Chromium·Firefox로 확인 → 중지(실패해도 중지)
./kasl test e2e --only-browser=chromium      # 엔진 하나만 실행한다. 실행하지 않은 엔진은 끝에 표시한다
./kasl test e2e -- --project=webkit          # 기본 두 엔진에 WebKit을 추가한다
./kasl test e2e -- site.spec.ts              # 파일 하나만(이름으로 거른다)
```

- 개발용 컨테이너(PostgreSQL 18, imgproxy, 이메일 수신 mailpit), 프론트 산출물을 포함한 실행 jar, 스키마 변경, 앱을 차례로 실행하고, 서버 명령으로 첫 관리자의 설정 링크를 받아 Playwright를 실행합니다. 매번 빈 DB로 시작합니다. `start`·`dev`의 컨테이너·데이터와는 분리되어 있습니다.
- **실행한 채로 둔 서버에는 연결하지 못합니다.** Playwright 설정은 접속 정보를 `KASL_E2E_STACK`이 가리키는 파일에서 읽는데, 이 파일은 `./kasl test e2e`만 만듭니다. `./kasl start`로 실행한 서버를 대상으로 Playwright를 직접 실행할 수 없으므로 테스트 하나만 확인할 때도 `./kasl test e2e -- <파일>`을 사용합니다.
- 브라우저는 이 PC에 설치하지 않고 Playwright 공식 컨테이너 안에서 실행합니다(처음 실행할 때 이미지를 받습니다. 미리 받으려면 `./kasl pull images browsers`).
- 테스트는 `frontend/e2e/real/`에 있습니다. 새 사이트에는 첫 관리자 등록(`first-admin.setup.ts`), 첫 화면, 관리자 로그인, 팝업존 화면, 화면 몇 곳의 axe 접근성 검사가 있습니다. 기능을 추가하면 그 흐름을 `e2e/real/<기능>.spec.ts`에 추가합니다. 참고할 예는 `./kasl extract samples`로 추출한 데모의 `build/kasl-samples/frontend/e2e/real/`입니다.
- 인증을 우회하지 않습니다: 첫 관리자는 설정 링크와 Playwright의 가상 인증기로 패스키를 등록하고, 다른 테스트는 그 패스키로 실제로 로그인합니다.
- 모든 테스트는 CSP 위반, 잡히지 않은 예외, 5xx 응답이 없어야 통과합니다. 끝나면 앱 기록에 E2E가 알린 값(`registerLogLeakMarker(값)`)이나 개인정보·비밀 값의 형식이 있는지 확인하고, 있으면 실패합니다.

#### 데모의 도우미 복사하기

회원 가입이나 처리방침·이용약관의 시행이 필요한 테스트는 데모의 도우미를 사용합니다. 도우미끼리 서로 가져오므로 아래 여섯 파일을 같은 폴더 구조로 함께 복사합니다. 위치는 `build/kasl-samples/frontend/e2e/` 아래입니다.

| 파일 | 내용 |
| --- | --- |
| `real/helpers.ts` | 로그인, 본인 재확인, 받은 이메일 읽기 등 공통 도우미. 나머지 도우미가 사용합니다 |
| `real/member-helpers.ts` | 회원 가입과 회원 로그인 |
| `real/policy-draft.ts` | 처리방침 초안 만들기 |
| `real/policy-enforce.ts` | 처리방침 시행 |
| `real/terms-helpers.ts` | 이용약관 시행 |
| `select-helpers.ts` | 선택 입력란에서 선택하기. `real/`이 아니라 한 단계 위(`frontend/e2e/`)에 둡니다 |

KASL의 선택 입력란은 기본 `<select>`가 아니므로 Playwright의 `selectOption()`이 동작하지 않습니다. `select-helpers.ts`의 `chooseOption(입력란, 값)`을 사용합니다. 선택한 값은 `expectChosen`으로 확인합니다.

### 스모크에 꼭 포함할 것

데모 샘플의 스모크가 확인하는 항목입니다.

- 화면 구조 스냅샷: 메뉴·제목 구조·주요 버튼의 이름만(데이터 제외).
- 키보드만으로 주요 흐름(목록 → 편집 → 저장, 페이지 이동, 검색, 폼 제출과 오류).
- axe 위반 0건. 사이트에서는 화면의 주소를 `frontend/e2e/real/site.spec.ts`의 `PUBLIC_PAGES`(공개)나 `ADMIN_PAGES`(관리자, `<h1>`의 글과 함께)에 한 줄 추가합니다. 데이터를 만들거나 무엇을 열어야 보이는 화면은 그 기능의 spec에서 호출합니다: `import { expectNoViolationsInThemes } from '@isaacwell/kasl/testing/axe'`, 화면의 `<h1>`이 표시된 뒤 `await expectNoViolationsInThemes(page)`. 어두운 테마가 있는 화면(관리자 화면, 다크 모드를 켠 사이트의 공개 화면)은 두 테마를 모두 확인합니다. axe 규칙을 비활성화하지 않습니다.
- 공개 화면: 처음 열 때 API를 다시 호출하지 않는지, 콘솔 오류(hydration, CSP 위반) 0건, 320px에서 가로 스크롤이 없는지, 누르는 요소가 24×24px 이상인지(문장 속이 아니라 홀로 놓인 링크는 `linkClass`가 아니라 `standaloneLinkClass`를 지정합니다. 둘 다 `@isaacwell/kasl/site-ui`).
- 다시 시도하지 않습니다. 한 번이라도 실패하면 실패입니다.

### KASL 저장소의 E2E

| 묶음 | 어디 | 내용 |
| --- | --- | --- |
| 화면 E2E (가짜 API) | KASL 저장소: 코어 `frontend/packages/kasl/e2e/`, 데모 `examples/demo-site/frontend/e2e/` | 화면별 스모크, 키보드 시나리오, axe(밝은·어두운 테마), 화면 구조 스냅샷(`toMatchAriaSnapshot`), 공개 화면의 화면 밀림과 누르는 크기. 기본 Chromium, `--all-engines`면 세 엔진(`./kasl-repo test ui core`·`demo`: 엔진마다 Playwright 컨테이너 이미지 안에서) |
| 실제 서버 E2E | KASL 저장소: `./kasl-repo test e2e demo [--project=… \| --all-engines]`(기본 Chromium), 묶음은 `examples/demo-site/frontend/e2e/real/` | 데모 사이트를 실제로 실행해(PostgreSQL 18, imgproxy, 프론트 산출물을 포함한 jar) 흐름을 끝까지 확인합니다. 구성 다섯(기본, 기본 구성에 점검 표시를 켜고 확인 링크로 관리자 로그인까지, AI를 가짜 공급자로 활성화하고 가입을 초대로, 가입 승인·IP 접근 제어·불법촬영물 심의 요청, 물건과 디지털 콘텐츠를 판매하는 사이트). 세 엔진(엔진마다 스택을 따로 실행해 동시에, 브라우저는 컨테이너). 매번 새로 실행하고 중지합니다(빈 DB에서 시작) |

새로 만든 사이트에는 실제 서버 E2E의 기본 구조만 있고, 가짜 API로 실행하는 화면 E2E는 없습니다. 데모의 화면 E2E는 KASL 저장소 안의 가짜 백엔드(`vite.config.ts`가 코어의 `styleguide/fake-*.ts`를 가져옵니다)에 기대므로 그대로 옮길 수 없습니다: 사이트에 화면별 검사를 추가할 때는 이 기본 구조처럼 실제 백엔드를 실행한 주소를 대상으로 삼습니다(데모의 `e2e/real/`이 예시입니다).
