---
name: new-feature
description: KASL 사이트에 새 기능(게시물형, 정렬 목록형, 단일 페이지형)을 더합니다. 견본을 복사해 이름을 바꾸고 필드를 채운 뒤 검증합니다. "공지 기능 만들어 줘", "교역자 소개 추가", "인사말 페이지 추가" 같은 요청에 씁니다.
---

# 새 기능 만들기

기능은 처음부터 작성하지 않습니다. 유형에 맞는 샘플을 복사해 이름을 변경하고 필드를 채웁니다. 기준은 KASL의 레시피 문서입니다: 이 사이트의 KASL 버전의 사본이 `.claude/kasl/docs/recipes/`에 있습니다(사이트 안내는 `.claude/kasl/docs/site-guide/`). 샘플은 KASL의 데모 사이트이고, `./kasl extract samples`가 이 버전의 샘플을 저장소 안의 `build/kasl-samples/`에 꺼냅니다(레시피의 `build/kasl-samples/…` 경로가 그 자리입니다. 커밋하지 않습니다). 이 스킬과 레시피가 다르면 레시피가 맞습니다.

| 레시피 | 내용 |
| --- | --- |
| `.claude/kasl/docs/recipes/common-tasks.md` | 하려는 일로 사용할 타입과 부품, 샘플, 설명을 찾는 색인. 직접 만들기 전에 먼저 확인합니다 |
| `.claude/kasl/docs/recipes/README.md` | 유형, 백엔드의 공통 규칙, 이름, 첫 HTML, 개인정보 메뉴와 정보주체의 종류, 공개 검색, 다시 적용 기록, 테스트, 순서 |
| `.claude/kasl/docs/recipes/post.md`, `ordered.md`, `page.md` | 유형별 스키마, 등록, API의 표준 모양, 번역 만들기 |
| `.claude/kasl/docs/recipes/admin-screen.md` | 관리자 화면: 목록, 편집, 공개 상태, 미리보기, 첨부, 이미지 자리, 휴지통 연결, 저장 실패와 409, 이탈 경고 |
| `.claude/kasl/docs/recipes/public-screen.md` | 공개 화면: 라우트와 `PublicPageProvider`, 초기 데이터의 주소 규칙, 쪽·검색, 404, 제목, 고정 페이지, 팝업존, 공개 폼 |
| `.claude/kasl/docs/recipes/modules.md` | 선택 모듈(게시판, 회원, 댓글, 신고, AI) 활성화, 회원만 열람하는 콘텐츠 |
| `.claude/kasl/docs/recipes/external-services.md` | 외부 업체의 API를 호출하는 기능: 외부 주소의 연결 확인, 운영에 꼭 있어야 하는 비밀 값, 업체에 넘기는 개인정보 |
| `.claude/kasl/docs/recipes/inbound-calls.md` | 외부 업체의 서버가 보내는 요청(웹훅) 받기: 서명이나 조회로 확인하기, 중복 처리 방지, 계약 테스트, 비밀 값 |
| `.claude/kasl/docs/recipes/public-api-clients.md` | 다른 서버에서 공개 API 호출하기: 서버 호출자의 별도 횟수 제한과 비밀 값, 조회수 |
| `.claude/kasl/docs/recipes/overrides.md` | KASL 기본값을 변경하는 자리(배치, 토큰, 진입 HTML, 덮어쓸 수 있는 빈), `./kasl site customize` |
| `.claude/kasl/docs/recipes/checks.md` | API 타입 생성, 검사 순서, 실행해서 확인, E2E |

## 0. 먼저 정할 것

만들기 전에 아래를 `docs/features.md`에 작성하고 사용자에게 확인받습니다.

- 유형: 게시물형(목록 + 상세, 공개 상태) / 정렬 목록형(개수가 적고 순서를 직접 정함) / 단일 페이지형(레코드 하나) / 설정형(테이블 없이 설정 키만)
- 평범한 게시판(제목, 본문, 첨부, 분류)이면 기능을 만들지 않고 기본 게시판(`kasl-board`)의 설정 `kasl.board.boards`와 메뉴(`{ board: '<slug>' }`)에 추가합니다(`modules.md` "기본 게시판")
- 필드와 필수 여부, 이미지 자리와 슬롯, 첨부 여부
- 기능 이름(소문자와 붙임표, 예: `notice`)과 API 이름(복수형, 예: `notices`), 공개 화면의 주소(예: `/notices`, `/notices/:id`)
- 권한: 메뉴의 동작(조회·등록·수정·삭제), 관리자 메뉴의 묶음(콘텐츠, 소통·접수, 설정 등), 메뉴의 순서, 개인정보를 다루는지
- 개인정보를 다루면 항목마다 받는 이유와 근거(법 조문이나 동의), 보관 기간. 작성할 수 없는 항목은 받지 않습니다. 정한 내용은 코드의 `PersonalDataProcessing` 선언으로 옮기고, 그 글이 개인정보 처리방침에 그대로 들어갑니다(아래 2의 4)
- 방문자가 개인정보를 내는 폼이면 기능이 아니라 공개 폼(`PublicForm`)입니다(`public-screen.md` "공개 폼")
- 회원만 열람하는 내용인지(`modules.md` "회원만 보는 콘텐츠"), 번역 만들기와 공개 검색에 넣을지
- 게시물형이면 조회수·태그·RSS를 둘지. 샘플에 모두 활성화되어 있습니다. 사용하지 않으면 삭제할 것: 조회수는 서비스의 `viewCounts`, 공개 상세 응답과 화면의 `views`, `…ViewCountTest`. 태그는 서비스·요청·응답의 `tags`와 `post.md` "태그" 표의 자리(API, 라우트, 화면), 테스트의 `hasTags()`. RSS는 `…Feed`, 서비스의 `findPublishedForFeed`, 테스트의 `hasRssFeed()`
- 모든 언어로 제공하는지, 일부 언어로만 제공하는지(라우트의 `locales`, `public-screen.md` "제공하는 언어")

고정된 소개 페이지(DB 내용이 없고 애니메이션이 있는 페이지)는 기능이 아닙니다. 프론트의 `src/pages/<이름>/`에 두고 `render: "prerender"`로 등록합니다. 프리렌더가 실패하면 그 페이지가 브라우저 전용 API(`window`, `document`)를 그리는 중에 호출하는지 확인합니다. 그런 코드는 `useEffect` 안으로 옮깁니다. 고정 페이지에 폼을 두면 `.claude/kasl/KASL.md`의 "폼은 `onSubmit`만 믿지 않습니다"를 따릅니다. 고정 페이지에 서버 데이터(팝업존, 폼)를 추가할 때는 그 부분을 `DataSection` 안에 둡니다. 한 언어로만 내는 고정 페이지는 라우트에 `locales: ['ko']`를 지정합니다(샘플: `build/kasl-samples/frontend/src/site.ts`의 `/history`).

## 1. 견본 복사와 이름 바꾸기

`./kasl new feature <기능> --type post|ordered|page`가 유형의 샘플을 복사하고 이름을 모두 변경합니다(Windows는 `.\kasl.cmd new feature …`). 직접 복사하지 않습니다.

- 변경하는 형태: 클래스·타입(`ExamplePost` → `Notice`), 변수·함수(`examplePost`), 기능 이름·문구 키·주소·폴더(`example-post`, `site.example-post.`, `/example-posts`), 테이블(`example_post`), 상수(`EXAMPLE_POST`), 자바 패키지와 경로(`org.example.demo.examplepost` → `<사이트 패키지>.<기능>`, 시작 클래스 이름도), 스키마 변경 파일(`V<사이트의 다음 번호>__<기능>.sql`). 복수형은 `s`가 그대로 붙습니다(`/notices`). 맞지 않는 복수형은 수정합니다.
- 만드는 것: 백엔드 패키지와 테스트, 스키마 변경 파일, 문구 파일(활성화한 언어만), 프론트 기능 폴더, 화면 테스트(`frontend/test/<기능>.test.tsx`, 없으면 도우미 `test/fixtures.tsx`도).
- 댓글 모듈(`kasl-comment`)을 활성화하지 않은 사이트에서는 게시물형의 댓글 연결과 그 테스트를 복사하지 않습니다. 회원 모듈 없이 댓글 모듈만 활성화했으면 댓글의 기본값을 비회원만(`GUESTS`)으로 변경합니다.
- 이미 있는 이름(폴더, 파일, 같은 이름의 스키마 변경 파일, 같은 테이블을 만드는 스키마 변경 파일)이면 아무것도 작성하지 않고 중단됩니다. 다른 이름을 선택하거나 사용자에게 묻습니다.
- 끝에 남은 일(등록 줄, 글 수정, 메뉴 순서, 검증 순서)을 알립니다. 그대로 따릅니다. "샘플의 이름이 남았습니다"나 "샘플의 글이 남았습니다"가 표시되면 그 자리를 수정합니다.

## 2. 백엔드

| 유형 | 샘플 패키지(`build/kasl-samples/backend/src/main/java/org/example/demo/`) | 레시피 |
| --- | --- | --- |
| 게시물형 | `examplepost` | `.claude/kasl/docs/recipes/post.md` |
| 정렬 목록형 | `exampleordered` | `.claude/kasl/docs/recipes/ordered.md` |
| 단일 페이지형 | `examplepage` | `.claude/kasl/docs/recipes/page.md` |

1. 스키마 변경 파일(`db/site/V<다음 번호>__<기능>.sql`, 명령이 만들었습니다)을 수정합니다. 테이블 이름은 단수형입니다. 샘플의 공통 열(`BaseEntity`, `Publishable`, 휴지통)은 그대로 두고 기능의 필드를 추가합니다. 이미 적용된 변경 파일은 수정하지 않습니다.
2. 이름은 명령이 변경했습니다(클래스, 기능 이름, 테이블, API 주소, 공개 화면의 주소(`…PublicPages`의 패턴), 문구 키). 주소의 복수형만 확인합니다.
3. 필드를 채웁니다: 엔티티, 요청·응답 record(`…Dtos`)와 검증 애너테이션, 서비스의 대입, 리포지토리의 조회. 값의 목록이 정해진 응답 항목은 enum으로 냅니다.
4. 등록 클래스(`…Feature`)를 수정합니다: 메뉴 키·콘텐츠 종류·파일 소유자 종류는 모두 기능 이름입니다. 관리자 메뉴의 묶음은 `AdminMenu.site(…)`의 셋째 값 `AdminMenuGroup`으로 선택합니다: 글·콘텐츠는 `CONTENT`, 방문자의 신청·접수를 처리하는 기능은 `ENGAGEMENT`, 설정 화면은 `SETTINGS`(개인정보 보호 업무는 `PRIVACY`, 계정·기록 점검은 `SECURITY`). 왼쪽 메뉴와 역할 편집 화면의 권한 표가 모두 이 값을 따르므로 프론트 메뉴 항목에는 묶음(`group`)을 지정하지 않습니다(지정하면 타입 오류). 메뉴의 순서는 `.withOrder(n)`으로 정합니다(프론트에서 정하지 못합니다). 콘텐츠 종류의 공개 범위를 선택합니다: 누구나 열람하는 글은 `publicContent()`(공개 검색에 추가하면 `publicContentWithSearch()`), 회원만 열람하는 글은 `membersOnly(권한 판단)`(그 글의 API는 `/api/member/<기능>`, 화면 주소는 `MemberOnlyPages`에 둡니다. 공개 API·`/api` 밖의 요청·첫 HTML·sitemap·RSS에서 그 테이블을 읽으면 JPA든 `JdbcClient`든 코어가 404로 차단하고 ERROR 로그를 남깁니다. 다른 스레드로 넘기는 읽기는 `@Async`로만, Spring Cache와 직접 만든 `DataSource`는 사용하지 않습니다(경계 규칙)). 번역 만들기를 사용하지 않으면 `withTranslation(…)`을 삭제합니다. 댓글·번역은 이 등록을 읽으므로 공개 범위나 종류 이름을 다른 곳에 다시 작성하지 않습니다(`.claude/kasl/docs/recipes/README.md` "공개 범위와 공개 검색"). `@RequiresPermission(menu)`의 키가 등록한 메뉴와 다르면 앱이 시작하지 않습니다.
   회원이 사용하는 기능이면 회원이 자기 글을 삭제하는 주소에 `@CurrentMember(whileTermsUnagreed = true)`를 붙입니다(작성·수정에는 붙이지 않습니다. `.claude/kasl/docs/recipes/modules.md` "회원").
   회원이 글을 작성하는 기능이면 `MemberContentHandler`의 `ownContentNameKey`·`ownContent`·`deleteOwn`도 구현합니다: 이용이 정지된 회원이 로그인 화면에서 자기 글을 삭제하는 길입니다. `deleteOwn`은 회원이 직접 삭제할 때 사용하는 서비스 메소드를 그대로 호출합니다(`.claude/kasl/docs/recipes/modules.md` "회원").
   회원이 올린 글을 관리자가 숨기거나 삭제하는 기능을 만들면 사유를 받고 작성자에게 이메일로 알립니다(이용약관 초안 제12조 ⑧).
   스키마 변경 파일로 만든 테이블마다 보관 성격을 `RetentionTables` 빈으로 선언합니다(`.claude/kasl/docs/recipes/modules.md` "테이블의 보관 성격"). 콘텐츠 종류의 엔티티 테이블은 자동으로 선언되므로 작성하지 않습니다. 그 밖의 테이블은 콘텐츠에 딸렸으면 `contentOf(콘텐츠 종류, "site.<테이블>")`, 기한·본인 삭제로 삭제하는 개인정보·글이면 보류 종류를 등록하고 `heldBy(보류 종류 빈, …)`, 보류할 것이 없으면 `notHeld("이유", …)`. 누락하면 앱이 시작하지 않습니다. 개인정보나 회원의 글을 저장하면(`heldBy`로 선언하거나 `DataSubjectKind`를 등록하면 반드시) `PersonalDataProcessing` 빈도 등록하고 문구 파일에 목적, 항목, 보유 기간을 한국어로 작성합니다. 글은 실제로 저장하는 열과 삭제 동작을 확인하고 작성합니다(`.claude/kasl/docs/recipes/README.md` "처리방침에 처리 내용 선언하기"). 누락하면 앱이 시작하지 않고 없는 선언이나 문구의 키를 알립니다. 보류 종류에는 사본을 내주는 쪽(`HoldSnapshotSource`: 대상의 지금 내용과, 회원이 작성하는 글이면 `MemberAuthored.by`)을 함께 넘기고 `HoldSnapshotContractTest`를 상속한 테스트를 둡니다. 본인의 수정·삭제는 보류를 확인하지 않습니다(보류는 걸 때 사본을 뜹니다). 회원·방문자가 작성하는 글을 신고 대상(`ReportTarget`)으로 하면 `editPolicy()`를 밝히고, 수정하는 경로마다 행을 잠근 뒤 `ReportEdits.check`를 호출하고 `ReportEditContractTest`를 상속한 테스트를 둡니다. 개인정보 노출 점검(`ExposureSource`)에 등록하면 숨긴 글의 자리에 숨긴 사실만 남기고 `ExposureHiddenContractTest`를 상속한 테스트를 둡니다. 예시는 데모의 `memberpost`(`MemberPostService.update`·`get`, `MemberPostHoldSnapshots`, 세 계약 테스트)입니다(`modules.md` "보류 중의 본인 수정·삭제"·"신고 처리 중의 수정"·"개인정보 노출로 숨긴 글의 자리").
5. 문구 파일(`messages/site/<기능>.properties`와 활성화한 언어의 `_<언어>`, 명령이 키를 `site.<기능>.`으로 변경해 복사했습니다)의 샘플 글을 수정합니다(메뉴 이름, 종류 이름, 감사 기록의 작업 이름. 활성화한 언어마다). 앱이 `messages/site/`의 파일을 자동으로 읽으므로 등록할 곳은 없습니다. 파일 이름에 `_`를 사용하지 않습니다(`_` 뒤는 언어로 읽습니다). 같은 키가 다른 문구 파일에도 있으면 빌드(`checkKaslMessages`)가 실패합니다. 활성화한 언어(기본 언어 제외)마다 `_<언어>` 파일을 둡니다: 없으면 앱이 시작할 때 WARN을 남깁니다.
6. 테스트 클래스(명령이 복사했습니다)의 요청 모양을 필드에 맞게 수정합니다. 계약 테스트를 상속한 채로 둡니다. 기능 고유의 규칙이 있으면 그 테스트만 추가합니다.

   게시물형 샘플에는 이 샘플만의 항목인 행사 날짜와 장소(`startsOn`·`endsOn`·`venue`)가 있습니다. 기능에 필요 없으면 아래 자리에서 삭제하고, 다른 항목이 필요하면 같은 자리에서 변경합니다. 파일마다 삭제할 것은 `.claude/kasl/docs/recipes/post.md` "샘플에만 있는 항목"의 표에 있습니다.

   | 층 | 삭제할 자리 |
   | --- | --- |
   | 스키마 변경 파일 | `starts_on`·`ends_on`·`venue` 열, `…_dates_ck` 제약 |
   | 백엔드 | 엔티티, `…Dtos`, `…Service`(`requireEventDates`, `feedSummary`, 번역 글), `…EventTexts`(파일째), `…PublicPages`의 `withText` |
   | 문구 | `messages/site/<기능>*.properties`와 `messages.ts`의 `event.*`, `error.ends-before-starts`, `field.startsOn*`·`field.endsOn*`·`field.venue*` |
   | 프론트 | `…Event.tsx`(파일째), `index.ts`의 내보내기, 상세·목록·태그별 목록, 관리자 목록의 열, 편집 화면의 입력란과 검증 |
   | 테스트 | 백엔드 요청의 세 값과 `EventTest`, `frontend/test/<기능>.test.tsx` |

변경하면 안 되는 것:

- 파일을 가리키는 열을 만들지 않습니다. 파일은 `Owner.of("<기능>", id)`로 연결합니다.
- 엔티티에 공개 상태를 변경하는 메소드를 만들지 않습니다. `publishing.change`, `publishing.apply`만 사용합니다.
- 요청의 HTML을 엔티티에 바로 설정하지 않습니다. `bodies.save`가 돌려준 저장본만 설정하고, 응답에는 `bodies.render`의 출력본을 포함합니다. 응답 record의 본문은 타입이 `RenderedHtml`이고 이름이 `renderedHtml`입니다(편집 화면에 주는 저장본은 `body`). `String`으로 변경하거나, 문자열을 `RenderedHtml`로 단언하지 않습니다.
- 공개용 조회에서 상태(`PUBLISHED`)와 언어 조건을 제외하지 않습니다. 첫 HTML(`…PublicPages`)은 공개 API와 같은 서비스 메소드를 호출합니다.
- 초기 데이터의 주소는 `request.apiUrl(…)`로 만듭니다. 글자로 이어 붙이지 않습니다.
- `@SQLRestriction("deleted_at is null")`을 삭제하지 않습니다.
- 코어의 `internal` 패키지와 다른 기능의 패키지를 가져오지 않습니다. 코어를 수정하지 않습니다.
- `@SuperAdminOnly`, `@AuthenticatedOnly`를 사용하지 않습니다. `@RequiresPermission(menu, action)`만 사용합니다.
- 보안 설정 클래스, `@EntityScan`, `@EnableJpaRepositories`를 만들지 않습니다.
- 휴지통을 거치지 않고 행을 직접 삭제하거나 숨기면 다시 적용 기록(`ReplayLog.record`)과 처리기(`ReplayHandler`)를 둡니다. 기록에 이름·이메일·사유 같은 값을 포함하지 않습니다(`README.md` "다시 적용 기록").
- 사람의 정보를 표시하는 메뉴는 `withPersonalData()`로 등록하고 응답이 `PersonalDataView`를 구현합니다(`README.md` "개인정보를 다루는 메뉴").

여기까지 하고 `./kasl test unit backend`를 실행합니다. 백엔드의 테스트가 통과해야 API 명세(`backend/build/openapi/site.json`)가 생성됩니다. 프론트는 아직 수정하지 않았으므로 전체 `./kasl build`는 5단계에서 실행합니다.

## 3. API 타입

1. `./kasl build backend`(백엔드 검사 뒤 API 타입을 다시 만듭니다. 프론트 검사는 하지 않습니다). `src/generated/site-api.ts`가 변경되고 끝에 알립니다. 직접 수정하지 않고 함께 커밋합니다.
2. 기능의 `types.ts`에서 생성 타입에 이름을 붙입니다. 응답과 요청의 타입을 직접 다시 작성하지 않습니다.

## 4. 프론트엔드

`src/features/<기능>/`는 명령이 샘플 폴더(`example-post`, `example-ordered`, `example-page`)를 복사해 이름을 변경해 두었습니다. 아래를 확인하고 필드를 채웁니다.

공개 화면 (`.claude/kasl/docs/recipes/public-screen.md`):

1. `api.ts`: 공개 API의 주소와 공개 화면의 주소. **서버가 첫 HTML에 싣는 초기 데이터의 주소와 같은 글자**여야 합니다(목록은 `page`를 1페이지에도 포함하고, `q`는 검색어가 있을 때만, `size`는 포함하지 않습니다). 다르면 화면이 API를 다시 호출합니다.
2. 화면: 조회는 `useQuery(apiQuery<타입>(apiUrl(주소)))`(`apiUrl`은 `useApiUrl()`), 링크는 `useLocalePath()`. 없는 글은 404 화면, 불러오는 중 화면에는 `<h1>`을 두지 않습니다.
   언어 열이 없는 내용(정렬 목록형의 목록)은 샘플처럼 `SingleLanguageContent`(`@isaacwell/kasl/site-ui`)로 감쌉니다: 다른 언어의 화면에서 한 언어로만 있다고 알리고 내용의 `lang`을 지정합니다. 기본 언어의 화면에서는 자식만 그립니다.
3. `index.ts`: 라우트마다 `path`(백엔드 `…PublicPages`의 패턴과 같은 글자), `render: 'server'`, `title`(고정 문구나 `dataTitle`)을 지정합니다. 일부 언어로만 내는 기능이면 `locales: ['ko']`처럼 제공 언어를 지정합니다(없으면 활성화한 언어 전부. 다른 언어의 주소는 그 언어로 옮겨 가 안내되고, 메뉴·sitemap·hreflang에서 제외됩니다). 미리보기가 사용할 공개 상세 부품도 여기서 내보냅니다.
   목록이 검색을 받으면 화면에서 `useSearchTitle(q)`, 백엔드 `…PublicPages`에서 `PageMeta.withSearch(q)`를 함께 호출합니다(제목 "'검색어' 검색 결과 - 목록"과 색인 제외).
   목록의 주소에 자리 값이 있으면(`/groups/:slug` 같은 묶음별 목록) 화면에서 `usePagedTitle()`, 백엔드에서 `PageMeta.withPaging()`을 함께 호출합니다(2페이지부터 제목 "목록 2쪽"). 자리 값이 없는 목록(`/notices`)은 호출하지 않아도 붙습니다.
   파일 끝에서 기능을 `export default defineFeature({ id: '<기능>', routes })`(`@isaacwell/kasl/site`)로 내보냅니다. `id`는 기능 폴더의 이름과 같습니다.
4. `src/site.ts`의 `features`에 한 줄(`import notice from './features/notice/index.ts'`). 주 메뉴에 넣으려면 목록 라우트에 `menu`(사전의 메뉴 이름)를 지정합니다. `defineSite({ menu })`로 메뉴를 직접 지정하는 사이트는 그 목록에 한 줄(라우트가 지금 언어로 제공하지 않으면 메뉴가 자동으로 제외합니다). `test/kasl.test.ts`의 `kaslSuites({ sitePatterns })`에 새 `server` 라우트의 패턴을 추가합니다(백엔드 `…PublicPages`의 패턴과 같은 글자).

관리자 화면 (`.claude/kasl/docs/recipes/admin-screen.md`):

1. `admin/api.ts`: 화면의 주소와 관리자 API의 호출. 클라이언트는 `useAuth().client`.
2. 목록: `useListParams`, `DataTable`(또는 정렬 목록형의 `ReorderList`·`useReorderSave`), `MoveToTrashDialog`, `useCan`. 표의 열은 관리자 목록 표의 줄바꿈 규칙을 따릅니다: 날짜·시각·IP·상태·종류·사람 이름 열은 `nowrap: true`로 줄바꿈하지 않고, 건수 열은 `align: 'end'`(끝 정렬), 상태 배지 하나뿐인 열은 `align: 'center'`입니다. 제목·내용처럼 긴 글의 열에는 `nowrap`을 지정하지 않습니다(단어 가운데에서 줄을 나누지 않는 것은 `DataTable`이 합니다). 샘플 목록의 상태·언어·수정 시각 열이 예시입니다.
   언어가 있는 글(`Publishable`)의 목록은 언어 열과 언어 필터를 샘플처럼 붙입니다: `useListLocales()`가 언어 열을 그릴지(`shown`, 사이트 언어가 하나면 거짓)와 언어 이름(`label`)을 주고, 필터 줄(`FilterBar`)에 `LocaleFilterField`를 둡니다(값은 주소의 `?locale=`, [적용]으로 변경됩니다). 관리자 목록 API는 `@RequestParam(name = KaslLocales.LOCALE_PARAMETER, required = false)`로 받아 `KaslLocales.filterTag(…)`로 읽고, 비었으면 모든 언어입니다(샘플의 `ExamplePostAdminController`·`ExamplePostService.find`).
3. 편집: `AdminForm`(맨 `<form>`을 사용하지 않습니다)과 `useForm`, 본문 `BodyField`, 첨부 `AttachmentsField`, 이미지 자리 `ImageSlotField`, 저장 실패 `useSaveFailure`(저장 버튼 아래 상태 줄 `useActionStatus`를 함께 줍니다)와 `ConflictNotice`, 상태 줄이 없는 동작의 실패 `useShowFailure`(실패를 `useNotify`로 알리지 않습니다), 이탈 경고 `useLeaveGuard`, 공개 상태 `PublishPanel`. 공개 상태가 있는 기능은 샘플처럼 맨 위 요약 줄 `EditSummary`, 두 단 배치 `EditLayout`(`AdminForm wide` 안: 본문 단(분류와 새 글의 언어는 제목 앞), "게시 설정" 단에 `PublishPanel`·태그·`PostCommentStatusSlot`, 저장 줄), [저장하고 공개] 버튼(`usePublishAfterSave`)을 그대로 둡니다. 본문 편집기 위의 제목은 `width="wide"`, 짧은 입력란은 `width`(`sm`·`md`·`lg`)와 `FieldRow`, 긴 폼은 `FormSection`으로 나눕니다(`.claude/kasl/docs/recipes/admin-screen.md` "폼"). 편집 화면은 자기만의 쿼리 키와 `staleTime: Infinity`·`gcTime: 0`으로 글을 읽습니다. 폼 값의 키는 요청의 필드 이름과 같게 둡니다.
4. 미리보기: `/preview/<기능>/:id`, `PreviewFrame` 안에 공개 상세 부품(`../index.ts`가 내보낸 것).
5. 관리자 화면의 코어 문구는 `useKaslAdminT()`(`@isaacwell/kasl/admin`)로 읽습니다(공개 화면의 `useKaslT()`에는 관리자 문구가 없습니다). 선택 모듈(게시판·회원·AI)의 문구는 그 모듈의 훅(`useMemberT()`·`useBoardT()`·`useAiT()`, 관리자 화면은 `…/admin`의 `useMemberAdminT()` 등)으로 읽습니다: 사전은 모듈이 갖고 사이트가 등록하지 않습니다.
6. `admin/index.ts`: 라우트(제목과 `menu`)와 메뉴 항목을 `export default defineFeatureAdmin({ nav, routes, translations })`(`@isaacwell/kasl/site/admin`)로 내보냅니다. 등록은 자동으로 됩니다(관리자 진입 파일이 기능 폴더 이름으로 찾습니다). 번역 만들기를 사용하면 번역 종류를 `translations`에 추가합니다.

공통:

- 화면을 나누는 방법은 `.claude/kasl/docs/recipes/components.md` "대화상자, 별도 화면, 탭 가운데 고르기"를 따릅니다: 목록과 등록·수정 폼을 한 화면에 이어 붙이지 않고, 찾아서 선택하기는 대화상자 안의 검색과 표로 만듭니다. 주제가 다른 구역이 셋 이상이거나 세 번 넘게 스크롤해야 하는 화면은 탭으로 나눕니다("긴 화면은 탭으로 나누기"). 항목이 0개, 1개, 100개가 넘을 때의 화면을 확인합니다.
- 화면에 표시될 글은 기능의 문구 사전(`src/features/<기능>/messages.ts`)에 둡니다. 명령이 사전 이름(`koNotice`)과 키(`site.<기능>.`)를 변경해 복사했습니다. 샘플 글을 수정하고 활성화한 언어마다 사전을 둡니다(샘플은 한국어·영어입니다. 활성화하지 않은 언어의 사전은 삭제합니다). 메뉴 이름(`site.<기능>.menu`)은 백엔드 문구 파일과 같은 글로 둡니다. `src/i18n.ts`에서 그 사전을 가져와 언어마다 `mergeMessages(…)`에 추가합니다. 화면은 합친 사전(`src/i18n.ts`의 `i18n`)으로 읽습니다. 같은 키가 다른 사전에도 있으면 타입 검사가 실패합니다. 주 메뉴·첫 화면처럼 기능 폴더 밖의 글은 `src/i18n.ts`에 둡니다.
- 색 값을 직접 작성하지 않습니다.
- 다른 기능의 내부 파일과 코어의 내부 경로를 가져오지 않습니다. 공개 화면은 `admin/` 아래와 `@isaacwell/kasl/admin`을 가져오지 않습니다.
- 관리자 주소를 코드에 작성하지 않습니다.
- 기능의 화면 테스트는 `frontend/test/<기능>.test.tsx`에 둡니다(명령이 복사합니다. 파일 맨 위의 `registerFeatures([…], [siteMenu(…)])`가 실행할 기능과 관리자에게 표시할 메뉴입니다. 도우미는 `test/fixtures.tsx`, 파일 머리에 `@vitest-environment jsdom`).
- 화면마다 E2E 스모크를 하나 둡니다(axe 검사, 키보드 시나리오, 화면 구조 스냅샷). axe 검사는 `frontend/e2e/real/site.spec.ts`의 `PUBLIC_PAGES`·`ADMIN_PAGES`에 새 화면의 주소를 추가하고, 데이터를 만들어야 표시되는 화면은 `frontend/e2e/real/<기능>.spec.ts`에서 `expectNoViolationsInThemes(page)`를 호출합니다. `./kasl test e2e`로 실행합니다(CI에는 없습니다). 실행하지 못했으면 그 사실을 알립니다. 샘플의 E2E는 `build/kasl-samples/frontend/e2e/`에 있고, 자세한 것은 `.claude/kasl/docs/recipes/checks.md` "E2E"입니다.

## 5. 검증 (마지막 단계, 건너뛰지 않습니다)

순서를 지킵니다(`.claude/kasl/docs/recipes/checks.md`).

1. `./kasl format`.
2. `./kasl build`: 백엔드(포맷 검사, 컴파일(NullAway), 계약 테스트, 권한 표 검사, 경계 규칙)와 프론트(`npm run check`: 타입, 린트, 단위 테스트 → `npm run build`: 프리렌더, 토큰 대비, 관리자 코드 분리)가 모두 통과합니다.
3. 새 기능의 파일(백엔드 패키지, 프론트 폴더, 스키마 변경 파일, 문구)에서 `example`(대소문자를 가리지 않고)과 명령이 알린 샘플의 글("행사 안내" 등)을 찾습니다. **0건**이어야 합니다.
4. 스키마 변경 파일 이름의 번호가 겹치지 않는지 확인합니다.
5. 실행 jar를 실행해 봅니다(`.claude/kasl/docs/recipes/checks.md` "띄워서 확인"): 앱이 시작하는지(라우트와 `PublicPageProvider`가 어긋나면 시작하지 않습니다), 공개 주소의 첫 HTML에 제목과 본문이 있는지, 없는 글이 404 상태 코드인지, 관리자 메뉴가 정한 자리에 있는지.

실패한 검사를 수정하지 못했으면 숨기지 말고 무엇이 왜 실패하는지 알립니다. 테스트를 삭제하거나 비활성화하지 않습니다. 실행해 보지 못했으면 실행해 보지 못했다고 알립니다.
