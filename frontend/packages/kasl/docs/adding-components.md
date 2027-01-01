# 화면 부품을 더하는 법 (KASL 기여자용)

KASL 저장소에서 `@isaacwell/kasl/ui`·`/headless`에 새 패턴 부품이나 토큰을 더하는 법입니다. 사이트가 쓸 부품의 목록, 진입점, 토큰 계약은 [부품 목록](../../../../docs/recipes/components.md)에 있습니다.

새 패턴 부품은 아래를 모두 갖춘 뒤에 부품 목록에 올립니다. 본보기는 아코디언입니다(`src/headless/Accordion.tsx`, `src/ui/Accordion.tsx`, `test/components/accordion.test.tsx`, `e2e/components/accordion.spec.ts`, `styleguide/components/AccordionDemo.tsx`). 경로는 `frontend/packages/kasl/` 기준입니다.

## 파일과 이름

| 무엇                  | 자리                                                                                                                                                                                                                                                                                           |
| --------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 동작 부품             | `src/headless/<Pattern>.tsx`. 모양 없이 `classNames`(여러 요소)나 `className`(하나)을 받습니다. 상태로 모양을 입힐 수 있게 `data-*`(`data-open`, `data-selected`, `data-active`)나 ARIA 속성을 둡니다                                                                                          |
| 기본 UI               | `src/ui/<Pattern>.tsx`. 동작 부품을 감싸 토큰 클래스를 넣습니다. 이름은 동작 부품과 같습니다(`Accordion`). 안에서는 `Accordion as HeadlessAccordion`으로 가져옵니다                                                                                                                            |
| 기본 요소를 감싼 부품 | `src/ui/<Pattern>.tsx`(동작 부품 없음). 레이블·도움말·오류는 `FieldShell`과 `useField`로 연결합니다(`src/ui/form.tsx`)                                                                                                                                                                         |
| 내보내기              | `src/headless/index.ts`, `src/ui/index.ts`에 더합니다. 관리자 화면이 따로 쓰던 이름이 있으면 `src/admin/`에서 같은 이름으로 다시 내보냅니다. 두 폴더는 서버·라우터·사이트 설정에 기대지 않습니다(아래 "진입점의 경계", [부품 목록](../../../../docs/recipes/components.md) "백엔드 없이 쓰기") |
| 문구                  | 공개 사전(`src/i18n/messages/ko.ts`·`en.ts`, 키 `kasl.<부품>.*`). 기본 UI와 동작 부품은 관리자 사전을 쓰지 않습니다                                                                                                                                                                            |

- 상태는 `value`·`defaultValue`·`onChange` 짝으로 받고 `useControllableState`로 쥡니다(밖에서 쥘 수도, 안에서 쥘 수도 있게).
- 이름이 필요한 묶음(탭 목록, 목록 상자, 도구 모음)은 `label`(보이는 제목이 있으면 `labelledBy`)을 필수로 받습니다.
- 제목 단계가 들어가는 부품은 `headingLevel`을 필수로 받습니다(페이지의 제목 구조는 쓰는 쪽이 압니다).
- `src/ui/`는 관리자 코드(`../admin/`)를 가져오지 않습니다(테스트가 막습니다). 색은 토큰 계약의 이름만 씁니다(테스트가 막습니다).

## 공용 도우미 (`@isaacwell/kasl/headless`)

여러 패턴이 함께 쓰는 것은 한 벌만 둡니다. 패턴 부품에서 같은 일을 다시 만들지 않습니다. 한 묶음의 부품끼리만 쓰는 도우미는 그 부품 파일 옆(`src/headless/a11y/`)에 둡니다.

| 도우미                                          | 하는 일                                                                                                                                                                                                                                                           | 쓰는 패턴                                                                          |
| ----------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| `useRovingTabIndex`                             | 묶음에 Tab은 한 번, 안에서는 화살표·Home·End로 초점 이동                                                                                                                                                                                                          | Tabs, Toolbar, Radio류, Tree View, Grid(행 단위), Menubar                          |
| `useActiveDescendant`                           | 초점은 묶음(입력란)에 두고 `aria-activedescendant`로 활성 항목만 옮김. 활성 항목을 스크롤해 보이게 함                                                                                                                                                             | Combobox, Listbox, Grid, Treegrid                                                  |
| `listMoveOf`, `moveListIndex`                   | 키를 목록 이동(다음, 이전, 처음, 끝, 쪽)으로 읽고, 쓸 수 없는 항목을 건너뛴 다음 자리를 계산. 오른쪽에서 왼쪽 문서 지원                                                                                                                                           | 목록형 위젯 전부                                                                   |
| `useTypeahead`, `matchesTypeahead`              | 글자를 쳐서 항목으로 이동(같은 글자 반복은 차례로). 한글 첫소리(ㄱ, ㄴ…) 맞춤. 입력기 조합 중인 키는 쓰지 않습니다                                                                                                                                                | Listbox, Menu, Tree View, 고르기 Combobox                                          |
| `valueStepOf`                                   | 값 위젯의 키 규칙(화살표 한 칸, PageUp·PageDown 큰 칸, Home·End 끝값, 범위 맞춤, 소수 칸)                                                                                                                                                                         | Slider, 범위 슬라이더, Spinbutton, Window Splitter                                 |
| `useAnchoredPosition`, `computePopupPosition`   | 떠 있는 요소를 기준 요소 옆에 `position: fixed`로 놓고, 자리가 모자라면 뒤집고 화면 안으로 당김. 스크롤·크기 변화에 따라 다시 계산                                                                                                                                | Combobox, Menu Button, Menubar, Tooltip                                            |
| `useDismiss`                                    | Esc(가장 안쪽 것만 닫고 대화상자로 퍼지지 않게)와 바깥 누름·초점 이탈로 닫기                                                                                                                                                                                      | Combobox, Menu, Tooltip                                                            |
| `usePointerPresence`, `movesActive`             | 포인터가 묶음 위에 있는지(키를 누르면 다시 움직일 때까지 꺼짐, 묶음의 `data-pointer`). 터치는 활성을 옮기지 않습니다                                                                                                                                              | Listbox, Combobox, Tree View, Menu, Grid·Treegrid(`useGridFocus`의 `pointerProps`) |
| `useControllableState`                          | `value`·`defaultValue`·`onChange` 짝                                                                                                                                                                                                                              | 상태가 있는 부품 전부                                                              |
| `useFocusTrap`, `useInertOthers`, `focusByCode` | 모달의 초점 가둠, 배경 `inert`, 코드가 옮긴 초점 표시(세션 활동으로 세지 않음)                                                                                                                                                                                    | Dialog, Alert Dialog                                                               |
| `useFocusAfterRender`                           | 상태를 바꾼 렌더가 화면에 반영된 뒤 초점 옮기기: 새로 나타날 결과 줄·다시 붙는 버튼·오류 표시가 붙은 칸. `requestAnimationFrame`에 맡기면 비동기 응답 뒤의 렌더가 그 프레임보다 늦어 초점이 문서로 빠집니다(ESLint `kasl/no-focus-in-animation-frame`이 막습니다) | 결과 알림, 폼 오류, 닫힌 편집 폼                                                   |
| `announce`, `useAnnounce`                       | 알림 영역으로 읽히기                                                                                                                                                                                                                                              | Alert, 정렬·이동 결과                                                              |
| `useField`, `useForm`                           | 입력 칸의 레이블·도움말·오류 연결, 폼 상태와 첫 오류 칸으로 초점 옮기기(KWCAG 7.3.1)                                                                                                                                                                              | 폼 칸 전부                                                                         |
| `useCharacterCount`, `countCharacters`          | 글자 수: 지금 수·한도·넘친 수, 단계 알림, 넘치면 폼 제출을 막고 첫 넘친 칸으로 초점                                                                                                                                                                               | `TextField`, `TextAreaField`                                                       |
| `useNumberInput`, `formatNumberText`            | 수 입력란: 숫자만 받기, 천 단위 쉼표와 커서, 입력기 조합, 실행 취소                                                                                                                                                                                               |
| `useDateInput`, `dateErrorText`                 | 날짜 입력란: 일부만 입력한 칸을 빈칸과 구분해 알리기, 형식과 범위의 검사                                                                                                                                                                                          | `DateField`                                                                        |
| `RenderLinkProvider`, `useRenderLink`           | 부품의 `to`를 그릴 앱의 라우터 링크(없으면 보통 링크)                                                                                                                                                                                                             | Button(링크), Breadcrumb                                                           |

## 활성 항목과 포인터

목록·트리·메뉴·그리드처럼 안에서 화살표로 옮기는 묶음은 다음을 지킵니다.

- 기준: 화면에 늘 떠 있는 부품(그리드, 트리 그리드, 트리 보기, 따로 놓인 목록 상자)은 마우스가 표시만 옮기고, 잠깐 열렸다 닫히는 목록(자동 완성 목록, 선택 칸의 목록, 메뉴)은 마우스가 활성 항목을 옮깁니다.
- 잠깐 열리는 목록·메뉴: 포인터를 올린 항목이 활성 항목이 됩니다(`pointermove`, 터치 제외). 실제 초점을 옮기는 부품(메뉴, 그리드·트리 그리드)은 `focusByCode(..., { preventScroll: true })`로 옮깁니다. `aria-activedescendant` 부품은 `setActiveIndex(index, { scroll: false })`. 그리드·트리 그리드는 예외로 포인터가 초점·Tab 자리를 옮기지 않고 포인터 칸(`useGridFocus`의 `hovered`, 칸의 `data-hover`)만 표시합니다. 묶음에 `kasl-grid-marks`를 붙이면 초점 칸(눌러서 받은 초점 포함)과 마우스 칸을 같은 칸 선으로 그리고, 마우스가 초점 칸이 아닌 칸 위에 있을 때만 초점 표시를 숨깁니다. 칸을 누르면 그 칸(칸 안의 위젯)이 초점을 받고 마우스 칸 표시를 지웁니다(`pointerProps`의 `onPointerDown`·`onClick`).
- 트리 보기·따로 놓인 목록 상자: headless `usePointerHover`(`src/headless/a11y/pointer.ts`)를 묶음에 펼칩니다. 마우스는 항목의 `data-hover`만 옮기고 활성 항목은 누름과 키보드로만 바뀝니다. `data-active`는 초점이 있으면 붙이고 마우스가 다른 항목 위에 있을 때만 뗍니다(`hover.hidesActive(activeId)`). 쓸 수 없는 항목은 `itemOf`가 null을 돌려 마우스에 반응하지 않습니다. Tab으로 밖에서 들어오면 묶음의 `onFocus`에서 `hover.onFocus`가, 항목을 누르면 `hover.pressed`가 마우스 모드를 끄고 마우스 표시를 지웁니다. 떠 있는 목록과 함께 쓰는 `OptionList`는 `hoveredId`를 줄 때만 마우스 표시를 그립니다(`onPoint`는 잠깐 열리는 목록 쪽).
- 표시는 하나: `:hover` 변형을 쓰지 않습니다. 잠깐 열리는 목록은 활성 항목의 모양만 그립니다. 늘 떠 있는 부품은 `data-hover` 항목을 활성(초점) 항목과 같은 모양으로 그리고, 둘이 다르면 headless(`data-active`를 뗍니다)나 `kasl-grid-marks`(초점 선을 숨깁니다)가 활성 쪽을 숨깁니다. 키를 누르면 `data-hover`가 지워집니다.
- 기본 UI의 모양: 목록·트리·메뉴 항목은 `ACTIVE_BAR_CLASS`(`src/ui/active.ts`, 세로 막대)에 조건 변형으로 `before:block`을 더합니다. 활성 바탕은 `kasl-overlay-fill`, 트리 보기·목록 상자의 마우스 표시는 `kasl-hover-mark`에 막대(`data-hover:before:block`)를 더합니다(활성과 같은 모양, 반투명 겹침이라 회색 상자 위에서도 보입니다. 대비 테마에서는 안쪽 2px 선. 따로 놓인 목록 상자의 선택지는 `STANDING_OPTION_CLASS`, 떠 있는 목록은 `LISTBOX_OPTION_CLASS`). 그리드·트리 그리드의 칸 선과 트리 그리드의 행 초점은 `kasl-grid-marks`, 표의 행 hover는 `kasl-table-hover`, 쓸 수 없는 항목의 글자는 `kasl-text-disabled`(모두 `styles/base.css`의 유틸리티. 토큰 이름이나 기본 유틸리티로 적을 수 없는 모양만 여기 둡니다).
- 테스트: Vitest에 포인터로 옮기기(늘 떠 있는 부품은 마우스가 활성을 옮기지 않음·`data-hover`·누름이 활성이고 표시가 보임·다른 항목 위에서만 숨김)·표시 하나·키 뒤 `data-pointer`·`data-hover` 꺼짐·터치를, `e2e/components/active-marker.spec.ts`에 네 테마의 그려진 표시와 대비, 누른 뒤 마우스를 치워도 남는 표시, 마우스 표시와 활성 표시가 같은 모양인지를 더합니다.

## 견본 (스타일 가이드)

- 부품마다 `styleguide/components/<Pattern>Demo.tsx`를 만들고 `styleguide/components/registry.ts`의 자기 묶음 줄 아래에 한 줄을 더합니다. 구역 `id`는 패턴 이름(소문자, 붙임표)입니다.
- 같은 견본이 관리자 토큰(`/components`)과 공개 토큰(`/public.html`)으로 그려집니다(KASL 저장소의 `./kasl-repo styleguide dev`). 견본에는 그 부품의 주요 변형(여러 개 펼침/하나만, 쓸 수 없는 항목, 오류 상태 등)을 모두 펼쳐 둡니다. 열어야 보이는 상태(떠 있는 목록 등)는 E2E가 열고 검사합니다.
- 공개 사이트의 스타일 가이드(`/styleguide`, `src/site-ui/StyleGuidePage.tsx`)에는 사이트가 자주 쓸 부품만 문구 키로 더합니다.

## 테스트

| 테스트                                      | 자리                                 | 내용                                                                                                                                                                                                                                           |
| ------------------------------------------- | ------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 동작 (Vitest + Testing Library, jsdom)      | `test/components/<pattern>.test.tsx` | APG의 **키보드 표와 역할·상태·속성 표를 한 줄씩** 옮깁니다. 동작 부품과 기본 UI를 `describe.each`로 함께 돕니다. 밖에서 쥔 상태(`value`·`onChange`)                                                                                            |
| 실제 키 입력 (Playwright, Chromium·Firefox) | `e2e/components/<pattern>.spec.ts`   | 두 토큰(`TOKEN_SETS`)마다 기본 요소의 Enter·Space, 초점 이동과 돌아오기, 열고 닫기, 구조 스냅샷(`toMatchAriaSnapshot`)                                                                                                                         |
| 공통 검사 (저절로)                          | `e2e/components.spec.ts`             | 목록에 더하기만 하면 됩니다: axe(밝게·어둡게·대비 증가, `target-size`·`duplicate-id` 포함), 24×24px(1280px·320px), Tab으로 지나는 요소의 초점 표시와 가림(2.4.11), Windows 대비 테마의 초점 표시, 320px 가로 스크롤(1.4.10), 글자 간격(1.4.12) |
| 토큰 계약                                   | `test/ui-tokens.test.ts`             | 계약 밖 토큰, 관리자 코드 가져오기                                                                                                                                                                                                             |

부품마다 테스트에 꼭 넣는 WCAG 추가 기준:

- **1.4.11 그래픽 대비**: 요소를 알아보는 선·모양(테두리, 체크 표시, 손잡이, 화살표)은 `line-strong`·`primary`·글자색 토큰만 씁니다. 고른 상태를 바탕색만으로 보이는 견본이 없는지 Windows 대비 테마 E2E에서 봅니다.
- **1.4.13 올리면 나타나는 내용**(툴팁, 포인터로 여는 메뉴): Esc로 닫히는지, 떠 있는 내용 위로 포인터를 옮겨도 남는지, 시간이 지나도 저절로 사라지지 않는지를 E2E에 넣습니다.
- **2.5.8 누르는 크기**: 공통 검사가 봅니다. 목록 항목·칸처럼 작아지기 쉬운 것은 최소 높이를 클래스로 줍니다(24px 이상, 기본은 40px).
- **2.4.11 초점 가림**: 떠 있는 요소가 초점 받은 요소를 덮지 않는지 열린 상태에서도 봅니다(`focusProblem`).

## 문서와 사람 확인

- [부품 목록](../../../../docs/recipes/components.md) "부품 목록"에 그 패턴의 줄을 더하거나 고칩니다: 쓸 부품과 방식.
- 사람 확인(국내 화면 낭독기)에서 볼 것을 부품 파일의 설명(JSDoc)에 적어 둡니다: 이름·역할·상태가 읽히는지, 가상 커서로 내용에 닿는지, 상태가 바뀔 때 무엇이 읽혀야 하는지.
- 결정이 필요했던 것(기본 요소와 직접 구현 사이의 선택 등)은 KASL 유지보수자에게 알립니다.

## 진입점의 경계

`/ui`와 `/headless`는 KASL 서버 없이 다른 React 앱에서도 쓸 수 있어야 합니다([부품 목록](../../../../docs/recipes/components.md) "백엔드 없이 쓰기").

- **지키는 테스트**: `test/entry-boundaries.test.ts`가 두 진입점에서 import를 끝까지 따라가 `src/ui`·`src/headless`·`src/i18n`·`src/theme`(토큰 처리기 제외) 밖의 소스나 react·react-dom 밖의 패키지에 닿으면 실패하고, 빌드된 `dist/ui`·`dist/headless`를 두 패키지를 막은 Node에서 불러 봅니다. 저장소의 ESLint가 `src/ui/**`·`src/headless/**`에서 같은 import를 `no-restricted-imports`로 막습니다.
- 서버나 라우터가 필요한 부품을 더할 때는 `src/site/`(또는 그것을 쓰는 모듈)에 둡니다.

## 토큰을 더할 때

토큰의 이름과 쓰임은 [부품 목록](../../../../docs/recipes/components.md) "토큰 계약"에 있습니다.

- 토큰을 더하려면 두 토큰 파일에 값(`light-dark()`), 대비 선언(`@contrast`), `forced-colors` 값을 함께 더하고 `src/ui/tokens.ts`의 목록에 넣습니다. `test/ui-tokens.test.ts`가 어긋나면 실패하고, 패키지 빌드(`npm run contrast`)가 두 파일의 대비를 계산합니다. 공개 토큰에 새 대비 조합을 더하면 사이트의 토큰 값으로도 검사되므로(사이트 빌드), 사이트가 바꾼 색에 따라 사이트 빌드가 멈출 수 있다는 것을 바뀐 점 안내에 적습니다.
