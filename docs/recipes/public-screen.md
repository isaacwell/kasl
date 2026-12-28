# 공개 화면 만들기

방문자가 보는 화면을 만드는 방법입니다. 화면은 React가 그리지만 검색엔진과 공유 봇은 서버가 처음 돌려주는 HTML(첫 HTML)을 읽습니다. 그래서 공개 화면은 **프론트의 라우트 선언**과 **백엔드의 `PublicPageProvider`** 가 짝을 이룹니다.

화면 안의 위젯(아코디언, 탭, 대화상자, 콤보박스 등)은 직접 만들지 않고 [부품 목록](components.md)의 부품(`@isaacwell/kasl/ui`, 모양을 크게 바꿀 때는 `@isaacwell/kasl/headless`)을 씁니다. 대화상자, 별도 화면, 탭 가운데 무엇으로 만들지는 그 목록의 "대화상자, 별도 화면, 탭 가운데 고르기"를 따릅니다.

| 무엇 | 본보기 |
| --- | --- |
| 게시물형의 목록과 상세 | `examples/demo-site/frontend/src/features/example-post/`(`api.ts`, `index.ts`, `ExamplePostListPage.tsx`, `ExamplePostDetailPage.tsx`, `ExamplePostArticle.tsx`), 백엔드 `examplepost/ExamplePostPublicPages.java` |
| 정렬 목록형(상세 없음) | `features/example-ordered/ExampleOrderedListPage.tsx`, 백엔드 `exampleordered/ExampleOrderedPublicPages.java` |
| 단일 페이지형 | `features/example-page/ExamplePagePage.tsx`, 백엔드 `examplepage/ExamplePagePublicPages.java` |
| 고정 페이지 | `src/pages/about/AboutPage.tsx` |
| 고정 내용 + 팝업존 | `src/pages/home/HomePage.tsx`(`PopupZoneSlot`), 백엔드 `home/HomePublicPages.java` |
| 고정 내용 + 공개 폼 | `src/pages/contact/ContactPage.tsx`(`SiteForm`), 백엔드 `contact/ContactFeature.java`·`ContactPublicPages.java` |
| 사이트 선언(라우트, 메뉴, 푸터), 배치를 감싸기 | `src/site.ts`, `src/ui/SiteLayout.tsx`(`./kasl site customize layout --wrap`의 견본) |

화면 부품(`PageTitle`, `Loading`, `LoadFailed`, `NotFoundPage`, `PageNav`, `Prose`, `AttachmentList`, `PopupZoneSlot`, `SiteForm`, `DefaultLayout` 등)은 사이트에 복사돼 있지 않고 `@isaacwell/kasl/site-ui`에서 가져옵니다. 모양은 토큰과 규칙으로 바꾸고, 부품 자체를 바꾸는 법은 [overrides.md](overrides.md)에 있습니다.

## 라우트 선언

기능의 `index.ts`가 `export default defineFeature({ id, routes })`(`@isaacwell/kasl/site`)로 내보내고 `src/site.ts`의 `features`에 한 줄 더합니다. 고정 페이지는 `site.ts`의 `routes`에 직접 적습니다. 라우트 목록은 사이트 → 기능 → 모듈 → 코어 순으로 모입니다(코어가 처리방침 라우트를, `/`가 없으면 기본 첫 화면을, 개발 서버에서만 스타일 가이드 `/styleguide`를 더합니다).

| 칸 | 내용 |
| --- | --- |
| `path` | 언어 접두어를 뺀 주소(`/notices`, `/notices/:id`) |
| `page` | 화면 부품 |
| `render` | `'server'`(관리자가 내용을 바꾸는 페이지: 요청할 때 서버가 DB 데이터로 첫 HTML을 채웁니다) 또는 `'prerender'`(내용이 코드에 있는 페이지: 빌드할 때 켜진 언어마다 HTML로 만듭니다) |
| `title` | 반드시 적습니다. 고정 문구는 `i18n.text('site.notice.title')`, 데이터에서 오는 제목(글 제목)은 `dataTitle<응답 타입>({ api: (params) => 공개 API 주소, from: (data) => data.title })`. `prerender` 라우트는 고정 문구만 됩니다 |
| `description` | `prerender` 라우트에만, 반드시 적습니다 |
| `noindex` | 로그인 화면이나 메일의 링크로만 여는 화면처럼 검색에 걸릴 내용이 아닌 `prerender` 라우트에 `true`로 적습니다. 첫 HTML에 `noindex`가 붙고 `sitemap.xml`에서 빠집니다. `server` 라우트는 백엔드가 정합니다(`PageMeta.withNoindex()`, `sitemapEntries`) |
| `menu` | 적으면 그 이름으로 주 메뉴에 들어갑니다(선언 순서). `defineSite({ menu })`를 적으면 그것이 이깁니다. `defineSite({ menu })`에는 한 단계 아래 메뉴를 묶음(`{ label, id, children: [...] }`)으로 둘 수 있습니다(기본 배치는 펼침 버튼, 사이트맵은 중첩 목록). 기본 게시판의 게시판은 `{ board: '<slug>' }`로 적습니다([modules.md](modules.md) "기본 게시판") |
| `locales` | 일부 언어로만 내는 페이지(아래 "제공하는 언어") |

제목이나 `render`가 빠진 라우트는 타입 검사가 실패합니다. 코어가 이동할 때 이 제목으로 `<title>`("제목 - 사이트명")을 바꾸고 초점을 `<h1>`으로 옮깁니다. 쪽 번호가 2 이상인 목록(자리 값이 없는 주소)에는 코어가 제목에 쪽 번호를 붙입니다(서버의 첫 HTML과 같은 글자).

## `PublicPageProvider`와의 대응

`render: 'server'` 라우트마다 백엔드에 같은 주소의 `PublicPageProvider`가 있어야 합니다(`README.md` "공개 화면의 첫 HTML").

| 맞춰야 하는 것 | 규칙 |
| --- | --- |
| 주소 | 프론트의 `path`와 백엔드 `patterns()`의 글자가 같습니다(`/notices/:id`). 프론트 빌드 산출물이 든 앱은 시작할 때 둘을 대조하고, `server` 라우트에 제공자가 없거나 라우트에 없는 패턴이 있으면 **시작하지 않습니다** |
| 제목 | `dataTitle`의 `from`이 만든 제목과 서버 `PageMeta`의 제목이 같습니다 |
| 초기 데이터의 주소 | 아래 "초기 데이터의 주소 규칙" |
| 없는 글 | 서버는 서비스의 `NotFoundException`으로 404 상태 코드를 내고, 화면은 API의 404를 404 화면으로 그립니다 |

사이트의 백엔드 테스트에는 프론트 빌드 산출물이 들어가지 않습니다(코어의 최소 HTML 템플릿으로 첫 HTML을 봅니다). 그래서 **주소가 어긋난 것은 `./kasl build`의 백엔드 테스트로는 드러나지 않고**, 실행 jar를 띄울 때 드러납니다. 기능을 넘기기 전에 한 번 띄워 봅니다(`checks.md` "띄워서 확인").

프론트 쪽에는 같은 대조를 하는 테스트가 있습니다: `frontend/test/kasl.test.ts`의 `kaslSuites({ sitePatterns })`(`@isaacwell/kasl/testing`)에 사이트 기능의 `…PublicPages`가 맡는 패턴을 **손으로** 적어 두면, KASL 기본 테스트가 사이트를 한 번 빌드해 빌드 결과의 `server` 라우트와 비교합니다. 코어(처리방침)와 쓰는 선택 모듈의 패턴은 KASL이 더합니다. `render: 'server'` 라우트를 더하면 `sitePatterns`에도 그 패턴을 더합니다(더하지 않으면 `npm run check`가 실패합니다). 본보기: 데모의 `test/kasl.test.ts`.

## 초기 데이터의 주소 규칙

서버는 첫 HTML에 "이 공개 API 주소의 응답"을 함께 싣습니다(`PublicPage.withData(request.apiUrl(주소, 쿼리…), 응답)`). 화면의 `useQuery`가 **글자까지 같은 주소**를 부르면 API를 다시 부르지 않습니다. 다르면 화면이 뜨자마자 API를 한 번 더 부르고, 그사이 화면이 비었다가 채워집니다.

| 규칙 | 프론트 | 백엔드 |
| --- | --- | --- |
| 주소는 한곳에서 만듭니다 | 기능의 `api.ts`(`noticeListUrl(page, q)`, `noticeUrl(id)`) | 컨트롤러의 상수(`NoticePublicController.BASE`)와 `request.apiUrl` |
| 언어 | `useApiUrl()`이 돌려준 함수로 감쌉니다. 기본 언어가 아닐 때만 `locale=<언어>`가 붙습니다. API 클라이언트가 공개 화면의 모든 요청에 언어를 붙이지만(저장의 오류 문구도 화면의 언어로 옵니다) 캐시 키에는 들어가지 않으므로 조회는 이 함수로 감쌉니다 | `request.apiUrl`이 같은 규칙으로 붙입니다 |
| 쿼리의 순서 | `apiQuery(주소)`·`apiKey(주소)`가 정렬해 키를 만듭니다 | `request.apiUrl`이 정렬합니다 |
| 목록의 쿼리 | **`page`는 1쪽도 언제나 적고, `q`는 검색어가 있을 때만, `size`는 적지 않습니다**(서버 기본값) | 같은 모양으로 `apiUrl(BASE, "page", …)`, 검색어가 있으면 `"q", query`를 더합니다 |
| 조회 | `useQuery(apiQuery<타입>(apiUrl(주소)))` | 공개 API와 **같은 서비스 메소드**의 응답 객체를 싣습니다 |

본보기: `features/example-post/api.ts`의 주석과 `ExamplePostPublicPages.list`.

## 목록: 쪽과 검색

본보기: `ExamplePostListPage.tsx`.

- 쪽 번호와 검색어는 주소에 둡니다(`?page=2&q=…`). 쪽은 `pageNumberOf(searchParams)`로 읽습니다. 화면의 주소에는 1쪽이면 `page`를 적지 않습니다(API 주소에는 적습니다).
- 쪽을 넘기는 동안 앞 쪽을 그대로 둡니다(`placeholderData: keepPreviousData`).
- 쪽이나 검색어가 바뀌는 것은 같은 페이지 안의 변화입니다. 초점을 옮기지 않고 결과를 `announce(…)`로 알립니다("12건, 2쪽").
- 일을 마치면 다른 화면으로 옮기는 동작(글 등록·삭제 뒤 상세·목록으로, 로그아웃 뒤 홈으로)은 `announce(…)` 뒤에 `navigate(…)`를 부르지 않고 `useNavigateWithNotice()`(`@isaacwell/kasl/site`)로 옮깁니다. 결과가 낭독기에 읽히고 옮겨 간 화면의 머리글 아래 안내 자리에도 한 번 보입니다(새로 고치거나 뒤로 가기로 돌아오면 다시 보이지 않습니다). 낭독기에만 알리면 눈으로 보는 사람은 설명 없이 다른 화면을 봅니다. 같은 블록에 `announce(`와 `navigate(`가 함께 있으면 기본 테스트(`kaslSuites`)가 실패로 잡습니다.
- 언어마다 따로 두지 않는 내용(언어 열이 없는 목록 등)은 `SingleLanguageContent`(`@isaacwell/kasl/site-ui`)로 감쌉니다. 기본 언어가 아닌 화면에서 한 언어로만 있다고 알리고 내용에 그 언어의 `lang`을 답니다.
- 이메일의 링크(주소의 `#` 뒤 토큰)로 여는 화면은 토큰 없이 열린 경우(새로 고침)와 서버가 쓸 수 없다고 한 경우(404)를 나눠 안내합니다. 앞의 경우는 문구 `kasl.link.reopen`을 씁니다: 링크는 아직 쓸 수 있습니다.
- 쪽 이동은 `PageNav`(`@isaacwell/kasl/site-ui`), 검색은 `role="search"`인 폼과 보이는 레이블.
- 검색 결과의 제목과 색인: 백엔드 `…PublicPages`는 검색어가 있으면 `PageMeta.…withSearch(q)`를 부르고(제목 "'검색어' 검색 결과 - 목록", `noindex, follow`), 화면은 `useSearchTitle(q)`를 부릅니다(`@isaacwell/kasl/site`). 둘이 같은 규칙으로 제목을 짓습니다: 검색어는 30자에서 자르고 2쪽부터 쪽 번호를 붙입니다. 하나만 부르면 첫 HTML과 화면의 제목이 어긋납니다.
- 검색 칸의 값은 `useSearchDraft(q)`(`@isaacwell/kasl/site`)로 둡니다. [뒤로]로 앞의 검색에 돌아가면 칸도 그 주소의 검색어로 돌아옵니다. `useState(q)`로 두면 칸에 나중에 친 말이 남습니다.
- 마지막 쪽보다 큰 쪽 번호로 연 주소(`?page=99`)는 결과가 없는 것과 나눠 "없는 페이지"라고 알리고 첫 페이지로 가는 링크를 줍니다(`items`는 비었는데 `totalItems`가 0보다 큽니다).
- 쪽 번호의 제목: 검색이 아닌 목록도 2쪽부터 제목에 쪽 번호가 붙습니다("행사 안내 2쪽 - 사이트명"). 주소에 자리 값이 없는 목록(`/notices`)은 코어가 알아서 붙입니다. 주소에 자리 값이 있는 목록(`/boards/:slug`처럼 묶음별 목록)은 상세(`/notices/:id`)와 가를 수 없으므로, 백엔드 `…PublicPages`가 `PageMeta.…withPaging()`을 부르고 화면이 `usePagedTitle()`을 부릅니다. 하나만 부르면 첫 HTML과 화면의 제목이 어긋납니다.

## 날짜와 시각

한국 시간으로 보이고, 한국어가 아닌 화면에는 "KST"가 붙습니다. `Date`의 지역 시간 함수나 `Intl`을 직접 쓰지 않습니다.

- 날짜: `<DateText value={…} />`(`@isaacwell/kasl/site-ui`)
- 시각, 시작과 끝: `formatDateTime(값, locale)`, `formatDateTimeRange(시작, 끝, locale)`(`@isaacwell/kasl/headless`, `locale`은 `useLocale()`). 같은 날이면 날짜를 한 번만 씁니다. 예: `<p>{formatDateTimeRange(event.startsAt, event.endsAt, locale)}</p>`
- 입력 칸은 [admin-screen.md](admin-screen.md) "폼"의 "날짜·시각"입니다.

## 제공하는 언어

본보기: 데모의 `src/site.ts`의 `/history`.

- 라우트는 기본으로 켠 언어 전부로 제공합니다. 일부 언어로만 내는 페이지는 라우트에 `locales: ['ko']`처럼 적습니다. 켜지 않은 언어를 적으면 빌드가 실패합니다.
- 빠진 언어로는 라우트 목록·프리렌더 HTML·sitemap·hreflang에 주소가 생기지 않습니다. 데이터 페이지라도 백엔드는 그대로입니다(제공자가 그 언어의 sitemap 항목을 내도 코어가 뺍니다).
- 빠진 언어의 주소로 오면 서버와 화면이 제공하는 언어의 같은 주소로 보내고(`?unavailable=<언어>`), 배치가 `useUnavailableLocaleNotice()`의 안내("This page is only available in Korean")를 머리글 아래 언어 안내 자리에 `lang`을 붙여 그립니다. KASL의 기본 배치(`DefaultLayout`)의 알림 자리(`<KaslNotices/>`)에 이미 있습니다.
- 주 메뉴는 지금 언어에 없는 항목을 뺍니다(기본 배치가 쓰는 `useSiteMenu()`가 거릅니다. 배치를 통째로 꺼낸 사이트도 같은 훅을 씁니다). 메뉴를 언어마다 켜고 끄는 관리자 설정은 없습니다.
- 사이트맵 페이지(`/site-map`)는 코어가 같은 메뉴 선언으로 만들고 기본 배치의 푸터가 모든 페이지에서 잇습니다(WCAG 2.4.5 여러 방법). 사이트가 따로 만들거나 관리할 것이 없고 끌 수도 없습니다. 배치를 통째로 꺼낸(`--copy`) 사이트는 푸터의 사이트맵 링크(`SITE_MAP_PATH`)를 지우지 않습니다(빠지면 빌드가 막습니다). 선택 모듈의 푸터 링크(신고 모듈의 저작권 보호 안내 등)는 데이터(`SiteModule.footerLinks`)라 `useSite().footer.links`에 사이트의 링크 뒤로 들어 있어, 푸터와 사이트맵에 함께 나옵니다. 같은 주소의 라우트를 두면 앱을 만들 때 오류가 납니다.

## 상세와 404

본보기: `ExamplePostDetailPage.tsx`, `ExamplePostArticle.tsx`.

- 불러오는 중은 `Loading`, 실패는 `isNotFound(error)`이면 `NotFoundPage`, 아니면 `LoadFailed onRetry`(모두 `@isaacwell/kasl/site-ui`).
- 페이지 제목은 `PageTitle`로 그립니다(`<h1>` 하나). 코어가 본문이 그려진 뒤 이 제목으로 초점을 옮깁니다. 불러오는 중 화면에는 `<h1>`을 두지 않습니다.
- 본문은 `Prose html={post.renderedHtml}`. 서버의 출력본(`bodies.render`가 돌려준 `RenderedHtml`)만 받고, 다른 문자열은 타입 오류입니다.
- 이미지는 코어의 `<Image file={…} slot="…" sizes="…">`에 서버가 준 `PublicImage`를 그대로 넘깁니다(`srcset`, 크기, 대체 텍스트가 채워집니다).
- 첨부는 `AttachmentList`.
- 태그는 `TagList`(태그마다 태그별 목록 링크, `post.md` "태그").
- 상세의 내용은 데이터를 값으로 받는 부품으로 떼어 냅니다(`…Article`). 관리자 미리보기가 같은 부품을 씁니다(`admin-screen.md` "미리보기").
- 링크의 주소는 `useLocalePath()`가 돌려준 함수로 만듭니다(다른 언어판에서 접두어가 붙습니다).
- 화면의 언어와 글의 언어가 다르면 `lang`을 적습니다.

공개가 아닌 글(임시, 예약, 숨김, 휴지통)은 주소로 바로 열어도, 화면 안에서 가도 404입니다. 서비스의 공개용 메소드가 "없음"으로 답하기 때문이고, 화면에서 따로 가르지 않습니다.

## 고정 페이지

DB 내용이 없는 페이지(소개, 오시는 길의 고정 안내)는 기능이 아닙니다. `src/pages/<이름>/`에 두고 `site.ts`의 `routes`에 `render: 'prerender'`로 적습니다. 템플릿의 `src/pages/about/AboutPage.tsx`가 본보기입니다.

- 빌드할 때 React가 HTML을 미리 만듭니다. **그리는 도중에 `window`·`document` 같은 브라우저 전용 값을 쓰면 빌드가 실패합니다.** 그런 코드는 `useEffect` 안으로 옮깁니다. `src/site.ts`와 거기서 가져오는 파일도 불러올 때 브라우저 전용 값을 건드리지 않습니다.
- 문구는 사전에서 읽습니다. 켜진 언어마다 HTML이 하나씩 만들어집니다.
- 관리자가 고쳐야 하는 내용이면 고정 페이지가 아니라 단일 페이지형 기능으로 만듭니다.
- 고정 페이지의 폼은 스크립트가 준비되기 전에도 화면에 보입니다. 그때 보내면 브라우저가 직접 보내 입력한 값이 주소에 실리므로, `<form method="post">`로 적고 보내기 버튼에 `disabled={!useHydrated()}`(`@isaacwell/kasl/site`)를 적습니다. `@isaacwell/kasl/ui`의 `Form`과 `<Button type="submit">`은 스스로 합니다. 빠뜨리면 빌드가 실패합니다. 주소에 남아도 되는 검색 폼만 `method="get"`을 적습니다. 폼의 값은 `useForm`(`@isaacwell/kasl/headless`)으로 둡니다: 준비되기 전에 입력한 값을 이어받습니다(`useState`로 직접 두면 지워집니다).
- 고정 페이지에 서버 데이터(팝업존, 폼 정의)를 넣을 때는 그 부분을 `DataSection placeholder={…}` 안에 둡니다: 미리 만든 HTML과 화면이 이어 붙는 첫 그리기가 같아야 합니다(다르면 hydration 오류). 늦게 오는 내용의 자리(최소 높이)를 미리 잡아 아래 내용이 밀리지 않게 합니다.
- 고정 페이지에 초기 데이터를 실으려면 백엔드에 `PublicPage.dataOnly().withData(…)`를 돌려주는 제공자를 둡니다(본문은 프리렌더 파일 그대로, 초기 데이터만 싣습니다). 본보기: `HomePublicPages`, `ContactPublicPages`.

## 팝업존 자리

공지 팝업은 만들지 않습니다. 공지는 처음부터 화면 배치 안에 있는 팝업존에 보입니다.

- 자리는 `PopupZoneSlot placement="CONTENT" fallback={…}`(`@isaacwell/kasl/site-ui`)로 놓습니다. 코어의 `<PopupZone>`에 모양(클래스)과 링크 그리기만 넘긴 것입니다.
- 한 화면에 자리를 둘 이상 놓으면 `title`로 제목을 다르게 줍니다(기본 "알림"). 제목은 화면 낭독기가 읽는 영역의 이름이라, 같으면 두 영역을 구분할 수 없습니다. 배치에 놓은 자리와 페이지에 놓은 자리도 한 화면입니다. 제목이 같으면 개발 서버에서 브라우저 콘솔에 오류로 알립니다. 예: `<PopupZoneSlot placement="TOP" title={t('site.home.popup.urgent')} fallback={…} />`("긴급 알림")와 `<PopupZoneSlot placement="CONTENT" title={t('site.home.popup.news')} fallback={…} />`("새 소식").
- 화면에 놓은 자리는 백엔드 설정 `kasl.popup-zone.placements`에도 적습니다(기본 `CONTENT`). 관리자 화면은 여기 적힌 자리만 보이고, 하나뿐이면 묻지 않습니다. 빠뜨리면 관리자가 그 자리에 공지를 올릴 수 없고, 화면에 없는 자리를 적으면 올린 공지가 보이지 않습니다.
- 공지가 없거나 불러오는 동안에는 같은 자리에 `fallback`을 보입니다. `fallback`도 자리와 같은 높이(`popupSlotSize`)로 그립니다. 공지가 짧아 자리가 남으면 공지 아래의 남은 자리에도 `fallback`을 보이므로(들어갈 때만), "공지가 없습니다"처럼 공지와 함께 보이면 맞지 않는 글은 넣지 않습니다.
- 기본 첫 화면(사이트가 `/` 라우트를 두지 않았을 때)에는 `CONTENT` 자리가 이미 있습니다. 사이트가 첫 화면을 만들면 그 화면에 자리를 직접 넣습니다. 넣지 않으면 관리자가 등록한 공지가 보이지 않습니다. 본보기: 데모의 `src/pages/home/HomePage.tsx`.
- `/`의 제공자를 두지 않은 사이트는 `CONTENT` 자리의 공지를 코어가 첫 HTML에 싣습니다. `/`의 제공자를 두거나 다른 주소·자리에 놓았으면 그 주소의 제공자가 `request.apiUrl(PopupZone.PUBLIC_API, "placement", 위치)`로 초기 데이터를 싣습니다(코어 API의 주소는 공개 상수로 만듭니다. 내부 패키지의 컨트롤러 상수를 쓰지 못합니다).
- 공지의 링크 주소는 **주소창에 보이는 그대로**입니다(다른 언어판이면 접두어 포함). 화면이 접두어를 붙이거나 떼지 않습니다.
- 공지의 등록과 순서, 게시 기간은 코어의 관리자 화면(팝업존)이 합니다. 사이트가 만들 관리자 화면이 없습니다.
- 카드는 [이미지] → [제목] → [짧은 글] → (링크 밖) "이미지 내용 글로 보기" 펼침 차례입니다. 펼침은 관리자가 이미지 칸에서 "이미지에 글자나 도표가 있음"을 체크하고 내용을 적은 카드에만 있습니다. 펼친 동안 자동 넘김이 멈춥니다. 모양은 `classNames.textAlternative`로 바꿉니다.
- 글자나 도표가 있는 이미지의 내용을 옮긴 글(`longDescription`)은 `<Image>`가 이미지 뒤에 펼침(`TextAlternative`)으로 그립니다. 이미지를 링크·버튼 안에 넣으면 `longDescription={false}`로 끄고 `TextAlternative`를 그 밖에 직접 둡니다(버튼 안에 버튼을 둘 수 없습니다).

## 공개 폼

문의·신청처럼 방문자가 개인정보를 내는 폼은 사이트가 쓰기 API를 만들지 않습니다.

1. 백엔드에 `PublicForm` 빈을 등록합니다: `PublicForm.builder("contact", "site.form.contact.label").field(FormField.text(…).asRequired().asPersonalData())…purpose(…).retention(…).alternativeContact(…).build()`. 본보기: `ContactFeature.java`. 국외 이전 안내(개인정보 보호법 제28조의8 ②)는 코드에 적지 않습니다. 관리자가 처리방침 초안 작성 도우미의 국외 이전 질문에 답하고 처리방침을 시행하면, 그 답이 이 폼에 닿을 때만 코어가 안내와 동의 체크박스를 넣습니다(백업·서버·접속 중계는 개인정보를 받는 모든 폼, 이메일 발송은 `.replyable()`을 붙인 폼). 화면을 연 사이에 새 처리방침이 시행되면 입력한 값을 둔 채 바뀐 안내로 다시 동의받습니다.
2. 화면에 `<SiteForm formKey="contact" />`(`@isaacwell/kasl/site-ui`)를 놓습니다. 항목, 동의 체크박스, 국외 이전 안내, 동의하지 않을 때의 다른 연락 방법, 처리방침 링크는 코어의 `PublicForm` 부품이 서버의 폼 정의대로 그립니다. 지우지 않습니다.
3. 폼 정의를 첫 HTML에 실으려면 제공자가 `request.apiUrl(PublicForm.publicApiPath("contact"))`로 싣습니다. 본보기: `ContactPublicPages.java`.
4. 접수의 목록·상세·처리 상태·파기와 관리자 메뉴(`form-<이름>`, 개인정보 처리 메뉴)는 코어가 합니다.
5. 관리자가 답변하는 1:1 문의로 쓰려면 빌더에 `.replyable()`을 붙입니다. 필수 이메일 항목이 꼭 하나 있어야 합니다(답변을 알릴 주소). 그 밖에 할 일은 없습니다: 관리자 접수 상세의 "답변", 알림 메일, 비회원이 답변을 보는 `/form-reply`(사이트 선언 방식이면 라우트가 저절로 들어갑니다), 회원 모듈이 있으면 내 정보의 "내 문의"를 코어와 회원 모듈이 맡습니다. 본보기: 데모의 `ContactFeature.java`. 메일에는 답변 본문이 들어가지 않으므로 메일 문구를 바꾸지 않습니다.

## 되돌릴 수 없는 일의 확인

회원이 자기 글을 삭제하는 것처럼 되돌릴 수 없거나 밖으로 나가는 일은 `@isaacwell/kasl/site-ui`의 `ConfirmDialog`로 한 번 더 묻습니다. 대화상자를 직접 조립하지 않습니다. 본보기: 데모의 `src/features/member-post/MemberPostPages.tsx`(글 삭제).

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

- `busy`와 `error`는 꼭 줍니다(빠지면 타입 오류). 처리하는 동안 다시 누르거나 닫지 못하게 하고, 거절된 이유를 열린 대화상자 안에 보이고 읽게 합니다. 이유가 없으면 `error={null}`입니다.
- 처음 초점은 [취소]이고 버튼은 [취소] → 확인 순서입니다. 확인 버튼에는 "확인"이 아니라 동작 이름을 씁니다.
- 입력란을 넣지 않습니다. 비밀번호처럼 받을 것이 있으면 대화상자를 열기 전의 폼에서 받고, 그 칸이 틀렸으면 대화상자를 닫고 그 칸으로 초점을 옮깁니다.
- 끝나서 누른 버튼이 사라졌으면 결과가 보이는 곳(다음 글, 목록 제목)으로 초점을 옮깁니다. `useRemovedRowFocus`·`useHeadingFocus`(`@isaacwell/kasl/headless`)가 대화상자가 닫힌 뒤에 옮깁니다.

## 회원이 고치는 화면

회원이 같은 글을 탭 두 개에서 고치면 나중에 저장한 쪽이 먼저 저장한 내용을 지웁니다. 수정 요청에는 화면이 읽은 `version`을 싣고, 서버는 버전이 다르면 409 `conflict`로 거절합니다. 화면은 409를 받으면 입력한 내용을 그대로 두고, 다른 곳에서 먼저 수정했다는 것과 [최신 내용 다시 불러오기]를 저장 버튼 가까이에 보입니다. 다시 불러오면 입력한 내용이 사라진다는 것도 함께 알립니다. 본보기: 데모의 `MemberPostWritePages.tsx`와 백엔드 `memberpost/MemberPostService.java`의 `update`.

- 다시 불러올 때는 `await post.refetch({ throwOnError: true })` 뒤에 폼을 새로 만듭니다. 받지 못하면 폼을 그대로 둡니다.
- 입력란이 있는 화면은 조회의 `isError`만 보고 화면을 바꾸지 않습니다. `isLoadFailed(post)`(`@isaacwell/kasl/api`)일 때만 바꿉니다: 받은 내용이 없거나, 글이 없어졌거나 볼 수 없다고 서버가 답했을 때입니다. 뒤에서 다시 받다가 실패한 것만으로 화면을 바꾸면 쓰던 글이 사라집니다.
- 글 쓰기·수정 화면과 방문자가 글을 적는 폼은 `useLeaveConfirm(고친 것이 있는지, 문구)`(`@isaacwell/kasl/site`)으로 떠나기 전에 묻습니다: [취소]·메뉴·뒤로 가기와 창 닫기·새로 고침을 모두 막습니다. 화면 안의 이동은 사이트의 대화상자가 문구와 함께 [계속 작성]·[나가기]로 묻고, 창 닫기와 새로 고침은 브라우저가 묻습니다. 저장에 성공하면 화면을 옮기기 직전에 돌려받은 `allowNext()`를 부릅니다. 저장하기 전 값과 같으면 묻지 않게 `useForm`의 `changed`를 넘기고, 문구에는 무엇이 지워지는지 적습니다. 한 화면에 이런 폼이 여럿이어도 대화상자는 한 번만 뜨고 문구를 이어 보입니다. 공개 폼(`PublicForm`·`SiteForm`)과 댓글(`Comments`)은 스스로 묻으므로 사이트가 할 일이 없습니다.
- 저장되지 않았으면 `allowNext()`를 부르거나 화면을 옮기지 않고 `onSubmit`에서 `{}`를 돌려줍니다. 그래야 떠나기 전의 확인이 남습니다. 개인정보 노출 경고를 보인 경우가 그렇습니다: `if (exposure.warned(error)) return {};`

## 처리방침 링크와 `/privacy`

- `/privacy`와 `/privacy/:version`, 이전 버전과의 비교 `/privacy/:version/comparison`, 아동용 개인정보 안내 `/privacy/children`은 코어가 주소·첫 HTML·화면을 내놓고, 사이트 선언 방식에서는 네 라우트가 저절로 들어갑니다(사이트가 할 일이 없습니다).
- `/privacy/children`은 만 14세 미만 가입을 켠 사이트에서만 내용이 있습니다. 켜지 않은 사이트는 404이고, 켰지만 아직 시행한 버전이 없으면 "준비 중"과 처리방침 링크를 보입니다. 아동이 보는 화면(만 14세 미만 가입의 안내 등)에서는 `to(CHILD_PRIVACY_PATH)`로 연결합니다. 회원 모듈의 `GuardianNotice`는 이 링크를 이미 둡니다. 주된 이용자가 아동인 사이트는 `docs/scale-thresholds.md`의 해당 행을 봅니다.
- 처리방침 링크는 기본 배치의 푸터에, 모든 페이지의 같은 자리에 굵게 있습니다. 배치를 통째로 꺼낸 사이트는 `to(PRIVACY_POLICY_PATH)`로 같은 자리에 두고, 다른 링크보다 눈에 띄게 적습니다. 웹 접근성 인증마크 `<AccessibilityMark />`(`@isaacwell/kasl/site`)도 기본 배치와 같은 자리(연락처 줄 뒤, 링크 줄 앞)에 둡니다: 관리자가 인증 정보를 넣었을 때 사이트의 기본 언어 화면에만 보이고, 만료되면 더는 보이지 않습니다(외국어 화면은 따로 인증받아야 하는 별도의 사이트입니다). 푸터에 링크를 더할 때는 `defineSite({ footer: { links } })`에 적습니다: 푸터의 링크 줄과 사이트맵 페이지의 "그 밖의 페이지"에 같은 목록이 들어갑니다. 배치의 `footerLinks` 자리(`parts.footerLinks`)에 둔 부품도 푸터에는 보이지만 사이트맵에는 들어가지 않습니다(부품이라 페이지 목록으로 읽을 수 없습니다). 그 자리는 링크가 아닌 것(작은 표시 등)이나 사이트맵에 넣지 않을 링크에만 씁니다.
- 이용약관 `/terms`와 `/terms/:version`, 이전 버전과의 비교 `/terms/:version/comparison`은 신고 모듈(`moderation()`)이 라우트와 푸터 링크를 함께 더합니다. 본문은 관리자 화면 "이용약관"에서 시행합니다. 배치를 통째로 꺼낸 사이트는 `to(TERMS_PATH)`(`@isaacwell/kasl/site`)로 푸터에 둡니다. 처리방침 링크와 구분되게 굵게 하지 않습니다.

## 레이아웃

KASL의 기본 배치(`DefaultLayout`, `@isaacwell/kasl/site-ui`)가 건너뛰기 링크 → 머리글(사이트 이름, 주 메뉴, 언어·테마 전환) → 알림 자리 → 본문(`<main id>`) → 푸터(연락처 줄, 웹 접근성 인증마크, 링크 줄: 사이트·모듈의 링크 → 자리(`footerLinks`)의 부품 → 사이트맵 → 처리방침)의 순서를 정합니다. 화면 순서와 코드 순서가 같습니다. 선택 모듈은 자기 부품을 배치의 자리에 더합니다(회원 모듈은 머리글의 회원 링크와 세션 만료 예고, AI 모듈은 본문 아래의 방문자 AI).

- 주 메뉴에 기능을 더하려면 그 라우트에 `menu: i18n.text('site.nav.<기능>')`을 적거나, 순서를 직접 정하려면 `defineSite({ menu: [{ path, label }, …] })`에 한 줄을 더하고 사전에 이름을 둡니다.
- 푸터의 연락처는 `defineSite({ footer: { lines } })`에 적습니다.
- 배치에 사이트 부품을 더하려면 `./kasl site customize layout --wrap`으로 `src/ui/SiteLayout.tsx`를 만들어 자리(`headerEnd`, `afterMain`, `footerLinks`, `end`)만 채웁니다. 본보기: 데모의 `src/ui/SiteLayout.tsx`([overrides.md](overrides.md)).
- 메뉴의 이름·순서, 머리글·푸터의 순서, 연락처의 위치는 유지보수 중에 바꾸지 않습니다.
- 모든 페이지의 레이아웃이 쓰는 서버 데이터는 주소마다 싣지 않고 백엔드의 `LayoutDataProvider` 빈으로 내놓습니다. 화면은 그 초기 데이터가 없으면 그 기능이 없는 것으로 보고 API를 부르지 않게 만듭니다.
- 화면에 보이는 사이트 이름은 서버가 첫 HTML에 적은 값(관리자가 설정에서 정한 값)이 우선입니다. 방문자가 화면에서 언어를 바꿔도 그 언어로 정한 값을 쓰고, 그 언어의 값이 없으면 기본 언어의 값을 씁니다. `defineSite({ name })`은 서버가 채우지 않은 HTML(개발 서버)과, 관리자가 이름을 아직 정하지 않은 사이트의 머리글·바닥글에서 쓰입니다.

## 자주 틀리는 점

| 틀리는 것 | 결과와 맞는 것 |
| --- | --- |
| 화면의 API 주소가 서버가 실은 초기 데이터의 주소와 다름(1쪽에 `page`를 빼먹음, `size`를 적음, `useApiUrl`을 거치지 않음) | 초기 데이터를 못 쓰고 API를 다시 부릅니다. 주소는 `api.ts` 한곳에서 만들고 서버와 같은 모양으로 맞춥니다. 데모의 E2E(`e2e/public/first-html.spec.ts`)가 "API를 다시 부르지 않는다"를 봅니다 |
| 프론트의 `path`와 백엔드의 패턴이 다름(`/notice/:id`와 `/notices/:id`) | 프론트 산출물이 든 앱이 시작하지 않습니다 |
| 불러오는 중 화면에 `<h1>`을 둠 | 곧 사라질 요소로 초점이 가 위치를 잃습니다. 로딩 화면에는 제목을 두지 않습니다 |
| 고정 페이지에서 서버 데이터를 `DataSection` 밖에서 그림 | 미리 만든 HTML과 첫 그리기가 달라 hydration 오류가 납니다 |
| 팝업존·폼의 자리를 잡지 않음 | 내용이 늦게 와 아래가 밀립니다. 데모의 E2E가 화면 밀림을 잽니다 |
| 링크에 언어 접두어를 직접 붙임, 팝업존 공지의 주소에 접두어를 붙임 | 사이트 안의 링크는 `useLocalePath()`, 팝업존 공지의 주소는 그대로 |
| 화면이 `document.title`이나 `<title>`을 직접 바꿈 | 라우트의 `title`만 선언합니다. 코어가 바꿉니다 |
| 공개 화면에서 관리자 코드(`admin/`, `@isaacwell/kasl/admin`)를 가져옴 | 린트와 빌드가 실패합니다 |
| 회원만 보는 내용을 `/api/public`으로 내거나 첫 HTML에 실음 | `modules.md` "회원만 보는 콘텐츠" |

## 확인

1. `./kasl build frontend`(프리렌더, 토큰 대비, 관리자 코드 분리). 띄워서 확인은 `./kasl start`.
2. 화면마다 E2E 스모크 하나: 화면 구조 스냅샷, 키보드 시나리오, axe(밝은 테마, 다크 모드를 켰으면 어두운 테마도), 좁은 화면. axe 검사는 `frontend/e2e/real/site.spec.ts`의 `PUBLIC_PAGES`에 주소를 한 줄 더하면 됩니다(`checks.md` "E2E"). 본보기: `examples/demo-site/frontend/e2e/public/example-post.spec.ts`.
3. 실행 jar를 띄워 첫 HTML을 봅니다(`checks.md` "띄워서 확인").
