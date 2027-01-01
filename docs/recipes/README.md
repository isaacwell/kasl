# 기능 레시피

KASL 사이트에 기능을 추가하는 방법입니다. 목표는 어떤 사이트의 어떤 기능을 열어도 **같은 모양**인 것입니다. 기능은 처음부터 작성하지 않고 유형에 맞는 샘플을 복사해 이름을 변경하고 필드를 채웁니다.

## 이 폴더의 문서

| 문서 | 내용 |
| --- | --- |
| 이 문서 | 유형 선택, 백엔드의 공통 규칙, 첫 HTML, 개인정보 메뉴와 정보주체의 종류, 공개 검색, 다시 적용 기록, 테스트, 순서 |
| [common-tasks.md](common-tasks.md) | 하려는 일로 찾는 색인: 작업마다 사용할 타입과 부품, 샘플, 설명이 있는 곳 |
| [post.md](post.md), [ordered.md](ordered.md), [page.md](page.md) | 유형별 스키마, 등록, API의 표준 모양, 테스트 |
| [admin-screen.md](admin-screen.md) | 관리자 화면: 목록, 편집, 공개 상태, 미리보기, 첨부, 이미지 자리, 휴지통 연결, 저장 실패와 409, 이탈 경고 |
| [public-screen.md](public-screen.md) | 공개 화면: 라우트 선언과 `PublicPageProvider`, 초기 데이터의 주소 규칙, 목록의 쪽·검색, 404, 제목, 고정 페이지, 팝업존 자리, 공개 폼, 비회원이 저장 요청을 보내는 주소(`@PublicWrite`), 처리방침 링크 |
| [components.md](components.md) | 화면 부품 목록: WAI-ARIA APG 패턴마다 사용할 부품(기본 UI `/ui`, 동작 부품 `/headless`), 토큰 계약, 모양 클래스 |
| [modules.md](modules.md) | 선택 모듈(게시판, 회원, 댓글, 신고, 주문·결제, AI) 활성화, 회원만 열람하는 콘텐츠, 법적 보류와 테이블의 보관 성격 |
| [member-writing.md](member-writing.md) | 회원이 글을 작성하는 화면: 관리자와 같은 본문 편집기, 회원의 본문을 정화해 저장하기, 본문 밖의 이미지와 문서 첨부, 관리자 화면에서 회원의 글 보기 |
| [member-mail.md](member-mail.md) | 회원에게 알림 메일 보내기: 회원의 메일 주소와 언어, 알림을 비활성화하는 설정, 이메일 주소로 초대하기, 처리방침, 가입 직후의 글쓰기 제한 |
| [external-services.md](external-services.md) | 외부 업체의 API를 호출하는 기능: 외부 주소의 연결 확인, 운영에 꼭 있어야 하는 비밀 값, 업체에 넘기는 개인정보 |
| [inbound-calls.md](inbound-calls.md) | 외부 업체의 서버가 보내는 요청(웹훅) 받기: 서명이나 조회로 확인하기, 중복 처리 방지, 계약 테스트, 비밀 값 |
| [public-api-clients.md](public-api-clients.md) | 다른 서버에서 공개 API 호출하기: 서버 호출자의 별도 횟수 제한과 비밀 값, 조회수, 다른 출처의 화면에 허용하기(CORS) |
| [checks.md](checks.md) | API 타입 생성(`gen:api`), 검사 순서, 실행해서 확인, E2E |
| [overrides.md](overrides.md) | KASL의 기본값을 변경하는 법: 덮어쓸 수 있는 백엔드 빈, 프론트의 덮어쓰기 자리와 swizzle, `defineSite`의 항목, 조건 보고 |

예시는 모두 데모 사이트(`examples/demo-site/`)에 있고, 사이트의 템플릿은 새 사이트 생성기의 템플릿 원본(`tools/kasl-new-site/src/main/site-template/`)입니다. 문서와 샘플이 다르면 샘플(빌드와 테스트가 통과하는 쪽)이 맞고, 문서를 수정합니다. 사이트를 만들고 버전을 업그레이드하고 배포하는 순서는 [사이트 안내](../site-guide/README.md)에 있습니다.

사이트 프로젝트에서: 이 폴더와 사이트 안내는 그 사이트의 KASL 버전에 맞는 사본이 `.claude/kasl/docs/`에 있습니다(KASL이 관리하는 파일이라 `./kasl upgrade`가 맞추고, 직접 수정하면 빌드가 실패합니다. 사본 밖을 가리키는 링크는 "KASL 저장소 `docs/…`"로 표시됩니다). 데모 사이트의 경로는 사본에서 `build/kasl-samples/`로 변경되고, 그 폴더는 `./kasl extract samples`가 저장소 안에 꺼냅니다(git 제외). 샘플을 복사해 이름을 변경하는 일은 `./kasl new feature <기능> --type post|ordered|page`가 합니다.

## 유형 고르기

| 유형 | 예 | 샘플 | 레시피 |
| --- | --- | --- | --- |
| 게시물형 | 공지, 설교, 앨범, 행사 | `examples/demo-site/backend/…/examplepost` | [post.md](post.md) |
| 정렬 목록형 | 배너, 교역자, 연혁, 사업 분야 | `examples/demo-site/backend/…/exampleordered` | [ordered.md](ordered.md) |
| 단일 페이지형 | 인사말, 비전, 오시는 길 | `examples/demo-site/backend/…/examplepage` | [page.md](page.md) |
| 설정형 | 사이트 이름, 연락처 | `examples/demo-site/backend/…/clubroom`의 `ClubRoomSettings` | 테이블 없이 설정 키만 정의합니다(아래 "사이트 설정에 값 더하기") |

평범한 게시판(공지, 자료실)은 기능을 만들지 않고 기본 게시판 모듈(`kasl-board`)의 설정(`kasl.board.boards`)과 메뉴에 한 줄씩 추가합니다([modules.md](modules.md) "기본 게시판"). 고유 필드가 필요할 때만 기능을 만듭니다.

## 백엔드: 기능 하나 = 패키지 하나

```
<사이트 패키지>/notice/
├─ Notice.java                  엔티티
├─ NoticeRepository.java
├─ NoticeService.java           업무 규칙 (공개용과 관리용 메소드 함께)
├─ NoticePublicController.java  GET /api/public/notices
├─ NoticeAdminController.java   /api/admin/notices
├─ NoticePublicPages.java       첫 HTML과 sitemap에 넘길 데이터 (PublicPageProvider)
├─ NoticeDtos.java              요청·응답 record 모음
├─ NoticeAction.java            감사 기록의 작업 종류 (등록, 수정)
└─ NoticeFeature.java           코어에 알리는 등록: 관리자 메뉴, 콘텐츠 종류, 파일 소유자 종류
```

패키지 밖의 기능 파일은 자원 폴더(`src/main/resources/`)에 기능마다 하나씩 둡니다: 스키마 변경 파일 `db/site/V…__<기능>.sql`과 문구 파일 `messages/site/<기능>.properties`(다른 언어는 `<기능>_<언어>.properties`). 둘 다 샘플 기능의 파일을 복사해 이름을 변경하며 등록할 곳이 없습니다. 샘플은 서로 다른 기능이라 샘플마다 폴더와 이력 테이블을 나누고 저마다 `V1`만 둡니다(`db/example-post/V1__example_post.sql`, 데모의 `SampleMigrations`가 등록). 사이트는 나누지 않고 `db/site`에 하나로 쌓으므로, 복사할 때 사이트의 다음 번호를 붙입니다.

- 하위 패키지를 만들지 않습니다. 다른 기능의 패키지를 참조하지 않습니다(빌드가 차단합니다).
- 여러 기능이 함께 사용하는 코드는 사이트의 최상위 패키지(main 클래스가 있는 패키지)에 직접 둡니다. 이 패키지에 직접 둔 클래스는 모든 기능이 참조할 수 있습니다. 클래스가 많아 패키지를 나누려면 하위 패키지 **하나**를 공용 패키지로 정합니다. `backend/src/test/java`의 최상위 패키지에 아래 테스트를 두면 플러그인이 만들던 `KaslArchitectureRulesTest`를 대신합니다. 공용 패키지가 기능을 참조하는 것은 계속 차단합니다(공용 패키지를 거쳐 기능끼리 다시 연결되기 때문입니다).

  ```java
  class SiteRulesTest extends SiteArchitectureTest {

      @Override
      protected String sharedPackage() {
          return "shared";
      }
  }
  ```

- 코어의 `internal` 패키지와 자동 구성 패키지(`dev.isaacwell.kasl.autoconfigure`. `KaslProperties`도 여기 있습니다)를 사용하지 않습니다(빌드가 차단합니다). 사이트의 설정은 사이트의 `@ConfigurationProperties` record로 읽습니다.
- `@ModuleApi`가 붙은 KASL 타입과 메서드를 사용하지 않습니다(빌드가 차단합니다). public이지만 KASL 모듈끼리만 사용하는 것이라 버전 사이에 예고 없이 변경됩니다.
- 사이트에는 보안 설정, 엔티티 스캔, 스키마 실행 코드가 없습니다. 코어의 자동 구성이 합니다.
- 외래 키(`REFERENCES`)를 걸면 그 열로 시작하는 색인도 만듭니다(`CREATE INDEX counsel_member_ix ON site.counsel (member_id);`). PostgreSQL은 외래 키에 색인을 자동으로 만들지 않고, 없으면 가리키는 행을 삭제할 때마다(회원 탈퇴 등) 그 테이블 전체를 읽습니다. 누락되면 시작 계약 테스트(`KaslStartupTest`)가 실패합니다. 행이 늘지 않는 테이블이라 필요하지 않으면 이유를 기재합니다: `COMMENT ON CONSTRAINT <외래 키> ON site.<테이블> IS 'kasl:no-index <이유>';`
- 이미 있는 테이블에 색인을 추가할 때는 그 문장만 든 파일에 `CREATE INDEX CONCURRENTLY`로 작성합니다(squawk가 확인합니다). 이 파일은 트랜잭션 밖에서 실행되고 문장 실행 한도가 따로입니다(`kasl.migrate.concurrent-statement-timeout`, 기본 30분). 실행이 중간에 끝나면 사용할 수 없는(INVALID) 색인과 이력의 실패 행이 남아 다음 `migrate`가 거부됩니다. 그때는 `migrator` 계정으로 `DROP INDEX CONCURRENTLY IF EXISTS <색인>`과 `DELETE FROM site.flyway_schema_history WHERE NOT success`를 실행한 뒤 다시 실행합니다. 색인을 `IF NOT EXISTS`로 만들지 않습니다: 남은 INVALID 색인을 지나칩니다.
- 스키마 변경 파일의 첫 줄에 배포 방법을 표시합니다. 적용한 뒤에도 이전 버전의 앱이 함께 동작하는 변경은 `-- kasl:compatible-with-previous-app: <이유>`, 테이블을 오래 잠그거나 이전 버전의 앱과 함께 동작할 수 없는 변경은 `-- kasl:maintenance-required`입니다. 무중단 배포를 선택한 사이트에서 표시가 없는 파일은 점검 모드로 배포됩니다. squawk의 무시 주석(`squawk-ignore`)은 사용할 수 없습니다. 기준은 사이트의 `backend/src/main/resources/db/site/README.md` "무중단 배포와 표시"에 있습니다.

## 프론트엔드: 기능 하나 = 폴더 하나

```
frontend/src/features/notice/
├─ api.ts             공개 API의 주소와 공개 화면의 주소 (서버의 초기 데이터 주소와 같은 글자)
├─ types.ts           생성 타입(src/generated/site-api.ts)에 이름을 붙인 별칭
├─ messages.ts        이 기능의 문구 사전 koNotice·enNotice (src/i18n.ts가 mergeMessages로 합친다)
├─ NoticeListPage.tsx, NoticeDetailPage.tsx, NoticeArticle.tsx
├─ index.ts           export default defineFeature({ id, routes }), 미리보기가 쓸 공개 상세 부품
└─ admin/
   ├─ api.ts          관리자 화면의 주소, 관리자 API의 주소와 호출
   ├─ NoticeAdminListPage.tsx, NoticeAdminEditPage.tsx, NoticePreviewPage.tsx
   └─ index.ts        export default defineFeatureAdmin({ nav, routes, translations })
```

- 진입 HTML과 진입 파일은 사이트에 없습니다. KASL의 Vite 플러그인(`kasl()`)이 `src/site.ts`(`defineSite`)를 읽어 만듭니다. 기능의 공개 쪽은 `index.ts`의 `default`를 `site.ts`의 `features`에 한 줄 추가하고, 관리자 쪽은 `admin/index.ts`의 `default`가 기능 폴더 이름으로 자동으로 등록됩니다(관리자 진입 파일만 가져옵니다). 공개 번들이 `admin/` 아래에 닿으면 린트와 빌드가 실패합니다.
- 다른 기능의 내부 파일을 직접 가져오지 않습니다. `index.ts`·`admin/index.ts`가 내보낸 것만 사용합니다(린트 `kasl/feature-boundaries`). 코어는 공개 진입점(`@isaacwell/kasl/api`, `/headless`, `/ui`, `/site`, `/site-ui`, `/admin`, 모듈의 `/board`·`/member`·`/ai`와 그 `/admin`)으로만 가져옵니다(`kasl/no-core-internals`).
- 기능 폴더 밖: 사이트 선언 `src/site.ts`, 고정 페이지 `src/pages/`, 문구 사전 `src/i18n.ts`, 만든 파일 `src/generated/`, 덮어쓰기 파일 `src/ui/`(변경할 토큰만 지정한 `tokens.css`, 추가할 규칙 `site.css`, 배치를 감싼 `SiteLayout.tsx`. 모두 있을 때만, [overrides.md](overrides.md)). 화면 부품은 `@isaacwell/kasl/site-ui`에서 가져옵니다.
- 화면에 표시될 글은 사전에 둡니다. 기능의 글(키 `site.<기능>.…`)은 그 기능 폴더의 `messages.ts`(언어마다 `ko<기능>`·`en<기능>`, 샘플 기능을 복사하면 함께 옵니다)에, 기능 폴더에 속하지 않는 글(사이트 이름, 주 메뉴, 푸터, 첫 화면, 고정 페이지)은 `src/i18n.ts`에 둡니다. 활성화한 언어마다 값을 작성합니다. `src/i18n.ts`가 언어마다 `mergeMessages(ko, koNotice, …)`(`@isaacwell/kasl/headless`)로 합치고, 화면은 합친 사전(`src/i18n.ts`의 `i18n`)으로 읽습니다. 같은 키가 두 사전에 있으면 타입 검사가 실패하고 실행할 때도 오류입니다(객체 펼치기 `{ ...a, ...b }`는 말없이 덮어쓰므로 사용하지 않습니다). 다른 언어의 합친 사전에서 키가 빠지거나 남으면 타입 오류입니다. 기능의 `messages.ts`는 `src/i18n.ts`만 가져옵니다(린트 `kasl/feature-boundaries`). 코어와 선택 모듈의 문구는 사이트 사전에 넣지도 등록하지도 않습니다: 코어는 `useKaslT()`, 모듈은 그 모듈의 훅(`useMemberT()` 등)으로 읽고, 사용하지 않는 모듈의 문구는 번들에 들어가지 않습니다.
- 기능을 없앨 때는 폴더를 삭제하고 `site.ts`의 `features`와 (지정했다면) `menu`의 줄, `src/i18n.ts`의 그 기능 사전(가져오기와 `mergeMessages`의 이름)을 삭제합니다. 관리자 쪽은 폴더를 삭제하면 함께 제외됩니다.

만드는 법은 [admin-screen.md](admin-screen.md)와 [public-screen.md](public-screen.md)에 있습니다.

## 이름

| 대상 | 규칙 | 예 |
| --- | --- | --- |
| 기능 이름 | 소문자와 붙임표. 메뉴 키, 콘텐츠 종류, 파일 소유자 종류에 **같은 값**을 사용합니다 | `notice` |
| 테이블 | 단수형, `site` 스키마 | `site.notice` |
| 스키마 변경 파일 | `db/site/V<번호>__<내용>.sql`. 번호는 `V1`부터 배포한 순서대로 하나로 이어집니다(기능마다 따로 매기지 않습니다) | `V1__notice.sql` |
| API | 복수형 | `/api/public/notices`, `/api/admin/notices` |
| 문구 키 | `site.<기능>.…`, 감사 기록은 `site.audit.action.<기능>.<동작>`(관리자 화면·내보내기는 DB의 작업 코드에 `kasl.audit.action.`과 이 접두어만 붙여 이름을 찾습니다. `messageKey()`가 다른 접두어를 사용하면 작업이 코드 그대로 표시됩니다) | `site.notice.menu` |
| 프론트 폴더 | `src/features/<기능 이름>/` | `src/features/notice/` |
| 백엔드 클래스 | 기능 이름을 앞에 붙입니다. `PolicyAdminController`, `BoardService`처럼 KASL의 빈과 이름이 같으면 앱이 시작하지 않고, 이름을 변경할 사이트의 클래스를 알립니다 | `NoticeService`, `NoticeAdminController` |
| 공개 화면의 주소 | 프론트 라우트의 `path`와 백엔드 `PublicPageProvider`의 패턴이 같은 글자 | `/notices`, `/notices/:id` |
| 관리자 화면의 주소 | 관리자 주소 아래의 경로. 미리보기는 `/preview/<기능 이름>/:id` | `/notices`, `/notices/new`, `/notices/:id`, `/preview/notice/:id` |

## 코어가 제공하는 기능 (직접 만들지 않습니다)

| 할 일 | 사용하는 것 |
| --- | --- |
| id, 생성·수정 시각, 작성자, 동시 수정 감지 | `BaseEntity` |
| 공개 상태(임시·예약·공개·숨김), 게시 시각, 언어 | `Publishable` |
| 상태 변경 + 설명 없는 이미지 검사 + 파일 공개 범위 + 감사 기록 + 복원 뒤 다시 적용 기록 | `publishing.change(entity, PublishStatus.PUBLISHED)`, `publishing.schedule(entity, 시각)`, 관리자 API는 `publishing.apply(entity, PublishStatusRequest)` |
| 예약 공개 | 코어의 예약 작업이 매분 합니다. 기능은 아무것도 하지 않습니다 |
| 휴지통 | 엔티티에 `Trashable` + `@SQLRestriction("deleted_at is null")`, 삭제 API에서 `trash.moveToTrash(entity)`. 목록·복구·영구 삭제·보관 기간은 코어의 휴지통이 합니다 |
| 에디터 본문 | 저장 `bodies.save(admin, owner, request.body())` → 엔티티에 `changeBody(saved.html(), saved.sanitizerVersion())`. 편집 화면에 넣기 `bodies.forEdit(owner, html)`. 화면용 출력 `bodies.render(owner, html, locale)`, 미리보기 `bodies.renderPreview(…)` |
| 본문 밖의 이미지 자리(대표 이미지, 인물 사진) | `images.save(admin, owner, "자리", "필드", 목록)`, 공개 응답은 `files.publicImages(owner, "자리")`. 목록은 글마다 호출하지 않고 `files.publicImages(글들의 owner, "자리")`로 한 번에 읽습니다. 회원이 붙이는 자리는 `MemberImages.save(member, owner, "자리", "필드", 목록)`입니다([member-writing.md](member-writing.md#본문-밖의-이미지)) |
| 본문의 앞부분을 글자로 사용하기(목록의 요약, 색인) | `BodyExcerpt.of(본문 저장본, 최대 길이)`. 태그를 정규식으로 제거하지 않습니다. 결과는 HTML이 아니라 글자입니다 |
| 파일 올리기 | 코어의 업로드 API(`/api/admin/files/*`)로 받고 기능은 받은 파일 id를 연결만 합니다. 파일을 받는 API를 직접 만들지 않습니다. 권장 인프라의 앞단은 코어와 회원 모듈의 업로드 경로만 큰 본문을 받고, 그 밖의 경로는 2MB까지만 받습니다. 경로를 추가하는 설정은 없습니다 |
| 첨부 문서 | `fileAccess.requireLinkable(admin, 새 파일 id)` → `files.link(owner, "attachment", 파일 id 목록)`, 공개 응답은 `files.publicDocuments(owner, "attachment")` |
| 순서 변경 | 엔티티에 `Sortable`, 서비스에서 `Reorder.apply(repository.findAll(), ids)` |
| 페이지 나눔, 검색어 | `PageRequestParams`, `PageResponse`, `SearchPattern.contains(q)` |
| 오류 응답 | `NotFoundException`, `ConflictException`(동시 수정 409), `InvalidInputException`, 요청 record의 검증 애너테이션 |
| 권한 | 메뉴를 `AdminMenu.site(…)`로 등록, API마다 `@RequiresPermission(menu, action)`. 관리자 메뉴의 순서는 서버가 정합니다: `.withOrder(n)`의 작은 값이 앞이고, 정하지 않으면(0) 키의 글자 순입니다. 프론트에서 메뉴 항목을 등록한 순서는 사용되지 않습니다 |
| 첫 HTML(검색엔진·공유 봇이 읽는 HTML), 404 상태 코드, sitemap | `PublicPageProvider` 하나를 구현합니다(아래 "공개 화면의 첫 HTML"). HTML 템플릿과 이스케이프는 코어가 합니다 |
| 조회수(선택) | 공개 상세를 돌려주는 서비스 메소드에서 `viewCounts.record(Owner.of("notice", id))`, 값은 `viewCounts.get(owner)`. 글 테이블에 조회수 열을 두지 않습니다. 휴지통을 사용하는 글은 영구 삭제할 때 코어가 조회수도 삭제합니다. 다른 서버를 거친 조회는 글마다 하루 한 번만 집계됩니다([public-api-clients.md](public-api-clients.md#조회수)). 샘플: 데모 사이트의 `example-post` |
| 태그(선택) | 등록·수정에서 `tags.set(Owner.of("notice", id), 글의 언어, request.tags())`, 공개 쪽은 `tags.publicTags`·`publicName`·`publishedIds`(공개 글의 태그만), 편집 화면은 `TagsField`, 공개 상세는 `TagList`. 영구 삭제 때 코어가 삭제합니다. `post.md` "태그" |
| RSS(선택) | `RssFeedProvider` 빈 하나(목록 주소 + `/rss.xml`). 공개 글의 요약만 싣습니다. `post.md` "RSS" |
| 입력한 글의 제어 문자 검사 | `TextInputs.isSingleLine(글)`(한 줄 입력란: 탭과 줄바꿈도 받지 않음), `TextInputs.isMultiline(글)`(여러 줄 입력란: 탭과 줄바꿈만 받음)(`dev.isaacwell.kasl.core`). 방문자나 회원이 작성한 글을 저장하기 전에 확인하고, 거짓이면 `InvalidInputException`을 던집니다 |
| 감사 기록 | 등록·수정은 `auditLog.record(AuditEntry.builder(NoticeAction.CREATE).target(종류, id, 제목).build())`. 공개·공개 해제·휴지통은 코어가 남깁니다 |

## 지켜야 하는 것

- **사이트 테이블은 파일을 가리키는 열을 두지 않습니다.** 파일은 `Owner.of("<기능>", id)`로 연결합니다.
- **공개용 메소드는 공개 글만 돌려줍니다.** 상태(`PUBLISHED`)와 언어를 조건에 포함합니다. 임시·예약·숨김 글은 "없음"(404)입니다. 미리보기는 관리자 API(`/api/admin/<기능>/{id}/preview`)로만 냅니다.
- **본문은 서버가 정화합니다.** 요청의 HTML을 엔티티에 바로 설정하지 않고 `bodies.save`가 돌려준 저장본만 설정합니다. 화면에 낼 때는 `bodies.render`를 거칩니다(저장본에는 이미지 주소가 없습니다).
- **엔티티의 상태를 직접 변경하지 않습니다.** 변경하는 메소드가 없습니다. `Publishing`만 변경합니다.
- **수정 요청에는 `version`을 받고, 저장은 `entity.beginEdit(request.version())`으로 시작합니다.** 화면이 읽은 버전과 지금이 다르면 `ConflictException`이고, 같으면 저장할 때 버전이 반드시 오릅니다. `getVersion()`을 직접 비교하기만 하면 태그·이미지 설명·첨부처럼 다른 테이블에 저장하는 값만 변경한 저장은 버전이 오르지 않아, 늦게 저장한 사람이 그 값을 모르고 되돌립니다. 계약 테스트의 `…_sameContent_raisesVersion`이 누락한 것을 잡습니다.
- **시간은 `Clock`으로.** `Instant.now()`를 호출하지 않습니다.
- **화면에 표시될 글은 메시지 키로.** 기능마다 문구 파일 하나(`messages/site/<기능>.properties`, 다른 언어는 `<기능>_<언어>.properties`)에 둡니다. 샘플 기능의 파일을 복사해 이름을 변경하며, 앱이 `messages/site/`의 파일을 자동으로 읽으므로 등록할 곳이 없습니다. 파일 이름에 `_`를 사용하지 않습니다(`_` 뒤는 언어입니다). 사이트 전체의 문구와 코어·모듈 문구의 덮어쓰기만 `messages/site.properties`에 둡니다([overrides.md](overrides.md)). 같은 키가 두 파일에 있거나 값에 홑따옴표(`'`)가 있으면 빌드가 실패합니다(`checkKaslMessages`). 영어의 `site's`는 `site’s`(U+2019)로 작성합니다: 자리 값(`{0}`)이 있는 문구에서는 홑따옴표가 사라집니다.
- 공개 상태가 없는 기능(정렬 목록형, 단일 페이지형)은 저장하면 바로 공개입니다. 파일을 붙이기 **전에** `files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC)`을 호출합니다. 그래야 설명 요청 상태의 이미지가 거부됩니다.

## 기능 코드의 공통 규칙

코어와 선택 모듈이 따르는 규칙 가운데 사이트 기능에도 해당하는 것입니다.

| 할 일 | 사용하는 것과 규칙 |
| --- | --- |
| 오류 응답 | RFC 9457 `application/problem+json`이고 코어가 만듭니다. 기능은 위 "코어가 제공하는 기능"의 예외를 던집니다. 필드 오류는 `errors` 배열에 필드 이름과 메시지 키로 실립니다. 화면이 글을 읽지 않고 사용해야 하는 값(건수 등)은 예외의 `properties()`로 응답에 싣습니다 |
| 설정 값의 하한 | 사이트가 `kasl.*` 값을 변경할 때 법정 값(`ComplianceDefaults`)과 KASL 보안 기준(`SecurityBaseline`)보다 느슨하면 앱이 시작하지 않습니다. 권장 값(각 영역의 `*_RECOMMENDED`)보다 느슨하면 시작 로그 WARN과 점검 알림만 냅니다. |
| 메일 | `MailSender`가 아니라 `MailOutbox`를 호출합니다(아래 "메일") |
| 요청이 있어야 있는 빈 | `ClientIpResolver`처럼 웹 서버가 뜰 때만 있는 빈을 생성자로 받는 컨트롤러나 빈에는 `@ConditionalOnWebApplication`을 붙입니다. 첫 관리자의 설정 링크 발급 같은 서버 명령은 웹 서버 없이 앱을 시작하므로, 붙이지 않으면 사이트는 열리지만 서버 명령이 모두 실패합니다. 시작 계약 테스트(`KaslStartupTest`)가 확인합니다 |
| 예약 작업 | `@Scheduled`에 `@SchedulerLock`을 함께 붙입니다(아래 "예약 작업") |
| 옛 주소 리다이렉트 | 공개 주소를 변경하는 기능(글 주소 변경, 다른 묶음으로 옮기기)은 같은 트랜잭션에서 `Redirects.moved(옛 경로, 새 경로, 접두 여부, 출처)`를 호출합니다. 경로는 언어 접두어 없이 줍니다. 기능이 301을 직접 내지 않습니다. 감사 로그에서 "추가한 사람"에 표시될 이름은 메시지 키 `kasl.audit.value.site.source.<출처>`로 둡니다 |
| 처리방침에 기재되는 사실 | 사이트 구성으로 정해지는 사실(위탁사 등)은 `PolicyFactProvider` 빈으로 내놓습니다(아래 "처리방침에 적히는 사실") |
| 점검 알림 | 최고관리자가 챙겨야 할 일은 `ReviewAlertProvider` 빈으로 내놓습니다(아래 "점검 알림") |
| 사이트 공개 준비의 단계 | 사이트를 열기 전에 관리자가 할 일은 `LaunchStepProvider` 빈으로 내놓습니다(아래 "사이트 공개 준비에 단계 더하기") |
| 운영 중에 변경하는 값 | 최고관리자가 화면에서 변경할 값은 `SettingKey`로 둡니다(아래 "사이트 설정에 값 더하기") |
| 암호화해 저장하는 값 | `Sealer`와 `SealedColumn`(아래 "암호화해 저장하는 열") |
| 운영 알림 메일 | 운영자가 알아야 할 서버 쪽 문제는 `OpsAlerts.send(종류, MailTemplate)`. 본문에 파일 내용과 개인정보를 포함하지 않고, 이미 알린 상태에서는 다시 호출하지 않습니다. 남아 있는 동안 간격을 두고 되풀이해 알리려면 `RepeatedOpsAlerts.sendIfDue(…)`를 사용합니다 |
| 외부 업체의 서버가 보내는 요청 | `/api/inbound/` 아래의 `@InboundCall` 처리 메소드와 `InboundVerifier` 빈. [inbound-calls.md](inbound-calls.md) |
| 외부 업체의 API 호출 | 연결하는 주소는 `OutboundTargetProvider`, 운영에 꼭 있어야 하는 API 키는 `RequiredSecretProvider` 빈으로 알립니다. 차단된 연결은 점검 알림으로, 누락된 키는 시작 실패로 드러납니다. [external-services.md](external-services.md) |
| 로그 | 개인정보, 토큰, 메일 본문을 로그에 남기지 않습니다. 테스트가 알린 값(`LogLeakMarkers`)이나 개인정보·비밀 값의 모양(이메일, 주민등록번호, 전화번호, 토큰)이 테스트 출력이나 실제 서버 E2E의 앱 기록에 포함되면 실패합니다(아래 "테스트") |

### 메일

- **알림 메일**은 `enqueue(종류, 메시지)`입니다. 업무 트랜잭션 안에서 호출하고, 발송 대기에 저장됩니다.
- **링크나 토큰이 포함된 메일**은 `sendLink(종류, 메시지, 결과 처리기)`입니다. 저장하지 않고 커밋 뒤 바로 발송하며, 실패하면 결과 처리기에서 토큰을 폐기합니다.
- **받는 사람이 여럿인 메일**은 `enqueue`를 되풀이하지 않고 묶음으로 등록합니다(아래 "여러 사람에게 보내는 메일").
- **본문**은 `MailTemplate`과 `MailComposer`로 메시지 키에서 만듭니다.
- **회원에게 보내는 알림**의 주소는 `MemberLookup`으로 조회합니다([member-mail.md](member-mail.md)).
- 사람이 입력한 이메일 주소는 `EmailAddresses.normalize`로 검사합니다.

### 여러 사람에게 보내는 메일

회원 모두에게 보내는 안내처럼 받는 사람이 여럿인 메일은 한 트랜잭션에서 묶음을 열고 등록합니다.

```java
long batch = outbox.openBatch(recipients.size());
for (Recipient recipient : recipients) {
    outbox.enqueueInBatch(batch, "notice.all-members", compose(recipient));
}
repository.saveMailBatch(noticeId, batch); // 결과를 보이려면 기능의 테이블에 묶음 번호를 남긴다
```

- 로그인 알림처럼 한 사람에게 가는 메일이 먼저 나가고, 묶음은 20초마다 50통까지 나갑니다(묶음이 여럿이면 나눠 사용합니다). `enqueue`를 되풀이하면 그 메일이 모두 나갈 때까지 다른 메일이 밀립니다.
- 묶음은 연 때부터 5일(`MailOutbox.BATCH_RETRY_LIMIT`) 동안 보내고, 남은 것은 실패로 끝냅니다. `enqueue`로 등록한 메일은 24시간입니다. 메일 서비스가 발송 한도를 넘었다고 거절하면 그 묶음만 1분에서 30분까지 쉬었다가 다시 보냅니다.
- 등록했다고 전송된 것은 아닙니다. 화면에는 `outbox.batchResult(batch)`의 전송 중, 전송됨, 전송 실패의 수를 표시합니다. 법정 기한이 있는 통지면 기한이 다가오는데 전송 중인 것이 남았을 때 관리자에게 알립니다.
- 기능이 자기 기록을 삭제할 때 `outbox.deleteBatch(batch)`도 호출합니다. 묶음에는 수만 있고 받는 사람은 없습니다.
- 받는 사람 수가 메일 서비스의 하루 한도보다 많으면 한도를 먼저 늘립니다. 묶음이 한도를 다 사용하면 그날의 다른 메일도 나가지 않습니다.

### 관리자에게 보내는 알림 메일

새 신청이 들어왔다고 담당자에게 알리는 메일입니다. 관리자 계정의 이메일 주소를 사이트 코드가 읽는 방법은 없습니다. 담당자는 관리자 계정과 다를 수 있으므로 받는 주소를 따로 정합니다.

- **공개 폼의 접수**는 만들 것이 없습니다. 폼을 정의할 때 `PublicForm.builder(…).notify("office@example.org")`로 주소를 지정하면 접수할 때마다 알립니다(정의의 `notifyRecipients`). 메일에는 제출 내용을 포함하지 않습니다. 주소가 코드에 있으므로 변경하려면 다시 배포합니다.
- **사이트가 만든 기능**의 알림은 받는 주소를 설정 키로 두면 최고관리자가 "사이트 설정" 화면에서 변경합니다. 목록 형식의 설정은 한 줄에 하나씩 입력합니다.

```java
public static final SettingKey<List<String>> NOTICE_RECIPIENTS = SettingKey
        .builder("counsel.notice-recipients", SettingTypes.listOf(SettingTypes.STRING), List.<String>of())
        .validator(addresses -> addresses.stream()
                .allMatch(address -> EmailAddresses.normalize(address)
                        .isPresent()) ? null : "site.counsel.error.recipients")
        .group(GROUP)
        .build();
```

```java
/** 신청을 저장하는 트랜잭션 안에서 부른다. */
private void notifyStaff(long counselId) {
    for (String address : settings.get(CounselSettings.NOTICE_RECIPIENTS)) {
        outbox.enqueue("counsel.received", composer.compose(address, Locale.KOREAN, template(counselId)));
    }
}
```

메일에는 신청한 사람의 이름과 내용을 포함하지 않고, 관리자 화면에서 확인하라고 안내합니다. 메일로 나간 개인정보는 열람 기록이 남지 않고 보관 기간이 지나도 삭제할 수 없습니다. 받는 주소가 비어 있으면 메일이 나가지 않으므로, 꼭 필요한 알림이면 아래 "점검 알림"이나 "사이트 공개 준비에 단계 더하기"로 관리자에게 알립니다.

### 예약 작업

정해진 시각에 실행되는 일은 `@Scheduled`와 `@SchedulerLock`을 함께 붙인 메소드 하나입니다. 샘플은 `examples/demo-site/backend/…/clubroom`의 `ClubRoomJobs`입니다.

```java
@Scheduled(cron = "0 50 4 * * *", zone = "Asia/Seoul")
@SchedulerLock(name = "site.club-room.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
public void deleteExpired() {
    int deleted = codes.deleteExpired();
    …
}
```

- **잠금**: 앱이 여럿이어도 한 번만 실행됩니다. 이름은 작업마다 다르게 `site.<기능>.<하는 일>`로 지정합니다. 잠금을 누락하면 앱의 수만큼 실행되지만 **앱은 알리지 못합니다.**
- **메소드는 `void`로 둡니다.** `int`, `boolean` 같은 기본형을 반환하면 ShedLock이 예외를 던져 작업이 한 번도 실행되지 않습니다(빌드의 `architecture` 검사가 거부합니다). 하는 일은 서비스에 두고, 작업은 서비스를 호출하고 로그를 남깁니다.
- `lockAtMostFor`는 작업이 가장 오래 걸릴 때보다 길게 지정합니다. 앱이 도중에 종료되면 이 시간이 지나야 다음 실행이 됩니다.
- 날짜 기준 시각은 `zone = "Asia/Seoul"`입니다. "오늘"은 `Instant.now()`가 아니라 `Clock`에서 구합니다.
- 작업은 빈의 메소드여야 합니다. 스케줄러를 활성화하는 설정은 코어에 있습니다.
- **개인정보나 글을 기한으로 삭제하는 작업**이면 법적 보류를 먼저 확인합니다([modules.md](modules.md) "법적 보류와 사이트의 자동 삭제 작업").
- **테스트**: 통합 테스트에서는 스케줄러가 비활성화되어 있으므로 작업 메소드나 서비스를 직접 호출합니다. 기한의 경계는 `MutableClock`(`kasl-test`)으로 시각을 옮겨 확인합니다. 직접 호출하는 테스트는 잠금을 거치지 않으므로, 작업이 등록되고 잠금을 거쳐 실행되는지는 스케줄러를 활성화한 테스트 하나로 확인합니다. `@KaslIntegrationTest(…, properties = "kasl.scheduling.enabled=true")`에서 `ScheduledAnnotationBeanPostProcessor.getScheduledTasks()`로 등록된 작업을 찾아 `getRunnable().run()`으로 실행합니다. 예약된 시각의 실행은 예외를 로그에만 남기지만 이 방법은 예외가 테스트로 전달됩니다. 샘플은 `examples/demo-site/backend/src/test/…/clubroom/ClubRoomJobsTest`입니다.

### 처리방침에 적히는 사실

- 사이트 구성으로 정해져 처리방침·내부 관리계획에 기재되는 사실(위탁사 등)은 `PolicyFactProvider` 빈으로 내놓습니다. 시행 중인 버전을 만들 때의 값과 달라지면 관리자 화면에 "갱신 필요"가 뜹니다. 실행할 때마다 변경되는 값은 포함하지 않습니다.
- 사실마다 관리자가 읽는 이름을 사이트의 문구 사전에 `kasl.policy.fact.<이름>`으로 둡니다. 값이 코드 값이면 `kasl.policy.fact.<이름>.value.<값>`에 표시할 글을 작성합니다. 이름이 없으면 시작 테스트(`SiteStartupTest`)가 실패합니다.
- 기능이 개인정보를 처리하는 내용(근거, 목적, 항목, 보유 기간)은 이 빈이 아니라 `PersonalDataProcessing`으로 선언합니다(아래 "처리방침에 처리 내용 선언하기").

### 점검 알림

- 최고관리자가 챙겨야 할 일이 생기는 기능은 `ReviewAlertProvider.of(<종류 enum>.class, …)` 빈으로 알림(`ReviewAlert`: 종류, 사유, 건수, 기한)을 내놓습니다.
- 종류는 `ReviewAlertType`을 구현한 enum으로 두고 문구는 메시지 키(`<키>.label`, `<키>.<사유>`)로 둡니다.
- 종류의 이름이 겹치거나 `<키>.label` 문구가 없거나 `menu()`가 등록되지 않은 메뉴이면 앱이 시작하지 않습니다(사유의 문구는 보지 못하므로 테스트로 확인합니다).
- 대시보드를 열 때마다 불리므로 작은 조회 한두 번으로 끝나게 만듭니다.

### 사이트 공개 준비에 단계 더하기

사이트를 열기 전에 관리자가 한 번 해야 하는 일은 대시보드의 "사이트 공개 준비" 목록에 단계로 추가합니다. 되풀이해 생기는 일은 단계가 아니라 위의 "점검 알림"입니다. 샘플은 `ClubRoomFeature.clubRoomLaunchSteps`입니다.

```java
@Bean
LaunchStepProvider clubRoomLaunchSteps(Settings settings) {
    return () -> List.of(new LaunchStep("club-room-guide", 1100, LaunchStepDuty.RECOMMENDED,
            "site.club-room.launch.guide", null, "site-settings", List.of(),
            () -> settings.get(ClubRoomSettings.GUIDE)
                    .isBlank() ? LaunchStepStatus.open() : LaunchStepStatus.done()));
}
```

| 자리 | 지정하는 것 |
| --- | --- |
| 이름 | 소문자와 붙임표. 미룬 기록에 저장되므로 정한 뒤에는 변경하지 않습니다 |
| 순서 | 코어의 단계는 100~1000입니다. 사이트의 단계는 1100부터 둡니다 |
| 구분(`LaunchStepDuty`) | 법이 요구하지 않으면 `RECOMMENDED`. 관리자가 미룰 수 있습니다. 법정 의무이면 근거 조문의 메시지 키를 함께 지정해야 하고, 없으면 앱이 시작하지 않습니다 |
| 문구 | `<키>.label`(할 일)과 `<키>.reason`(하는 이유). 활성화한 언어마다 둡니다 |
| 갈 화면 | KASL의 관리자 화면이 아는 이름입니다. 사이트 설정은 `site-settings`, 공개 폼의 접수 목록은 `forms`. **사이트가 만든 화면은 가리킬 수 없습니다.** 모르는 이름을 지정하면 단계는 표시되고 이동하는 링크만 없으므로, 그때는 `null`로 두고 이유 문구에 화면의 메뉴 이름을 기재합니다 |
| 판정 | 지금 상태를 조회해 끝났는지 답합니다. 완료 표시를 따로 저장하지 않습니다 |

테스트는 `LaunchStepContractTest`(`kasl-test`)를 상속합니다. 단계마다 한국어와 영어 문구가 있는지, 이름이 겹치지 않는지 확인합니다.

### 사이트 설정에 값 더하기

최고관리자가 운영 중에 변경할 값(이용 안내, 받는 주소, 보관 기간)은 `SettingKey`로 정의하고 `SettingDefinitions` 빈으로 등록합니다. 관리자의 "사이트 설정" 화면이 값의 형식을 확인하고 입력란을 만들고, 저장과 감사 기록도 코어가 합니다. 화면과 API를 만들지 않습니다. 샘플은 `examples/demo-site/backend/…/clubroom`의 `ClubRoomSettings`입니다.

```java
public static final SettingKey<Long> CODE_KEEP_DAYS = SettingKey
        .builder("club-room.code-keep-days", SettingTypes.LONG, 7L)
        .range(1, 90)                                       // 화면에 알리는 범위
        .validator(days -> days < 1 || days > 90            // 저장할 때의 검사
                ? "site.club-room.error.keep-days" : null)
        .group(GROUP)                                       // 화면의 탭
        .build();
```

```java
@Bean
SettingDefinitions clubRoomSettingDefinitions() {
    return ClubRoomSettings::all; // 등록할 키의 목록
}
```

```properties
# messages/site/club-room.properties
kasl.settings.key.club-room.code-keep-days.label=지난 출입 번호를 보관하는 기간
kasl.settings.key.club-room.code-keep-days.help=사용 기간이 끝난 출입 번호를 이 기간이 지난 뒤 삭제합니다.
kasl.settings.key.club-room.code-keep-days.unit=일
```

- **읽기**: `settings.get(ClubRoomSettings.CODE_KEEP_DAYS)`. 사용할 때마다 읽습니다. 시작할 때 읽어 필드에 두면 변경한 값이 반영되지 않습니다.
- **이름과 안내**는 사이트의 문구 파일에 `kasl.settings.key.<키>`로 시작하는 키로 둡니다: `.label`(이름), `.help`(안내), `.help.more`(펼쳐 보는 설명), `.unit`(단위), `.option.<값>`(선택지의 이름). `.label`이 없으면 화면에 키가 그대로 표시되고 **앱은 알리지 못합니다.**
- **`range`는 화면의 안내이고 검사가 아닙니다.** 저장을 차단하는 것은 `validator`이므로 함께 지정합니다.
- **형식**은 `SettingTypes`에서 선택합니다: `STRING`, `BOOLEAN`, `LONG`, `DURATION`, `PERIOD`, `enumOf`, `listOf`. 언어마다 다른 글이면 `.localized()`를 붙이고 `settings.get(키, 언어)`로 읽습니다.
- **탭**을 정하는 방법과 탭 이름의 문구는 [사이트 안내](../site-guide/README.md#사이트-전용-설정에-탭-붙이기) "사이트 전용 설정에 탭 붙이기"에 있습니다.
- 비활성화할 수 있는 기능의 설정은 `SettingDefinitions.of(키 목록, 사용하는지)`로 등록해, 비활성화한 동안 화면에 표시되지 않게 합니다([modules.md](modules.md) "끌 수 있는 기능은 설정과 메뉴도 함께 빠지게 합니다").
- 비밀 값(API 키)은 설정 키로 두지 않습니다([external-services.md](external-services.md) "비밀 값").

### 암호화해 저장하는 열

DB나 백업을 본 사람이 읽으면 안 되지만 앱이 다시 읽어야 하는 값(출입 번호, 연락처, 외부 서비스의 자격 증명)은 `Sealer`로 암호화해 저장합니다. 비밀번호처럼 맞는지만 확인하는 값은 암호화가 아니라 해시로 저장합니다. 샘플은 `examples/demo-site/backend/…/clubroom`의 `ClubRoomCodes`입니다.

```java
/** 용도 이름과, 암호화한 값을 저장하는 열을 모두 적는다. */
static Sealer sealer(ServerKeys keys) {
    return new Sealer(keys, "site.club-room.code", "site.club_room_code.code_sealed");
}

/** 마스터 키를 변경하면 새 키로 다시 암호화할 대상. */
static RekeyTarget rekeyTarget(Sealer sealer, JdbcClient jdbcClient, PlatformTransactionManager transactions) {
    return SealedColumn.of(sealer, "site.club-room.rekey")
            .column("site.club_room_code", "code_sealed")
            .key("id")
            .context(row -> context(String.valueOf(row.get("id"))))
            .build(jdbcClient, transactions);
}
```

1. `Sealer` 빈을 만듭니다. 저장할 때 `sealer.seal(열, 자리, 값)`, 읽을 때 `sealer.open(자리, 암호문)`입니다. `open`은 복호화하지 못하면 빈 값입니다.
2. **자리**(`context`)에는 행의 번호를 포함합니다. 암호문을 다른 행에 옮겨 붙이면 복호화되지 않습니다. 저장하기 전에 번호를 알아야 하므로 샘플은 앱이 만드는 `UUID`를 사용합니다.
3. 열마다 `SealedColumn`을 만들어 `RekeyTargetProvider` 빈으로 등록합니다. 등록하지 않은 열이 있으면 앱이 시작하지 않습니다.
4. 열은 `text`이고 이름은 `…_sealed`로 짓습니다. 암호문으로는 찾거나 정렬할 수 없습니다.

`SealedColumn`의 `context`가 암호화할 때의 자리와 다르면 다시 암호화하지 못합니다. **시작할 때는 드러나지 않고**, 마스터 키를 변경한 뒤 예전 키를 삭제하면 값을 잃습니다. 샘플의 `ClubRoomTest`처럼 예전 키로 저장한 값을 `rekey`로 다시 암호화하고 새 키만으로 읽는 테스트를 둡니다.

## 공개 화면의 첫 HTML (`<기능>PublicPages`)

공개 화면은 React가 그리지만, 검색엔진과 공유 봇은 서버가 처음 돌려주는 HTML을 읽습니다. 기능은 마크업을 작성하지 않고 **데이터만** 넘깁니다. HTML 템플릿 채우기와 이스케이프는 코어가 합니다.

```java
@Component
class NoticePublicPages implements PublicPageProvider {

    public List<String> patterns() {                     // 프론트 라우트의 path와 같은 글자
        return List.of("/notices", "/notices/:id");
    }

    public Optional<PublicPage> page(PublicPageRequest request) {
        if (request.pattern().equals("/notices")) { … }  // 목록: PageBody.titled(…).withLink(…)
        return request.longParam("id").map(id -> {
            NoticeDetail notice = service.getPublished(id, request.locale());   // 없으면 NotFoundException → 404
            return PublicPage.of(PageMeta.article(notice.title(), notice.publishedAt(), null),
                            PageBody.titled(notice.title()).withDate(notice.publishedAt()).withHtml(notice.renderedHtml()))
                    .withData(request.apiUrl("/api/public/notices/" + id), notice);
        });
    }

    public List<SitemapEntry> sitemapEntries(Locale locale) { … }  // 목록 주소와 그 언어의 공개 글
}
```

- **공개 API와 같은 서비스 메소드**를 호출합니다. 임시·예약·숨김·휴지통 글은 서비스가 "없음"으로 답하므로 첫 HTML도 404 상태 코드가 됩니다. 로그인 여부에 따라 다른 값을 내지 않습니다.
- 초기 데이터는 `withData(request.apiUrl(공개 API 주소, 쿼리…), 그 API의 응답 객체)`로 넘깁니다. 화면의 `useQuery`가 같은 주소를 호출하면 API를 다시 호출하지 않습니다. `apiUrl`이 쿼리 정렬과 `locale`을 맞춥니다.
- `PageBody.withHtml`은 정화한 출력본 `RenderedHtml`만 받습니다(아래 "HTML은 `RenderedHtml`로만 내보냅니다"). 그 밖의 글자는 `titled`, `withText`, `withLink`로 넘깁니다(코어가 이스케이프합니다).
- 검색 결과는 `PageMeta.…withSearch(q)`(제목에 검색어, `noindex, follow`. 화면은 `useSearchTitle(q)`), 주소에 자리 값이 있는 목록(`/boards/:slug`)은 `withPaging()`(2페이지부터 제목에 페이지 번호. 화면은 `usePagedTitle()`), 그 밖에 색인하면 안 되는 페이지는 `withNoindex()`, 번역 묶음이 있으면 `withAlternate(언어, 주소)`. 일부 언어로만 내는 주소는 프론트 라우트의 `locales`로 정합니다(`public-screen.md` "제공하는 언어").
- 패턴은 프론트의 라우트 목록과 대조됩니다. `render: "server"` 라우트에 제공자가 없거나 라우트에 없는 패턴이 있으면 앱이 시작하지 않습니다.
- 모든 페이지의 레이아웃(머리말, 꼬리말)이 사용하는 공개 API의 응답은 주소마다 싣지 않고 `LayoutDataProvider` 빈 하나로 내놓습니다: `layoutData(request)`가 `List.of(new InitialData(request.apiUrl(주소), 응답 객체))`를 돌려주면 코어가 모든 공개 주소와 404 HTML 템플릿의 첫 HTML에 싣습니다. 페이지마다 불리므로 DB를 읽지 않거나 캐시한 값으로 끝냅니다.

### 게시판의 최근 글을 첫 화면에 보이기

게시판 모듈의 글을 게시판 밖의 화면에 표시할 때도 서버의 초기 데이터와 화면의 조회가 같은 주소를 사용합니다. 서버는 `BoardFeature.postsApiPath(slug)`로 주소를, `BoardPosts.findPublished`로 값을 얻습니다(`dev.isaacwell.kasl.board`). 샘플은 데모의 `HomePublicPages`와 `HomePage.tsx`의 `RecentNotices`입니다.

```java
private static final PageRequestParams NOTICES = new PageRequestParams(1, 5);

return Optional.of(PublicPage.dataOnly()
        .withData(request.apiUrl(BoardFeature.postsApiPath("notice"), "page", "1", "size", "5"),
                posts.findPublished("notice", request.locale(), NOTICES)));
```

- 화면은 `boardPostsUrl`(`@isaacwell/kasl/board`)로 같은 주소를 만듭니다. `page`와 `size`가 서버와 다르면 초기 데이터를 사용하지 못하고 API를 다시 호출합니다.
- 고정 페이지(`render: 'prerender'`)는 미리 만든 HTML에 글 목록이 없으므로 목록을 `DataSection`(`@isaacwell/kasl/site`)으로 감싸고, 불러오는 동안 화면이 밀리지 않게 높이를 정해 둡니다.
- 게시판의 주소 이름이 설정에 없으면 `findPublished`가 `NotFoundException`을 던져 화면 전체가 404가 됩니다. 게시판을 없앨 때 이 코드도 함께 삭제합니다.

### 구조화 데이터 (JSON-LD)

검색엔진이 읽는 구조화 데이터는 `PageMeta.withJsonLd`로 추가합니다. 스크립트 태그를 직접 만들지 않습니다. 이스케이프와 `@context`는 코어가 붙입니다.

```java
PageMeta.article(event.title(), event.publishedAt(), null)
        .withJsonLd(Map.of("@type", "Event", "name", event.title(), "startDate", event.startsOn().toString(),
                "location", Map.of("@type", "Place", "name", event.venue())));
```

- 코어가 이미 추가하는 것은 다시 추가하지 않습니다: 첫 화면의 `Organization`과 `WebSite`, 나머지 화면의 `BreadcrumbList`, `PageMeta.article`로 만든 글의 `Article`.
- 여러 번 호출하면 호출한 만큼 추가됩니다. 값이 없는 항목은 추가하지 않습니다(`Map.of`는 `null`을 받지 않습니다).
- **화면에 표시되는 내용만 포함합니다.** 화면에 없는 별점이나 가격을 포함하면 검색엔진이 규칙 위반으로 판단합니다. 누구나 받는 HTML이므로 회원만 열람하는 내용과 개인정보도 포함하지 않습니다.
- 첫 HTML에만 들어갑니다. 화면 안에서 옮겨 간 뒤에는 변경되지 않으며, 검색엔진은 주소마다 첫 HTML을 읽으므로 그대로 둡니다.

### HTML은 `RenderedHtml`로만 내보냅니다

정화하지 않은 HTML이 화면에 들어가면 방문자의 브라우저에서 다른 사람이 입력한 스크립트가 실행될 수 있습니다. 그래서 화면과 첫 HTML에 HTML로 출력하는 값은 문자열이 아니라 `RenderedHtml`(`dev.isaacwell.kasl.html`)입니다. 코어만 이 타입의 값을 만듭니다.

| 하는 일 | 방법 |
| --- | --- |
| 편집기로 작성한 본문 내보내기 | `HtmlBodies.render`(공개), `renderPreview`(관리자 미리보기), 회원의 글은 `MemberBodies.render`가 `RenderedHtml`을 돌려줍니다. 응답 record의 항목도 타입은 `String`이 아니라 `RenderedHtml`, 이름은 `renderedHtml`로 둡니다. 편집 화면에 주는 저장본(`body`, `bodyHtml`)과 이름이 같으면 출력본을 다시 저장하거나 저장본을 화면에 그대로 넣기 쉽습니다. JSON으로는 문자열입니다 |
| 사이트가 만든 HTML 내보내기(외부 자료를 변환한 것, 소스에 둔 정적 HTML) | `bodies.render(Owner.of("<종류>", 번호), html, locale)`에 넘깁니다. 저장한 적이 없는 HTML도 됩니다. 편집기 본문과 같은 허용 목록으로 정화하므로 `class`·`style`과 스크립트는 없어지고, 이미지는 그 소유자에 연결한 파일만 남습니다. 표의 병합과 링크는 그대로입니다 |
| 모양을 직접 정해야 하는 정적인 내용 | HTML 문자열로 만들지 않고 React 화면으로 만듭니다. 첫 HTML에는 `withText`와 `withLink`로 글자를 넘깁니다 |
| 화면에 그리기 | 응답의 값을 `Prose`나 `BodyHtml`에 그대로 넘깁니다. 화면의 타입도 `RenderedHtml`이라 다른 문자열을 넘기면 타입 검사가 실패합니다 |
| 저장하기 | `RenderedHtml`은 저장하지 않습니다. 이미지 주소처럼 내보낼 때마다 달라지는 값이 포함되어 있습니다. 저장하는 것은 `save`가 돌려준 `SavedBody`입니다 |

문자열을 이 타입으로 변환하는 방법은 차단되어 있습니다: `RenderedHtml.ofSanitized`를 사이트 코드에서 호출하면 구조 검사(`KaslArchitectureRulesTest`)가, 화면 코드에서 `as RenderedHtml`로 단언하면 린트(`kasl/no-rendered-html-cast`)가 실패합니다. 요청 본문의 항목으로 사용하면 요청을 읽지 못합니다.

## 개인정보를 다루는 메뉴

신청자·회원처럼 사람의 정보를 관리자 화면에 보여 주는 기능은 메뉴를 **개인정보 처리 메뉴**로 등록합니다(`AdminMenu.site(…).withPersonalData()`). 이 메뉴의 조회·다운로드는 접속기록의 "수행 업무"라서 코어가 감사 로그에 자동으로 남깁니다. 기능 코드는 기록 메소드를 호출하지 않고 응답의 모양만 맞춥니다.

| 할 일 | 방법 |
| --- | --- |
| 조회 응답 | 목록의 항목 DTO와 상세 DTO가 `PersonalDataView`를 구현합니다. `subjectRef()`는 `"applicant:" + id`처럼 `<종류>:<id>`를 돌려줍니다. 이름·이메일 같은 개인정보 자체를 포함하지 않습니다(감사 로그는 3년 남습니다) |
| 목록 | `PageResponse<…>`나 `List<…>`로 돌려주면 화면에 표시된 사람 전부가 한 행에 남습니다. 목록에는 꼭 필요한 항목만 싣습니다 |
| 개인정보가 없는 조회 | 건수·선택지처럼 사람의 정보가 없는 응답은 `@NotPersonalData("이유")`를 붙입니다. 붙이지 않으면 앱이 시작하지 않습니다 |
| 다운로드 | 동작은 `EXPORT`, 응답은 `PersonalDataExport`(파일 이름, 형식, 내용, 담긴 사람의 참조). 사유는 화면이 쿼리 `reason`으로 보내고 코어가 검사·기록합니다. `@RequiresReauth`를 함께 붙입니다 |
| 화면 | 목록·상세 화면의 제목 바로 아래에 공통 안내 `PersonalDataNotice`(`@isaacwell/kasl/admin`)를 둡니다. 문구는 모든 개인정보 화면에서 같고, 그 화면만의 사실이 있으면 자식으로 한 문장 덧붙입니다 |
| 테스트 | 누락 검사(`PersonalDataAccessRecordTest`)는 사이트 플러그인이 만들어 추가합니다(아래 "테스트"). 상세 열람의 기록은 기능 테스트에서 `kasl_audit.audit_log`의 `personal-data.view` 행으로 확인합니다 |

공개 폼(`PublicForm`)으로 받은 제출은 코어가 이 규칙을 이미 지킵니다. 기능이 자기 테이블에 사람의 정보를 저장하면 아래 "정보주체의 종류로 등록하기"와 "처리방침에 처리 내용 선언하기"도 합니다.

자주 틀리는 점:

- 목록 응답에 이름·이메일 전체를 싣지 않습니다. 목록에는 가린 값이나 꼭 필요한 항목만 두고, 전체는 상세에서 확인합니다(상세 열람이 한 사람씩 기록됩니다).
- `subjectRef()`에 이름이나 이메일을 포함하지 않습니다. `<종류>:<id>`만 지정합니다.
- 개인정보 처리 메뉴는 처음 만든 "콘텐츠 담당자" 역할에 들어가지 않고, 나중에 추가한 메뉴가 기존 역할에 자동으로 붙지도 않습니다. 열람할 사람의 역할에 최고관리자가 권한을 부여합니다.
- 메뉴의 업무 묶음(`AdminMenuGroup`: 콘텐츠, 소통·접수, 개인정보, 보안·점검, 설정)과 개인정보 처리 여부는 화면이 아니라 백엔드의 `AdminMenu` 등록에서 정합니다. 관리자 왼쪽 메뉴와 역할 편집 화면의 권한 표가 모두 이 값을 따르고, 프론트 메뉴 항목에 메뉴 키와 `group`을 함께 지정하면 타입 오류입니다. 글을 작성하는 기능은 `CONTENT`, 방문자의 신청·접수를 다루는 기능은 `ENGAGEMENT`, 설정 화면은 `SETTINGS`입니다.

### 정보주체의 종류로 등록하기 (`DataSubjectKind`)

기능이 **자기 테이블에 사람의 정보를 저장하면** 그 기록을 정보주체의 종류로 등록합니다(`dev.isaacwell.kasl.privacy.DataSubjectKind` 빈). 등록하면 그 사람들이 다음에 들어갑니다.

- 정보주체 요구(열람·정정·삭제 등)와 제3자 제공 기록에서 관리자가 이름으로 찾아 선택하는 목록
- 감사 로그의 정보주체 필터와 이름 표시
- 개인정보 이용·제공 내역 통지(「개인정보 보호법」 제20조의2)의 대상인지 판단할 때 보는, 이 사이트가 개인정보를 보관하는 사람의 수

등록하지 않으면 관리자가 이 자료를 누락한 채 요구에 답하거나 사람 수를 적게 셉니다. **KASL은 등록하지 않은 것을 찾아내지 못하므로** 개인정보를 저장하는 테이블을 만들 때마다 확인합니다.

등록하지 않는 것: 공개 폼(`PublicForm`)의 제출(코어가 `form-submission`으로), 회원과 회원이 작성한 것(회원 모듈이 `member`로), 비회원 댓글(댓글 모듈이 `comment`로).

상담 신청(`site.counsel`)의 예입니다. SQL은 기능의 저장소 클래스에 상수로 둡니다.

```java
/** 이름은 일부만 넣어도, 이메일은 전체가 같을 때만 찾는다. */
static final String SUBJECT_SEARCH_SQL = """
        SELECT id, name AS label, email, created_at AS date FROM site.counsel
         WHERE name ILIKE :pattern ESCAPE '\\' OR lower(email) = lower(:exact) OR id = :id
        """;

static final String SUBJECT_DESCRIBE_SQL = """
        SELECT id, name AS label, email, created_at AS date FROM site.counsel WHERE id IN (:ids)
        """;
```

```java
@Bean
DataSubjectKind counselDataSubjectKind(JdbcClient jdbcClient) {
    return DataSubjectKind.of("counsel", "site.counsel.name",
            DataSubjectSearch.sql(jdbcClient, CounselRepository.SUBJECT_SEARCH_SQL,
                    CounselRepository.SUBJECT_DESCRIBE_SQL),
            SubjectExistence.table(jdbcClient, "site.counsel"),
            SubjectCount.records(jdbcClient, "SELECT count(*) FROM site.counsel"));
}
```

| 인자 | 정하는 것 |
| --- | --- |
| 이름 | `PersonalDataView.subjectRef()`의 앞부분과 같은 글자(`"counsel:" + id`의 `counsel`). 다르면 감사 로그에서 그 사람의 기록을 찾지 못합니다. 다른 종류(`member`, `form-submission`, `comment` 포함)와 겹치지 않게 짓습니다 |
| 표시 이름 | 메시지 키. 관리자 화면의 종류 목록에 표시됩니다 |
| 찾기 (`DataSubjectSearch`) | 두 SQL 모두 `id`, `label`, `date`를 읽고, 있으면 `secondary`, `status`(메시지 키), `email`(코어가 가려서 표시합니다)을 읽습니다. 찾기 SQL에는 `id = :id`를 꼭 포함하고 정렬과 `LIMIT`은 작성하지 않습니다 |
| 파기 확인 (`SubjectExistence`) | 행을 삭제하는 기능이면 `table`, 행은 남기고 개인정보 열만 비우는 기능이면 `sql`로 개인정보가 남은 id만 돌려줍니다. 코어의 밤 작업이 파기된 기록에 이어진 연결을 삭제합니다 |
| 세기 (`SubjectCount`) | 한 줄이 한 사람이면 `people`, 한 사람이 여러 줄일 수 있으면 `records`. 개인정보를 이미 비운 줄은 `WHERE`로 제외합니다 |
| `.withGroups(…)` | 선택. 전체나 조건에 맞는 사람을 한꺼번에 제3자에게 제공하는 기능만 붙입니다 |

지켜야 할 것:

- **가린 값과 표시되지 않는 값은 일부로 찾지 않습니다.** 이메일·전화번호는 `:exact`로 전체가 같을 때만 찾습니다. `:pattern`으로 찾으면 검색어를 변경해 가며 가린 값을 알아낼 수 있습니다. `:pattern`은 결과에 그대로 표시되는 이름에만 사용하고 본문에서는 찾지 않습니다.
- `label`과 `secondary`에는 그 사람을 알아보는 데 필요한 것만 포함합니다. 주민등록번호, 건강 정보, 상담 내용을 포함하지 않습니다. 이메일은 `secondary`가 아니라 `email` 열로 읽어야 가려집니다.
- 권한과 재인증, 열람 기록은 코어가 담당합니다. 관리자가 결과를 확인할 때마다 누구의 기록을 봤는지 남고, 검색어는 남기지 않습니다. 기능이 다시 기록하지 않습니다.
- 등록해도 보관 기간이 지난 기록의 삭제, 요구에 따른 정정과 삭제는 기능이 만듭니다. 테이블의 보관 성격도 따로 밝힙니다([modules.md](modules.md) "테이블의 보관 성격").
- 유출 통지 메일은 회원, 공개 폼 제출자, 비회원 댓글 작성자에게만 KASL의 화면에서 보냅니다. 이 종류의 사람에게는 기능이 가진 연락처로 따로 알려야 한다는 것을 관리자에게 안내합니다.
- `.withConsents(…)`는 회원 모듈이 사용하는 것이라 사이트는 붙이지 않습니다. 호출하면 빌드가 실패합니다(`@ModuleApi`).

틀렸을 때 드러나는 모습:

| 틀린 것 | 드러나는 곳 |
| --- | --- |
| 찾기·파기 확인·세기 가운데 하나를 빠뜨림 | 컴파일되지 않습니다 |
| 찾기 SQL이 실행되지 않음, 필수 열이 없음, 모르는 이름의 열이 있음, `:id`가 없음 | 앱이 시작하지 않고 종류나 SQL을 알립니다. 시작 계약 테스트(`KaslStartupTest`)도 실패합니다 |
| 이름이 다른 종류와 겹침, 표시 이름의 문구가 없음 | 앱이 시작하지 않고 이름이나 메시지 키를 알립니다 |
| 다시 보이기·파기 확인·세기 SQL이 실행되지 않음, 다시 보이기에 필수 열이 없음, 파기 확인에 `:ids`가 없음, 파기 확인이 id가 아니라 글자나 건수를 돌려줌 | 앱이 시작하지 않고 종류와 틀린 부분을 알립니다. 테이블이 비어 있어도 드러납니다 |
| 파기 확인이 다른 열(예: `member_id`)을 돌려줌 | 요청하지 않은 번호가 섞여 있으면 밤 작업이 연결을 삭제하지 않고 실패합니다(로그 ERROR). **시작할 때는 드러나지 않습니다** |
| 파기 확인의 조건이 틀려 남아 있는 기록이 빠짐, 세기의 조건이 틀림 | **KASL이 알 수 없습니다.** 파기 확인이 틀리면 밤 작업이 제공 기록과 요구에 이어진 연결을 삭제하고 되돌릴 수 없으므로, 아래의 계약 테스트로 확인합니다 |

종류마다 계약 테스트가 있어야 합니다. `kasl-test`의 `DataSubjectKindContractTest`를 상속해 기록을 만들고 파기하는 방법을 구현합니다. 없으면 시작 계약 테스트(`KaslStartupTest`)가 종류의 이름과 함께 실패합니다.

```java
@KaslIntegrationTest(classes = SiteApplication.class)
class CounselDataSubjectKindTest extends DataSubjectKindContractTest {

    @Override
    protected String kindType() {
        return "counsel";
    }

    @Override
    protected Created create() {
        long id = applyForCounsel("김상담", "counsel@example.org"); // 기능의 API로 한 건을 만든다
        // 찾을 수 있어야 하는 말, 결과에 보이지 않고 일부로 찾을 수도 없어야 하는 값
        return new Created(id, List.of("상담", "counsel@example.org"), List.of("counsel@example.org"));
    }

    @Override
    protected void erase(long id) {
        deleteCounsel(id); // 본인 삭제, 관리자의 파기, 보관 기간이 지난 뒤의 작업 가운데 실제 방법
    }
}
```

찾기와 다시 보이기, 가린 값의 일부로 찾지 못하는지, 파기 확인, 세기를 실제 DB에서 확인합니다. 샘플 기능은 아직 없습니다. 이 타입들은 1.0.0 전에 변경될 수 있고, 변경되면 그 버전의 업그레이드 안내에 기재합니다.

### 처리방침에 처리 내용 선언하기 (`PersonalDataProcessing`)

기능이 자기 테이블에 개인정보나 글을 저장하면 처리 내용을 빈으로 선언합니다. 선언한 내용은 개인정보 처리방침의 처리 목적·항목 표, 아동용 개인정보 안내, 국외 이전의 근거, 회원의 닉네임이 표시되는 기능의 표(회원이라는 사실이 민감정보인 사이트만)에 자동으로 들어갑니다. 관리자는 개발자가 무엇을 저장하게 만들었는지 알 수 없으므로 초안 작성 도우미가 묻지 않습니다. **코드의 선언이 곧 처리방침의 내용입니다.**

선언하지 않는 것: 공개 폼(`PublicForm`), 회원 가입에서 더 받는 항목(`MemberExtension`)과 선택 동의(`MemberConsentItem`), 거래 기록(`TradeRecordSource`). 자기 정의에서 자동으로 들어갑니다.

```java
@Bean
PersonalDataProcessing counselProcessing(@Qualifier("counselDataSubjectKind") DataSubjectKind counsel) {
    return PersonalDataProcessing
            .of("counsel", ProcessingBasis.CONSENT, ProcessingSubjects.SITE_USERS, MemberNickname.NOT_SHOWN,
                    "site.counsel.policy")
            .withTables("site.counsel", "site.counsel_reply")
            .withSubjects(counsel)
            .withEmails();
}
```

| 자리 | 선택하는 것 |
| --- | --- |
| 이름 | 보통 기능의 이름. 선언마다 다르게 지정합니다 |
| `ProcessingBasis` | 수집·이용의 근거(「개인정보 보호법」 제15조 ① 각 호). 신청을 받아 처리하거나 회원에게 제공하는 기능은 흔히 `CONTRACT`입니다. `CONSENT`는 기능의 화면이 실제로 동의를 받고 동의하지 않을 수도 있을 때만 선택합니다. `LEGAL_OBLIGATION`이면 법령과 조문을 지정합니다 |
| `ProcessingSubjects` | 사이트를 이용하면서 자기 정보를 낸 사람이면 `SITE_USERS`, 관리자가 등록한 명부처럼 자기 정보를 이 사이트에 직접 내지 않은 사람이면 `OTHER_PEOPLE`. 서버, 백업, 이메일 업체가 해외에 있는 사이트의 처리방침에 `SITE_USERS`는 사이트 이용계약을 국외 이전의 근거로 기재하고, `OTHER_PEOPLE`은 근거 없이 국외로 이전된다는 사실만 기재합니다. 두 경우가 모두 있으면 선언을 둘로 나눕니다. 국외 이전에 별도 동의를 받을 기능은 이 선언이 아니라 공개 폼(`PublicForm`)으로 만듭니다 |
| `MemberNickname` | 회원의 닉네임(이름, 프로필 사진 포함)이 본인과 관리자가 아닌 사람에게 표시되면 `SHOWN_TO_OTHERS`. 회원만 열람하는 화면도 해당합니다 |
| 문구 접두어 | 아래 문구의 앞부분 |
| `withTables`·`withSubjects` | 이 처리의 테이블과 정보주체의 종류. 누락하면 앱이 시작하지 않습니다 |
| `withRetention` | 기한이 지난 행을 삭제하는 선언(`RetentionSchedule`). 보유 기간 문구의 `{0}`에 실제로 삭제하는 기간이 들어갑니다. [modules.md](modules.md#기한이-지난-행-삭제하기-retentionschedule) |
| `withEmails()` | 기능이 정보주체에게 이메일을 보내면 붙입니다(답변, 결과 안내) |

글은 기능의 문구 사전(`messages/site/<기능>.properties`)에 한국어로 둡니다. 처리방침이 한국어라 다른 언어 파일에는 두지 않아도 됩니다. 고객의 방문자가 읽는 글이므로 합니다체로 작성하고 개발 용어를 사용하지 않습니다.

| 키 | 내용 | 필요한 때 |
| --- | --- | --- |
| `<접두어>.name` | 기능의 이름. 예: `상담 신청` | 언제나 |
| `<접두어>.purpose` | 처리 목적. 예: `상담 신청의 접수와 답변` | 언제나 |
| `<접두어>.items` | 저장하는 항목 전부. 자동으로 남는 것(작성 일시, 회원 번호)도 기재합니다 | 언제나 |
| `<접두어>.retention` | 언제 삭제하는지. 본인 삭제, 기한 삭제, 회원 탈퇴 때 실제로 하는 일과 같아야 합니다. `withRetention`으로 연결하면 기간을 직접 적지 않고 `{0}`으로 적습니다(여러 개면 연결한 순서대로 `{1}`, `{2}`) | 언제나 |
| `<접두어>.law` | 법령과 조문 | `LEGAL_OBLIGATION` |
| `<접두어>.nickname.audience`, `.nickname.shown` | 닉네임을 볼 수 있는 사람(예: `로그인한 회원`), 함께 표시되는 정보(예: `닉네임, 글의 제목과 본문`) | `SHOWN_TO_OTHERS` |
| `<접두어>.child.purpose`, `.child.items`, `.child.retention` | 목적, 항목, 보유 기간을 어린이가 읽는 쉬운 말로 | `kasl.member.under-14: guardian-consent` |

예시는 데모의 `memberpost/MemberPostFeature.java`와 `messages/site/member-post.properties`입니다.

| 틀린 것 | 드러나는 곳 |
| --- | --- |
| 근거, 어떤 사람의 정보인지, 닉네임이 보이는지를 빠뜨림 | 컴파일되지 않습니다 |
| `RetentionTables.heldBy`로 선언한 `site` 스키마의 테이블이나 등록한 `DataSubjectKind`를 가리키는 선언이 없음, 이름이 겹침, 필요한 문구가 없음 | 앱이 시작하지 않고 테이블이나 종류의 이름, 없는 문구의 키를 알립니다 |
| 기한 삭제 선언(`RetentionSchedule`)을 연결하지 않음, 연결했는데 문구에 `{0}`이 없음 | 앱이 시작하지 않고 선언의 이름과 문구의 키를 알립니다 |
| 콘텐츠 종류의 테이블이나 `notHeld`·`contentOf`로 선언한 테이블에 개인정보를 둠, 테이블 없이 외부로 보내기만 함 | **KASL이 알 수 없습니다.** 빈을 직접 등록합니다 |
| 선언한 근거·항목·보유 기간이 실제 동작과 다름, 닉네임이 보이는데 `NOT_SHOWN`으로 적음, 이메일을 보내는데 `withEmails()`를 붙이지 않음 | **KASL이 알 수 없습니다.** 처리방침이 사실과 달라집니다. 저장하는 열이나 삭제 규칙을 수정할 때 문구도 함께 수정합니다 |

선언을 추가하거나 글을 수정해 배포하면 시행 중인 처리방침에 "갱신 필요"가 뜹니다. 시행한 버전의 본문은 자동으로 변경되지 않으므로, 관리자가 새 버전을 시행해야 합니다. 새 버전을 시행하기 전에도 기능은 개인정보를 받으니, 배포하기 전에 고객에게 알려 시행 시기를 맞춥니다.

## 공개 범위와 공개 검색 (`publicContent`·`publicContentWithSearch`·`membersOnly`)

콘텐츠 종류를 등록할 때 `ContentType.of(…)` 바로 뒤에서 공개 범위를 **반드시** 선택합니다(선택하지 않으면 `ContentType`이 되지 않아 컴파일되지 않습니다). 댓글·신고·공개 검색은 이 값을 읽으므로 다른 곳에 다시 작성하지 않습니다.

| 선택하는 것 | 뜻 |
| --- | --- |
| `.publicContent()` | 공개 상태이면 로그인 없이 누구나 읽는 글. 공개 검색에는 추가하지 않습니다 |
| `.publicContentWithSearch()` | 위와 같고, 공개된 글을 공개 검색(방문자 AI가 답할 때 찾아보는 지식)에 추가합니다 |
| `.membersOnly((id, memberId) -> …)` | 회원만 열람하는 글(API가 `/api/member/**`, [modules.md](modules.md) "회원만 보는 콘텐츠"). 인자는 그 회원이 그 글을 볼 수 있는지이고 글의 읽기 API가 사용하는 검사를 그대로 호출합니다(모든 회원이 보면 `true`). 공개 검색에 추가하는 길이 없습니다. 공개 API·`/api` 밖의 요청·첫 HTML·sitemap·RSS에서 그 테이블을 읽으면(JPA, `JdbcClient` 모두) 코어가 차단하고(404, ERROR 로그), 공개해도 파일은 비공개로 남습니다 |

```java
ContentType.of("notice", Notice.class, "notice", "site.notice.label", Notice::getTitle)
        .publicContentWithSearch()
        .withHtmlColumns("body");
```

- 공개 검색은 공개 상태이면 **로그인 없이 누구나 읽는** 종류에만 선택합니다(묶음마다 공개 범위가 다른 글, 따로 승인을 거치는 글은 `publicContent()`).
- 기본값이 없는 이유: "공개"가 기본이면 회원 전용을 누락한 글의 댓글이 공개 API로 새고, "회원 전용"이 기본이면 공개 글을 누락한 실수가 조용히 기능을 차단합니다. 둘 다 눈에 띄지 않으므로 선택하게 합니다.
- 예시: `examples/demo-site/backend/…/examplepost/ExamplePostFeature.java`.

## 다시 적용 기록 (직접 지우거나 숨기는 기능)

백업을 복원하면 백업 뒤에 삭제하거나 숨긴 것이 되살아납니다. 코어의 공개 상태(`Publishing`), 휴지통(`Trash`), 파일(`StoredFiles`), 공개 폼을 거치는 변경은 코어가 기록하고 다시 적용하므로 기능은 할 일이 없습니다. **그것을 거치지 않고 기능이 테이블의 행을 직접 삭제하거나 숨기는 곳**(회원이 자기 글을 삭제하는 API, 관리자가 댓글을 가리는 API 등)에는 아래를 꼭 둡니다.

| 할 일 | 방법 |
| --- | --- |
| 기록 | 삭제하거나 숨기는 트랜잭션에서 `ReplayLog.record("<기능>.<동작>", ReplayTarget.of("<종류>", id), 값)`. 값에는 다시 적용에 꼭 필요한 것만 포함합니다. 커밋 직전에 정해지는 값은 `Supplier`로 전달합니다. 다른 커밋 직전 작업이 끝난 뒤 파일에 기록하기 직전에 계산하며, 예외가 발생하면 트랜잭션도 롤백됩니다 |
| 포함하지 않는 값 | **정보주체를 식별하는 값(이메일, 이름, 닉네임)과 사람이 작성한 글(사유, 메모, 본문, 제목).** 대상은 id로 가리킵니다. 기록은 서버 밖 버킷에 오래 잠겨 삭제할 수 없습니다 |
| 처리기 | 그 종류의 `ReplayHandler` 빈을 `<기능>Feature`에 등록합니다. 대상이 이미 그 상태이거나 없으면 `ReplayResult.skipped(…)`로 건너뜁니다. 건너뛴 처리기는 저장한 것이 없어야 합니다(되돌려질 수 있습니다). 저장한 것이 하나라도 있으면 `ReplayResult.applied()`를 돌려줍니다. 처리기가 호출하는 코드에서 다시 적용 중인지 구분해야 하면 `ReplayContext.current()`로 확인합니다(예: 이미 보낸 알림을 다시 보내지 않기) |
| 넓히는 변경 | 되돌리기(가린 것을 다시 보이기)는 기록하지 않습니다. 복원 뒤에는 더 닫힌 상태가 안전합니다 |
| 테스트 | 실제 API로 삭제합니다 → 복원을 흉내 내 행을 되살립니다 → `ReplayRunner.run`을 실행합니다 → 다시 삭제되었는지 확인합니다(테스트에는 `kasl.replay.dir`을 지정합니다) |

- 신고 조치(차단·삭제)는 신고 모듈이, 탈퇴 처리는 회원 모듈이, 댓글의 숨김·삭제는 댓글 모듈이 기록합니다. 기능은 `ReportTarget.blockForReplay`·`removeForReplay`(기본 구현이 있습니다)만 맞춥니다. 글쓴이의 삭제를 다시 적용하는 처리기도 처리 중인 신고가 있으면 삭제하지 않고 잠가 둡니다(`ReportLookup.holdDeletion`, [modules.md](modules.md) "신고 처리 중의 삭제").
- 예시: `examples/demo-site/backend/…/memberpost`. `MemberPostService.delete`가 `member-post.delete`를 기록하고 `MemberPostFeature`가 처리기를 등록합니다.
- 기능을 넘기기 전에 확인합니다: 이 기능에 `DELETE FROM`이나 "숨김" 표시를 직접 수정하는 SQL·리포지토리 호출이 있습니까? 있다면 그 자리에 `ReplayLog.record`와 처리기가 있습니까?

## 테스트

기능의 테스트는 코어의 계약 테스트를 상속하고 주소와 요청 모양만 지정합니다. 표준 동작은 자동으로 검사됩니다.

| 유형 | 상속할 클래스 | 자동으로 검사되는 것 |
| --- | --- | --- |
| 게시물형 | `PublishableContractTest` | 임시·예약·숨김 글이 공개 API에 포함되지 않음, 그 이미지가 방문자에게 404, 예약 시각 뒤의 공개, 설명 요청 이미지가 있는 글의 공개 거부, 동시 수정 409, 감사 기록, 휴지통, 미리보기의 권한과 모양, 메뉴 권한, 언어별 목록, 저장한 본문의 허용 목록, 첫 HTML(공개 글의 제목·본문·og·초기 데이터, 공개가 아닌 글의 404 상태 코드, 태그 글자의 이스케이프), sitemap(공개 글만), 격리된 파일이 유출되지 않는지 |
| 정렬 목록형 | `OrderedContractTest` | 순서, 순서 변경, 동시 수정 409, 감사 기록, 휴지통, 메뉴 권한, 첫 HTML과 sitemap |
| 단일 페이지형 | `SinglePageContractTest` | 저장 즉시 공개, 본문 이미지 제공, 설명 요청 이미지의 저장 거부, 동시 수정 409, 감사 기록, 언어판, 메뉴 권한, 첫 HTML과 sitemap |

사이트 전체에 한 번씩 실행되는 계약 테스트 다섯 개는 사이트에 두지 않습니다. 사이트 Gradle 플러그인(`generateKaslSiteTests`)이 `backend/build/generated/sources/kaslSiteTests`에 만들어 추가하고, `./kasl test unit backend`가 "KASL 계약 테스트 N개를 더함"을 알립니다.

| 이름(`exclude`에 지정하는 것) | 상속하는 계약 | 만드는 클래스 | 확인하는 것 |
| --- | --- | --- | --- |
| `startup` | `SiteStartupTest` | `KaslStartupTest` | 앱이 실제 PostgreSQL 위에서 실행되는지, 웹 서버 없이 실행되는 서버 명령(`--kasl.ops`)으로도 시작하는지, 테이블의 보관 성격 선언, `backup`의 읽기 범위, 외래 키의 인덱스, 사이트가 등록한 보류 종류와 수정하는 경로가 있는 신고 대상, 개인정보 노출 점검의 대상, 정보주체의 종류, 비회원에게 공개하는 회원 글마다 계약 테스트(`HoldSnapshotContractTest`·`ReportEditContractTest`·`ExposureHiddenContractTest`·`DataSubjectKindContractTest`·`MemberPublicContentContractTest`의 하위 클래스)가 있는지 |
| `architecture` | `SiteArchitectureTest` | `KaslArchitectureRulesTest` | 코어의 내부 패키지와 자동 구성 패키지, KASL 모듈끼리만 사용하는 타입(`@ModuleApi`) 사용, 기능끼리의 참조, 휴지통 엔티티의 조회 제한, 잠금을 붙인 예약 작업의 반환형, 계약 테스트 상속 여부 |
| `openapi` | `SiteOpenApiExportTest` | `KaslOpenApiExportTest` | API 명세를 `build/openapi/site.json`으로 내보냅니다(프론트 타입 생성의 입력) |
| `permissions` | `AdminPermissionTableTest` | `KaslPermissionTableTest` | 모든 관리자 API가 로그인 없이 401, 권한 없이 403인지 |
| `personal-data` | `PersonalDataAccessRecordTest` | `KaslPersonalDataRecordTest` | 개인정보 조회 API가 감사 로그에 열람 기록을 남기는지 |

- 변경하려면 같은 계약을 상속한 테스트를 사이트에 둡니다(그러면 그 계약은 만들지 않습니다). 제외하려면 `backend/build.gradle.kts`에 `kasl { siteTests { exclude("personal-data") } }`(모르는 이름이면 빌드가 실패합니다).
- 샘플은 데모 사이트의 백엔드 테스트입니다: 데모도 다섯 개를 플러그인에서 받습니다.

기능 고유의 규칙만 따로 테스트합니다. 테스트는 로그인을 우회하지 않습니다(`AdminTestClient.loginWith("notice:VIEW")`). 기다리지 않고 `MutableClock`으로 시간을 옮깁니다. 처리방침을 시행하기 전에는 회원 가입, 개인정보를 받는 공개 폼 제출, 비회원 댓글을 받지 않고 회원 가입과 비회원 댓글은 이용약관도 시행해야 받으므로, 빈 DB에서 이것들을 하는 테스트는 준비 단계에서 `admins.enforceRequiredDocuments()`를 호출합니다(관리 API로 처리방침을 오늘 시행하고, 회원 모듈이나 신고 대상이 있으면 이용약관도 시행합니다). 비회원 댓글을 작성하는 테스트는 댓글 설정에서 비회원 댓글을 활성화한 뒤에 호출합니다: 비활성화한 채 시행한 처리방침은 비회원 댓글을 다루지 않아, 뒤에 활성화해도 받지 않습니다.

테스트 문체:

- JUnit 5, AssertJ. 메소드 이름은 `메소드명_조건_결과`(영문), `@DisplayName`은 의도를 설명하는 한국어 문장입니다.
- 테스트 대상 메소드별로 `@Nested` 클래스(`<메소드명>Test`, `@DisplayName("<메소드명> 테스트")`)로 묶습니다.
- 단계는 `// Given`, `// When`, `// Then` 주석으로 나눕니다.
- 한 테스트는 한 가지 의도만 검증합니다. 상태 검증과 행위 검증을 섞지 않습니다.
- 통합 테스트는 `kasl-test`의 PostgreSQL 18 컨테이너를 사용합니다. DB 목과 H2는 사용하지 않습니다. 목은 외부 서비스 경계(메일 발송, 캐시 퍼지, 이미지 처리)에서만 사용합니다.
- 토큰·복구 코드·세션 id 말고 비밀스러운 값(개인정보를 흉내 낸 이름·전화번호 등)을 사용하는 테스트는 `LogLeakMarkers.register(값)`으로 알립니다. 그 값이 테스트 출력에 포함되면 빌드가 실패합니다. 이메일·주민등록번호·전화번호·토큰은 알리지 않아도 모양으로 잡힙니다.
- 실제 서버 E2E(`e2e/real`)에서는 `@isaacwell/kasl/testing/e2e-real`의 `registerLogLeakMarker(값)`이 같은 일을 합니다. 쿠키와 비밀번호 입력란의 값은 `test`가 알아서 알리고, `browser.newContext()`로 따로 연 브라우저의 값은 직접 알립니다.

## 새 기능을 더하는 순서

1. `docs/features.md`에 요약: 유형, 필드, 이미지 슬롯, 권한
2. 샘플 복사와 이름 변경: 사이트 프로젝트 폴더에서 `./kasl new feature <기능> --type post|ordered|page`. 아래 파일이 모두 생기고(스키마 변경 파일은 사이트의 다음 번호), 등록할 줄과 남은 일을 알립니다. 이미 있는 이름이면 거부합니다. 아래 3~13은 생긴 파일을 수정하는 순서입니다
   스키마 변경 파일 (`db/site/V…__<기능>.sql`)
3. 엔티티, 리포지토리
4. DTO와 입력 검증
5. 등록 클래스(`<기능>Feature`)와 감사 기록 종류(`<기능>Action`), 문구 파일(`messages/site/<기능>.properties`, 샘플의 파일을 복사)
6. 서비스 (파일 연결, 공개 상태, 감사 기록)
7. 컨트롤러, 공개 페이지(`<기능>PublicPages`)
8. 테스트 (계약 테스트 상속 + 고유 규칙). `./kasl test unit backend`로 실행합니다
9. API 타입 다시 만들기: `./kasl build`(변경된 `site-api.ts`를 함께 커밋합니다, [checks.md](checks.md))
10. 프론트 `types.ts`(별칭), `api.ts`, 기능의 문구 사전(`messages.ts`, `src/i18n.ts`의 `mergeMessages`에 추가합니다)
11. 공개 화면과 `index.ts`(`export default defineFeature(…)`), `src/site.ts`의 `features`에 한 줄, 메뉴는 라우트의 `menu`나 `defineSite({ menu })`에 한 줄. `render: 'server'` 라우트의 `path`는 백엔드 `PublicPageProvider`의 패턴과 같은 글자로 ([public-screen.md](public-screen.md))
12. 관리자 화면과 `admin/index.ts`(`export default defineFeatureAdmin(…)`. 등록은 폴더로 자동으로 됩니다) ([admin-screen.md](admin-screen.md))
13. E2E 스모크

끝나면 검증합니다([checks.md](checks.md)): `./kasl build`(백엔드와 프론트의 포맷 검사, 컴파일, 테스트, 프론트 빌드)가 통과하고, 새 기능의 파일에서 `example`과 샘플의 글("행사 안내" 등)을 찾았을 때 0건이며, `./kasl start`로 실행했을 때 공개 주소의 첫 HTML과 관리자 메뉴가 맞아야 합니다.

## 자주 틀리는 점 (백엔드)

| 틀리는 것 | 결과와 맞는 것 |
| --- | --- |
| 메뉴 키, 콘텐츠 종류, 파일 소유자 종류에 다른 이름을 씀 | 콘텐츠 종류, 파일 소유자 종류, 댓글 대상에 지정한 메뉴 키가 등록한 `AdminMenu`에 없으면 앱이 시작하지 않고 가까운 키를 알립니다. 메뉴는 있지만 종류 이름이 서로 다르면 휴지통·파일 공개 범위가 서로를 찾지 못합니다. 셋 모두 기능 이름 하나를 사용합니다 |
| 관리자 메뉴의 순서를 프론트에서 정하려 함 | 서버가 정합니다. `AdminMenu.site(…).withOrder(n)` |
| 공개 API와 첫 HTML이 다른 조회를 씀 | 한쪽에만 비공개 글이 새거나 초기 데이터가 응답과 달라집니다. 같은 서비스 메소드를 호출합니다 |
| 초기 데이터의 주소를 글자로 이어 붙임 | `request.apiUrl(주소, 쿼리…)`로 만듭니다. 언어와 쿼리 정렬이 화면과 같아야 합니다 |
| 코어 API의 주소를 내부 패키지의 상수에서 가져옴 | 공개 상수와 메소드(`PopupZone.PUBLIC_API`, `PublicForm.publicApiPath(key)`, `BoardFeature.postsApiPath(slug)`)를 사용합니다. 내부 패키지는 빌드가 차단합니다 |
| 관리자 API에 `@RequiresPermission`을 빠뜨림 | 앱이 시작하지 않습니다. 사이트는 `@SuperAdminOnly`·`@AuthenticatedOnly`를 사용하지 않습니다 |
| 요청 경로를 `request.getRequestURI()`로 읽음 | `RequestPaths`로 읽습니다. 경계 규칙이 빌드에서 차단합니다 |
| 응답의 값 목록을 `String`으로 냄 | enum으로 냅니다. 프론트 타입이 값마다 구분됩니다 |
| 개인정보를 저장하는 테이블을 만들고 `DataSubjectKind`로 등록하지 않음 | 정보주체 요구, 제3자 제공 기록, 이용·제공 내역 통지의 사람 수에서 그 자료가 누락됩니다. 앱은 알리지 못합니다. 위 "정보주체의 종류로 등록하기" |
| 개인정보를 저장하는 기능을 만들고 `PersonalDataProcessing`으로 선언하지 않음 | 그 처리가 개인정보 처리방침에서 누락됩니다. `RetentionTables.heldBy`로 선언한 테이블과 등록한 `DataSubjectKind`는 앱이 시작하지 않고 이름을 알리지만, 그 밖의 것은 알리지 못합니다. 위 "처리방침에 처리 내용 선언하기" |
| 기능이 행을 직접 삭제하면서 다시 적용 기록을 두지 않음 | 복원 뒤 삭제한 것이 되살아납니다. 위 "다시 적용 기록" |
