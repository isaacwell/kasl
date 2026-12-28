# 타입 생성과 검사

기능을 만든 뒤 무엇을 어떤 순서로 돌리는지 적습니다. 사이트 저장소 기준입니다. KASL 저장소(데모 사이트)에서 같은 검사를 돌리는 법은 [docs/dev-setup/daily-work.md](../dev-setup/daily-work.md) "레시피의 검사를 KASL 저장소에서 돌리기"에 있습니다.

## API 타입 (`gen:api`)

프론트의 API 타입은 손으로 쓰지 않습니다. 백엔드의 API 명세에서 만듭니다. ①②는 `./kasl build`가 합니다.

| 단계 | 하는 일 | 결과 |
| --- | --- | --- |
| ① 명세 뽑기 | 백엔드 테스트가 씁니다 | `backend/build/openapi/site.json`. 코어 API와 사이트 API(와 넣은 선택 모듈의 API)가 함께 있습니다 |
| ② 타입 만들기 | 명세로 타입 파일을 다시 만듭니다 | `frontend/src/generated/site-api.ts`. 손으로 고치지 않고 함께 커밋합니다 |
| ③ 이름 붙이기 | 기능의 `types.ts` | `export type Notice = components['schemas']['NoticeAdminDetail'];`. 화면은 생성 파일을 바로 쓰지 않고 이 별칭을 씁니다 |
| ④ 커밋과 비교 | 커밋된 생성 파일이 다시 만든 것과 다르면 `./kasl check all`(CI의 build 작업)과 릴리스 빌드가 실패합니다 | 바뀐 생성 파일을 커밋에서 빠뜨리지 않게 합니다 |

- 명세는 백엔드의 테스트(`SiteOpenApiExportTest`를 상속한 테스트 하나. 사이트 플러그인이 `KaslOpenApiExportTest`로 만들어 더합니다, [README.md](README.md#테스트) "테스트")가 씁니다. 그래서 **백엔드가 먼저입니다.**
- API를 바꾸면 `./kasl build`가 타입을 다시 만들고, 끝에 "생성 파일이 바뀌었습니다. 커밋에 넣으세요"와 파일 목록을 알립니다. 커밋에 넣지 않으면 CI가 실패합니다. 테스트를 건너뛰면(`-x test`) 타입을 다시 만들지 않습니다.
- 응답 record의 `@Nullable`이 아닌 칸은 타입에서 꼭 있는 값이고, `@Nullable` 칸은 `값 | null`입니다(생략되지 않습니다). 요청(이름이 `Request`로 끝나는 타입)의 `@Nullable` 칸은 보내지 않아도 됩니다.
- 화면에 HTML로 넣을 본문은 백엔드에서 `RenderedHtml`로 냅니다. 화면의 타입도 `string`이 아니라 `RenderedHtml`이 되어 `Prose`와 `BodyHtml`에 넣을 수 있습니다([README.md](README.md#html은-renderedhtml로만-내보냅니다)). 편집기에 넣는 저장본은 `string`입니다.
- 값의 목록이 정해진 응답 칸은 백엔드에서 `String`이 아니라 enum으로 냅니다. 그래야 화면의 타입이 값마다 갈립니다.
- 타입을 만드는 것은 `@isaacwell/kasl-config`의 `kasl-gen-api`(사이트 `package.json`의 `gen:api` 스크립트)입니다. 사이트에 스크립트 파일은 없습니다.
- 본보기: `examples/demo-site/frontend/src/features/example-post/types.ts`.

`src/generated/build-settings.ts`(언어 목록, 공개 다크 모드, 이미지 슬롯, 게시판 목록)는 다른 파일입니다. `application.yaml`의 그 값을 바꾸면 `./kasl build`(또는 `dev`·`start`)가 다시 만듭니다. 함께 커밋합니다.

## 검사 순서

| 순서 | 명령 | 보는 것 |
| --- | --- | --- |
| 1 | `./kasl format` | 포맷 맞추기(커밋 전) |
| 2 | `./kasl build` | KASL 버전 검사(`kaslVersion`과 npm 버전이 같은지 `checkKaslNpmVersions`, 백엔드 모듈과 `site.ts`의 `modules`가 같은지 `checkKaslModules`, Gradle 최소 버전, 관리 사본이 이 버전의 원본과 같은지 `checkKaslManagedFiles`). 백엔드: 포맷 검사, 컴파일(Error Prone, NullAway), 플러그인이 더한 계약 테스트 다섯(앱 시작, 권한 표 검사, 경계 규칙(ArchUnit), 개인정보 열람 기록 검사, API 명세 내보내기), 기능의 테스트, 로그 누출 검사. 프론트: `npm ci` → `npm run check` → `npm run build`. 끝에 프론트 산출물을 넣은 실행 jar |
| 3 | `./kasl build frontend` | 프론트만 다시 볼 때(`npm run check` 뒤 `npm run build`): 타입 검사, 린트(ESLint, Prettier, stylelint), 단위 테스트와 KASL 기본 테스트(`test/kasl.test.ts`의 `kaslSuites()`: 사이트를 한 번 빌드해 빌드 결과와 공개 앱, `server` 라우트와 `sitePatterns`의 대조를 봅니다). 이어서 프리렌더(고정 페이지가 Node에서 그려지는지), 토큰 대비, 공개 번들에 관리자 코드와 관리자 주소, 관리자 문구가 없는지, 서버가 읽는 `dist/kasl-manifest.json` |
| 4 | 새 기능의 파일에서 `example`과 견본의 글(게시물형 `행사 안내`·`Events`, 정렬 목록형 `사업`·`Business area`, 단일 페이지형 `인사말`·`Greeting`) 찾기 | 0건이어야 합니다(견본의 이름과 글이 남지 않았는지. 그 낱말이 기능의 진짜 이름이면 둡니다). `./kasl new feature`가 견본의 글이 남은 파일을 알립니다 |

- `./kasl build frontend`는 API 명세 없이 돕니다. API 타입은 다시 만들지 않으므로 백엔드 API를 바꿨으면 `./kasl build`.
- 프론트 포맷만 맞추려면 `./kasl format frontend`.
- 의존성을 바꿨으면 `./kasl update dependency-locks`(백엔드 `./gradlew backend:dependencies --write-locks`, 프론트 `npm install`)로 잠금 파일을 갱신해 커밋합니다. `./gradlew build --write-locks`는 빌드가 끝까지 통과해야 잠금 파일을 쓰므로 쓰지 않습니다(선택 모듈 추가, KASL 버전 올리기처럼 빌드가 중간에 실패하기 쉬운 변경에서 잠금 파일이 그대로 남습니다).
- 실패한 검사를 고치지 못했으면 숨기지 말고 무엇이 왜 실패하는지 알립니다. 테스트를 지우거나 끄지 않습니다. 다시 시도해서 통과시키지 않습니다(재시도 0회).

## 띄워서 확인

백엔드 테스트는 프론트 빌드 산출물 없이 돕니다. 프론트의 라우트와 백엔드의 `PublicPageProvider`가 맞는지, 첫 HTML에 초기 데이터가 실리는지는 실행 jar를 띄워야 드러납니다.

```
./kasl start      # 빌드하고 개발용 컨테이너, 스키마 변경, 실행 jar의 앱을 실행해 둔다
./kasl status     # 주소
./kasl stop       # 다 보면 멈춘다(데이터는 남는다)
```

- 주소와 관리자 화면(`/admin`), 첫 관리자 설정 링크가 있는 곳은 [사이트 안내](../site-guide/new-site.md#개발-pc에서-띄우기) "개발 PC에서 띄우기"에 있습니다. Windows는 `.\kasl.cmd start`.
- 첫 관리자는 `start`가 만든 설정 링크(`build/run-dev/setup-link`)로 패스키를 등록합니다. 로그인을 건너뛰는 장치는 없습니다.
- 볼 것: 새 기능의 공개 주소가 200이고 HTML에 제목과 본문이 있는지(`curl`), 없는 글의 주소가 404 상태 코드인지, 화면을 열었을 때 그 API를 다시 부르지 않는지, 관리자 메뉴가 정한 순서에 있는지.
- 화면만 고칠 때는 `./kasl dev`(화면을 고치면 바로 반영됩니다). 백엔드를 IDE에서 띄우면 `./kasl dev --no-app`.

## E2E

| 묶음 | 어디 | 내용 |
| --- | --- | --- |
| 화면 E2E (가짜 API) | KASL 저장소: 코어 `frontend/packages/kasl/e2e/`, 데모 `examples/demo-site/frontend/e2e/` | 화면별 스모크, 키보드 시나리오, axe(밝은·어두운 테마), 화면 구조 스냅샷(`toMatchAriaSnapshot`), 공개 화면의 화면 밀림과 누르는 크기. 기본 Chromium, `--all-engines`면 세 엔진(`./kasl-repo test ui core`·`demo`: 엔진마다 Playwright 컨테이너 이미지 안에서) |
| 실제 서버 E2E | KASL 저장소: `./kasl-repo test e2e demo [--project=… \| --all-engines]`(기본 Chromium), 묶음은 `examples/demo-site/frontend/e2e/real/` | 데모 사이트를 실제로 띄워(PostgreSQL 18, imgproxy, 프론트 산출물을 넣은 jar) 흐름을 끝까지 봅니다. 구성 다섯(기본, 기본 구성에 점검 표시를 켜고 확인 링크로 관리자 로그인까지, AI를 가짜 공급자로 켜고 가입을 초대로, 가입 승인·IP 접근 제어·불법촬영물 심의 요청, 물건과 디지털 콘텐츠를 판매하는 사이트). 세 엔진(엔진마다 스택을 따로 띄워 동시에, 브라우저는 컨테이너). 매번 띄우고 돌리고 중지합니다(빈 DB에서 시작) |

새로 만든 사이트에는 실제 서버 E2E의 기본 구조만 들어 있습니다: `./kasl test e2e`(Windows는 `.\kasl.cmd test e2e`), `frontend/playwright.real.config.ts`, `frontend/e2e/real/`(첫 관리자, 첫 화면, 관리자 로그인, 팝업존, 화면의 axe 검사). 사이트 CI는 이것을 돌리지 않으므로 직접 돌립니다. 가짜 API로 도는 화면 E2E는 없습니다. 데모의 화면 E2E는 KASL 저장소 안의 가짜 백엔드(`vite.config.ts`가 코어의 `styleguide/fake-*.ts`를 가져옵니다)에 기대므로 그대로 옮길 수 없습니다: 사이트에 화면별 검사를 더할 때는 이 기본 구조처럼 실제 백엔드를 띄운 주소를 대상으로 삼습니다(데모의 `e2e/real/`이 본보기입니다).

스모크에 꼭 넣는 것(데모 견본이 하는 것):

- 화면 구조 스냅샷: 메뉴·제목 구조·주요 버튼의 이름만(데이터 제외).
- 키보드만으로 주요 흐름(목록 → 편집 → 저장, 쪽 이동, 검색, 폼 제출과 오류).
- axe 위반 0건. 사이트에서는 화면의 주소를 `frontend/e2e/real/site.spec.ts`의 `PUBLIC_PAGES`(공개)나 `ADMIN_PAGES`(관리자, `<h1>`의 글과 함께)에 한 줄 더합니다. 데이터를 만들거나 무엇을 열어야 보이는 화면은 그 기능의 spec에서 부릅니다: `import { expectNoViolationsInThemes } from '@isaacwell/kasl/testing/axe'`, 화면의 `<h1>`이 보인 뒤 `await expectNoViolationsInThemes(page)`. 어두운 테마가 있는 화면(관리자 화면, 다크 모드를 켠 사이트의 공개 화면)은 두 테마를 모두 봅니다. axe 규칙을 끄지 않습니다.
- 공개 화면: 처음 열 때 API를 다시 부르지 않는지, 콘솔 오류(hydration, CSP 위반) 0건, 320px에서 가로 스크롤이 없는지, 누르는 요소가 24×24px 이상인지(문장 속이 아니라 홀로 놓인 링크는 `linkClass`가 아니라 `standaloneLinkClass`를 줍니다. 둘 다 `@isaacwell/kasl/site-ui`).
- 다시 시도하지 않습니다. 한 번이라도 실패하면 실패입니다.
