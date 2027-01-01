# 화면 부품 목록 (WAI-ARIA APG 패턴)

아코디언, 탭, 대화상자, 콤보박스 같은 위젯은 **이 목록의 부품을 사용하고 직접 만들지 않습니다.** 키보드 조작, 초점, 화면 낭독기가 읽는 역할·상태는 코어가 한 곳에서 만들고 검증합니다. 사이트가 즉석에서 만든 위젯은 그 검증을 사이트마다 다시 해야 하고, 실제로는 누락하기 쉽습니다.

목록에 없는 패턴이 필요하면 만들지 말고 KASL에 요청합니다. KASL은 WAI-ARIA 작성 방식([APG 패턴](https://www.w3.org/WAI/ARIA/apg/patterns/)) 밖의 새 위젯은 만들지 않습니다.

## 두 단계와 진입점

| 진입점 | 담는 것 | 사용하는 경우 |
| --- | --- | --- |
| `@isaacwell/kasl/ui` | **기본 UI**: 동작 부품에 토큰으로 모양을 입힌 것. 관리자 화면과 공개 화면이 같은 부품을 사용하고, 관리자 화면은 KASL 관리자 토큰, 공개 화면은 사이트 토큰(`src/ui/tokens.css`)으로 그려집니다 | 기본. 모양은 토큰으로 변경합니다 |
| `@isaacwell/kasl/headless` | **동작 부품**: 키보드, 초점, ARIA만 있고 모양이 없습니다. 클래스는 `className`·`classNames`로 받습니다 | 사이트 디자인이 기본 UI와 크게 달라 토큰만으로 안 될 때 |
| `@isaacwell/kasl/site` | **KASL 서버에 연결된 공개 화면 도구**: 공개 앱 레이아웃과 라우트(`RouterShell`, `PageHeading`, `useApiUrl`, `useLocalePath`, `usePageTitle` 등), 사이트 설정 타입, 섞인 페이지 `DataSection`, 본문 출력본 `BodyHtml`(서버가 정화한 `RenderedHtml`만 받음), 슬롯 이미지 `Image`, `PopupZone`, `Gallery`, `PublicForm`, 웹 접근성 인증마크 `AccessibilityMark`·`AccessibilityMarkFigure`, 처리방침 화면, 세션 시계 `useSessionTimeout` | KASL 사이트의 공개 화면 |
| `@isaacwell/kasl/admin` | 관리자 화면. 범용 부품은 기본 UI를 같은 이름으로 다시 내보냅니다(`AdminForm`=`Form`, `AdminDialog`=`Dialog`, `AdminTabs`=`Tabs`, `Button` 등) | 관리자 화면 코드 |

- 공개 화면 코드는 `/admin`을 가져오지 않습니다. `/ui`는 공개 화면에서 사용해도 됩니다.
- 서버의 입력 검증 오류를 입력란별 오류로 변환하는 `fieldErrorsFromApi`는 `@isaacwell/kasl/api`에 있습니다(`useForm`의 `onSubmit`이 돌려줍니다).

### 백엔드 없이 쓰기 (진입점 계약)

`/ui`와 `/headless`는 KASL 서버 없이 다른 React 앱에서도 사용할 수 있습니다.

- **기대는 것**: `react`, `react-dom`(peer)과 패키지 안의 문구 사전(`kasl.*`, 한국어·영어)뿐입니다. KASL 서버 API, 사이트 설정, `react-router`, `@tanstack/react-query`를 가져오지 않습니다. 두 패키지는 `peerDependenciesMeta`에서 선택(optional)이라 `/ui`·`/headless`만 사용하는 앱은 설치하지 않아도 됩니다. `/site`, `/site-ui`, `/admin`, 선택 모듈(`/board`·`/member`·`/ai`), `/api`를 사용하는 앱은 둘 다 설치합니다.
- **스타일**: `/ui`는 Tailwind v4 클래스와 토큰 계약의 CSS 변수(`UI_COLOR_TOKENS`, `UI_RADIUS_TOKENS`)로 그립니다. 앱의 CSS는 `tailwindcss` 뒤에 `@isaacwell/kasl/styles/base.css`와 토큰 파일(`public-tokens.css`나 같은 변수를 정한 자기 파일)을 가져오고, `@source`로 `node_modules/@isaacwell/kasl/dist/ui`를 읽게 합니다(예시: `styleguide/public.css`). `/headless`는 클래스를 받기만 합니다.
- **문구**: 기본 문구는 `LocaleProvider`의 언어(기본 `ko`)로 선택합니다. 앱의 문구는 `createI18n`·`defineMessages`·`useT`로 같은 방식으로 사용할 수 있습니다.
- **링크**: `LinkButton`·`TextLink`·`Breadcrumb`의 `to`는 `RenderLinkProvider`가 정한 링크로 그립니다. 지정하지 않으면 보통 `<a href>`입니다. 사용하는 라우터의 링크를 지정합니다(예: `<RenderLinkProvider render={(props) => <Link {...props} />}>`). KASL의 화면 레이아웃(`RouterShell`)은 React Router의 `Link`를 지정합니다.
- **이미지**: `ResponsiveImage`는 `PublicImage` 모양의 값과 배치(`layout`: 최대 표시 너비, 비율)를 받습니다. 슬롯 이름으로 사이트 설정을 읽는 `Image`는 `/site`입니다.
- 기본 요소로 패턴을 다 지킬 수 있으면 그 요소를 사용합니다(ARIA보다 기본 요소). 그런 부품은 기본 요소를 감싸 레이블·도움말·오류 연결과 토큰 모양만 붙인 얇은 부품입니다.
- 기본 UI를 사용할 때도 문구(레이블, 항목 이름)는 사이트의 메시지 키로 넘깁니다.

## 부품 목록

목록의 부품은 모두 사용할 수 있습니다. 방식: **기본 요소** = 브라우저 요소를 감싼 얇은 부품, **직접** = APG 규칙대로 만든 동작 부품, **둘 다** = 경우에 따라 선택합니다. 국내 화면 낭독기로 사람이 확인한 부품은 아직 없습니다([KASL 프로젝트 현황](../status.md) "확인하지 못한 것"의 보조기기 확인).

| APG 패턴 | 사용할 부품 (`/ui` · `/headless`) | 방식 |
| --- | --- | --- |
| Accordion | `Accordion` · `Accordion` | 직접 (제목 + 버튼) |
| Alert | `Alert`(나타나면 읽힘), `Notice`(처음부터 있는 상자), 관리자 `useNotify`(성공, 화면을 옮긴 뒤의 결과)·`useActionStatus`(버튼 아래 상태 줄) · `announce`, `LiveRegion` | 직접 (알림 영역 하나로 `announce`, `role="alert"`를 새로 두지 않음) |
| Alert Dialog | `Dialog role="alertdialog"`, 확인 창 `ConfirmDialog`(관리자는 `@isaacwell/kasl/admin`, 공개 화면은 `@isaacwell/kasl/site-ui`), 오류 창 `useShowFailure`(관리자) · `ConfirmDialog`, `Dialog` | 직접 (처음 초점은 [취소], [취소] → 확인 순서, 처리 중에는 닫히지 않음. 공개용은 `busy`와 `error`가 필수. 사용하는 때는 [admin-screen.md](admin-screen.md) "확인과 대화상자", [public-screen.md](public-screen.md) "되돌릴 수 없는 일의 확인") |
| Breadcrumb | `Breadcrumb` · — | 기본 요소 (`nav` + `ol` + `aria-current`). 화면이 없는 상위 메뉴는 주소 없이 `label`만 지정하면 링크가 아닌 글자로 표시됩니다 |
| Button | `Button`(주·보조·위험), `IconButton`, `LinkButton`, 토글 버튼 `ToggleButton` · — | 기본 요소 (누름 상태는 `aria-pressed`, 사용할 수 없을 때는 `aria-disabled`) |
| Carousel | `Carousel`, (공개 팝업존 `PopupZoneSlot`) · `Carousel`, (`/site`의 `PopupZone`) | 직접 (정지·이전·다음 버튼, KWCAG 6.2.2) |
| Checkbox | `CheckboxField`, 일부 선택 묶음 `CheckboxGroup` · `useField` | 기본 요소 (일부 선택은 `indeterminate`) |
| Combobox | `Combobox`(자동 완성), `SelectField`(선택만 하는 입력란) · `Combobox` | 둘 다: 선택만 하는 입력란은 APG Select-Only Combobox를 직접 그립니다(`SelectField`, headless `SelectCombobox`·`useSelectCombobox`). 선택란은 입력란 모양에 콤보 상자와 같은 꺾쇠, 열린 목록은 자동 완성 목록과 같은 모양입니다. 글자를 쳐서 선택하면 직접(list autocomplete, 자동 선택 있음·없음, `aria-activedescendant`). 선택하는 것만으로 페이지를 옮기지 않습니다(KWCAG 7.2.1) |
| Dialog (Modal) | `Dialog` · `Dialog` | 직접 (초점 가둠, `inert`) |
| Disclosure | `Disclosure` · `Disclosure` | 직접 (버튼 + `aria-expanded`) |
| Feed | `Feed`([더 보기] 버튼 포함) · `Feed` | 직접 (`role="feed"`, PageUp·PageDown) |
| Grid | `Grid` · `Grid` | 직접 (셀 roving tabindex, 2차원 이동). **읽기만 하는 데이터 표는 Grid가 아니라 Table**(기본 `<table>`)을 사용합니다 |
| Landmarks | 화면 레이아웃 `DefaultLayout`(공개), `AdminLayout`(관리자) | 기본 요소 (`header`, `nav`, `main`, `footer`) |
| Link | `TextLink`, `LinkButton` · `NewWindowLink` | 기본 요소 (새 창 알림 포함, KWCAG 7.2.1) |
| Listbox | `Listbox` · `Listbox` | 직접 (단일·다중 선택, `aria-activedescendant`, type-ahead, Shift+화살표 범위 선택, 선택한 항목에 체크 표시) |
| Menu and Menubar | `Menubar`, `MenuButton`의 메뉴 · `Menubar`, `MenuButton` | 직접 (하위 메뉴, `menuitemcheckbox`·`menuitemradio`, type-ahead). **사이트 주 메뉴는 메뉴 막대가 아니라 디스클로저 내비게이션 `NavMenu`를 사용합니다**(메뉴 역할은 웹 응용 화면의 명령용입니다) |
| Menu Button | `MenuButton` · `MenuButton` | 직접 (항목 종류는 메뉴와 같습니다. 메뉴는 버튼 옆에 `position: fixed`로 놓입니다) |
| (패턴 없음) 상태 표시 | `StatusBadge` · — | 글자 + 아이콘 (색은 보조. 색조 `tone`: `neutral`·`info`·`success`·`warning`·`danger`). 누르는 것이 아닙니다 |
| Meter | `Meter` · — | 기본 요소 (`meter` + 값 글). `meter`는 화면에서만 숨기고 막대는 슬라이더 막대와 같은 모양으로 직접 그립니다(브라우저의 `meter` 막대는 엔진마다 다시 칠해지지 않습니다) |
| Radio Group | `RadioGroupField` · — | 기본 요소 |
| Slider | `Slider` · — | 기본 요소 (`input type="range"` + 값 글) |
| Slider (Multi-Thumb) | `MultiThumbSlider` · `MultiThumbSlider` | 직접 (`valueStepOf`) |
| Spinbutton | `Spinbutton` · `Spinbutton` | 직접 (`input` + `role="spinbutton"`. `type="number"`는 사용하지 않습니다, `valueStepOf`) |
| (수 입력란, APG 패턴 아님) | `NumberField` · `useNumberInput` | 기본 요소 (`input type="text"`. 숫자만 받고 천 단위 쉼표를 추가합니다. 아래 "수 입력란") |
| (날짜 입력란, APG 패턴 아님) | `DateField` · `useDateInput` | 기본 요소 (`input type="date"`. 일부만 입력한 입력란을 빈칸과 구분해 알립니다. 아래 "날짜 입력란") |
| Switch | `SwitchField` · — | 기본 요소 (체크박스 + `role="switch"`) |
| Table | `Table`(공개용), `DataTable`(관리자) · — | 기본 요소 (`table`, `caption`, `th scope`. 좁은 화면에서는 표 상자 안에서만 가로 스크롤하고, 넘칠 때만 상자가 초점과 이름을 받습니다. 날짜·이름·금액처럼 짧은 값의 열은 `nowrap: true`로 줄바꿈하지 않습니다. 지금 행은 `aria-current`) |
| Tabs | `Tabs` · `Tabs` | 직접 (roving tabindex) |
| Toolbar | `Toolbar`, `ToolbarRadioGroup` · `Toolbar`, `ToolbarRadioGroup` (에디터 도구 모음은 에디터 전용, 아이콘 버튼 + 툴팁) | 직접 (roving tabindex. 여러 줄로 표시되면 위·아래 화살표로 줄 이동) |
| Tooltip | `Tooltip` · `Tooltip` | 직접 (WCAG 1.4.13, 아래 "툴팁". 에디터 도구 모음은 `passEscape`: 도구에 초점이 있으면 Esc가 툴팁을 닫으며 편집 영역으로 돌아가고, 포인터로만 뜬 툴팁은 Esc가 툴팁만 닫습니다. `disabled`인 동안은 표시하지 않습니다(콤보박스 목록이 열린 동안) |
| Tree View | `TreeView` · `TreeView` | 직접 (`aria-activedescendant`) |
| Treegrid | `Treegrid` · `Treegrid` | 직접 (행 초점, Grid·Tree View의 도우미) |
| Window Splitter | `WindowSplitter` · `WindowSplitter` | 직접 (초점을 받는 `separator`) |
| (대화 말풍선, APG 패턴 아님) | `ChatLog`, `ChatBubble` · — | 기본 요소 (`ol` + `li`. 내 말은 오른쪽·상대는 왼쪽, 말하는 이의 이름이 표시되고 "이름:"으로 읽힘, 바탕은 `surface`(상대)·`selected`(나)라 두 토큰 모두 대비 보장). 관리자 AI 도우미와 방문자 AI가 함께 사용합니다 |
| (글자 수, APG 패턴 아님) | `TextField`·`TextAreaField`의 `maxLength` · `useCharacterCount` | 기본 요소 (GOV.UK Design System "Character count"를 따름. 입력란 아래 "37/200"은 `aria-hidden`, 한도는 숨은 요소로 입력란의 설명, 단계를 넘을 때만 `aria-live`. 넘친 글을 자르지 않고 오류로 알리며 그 폼의 제출을 차단합니다. 셈은 서버와 같은 UTF-16 단위) |

| (찾아서 선택하는 입력란, APG 패턴 아님) | `SearchPicker` · — | `Dialog` + `Table` + 라디오·체크박스의 조합. 아래 "찾아서 선택하는 입력란" |
| (순서 변경, APG 패턴 아님) | `ReorderList` · — | 기본 요소 (`ol` + [위로]·[아래로] 버튼. 마우스로 끌어 놓을 수도 있습니다. 이동하면 새 위치를 알리고 초점은 이동한 항목의 같은 버튼에 남습니다). 관리자 화면의 `ReorderList`와 같은 부품입니다 |
| (업로드하기 전 이미지 미리보기, APG 패턴 아님) | `ImageFilePreview` · — | `canvas` + 대체 텍스트. 아래 "업로드하기 전 이미지 미리보기" |

KASL 기능에 필요한 조합형 화면 부품(폼과 오류 표시, 데이터 표 `DataTable`, 알림·확인 창·세션 경고, 업로드, 본문 편집기, 건너뛰기 링크, 알림 영역)은 위 부품과 기본 요소로 조합한 것이고 새 상호작용을 만들지 않습니다. 관리자 화면 부품의 목록은 `design-guide-kasl.md`에 있습니다.

관리자 화면에서 글이나 기록을 찾아 선택하는 입력란은 `TargetPicker`입니다. 종류(`type`, `typeName`)와 찾는 함수 `search(검색어, 페이지, 행 수, signal)`를 지정하면 폼에는 선택한 것의 목록과 [〈종류〉 찾기] 버튼을, 대화상자에는 검색 입력란과 결과 표, 페이지 이동을 그립니다. `search`는 서버의 `PageResponse`를 그대로 돌려줍니다(항목은 `id`, `label`, `author`, `date`, `status`, `detail`, 선택 `publicPath`). 어느 행에도 값이 없는 열은 그리지 않습니다. 하나만 선택하면 라디오, `max`를 2 이상으로 주면 체크박스입니다.

### 찾아서 선택하는 입력란

후보가 많아 `Combobox`에 모두 담을 수 없거나 이름만으로 구별되지 않으면 `SearchPicker`(`@isaacwell/kasl/ui`)를 사용합니다. 공개 화면과 회원 화면에서도 사용할 수 있습니다. 폼에는 선택한 것의 목록과 여는 버튼만 표시하고, 검색 입력란과 결과 표, 페이지 이동은 대화상자에 표시합니다.

```tsx
<SearchPicker
  label="참여 동호회"
  openLabel="동호회 찾기"
  value={clubs} // 항목의 배열
  onChange={setClubs}
  max={3} // 기본 1. 1이면 라디오, 2 이상이면 체크박스
  getId={(club) => club.id}
  getName={(club) => club.name}
  nameHeader="동호회 이름"
  columns={[{ key: 'area', header: '지역', cell: (club) => club.area, nowrap: true }]}
  search={(query, { page, signal }) => api.searchClubs(query, page, signal)}
/>
```

- `search`는 서버의 `PageResponse`를 그대로 돌려줍니다. 검색어의 길이, 조회 권한, 페이지 크기의 상한은 서버가 확인합니다.
- 저장할 때는 `getId`의 값만 보내고, 그 값을 선택해도 되는지 서버가 다시 확인합니다.
- `getName`이 라디오와 체크박스의 이름입니다. 이름이 같은 항목이 있으면 구별되는 값을 이름에 포함합니다. `columns`에는 이름을 다시 넣지 않습니다.
- 기본은 검색하기 전에 목록을 표시하지 않습니다. 누구나 볼 수 있는 짧은 목록이면 `minLength={0}`으로 대화상자를 열 때 첫 페이지를 표시합니다.
- 관리자 화면에서 글이나 회원을 찾을 때는 아래의 `TargetPicker`를 사용합니다. 종류를 여럿 다루고 삭제된 대상을 표시합니다.

### 업로드하기 전 이미지 미리보기

사이트의 콘텐츠 보안 정책(CSP)은 `blob:` 주소의 이미지를 차단하므로 `URL.createObjectURL`로 만든 주소를 `<img>`에 넣으면 표시되지 않습니다. 정책을 변경하지 말고 `<ImageFilePreview file={file} alt="" />`를 사용합니다. 파일을 읽어 `canvas`에 그립니다. 파일 이름이나 설명을 옆에 글자로 표시하면 `alt=""`, 표시하지 않으면 그림의 설명을 `alt`에 지정합니다.

이미지를 업로드해 글에 붙이는 입력란은 직접 만들지 않습니다. 회원 화면은 `MemberImageField`([member-writing.md](member-writing.md) "본문 밖의 이미지"), 관리자 화면은 `ImageSlotField`입니다. 두 부품에는 미리보기가 있습니다.

행이나 버튼이 사라진 뒤 초점을 옮길 자리는 ref로 받습니다: `DataTable`의 `captionRef`(표 제목), `ReorderList`의 `listRef`(목록), 필터 줄 [적용] 버튼 `FilterApplyButton`의 `ref`. 옮기는 일은 `useRemovedRowFocus`(목록의 행), `useRemountFocus`(저장한 뒤 새로 그린 화면), `useRemovedItemFocus`(저장 전 폼 안의 항목)가 합니다(`admin-screen.md` "확인과 대화상자").

### 대화상자, 별도 화면, 탭 가운데 고르기

접근성 때문에 대화상자를 피하지 않습니다. `Dialog`(관리자는 `AdminDialog`)는 초점을 가두고, 닫으면 연 버튼으로 초점을 돌려줍니다. 목록이나 입력란을 화면 가운데에 길게 펼치는 쪽이 오히려 접근성을 해칩니다: 뒤의 내용이 밀려나고, 키보드와 화면 낭독기 사용자는 그것을 모두 지나야 다음 항목에 닿습니다. 관리자 화면과 공개 화면에 모두 적용합니다.

| 상황 | 만드는 모양 |
| --- | --- |
| 글, 댓글, 회원처럼 수가 늘어나는 것을 찾아서 선택하기 | 대화상자. 폼에는 선택한 것과 [게시물 찾기] 같은 버튼만 둡니다. 대화상자 안에는 검색 입력란, 결과 표(제목, 작성자, 작성일, 상태), 전체 건수, 페이지 이동을 둡니다. 여러 개를 선택하면 페이지를 옮겨도 선택한 것이 남고 선택한 수가 표시됩니다. 공개 화면과 회원 화면은 `SearchPicker`(`@isaacwell/kasl/ui`), 관리자 화면은 `TargetPicker`(`@isaacwell/kasl/admin`)가 이 모양을 갖추고 있습니다 |
| 선택지가 적고 늘지 않는 것 선택하기 | 대화상자를 사용하지 않습니다. 라디오, 체크박스, 선택 입력란, `Combobox` |
| 목록이 있는 화면에서 새로 등록하기 | 목록과 등록 폼을 한 화면에 이어 붙이지 않습니다. 입력란이 대여섯 개 안쪽이면 대화상자, 더 많거나 본문·첨부가 있으면 자기 주소가 있는 별도 화면. 목록 위에는 [규칙 추가]처럼 무엇을 등록하는지 드러나는 버튼을 둡니다 |
| 상세 화면에서 이어서 하는 처리(조치, 기한 변경, 결과 적기) | 상세에는 지금 상태와 [조치 입력] 같은 버튼만 두고, 입력은 대화상자로 받습니다. 입력란이 한두 개이면 그 자리에 둡니다 |
| 상세 화면의 내용 수정 | 상세는 읽는 화면으로 둡니다. 입력란이 대여섯 개를 넘으면 `…/:id/edit` 화면으로 나누고, 저장하면 상세로 돌아가 결과를 알립니다 |
| 글 작성과 수정 | 별도 화면(목록, 상세, 작성, 수정이 각각 한 화면) |
| 본문은 바로 작성할 수 있게 하고, 이름·이메일·동의처럼 딸린 입력란이 많은 짧은 글(비회원 댓글) | 본문은 화면에 두고, [등록]을 누르면 나머지 입력란을 대화상자로 받습니다 |
| 주제가 다른 구역이 여럿 이어지는 화면(내 정보, 설정) | `Tabs`. 아래 "긴 화면은 탭으로 나누기" |
| 되돌릴 수 없거나 밖으로 나가는 일의 마지막 확인 | `ConfirmDialog` |
| 원문이나 기록을 보면서 의견을 작성하는 폼 | 대화상자를 사용하지 않습니다. 가려지면 볼 수 없습니다 |

대화상자를 사용하지 않는 때도 있습니다.

- 페이지를 열 때 자동으로 열지 않습니다. 공지는 팝업존을 사용합니다.
- 대화상자 위에 대화상자를 겹쳐 열지 않습니다. 단계가 필요하면 한 대화상자의 내용을 변경하거나 별도 화면으로 만듭니다.
- 읽기만 하는 짧은 설명은 도움말이나 펼침(`Disclosure`)으로 둡니다.
- 주소를 남에게 알려 주거나 새 창으로 열 만한 내용은 별도 화면으로 만듭니다.

#### 검색 조건과 고른 행의 처리를 구별하기

목록을 거르는 입력란과 선택한 행을 처리하는 버튼이 같은 모양으로 위아래에 있으면 어느 것이 무엇을 하는지 알 수 없습니다. 두 일을 자리와 모양으로 나눕니다.

- **검색 조건**: 목록 위에 제목과 테두리가 있는 상자로 둡니다(`AdminForm role="search"`, 여럿이면 `SearchPanel`). 바탕색만으로 나누지 않습니다.
- **선택한 행의 처리**: 표에 붙은 줄에 선택한 수와 처리마다의 버튼을 둡니다(`DataTable`의 `bulkActions`, `bulkText`). 선택한 행이 없으면 버튼 대신 무엇을 할지 안내합니다. 선택한 수는 이 줄에만 표시되고 변경될 때 한 번 읽힙니다. 키보드로는 선택한 행의 체크박스 다음 자리에서 처리 버튼으로 바로 갑니다.

#### 긴 화면은 탭으로 나누기

화면이 아래로 계속 길어지면 장애가 있는 사람도 없는 사람도 원하는 곳을 찾기 어렵습니다. 화면 낭독기로는 앞의 내용을 지나야 하고, 화면을 확대한 사람은 몇 배로 스크롤해야 합니다. 구역을 추가할 때마다 아래에 이어 붙이지 말고 먼저 나눌 수 있는지 확인합니다.

- **나누는 때**: 주제가 다른 구역이 셋 이상이거나, 1280×800 화면에서 세 번 넘게 스크롤해야 하거나, 목록이 둘 이상 이어질 때. 한 번에 하나만 보면 되는 내용이면 탭, 각각 따로 찾아오는 일이면 메뉴가 다른 별도 화면입니다.
- **나누지 않는 때**: 차례대로 읽는 글, 앞의 답변이 뒤의 질문을 변경하는 폼(단계로 나눕니다), 나란히 놓고 비교해야 하는 내용. 한꺼번에 저장하는 폼을 탭으로 나누면 가려진 탭의 오류를 놓치므로, 탭마다 따로 저장하게 만듭니다.
- **이름과 순서**: 탭 이름은 안에 무엇이 있는지 드러나는 짧은 말로 짓고 자주 사용하는 것을 앞에 둡니다. 두 개에서 여섯 개가 알맞고, 더 많으면 화면을 나눕니다. 탭 안에 탭을 두지 않습니다.
- **주소**: 선택한 탭을 주소(`?tab=…`)에 남깁니다. 새로 고침, 뒤로 가기, 다른 화면에서 그 탭으로 바로 오는 링크가 됩니다. 다른 탭의 내용을 가리키는 링크는 그 탭을 열고 대상에 초점을 옮깁니다. 관리자 화면에서는 `AdminTabs`에 `useTabParam()`의 `selected([...탭 id])`와 `select`를 이어 주고, 그 탭으로 보내는 링크는 `tabPath('/주소', '탭 id')`로 만듭니다(모두 `@isaacwell/kasl/admin`).
- **놓치면 안 되는 것**: 처리할 일이나 오류가 있는 탭은 이름에 글자로 알립니다("받은 서류, 처리할 일 2건"). 색이나 점으로만 표시하지 않습니다. 경고와 기한은 탭 밖, 화면 맨 위에 둡니다.
- **긴 목록**: 탭으로 나눈 뒤에도 행이 많으면 검색과 페이지 이동을 둡니다. 펼침을 여러 개 늘어놓아 길이를 줄인 것으로 보지 않습니다.

만들고 나면 항목이 0개일 때, 1개일 때, 100개가 넘을 때의 화면을 모두 화면에 표시해 봅니다. 처음 초점은 하려는 일의 첫 입력란(찾기면 검색 입력란)이고, [취소]와 Esc는 선택한 것을 변경하지 않습니다. 입력한 내용이 있으면 닫기 전에 묻습니다. 저장이 거절되면 대화상자를 연 채 그 안에 이유를 표시합니다.

### 체크박스 묶음의 오류

오류가 난 묶음은 화면 낭독기가 오류를 한 번만 읽게 합니다. 항목마다 `aria-invalid`와 오류 설명을 연결하면 항목 수만큼 되풀이해 읽힙니다.

- `CheckboxGroup`은 "모두 선택" 체크박스에서만 오류를 알립니다. 오류가 났을 때 초점이 가는 자리(`inputRef`)입니다.
- `CheckboxField`를 여러 개 놓아 묶음을 만들면 모든 항목에 `error`와 `errorAt`(오류 문구의 `id`)을 지정하고, 초점을 옮길 항목을 제외한 나머지에 `announceError={false}`를 지정합니다. 오류 모양은 모든 항목이 같습니다.
- 묶음의 `role="group"`이나 `fieldset`에는 `aria-invalid`를 지정하지 않습니다(이 역할은 받지 않는 속성입니다). `aria-describedby`에도 도움말만 연결합니다.

### 수 입력란

사람 수, 건수, 금액, 기간처럼 **세거나 셈하는 값**은 `NumberField`로 받습니다. `value`와 `onChange`는 쉼표 없는 숫자 글(`"1000"`)입니다.

```tsx
<NumberField
  label={t('site.event.people')}
  unit={t('site.unit.people')}
  maxDigits={9}
  value={people}
  onChange={setPeople}
/>
```

- 숫자가 아닌 글자는 들어가지 않고, 입력란 아래에 "숫자만 입력할 수 있습니다."가 표시되고 화면 낭독기로도 알립니다. "1,000명"을 붙여 넣으면 1,000이 되고, 전각 숫자는 반각으로 변경됩니다. 한글 입력기로 조합하던 글자는 조합이 끝날 때 없어집니다.
- 음수나 소수를 받지 않는 입력란에 "1.5"나 "-3"을 입력하면 기호를 삭제하지 않고 입력란의 오류로 알립니다(삭제하면 15와 3이 됩니다). `onChange`에도 그 글을 그대로 넘기므로, 화면은 저장할 때 검사해 차단합니다.
- 저장할 때의 검사는 `numberErrorText(value, { min, max }, locale)`(`@isaacwell/kasl/headless`)로 합니다. 형식과 범위를 함께 확인하고 오류 문구를 돌려줍니다. **빈 값은 오류로 처리하지 않으므로** 필수 항목이면 비어 있는지 화면이 따로 검사합니다. 검사하지 않고 `Number(value)`로 보내면 0이 됩니다. 범위를 미리 알리는 도움말은 `numberRangeText({ min, max }, locale)`입니다.
- 입력하는 동안 천 단위 쉼표를 추가합니다. 쉼표 옆에서 삭제하면 옆의 숫자가 삭제되고, 실행 취소(Ctrl+Z)와 다시 실행이 됩니다.
- `unit`은 입력란 오른쪽에 표시되고 입력란의 설명으로 읽힙니다. 레이블에 "(일)"처럼 다시 작성하지 않습니다.
- 음수는 `negative`, 소수는 `decimals={2}`로 받습니다. 연도처럼 쉼표가 어색한 수는 `grouping={false}`를 지정합니다.
- `maxDigits`(기본 15)를 넘는 입력은 뒤를 자르지 않고 받지 않습니다. 최솟값·최댓값은 화면이 검사해 `error`로 알립니다(값을 말없이 수정하지 않습니다).

| 받는 값 | 부품 |
| --- | --- |
| 직접 입력하는 수(사람 수, 건수, 금액, 기간, 설정값) | `NumberField` |
| 범위가 좁고 버튼으로 하나씩 조절하는 수(신청 인원 1~10명) | `Spinbutton`(범위를 벗어난 값은 끝값으로 맞춥니다) |
| 정확한 값보다 정도(글자 크기, 음량) | `Slider` |
| 날짜 | `DateField` |
| 셈하지 않는 숫자(전화번호, 우편번호, 인증 코드)와 시각 | `TextField` |

관리자 화면에서 `type="number"`나 `inputMode="numeric"`을 직접 사용하면 ESLint가 실패합니다. 우편번호처럼 셈하지 않는 숫자이면 이유를 작성하고 그 줄에서만 규칙을 비활성화합니다.

### 날짜 입력란

공개 화면과 회원 화면의 날짜는 `DateField`로 받습니다. `value`와 `onChange`는 `YYYY-MM-DD` 글이고, 비었으면 빈 글입니다.

```tsx
const range = { min: '2027-01-01', max: '2027-12-31' };

<DateField
  label={t('site.visit.date')}
  {...range}
  help={dateRangeText(range, locale)}
  error={errors.visitOn}
  value={visitOn}
  onChange={setVisitOn}
/>
```

- 브라우저의 날짜 입력을 사용합니다. 연도·월·일을 숫자와 화살표 키로 입력할 수 있고, 화면 낭독기가 부분마다 이름과 값을 읽습니다. 표시되는 순서와 달력은 방문자의 브라우저 언어를 따릅니다.
- 연도만 입력한 입력란처럼 일부만 입력했거나 2월 30일처럼 없는 날짜를 입력한 입력란은, 빈 글이 아니라 날짜가 아닌 글(`INCOMPLETE_DATE`)을 넘기고 입력란의 오류로 알립니다. 그냥 두면 브라우저가 빈칸으로 알려 주어 선택 항목이 비워진 채 저장됩니다.
- 저장할 때 `dateErrorText(value, { min, max }, locale)`(`@isaacwell/kasl/headless`)로 검사합니다. 형식과 범위를 함께 확인하고 오류 문구를 돌려줍니다. `min`·`max`만 지정하면 직접 입력한 범위 밖의 날짜를 차단하지 못합니다. 서버도 같은 범위를 검사합니다.
- 생년월일이면 `autoComplete="bday"`를 지정합니다(KWCAG 7.3.4). 나이만 확인하면 되는 화면에서는 생년월일을 받지 않습니다.
- 관리자 화면에서 "제한 없음"과 날짜 가운데 선택하는 입력란은 `OptionalDateField`입니다.

### 툴팁

툴팁은 APG Tooltip 패턴대로 만들고 WCAG 1.4.13을 지킵니다.

- 초점을 받거나 포인터를 올리면 나타나고, **Esc로 닫힙니다**(초점은 그대로 둡니다).
- 포인터를 툴팁 위로 옮겨도 사라지지 않습니다. 초점이나 포인터가 떠나거나 Esc를 누를 때까지 **자동으로 사라지지 않습니다**.
- 툴팁은 보조 설명만 담습니다. 꼭 필요한 정보의 유일한 자리로 사용하지 않습니다: 터치 기기에서는 뜨지 않을 수 있습니다. 아이콘 버튼의 이름은 툴팁이 아니라 `aria-label`(`IconButton`의 `label`)이 담당합니다.
- 툴팁 안에는 링크·버튼 같은 조작 요소를 두지 않습니다(그런 내용은 디스클로저나 대화상자로).

## 토큰 계약

기본 UI 부품은 **토큰 계약에 포함된 이름만** 사용합니다(`@isaacwell/kasl/ui`의 `UI_COLOR_TOKENS`, `UI_RADIUS_TOKENS`). 관리자 토큰(`styles/admin-tokens.css`)과 공개 토큰(`styles/public-tokens.css`, 사이트는 `src/ui/tokens.css`로 덮어씀)이 모두 이 이름을 정의하므로 같은 부품이 두 화면에서 각자의 색으로 그려집니다.

| 토큰 (`--color-*`) | 사용하는 곳 |
| --- | --- |
| `surface`, `surface-raised` | 바탕, 한 단 올린 면(카드, 머리글, 떠 있는 목록) |
| `text`, `text-muted` | 글자, 보조 글자 |
| `line` | 장식 구분선. **요소를 알아보는 데 필요한 선에 사용하지 않습니다** |
| `line-strong` | 입력란의 아래 선, 슬라이더 막대처럼 알아봐야 하는 선 (3:1, WCAG 1.4.11) |
| `link`, `primary`, `on-primary` | 링크, 대표 색(주 버튼, 선택한 탭의 선, 켜진 스위치)과 그 위의 글자 |
| `danger`, `on-danger`, `success`, `warning`, `info` | 상태 글자·아이콘, 위험 버튼과 그 위의 글자 |
| `danger-surface`, `success-surface`, `warning-surface`, `info-surface` | 상태 알림의 옅은 바탕 |
| `selected` | 지금 위치, 선택한 항목·행의 바탕 |
| `backdrop` | 대화상자 뒤의 막 (글자를 올리지 않습니다) |
| `focus-ring` | 초점 표시 (`base.css`의 `:focus-visible`이 모든 요소에 줍니다) |
| `--radius-control`, `--radius-card` | 누르는 요소, 묶음(카드·대화상자·목록)의 모서리 |

- **상태를 색만으로 표시하지 않습니다**(KWCAG 5.4.1). 선택한 항목은 `selected` 바탕과 함께 체크 표시·굵은 글자·테두리 중 하나를 사용합니다. Windows 대비 테마(`forced-colors`)에서는 계약의 색이 모두 시스템 색으로 변경되어 `selected` 바탕이 사라지므로, 이 모양이 유일한 표시가 됩니다.
- 아이콘은 `currentColor`로 그립니다(글자색 토큰과 시스템 색을 따릅니다). 장식 아이콘은 `aria-hidden`.

### 모양 클래스 (`styles/controls.css`)

Tailwind 클래스로 적기 어려운 모양은 `base.css`가 가져오는 `controls.css`의 `kasl-*` 클래스가 담당합니다. 관리자·공개 화면이 함께 사용합니다.

| 클래스 | 사용하는 곳 |
| --- | --- |
| `kasl-control` | 입력란·여러 줄·선택 입력란·콤보 상자 입력(`controlClass`): 채움(놓인 판에 따라 흰 판·회색 상자) + 아래 선 2px, 마우스면 진한 채움, 초점이면 채움 그대로 네 변 2px, 오류는 위험 색 바탕, 선명하게·Windows 대비. 사용할 수 없음은 `:disabled`와 `aria-disabled="true"`(선택 입력란) 둘 다 |
| `kasl-check` | 체크박스·라디오(`checkClass`. `@isaacwell/kasl/site-ui`가 같은 값을 내보내고 공개 화면 폼이 사용합니다): 직접 그려 초점 선이 모양을 따릅니다. 상자나 레이블 위에 마우스를 올리면 둘레에 3px 옅은 판. 레이블은 체크박스 바로 뒤나 바로 뒤 묶음 안에 둡니다 |
| `kasl-switch` | 스위치(`SwitchField`)의 마우스 판. 모양은 Tailwind 클래스 |
| `kasl-spin`, `kasl-spin-input`, `kasl-spin-button` | 스핀 버튼 [− 값 +] |
| `kasl-range`, `kasl-thumb` | 슬라이더와 범위 슬라이더의 알약 손잡이(`--kasl-range-pct`로 선택한 구간) |
| `kasl-splitter` + `kasl-splitter-col`·`-row` | 분할 막대 |
| `kasl-toolbar` | 도구 모음 안 버튼의 한 모양과 누름 상태 |
| `kasl-button-fill` | 주·위험 버튼의 Windows 대비 테마 모양 |
| `field-aside-cols` | 입력란과 옆 버튼의 두 칸(`Combobox`의 `aside`) |

**공개 화면의 클래스도 같은 원천입니다.** 공개 화면 모듈의 기본 `classNames`와 `@isaacwell/kasl/site-ui`의 클래스는 기본 UI의 값을 그대로 사용합니다. 공개 쪽에 클래스 문자열을 복사하지 않습니다(`test/site-ui-classes.test.ts`가 같은 값인지, 모듈 화면의 알림 상자·입력란 오류가 아이콘을 그리는지 확인합니다).

| 공개 화면(`site-ui`) | 원천(`/ui`) |
| --- | --- |
| `primaryButtonClass`·`subtleButtonClass`·`dangerButtonClass` | `buttonClass('primary' \| 'secondary' \| 'danger')` |
| `inputClass`, `selectClassNames.select` | `controlClass`, `selectControlClass` |
| 회원 [비밀번호 보기] | `toggleButtonClass()` |
| `alertClass`·`noticeBoxClass`·`successClass` + 첫 자식 `ToneIcon` | `noticeClass(tone)`, `ToneIcon`(`Notice`와 같은 구조) |
| `fieldErrorClass` + 첫 자식 `FieldErrorIcon` | `errorClass`, `FieldErrorIcon`(`FieldError`와 같습니다) |
| `fieldClassNames`(공개 폼의 입력란 배치: `form`·`field`·`label`·`required`·`labelRow`·`help`·`helpRow`·`counter`·`error`) | `labelClass`·`requiredClass`·`helpClass`·`labelRowClass`·`helpRowClass`·`countClass`(`FieldShell`과 같습니다), 폼은 `Form`과 같은 `gap-7`·`max-w-3xl`. 보조 도움말((?))은 `labelRow` 줄 바로 다음, 입력란 앞에 펼쳐집니다 |
| `dialogClassNames` | `DIALOG_PANEL_CLASS`·`DIALOG_BACKDROP_CLASS`·`DIALOG_TITLE_CLASS`(`Dialog`와 같습니다) |
| 회원의 내 정보 `classNames.tabs`(`root`·`list`·`tab`·`panel`) | `TABS_CLASS_NAMES`(`Tabs`와 같습니다). 변경할 때 선택한 탭(`data-selected`)을 색만으로 구분하지 않습니다 |
| `PageNav`, 게시판·댓글의 `classNames.pagination` | `PAGINATION_CLASS_NAMES`, `PAGINATION_ARROWS`(`DataTable`의 페이지 이동과 같습니다) |

## KASL 저장소에서 부품을 더할 때

새 패턴 부품을 추가하거나 토큰을 추가하는 법(파일과 이름, 공용 도우미, 샘플, 테스트)은 KASL 기여자용 문서 [adding-components.md](../../frontend/packages/kasl/docs/adding-components.md)에 있습니다. 사이트는 부품을 만들지 않으므로 사이트 프로젝트의 사본에는 포함하지 않습니다.
