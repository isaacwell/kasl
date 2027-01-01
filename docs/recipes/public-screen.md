# 공개 화면 만들기

방문자가 보는 화면을 만드는 방법입니다. 화면은 React가 그리지만 검색엔진과 공유 봇은 서버가 처음 돌려주는 HTML(첫 HTML)을 읽습니다. 그래서 공개 화면은 **프론트의 라우트 선언**과 **백엔드의 `PublicPageProvider`** 가 짝을 이룹니다.

화면 안의 위젯(아코디언, 탭, 대화상자, 콤보박스 등)은 직접 만들지 않고 [부품 목록](components.md)의 부품(`@isaacwell/kasl/ui`, 모양을 크게 변경할 때는 `@isaacwell/kasl/headless`)을 사용합니다. 대화상자, 별도 화면, 탭 가운데 무엇으로 만들지는 그 목록의 "대화상자, 별도 화면, 탭 가운데 고르기"를 따릅니다.

| 무엇 | 예시 |
| --- | --- |
| 게시물형의 목록과 상세 | `examples/demo-site/frontend/src/features/example-post/`(`api.ts`, `index.ts`, `ExamplePostListPage.tsx`, `ExamplePostDetailPage.tsx`, `ExamplePostArticle.tsx`), 백엔드 `examplepost/ExamplePostPublicPages.java` |
| 정렬 목록형(상세 없음) | `features/example-ordered/ExampleOrderedListPage.tsx`, 백엔드 `exampleordered/ExampleOrderedPublicPages.java` |
| 단일 페이지형 | `features/example-page/ExamplePagePage.tsx`, 백엔드 `examplepage/ExamplePagePublicPages.java` |
| 고정 페이지 | `src/pages/about/AboutPage.tsx` |
| 고정 내용 + 팝업존 | `src/pages/home/HomePage.tsx`(`PopupZoneSlot`), 백엔드 `home/HomePublicPages.java` |
| 고정 내용 + 공개 폼 | `src/pages/contact/ContactPage.tsx`(`SiteForm`), 백엔드 `contact/ContactFeature.java`·`ContactPublicPages.java` |
| 사이트 선언(라우트, 메뉴, 푸터), 배치를 감싸기 | `src/site.ts`, `src/ui/SiteLayout.tsx`(`./kasl site customize layout --wrap`의 샘플) |

화면 부품(`PageTitle`, `Loading`, `LoadFailed`, `NotFoundPage`, `PageNav`, `Prose`, `AttachmentList`, `PopupZoneSlot`, `SiteForm`, `DefaultLayout` 등)은 사이트에 복사돼 있지 않고 `@isaacwell/kasl/site-ui`에서 가져옵니다. 모양은 토큰과 규칙으로 변경하고, 부품 자체를 변경하는 법은 [overrides.md](overrides.md)에 있습니다.

## 라우트 선언

기능의 `index.ts`가 `export default defineFeature({ id, routes })`(`@isaacwell/kasl/site`)로 내보내고 `src/site.ts`의 `features`에 한 줄 추가합니다. 고정 페이지는 `site.ts`의 `routes`에 직접 추가합니다. 라우트 목록은 사이트 → 기능 → 모듈 → 코어 순으로 모입니다(코어가 처리방침 라우트를, `/`가 없으면 기본 첫 화면을, 개발 서버에서만 스타일 가이드 `/styleguide`를 추가합니다).

| 항목 | 내용 |
| --- | --- |
| `path` | 언어 접두어를 제외한 주소(`/notices`, `/notices/:id`) |
| `page` | 화면 부품 |
| `render` | `'server'`(관리자가 내용을 변경하는 페이지: 요청할 때 서버가 DB 데이터로 첫 HTML을 채웁니다) 또는 `'prerender'`(내용이 코드에 있는 페이지: 빌드할 때 활성화된 언어마다 HTML로 만듭니다) |
| `title` | 반드시 지정합니다. 고정 문구는 `i18n.text('site.notice.title')`, 데이터에서 오는 제목(글 제목)은 `dataTitle<응답 타입>({ api: (params) => 공개 API 주소, from: (data) => data.title })`. `prerender` 라우트는 고정 문구만 됩니다 |
| `description` | `prerender` 라우트에만, 반드시 지정합니다 |
| `noindex` | 로그인 화면이나 메일의 링크로만 여는 화면처럼 검색에 걸릴 내용이 아닌 `prerender` 라우트에 `true`로 지정합니다. 첫 HTML에 `noindex`가 붙고 `sitemap.xml`에서 제외됩니다. `server` 라우트는 백엔드가 정합니다(`PageMeta.withNoindex()`, `sitemapEntries`) |
| `menu` | 지정하면 그 이름으로 주 메뉴에 들어갑니다(선언 순서). `defineSite({ menu })`를 지정하면 그것이 이깁니다. `defineSite({ menu })`에는 한 단계 아래 메뉴를 묶음(`{ label, id, children: [...] }`)으로 둘 수 있습니다(기본 배치는 펼침 버튼, 사이트맵은 중첩 목록). 기본 게시판의 게시판은 `{ board: '<slug>' }`로 지정합니다([modules.md](modules.md) "기본 게시판") |
| `locales` | 일부 언어로만 내는 페이지(아래 "제공하는 언어") |

제목이나 `render`가 누락된 라우트는 타입 검사가 실패합니다. 코어가 이동할 때 이 제목으로 `<title>`("제목 - 사이트명")을 변경하고 초점을 `<h1>`으로 옮깁니다. 페이지 번호가 2 이상인 목록(자리 값이 없는 주소)에는 코어가 제목에 페이지 번호를 붙입니다(서버의 첫 HTML과 같은 글자).

### 화면을 열 때 코드 받기

라우트의 `page`에 부품을 그대로 지정하면 그 화면의 코드가 모든 방문자가 처음에 받는 파일에 들어갑니다. 짧은 화면은 그대로 둡니다. 다음 화면은 `lazyPage`(`@isaacwell/kasl/site`)로 그 화면을 열 때 받게 합니다.

- 회원만 열람하는 화면, 글쓰기, 신청 폼처럼 방문자 대부분이 열지 않는 화면
- 지도, 차트 같은 큰 라이브러리를 사용하는 화면
- `@isaacwell/kasl/member`, `@isaacwell/kasl/comment`, `@isaacwell/kasl/moderation`의 부품을 가져오는 화면(그 모듈의 문구가 함께 옵니다)

```ts
import { lazyPage } from '@isaacwell/kasl/site';
import { Loading } from '@isaacwell/kasl/site-ui';

page: lazyPage(async () => (await import('./NoticeWritePage.tsx')).NoticeWritePage, Loading),
```

- 주소, 제목, 설명은 `index.ts`나 `site.ts`에 그대로 둡니다. `index.ts`가 화면 파일의 상수를 하나라도 정적으로 가져오면 나뉘지 않습니다. 상수는 `api.ts`처럼 화면이 없는 파일에 둡니다.
- 첫 HTML은 달라지지 않습니다. 처음 연 화면이면 코드를 받을 때까지 서버가 준 화면이 그대로 표시됩니다. 사이트 안에서 옮겨 오면 받는 동안 두 번째 인자(`Loading`)가 표시되고 화면 낭독기에도 데이터를 기다릴 때처럼 알립니다.
- 받지 못하면(연결이 끊김, 새 버전을 배포해 옛 파일이 없어짐) 오류 화면이 [새로 고침]을 표시합니다.
- React의 `lazy`는 사용하지 않습니다. 이미 받은 화면도 한 번 늦게 그려 첫 HTML과 어긋납니다.

빌드가 "공개 화면이 처음 받는 스크립트"의 크기를 알립니다. `vite.config.ts`의 `kasl({ firstLoadLimit: 250 })`처럼 상한(gzip KB)을 지정하면 넘을 때 빌드가 중단됩니다. 예시: 데모의 `features/member-post/index.ts`, `vite.config.ts`.

## `PublicPageProvider`와의 대응

`render: 'server'` 라우트마다 백엔드에 같은 주소의 `PublicPageProvider`가 있어야 합니다(`README.md` "공개 화면의 첫 HTML").

| 맞춰야 하는 것 | 규칙 |
| --- | --- |
| 주소 | 프론트의 `path`와 백엔드 `patterns()`의 글자가 같습니다(`/notices/:id`). 프론트 빌드 산출물이 포함된 앱은 시작할 때 둘을 대조하고, `server` 라우트에 제공자가 없거나 라우트에 없는 패턴이 있으면 **시작하지 않습니다** |
| 제목 | `dataTitle`의 `from`이 만든 제목과 서버 `PageMeta`의 제목이 같습니다 |
| 초기 데이터의 주소 | 아래 "초기 데이터의 주소 규칙" |
| 없는 글 | 서버는 서비스의 `NotFoundException`으로 404 상태 코드를 내고, 화면은 API의 404를 404 화면으로 그립니다 |

주소가 어긋난 것은 `./kasl build`가 알립니다. 사이트의 백엔드 테스트에는 프론트 빌드 산출물이 들어가지 않아 백엔드 테스트로는 드러나지 않지만, 이어서 실행하는 프론트의 KASL 기본 테스트(`frontend/test/kasl.test.ts`의 `kaslSuites()`)가 앱이 시작할 때와 같은 규칙으로 비교합니다.

- 백엔드 테스트가 `PublicPageProvider`의 주소 패턴을 API 명세에 기록하고, `./kasl build`가 그것을 `src/generated/site-api.ts`의 `publicPages`에 적습니다. 직접 작성하는 목록은 없습니다. 변경된 `site-api.ts`는 함께 커밋합니다.
- 회원만 열람하는 화면도 같습니다. `MemberOnlyPages.of(…)`에 지정한 주소와 프론트 라우트의 `path`는 `:id`의 이름까지 같은 글자여야 합니다.
- 백엔드의 주소만 변경하고 프론트 검사만 실행하면 변경하기 전의 목록과 비교합니다. `./kasl build`로 둘을 함께 확인합니다.
- 첫 HTML의 내용은 이 비교로 확인되지 않습니다. 기능을 넘기기 전에 한 번 실행해 봅니다(`checks.md` "띄워서 확인").

## 초기 데이터의 주소 규칙

서버는 첫 HTML에 "이 공개 API 주소의 응답"을 함께 싣습니다(`PublicPage.withData(request.apiUrl(주소, 쿼리…), 응답)`). 화면의 `useQuery`가 **글자까지 같은 주소**를 호출하면 API를 다시 호출하지 않습니다. 다르면 화면이 뜨자마자 API를 한 번 더 호출하고, 그사이 화면이 비었다가 채워집니다.

| 규칙 | 프론트 | 백엔드 |
| --- | --- | --- |
| 주소는 한곳에서 만듭니다 | 기능의 `api.ts`(`noticeListUrl(page, q)`, `noticeUrl(id)`) | 컨트롤러의 상수(`NoticePublicController.BASE`)와 `request.apiUrl` |
| 언어 | `useApiUrl()`이 돌려준 함수로 감쌉니다. 기본 언어가 아닐 때만 `locale=<언어>`가 붙습니다. API 클라이언트가 공개 화면의 모든 요청에 언어를 붙이지만(저장의 오류 문구도 화면의 언어로 옵니다) 캐시 키에는 들어가지 않으므로 조회는 이 함수로 감쌉니다 | `request.apiUrl`이 같은 규칙으로 붙입니다 |
| 쿼리의 순서 | `apiQuery(주소)`·`apiKey(주소)`가 정렬해 키를 만듭니다 | `request.apiUrl`이 정렬합니다 |
| 목록의 쿼리 | **`page`는 1페이지도 언제나 포함하고, `q`는 검색어가 있을 때만, `size`는 포함하지 않습니다**(서버 기본값) | 같은 모양으로 `apiUrl(BASE, "page", …)`, 검색어가 있으면 `"q", query`를 추가합니다 |
| 조회 | `useQuery(apiQuery<타입>(apiUrl(주소)))` | 공개 API와 **같은 서비스 메소드**의 응답 객체를 싣습니다 |

예시: `features/example-post/api.ts`의 주석과 `ExamplePostPublicPages.list`.

## 목록: 쪽과 검색

예시: `ExamplePostListPage.tsx`.

- 페이지 번호와 검색어는 주소에 둡니다(`?page=2&q=…`). 페이지 번호는 `pageNumberOf(searchParams)`로 읽습니다. 화면의 주소에는 1페이지이면 `page`를 포함하지 않습니다(API 주소에는 포함합니다).
- 쪽을 넘기는 동안 앞 쪽을 그대로 둡니다(`placeholderData: keepPreviousData`).
- 페이지나 검색어가 변경되는 것은 같은 페이지 안의 변화입니다. 결과를 `announce(…)`로 알립니다("12건, 2쪽"). 검색어를 변경할 때는 초점을 옮기지 않습니다.
- 일을 마치면 다른 화면으로 옮기는 동작(글 등록·삭제 뒤 상세·목록으로, 로그아웃 뒤 홈으로)은 `announce(…)` 뒤에 `navigate(…)`를 호출하지 않고 `useNavigateWithNotice()`(`@isaacwell/kasl/site`)로 옮깁니다. 결과가 낭독기에 읽히고 옮겨 간 화면의 머리글 아래 안내 자리에도 한 번 표시됩니다(새로 고침하거나 뒤로 가기로 돌아오면 다시 표시되지 않습니다). 낭독기에만 알리면 눈으로 보는 사람은 설명 없이 다른 화면을 보게 됩니다. 같은 블록에 `announce(`와 `navigate(`가 함께 있으면 기본 테스트(`kaslSuites`)가 실패로 잡습니다.
- 언어마다 따로 두지 않는 내용(언어 열이 없는 목록 등)은 `SingleLanguageContent`(`@isaacwell/kasl/site-ui`)로 감쌉니다. 기본 언어가 아닌 화면에서 한 언어로만 있다고 알리고 내용에 그 언어의 `lang`을 답니다.
- 이메일의 링크(주소의 `#` 뒤 토큰)로 여는 화면은 토큰 없이 열린 경우(새로 고침)와 서버가 사용할 수 없다고 한 경우(404)를 나눠 안내합니다. 앞의 경우는 문구 `kasl.link.reopen`을 사용합니다: 링크는 아직 사용할 수 있습니다.
- 페이지 이동은 `PageNav`(`@isaacwell/kasl/site-ui`)입니다. 페이지 번호는 목록의 끝에 있으므로, 누르면 새 페이지를 처음부터 보도록 스크롤과 초점을 옮깁니다. "총 35건" 줄에 `id`를 지정하고 `<PageNav listId={…} />`로 전달하면 그 줄로, 전달하지 않으면 페이지의 제목으로 옮깁니다. 검색처럼 긴 내용이 목록 앞에 있으면 `listId`를 전달합니다. 뒤로·앞으로 가기는 전에 보던 위치로 돌아갑니다.
- `PageNav` 대신 `Pagination`과 `<Link>`로 직접 만들면 `<Link state={pageNavState(listId)}>`(`@isaacwell/kasl/site`)를 지정해야 같은 동작을 합니다.
- 검색은 `role="search"`인 폼과 표시되는 레이블.
- 검색 결과의 제목과 색인: 백엔드 `…PublicPages`는 검색어가 있으면 `PageMeta.…withSearch(q)`를 호출하고(제목 "'검색어' 검색 결과 - 목록", `noindex, follow`), 화면은 `useSearchTitle(q)`를 호출합니다(`@isaacwell/kasl/site`). 둘이 같은 규칙으로 제목을 짓습니다: 검색어는 30자에서 자르고 2페이지부터 페이지 번호를 붙입니다. 하나만 호출하면 첫 HTML과 화면의 제목이 어긋납니다.
- 검색 입력란의 값은 `useSearchDraft(q)`(`@isaacwell/kasl/site`)로 둡니다. [뒤로]로 앞의 검색에 돌아가면 입력란도 그 주소의 검색어로 돌아옵니다. `useState(q)`로 두면 입력란에 나중에 친 말이 남습니다.
- 마지막 페이지보다 큰 페이지 번호로 연 주소(`?page=99`)는 결과가 없는 것과 나눠 "없는 페이지"라고 알리고 첫 페이지로 가는 링크를 줍니다(`items`는 비었는데 `totalItems`가 0보다 큽니다).
- 페이지 번호의 제목: 검색이 아닌 목록도 2페이지부터 제목에 페이지 번호가 붙습니다("행사 안내 2쪽 - 사이트명"). 주소에 자리 값이 없는 목록(`/notices`)은 코어가 알아서 붙입니다. 주소에 자리 값이 있는 목록(`/boards/:slug`처럼 묶음별 목록)은 상세(`/notices/:id`)와 구분할 수 없으므로, 백엔드 `…PublicPages`가 `PageMeta.…withPaging()`을 호출하고 화면이 `usePagedTitle()`을 호출합니다. 하나만 호출하면 첫 HTML과 화면의 제목이 어긋납니다.

## 날짜와 시각

한국 시간으로 보이고, 한국어가 아닌 화면에는 "KST"가 붙습니다. `Date`의 지역 시간 함수나 `Intl`을 직접 사용하지 않습니다.

- 날짜: `<DateText value={…} />`(`@isaacwell/kasl/site-ui`)
- 시각, 시작과 끝: `formatDateTime(값, locale)`, `formatDateTimeRange(시작, 끝, locale)`(`@isaacwell/kasl/headless`, `locale`은 `useLocale()`). 같은 날이면 날짜를 한 번만 표시합니다. 예: `<p>{formatDateTimeRange(event.startsAt, event.endsAt, locale)}</p>`
- 입력란은 [admin-screen.md](admin-screen.md) "폼"의 "날짜·시각"입니다.

## 제공하는 언어

예시: 데모의 `src/site.ts`의 `/history`.

- 라우트는 기본으로 활성화한 언어 전부로 제공합니다. 일부 언어로만 내는 페이지는 라우트에 `locales: ['ko']`처럼 지정합니다. 활성화하지 않은 언어를 지정하면 빌드가 실패합니다.
- 누락된 언어로는 라우트 목록·프리렌더 HTML·sitemap·hreflang에 주소가 생기지 않습니다. 데이터 페이지라도 백엔드는 그대로입니다(제공자가 그 언어의 sitemap 항목을 내도 코어가 제외합니다).
- 누락된 언어의 주소로 오면 서버와 화면이 제공하는 언어의 같은 주소로 보내고(`?unavailable=<언어>`), 배치가 `useUnavailableLocaleNotice()`의 안내("This page is only available in Korean")를 머리글 아래 언어 안내 자리에 `lang`을 붙여 그립니다. KASL의 기본 배치(`DefaultLayout`)의 알림 자리(`<KaslNotices/>`)에 이미 있습니다.
- 주 메뉴는 지금 언어에 없는 항목을 제외합니다(기본 배치가 사용하는 `useSiteMenu()`가 거릅니다. 배치를 통째로 꺼낸 사이트도 같은 훅을 사용합니다). 메뉴를 언어마다 활성화하거나 비활성화하는 관리자 설정은 없습니다.
- 사이트맵 페이지(`/site-map`)는 코어가 같은 메뉴 선언으로 만들고 기본 배치의 푸터가 모든 페이지에서 연결합니다(WCAG 2.4.5 여러 방법). 사이트가 따로 만들거나 관리할 것이 없고 비활성화할 수도 없습니다. 배치를 통째로 꺼낸(`--copy`) 사이트는 푸터의 사이트맵 링크(`SITE_MAP_PATH`)를 삭제하지 않습니다(누락되면 빌드가 차단합니다). 선택 모듈의 푸터 링크(신고 모듈의 저작권 보호 안내 등)는 데이터(`SiteModule.footerLinks`)라 `useSite().footer.links`에 사이트의 링크 뒤로 포함되어 있어, 푸터와 사이트맵에 함께 표시됩니다. 같은 주소의 라우트를 두면 앱을 만들 때 오류가 납니다.

## 상세와 404

예시: `ExamplePostDetailPage.tsx`, `ExamplePostArticle.tsx`.

- 불러오는 중은 `Loading`, 실패는 `isNotFound(error)`이면 `NotFoundPage`, 아니면 `LoadFailed onRetry`(모두 `@isaacwell/kasl/site-ui`).
- 페이지 제목은 `PageTitle`로 그립니다(`<h1>` 하나). 코어가 본문이 그려진 뒤 이 제목으로 초점을 옮깁니다. 불러오는 중 화면에는 `<h1>`을 두지 않습니다.
- 본문은 `Prose html={post.renderedHtml}`. 서버의 출력본(`bodies.render`가 돌려준 `RenderedHtml`)만 받고, 다른 문자열은 타입 오류입니다.
- 이미지는 코어의 `<Image file={…} slot="…" sizes="…">`에 서버가 준 `PublicImage`를 그대로 넘깁니다(`srcset`, 크기, 대체 텍스트가 채워집니다).
- 첨부는 `AttachmentList`.
- 태그는 `TagList`(태그마다 태그별 목록 링크, `post.md` "태그").
- 상세의 내용은 데이터를 값으로 받는 부품으로 떼어 냅니다(`…Article`). 관리자 미리보기가 같은 부품을 사용합니다(`admin-screen.md` "미리보기").
- 링크의 주소는 `useLocalePath()`가 돌려준 함수로 만듭니다(다른 언어판에서 접두어가 붙습니다).
- 화면의 언어와 글의 언어가 다르면 `lang`을 지정합니다.

공개가 아닌 글(임시, 예약, 숨김, 휴지통)은 주소로 바로 열어도, 화면 안에서 가도 404입니다. 서비스의 공개용 메소드가 "없음"으로 답하기 때문이고, 화면에서 따로 가르지 않습니다.

라우트에 없는 주소로 화면 안에서 옮겨 오면(본문의 옛 링크, 메뉴에 남은 옛 주소) 화면이 그 주소를 서버에서 한 번 새로 엽니다. 주소의 리다이렉트는 서버만 알기 때문입니다. 서버가 새 주소로 보내거나 404를 답하고, 404이면 다시 열지 않고 `notFound` 화면을 표시합니다. 사이트가 할 일은 없습니다.

## 고정 페이지

DB 내용이 없는 페이지(소개, 오시는 길의 고정 안내)는 기능이 아닙니다. `src/pages/<이름>/`에 두고 `site.ts`의 `routes`에 `render: 'prerender'`로 추가합니다. 템플릿의 `src/pages/about/AboutPage.tsx`가 예시입니다.

- 빌드할 때 React가 HTML을 미리 만듭니다. **그리는 도중에 `window`·`document` 같은 브라우저 전용 값을 사용하면 빌드가 실패합니다.** 그런 코드는 `useEffect` 안으로 옮깁니다. `src/site.ts`와 거기서 가져오는 파일도 불러올 때 브라우저 전용 값을 건드리지 않습니다.
- 문구는 사전에서 읽습니다. 활성화된 언어마다 HTML이 하나씩 만들어집니다.
- 관리자가 수정해야 하는 내용이면 고정 페이지가 아니라 단일 페이지형 기능으로 만듭니다.
- 고정 페이지의 폼은 스크립트가 준비되기 전에도 화면에 표시됩니다. 그때 보내면 브라우저가 직접 보내 입력한 값이 주소에 실리므로, `<form method="post">`로 작성하고 보내기 버튼에 `disabled={!useHydrated()}`(`@isaacwell/kasl/site`)를 지정합니다. `@isaacwell/kasl/ui`의 `Form`과 `<Button type="submit">`은 스스로 합니다. 누락하면 빌드가 실패합니다. 주소에 남아도 되는 검색 폼만 `method="get"`을 지정합니다. 폼의 값은 `useForm`(`@isaacwell/kasl/headless`)으로 둡니다: 준비되기 전에 입력한 값을 이어받습니다(`useState`로 직접 두면 사라집니다).
- 고정 페이지에 서버 데이터(팝업존, 폼 정의)를 추가할 때는 그 부분을 `DataSection placeholder={…}` 안에 둡니다: 미리 만든 HTML과 화면이 이어 붙는 첫 그리기가 같아야 합니다(다르면 hydration 오류). 늦게 오는 내용의 자리(최소 높이)를 미리 잡아 아래 내용이 밀리지 않게 합니다.
- 팝업존을 놓은 고정 페이지의 제공자는 `popupZone.addTo(PublicPage.dataOnly(), request, 위치)`로 공지를 추가합니다. 초기 데이터와 함께, 게시 중인 공지가 있으면 첫 HTML의 `<html data-kasl-page-flags>`에 `popup-zone-<위치>`(예: `popup-zone-content`) 표시가 추가됩니다. 첫 화면의 제공자를 만들지 않은 사이트는 코드를 작성하지 않아도 같습니다. 예시: `HomePublicPages`.
- 미리 만든 HTML은 빌드할 때의 모양이라 지금 공지가 있는지 모릅니다. 화면에 따라 자리를 다르게 확보하려면 제공자에서 `PublicPage.withFlag("notice")`처럼 표시를 추가하고, 스타일은 미리 만든 자리에만 적용합니다. 스크립트가 준비되기 전부터 적용되므로 아래 내용이 밀리지 않습니다. 실제 내용도 같은 높이여야 합니다(한 줄로 고정하는 등).

  ```tsx
  <DataSection placeholder={<div data-notice-placeholder="" />}>{() => <Notice />}</DataSection>
  ```

  ```css
  html[data-kasl-page-flags~='notice'] [data-notice-placeholder] {
    min-block-size: 3.5rem;
  }
  ```

  표시는 서버가 이 HTML을 만든 시각의 상태입니다. 화면이 데이터를 다시 받아도 변경되지 않으므로 스크립트에서 읽지 않습니다. 화면 안에서 다른 페이지로 이동하면 삭제됩니다. 이름은 영문 소문자로 시작하고 영문 소문자·숫자·붙임표로 32자까지, 한 페이지에 8개까지입니다. 방문자가 보낸 값은 포함하지 않습니다. HTML을 CDN에 직접 캐시하는 사이트는 표시도 초기 데이터처럼 캐시된 동안 남습니다.
- 고정 페이지에 초기 데이터를 실으려면 백엔드에 `PublicPage.dataOnly().withData(…)`를 돌려주는 제공자를 둡니다(본문은 프리렌더 파일 그대로, 초기 데이터만 싣습니다). 예시: `HomePublicPages`, `ContactPublicPages`.

## 팝업존 자리

공지 팝업은 만들지 않습니다. 공지는 처음부터 화면 배치 안에 있는 팝업존에 표시됩니다.

- 자리는 `PopupZoneSlot placement="CONTENT" fallback={…}`(`@isaacwell/kasl/site-ui`)로 놓습니다. 코어의 `<PopupZone>`에 모양(클래스)과 링크 그리기만 넘긴 것입니다.
- 모양은 `PopupZoneSlot`의 `classNames`로 변경합니다. 준 자리만 기본 모양(`popupZoneClassNames`)을 대신합니다. 기본에 추가하려면 기본값을 앞에 작성합니다: ``classNames={{ root: `${popupZoneClassNames.root} border-primary` }}``. 이미지가 없는 카드의 모양은 `textCard`입니다.
- 자리의 최소 높이는 `slotSize`입니다(기본 `popupSlotSize`: 이미지가 있는 공지가 여러 장일 때의 높이). 글뿐인 공지만 올리는 사이트는 낮춥니다(예: `slotSize="min-h-64"`). 공지가 이보다 높으면 공지를 받은 뒤에 아래 내용이 밀립니다.
- 카드의 글 뒤에 "자세히 보기"를 두려면 `more={t('site.home.popup.more')}`를 지정합니다. 링크가 있는 카드에만, 링크 안에 표시됩니다. 링크의 이름은 "공지 제목 자세히 보기"가 되어 카드마다 구분됩니다.
- 공지가 여러 장이면 카드 아래의 "알림 전체 보기"가 모든 공지를 목록으로 펼칩니다. 두지 않으려면 `showAll={false}`를 지정합니다. 사이트가 만든 공지 목록 화면으로 연결하려면 `allHref={to('/notices')}`(`to`는 `useLocalePath()`)를 지정합니다. 이때는 펼침 대신 링크가 되고, 공지가 한 장이어도 표시됩니다. KASL은 게시 중인 공지의 목록 화면을 제공하지 않습니다.
- 정지·이전·다음 버튼을 아이콘 버튼으로 변경하려면 `buttons`에 내용을 줍니다. 지정한 버튼만 글 대신 그 내용을 표시합니다. 이름("자동 넘김 정지", "이전")은 부품이 지정하므로 아이콘에는 `aria-hidden="true"`를 지정합니다. 글을 추가하면 그 글이 이름에 포함되어 있어야 하고(KWCAG 6.5.3), 아니면 개발 서버의 콘솔에 오류로 알립니다. 버튼의 크기와 모양은 `classNames.button`으로 정합니다. `Carousel`(`@isaacwell/kasl/ui`)도 같은 속성을 받습니다.

  ```tsx
  <PopupZoneSlot
    placement="CONTENT"
    buttons={{ stop: <PauseIcon />, start: <PlayIcon />, previous: <PreviousIcon />, next: <NextIcon /> }}
    fallback={…}
  />
  ```

- 팝업존과 `Carousel`을 감싼 요소에는 상태에 따라 모양을 정할 속성이 있습니다. `data-rotating`은 자동으로 넘어가는 동안, `data-stopped`는 정지 버튼이 "자동 넘김 시작"인 동안(방문자가 정지했거나 자동 넘김을 사용하지 않을 때) 있습니다. 마우스나 초점 때문에 잠시 중지된 동안에는 둘 다 없습니다.
- 슬라이드에 사진이 꽉 차는 `Carousel`은 `bordered={false}`로 슬라이드의 테두리와 안쪽 여백을 제외합니다. 그 밖의 모양은 `classNames`로 변경합니다. 지정한 부분만 기본 모양(`CAROUSEL_CLASS_NAMES`)을 대신하므로, 기본에 추가하려면 기본값을 앞에 작성합니다: ``classNames={{ controls: `${CAROUSEL_CLASS_NAMES.controls} justify-end` }}``.
- 정지 버튼은 코드에서 항상 슬라이드보다 앞에 있어 Tab이 먼저 닿습니다(KWCAG 6.2.2). `flex-col-reverse`나 `order-*`로 버튼 줄을 슬라이드 아래에 표시하면 초점 순서가 화면 순서와 달라지므로 사용하지 않습니다(KWCAG 6.1.2). 버튼을 사진과 붙이려면 버튼 줄을 사진의 위쪽에 겹치고, 어떤 사진 위에서도 보이게 버튼의 바탕을 채웁니다.
- 한 화면에 자리를 둘 이상 놓으면 `title`로 제목을 다르게 줍니다(기본 "알림"). 제목은 화면 낭독기가 읽는 영역의 이름이라, 같으면 두 영역을 구분할 수 없습니다. 배치에 놓은 자리와 페이지에 놓은 자리도 한 화면입니다. 제목이 같으면 개발 서버에서 브라우저 콘솔에 오류로 알립니다. 예: `<PopupZoneSlot placement="TOP" title={t('site.home.popup.urgent')} fallback={…} />`("긴급 알림")와 `<PopupZoneSlot placement="CONTENT" title={t('site.home.popup.news')} fallback={…} />`("새 소식").
- 화면에 놓은 자리는 백엔드 설정 `kasl.popup-zone.placements`에도 지정합니다(기본 `CONTENT`). 관리자 화면은 여기 기재된 자리만 보이고, 하나뿐이면 묻지 않습니다. 누락하면 관리자가 그 자리에 공지를 올릴 수 없고, 화면에 없는 자리를 지정하면 올린 공지가 표시되지 않습니다.
- 공지가 없거나 불러오는 동안에는 같은 자리에 `fallback`을 표시합니다. `fallback`도 자리와 같은 높이(`popupSlotSize`)로 그립니다. 공지가 짧아 자리가 남으면 공지 아래의 남은 자리에도 `fallback`을 표시하므로(들어갈 때만), "공지가 없습니다"처럼 공지와 함께 표시되면 맞지 않는 글은 두지 않습니다.
- 기본 첫 화면(사이트가 `/` 라우트를 두지 않았을 때)에는 `CONTENT` 자리가 이미 있습니다. 사이트가 첫 화면을 만들면 그 화면에 자리를 직접 추가합니다. 추가하지 않으면 관리자가 등록한 공지가 표시되지 않습니다. 예시: 데모의 `src/pages/home/HomePage.tsx`.
- `/`의 제공자를 두지 않은 사이트는 `CONTENT` 자리의 공지를 코어가 첫 HTML에 싣습니다. `/`의 제공자를 두거나 다른 주소·자리에 놓았으면 그 주소의 제공자가 `popupZone.addTo(page, request, 위치)`로 초기 데이터를 추가합니다(위 [고정 페이지](#고정-페이지)).
- 공지의 링크 주소는 **주소창에 표시되는 그대로**입니다(다른 언어판이면 접두어 포함). 화면이 접두어를 붙이거나 떼지 않습니다.
- 공지의 등록과 순서, 게시 기간은 코어의 관리자 화면(팝업존)이 합니다. 사이트가 만들 관리자 화면이 없습니다.
- 카드는 [이미지] → [제목] → [짧은 글] 차례이고, 관리자가 이미지 입력란에서 "이미지에 글자나 도표가 있음"을 체크하고 내용을 작성한 카드에는 이미지 오른쪽 아래에 "글로 보기" 버튼이 있습니다. 누르면 그 글이 카드를 덮습니다. 카드의 높이가 변하지 않아 아래 내용이 밀리지 않고, 긴 글은 그 안에서 스크롤됩니다. 열려 있는 동안 자동 넘김이 중지되고, Esc나 [닫기]로 닫습니다. 모양은 `classNames.imageText`의 `button`, `panel`, `close`, `text`로 변경합니다. 버튼과 상자의 위치는 그대로입니다. 버튼은 이미지 위에 있으므로 불투명한 바탕을 지정합니다.
- 글을 카드 안에서 펼치려면 `<PopupZoneSlot imageText="inline" … />`로 지정합니다. 카드의 글 아래에 "이미지 내용 글로 보기" 펼침이 있고 모양은 `classNames.textAlternative`로 변경합니다. 펼치면 카드가 길어져 아래 내용이 밀립니다.
- 글자나 도표가 있는 이미지의 내용을 옮긴 글(`longDescription`)은 `<Image>`가 이미지 뒤에 펼침(`TextAlternative`)으로 그립니다. 이미지를 링크·버튼 안에 추가하면 `longDescription={false}`로 비활성화하고 `TextAlternative`를 그 밖에 직접 둡니다(버튼 안에 버튼을 둘 수 없습니다).

## 공개 폼

문의·신청처럼 방문자가 개인정보를 내는 폼은 사이트가 쓰기 API를 만들지 않습니다. 개인정보를 저장하지 않는 처리(계산, 파일 만들기, 투표)는 아래 "비회원이 쓰는 주소"를 참고합니다.

1. 백엔드에 `PublicForm` 빈을 등록합니다: `PublicForm.builder("contact", "site.form.contact.label").field(FormField.text(…).asRequired().asPersonalData())…purpose(…).retention(…).alternativeContact(…).build()`. 예시: `ContactFeature.java`. 국외 이전 안내(개인정보 보호법 제28조의8 ②)는 코드에 작성하지 않습니다. 관리자가 처리방침 초안 작성 도우미의 국외 이전 질문에 답하고 처리방침을 시행하면, 그 답변이 이 폼에 해당할 때만 코어가 안내와 동의 체크박스를 추가합니다(백업·서버·접속 중계는 개인정보를 받는 모든 폼, 이메일 발송은 `.replyable()`을 붙인 폼). 화면을 연 사이에 새 처리방침이 시행되면 입력한 값을 둔 채 변경된 안내로 다시 동의받습니다.
2. 화면에 `<SiteForm formKey="contact" />`(`@isaacwell/kasl/site-ui`)를 놓습니다. 항목, 만 14세 이상 확인, 동의 체크박스, 국외 이전 안내, 동의하지 않을 때의 다른 연락 방법, 처리방침 링크는 코어의 `PublicForm` 부품이 서버의 폼 정의대로 그립니다. 삭제하지 않습니다.
3. 폼 정의를 첫 HTML에 실으려면 제공자가 `request.apiUrl(PublicForm.publicApiPath("contact"))`로 싣습니다. 예시: `ContactPublicPages.java`.
4. 동의를 받는 폼(근거가 계약이 아닌 폼)에는 코어가 필수 체크박스 "만 14세 이상입니다"를 추가합니다. 만 14세 미만의 개인정보를 동의로 받으려면 법정대리인의 동의를 받고 그것을 확인해야 하는데(개인정보 보호법 제22조의2 ①), 공개 폼에는 그 절차가 없습니다. 체크하지 않으면 서버도 받지 않고, 체크한 사실은 접수의 동의 문구에 남습니다. 비활성화하는 설정은 없습니다.
   - 체크박스 아래의 안내가 만 14세 미만이면 보호자와 함께 `alternativeContact`의 방법으로 연락하라고 알리므로, 그 문구에는 보호자가 실제로 연락할 수 있는 전화나 이메일을 작성합니다. 그렇게 연락받아 개인정보를 받을 때도 법정대리인의 동의를 받고 확인합니다.
   - 관리자가 저장한 연락처로 안내하려면 `.alternativeContact(…)` 대신 `.alternativeContactFromSettings()`를 사용합니다. 판매하는 사이트는 사업자 정보의 전화번호와 이메일을, 판매하지 않거나 사업자 정보를 아직 입력하지 않은 사이트는 개인정보 보호책임자의 전화번호와 이메일을 안내합니다. 둘 다 없으면 처리방침에 기재된 연락처를 이용하라고 안내합니다. 관리자가 연락처를 변경하면 폼의 안내도 바로 변경되고, 판매 선언(`kasl.legal.sales`)을 변경해도 문구를 수정하지 않습니다. 운영 시간처럼 연락처 외의 안내가 필요하면 `.alternativeContact(…)`로 문구를 직접 작성합니다.
   - 사이트가 나이나 생년월일을 묻는 항목을 따로 만들지 않습니다.
   - 어린이가 주로 신청하는 프로그램이면 공개 폼으로 신청을 받을 수 없습니다. `docs/scale-thresholds.md` 15번을 확인합니다.
5. 날짜는 `FormField.date(…)`, 인원·수량·금액은 `FormField.number(…)`로 받습니다. 받는 범위는 `withMin`·`withMax`로 정합니다. 화면이 범위를 입력란 위에 안내하고, 화면과 서버가 같은 범위로 검사합니다.

   ```java
   .field(FormField.date("visitDate", "site.form.visit.date").asRequired()
           .withMin(LocalDate.of(2027, 3, 1)).withMax(LocalDate.of(2027, 3, 31)))
   .field(FormField.number("people", "site.form.visit.people").asRequired().withMin(1).withMax(20))
   ```

   - 수는 정수를 15자리까지 받습니다. `withMin`을 음수로 정한 항목만 음수를 받습니다. 앞의 0을 삭제하고 저장하므로 전화번호나 회원 번호에는 사용하지 않습니다.
   - 폼 정의는 앱이 시작할 때 한 번 만들어집니다. `withMin(LocalDate.now())`는 앱을 시작한 날짜에 고정되므로 사용하지 않습니다.
   - 입사일이나 기념일처럼 그 사람에 관한 날짜에는 `asPersonalData()`를 붙입니다.
   - 관리자의 접수 화면과 문의한 사람의 화면에는 그 언어의 날짜와 쉼표를 붙인 수로 표시합니다.
6. 접수의 목록·상세·처리 상태·파기와 관리자 메뉴(`form-<이름>`, 개인정보 처리 메뉴)는 코어가 합니다.
7. 관리자가 답변하는 1:1 문의로 사용하려면 빌더에 `.replyable()`을 붙입니다. 필수 이메일 항목이 꼭 하나 있어야 합니다(답변을 알릴 주소). 그 밖에 할 일은 없습니다: 관리자 접수 상세의 "답변", 알림 메일, 비회원이 답변을 확인하는 `/form-reply`(사이트 선언 방식이면 라우트가 자동으로 들어갑니다), 회원 모듈이 있으면 내 정보의 "내 문의"를 코어와 회원 모듈이 담당합니다. 예시: 데모의 `ContactFeature.java`. 메일에는 답변 본문이 들어가지 않으므로 메일 문구를 변경하지 않습니다.

### 접수할 때 사이트가 할 일

정원을 확인하고 자리를 잡는 것처럼 접수와 함께 성공하거나 실패해야 하는 일은 `PublicFormHandler` 빈으로 등록합니다. 폼 하나에 하나만 둡니다. 예시: 데모의 `SeminarFeature.java`·`SeminarSeats.java`.

```java
@Bean
PublicFormHandler seminarHandler(SeminarSeats seats) {
    return PublicFormHandler.of("seminar", seats::reserve);
}

void reserve(PublicFormSubmission submission) {
    long people = Objects.requireNonNull(submission.number("people"));
    if (people > left) {
        throw submission.rejected("people", "site.form.seminar.error.not-enough", left);
    }
    // submission.id()로 자리를 저장합니다
}
```

- 코어가 값과 동의를 검사하고 접수를 저장한 뒤, 같은 트랜잭션에서 호출합니다. 처리기가 예외를 던지면 접수와 동의 기록, 담당자에게 보낼 알림, 처리기가 저장한 것이 모두 남지 않습니다.
- 방문자가 수정할 수 있는 이유면 `submission.rejected(항목 이름, 메시지 키, …)`를 던집니다. 화면이 입력한 값을 그대로 두고 그 항목 옆에 문구를 표시합니다. 문구에는 어떻게 수정하면 되는지 작성합니다. 그 밖의 예외는 방문자에게 처리하지 못했다고만 알립니다.
- `rejected`로 거절한 제출도 같은 방문자가 보낼 수 있는 횟수(기본 10분에 5번)에 포함됩니다. 날짜를 변경해 여러 번 신청하면 정원이 남은 날짜에도 접수하지 못할 수 있으므로, 남은 자리나 마감한 날짜를 화면에 미리 안내합니다. 횟수와 기간은 `application.yaml`의 `kasl.forms.submit-limit`와 `kasl.forms.submit-window`로 변경합니다.
- 사람에게 표시되지 않는 입력란을 채운 자동 등록과, 같은 제출을 다시 보낸 요청에는 호출하지 않습니다.
- 값은 항목의 종류에 맞게 `value`, `date`, `number`, `checked`로 읽습니다. 항목 이름이나 종류가 틀리면 예외가 납니다.
- **이름·연락처 같은 개인정보를 사이트의 테이블에 복사하지 않습니다.** 복사한 값에는 코어의 보유 기간과 파기가 닿지 않습니다. 접수 번호(`submission.id()`)와 정원 계산에 필요한 값(날짜, 인원)만 저장합니다. 접수는 보유 기간이 지나면 삭제되므로 외래 키를 걸지 않고, 테이블은 `RetentionTables.notHeld(…)`로 등록합니다.
- 관리자가 접수를 파기해도 처리기를 호출하지 않으므로, 잡아 둔 자리는 자동으로 돌아오지 않습니다.
- 동시에 온 신청이 마지막 자리를 함께 잡지 않게, 남은 자리를 세고 저장하는 동안 잠급니다.
- 방문자가 기다리는 동안 실행되므로 외부 서버를 호출하지 않습니다.
- 등록하지 않은 폼을 가리키거나 한 폼에 처리기가 둘이면 앱이 시작하지 않습니다.
- "내일부터"처럼 날마다 달라지는 날짜의 범위도 여기에서 검사하고, 항목의 `withHelp`로 미리 안내합니다.

## 비회원이 쓰는 주소

로그인하지 않은 방문자가 보내고 서버가 처리하지만 공개 폼이 맞지 않는 것은 사이트가 `/api/public/site/` 아래에 `@PublicWrite`로 직접 만듭니다. 여기 밖의 `/api/public` 쓰기와 `/api` 밖의 쓰기는 열리지 않습니다.

| 만들려는 것 | 만드는 방법 |
| --- | --- |
| 방문자의 답변으로 계산하거나 파일을 만들어 그 자리에서 돌려주기(견적서, 진단 결과) | `@PublicWrite`, `data = NOT_STORED` |
| 개인정보가 아닌 선택을 저장하기(투표, 선택만 하는 설문) | `@PublicWrite`, `data = NO_PERSONAL_DATA` |
| 이름·연락처를 받거나, 자유로운 글을 저장하거나, 담당자에게 알리기 | 공개 폼(`PublicForm`). `@PublicWrite`로 만들지 않습니다. 개인정보에는 동의, 처리방침, 보관 기간과 파기가 함께 있어야 합니다 |
| 답변으로 파일을 만들어 주고 담당자도 연락처를 받기 | 화면을 둘로 나눕니다: 파일은 `NOT_STORED`로 바로 주고, 연락을 원하는 사람만 이어서 공개 폼을 보냅니다 |
| 회원이 쓰기 | `/api/member/**`([modules.md](modules.md) "회원만 보는 콘텐츠") |
| 다른 회사의 서버가 호출하는 주소(웹훅) | `@InboundCall`([inbound-calls.md](inbound-calls.md)) |
| 결제 창이 POST로 돌아오는 주소 | 주문·결제 모듈(`kasl-commerce`)의 결제창은 GET과 POST를 모두 받습니다. 결제를 직접 구현하는 사이트는 만들 수 없으므로 결제 창이 GET으로 돌아오게 설정합니다 |

백엔드는 컨트롤러 메소드 하나입니다. 예시: 데모의 `estimatesheet`(파일을 만들어 돌려주기).

```java
public record EstimateRequest(@NotBlank @Size(max = 100) String project, @NotNull Work work) {}

@PublicWrite(kind = "estimate-sheet", limit = 20, windowMinutes = 10, dailyLimit = 100, data = PublicWriteData.NOT_STORED)
@PostMapping("/api/public/site/estimate-sheets")
ResponseEntity<byte[]> create(@Valid @RequestBody EstimateRequest request, Locale locale) { … }
```

**코어가 거는 것**(비활성화하는 설정이 없습니다): CSRF 토큰(403), 방문자 IP마다 짧은 구간과 하루의 횟수 제한(429와 `Retry-After`), `application/json`만 받기(415), 본문 크기 `maxBodyKb`(기본 16KB, 413)와 길이를 밝히지 않은 요청 거부(411), 응답의 `Cache-Control: no-store`, 회원만 열람하는 글의 테이블 읽기 차단.

**어기면 앱이 시작하지 않는 것**(수정할 곳을 알립니다):

- 주소는 하나이고 `/api/public/site/`로 시작하며 `@PostMapping`입니다. `**`를 사용하지 않습니다. `kind`는 처리마다 다릅니다(횟수를 이 이름으로 셉니다).
- `limit`은 분당 60회, `dailyLimit`는 5,000회, `windowMinutes`는 60분, `maxBodyKb`는 256KB까지입니다.
- 인자는 `@Valid @RequestBody` record 하나와 `@PathVariable`, `@RequestParam`, `Locale`뿐입니다. 요청 객체, 헤더, 쿠키, 방문자 IP, 로그인한 회원, 첨부 파일은 받지 않습니다.
- 글자를 받는 항목에는 모두 `@Size(max = …)`가 있습니다. 목록은 원소에 붙입니다(`List<@Size(max = 50) String>`). 안에 든 record에는 `@Valid`를 붙입니다.
- 주소로 받는 값(`@PathVariable`, `@RequestParam`)과 `NO_PERSONAL_DATA`의 항목은 enum, 정수, 불리언, `UUID`, `LocalDate`, `@Pattern`과 `@Size`(64자까지)가 함께 있는 글자뿐입니다. 이름이나 이메일도 맞는 무늬와 `email`, `phone`, `name`, `address`, `birth`가 든 항목 이름은 받지 않습니다. 주소는 접속 기록에 남으므로 `NOT_STORED`도 자유로운 글을 주소로 받지 않습니다.
- 끝난 결과를 돌려줍니다. 나중에 실행되는 결과(`StreamingResponseBody`, `Callable`)는 사용하지 않습니다.

**`NOT_STORED`는 처리하는 동안 DB 쓰기를 차단합니다.** 새 트랜잭션이나 `@Async`로 저장해도 PostgreSQL이 거절하고, 방문자에게는 500이, 로그에는 처리기 이름과 수정할 방법이 남습니다. 그래서 메일 발송, 감사 로그, `RateLimiter`, AI 호출(사용량을 기록합니다)처럼 안에서 DB에 저장하는 기능도 사용할 수 없습니다. 읽기는 됩니다. 테스트는 처리기를 한 번 호출하는 것으로 충분합니다.

**코어가 차단하지 못하는 것**(코드를 검토할 때 확인합니다):

- 받은 값을 로그나 예외 메시지에 포함하는 것, 외부 서비스로 보내는 것, 파일로 저장하는 것. `NOT_STORED`라고 지정하고 이렇게 하면 화면의 안내와 처리방침이 사실과 달라집니다.
- `NO_PERSONAL_DATA`의 값을 합쳐 사람을 알아볼 수 있게 되는 것(생년월일과 지역, 회원 번호 같은 정수). 처음부터 받지 않습니다.
- 테이블이 끝없이 커지는 것. 답변마다 행을 하나씩 추가하지 말고 선택지마다 한 행의 수를 올립니다(예시: 데모의 `helpfulvote`). 답변을 하나씩 남겨야 하면 삭제하는 기간을 정하고 정리하는 예약 작업을 둡니다.
- 한 사람이 여러 번 답하는 것. 가려내려고 IP나 쿠키 값을 저장하면 개인정보가 될 수 있습니다. 순위나 당첨을 정하는 투표는 회원만 받습니다.

**횟수를 정할 때**는 한 사무실이나 학교의 여러 사람이 IP 하나를 함께 사용하는 것을 생각해, 한 사람의 정상 사용보다 넉넉하게 정합니다. CPU를 많이 사용하는 처리(PDF 만들기)는 짧은 구간을 더 작게 합니다. 형식이 틀렸거나 CSRF 토큰이 없는 요청은 하루의 횟수에 세지 않습니다. 값이 규칙에 어긋난 요청(400)은 셉니다.

모은 결과를 제공하는 조회는 `@GetMapping`으로 따로 만듭니다. 방문자마다 같은 응답이면 짧게 캐시해도 됩니다.

### 화면에서 부르기

`usePublicWrite`(`@isaacwell/kasl/site`)를 사용합니다. CSRF 토큰과 화면의 언어를 붙이고, 실패를 방문자에게 표시할 글로 변환합니다. `fetch`를 직접 호출하면 토큰이 없어 403입니다. 예시: 데모의 `src/features/estimate-sheet/EstimateSheetPage.tsx`(폼과 파일 받기), `src/features/helpful-vote/HelpfulVote.tsx`(버튼).

```tsx
const write = usePublicWrite('/api/public/site/estimate-sheets');
const form = useForm({
  initialValues: { project: '', work: '' },
  onSubmit: async (values) => {
    try {
      const file = await write.download(values); // JSON 결과면 write.send<결과>(values)
      saveBlob(file.blob, file.filename ?? 'estimate.txt'); // @isaacwell/kasl/api
      const done = t('site.estimate-sheet.done', { name: file.filename ?? 'estimate.txt' });
      setDone(done);
      announce(done); // @isaacwell/kasl/headless. 초점이 버튼에 남으므로 화면 낭독기에도 알립니다
      return undefined;
    } catch (error) {
      const fields = fieldErrorsFromApi<typeof values>(error); // 서버가 막은 칸은 칸 옆에
      if (fields !== undefined) return fields;
      throw error; // 나머지는 form.submitError로
    }
  },
});
const failure = write.failureText(form.submitError);
…
{failure !== null && <FieldError role="alert">{failure}</FieldError>}
<Button type="submit" aria-disabled={write.sending}>…</Button>
```

- 실패의 글은 `failureText`가 만듭니다: 횟수를 넘으면 언제 다시 할 수 있는지, 본문이 크면 줄이라는 것, 응답을 받지 못했으면 처리됐는지 모른다는 것. 입력한 값은 삭제하지 않습니다.
- 보내는 동안의 버튼은 `disabled`가 아니라 `aria-disabled`로 차단합니다. `disabled`면 초점이 사라집니다.
- 받은 값을 어떻게 다루는지 보내기 전에 화면에 표시합니다("입력한 내용은 파일을 만드는 데에만 사용하고 저장하지 않습니다"). `NOT_STORED`가 이름이나 연락처를 받으면 저장하지 않아도 개인정보를 처리하는 것이므로 처리방침에도 기재합니다([README.md](README.md) "처리방침에 처리 내용 선언하기").

## 되돌릴 수 없는 일의 확인

회원이 자기 글을 삭제하는 것처럼 되돌릴 수 없거나 밖으로 나가는 일은 `@isaacwell/kasl/site-ui`의 `ConfirmDialog`로 한 번 더 묻습니다. 대화상자를 직접 조립하지 않습니다. 예시: 데모의 `src/features/member-post/MemberPostPages.tsx`(글 삭제).

```tsx
<ConfirmDialog
  open={confirming}
  danger
  title={t('site.member-post.delete.title')}
  description={t('site.member-post.delete.confirm')}
  confirmLabel={t('site.member-post.delete.yes')}
  busy={deleting}
  error={failed ? t('site.member-post.error.delete') : null}
  onConfirm={remove}
  onCancel={() => { setConfirming(false); }}
/>
```

- `busy`와 `error`는 꼭 지정합니다(누락되면 타입 오류). 처리하는 동안 다시 누르거나 닫지 못하게 하고, 거절된 이유를 열린 대화상자 안에 표시하고 읽게 합니다. 이유가 없으면 `error={null}`입니다.
- 처음 초점은 [취소]이고 버튼은 [취소] → 확인 순서입니다. 확인 버튼에는 "확인"이 아니라 동작 이름을 작성합니다.
- 입력란을 두지 않습니다. 비밀번호처럼 받을 것이 있으면 대화상자를 열기 전의 폼에서 받고, 그 입력란이 틀렸으면 대화상자를 닫고 그 입력란으로 초점을 옮깁니다.
- 끝나서 누른 버튼이 사라졌으면 결과가 표시되는 곳(다음 글, 목록 제목)으로 초점을 옮깁니다. `useRemovedRowFocus`·`useHeadingFocus`(`@isaacwell/kasl/headless`)가 대화상자가 닫힌 뒤에 옮깁니다.

## 회원이 고치는 화면

회원이 같은 글을 탭 두 개에서 수정하면 나중에 저장한 쪽이 먼저 저장한 내용을 덮어씁니다. 수정 요청에는 화면이 읽은 `version`을 싣고, 서버는 버전이 다르면 409 `conflict`로 거절합니다. 화면은 409를 받으면 입력한 내용을 그대로 두고, 다른 곳에서 먼저 수정했다는 것과 [최신 내용 다시 불러오기]를 저장 버튼 가까이에 표시합니다. 다시 불러오면 입력한 내용이 사라진다는 것도 함께 알립니다. 예시: 데모의 `MemberPostWritePages.tsx`와 백엔드 `memberpost/MemberPostService.java`의 `update`.

- 다시 불러올 때는 `await post.refetch({ throwOnError: true })` 뒤에 폼을 새로 만듭니다. 받지 못하면 폼을 그대로 둡니다.
- 입력란이 있는 화면은 조회의 `isError`만 확인하고 화면을 전환하지 않습니다. `isLoadFailed(post)`(`@isaacwell/kasl/api`)일 때만 전환합니다: 받은 내용이 없거나, 글이 없어졌거나 볼 수 없다고 서버가 답했을 때입니다. 뒤에서 다시 받다가 실패한 것만으로 화면을 전환하면 작성하던 글이 사라집니다.
- 글 쓰기·수정 화면과 방문자가 글을 작성하는 폼은 `useLeaveConfirm(고친 것이 있는지, 문구)`(`@isaacwell/kasl/site`)으로 떠나기 전에 묻습니다: [취소]·메뉴·뒤로 가기와 창 닫기·새로 고침을 모두 차단합니다. 화면 안의 이동은 사이트의 대화상자가 문구와 함께 [계속 작성]·[나가기]로 묻고, 창 닫기와 새로 고침은 브라우저가 묻습니다. 저장에 성공하면 화면을 옮기기 직전에 돌려받은 `allowNext()`를 호출합니다. 저장하기 전 값과 같으면 묻지 않게 `useForm`의 `changed`를 넘기고, 문구에는 무엇이 사라지는지 표시합니다. 한 화면에 이런 폼이 여럿이어도 대화상자는 한 번만 뜨고 문구를 이어 보입니다. 공개 폼(`PublicForm`·`SiteForm`)과 댓글(`Comments`)은 스스로 묻으므로 사이트가 할 일이 없습니다.
- 저장되지 않았으면 `allowNext()`를 호출하거나 화면을 옮기지 않고 `onSubmit`에서 `{}`를 돌려줍니다. 그래야 떠나기 전의 확인이 남습니다. 개인정보 노출 경고를 표시한 경우가 그렇습니다: `if (exposure.warned(error)) return {};`

## 처리방침 링크와 `/privacy`

- `/privacy`와 `/privacy/:version`, 이전 버전과의 비교 `/privacy/:version/comparison`, 아동용 개인정보 안내 `/privacy/children`은 코어가 주소·첫 HTML·화면을 내놓고, 사이트 선언 방식에서는 네 라우트가 자동으로 들어갑니다(사이트가 할 일이 없습니다).
- `/privacy/children`은 만 14세 미만 가입을 활성화한 사이트에서만 내용이 있습니다. 활성화하지 않은 사이트는 404이고, 활성화했지만 아직 시행한 버전이 없으면 "준비 중"과 처리방침 링크를 표시합니다. 아동이 보는 화면(만 14세 미만 가입의 안내 등)에서는 `to(CHILD_PRIVACY_PATH)`로 연결합니다. 회원 모듈의 `GuardianNotice`는 이 링크를 이미 둡니다. 주된 이용자가 아동인 사이트는 `docs/scale-thresholds.md`의 해당 행을 확인합니다.
- 처리방침 링크는 기본 배치의 푸터에, 모든 페이지의 같은 자리에 굵게 있습니다. 배치를 통째로 꺼낸 사이트는 `to(PRIVACY_POLICY_PATH)`로 같은 자리에 두고, 다른 링크보다 눈에 띄게 표시합니다. 웹 접근성 인증마크 `<AccessibilityMark />`(`@isaacwell/kasl/site`)도 기본 배치와 같은 자리(연락처 줄 뒤, 링크 줄 앞)에 둡니다: 관리자가 인증 정보를 입력했을 때 사이트의 기본 언어 화면에만 보이고, 만료되면 더는 표시되지 않습니다(외국어 화면은 따로 인증받아야 하는 별도의 사이트입니다). 푸터에 링크를 추가할 때는 `defineSite({ footer: { links } })`에 추가합니다: 푸터의 링크 줄과 사이트맵 페이지의 "그 밖의 페이지"에 같은 목록이 들어갑니다. 배치의 `footerLinks` 자리(`parts.footerLinks`)에 둔 부품도 푸터에는 보이지만 사이트맵에는 들어가지 않습니다(부품이라 페이지 목록으로 읽을 수 없습니다). 그 자리는 링크가 아닌 것(작은 표시 등)이나 사이트맵에 추가하지 않을 링크에만 사용합니다.
- 이용약관 `/terms`와 `/terms/:version`, 이전 버전과의 비교 `/terms/:version/comparison`은 신고 모듈(`moderation()`)이 라우트와 푸터 링크를 함께 추가합니다. 본문은 관리자 화면 "이용약관"에서 시행합니다. 배치를 통째로 꺼낸 사이트는 `to(TERMS_PATH)`(`@isaacwell/kasl/site`)로 푸터에 둡니다. 처리방침 링크와 구분되게 굵게 하지 않습니다.

## 레이아웃

KASL의 기본 배치(`DefaultLayout`, `@isaacwell/kasl/site-ui`)가 건너뛰기 링크 → 머리글(사이트 이름, 주 메뉴, 언어·테마 전환) → 알림 자리 → 본문(`<main id>`) → 푸터(연락처 줄, 웹 접근성 인증마크, 링크 줄: 사이트·모듈의 링크 → 자리(`footerLinks`)의 부품 → 사이트맵 → 처리방침)의 순서를 정합니다. 화면 순서와 코드 순서가 같습니다. 선택 모듈은 자기 부품을 배치의 자리에 추가합니다(회원 모듈은 머리글의 회원 링크와 세션 만료 예고, AI 모듈은 본문 아래의 방문자 AI).

- 주 메뉴에 기능을 추가하려면 그 라우트에 `menu: i18n.text('site.nav.<기능>')`을 적거나, 순서를 직접 정하려면 `defineSite({ menu: [{ path, label }, …] })`에 한 줄을 추가하고 사전에 이름을 둡니다.
- 푸터의 연락처는 `defineSite({ footer: { lines } })`에 지정합니다.
- 배치에 사이트 부품을 추가하려면 `./kasl site customize layout --wrap`으로 `src/ui/SiteLayout.tsx`를 만들어 자리(`brandMark`, `headerEnd`, `afterMain`, `footerLinks`, `end`)만 채웁니다. 예시: 데모의 `src/ui/SiteLayout.tsx`([overrides.md](overrides.md)). 사이트 이름 앞의 로고는 아래 "머리글의 로고"입니다.
- 메뉴의 이름·순서, 머리글·푸터의 순서, 연락처의 위치는 유지보수 중에 변경하지 않습니다.
- 넓고 높은 창(너비 64rem, 높이 40rem 이상)에서는 머리글이 스크롤해도 위에 남습니다. 좁거나 낮은 창(확대한 화면 포함), 머리글이 창 높이의 1/4보다 높을 때, 인쇄에서는 고정하지 않습니다. 고정하는 동안에는 키보드 초점과 `#주소` 이동이 머리글에 가리지 않게 여백을 둡니다(WCAG 2.4.11). 비활성화하려면 `src/ui/SiteLayout.tsx`에서 `<DefaultLayout stickyHeader={false} … />`로 지정합니다. 배치를 통째로 꺼낸 사이트는 `<StickyHeader>`(`@isaacwell/kasl/site-ui`)를 사용하면 같은 동작입니다. 사이트가 화면 위에 고정하는 것을 추가하면 이 여백에 그 높이가 들어가지 않으므로 직접 맞춥니다.
- 좁은 화면(너비 48rem 미만)에서는 주 메뉴와 머리글 오른쪽의 것(`headerEnd`의 부품, 회원 링크, 언어, 화면 모드)을 "메뉴" 버튼 하나로 접어, 머리글이 사이트 이름과 버튼의 한 줄이 됩니다. 넓은 화면은 접지 않습니다. 스크립트를 사용하지 않는 브라우저에서도 접지 않고, 스크립트 파일을 받지 못한 화면에서도 버튼을 누르면 메뉴가 펼쳐집니다. 메뉴 항목이 두세 개뿐이어서 접을 필요가 없으면 `<DefaultLayout collapseMenu={false} … />`로 접지 않습니다.
- 좁은 화면을 확인하는 E2E는 머리글의 링크를 누르기 전에 "메뉴" 버튼을 누릅니다.
- 배치를 통째로 꺼낸 사이트는 `<CollapsibleMenu>`(`@isaacwell/kasl/site-ui`)로 주 메뉴와 그 오른쪽의 것을 함께 감싸면 같은 방식으로 접힙니다. 사이트 이름의 바로 뒤에 두고, 이 둘을 감싼 요소는 줄바꿈하는 flex(`flex flex-wrap`)로 둡니다. 주 메뉴는 `<MainMenu>`(`@isaacwell/kasl/site-ui`)입니다. 모양은 `classNames`로 변경하고, 기본 모양은 `mainMenuClassNames`입니다.
- 지금 위치로 표시하는 메뉴는 하나입니다. `/guide`와 `/guide/build`처럼 주소가 포개지면 더 길게 맞는 것, 같은 주소가 둘이면 앞의 것이고, 묶음은 그 메뉴가 포함된 것만입니다.
- 펼침 버튼(`Disclosure`, `Accordion`, `NavMenu`)은 스크립트가 준비되기 전에 눌러도 준비된 뒤 한 번 눌린 것으로 처리합니다. 실제 서버 E2E에서는 `page.goto`로 연 뒤 처음 누르기 전에 `waitUntilReady(page)`(`@isaacwell/kasl/testing/e2e-real`)로 기다립니다: 사이트가 직접 만든 버튼은 준비되기 전의 누름을 잃습니다.
- 모든 페이지의 레이아웃이 사용하는 서버 데이터는 주소마다 싣지 않고 백엔드의 `LayoutDataProvider` 빈으로 내놓습니다. 화면은 그 초기 데이터가 없으면 그 기능이 없는 것으로 보고 API를 호출하지 않게 만듭니다.
- 화면에 표시되는 사이트 이름은 서버가 첫 HTML에 포함한 값(관리자가 설정에서 정한 값)이 우선입니다. 방문자가 화면에서 언어를 변경해도 그 언어로 정한 값을 사용하고, 그 언어의 값이 없으면 기본 언어의 값을 사용합니다. `defineSite({ name })`은 서버가 채우지 않은 HTML(개발 서버)과, 관리자가 이름을 아직 정하지 않은 사이트의 머리글·바닥글에서 사용됩니다.

### 머리글의 로고

머리글의 사이트 이름 앞에는 기본으로 대표 색 띠가 있습니다. 배치의 `brandMark` 자리에 부품을 지정하면 색 띠 대신 그 부품이 표시됩니다.

```tsx
// src/ui/SiteLayout.tsx (./kasl site customize layout --wrap으로 만듭니다)
function BrandMark() {
  // frontend/public/logo.svg
  return <img src="/logo.svg" alt="" width={32} height={32} className="kasl-logo-plate rounded-control p-0.5" />;
}

export function SiteLayout() {
  return <DefaultLayout parts={{ brandMark: BrandMark }} />;
}
```

- **사이트 이름은 항상 글자로 표시됩니다.** 로고는 장식입니다: KASL이 자리 전체를 `aria-hidden`으로 감싸 화면 낭독기는 사이트 이름만 읽습니다. 이미지에는 `alt=""`를 지정합니다. 이 자리는 첫 화면으로 가는 링크 안에 있으므로 링크나 버튼을 넣지 않습니다. 이름까지 그린 가로형 로고를 넣으면 이름이 두 번 표시되므로 심벌만 사용합니다.
- 이미지 파일은 `frontend/public/`에 두고 `/logo.svg`처럼 주소로 지정합니다. `src/`에 두고 `import`하면 4KB보다 작은 파일은 빌드가 `data:` 주소로 변경하고, 이 주소는 보안 정책(CSP)이 차단해 운영에서 로고가 표시되지 않습니다.
- `width`와 `height`를 지정해 이미지를 받기 전에도 자리를 확보합니다. 머리글 한 줄에 맞게 높이는 44px 이하로 합니다.

어두운 테마(`kasl.theme.dark`를 활성화한 사이트)에서는 짙은 색의 로고가 바탕에 묻힙니다. 다음 가운데 하나로 처리합니다.

| 로고 | 방법 |
| --- | --- |
| 한 가지 색의 심벌 | `<svg>`를 부품에 직접 작성하고 색을 `fill="currentColor"`로 지정합니다. `className="text-primary"`를 지정하면 두 테마의 대표 색을 따르고, Windows 대비 테마에서도 표시됩니다. 예시: 데모의 `src/ui/SiteLayout.tsx` |
| 색을 변경할 수 없는 이미지 | 위 예처럼 `kasl-logo-plate`를 지정합니다. 어두운 테마에서만 로고 뒤에 흰 배경판이 표시됩니다. 여백은 안쪽 여백(`p-0.5`)으로 정합니다 |
| 어두운 배경용 파일이 따로 있음 | 두 이미지를 함께 두고 한쪽만 표시합니다: 밝은 테마용은 `className="kasl-logo-plate dark:hidden"`, 어두운 테마용은 `className="hidden dark:block"`. `<picture>`의 `prefers-color-scheme`은 방문자가 화면 모드 메뉴에서 선택한 테마를 따르지 않으므로 사용하지 않습니다 |

다크 모드를 비활성화한 사이트는 처리할 것이 없습니다. `dark:`도 사용하지 않습니다(이 사이트에서는 기기 설정만 보고 적용되어, 밝은 화면에 어두운 테마용 로고가 표시됩니다).

## 자주 틀리는 점

| 틀리는 것 | 결과와 맞는 것 |
| --- | --- |
| 화면의 API 주소가 서버가 실은 초기 데이터의 주소와 다름(1페이지에 `page`를 빼먹음, `size`를 적음, `useApiUrl`을 거치지 않음) | 초기 데이터를 사용하지 못하고 API를 다시 호출합니다. 주소는 `api.ts` 한곳에서 만들고 서버와 같은 모양으로 맞춥니다. 데모의 E2E(`e2e/public/first-html.spec.ts`)가 "API를 다시 부르지 않는다"를 확인합니다 |
| 프론트의 `path`와 백엔드의 패턴이 다름(`/notice/:id`와 `/notices/:id`) | 프론트 산출물이 포함된 앱이 시작하지 않습니다 |
| 불러오는 중 화면에 `<h1>`을 둠 | 곧 사라질 요소로 초점이 가 위치를 잃습니다. 로딩 화면에는 제목을 두지 않습니다 |
| 고정 페이지에서 서버 데이터를 `DataSection` 밖에서 그림 | 미리 만든 HTML과 첫 그리기가 달라 hydration 오류가 납니다 |
| 팝업존·폼의 자리를 잡지 않음 | 내용이 늦게 와 아래가 밀립니다. 데모의 E2E가 화면 밀림을 잽니다 |
| 링크에 언어 접두어를 직접 붙임, 팝업존 공지의 주소에 접두어를 붙임 | 사이트 안의 링크는 `useLocalePath()`, 팝업존 공지의 주소는 그대로 |
| 화면이 `document.title`이나 `<title>`을 직접 바꿈 | 라우트의 `title`만 선언합니다. 코어가 변경합니다 |
| 공개 화면에서 관리자 코드(`admin/`, `@isaacwell/kasl/admin`)를 가져옴 | 린트와 빌드가 실패합니다 |
| 회원만 열람하는 내용을 `/api/public`으로 내거나 첫 HTML에 실음 | `modules.md` "회원만 보는 콘텐츠" |

## 확인

1. `./kasl build frontend`(프리렌더, 토큰 대비, 관리자 코드 분리). 실행해서 확인은 `./kasl start`.
2. 화면마다 E2E 스모크 하나: 화면 구조 스냅샷, 키보드 시나리오, axe(밝은 테마, 다크 모드를 켰으면 어두운 테마도), 좁은 화면. axe 검사는 `frontend/e2e/real/site.spec.ts`의 `PUBLIC_PAGES`에 주소를 한 줄 추가하면 됩니다(`checks.md` "E2E"). 예시: `examples/demo-site/frontend/e2e/public/example-post.spec.ts`.
3. 실행 jar를 실행해 첫 HTML을 확인합니다(`checks.md` "띄워서 확인").
