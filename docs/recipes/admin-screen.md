# 관리자 화면 만들기

기능의 관리자 화면(목록, 편집, 미리보기)을 만드는 방법입니다. 화면의 레이아웃(배치, 메뉴, 로그인, 세션 예고, 휴지통 화면)은 코어(`@isaacwell/kasl/admin`)가 주고, 기능은 자기 화면과 등록만 씁니다. 처음부터 쓰지 않고 견본을 복사합니다.

| 유형          | 본보기 (`examples/demo-site/frontend/src/features/`)                                                                                                     |
| ------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 게시물형      | `example-post/admin/`: `api.ts`, `ExamplePostAdminListPage.tsx`, `ExamplePostAdminEditPage.tsx`, `ExamplePostPreviewPage.tsx`, `index.ts`                |
| 정렬 목록형   | `example-ordered/admin/`: `api.ts`, `ExampleOrderedAdminListPage.tsx`(목록이 곧 순서 바꾸기), `ExampleOrderedAdminEditPage.tsx`(이미지 자리), `index.ts` |
| 단일 페이지형 | `example-page/admin/`: `api.ts`, `ExamplePageAdminEditPage.tsx`(언어판 탭), `index.ts`                                                                   |

## 파일과 등록

```
src/features/notice/
├─ types.ts            생성 타입(src/generated/site-api.ts)에 이름을 붙인 별칭
├─ api.ts, index.ts    공개 쪽 (public-screen.md)
└─ admin/
   ├─ api.ts           관리자 화면의 주소, 관리자 API의 주소와 호출
   ├─ NoticeAdminListPage.tsx
   ├─ NoticeAdminEditPage.tsx
   ├─ NoticePreviewPage.tsx
   └─ index.ts         export default defineFeatureAdmin({ nav, routes, translations })
```

`admin/index.ts`는 `defineFeatureAdmin`(`@isaacwell/kasl/site/admin`)으로 셋을 묶어 `default`로 내보냅니다.

| 내보내는 것     | 타입              | 내용                                                                                                                                                                                                                                                                                                                                                             |
| --------------- | ----------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 라우트          | `AdminRoute[]`    | `{ path, page, title, menu }`. `path`는 관리자 주소 아래의 경로(`/notices`, `/notices/new`, `/notices/:id`, `/preview/notice/:id`). `title`은 반드시 적습니다: 고정 문구는 `i18n.text('site.notice.title')`, 데이터에서 오는 제목은 `dataTitle({ api, from })`. `menu`에 서버의 메뉴 키를 적으면 그 메뉴의 조회 권한이 없는 사람에게 "접근 권한 없음"이 나옵니다 |
| 메뉴 항목       | `AdminNavItem[]`  | `{ to, label, menu }`. `menu`를 적으면 이름·구역·순서는 서버의 메뉴 등록을 따릅니다                                                                                                                                                                                                                                                                              |
| 번역 종류(선택) | `TranslationType` | `{ type, label, editPath }`. `post.md` "번역 만들기"                                                                                                                                                                                                                                                                                                             |

```ts
import { defineFeatureAdmin } from "@isaacwell/kasl/site/admin";

export default defineFeatureAdmin({
  nav: noticeAdminNav,
  routes: noticeAdminRoutes,
  translations: [noticeTranslation], // 번역 만들기를 쓰는 종류만
});
```

등록할 곳은 없습니다. KASL의 Vite 플러그인이 만든 관리자 진입 파일이 `src/features/<기능>/admin/index.ts`(또는 `index.tsx`)를 기능 폴더 이름으로 찾아 등록합니다. 단, 그 기능이 `src/site.ts`의 `features`에 있어야 쓰입니다. 메뉴와 라우트는 선택 모듈(선언 순서) → 기능(선언 순서) 차례로 모이지만, 메뉴의 이름·묶음·순서는 서버의 메뉴 등록(`AdminMenu.site(…, AdminMenuGroup.X, …).withOrder(n)`)을 따릅니다. 선택 모듈의 관리자 화면은 `site.ts`가 가져온 모듈(`@isaacwell/kasl/<모듈>/site`)의 것만 관리자 번들에 들어갑니다. 본보기: `examples/demo-site/frontend/src/features/example-post/admin/index.ts`.

## `admin/api.ts`

- 주소를 상수와 함수로 한곳에 둡니다: 화면의 경로(`NOTICES_PATH`, `noticePath(id)`, `noticePreviewPath(id)`)와 API의 주소(`NOTICES_URL`, `noticeUrl(id)`, `noticePreviewUrl(id)`). 목록 API의 주소는 코어의 `listUrl(base, { page, q })`로 만듭니다.
- 호출은 `createNoticeApi(client: ApiClient)`가 돌려주는 객체에 모으고, 화면은 `useAuth().client`로 만든 것을 씁니다(`useNoticeApi()`). 이 클라이언트가 CSRF, 재인증, 세션 종료를 처리합니다. `fetch`를 직접 부르지 않습니다.
- 요청과 응답의 타입은 `../types.ts`의 별칭입니다. 손으로 다시 적지 않습니다(`checks.md` "API 타입").
- 쿼리 키는 `apiKey(주소)`로 만듭니다. 키와 호출이 같은 주소를 씁니다.

## 목록 (게시물형)

본보기: `ExamplePostAdminListPage.tsx`.

| 할 일                   | 쓰는 것                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| ----------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 검색어와 쪽, 행 수      | `useListParams()`가 주소의 `?q=`·`?page=`·`?size=`(한 쪽의 행 수 20/50/100, 기본 20)에 둡니다(뒤로 가기와 편집에서 돌아오기에 같은 목록이 보입니다). 조회 주소에 `size`를 함께 넘깁니다(`{ page: list.page, size: list.size, q: list.q }`). 필터가 함께 있으면 검색어 칸도 필터와 한 폼에 둡니다(아래 "필터 줄"). 필터 없이 검색어만 받는 목록에는 `ListSearchForm`을 씁니다                                                                                                                                                                                                   |
| 조회                    | `useQuery({ queryKey: apiKey(noticesUrl(query)), queryFn: ({ signal }) => api.list(query, { signal }), placeholderData: (previous) => previous })`. 쪽을 넘기는 동안 앞 쪽을 그대로 둡니다                                                                                                                                                                                                                                                                                                                                                                                     |
| 표                      | `DataTable`: `caption`(표 제목)과 `summary`(건수 요약)를 주고, 제목 열에 `rowHeader: true`, 줄의 동작은 `rowActions`(`MenuAction[]`), 쪽과 행 수는 `pagination={paginationOf(list, data)}`(쪽 이동과 행 수 선택을 필요할 때만 그립니다)                                                                                                                                                                                                                                                                                                                                        |
| 표 열의 줄바꿈          | 날짜·시각·IP·상태·종류·사람 이름 열은 `nowrap: true`(줄을 바꾸지 않습니다), 건수 열은 `align: 'end'`, 상태 배지 하나뿐인 열은 `align: 'center'`. 제목·내용처럼 긴 글의 열에는 주지 않습니다. 표 칸은 한국어 낱말 가운데에서 줄을 나누지 않고 띄어쓰기 없는 긴 값만 칸 끝에서 나눕니다(`DataTable`이 합니다). 본보기의 상태·언어·수정 시각 열                                                                                                                                                                                                                                   |
| 필터 줄                 | 필터(종류·상태 등)와 검색어는 `AdminForm role="search"` 안의 `FilterBar`에 칸(`SelectField`·`TextField`)을 그대로 넣어 [적용] 하나로 함께 바꾸고(제출 버튼을 둘로 나누지 않습니다), [적용] 버튼·체크박스는 `FilterBarControls`로 감쌉니다. 칸을 다른 상자로 감싸지 않습니다(설명 글이 있는 칸과 없는 칸의 입력칸·버튼 높이를 맞춥니다). 적용할 때 `keepSize`로 고른 행 수를 남깁니다                                                                                                                                                                                           |
| 검색 조건 영역          | `AdminForm role="search"`와 `ListSearchForm`은 제목과 테두리가 있는 상자를 스스로 그립니다. 제목은 `aria-label`의 글이고 없으면 "검색 조건"입니다. 검색 조건이 아닌 칸을 같은 상자에 두어야 하면 `SearchPanel`로 묶습니다                                                                                                                                                                                                                                                                                                                                                      |
| 여러 줄을 골라 처리하기 | `DataTable`에 `selection`과 `bulkActions`(처리마다 `Button` 하나, 삭제는 `variant="danger"`)를 주고, `bulkText`로 무엇을 고르는지 적습니다("댓글 3개 선택함"). 처리 줄은 표에 붙어 보이고, 고른 줄이 없으면 안내 글이 보입니다. 검색 조건의 `FilterBar`로 만들지 않고, 처리를 선택 칸에서 고른 뒤 [실행]을 누르게 하지 않습니다. 권한이 없거나 고른 줄 어느 것에도 할 수 없는 처리는 그리지 않고, 일부에만 할 수 있으면 누르기 전 확인이나 결과에 그 수를 적습니다. 처리한 뒤에는 선택을 비우고 `focusList()`를 부릅니다                                                       |
| 언어 열과 언어 필터     | 언어가 있는 글이면 `useListLocales()`(`@isaacwell/kasl/admin`)로 붙입니다. `shown`이 참일 때만(사이트 언어가 둘 이상이거나 꺼진 언어의 글이 있을 때) 언어 열(`label(locale)`로 언어 이름을 글자로)과 필터 줄의 `LocaleFilterField`를 그립니다. 필터 값은 `useFilterDraft`로 [적용] 때 주소의 `?locale=`에 옮기고(`setLocaleFilter`), 조회 주소에 `locale`을 넘깁니다(비면 모든 언어). 제목 칸에는 글의 언어로 `lang`을 붙입니다. 백엔드는 `@RequestParam(name = KaslLocales.LOCALE_PARAMETER, required = false)`를 `KaslLocales.filterTag(…)`로 읽어 거릅니다(`post.md` "API") |
| 공개 상태 열            | `PublishStatusCell`(상태를 글자로 보입니다)                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 권한에 따른 버튼        | `useCan('notice:CREATE')`, `useCan('notice:DELETE')`. 버튼을 감추는 데만 씁니다. 판단은 서버가 합니다                                                                                                                                                                                                                                                                                                                                                                                                                                                                          |
| 휴지통으로              | `MoveToTrashDialog`로 묻고 `api.remove(id)` → 목록 쿼리 무효화(`queryClient.invalidateQueries({ queryKey: [NOTICES_URL] })`) → `notify(…)`. 실패는 `useShowFailure()`의 `showFailure(error)`로 보입니다(아래 "처리하지 못했을 때")                                                                                                                                                                                                                                                                                                                                             |
| 초점                    | 줄이 사라져 누른 버튼이 없어지면 표 제목으로 옮깁니다: `const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID)`를 두고 `DataTable captionRef={captionRef}`(순서 목록은 `ReorderList listRef`), 목록을 다시 불러온 뒤 대화상자를 닫는 자리에서 `focusList()`. 마지막 줄이 사라져 빈 상태가 보이면 본문으로 갑니다. 마지막 쪽이 비면 앞 쪽으로 갑니다                                                                                                                                                                                        |
| 불러오는 중·실패        | `LoadingState`, `ErrorState onRetry`                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                           |

정렬 목록형의 목록은 쪽을 나누지 않고 `ReorderList`와 `useReorderSave({ items, getId, save: api.reorder, onSettled })`를 씁니다: 옮기는 즉시 저장하고, 끝나면 서버의 순서로 맞춥니다. `UPDATE` 권한이 없으면 옮기는 버튼 없이 같은 목록만 보입니다(본보기: `ExampleOrderedAdminListPage.tsx`).

## 편집

본보기: `ExamplePostAdminEditPage.tsx`. 화면은 "읽는 부분"과 "폼"으로 나뉩니다. 글을 불러온 뒤에 폼을 그리고, 폼은 `key`로 새로 만듭니다.

### 글을 읽는 방식

```tsx
const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
const editKey = (id: number) => [...apiKey(noticeUrl(id)), "edit"] as const;
```

편집 화면은 열 때마다 새로 받고, 편집하는 동안에는 뒤에서 다시 받지 않습니다. 뒤에서 다시 받으면 화면이 읽은 `version`이 사용자 모르게 최신으로 바뀌어 다른 사람의 수정을 덮어씁니다. 그래서 쿼리 키도 편집 화면만의 것을 씁니다.

### 폼

| 할 일                                | 쓰는 것                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                             |
| ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 폼의 레이아웃                        | `AdminForm onSubmit={form.handleSubmit}`. 맨 `<form>`을 쓰지 않습니다(아래 "자주 틀리는 점")                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 상태와 검증                          | `useForm<Values>({ initialValues, validate, onSubmit })`, 칸은 `form.field('title')`의 `value`·`onChange`·`error`·`inputRef`. **`Values`의 키를 요청의 필드 이름과 같게** 둡니다: 서버가 돌려준 칸 오류(`errors[].field`)가 그 칸에 붙습니다                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 빠진 칸                              | 제출하면 지금 보이는 필수 칸을 **모두** 검사해 칸마다 이유를 보이고, 초점은 화면에서 맨 앞의 오류 칸으로 옮깁니다(`validate`가 오류를 모아 돌려주면 `useForm`이 합니다). 칸마다 `return`으로 멈추지 않습니다. 앞 칸의 답에 따라 나타나는 칸은 보일 때만 검사합니다. 대화상자의 폼도 같습니다                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| 입력 칸                              | `TextField`, `TextAreaField`, `SelectField`. 다른 언어의 글을 쓰는 칸에는 `lang`을 줍니다. 글자 수 제한은 `maxLength`로 주면 칸 아래에 "37/200"이 보이고, 넘친 글을 자르지 않고 오류로 알리며 그 폼의 제출을 막습니다(폼에서 따로 길이를 검사하지 않아도 됩니다). 한도는 서버의 한도(`@Size`, `String.length()`)와 같은 값을 줍니다. 형식이 정해진 짧은 값(색, 시각, IP 등)은 `characterCount={false}`로 끕니다                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
| 수 입력란                            | 사람 수·건수·금액·기간은 `NumberField unit="…" maxDigits={…}`. 숫자만 받고 천 단위 쉼표를 넣으며, 값은 쉼표 없는 숫자 글입니다(빈칸은 `''`). 요청에는 `Number(값)`을 싣습니다. `TextField type="number"`나 `inputMode="numeric"`은 ESLint가 막습니다([components.md](components.md) "수 입력란")                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                    |
| 도움말                               | `help`는 칸 아래에 늘 보입니다(필수 안내, 형식, 한도). 글을 짓는 칸에는 무엇을 입력하는지와 예를 적고, 이메일이나 공개 화면으로 나가는 글이면 그 사실도 적습니다. 사유 칸은 공용 도움말에 화면의 예를 붙입니다(`ReasonDialog`의 `reasonExample`, 직접 그린 칸은 `useReasonHelp()`). 길거나 가끔만 필요한 설명은 `moreHelp`로 줍니다: 라벨 옆 (?) 버튼을 누르면 라벨 줄 바로 아래, 칸 앞에 펼쳐집니다. 도움말이 법에서 온 요구("~해야 합니다")를 말하면 `basis={{ law, article, summary, href }}`로 도움말 끝에 "관련 법령" 버튼을 두고 누르면 그 줄 바로 아래에 펼칩니다(국가법령정보센터 주소, 원문으로 확인한 조항만). 툴팁은 쓰지 않습니다                                                                                                                                                                                                                       |
| 본문                                 | `BodyField`에 `handleRef`(`useRef<BodyFieldHandle>`), `initialValue={post?.body}`, `error={failure.bodyError}`. 저장할 때 `body.current?.read()`로 요청 값을 읽습니다: `null`이면 본문 칸이 이유를 보이고 초점을 옮긴 것이므로 저장을 그만둡니다. 본문이 필수면 `useForm`에 `checkBody: () => body.current?.check() ?? true`를 줍니다: 다른 칸의 오류가 있을 때 본문의 이유도 함께 보이고, 화면 낭독기에 알리는 오류 수에 본문도 셉니다(초점은 옮기지 않습니다, 빠진 칸을 한 번에 알리기). 제목 칸이 있는 화면은 `draftTitle={title.value}`와 `onRestoreTitle={title.onChange}`를 함께 줍니다: 로그인이 끝난 뒤 다시 들어와 [복구]를 누르면 본문과 함께 제목도 돌아옵니다. 주지 않으면 제목은 복구되지 않습니다                                                                                                                                                     |
| 첨부 문서                            | `AttachmentsField`. 폼의 값은 `toAttachments(post.attachments)`로 만들고 요청에는 `toAttachmentFileIds(값)`을 싣습니다                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                              |
| 태그                                 | `TagsField`(KASL `Combobox`로 그 종류·언어에 쓰인 태그를 제안). 폼의 값은 `post.tags`, 요청의 `tags`. `type`은 콘텐츠 종류 이름, `locale`은 글의 언어 (`post.md` "태그")                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| 이미지 자리 (대표 이미지, 인물 사진) | `ImageSlotField slot="<슬롯 이름>"`. 값은 `ImageFieldValue`: 새 항목은 `EMPTY_IMAGE_FIELD`, 편집은 `loadImageFieldValue(useFileApi(), item.image, 480, signal)`로 미리보기 주소까지 받습니다. 검증은 `imageFieldProblem(값)`, 요청에는 `toImageRequest(값)`. `useForm`의 `inputRef`를 함께 주면 오류가 난 칸으로 초점이 갑니다. 관리자가 "이미지에 글자나 도표가 있음"을 체크하면 "이미지 내용을 글로 입력"이 필수가 됩니다: 기능마다 따로 묻는 칸을 만들지 않습니다. 슬롯 이름은 `src/generated/build-settings.ts`의 `imageSlots`에 있는 것입니다. 본보기: `ExampleOrderedAdminEditPage.tsx`                                                                                                                                                                                                                                                                       |
| 날짜·시각                            | 날짜만이면 `TextField type="date" width="sm"`(값 `YYYY-MM-DD`, 서버는 `LocalDate`·열 `date`). 시각까지면 날짜 칸과 시각 칸의 짝을 씁니다(서버는 `Instant`·열 `timestamptz`): 값 하나로 다루면 `DateTimeField`(값 `YYYY-MM-DDTHH:MM`, 순간과의 변환은 `kstLocal`·`kstLocalInstant`. 이름 있는 묶음, 빈 칸 짚기, 지난 일을 적는 칸의 [지금] 버튼 `nowButton`), 칸마다 값과 오류를 따로 두면 `DateTimePair`. `type="datetime-local"`은 시각만 고르고 닫으면 날짜가 빈 채로 남아 ESLint가 막습니다. 짝을 쓸 때 요청에는 `kstToInstant(날짜, 시각)`(틀린 날짜면 `null`이라 `validate`에서 오류로), 편집의 처음 값은 `instantToKst(시각)`의 `date`·`time`을 씁니다(`@isaacwell/kasl/admin`). 입력은 브라우저의 시간대와 관계없이 한국 시간입니다. 끝이 시작보다 앞서지 않는지는 화면과 서버가 함께 봅니다. 보이는 쪽은 [public-screen.md](public-screen.md) "날짜와 시각" |
| 배치                                 | 긴 폼은 `FormSection title="…"`(구역 제목 h2)으로 나눕니다. 날짜·시각, 시작과 끝처럼 짧은 칸의 짝은 `FieldRow`로 한 줄에 놓고, 칸에는 `width`를 줍니다: `sm`(날짜·시각·숫자), `md`(선택 칸·이름·전화·이메일), `lg`(주소), 기본 `full`(여러 줄 입력, 편집기가 없는 화면의 제목), `wide`(본문 편집기 위의 제목). 폭을 px나 클래스로 직접 적지 않습니다. 도움말이 긴 단독 칸에는 폭을 주지 않습니다(도움말도 그 폭 안에 놓입니다). 라디오 묶음·체크박스는 한 줄에 넣지 않습니다                                                                                                                                                                                                                                                                                                                                                                                        |
| 글 편집 화면의 두 단                 | 공개 상태가 있는 기능은 `AdminForm wide` 안에 `EditLayout main={…} aside={…} footer={<SaveBar …/>}`를 둡니다. `main`은 맨 위에 글을 올릴 곳과 언어(게시판·분류, 새 글의 언어. 둘 이상이면 `FieldRow`), 그 아래 제목·본문·첨부, `aside`("게시 설정")는 `PublishPanel headingLevel={3} framed={false}`, 고정·태그 같은 게시 칸, `PostCommentStatusSlot type id`(댓글 모듈이 없거나 권한이 없으면 비어 있습니다). 폼 위에는 요약 줄 `EditSummary status scheduledAt language savedAt`. 관리자 본문 영역이 64rem 이상이면 두 단, 좁으면 게시 설정이 본문 아래로 옵니다. 본문 편집기는 한 단 화면에서도 남은 너비를 저절로 모두 쓰므로 폭을 따로 주지 않습니다. 편집기 위의 제목 칸에만 `width="wide"`를 줍니다(나머지 칸은 48rem까지). 본보기: `ExamplePostAdminEditPage.tsx`                                                                                           |
| 저장 버튼                            | `SaveBar saving canSave cancelTo status`. 둘째 버튼의 글은 부품이 정합니다: 기본 "목록으로", 목록이 없는 단일 페이지는 `back="dashboard"`("대시보드로"). 저장한 뒤에도 남는 버튼이라 "취소"로 쓰지 않습니다. 미리보기 링크와 [휴지통으로]는 `SaveBar`의 자식으로 둡니다. `status`는 `useActionStatus()`의 `state`입니다: 입력이 바뀌면 `markDirty()`, 저장을 시작하면 `start()`, 성공하면 `succeed()`. 저장하지 못한 이유는 같은 상태 줄을 받은 `useSaveFailure({ status, … })`가 보입니다. `useSaveFailure` 없이 저장하면 `status.fail(error)`를 부릅니다                                                                                                                                                                                                                                                                                                          |
| 알림                                 | 같은 화면에 머무는 저장의 성공은 `SaveBar`(또는 `ActionStatus`)의 상태 줄만 알립니다: "〈시각〉에 저장했습니다"가 버튼 아래에 남습니다. 저장이 아닌 처리(상태 변경, 정지 등)도 누른 버튼이 그 자리에 남으면 그 버튼 바로 아래에 `<ActionStatus state={status.state} />`를 두고 `status.start("처리 중…")`과 `status.finish("김회원 님의 이용을 정지했습니다.")`를 부릅니다(문장 뒤에 끝난 시각이 붙습니다). 구역이 여럿이면 구역마다 하나씩 둡니다. 삭제처럼 화면 구성이 바뀌는 동작(버튼이나 행이 사라짐)의 성공과 다른 화면으로 가면서 알릴 때(`{ keepOnNavigate: true }`)는 `useNotify()`. 실패는 `useNotify()`로 알리지 않습니다(아래 "처리하지 못했을 때")                                                                                                                                                                                                     |

### 저장 실패와 409

`useSaveFailure<Values>({ status, body, fields })`의 `failure.run(async () => { … })` 안에서 저장합니다. 실패는 이것이 가릅니다.

| 응답                                            | 화면                                                                                                                                                                                |
| ----------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 400 `validation`, 칸 오류                       | 칸 옆의 글자, 첫 오류 칸으로 초점                                                                                                                                                   |
| 400 `validation`, `<본문>.html`·`<본문>.images` | 본문 칸 아래의 오류(`failure.bodyError`)                                                                                                                                            |
| 409 `description-required`                      | 본문 칸 아래에 "설명이 필요한 이미지 N개"(`imageCount`)와 그 이미지로 가기                                                                                                          |
| 409 `conflict`                                  | `failure.conflict`가 참: `<ConflictNotice reason={failure.conflictReason} onReload={…} />`로 서버가 말한 이유와 [최신 내용 다시 불러오기]를 안내합니다. 입력한 내용은 그대로 둡니다 |
| 그 밖                                           | 저장 버튼 아래 상태 줄의 "저장하지 못했습니다: 〈이유〉"                                                                                                                            |

칸이나 안내 상자가 이유를 알리는 실패에도 상태 줄에 "저장하지 못했습니다"가 보입니다. 본문을 읽지 못해(`body.current.read()`가 `null`) 저장을 그만둘 때는 `status.failAtField()`를 부릅니다.

- 수정 요청에는 화면이 읽은 `version`을 싣습니다. 저장에 성공하면 응답을 `queryClient.setQueryData(editKey(id), saved)`로 화면의 글로 삼습니다(새 `version`이 여기서 옵니다).
- [최신 내용 다시 불러오기]는 `const reloadLatest = useReloadLatest()`의 `reloadLatest(post, () => { /* 폼의 key를 바꾼다 */ })`로 합니다. 최신 내용을 받은 뒤에만 폼을 새로 만들고 초점을 본문으로 옮깁니다. 받지 못하면 폼을 그대로 두고 이유를 알립니다. `refetch()`는 실패해도 던지지 않으므로 직접 부르고 폼을 새로 만들면 입력한 내용을 잃습니다.
- 저장하면 폼을 새로 채우려고 버전을 바로 폼의 `key`로 쓰지 않습니다. 같은 화면의 다른 처리, 409 뒤의 다시 받기, 창으로 돌아올 때의 다시 받기가 모두 쓰던 글을 지웁니다. 아래 "저장 버튼이 여럿인 상세 화면"처럼 `useHeldForms`를 씁니다.
- 입력란이 있는 화면은 조회의 `isError`만 보고 화면을 바꾸지 않습니다. `isLoadFailed(post)`(`@isaacwell/kasl/api`)일 때만 `ErrorState`로 바꿉니다: 받은 내용이 없거나, 글이 없어졌거나 열람 권한이 없다고 서버가 답했을 때입니다. 창으로 돌아올 때 뒤에서 다시 받다가 실패해도 `isError`가 되므로, 그것만 보면 쓰던 글이 사라집니다.
- `description-required`와 `conflict`는 다른 일입니다. 앞의 것에 "다시 불러오기"를 안내하지 않습니다.

### 저장 버튼이 여럿인 상세 화면

한 화면에서 답변, 상태, 메모를 따로 저장하면 하나를 처리할 때마다 버전이 올라갑니다. `useHeldForms`가 고치는 동안 폼의 바탕(내용과 버전)을 붙들어, 쓰던 다른 폼이 사라지지 않고 다른 관리자가 바꾼 것을 모르고 덮어쓰지도 않습니다.

```tsx
const forms = useHeldForms(row, (each) => each.version);
const memo = forms.form("memo");
return (
  <>
    {forms.stale && (
      <ConflictNotice
        onReload={() => {
          reloadLatest(query, forms.discard);
        }}
      />
    )}
    <MemoForm
      key={memo.key}
      row={memo.data}
      onEdit={memo.edit}
      onSaved={(next) => {
        forms.done(memo.data, next, "memo");
        queryClient.setQueryData(key, next);
      }}
    />
  </>
);
```

- 저장할 때 보낼 버전은 조회의 값이 아니라 `form.data`에서 읽습니다. 조회의 값은 뒤에서 새로 받은 다른 관리자의 버전일 수 있습니다.
- 칸을 고치면 `form.edit()`를 부릅니다. `AdminForm`을 쓰면 `onEdit={form.edit}` 하나로 됩니다. 폼을 보일지 정하는 조건도 `form.data`로 계산합니다. 조회의 값으로 정하면 다른 관리자가 처리를 끝냈을 때 쓰던 글과 함께 폼이 사라집니다.
- `forms.done(처리 전, 처리 뒤, 저장한 폼)`은 새 내용을 조회에 넣기 전에 부릅니다. 쓰던 다른 폼은 글을 남긴 채 새 버전을 이어받고, 저장한 폼만 새 값으로 다시 채웁니다. 폼의 저장이 아닌 처리(링크 발급 등)면 세 번째 인자를 뺍니다.
- 409를 받으면 `const kept = (await forms.conflict(() => query.refetch())) === 'kept';` 뒤에 `showFailure(error, { reloaded: true, kept })`를 부릅니다. 쓰던 글을 남겼는지, 최신 내용으로 바꿨는지를 사실대로 안내합니다.
- 폼을 컴포넌트로 나누지 않고 화면이 값을 가지면 `useHeldDraft(form, 최신 값)`의 `values`와 `change`를 씁니다. 고치지 않은 칸에는 늘 최신 값이 보입니다.
- 상세 컴포넌트에는 기록의 번호를 `key`로 줍니다(`key={row.id}`).

### 처리하지 못했을 때

실패의 이유는 누른 버튼 가까이에 보입니다. 초점은 버튼에 두고, 화면은 상태 줄이 창 아래로 벗어나 있을 때만 그 줄이 보일 만큼 내려갑니다. 저절로 사라지지 않습니다.

| 자리                                   | 쓰는 것                                                                                                                                                                                                      |
| -------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 버튼 아래에 상태 줄이 있음             | `status.fail(error)`: "저장하지 못했습니다: 〈이유〉"를 보이고 한 번 읽습니다. 저장이 아닌 동작은 `status.fail(error, { as: 'action' })`("처리하지 못했습니다: …")                                           |
| 입력 칸이 틀림                         | 칸에 오류를 잇고 초점을 옮긴 뒤 `status.failAtField()`. 상태 줄은 이유를 되풀이해 읽지 않습니다                                                                                                              |
| 상태 줄이 없음(목록 행의 삭제·처리 등) | `const showFailure = useShowFailure()`의 `showFailure(error)`: 오류 대화상자로 보이고, 닫으면 초점이 누른 버튼으로 돌아갑니다                                                                                |
| 확인·사유 대화상자 안에서 처리         | 같은 `showFailure(error)`. 열려 있는 대화상자(`AdminDialog`, `ConfirmDialog`, `ReasonDialog`, `MoveToTrashDialog`) 안에 보입니다. 성공했을 때만 대화상자를 닫으면 사용자가 이유를 보고 다시 누를 수 있습니다 |

- 오류 객체를 그대로 넘깁니다. 이유의 글(권한 없음, 재인증 취소, 연결 실패, 서버가 말한 이유)은 KASL이 고르고, 세션이 끝난 오류는 "로그아웃되었습니다" 창에 맡깁니다. 화면이 정한 글도 넘길 수 있습니다(`showFailure(t('site.notice.locked'))`).
- 409를 받고 목록이나 폼을 이미 다시 불러왔으면 불러온 뒤에 `{ reloaded: true }`를 붙여 부릅니다. 쓰던 폼을 남겼으면 `{ reloaded: true, kept: true }`입니다: "다시 불러왔습니다" 대신 [최신 내용 다시 불러오기]를 누르라고 안내합니다.
- `useNotify()`는 `danger`·`warning`을 `keepOnNavigate: true`와 함께일 때만 받습니다(아니면 타입 오류). 본문 위의 알림은 긴 화면의 아래에서 버튼을 누른 사람에게 보이지 않기 때문입니다.

### 확인과 대화상자

되돌릴 수 없거나 밖으로 나가는 일(삭제, 통지·메일 발송, 계정 정지)만 실행 전에 확인 대화상자로 한 번 더 묻습니다. 모든 저장에 확인을 붙이면 읽지 않고 누르게 됩니다. 대화상자를 직접 조립하지 않고 `@isaacwell/kasl/admin`의 부품을 씁니다.

| 하려는 것                                             | 쓰는 것                                                                                                                                                                                                                                                                                                               |
| ----------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 되돌릴 수 없는 일의 마지막 확인                       | `ConfirmDialog`. 되돌릴 수 없으면 `danger`를 붙입니다                                                                                                                                                                                                                                                                 |
| 확인하면서 사유를 받아야 하는 일(권한 변경, 다운로드) | `ReasonDialog`                                                                                                                                                                                                                                                                                                        |
| 목록의 행이나 떨어진 버튼에서 여는 짧은 입력          | `AdminDialog`와 그 안의 폼. 입력한 내용이 있으면 닫기 전에 묻도록 `useCloseGuard(busy, onClose)`의 값을 `closeGuard`에 주고, `onClose`와 [취소]에는 그 값의 `close`를 줍니다. 입력란이 있는데 빠지면 린트(`kasl/dialog-close-guard`)가 실패합니다. 대화상자는 열려 있는 동안만 그립니다(`{open && <EditDialog … />}`) |
| 원문이나 기록을 보며 적는 폼                          | 대화상자로 만들지 않습니다. 그 자리에 펼친다면 열 때 첫 칸으로, 닫을 때 연 버튼으로 초점을 옮깁니다. [취소]나 다른 폼으로 바꾸는 버튼은 `useCloseGuard`의 `close`를 부르고 `CloseGuardConfirm`을 함께 그려, 입력한 내용이 있으면 먼저 묻습니다(`AdminForm`의 `onEdit`에 `edited`를 줍니다)                            |

찾아서 고르기, 목록 화면의 등록 폼, 탭으로 나눌 화면의 기준은 [components.md](components.md) "대화상자, 별도 화면, 탭 가운데 고르기"에 있습니다.

- `ConfirmDialog`의 `title`과 `confirmLabel`에는 "확인"이 아니라 동작 이름("영구 삭제")을 씁니다. `description`에는 무엇이 어떻게 되는지 한두 문장으로 적습니다. 대화상자가 열릴 때 통째로 읽히기 때문입니다.
- 보낼 메일의 글이나 비교표처럼 살펴볼 긴 내용은 `description`이 아니라 `children`에 둡니다. `children`에는 입력란을 넣지 않습니다. 입력은 대화상자를 열기 전의 폼에서 받거나 `ReasonDialog`·`AdminDialog`로 받습니다.
- 처음 초점은 [취소]에 있습니다. 처리하는 동안 `busy`를 주면 다시 누르거나 닫을 수 없습니다.
- 처리가 거절되면 대화상자를 열어 둔 채 `showFailure(error)`를 부릅니다. 이유가 그 대화상자 안에 보입니다(위 표).
- 거절된 까닭이 대화상자 밖의 입력란이면 대화상자를 닫고, 그 칸에 오류를 잇고 초점을 옮깁니다. 배경은 대화상자가 닫힌 뒤에 초점을 받을 수 있으므로 `useFocusAfterRender()`로 옮깁니다.
- 요청을 보내기 전에 대화상자를 닫지 않습니다. 성공한 뒤에 닫습니다. 먼저 닫으면 거절됐을 때 입력한 사유가 사라집니다. 최신 내용을 다시 불러와 대화상자가 낡았을 때만 닫고 나서 이유를 알립니다.
- 끝나면 대화상자를 닫고, 누른 버튼이 사라졌으면 아래 표의 자리로 초점을 옮깁니다. 버튼이 남아 있으면 초점은 저절로 그 버튼으로 돌아갑니다. 표의 훅은 모두 `@isaacwell/kasl/admin`에 있고, 초점을 잃었을 때만 옮깁니다.

| 사라지는 까닭                                               | 초점이 갈 곳                                                     | 쓰는 것                                                                                              |
| ----------------------------------------------------------- | ---------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| 삭제·복구로 목록의 행이 사라짐                              | 목록 제목, 빈 목록이면 본문                                      | `useRemovedRowFocus`와 `DataTable captionRef`·`ReorderList listRef`                                  |
| 저장하면 폼을 새로 만들어 채움(`useHeldForms`의 `form.key`) | 새 화면의 같은 이름의 버튼, 없으면 그 구역의 제목                | `useRemountFocus(version, ADMIN_MAIN_ID)`의 ref를 `key`가 붙은 요소의 바깥에 답니다                  |
| 저장 전에 폼 안의 항목을 뺌                                 | 다음 항목, 없으면 앞 항목, 그것도 없으면 [추가] 버튼이나 찾는 칸 | `useRemovedItemFocus()`의 `listRef`·`fallbackRef`·`focusNext(index)`                                 |
| 처리한 결과가 다른 구역에 보임                              | 그 구역의 제목                                                   | `useHeadingFocus()`                                                                                  |
| 화면의 구성이 바뀌어 가까운 자리가 없음                     | 화면 제목(`main h1`)                                             | `useFocusAfterRender()`. 제목처럼 스스로 초점을 받지 못하는 요소에는 `tabIndex={-1}`을 저절로 줍니다 |

### 이탈 경고

편집 화면은 `const leave = useLeaveGuard(dirty)`와 화면 끝의 `{leave.dialog}`를 씁니다. 칸을 고치면 `dirty`를 켜고 저장하면 끕니다. 저장하고 다른 화면으로 갈 때는 `leave.allowNext()`를 부른 뒤 `navigate`합니다. 창을 닫거나 새로 고칠 때는 브라우저의 확인이 뜨고, 화면 안의 이동은 확인 대화상자로 묻습니다.

사유나 회신처럼 긴 글을 받는 처리 폼은 `AdminForm`에 맡깁니다. 입력하면 켜지고 `guard.saved()`를 부르면 꺼집니다. 여러 줄 글 칸(`TextAreaField`)이 바로 든 `AdminForm`에 확인이 없으면 린트(`kasl/form-leave-guard`)가 실패합니다. 다른 방법으로 글이 남는 폼이면 이유를 적고 그 줄만 끕니다. 린트는 다른 부품이 그리는 칸과 한 줄 칸이 여럿인 폼은 보지 못하므로, 값이 여럿인 폼에도 직접 붙입니다. 검색·필터와 선택 하나뿐인 폼에는 붙이지 않습니다.

```tsx
const guard = useFormGuard();
const submit = () =>
  run(async () => {
    await api.save(values);
    guard.saved(); // 다른 화면으로 가거나 칸을 비우기 전에
    await navigate(LIST_PATH);
  });
return (
  <AdminForm guardLeave={guard} onSubmit={submit}>
    …
  </AdminForm>
);
```

탭으로 나눈 화면처럼 따로 저장하는 폼이 여럿이면 화면을 `LeaveGuardScope`로 감싸고, 폼마다 저장하지 않은 입력이 있는지만 알립니다. 나가기 확인은 한 화면에 하나만 동작하므로 이 안에서는 `useLeaveGuard`와 `guardLeave`를 쓰지 않습니다. 탭을 옮길 때는 묻지 않습니다. 확인용 현재 비밀번호처럼 다시 입력하면 되는 칸은 세지 않습니다(`useForm`의 `confirmOnly`): 브라우저가 저절로 채우면 입력하지 않았는데도 묻게 됩니다.

```tsx
<LeaveGuardScope>
  <AdminTabs … />
</LeaveGuardScope>;

// 안의 폼: 저장된 값과 비교합니다. 되돌리거나 저장하면 묻지 않습니다
useUnsavedInput(name !== saved.name);
// 저장하고 다른 화면으로 갈 때만: const allowLeave = useAllowLeave(); allowLeave(); await navigate(LIST_PATH);
```

`guard.saved()`는 저장에 성공한 자리에서만 부릅니다. 입력 오류, 서버의 거절, 확인 대화상자의 [취소] 뒤에는 저장된 것이 없으므로 계속 물어야 합니다.

### 공개 상태

편집 화면의 게시 설정 단(`EditLayout`의 `aside`)에 `PublishPanel`을 둡니다(새 글에는 두지 않습니다: 새 글은 임시 저장 상태로 저장된 뒤 편집 화면에서 공개합니다).

```tsx
<PublishPanel
  value={post}
  canUpdate={canSave}
  dirty={dirty}
  headingLevel={3}
  framed={false}
  onChange={async (request) => {
    accept(await api.changeStatus(post.id, request));
  }}
  onGoToImages={() => body.current?.goToImageNeedingDescription()}
  onReload={onReload}
  publicHref={publicContentPath(
    examplePostPublicPath(post.id),
    post.locale,
    siteConfig.i18n.defaultLocale,
  )}
/>
```

- `publicHref`(꼭 줍니다): 공개 화면의 주소. 공개 상태이면 게시 설정에 [공개 화면에서 보기](새 창)가 생기고 "공개했습니다" 알림에도 붙습니다. 공개 화면이 없는 종류는 `null`. 목록의 행 메뉴에는 공개한 글에만 `{ id: 'public', label: kaslT('kasl.content.publish.viewPublic.newWindow'), onSelect: () => openPublicPage(locales.publicPath(<공개 주소>, post.locale)) }`를 둡니다(본보기: `ExamplePostAdminListPage.tsx`)

- 요청은 `PublishStatusRequest`(`status`, `publishAt`, `version`)이고 서버의 `POST /api/admin/<기능>/{id}/status`로 갑니다.
- 공개 거부(409 `description-required`), 예약 시각 오류, 버전 충돌(409 `conflict`)의 안내는 `PublishPanel`이 합니다.
- **[저장하고 공개]**: 임시 글과 새 글에서 수정 권한이 있으면 `SaveBar`에 `onChoosePublish={publishAfter.choose}`를 줍니다(`const publishAfter = usePublishAfterSave(status)`). 저장(`onSubmit`)의 처음에 `const publish = publishAfter.take()`로 누른 버튼을 읽고, 저장이 성공한 뒤 `publish`면 `publishAfter.publish(() => api.changeStatus(id, { status: 'PUBLISHED', version: saved.version }))`로 공개합니다. 공개가 실패하면 이것이 "저장했지만 공개하지 못했습니다"와 이유를 상태 줄에 보이고 거짓을 돌려줍니다(그 뒤에 `succeed()`로 덮지 않습니다). 성공했으면 상태 줄에 `status.succeed((time) => kaslT('kasl.content.save.savedAndPublished', { time }))`, 새 글이면 `{ keepOnNavigate: true }`로 알리고 편집 화면으로 갑니다. 칸에서 Enter는 [저장]입니다
- 공개 상태가 없는 기능(정렬 목록형, 단일 페이지형)은 저장하면 바로 공개입니다. "설명 요청" 상태의 이미지는 서버가 받지 않으므로(409) 화면의 선택지에서 뺍니다: 이미지 자리는 `ImageSlotField descriptionStates={['DESCRIBED', 'DECORATIVE']}`(본보기: `ExampleOrderedAdminEditPage.tsx`), 본문은 `BodyField imageDescriptionStates={['DESCRIBED', 'DECORATIVE']}`(본보기: `ExamplePageAdminEditPage.tsx`).

### 휴지통 연결

- 기능의 화면은 [휴지통으로]까지만 합니다(`MoveToTrashDialog` → `api.remove(id)` → 목록으로).
- 휴지통의 목록, 복구, 영구 삭제는 코어의 화면입니다. 백엔드에 `ContentType`을 등록하면 그 종류가 휴지통 화면에 나옵니다. 기능이 따로 만들 화면이 없습니다.
- slug처럼 주소에 쓰는 고유한 이름이 있는 기능은 백엔드에서 `ContentType.withSlugColumn("slug")`로 알립니다: 복구할 때 겹치면 코어의 휴지통 화면이 새 slug를 받습니다.

## 미리보기

본보기: `ExamplePostPreviewPage.tsx`.

- 라우트는 관리자 주소 아래의 `/preview/<기능>/:id`입니다. 공개 주소에는 미리보기가 없습니다.
- 데이터는 미리보기 API(`GET /api/admin/<기능>/{id}/preview`: 공개 상세와 같은 모양, 파일 주소는 서명된 임시 주소)에서 받습니다.
- 내용은 **기능의 공개 상세 부품**으로 그립니다. 공개 진입 파일(`../index.ts`)이 내보낸 것만 가져옵니다(예: `ExamplePostArticle`). 그래서 그 부품은 데이터를 스스로 부르지 않고 값으로 받습니다.
- 레이아웃은 `PreviewFrame editTo status onRefresh`입니다. "미리보기"임을 글자로 알리고 편집으로 돌아가는 링크를 둡니다.
- 라우트의 제목은 `dataTitle`로 글의 제목에서 만듭니다(화면의 조회와 같은 주소라 한 번만 부릅니다).

## 언어판이 있는 단일 페이지형

본보기: `ExamplePageAdminEditPage.tsx`. 언어판은 `AdminTabs`(`activation="manual"`)로 고르고 주소의 `?locale=`에 둡니다. 저장하지 않은 변경이 있는데 다른 언어판으로 가려 하면 `ConfirmDialog`로 먼저 묻습니다. 그 언어판을 아직 저장한 적이 없으면 응답의 `version`이 `null`이고, 그대로 실어 보냅니다.

## AI 모듈과 번역 (선택)

`kasl-ai`를 넣지 않은 사이트에서는 아래 부품이 아무것도 그리지 않습니다. 넣어 두어도 됩니다.

| 부품                                                                        | 자리                                                                                                                                                                                                                                                                                                                             |
| --------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `WritingAssistSlot body title target onApplied`                             | 편집 화면. `target={{ menu: '<메뉴 키>', id: post?.id ?? null }}`은 편집 대상입니다: 새 글(`id: null`)은 그 메뉴의 `CREATE`, 있는 글은 `UPDATE` 권한이 있어야 버튼이 나오고 서버도 같은 권한을 봅니다. 제안을 [적용]하면 `onApplied`가 불리고, 그때 저장 요청에 `aiAssist: 'WRITING'`을 싣습니다(아래 `AiAssistMark`의 `change`) |
| `ImageContext value={제목} target={편집 대상}`                              | 편집 화면의 폼을 감쌉니다. 이미지 설명 칸의 AI 대체 텍스트 제안이 글의 제목을 함께 보냅니다(같은 사진도 글에 따라 설명이 달라집니다). `target`은 `WritingAssistSlot`과 같습니다: **넘기지 않으면 제안 버튼이 없습니다**. 제안은 사이트 설정으로 이미지 전송을 켰을 때만 나오고, 누를 때마다 전송을 확인받습니다                  |
| `AiAssistBadge value={post.aiAssist}`                                       | 목록의 제목 옆                                                                                                                                                                                                                                                                                                                   |
| `AiAssistMark saved={post?.aiAssist} change onChange canSave`               | 편집 화면의 머리말 아래. 글의 AI 도움 표시를 보이고, 사람이 글을 전부 다시 썼을 때 누르는 [AI 표시 제거]를 둡니다. `change`(`'WRITING'`, `'NONE'`, `null`)는 화면이 상태로 갖고 있다가 `null`이 아니면 저장 요청의 `aiAssist`에 싣습니다. AI 번역 표시는 지울 수 없습니다. 견본: `ExamplePostAdminEditPage.tsx`                  |
| `TranslationPanel type="<콘텐츠 종류>" id={post.id} version={post.version}` | 편집 화면. 언어가 하나뿐인 사이트에서는 보이지 않습니다. `version`이 바뀌면(저장·공개) 목록을 다시 불러옵니다                                                                                                                                                                                                                    |

## 문구와 모양

- 화면에 보일 글은 기능의 문구 사전(`src/features/<기능>/messages.ts`, `src/i18n.ts`가 합칩니다)에 두고 사이트 사전으로 `useT(i18n)`의 `t('site.notice.…')`로 씁니다. 코어의 문구는 `useKaslAdminT()`(`@isaacwell/kasl/admin`: 공개 사전과 관리자 사전을 함께 읽습니다. 공개 화면의 `useKaslT()`에는 관리자 문구가 없습니다). 선택 모듈의 문구는 그 모듈의 훅(`useMemberAdminT()` 등)으로 읽습니다. 코드에 한글을 직접 쓰면 린트(`kasl/no-hardcoded-text`)가 막습니다.
- 부품은 토큰의 클래스만 씁니다. 색 값(`kasl/no-raw-color`)과 임의 값(`kasl/no-arbitrary-value`)을 직접 적지 않습니다.
- 입력 칸에 placeholder를 쓰지 않습니다(`kasl/no-placeholder`, 접근성 디자인 규칙 21). 예시나 형식 안내는 필드 부품의 `help`에 씁니다(칸의 `aria-describedby`로 연결됩니다).
- 줄마다 되풀이되는 링크와 버튼은 이름에 항목의 이름을 넣어 구분합니다(`aria-label`에 "○○ 편집").

## 자주 틀리는 점

| 틀리는 것                                                                     | 맞는 것                                                                                                                                                                                                                                          |
| ----------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 메뉴의 순서를 `nav`에 넣은 순서로 정하려 함                                   | 순서는 서버가 정합니다: 백엔드의 `AdminMenu.site(…).withOrder(n)`(작은 값이 앞, 정하지 않으면 0이고 같은 값끼리는 키의 글자 순). 프론트에서 등록한 순서는 쓰이지 않습니다                                                                        |
| 메뉴 키가 있는 `nav` 항목에 `group`을 적어 묶음을 바꾸려 함                   | 타입 오류입니다. 묶음은 백엔드의 `AdminMenu.site(…, AdminMenuGroup.X, …)`가 정하고 역할 편집 화면의 권한 표도 같은 묶음을 씁니다. `group`은 메뉴 키가 없는 화면에만 적습니다                                                                     |
| 편집 폼을 맨 `<form>`으로 만듦                                                | `AdminForm`을 씁니다. 본문 에디터의 "이미지 넣기" 같은 대화상자는 문서에서는 폼 밖(포털)에 그려지지만 그 안의 폼이 낸 `submit`은 React 트리를 따라 바깥 폼까지 올라옵니다. 넘기면 대화상자의 [넣기]가 글 전체를 저장합니다(실제로 나온 일입니다) |
| 편집 화면이 목록·미리보기와 같은 쿼리 키로 글을 읽음                          | 편집만의 키와 `staleTime: Infinity`, `gcTime: 0`. 아니면 `version`이 뒤에서 바뀌어 동시 수정 감지가 깨집니다                                                                                                                                     |
| `Values`의 키가 요청의 필드 이름과 다름                                       | 같게 둡니다. 다르면 서버의 칸 오류가 칸에 붙지 않고 상태 줄에만 나옵니다                                                                                                                                                                         |
| API 타입을 손으로 적음                                                        | `src/generated/site-api.ts`에서 가져와 `types.ts`에서 이름만 붙입니다. 손으로 쓴 타입이 실제 응답과 어긋난 일이 있었습니다                                                                                                                       |
| 최고관리자를 화면에서 따로 가름(`superAdmin`이면 모두 허용)                   | `useCan`만 씁니다. 최고관리자의 `me.permissions`에는 등록된 모든 메뉴의 모든 동작이 들어 있습니다                                                                                                                                                |
| 미리보기가 공개 화면의 내부 파일을 가져옴, 공개 화면이 `admin/` 아래를 가져옴 | 기능의 진입 파일(`index.ts`, `admin/index.ts`)이 내보낸 것만 씁니다. 공개 번들에 관리자 코드가 닿으면 린트(`kasl/no-admin-in-public`)와 빌드가 실패합니다                                                                                        |
| 관리자 주소(`/kasl-admin` 등)를 코드에 적음                                   | 적지 않습니다. 라우트와 링크는 관리자 주소 아래의 경로(`/notices`)만 씁니다. 관리자 주소는 서버가 HTML에 넣어 줍니다                                                                                                                             |
| 누른 버튼이 사라진 뒤 초점을 그대로 둠                                        | "확인과 대화상자"의 표에 있는 훅으로 옮깁니다. 초점이 문서 처음으로 떨어지면 화면 낭독기 사용자가 위치를 잃습니다                                                                                                                                |
| 저절로 사라지는 알림, 저절로 다른 화면으로 이동                               | 코어의 `useNotify`를 씁니다(닫기 버튼, 새 알림, 페이지 이동으로만 사라집니다)                                                                                                                                                                    |

## 확인

1. `./kasl build frontend`(타입, 린트, 단위 테스트, 프론트 빌드).
2. 화면마다 E2E 스모크 하나(axe 검사, 키보드 시나리오, 화면 구조 스냅샷). axe 검사는 `frontend/e2e/real/site.spec.ts`의 `ADMIN_PAGES`에 한 줄 더하면 됩니다. 본보기: `examples/demo-site/frontend/e2e/example-post.spec.ts`. 실행 방법은 `checks.md` "E2E"(사이트는 `./kasl test e2e`).
