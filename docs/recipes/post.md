# 게시물형 기능

목록(페이지 나눔, 검색)과 상세가 있고, 공개 상태·예약 공개·에디터 본문·첨부·휴지통을 갖는 기능입니다.

| 층 | 샘플 |
| --- | --- |
| 백엔드 | `examples/demo-site/backend/src/main/java/org/example/demo/examplepost`, 스키마 `…/resources/db/example-post/V1__example_post.sql`, 테스트 `…/src/test/java/org/example/demo/examplepost` |
| 프론트 | `examples/demo-site/frontend/src/features/example-post`(공개 화면과 `admin/`), 등록은 `src/site.ts`의 `features`(관리자 쪽은 `admin/index.ts`의 `default`로 자동으로) |
| E2E | `examples/demo-site/frontend/e2e/example-post.spec.ts`(관리자), `e2e/public/example-post.spec.ts`(공개) |

화면은 [admin-screen.md](admin-screen.md)와 [public-screen.md](public-screen.md)를 따릅니다.

## 스키마

샘플의 `V1__example_post.sql`을 `db/site`에 사이트의 다음 번호로 복사합니다. 열은 다섯 묶음입니다.

| 묶음 | 열 | 출처 |
| --- | --- | --- |
| 공통 | `id`, `created_at`, `updated_at`, `created_by`, `updated_by`, `version` | `BaseEntity` |
| 공개 상태 | `status`(CHECK로 네 값), `published_at`, `scheduled_at`, `locale`, `translation_group_id` | `Publishable` |
| 휴지통 | `deleted_at`, `deleted_by` | `Trashable` |
| 본문 | `body`, `html_sanitizer_version` | 에디터 본문이 있을 때 |
| 이 기능만의 항목 | 샘플은 `starts_on`, `ends_on`, `venue` | 아래 "샘플에만 있는 항목" |

기능의 필드는 샘플의 행사 날짜와 장소 자리에 둡니다. 파일을 가리키는 열은 두지 않습니다. 새 테이블은 자동으로 백업에 들어갑니다. 세션·일회용 토큰처럼 잃어도 되는 일회성 데이터의 테이블만 `kasl.backup_exclude`로 제외합니다([사이트 안내](../site-guide/README.md) "백업에서 빼는 테이블"). slug처럼 고유한 값은 "같은 언어 안에서, 삭제되지 않은 것끼리만" 고유하게 합니다(`CREATE UNIQUE INDEX … (locale, slug) WHERE deleted_at IS NULL`).

## 샘플에만 있는 항목 (행사 날짜와 장소)

샘플의 화면 이름은 "행사 안내"이고, 기본 게시판에 없는 항목으로 행사 시작일(필수), 종료일(선택), 장소(필수)를 갖습니다. 제목·본문·첨부만 있는 글이면 기능을 만들지 않고 게시판을 하나 더 두면 됩니다([modules.md](modules.md)). 자기 항목이 있는 글일 때 이 샘플을 복사하고, 아래 자리에 그 항목을 추가합니다.

`new feature --type post`는 이 항목을 함께 복사하고 그 사실을 알립니다. 그대로도 컴파일과 테스트를 통과합니다. 필요 없으면 아래 표의 자리에서 삭제하고, 다른 항목이 필요하면 같은 자리에서 변경합니다. 새 기능의 파일에서 `startsOn`·`endsOn`·`venue`·`starts_on`·`ends_on`·`changeEvent`·`EventTexts`·`행사`를 찾아 남은 곳이 없는지 확인합니다.

| 층 | 자리(샘플의 이름) | 삭제할 것 |
| --- | --- | --- |
| 스키마 | `V1__example_post.sql` | `starts_on`, `ends_on`, `venue` 열과 제약 `example_post_dates_ck` |
| 엔티티 | `ExamplePost` | 필드 셋, 생성자의 인자, `changeEvent`, getter |
| 요청·응답 | `ExamplePostDtos` | `MAX_VENUE_LENGTH`와 다섯 record의 `startsOn`·`endsOn`·`venue` |
| 서비스 | `ExamplePostService` | `requireEventDates`와 호출하는 자리(등록·수정), 생성자 인자 `eventTexts`, `feedSummary`(RSS 요약은 `RssItem.summaryOf(본문)`만 남깁니다), 번역 글을 만들 때 복사하는 값 |
| 첫 HTML·RSS의 글 | `ExamplePostEventTexts`, `ExamplePostPublicPages` | 파일 하나와, 상세의 `withText` 반복문과 생성자 인자 |
| 백엔드 문구 | `messages/site/example-post.properties`와 `_en` | `….event.*`, `….error.ends-before-starts` |
| 백엔드 테스트 | `ExamplePostApiTest`, `ExamplePostCommentTest`, `ExamplePostViewCountTest` | 요청의 세 값, `EventTest` |
| 공개 화면 | `ExamplePostEvent.tsx`, `index.ts` | 파일 하나와 내보내기. `ExamplePostArticle`·`ExamplePostListPage`·`ExamplePostTagPages`에서 `<ExamplePostEvent …>` |
| 관리자 화면 | `ExamplePostAdminListPage.tsx`, `ExamplePostAdminEditPage.tsx` | 목록의 열 하나. 편집 화면의 입력란 셋, 폼 값·검증·요청 값, `useSaveFailure`의 `fields`, `MAX_VENUE_LENGTH` |
| 화면 문구 | `messages.ts`(언어마다) | `….event.*`, `….field.startsOn*`, `….field.endsOn*`, `….field.venue*` |
| 화면 테스트 | `test/example-post.test.tsx` | 응답 샘플의 세 값, 항목을 채우는 줄, 날짜 검증 테스트 |

항목을 추가할 때 샘플에서 확인할 것:

- 날짜만 있는 값은 `LocalDate`(DB `date`, JSON `YYYY-MM-DD`)로 다룹니다. 시각(`Instant`)으로 변경하면 시간대에 따라 하루가 밀립니다. 화면은 `DateText`, 첫 HTML과 RSS는 `KstTime.formatDate`로 표시합니다.
- 두 값 사이의 규칙(종료일이 시작일보다 앞서지 못함)은 DB 제약, 서비스의 검증(어느 입력란의 오류인지 함께), 화면의 검증 세 곳에 둡니다.
- 공개 화면의 항목은 이름과 값의 목록(`<dl>`)으로 그립니다. 화면을 보는 사람과 화면 낭독기를 사용하는 사람이 "행사 날짜", "장소"라는 이름을 함께 받습니다.
- 목록의 순서는 게시 시각 내림차순 그대로입니다. 계약 테스트가 이 순서를 확인합니다.

## 엔티티

```java
@Entity
@Table(name = "notice")
@SQLRestriction("deleted_at is null")
public class Notice extends Publishable implements Trashable {
```

- `@SQLRestriction`이 휴지통 글을 모든 조회에서 제외합니다. 누락하면 빌드가 실패합니다.
- 상태를 변경하는 메소드를 만들지 않습니다. 본문은 `changeBody(sanitizedHtml, sanitizerVersion)` 하나로 변경합니다.

## 등록 (`NoticeFeature`)

빈 셋을 등록합니다. 이름은 모두 기능 이름입니다.

- `AdminMenu.site("notice", "site.notice.menu", AdminMenuGroup.CONTENT, VIEW, CREATE, UPDATE, DELETE)` (관리자 메뉴와 권한 표의 묶음은 `AdminMenuGroup`, 메뉴의 순서는 `.withOrder(n)`)
- `ContentType.of("notice", Notice.class, "notice", "site.notice.label", Notice::getTitle).publicContent().withHtmlColumns("body")`: 공개 범위(`publicContent()`·`publicContentWithSearch()`·`membersOnly(권한 판단)`)는 `of` 바로 뒤에서 반드시 선택합니다(`README.md` "공개 범위와 공개 검색")
- `FileOwnerType.of("notice", "notice")` (대표 이미지가 있으면 `.withRepresentativeRole("cover")`)

첨부하는 자리마다 허용할 형식이나 크기가 다르면 `DocumentRule` 빈을 함께 등록합니다(아래 "자리마다 허용할 형식과 크기").

`ContentType`에 더 붙일 수 있는 것: 주소에 사용하는 고유한 이름이 있으면 `.withSlugColumn("slug")`(휴지통 복구의 충돌 안내), 번역 만들기는 `.withTranslation(…)`(아래 "AI 도움 표시와 번역 만들기"). 글 종류에 대한 사실(공개 범위, 공개 검색, 번역)은 이 등록 한 곳에 붙이고 댓글·번역은 이것을 읽습니다.

### 자리마다 허용할 형식과 크기

문서 첨부는 사이트 전체의 설정(`kasl.files.document-max-size`, `kasl.files.allow-zip`)을 따릅니다. 한 자리에만 다른 규칙이 필요하면 `DocumentRule` 빈을 등록합니다. 예를 들어 사이트 전체에서는 ZIP을 거부하고 "서식 묶음"에만 허용합니다.

```java
@Bean
DocumentRule noticeForms() {
    return DocumentRule.of("notice", "form", Set.of(DocumentType.PDF, DocumentType.ZIP))
            .withMaxSize(DataSize.ofMegabytes(10));
}
```

- 첫 값은 `FileOwnerType`의 이름, 둘째 값은 `StoredFiles.link(owner, role, …)`의 `role`과 같습니다. 화면에는 `<AttachmentsField place={{ ownerType: 'notice', role: 'form' }} …/>`로 같은 이름을 지정합니다. 화면은 허용하는 형식과 크기를 서버에서 읽어 안내합니다.
- 서버는 업로드할 때 그 자리의 규칙과 권한(그 메뉴의 `CREATE`나 `UPDATE`)을 확인하고, 글에 연결할 때 연결하는 자리의 규칙을 다시 확인합니다. 그래서 이 자리에 업로드한 ZIP을 일반 첨부로 연결할 수 없습니다. 거부하면 `fileIds` 오류로 400을 돌려줍니다.
- 규칙이 있는 자리에는 문서만 연결할 수 있습니다. 이미지는 다른 `role`로 연결합니다.
- 크기는 `kasl.files.document-max-size`를 넘을 수 없습니다. 넘거나, 같은 자리의 규칙이 둘이거나, `FileOwnerType`이 없으면 앱이 시작하지 않습니다.
- 규칙을 나중에 좁혀도 이미 첨부한 파일은 그대로 남고, 그 글을 저장하거나 번역 글을 만들 수 있습니다.
- ZIP 안의 새 형식 Office 문서(docx·xlsx·pptx)는 앱의 매크로 구조 확인을 거치지 않고 바이러스·VBA 매크로 검사(clamd)만 받습니다. 꼭 필요한 자리에만 허용합니다.

## API (계약 테스트가 전제하는 모양)

| 메소드와 주소 | 권한 | 내용 |
| --- | --- | --- |
| `GET /api/public/notices?page&size&q&locale` | 누구나 | 공개 글의 목록(`PageResponse`) |
| `GET /api/public/notices/{id}?locale` | 누구나 | 공개 글의 상세. 공개가 아니면 404 |
| `GET /api/admin/notices?page&size&q&locale` | `VIEW` | 휴지통에 없는 글 전부. `locale`(`KaslLocales.LOCALE_PARAMETER`, `KaslLocales.filterTag`로 읽습니다)이 있으면 그 언어의 글만, 없으면 모든 언어(관리자 목록의 언어 필터) |
| `GET /api/admin/notices/{id}` | `VIEW` | 편집 화면에 채울 값(본문은 `BodyView`) |
| `GET /api/admin/notices/{id}/preview` | `VIEW` | 공개 상세와 같은 모양(파일 주소는 서명된 임시 주소) |
| `POST /api/admin/notices` | `CREATE` | 등록 → 201. 새 글은 임시 상태 |
| `PUT /api/admin/notices/{id}` | `UPDATE` | 수정. 요청에 `version` |
| `POST /api/admin/notices/{id}/status` | `UPDATE` | 공개 상태 변경(`PublishStatusRequest`: `status`, `publishAt`, `version`) |
| `DELETE /api/admin/notices/{id}` | `DELETE` | 휴지통으로 → 204 |

복구와 영구 삭제는 코어의 `/api/admin/trash`가 합니다. 관리자 응답에는 `id`, `version`, `status`를 포함합니다.

## 서비스의 기본 구조

```java
@Transactional
public NoticeAdminDetail update(AdminPrincipal admin, long id, NoticeRequest request) {
    Notice notice = repository.findById(id).orElseThrow(NotFoundException::new);
    if (request.version() == null || request.version() != notice.getVersion()) {
        throw new ConflictException();
    }
    notice.changeTitle(request.title());
    SavedBody body = bodies.save(admin, Owner.of("notice", id), request.body());
    notice.changeBody(body.html(), body.sanitizerVersion());
    publishing.verify(notice);          // 공개 중인 글에 설명 없는 이미지가 생기지 않았는지
    auditLog.record(AuditEntry.builder(NoticeAction.UPDATE).target("notice", id, notice.getTitle()).build());
    repository.flush();                 // 응답에 새 버전을 싣는다
    return adminDetail(notice);
}
```

- 등록은 먼저 `repository.save(new Notice(…))`로 id를 얻은 뒤 본문과 파일을 붙입니다(파일 연결에 id가 필요합니다).
- 공개용 조회는 `findByIdAndStatusAndLocale(id, PublishStatus.PUBLISHED, locale)`처럼 상태와 언어를 조건에 포함합니다.
- 공개 화면의 첫 HTML과 sitemap은 `NoticePublicPages`(`PublicPageProvider`)가 같은 공개용 메소드로 만듭니다. 패턴은 목록 `/notices`와 상세 `/notices/:id`, 계약 테스트의 `pagePath()`는 목록 주소입니다(`README.md` "공개 화면의 첫 HTML").

## AI 도움 표시와 번역 만들기 (선택)

`kasl-ai`를 추가한 사이트에서만 사용되고, 추가하지 않아도 아래 코드는 그대로 실행됩니다(빈이 없으면 아무 일도 없습니다).

- **AI 도움 기록**: 저장 요청에 `@Nullable AiAssistClaim aiAssist`를 추가하고, 서비스가 `ObjectProvider<AiAssistMarks>`로 받아 저장하는 트랜잭션에서 `marks.claim(owner, request.aiAssist())`를 호출합니다. 관리자 목록·상세 응답에는 `find`·`findAll`의 값을, 공개 상세에는 `publicLabel`의 값을 싣습니다(화면이 "AI 번역"을 표시합니다). 영구 삭제의 기록 정리는 코어의 휴지통이 합니다.
- **번역 만들기**: 콘텐츠 종류에 `.withTranslation(TranslationSource.of(번역할 글자, 임시 글 만들기))`를 붙입니다(빈을 따로 등록하지 않습니다). 첫 함수 `id -> TranslationText`는 번역할 제목과 본문, 둘째 `(admin, sourceId, target, title, body) -> 새 id`는 새 언어의 **임시 글**을 만듭니다(번역하지 않는 값과 첨부는 원문에서 복사). 서비스는 콘텐츠 종류에 기대므로 등록 메소드가 `ObjectProvider<NoticeService> notices`로 받아 함수 안에서 `notices.getObject()`로 꺼냅니다(바로 받으면 순환이 생깁니다). 번역 묶음, 권한(그 종류 메뉴의 `VIEW`와 `CREATE`), 감사 기록, AI 번역 기록은 코어(`Translations`)가 합니다. 공개 상태가 없는 종류에는 붙일 수 없습니다. 샘플: `ExamplePostFeature`(`examplePostContent`)와 `ExamplePostService`의 `translationText`·`createTranslationDraft`.

번역 만들기는 화면에도 등록해야 표시됩니다(언어를 둘 이상 활성화한 사이트).

| 자리 | 할 일 |
| --- | --- |
| `admin/index.ts` | `export const noticeTranslation: TranslationType = { type: 'notice', label: i18n.text('site.notice.kind'), editPath: noticePath };` `type`은 백엔드의 콘텐츠 종류 이름과 같은 글자입니다 |
| `admin/index.ts`의 `default` | `defineFeatureAdmin({ …, translations: [noticeTranslation] })`. 번역 글을 만든 뒤 `editPath(새 글의 id)`로 갑니다 |
| 편집 화면 | `<TranslationPanel type="notice" id={post.id} version={post.version} />`. 같은 묶음의 언어판과 "번역 만들기"가 표시됩니다. 언어가 하나뿐인 사이트에서는 표시되지 않습니다. `version`이 변경되면(저장·공개) 목록을 다시 불러옵니다 |
| 공개 상세 | 응답의 `aiAssist`가 `null`이 아니면 표시합니다(`kasl.aiAssist.public.<값>`). AI 번역 글은 `kasl.ai.disclose-translation`, 작성 보조 글은 `kasl.ai.disclose-writing`을 사이트가 활성화했을 때만 서버가 값을 싣습니다(둘 다 기본 끔). 샘플: `ExamplePostArticle.tsx` |

자주 틀리는 점: 백엔드에 `withTranslation`만 두고 화면의 `translations`에 등록하지 않으면 화면이 번역 글을 만든 뒤 갈 편집 화면의 주소를 모릅니다(둘을 함께 둡니다). 화면의 `type`은 콘텐츠 종류 이름과 같은 글자여야 합니다. 번역 글은 언제나 임시 상태로 만들어지고 공개는 사람이 합니다.

## RSS (선택)

목록의 최근 공개 글을 RSS 2.0으로 냅니다. 주소는 목록 주소 + `/rss.xml`(`/notices/rss.xml`, 영어는 `/en/notices/rss.xml`)입니다. XML, `application/rss+xml`, 캐시(`no-cache`와 ETag), 목록·상세의 첫 HTML에 추가하는 `<link rel="alternate">`는 코어가 합니다. 샘플: `ExamplePostFeed`, `ExamplePostService.findPublishedForFeed`.

```java
@Component
class NoticeFeed implements RssFeedProvider {
    public String listPattern() { return NoticePublicPages.LIST_PATH; }        // "/notices"
    public String title(RssFeedRequest request) { /* 목록 제목(메시지) */ }
    public List<RssItem> items(RssFeedRequest request, int limit) {
        return service.findPublishedForFeed(request.locale(), limit);
    }
}

// 서비스: 공개 목록과 같은 조건(공개 상태, 그 언어, 휴지통 밖)으로 최근 글
repository.findByStatusAndLocale(PublishStatus.PUBLISHED, locale.toLanguageTag(), PageRequest.of(0, limit, NEWEST))
        .map(n -> new RssItem("/notices/" + n.getId(), n.getTitle(), RssItem.summaryOf(n.getBody()), n.getPublishedAt(), 태그))
```

- **요약만** 싣습니다: 요약 필드가 있으면 그것, 없으면 `RssItem.summaryOf(본문 저장본)`(평문 앞 200자). 본문 HTML 전체를 포함하지 않습니다.
- 계약 테스트에서 `hasRssFeed()`를 `true`로 두면 공개 글만·그 언어만·요약만 실리는지, 응답 모양을 확인합니다.
- 검색 도구 제출: 네이버 서치어드바이저에 사이트를 등록하고 소유를 확인한 뒤(사이트 설정의 소유 확인 값) "요청 > RSS 제출"에 자주 갱신되는 기능의 피드 주소(예: `https://<사이트>/notices/rss.xml`)를 sitemap(`/sitemap.xml`) 제출과 함께 냅니다. 다른 언어의 피드는 그 언어를 색인할 검색 도구에 냅니다. 낼 수 있는 개수와 수집 주기는 서치어드바이저의 안내를 따릅니다.

## 태그 (선택)

태그는 코어가 `kasl.content_tag`에 둡니다. 기능의 테이블에 열을 추가하지 않습니다. 샘플: 데모의 `example-post`.

| 자리 | 할 일 |
| --- | --- |
| 요청·응답 | 요청에 `@Nullable List<String> tags`, 관리자 상세와 공개 상세에 `List<String> tags` |
| 서비스(등록·수정) | 본문을 저장한 뒤 `tags.set(Owner.of("notice", id), Locale.forLanguageTag(notice.getLocale()), request.tags())`. 정규화(공백·`#`·대소문자 중복, 30자·10개)와 변경된 경우의 감사 기록(`content.tags`)은 코어가 합니다. 번역 글을 만들 때는 태그를 복사하지 않습니다(언어가 다릅니다) |
| 서비스(공개) | 공개 상세: `tags.names(owner)`(공개 글을 확인한 메소드 안에서). 태그 목록: `tags.publicTags("notice", locale)`. 태그별 목록: `tags.publicName(…)`이 비면 `NotFoundException`, 아니면 `tags.publishedIds(…, page)`로 id를 받아 글을 읽습니다(공개 글만, 최근 공개순) |
| 공개 API | `GET /api/public/notices/tags` → `[{ name, count }]`, `GET /api/public/notices/tags/{tag}?page` → `{ tag, posts }` |
| `PublicPageProvider` | 패턴에 `/notices/tags`, `/notices/tags/:tag`를 추가하고 둘 다 `PageMeta.withNoindex()`(태그별 목록은 `.withPaging()`도). sitemap에는 포함하지 않습니다. 태그를 주소에 추가할 때는 화면의 `encodeURIComponent`와 같은 글자로(샘플의 `ExamplePostPublicPages.encode`) |
| 편집 화면 | `<TagsField label="태그" type="notice" locale={글의 언어} value={tags.value} onChange={…} error={tags.error} />`, 폼 값과 `useSaveFailure`의 `fields`에 `tags` |
| 공개 화면 | 상세 아래 `<TagList tags={post.tags} hrefOf={(tag) => to(noticeTagPath(tag))} />`(`noticeTagPath`는 태그를 `encodeURIComponent`로 변환해 주소에 추가합니다. 샘플의 `examplePostTagPath`), 라우트 `/notices/tags`(태그와 글 수)·`/notices/tags/:tag`(`render: 'server'`, 제목은 `dataTitle`) |
| 테스트 | 계약 테스트에서 `hasTags()`를 `true`로: 정규화, 감사 기록, 공개 글의 태그만 보이는지, 임시 글에만 붙은 태그의 404, sitemap 제외, 영구 삭제 때 삭제되는지를 확인합니다 |

자주 틀리는 점: 공개 태그 목록을 기능의 저장소에서 직접 세면 임시 글의 태그가 노출됩니다(코어의 공개 쪽 메소드를 사용합니다). 태그를 주소에 추가할 때 서버와 화면의 인코딩이 다르면 초기 데이터를 사용하지 못하고 API를 다시 호출합니다.

## 댓글 (선택, `kasl-comment`)

댓글 모듈을 활성화한 사이트([modules.md](modules.md) "댓글")에서 그 기능의 글에 댓글을 붙입니다. 테이블·API·관리자 화면·도배 방지·신고는 모듈이 합니다. 샘플: 데모의 `ExamplePostComments`와 `ExamplePostCommentTest`.

| 자리 | 할 일 |
| --- | --- |
| 백엔드 빈 | `CommentTarget.of(noticeContent).lookup(id -> …).defaults(CommentAudience.BOTH, CommentReview.IMMEDIATE, CommentReview.APPROVAL).build()`. `noticeContent`는 그 기능의 `ContentType<Notice>` 빈(등록 메소드의 인자로 받습니다): 종류 이름·관리자 메뉴·**공개 범위**를 거기서 읽으므로 여기 다시 작성하지 않습니다. `lookup`의 함수는 **지금 공개인 글**(공개 상태, 휴지통 밖)이면 `CommentableView.of(언어, 공개 경로, 제목)`, 아니면 빈 값입니다 |
| 공개 화면 | 상세의 본문 뒤에 `<ContentEnd type="notice" id={post.id} />`(`@isaacwell/kasl/site`). `comment()`가 있으면 댓글을 그리고 없으면 아무것도 그리지 않습니다. 댓글은 첫 HTML에 포함하지 않습니다 |
| 댓글을 작성할 수 있는 사람·검토 | 코드의 기본값을 관리자 화면 "댓글 설정"이 변경합니다. 회원 모듈이 없는 사이트는 비회원만 받습니다 |
| 영구 삭제 | 휴지통을 사용하면 할 일이 없고, 휴지통 없이 삭제하는 기능은 두 메소드를 호출합니다(아래 "글을 영구 삭제할 때의 댓글") |
| 테스트 | `CommentTargetContractTest`를 상속해 `contentType()`, `adminPath()`, `request(sample)`을 구현합니다: 공개 글만 받는지, 휴지통·복구, 영구 삭제 때 묶음이 남지 않는지, 종류 이름을 확인합니다 |

목록에 댓글 수를 표시하려면 목록을 만드는 서비스에서 `CommentCounts`(`dev.isaacwell.kasl.comment`)를 한 번 호출합니다(아래 "목록에 댓글 수 보이기").

자주 틀리는 점: `lookup`이 공개 상태를 확인하지 않으면 임시 글에 댓글이 달립니다(계약 테스트가 잡습니다). 상세 화면에 `ContentEnd`를 두지 않으면 백엔드만 활성화되고 댓글이 표시되지 않습니다.

### 목록에 댓글 수 보이기

`CommentCounts.get(종류, 글 번호 목록)`이 글마다의 공개 댓글 수를 `Map<Long, Integer>`로 돌려줍니다. 승인을 기다리거나 숨긴 댓글은 세지 않습니다.

```java
Page<Notice> page = repository.findPublished(locale, pageable);
Map<Long, Integer> counts = comments.get("notice", page.stream()
        .map(Notice::getId)
        .toList());
// 항목마다: counts.getOrDefault(notice.getId(), 0)
```

- 한 페이지의 글 번호를 모아 한 번만 호출합니다. 글마다 호출하면 조회가 글의 수만큼 늘어납니다.
- 댓글이 없는 글은 결과에 없습니다. `getOrDefault(번호, 0)`으로 읽습니다.
- 첫 HTML의 초기 데이터와 목록 API가 같은 서비스 메소드를 호출하므로 두 곳에 같은 수가 들어갑니다.
- 화면에는 숫자만 두지 않고 "댓글 3"처럼 무엇의 수인지 글자로 표시합니다.
- 회원만 열람하는 글의 수는 그 회원이 볼 수 있는 글의 번호만 넘기고, 회원 영역의 API에서만 내보냅니다(아래 "회원만 보는 글의 댓글").

### 글을 영구 삭제할 때의 댓글

**휴지통을 사용하는 기능**은 할 일이 없습니다. 영구 삭제는 코어가 알립니다.

- 그 글의 댓글에 처리 중인 신고가 있으면 코어가 글을 삭제하지 않고 남겼다가 신고가 끝나면 삭제합니다. 휴지통 목록에는 "삭제 보류 중 보존"으로 표시됩니다.
- 최고관리자가 건 법적 보류 가운데 근거가 "기타"인 것은 자동 만료에서 같은 자리에서 붙잡습니다. 본인 삭제는 붙잡지 않습니다.
- 영장·법원 명령이나 법령상 보존 의무의 보류는 걸 때 사본을 떠 두므로 붙잡지 않습니다.
- 관리자의 영구 삭제는 보류에 붙잡히지 않고, 근거가 "기타"이면 이유를 받고 삭제합니다([modules.md](modules.md) "관리자의 직접 삭제").

**휴지통 없이 삭제하는 기능**은 두 가지를 합니다.

1. 삭제하기 전에 `ContentPurges.hold(owner, 이유)`를 묻습니다. 작성자가 삭제하면 이유는 `ContentPurgeCause.AUTHOR`입니다. 참이면 내용을 남기고 `HeldPurgeHandler`로 마무리합니다([modules.md](modules.md) "신고 처리 중의 삭제").
2. 거짓이면 삭제한 트랜잭션에서 `ContentPurges.purged(Owner.of("notice", id))`를 호출합니다. 댓글 묶음이 함께 삭제됩니다.

### 회원만 보는 글의 댓글

회원만 열람하는 글(API가 `/api/member/**`에 있는 글, `MemberOnlyPages`)의 공개 범위는 그 글을 등록하는 한 곳에 지정하고 댓글은 그것을 읽습니다: 관리자가 작성하는 콘텐츠 종류면 `ContentType.of(…).membersOnly(권한 판단)`, 콘텐츠 종류가 아닌 방문자의 글(회원 글)이면 그 글의 신고 대상 `ReportTarget.visibility()`. 샘플: 데모의 `MemberPostComments`·`MemberPostService.visibility()`와 `MemberPostTest`의 댓글 테스트.

| 자리 | 할 일 |
| --- | --- |
| 공개 범위 | 콘텐츠 종류: `ContentType.of(…).membersOnly((id, memberId) -> posts.canRead(id, memberId))`. 방문자의 글: 신고 대상의 `visibility()`가 `ContentVisibility.membersOnly((id, memberId) -> posts.canRead(id, memberId), "site.club_post")`(글을 담은 테이블은 필수 인자. 코어가 공개 노출 경로에서 그 테이블을 차단합니다). 권한 판단은 **글의 읽기 API가 사용하는 검사를 그대로** 호출합니다(모든 회원이 보면 `true`) |
| 백엔드 빈 | 콘텐츠 종류면 `CommentTarget.of(clubPostContent)`, 방문자의 글이면 `CommentTarget.of(clubPostReports, 메뉴)`(관리자 메뉴가 없으면 `CommentFeature.MENU`) 뒤에 `.lookup(id -> …).defaults(CommentAudience.MEMBERS, …).build()`. `lookup`은 회원에게 지금 표시되는 글만 돌려줍니다. 댓글을 작성할 수 있는 사람은 `MEMBERS`나 `OFF`만 됩니다 |
| 공개 화면 | 상세에 `<ContentEnd type="club-post" id={post.id} />`(또는 `<Comments target={{ type, id }} />`). 공개 범위는 **화면 코드에 지정하지 않습니다**: 댓글이 백엔드에서 받아(`GET /api/public/comments/targets`, 첫 HTML에 실립니다) 회원 영역의 댓글 API만 호출합니다 |
| 글쓴이 알림 | 할 일이 없습니다. 방문자의 글이면 새 댓글을 글쓴이에게 메일로 알리며, 글쓴이는 신고 대상의 `authorMemberId(id)`에서 읽습니다. 탈퇴한 글쓴이는 빈 값(`null`)을 돌려줍니다 |
| 영구 삭제 | 콘텐츠 종류(`ContentType`)가 아닌 글(회원이 작성한 글)은 삭제하는 트랜잭션에서 `ContentPurges.purged(Owner.of("club-post", id))`를 호출합니다 |
| 목록의 "댓글 n" | `CommentCounts`의 값은 그 글의 목록을 내보내는 회원 영역 API에만 포함합니다(공개 응답·첫 HTML·RSS에 포함하지 않습니다) |
| 테스트 | 비회원이 `/api/public/comments?type=club-post&id=…`와 `/api/member/comments?…`를 호출해 404·401이고 없는 글의 응답과 같은지, 권한이 없는 회원에게 404인지 확인합니다 |

자주 틀리는 점: 회원만 열람하는 글을 `publicContent()`로 등록하면 그 댓글이 공개 캐시가 붙은 공개 API로 나갑니다(공개 범위를 선택하는 자리는 등록 한 곳뿐입니다). 권한 판단을 `true`로 두고 글의 API에서만 등급을 보면 글은 못 보는 회원이 댓글은 보게 됩니다.

## 테스트

```java
@KaslIntegrationTest(classes = SiteApplication.class)
class NoticeApiTest extends PublishableContractTest {
    // contentType(), adminPath(), publicPath(), pagePath(), request(sample), createAction(), updateAction()
}
```
