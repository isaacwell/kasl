# KASL 공통 지침

이 파일은 KASL이 관리하는 파일입니다(`./kasl upgrade`가 KASL 버전의 원본으로 덮어씁니다). 직접 수정하지 않습니다. 사이트만의 규칙은 `CLAUDE.md`에 작성합니다.

이 사이트는 KASL(Spring Boot + React 코어) 위에 만든 사이트입니다. 코어는 패키지(Gradle의 `kasl-bom`, npm의 `@isaacwell/kasl`)로 받아 사용하고 이 저장소에서 수정하지 않습니다. 기본값(자동 구성, 진입 HTML, 배치, 첫 화면, 404, 계약 테스트, 릴리스·이미지·정적 분석)은 KASL이 주고, 사이트는 변경할 것만 덮어씁니다.

## 요청을 받으면

사용자는 "공지 기능 추가해 줘"처럼 원하는 것만 말합니다. 아래는 사용자가 말하지 않아도 챙깁니다.

- **처음 한 번의 준비**: `backend/gradle.lockfile`이나 `frontend/package-lock.json`이 없으면 준비가 끝나지 않은 사이트입니다. 요청받은 일보다 먼저 `README.md` "처음 한 번"을 하고 `./kasl build`가 통과하는지 확인합니다. 사람이 정할 것이 있으면 묻습니다.
- **사이트 소개**: `CLAUDE.md` "이 사이트"에 어떤 회사나 단체이고 누가 사용하는 사이트인지 없으면, 기능이나 화면을 처음 만들 때 한 번만 묻고 그 자리에 작성합니다. 이미 있으면 묻지 않습니다.
- **마무리**: `./kasl format`과 `./kasl build`를 통과시키고, 무엇을 변경했는지 알린 뒤 커밋할지 묻습니다. push하기 전에는 CI가 없는 사이트(`gradle.properties`의 `kaslCi=none`)에서만 `./kasl check all`을 실행합니다. CI가 있으면 CI가 합니다.

## 명령

- 전체 검사: `./kasl build` (백엔드와 프론트의 포맷 검사, 컴파일, 테스트, 프론트 빌드 포함). 커밋 전에 `./kasl format`.
- 프론트만: `./kasl build frontend`(타입, 린트, 테스트, 프론트 빌드. API 타입은 다시 만들지 않습니다).
- 생성 파일: 백엔드의 API(컨트롤러, DTO)나 설정의 언어·다크 모드·이미지 슬롯을 변경하면 `./kasl build`가 `src/generated/site-api.ts`·`build-settings.ts`를 다시 만들고 끝에 알립니다. 알림에 표시된 생성 파일을 함께 커밋합니다. 누락하면 `./kasl check all`(CI가 있으면 CI도)이 실패합니다.
- 의존성을 변경한 뒤: `./kasl update dependency-locks [backend|frontend]` (백엔드 `./gradlew backend:dependencies --write-locks`, 프론트 `npm install`. 잠금 파일을 함께 커밋. `build --write-locks`는 빌드가 실패하면 잠금 파일을 작성하지 않으므로 사용하지 않습니다).
- 개발용 명령: `./kasl <명령>` (Windows PowerShell은 `.\kasl.cmd`, 명령 프롬프트는 `kasl`). 명령 목록은 `./kasl help`, 명령의 사용법은 `./kasl help <명령>`. 빌드와 검사 `build [backend|frontend]`, 테스트 `test unit [backend|frontend]`, 포맷 `format`, 이 PC의 개발용 실행(운영 서버와 관계없음) `dev [--no-app]`(`--no-app`이면 백엔드는 IDE에서, 환경 변수는 `build/run-dev/ide.env`)·`start [--no-app]`·`status`·`restart`·`stop`·`reset`, 실제 서버 E2E `test e2e`, 비밀 값 유출 `check leaks`, 정적 분석 `check code`, 사이트 CI가 하는 검사 모두 `check all`, 앱 이미지 `build image`·`check image`, 운영용 릴리스 `release build|scan|verify|load`, 새 기능 만들기 `new feature <기능> --type post|ordered|page`(샘플을 복사해 이름을 변경합니다), 샘플 꺼내기 `extract samples`(`build/kasl-samples/`). `site init`은 관리자 주소와 첫 관리자 아이디가 비어 있는 사이트에 두 값을 채웁니다(새 사이트 생성기로 만든 사이트는 명령줄에서 만들었든 웹에서 만들었든 이미 채워져 있습니다). 권장 인프라를 사용하는 사이트(`gradle.properties`의 `kaslInfra=recommended`)만 사이트 설정 검사 `ops check site-conf`(`deploy/site.conf`, 생성기가 만듭니다), 새 서버의 시작 스크립트 만들기 `ops prepare server`(`deploy/servers/<별칭>.user-data.sh`), 서버 파일 만들기 `ops add server`(`deploy/servers/<별칭>.conf`), 배포 `ops deploy`, 비밀 값 넣기 `ops push secrets`, 서버 도구 `ops install server-tools`가 함께 설치됩니다. `kaslInfra=none`이면 운영 서버와 배포는 자체 방식이고 KASL 저장소의 `docs/environment/README.md`(운영 환경 조건)가 앱이 기대는 조건입니다. `kaslInfra`는 사람이 정한 값이라 에이전트가 변경하지 않습니다. `kaslCi`(CI를 어디에서 실행하는가)도 사람이 정한 값이라 에이전트가 변경하지 않습니다.

## 버전과 업그레이드

- KASL 버전은 `gradle.properties`의 `kaslVersion`과 `frontend/package.json`의 `@isaacwell/kasl`·`@isaacwell/kasl-config` 버전입니다. 둘은 같아야 합니다.
- 버전을 업그레이드한 뒤: `./kasl upgrade`. KASL이 관리하는 파일, 실행 스크립트, Gradle wrapper, KASL이 관리하는 npm 버전을 그 버전의 원본으로 덮어쓴 뒤, 그 버전의 안내를 표시하고 검사합니다(통과하면 `kaslUpgradedVersion`을 올립니다). 비교만 하려면 `--check`, 꺼낸 부품의 원본 차이까지 확인하려면 `--diff`. 남은 필수 안내가 있으면 `./kasl release build`가 거부합니다.
- KASL이 관리하는 파일(실행 스크립트 `kasl`·`kasl.cmd`, CI 워크플로(`gradle.properties`의 `kaslCi`가 선택한 곳의 파일: `.github/workflows/ci.yml` 또는 `.forgejo/workflows/ci.yml`·`.forgejo/actionlint.yaml`. `none`이면 없고 push 전에 `./kasl check all`), `renovate.json`, `.claude/skills/`의 KASL 스킬, `.claude/kasl/KASL.md`, KASL 문서의 사본 `.claude/kasl/docs/`(레시피와 사이트 안내), Gradle wrapper와 데몬 JVM 설정(`gradle/gradle-daemon-jvm.properties`), `frontend/src/kasl-env.d.ts`)은 수정하지 않습니다. 다르면 빌드가 실패합니다. `.claude/kasl/docs/`는 폴더째 KASL의 것이라, 여기에 사이트의 파일을 두면 `./kasl upgrade`가 삭제합니다(비게 된 폴더도 삭제합니다). 사이트의 문서는 `docs/` 등 다른 곳에 둡니다.
- KASL의 기본 화면 부품을 변경하려면 `./kasl site customize <부품> --wrap`(자리 채우기, 권장)이나 `--copy`(전체 복사)를 사용합니다. 꺼낸 파일의 머리말(`kasl-swizzled …`)은 삭제하지 않습니다: `./kasl upgrade`가 그 버전과 새 버전의 차이를 표시할 때 사용합니다.
- 활성화된 모듈, 덮어쓴 빈과 부품, 설정 값의 출처는 `./kasl site conditions`로 확인합니다.

## KASL의 핵심 가치

KASL 저장소 `README.md` "KASL의 핵심 가치" 가운데 사이트 코드에 닿는 것입니다. 어떤 방법으로 만들지 정하기 어려우면 이것을 기준으로 선택하고, 기능을 설계할 때 어긋나는 것이 없는지 먼저 확인합니다.

- **법에 근거해서만 처리합니다.** 개인정보를 받는 입력란, 그것을 남기는 테이블·로그·파일은 근거(법 조문이나 본인의 동의)와 목적·보관 기간이 있을 때만 둡니다. "나중에 쓸지 몰라" 받거나 남기지 않고, 기간이 끝나면 파기합니다(방문자 폼은 `PublicForm`의 `purpose`·`retention`, 관리자 화면은 개인정보 처리 메뉴로 코어에 맡깁니다). 본인의 삭제·탈퇴 요구를 미루거나, 누군가에게 알리거나 알리지 않는 동작도 근거가 있어야 합니다. 해석에 이견이 있으면 더 엄격한 해석을 기본값으로 하고, 근거를 단정할 수 없으면 안내 문구도 단정하지 않습니다.
- **절차는 그 일을 하는 화면에서 안내합니다.** 관리자가 꼭 해야 할 일과 법적 절차는 README나 설명서에만 작성하지 않습니다. 그 화면의 안내문, 필수 입력, 기록(감사 로그)으로 안내합니다.
- **묻는 이유를 함께 표시합니다.** 입력란과 설정 질문에는 왜 묻는지와 답변에 따라 무엇이 변경되는지를 입력란 밖의 설명 글(필드 부품의 `help`)로 작성합니다. 이유를 작성할 수 없는 항목이면 묻지 않습니다.
- **법의 빈틈은 사이트 코드가 몰래 정하지 않습니다.** 판례도 해석례도 없어 어느 쪽이 맞는지 말할 수 없는 곳은 코드에 한쪽을 박지 않습니다. 그 일이 생기는 화면에서 근거와 각 선택의 결과를 보이고, 담당자가 기본값 없이 선택하게 하며, 선택한 것과 이유를 기록합니다. 코어에 그런 선택이 이미 있으면 사이트가 미리 채우거나 숨기지 않습니다.
- **품질 기준을 운영 주체의 종류로 낮추지 않습니다.** 작은 단체·비영리 사이트라도 접근성·보안·개인정보 보호는 KASL의 기준(계약 테스트, 접근성 검사, `a11y-review` 스킬) 그대로 지킵니다. 운영 주체의 종류에 따라 달라지는 것은 법적 의무의 표시와 근거 문구뿐입니다.

## 규칙

- **코어를 수정하지 않습니다.** 코어의 `internal` 패키지(`dev.isaacwell.kasl.*.internal`)와 자동 구성 패키지(`dev.isaacwell.kasl.autoconfigure`), `@ModuleApi`가 붙은 타입(KASL 모듈끼리만 사용하는 타입)을 사용하지 않습니다. 필요한 것이 없으면 KASL에 요청합니다.
- **기능 하나가 패키지 하나입니다** (`<사이트 패키지>.<기능>`). 기능 패키지끼리는 서로 참조하지 않습니다. 프론트는 `src/features/<기능>/`이고 다른 기능은 `index.ts`로만 참조합니다.
- **이름**: 기능 이름은 소문자와 붙임표(`notice`), API는 복수형(`/api/admin/notices`, `/api/public/notices`), 테이블은 단수형 snake_case(`site.notice`), 스키마 변경 파일은 `db/site/V<번호>__<기능>.sql`.
- **API 경로**는 `/api/public/**`(GET만. 예외는 아래)와 `/api/admin/**`뿐입니다(회원 모듈 `kasl-member`를 활성화한 사이트는 회원만 호출하는 `/api/member/**`도. 댓글·신고 모듈의 방문자 쓰기 API는 그 모듈이 둡니다). 관리자 API에는 `@RequiresPermission(menu, action)`을 붙입니다. `@SuperAdminOnly`·`@AuthenticatedOnly`는 사용하지 않습니다. 방문자가 개인정보를 내는 폼은 쓰기 API를 만들지 않고 `PublicForm` 빈으로 정의합니다. 저장하지 않는 계산·파일 만들기와 개인정보가 없는 투표만 `/api/public/site/` 아래에 `@PublicWrite`로 만듭니다(`.claude/kasl/docs/recipes/public-screen.md` "비회원이 쓰는 주소"). `/api` 밖에는 쓰기 주소를 두지 않습니다(앱이 시작하지 않습니다).
- **보안 설정 클래스, `@EntityScan`, `@EnableJpaRepositories`를 만들지 않습니다.** 코어의 자동 구성이 합니다. 코어의 빈은 KASL이 공개한 덮어쓸 수 있는 빈만 변경합니다(보안 빈을 변경하면 앱이 시작하지 않습니다).
- **Lombok을 사용하지 않습니다.** DTO는 record, 엔티티의 getter와 생성자는 직접 작성합니다.
- **null**: 모든 패키지에 `package-info.java`로 `@NullMarked`를 둡니다. null일 수 있는 곳만 `@Nullable`(JSpecify).
- **DB**: 실제 PostgreSQL 18만 사용합니다(H2 금지). 스키마 변경은 앱 시작 때가 아니라 `migrate` 모드에서 실행됩니다. 한 번 배포한 변경 파일은 수정하지 않습니다.
- **문구**는 코드에 직접 작성하지 않고 메시지 키로 작성합니다(백엔드는 기능마다 `messages/site/<기능>.properties`, 코어 문구의 덮어쓰기는 `messages/site.properties`, 프론트는 기능마다 `frontend/src/features/<기능>/messages.ts`, 공통 문구와 사전 합치기(`mergeMessages`)는 `frontend/src/i18n.ts`). 값 뒤의 조사는 `{name}을(를)`, `{name}(으)로`처럼 두 표기를 작성하면 값을 끼워 넣을 때 하나로 골라집니다(백엔드·프론트 모두). 관리자 화면에는 종류 키(`notice`)·언어 코드(`en`)·번호를 그대로 표시하지 않습니다: 기능의 종류에는 이름의 메시지 키를 줍니다(`ContentType.of(…, "site.<기능>.label", …)`, 신고 대상은 `ReportTarget.nameKey()`와 목록에 표시될 `title(id)`, 보류 종류는 `RetentionHoldType.of(…, 키)`). 관리자 화면 코드는 종류를 `useTypeName()`, 언어를 `languageName()`(`@isaacwell/kasl/admin`)을 사용해 이름으로 변환해 표시합니다.
- **관리자 목록 표의 줄바꿈**: `DataTable`의 날짜·시각·IP·상태·종류·사람 이름 열은 `nowrap: true`, 건수 열은 `align: 'end'`, 상태 배지 하나뿐인 열은 `align: 'center'`. 긴 글의 열에는 `nowrap`을 지정하지 않습니다. 자세한 것은 `.claude/kasl/docs/recipes/admin-screen.md` "목록".
- **위젯을 직접 만들지 않습니다.** 아코디언, 탭, 대화상자, 콤보박스, 메뉴 같은 WAI-ARIA APG 패턴은 `.claude/kasl/docs/recipes/components.md`의 부품 목록에서 선택합니다: 기본 모양은 `@isaacwell/kasl/ui`(토큰으로 사이트 모양이 입혀집니다), 모양을 크게 변경할 때는 `@isaacwell/kasl/headless`의 동작 부품에 클래스를 줍니다. 목록에 없는 패턴이 필요하면 만들지 말고 KASL에 요청합니다(키보드·화면 낭독기 동작을 사이트마다 다시 검증하지 않게).
- **폼은 `onSubmit`만 믿지 않습니다.** 고정 페이지(`render: 'prerender'`)는 HTML이 스크립트보다 먼저 보여, 그 사이에 [로그인]이나 Enter를 누르면 `onSubmit`이 실행되지 않고 브라우저가 폼을 직접 보냅니다. `<form>`에 `method`가 없으면 GET이라 비밀번호와 개인정보가 주소에 실려 방문 기록과 서버 로그에 남습니다. `@isaacwell/kasl/ui`의 `Form`과 `<Button type="submit">`을 사용하면 스스로 차단합니다. `<form>`을 직접 사용하면 고정 페이지가 아니어도 `method="post"`를 적고, 고정 페이지에서는 보내기 버튼에 `disabled={!useHydrated()}`(`@isaacwell/kasl/site`)도 지정합니다(고정 페이지에서 누락하면 빌드가 실패합니다). 주소에 남아도 되는 검색 폼만 `method="get"`입니다. 값은 `useState`가 아니라 `useForm`(`@isaacwell/kasl/headless`)에 둡니다: 준비되기 전에 입력한 값이 사라지지 않습니다. 자세한 것은 `.claude/kasl/docs/recipes/public-screen.md` "고정 페이지".
- **대화상자를 접근성 때문에 피하지 않습니다.** 글·회원처럼 수가 늘어나는 것을 찾아 선택하는 일은 대화상자 안의 검색과 표(전체 건수, 페이지 이동)로 만듭니다. 목록과 등록 폼은 한 화면에 이어 붙이지 않고, 입력란이 적으면 대화상자, 많거나 본문이 있으면 별도 화면으로 나눕니다. 페이지를 열 때 자동으로 뜨는 대화상자는 만들지 않습니다. 기준은 `.claude/kasl/docs/recipes/components.md` "대화상자, 별도 화면, 탭 가운데 고르기".
- **화면을 아래로만 늘리지 않습니다.** 구역을 추가하기 전에 나눌 수 있는지 확인합니다. 주제가 다른 구역이 셋 이상이거나, 목록이 둘 이상 이어지거나, 1280×800에서 세 번 넘게 스크롤해야 하면 탭(`Tabs`)이나 별도 화면으로 나눕니다. 선택한 탭은 주소에 남기고, 처리할 일이나 오류가 있는 탭은 이름에 글자로 알리고, 긴 목록에는 검색과 페이지 이동을 둡니다. 기준은 같은 문서의 "긴 화면은 탭으로 나누기".
- **프론트**: 사이트는 `src/site.ts`(`defineSite`) 하나로 선언합니다. 기능의 공개 쪽은 `src/features/<기능>/index.ts`가 `export default defineFeature({ id, routes })`로 내보내고 `site.ts`의 `features`에 추가합니다. 관리자 쪽은 `src/features/<기능>/admin/index.ts`가 `export default defineFeatureAdmin({ nav, routes, translations })`로 내보내면 폴더로 자동으로 등록됩니다. 선택 모듈은 `site.ts`의 `modules`(`board()`, `moderation()`, `member()`, `comment()`, `ai()`)와 백엔드 의존성을 함께 변경합니다(회원·댓글 모듈은 신고 모듈 `kasl-moderation`을 데려오므로 `moderation()`도 추가합니다). 기능의 상세 화면에 댓글을 붙이려면 본문 뒤에 `<ContentEnd type="<종류>" id={id} />`를 두고 백엔드에 `CommentTarget.of(콘텐츠 종류)` 빈을 추가합니다(글 종류에 대한 사실, 곧 공개 범위·공개 검색·번역 만들기는 `ContentType` 등록 한 곳에 붙이고 다른 곳에 다시 작성하지 않습니다. 공개 범위는 `publicContent()`·`publicContentWithSearch()`·`membersOnly(…)` 가운데 반드시 선택합니다. 댓글 화면은 공개 범위를 백엔드에서 받으므로 `comment()`에 따로 지정하지 않습니다). 주 메뉴는 라우트의 `menu`나 `defineSite({ menu })`로 지정합니다. 관리자 메뉴의 묶음과 순서는 프론트가 아니라 백엔드의 `AdminMenu.site(키, 이름 키, AdminMenuGroup.묶음, 동작…).withOrder(n)`이 정합니다(묶음은 역할 편집 화면의 권한 표도 따릅니다. 프론트 메뉴 항목에 `group`을 지정하지 않습니다). `render: 'server'` 라우트의 `path`는 백엔드 `PublicPageProvider`의 패턴과 같은 글자여야 하고(`test/kasl.test.ts`의 `kaslSuites({ sitePatterns })`에 추가합니다), 화면이 호출하는 공개 API 주소는 서버가 첫 HTML에 실은 초기 데이터의 주소와 같은 글자여야 합니다(다르면 API를 다시 호출합니다). 관리자 편집 폼은 `AdminForm`으로 만듭니다. 공개 화면 코드는 관리자 코드(`admin/`, `@isaacwell/kasl/admin`)를 가져오지 않습니다. 라우트마다 제목과 `render`(`server`·`prerender`)를 지정합니다. 공개 앱 레이아웃·라우트 도구(`PageHeading`, `useApiUrl`, `useLocalePath`, `usePageTitle`, `DataSection`, 슬롯 이미지 `Image` 등)는 `@isaacwell/kasl/site`, 동작 부품과 문구(`useT`)는 `@isaacwell/kasl/headless`, 서버 검증 오류를 폼 오류로 변환하는 `fieldErrorsFromApi`는 `@isaacwell/kasl/api`에서 가져옵니다. 부품은 `@isaacwell/kasl/site-ui`에서 가져오고 토큰만 사용합니다(색 값을 직접 작성하지 않습니다. 토큰을 변경하려면 `src/ui/tokens.css`에 변경할 변수만 작성합니다). 버튼·입력란·알림 상자·입력란 오류·대화상자·페이지 이동의 모양은 관리자 화면과 같은 원천입니다: 공개 화면의 클래스(`primaryButtonClass`·`subtleButtonClass`·`dangerButtonClass`·`inputClass`·`alertClass`·`noticeBoxClass`·`fieldErrorClass`, `site-ui`)를 사용하거나 기본 UI 부품(`Button`·`TextField`·`Notice`·`Dialog`, `@isaacwell/kasl/ui`)을 사용합니다. 버튼·입력란·알림의 모양을 화면마다 클래스로 새로 작성하지 않습니다. 알림 상자에는 `ToneIcon`을, 입력란 오류에는 `FieldErrorIcon`을 첫 자식으로 둡니다(뜻을 색만으로 전하지 않습니다). `src/generated/`의 파일은 직접 수정하지 않습니다. API 타입은 `src/generated/site-api.ts`에서 가져와 기능의 `types.ts`에서 이름을 붙입니다.
- **테스트**: 기능의 테스트는 유형에 맞는 계약 테스트를 상속합니다. 사이트 공통 계약 테스트는 빌드가 만들어 추가합니다(`./kasl test unit backend`가 "KASL 계약 테스트 N개를 더함"을 알립니다). 인증을 우회하지 않습니다. 테스트를 삭제하거나 비활성화하지 않습니다. 다시 시도해서 통과시키지 않습니다.
- **직접 삭제하거나 숨기는 기능**(코어의 공개 상태·휴지통·파일을 거치지 않는 것)은 같은 트랜잭션에서 `ReplayLog.record`를 호출하고 `ReplayHandler`를 등록합니다. 기록에 이름·이메일·사유 같은 값을 포함하지 않습니다.
- **문체**: 문서는 합니다체로, 코드 주석과 테스트 이름은 평서체(한다체)로 작성합니다.
- **비밀 값**을 저장소에 저장하지 않습니다.

새 기능은 `new-feature` 스킬(`.claude/skills/new-feature/`)의 순서로 만듭니다: `./kasl new feature <기능> --type post|ordered|page`가 샘플을 복사하고 이름을 변경합니다. 기준은 이 사이트의 KASL 버전의 레시피 사본(`.claude/kasl/docs/recipes/`: 하려는 일로 사용할 것과 샘플을 찾는 `common-tasks.md`, 유형별 백엔드, `admin-screen.md`, `public-screen.md`, `components.md`, `modules.md`, 외부 업체의 API를 호출하는 기능은 `external-services.md`, `overrides.md`, `checks.md`)입니다. 레시피가 가리키는 샘플(`build/kasl-samples/…`)은 `./kasl extract samples`가 저장소 안에 꺼냅니다(커밋하지 않습니다. 저장소 폴더 밖에서 찾지 않습니다). 사이트를 실행하고, 개발·테스트하고, 버전을 업그레이드하고, 배포하는 순서는 `.claude/kasl/docs/site-guide/`(`new-site.md`, `develop.md`, `testing.md`, `upgrade.md`, `release-deploy.md`, `opening-checklist.md`, 판매하는 사이트는 `selling.md`, 자체 PostgreSQL에 붙을 때는 `external-postgresql.md`, 명령 치트 시트는 `commands.md`)에 있습니다. 사본에 없는 KASL 문서(운영 환경 조건 등)는 사본의 글에 "KASL 저장소 `docs/…`"로 기재되어 있고, 이 사이트의 `kaslVersion` 태그의 KASL 저장소에 있습니다.
