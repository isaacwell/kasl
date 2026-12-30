# axe 규칙 → KWCAG 2.2 대응표

axe-core가 낸 결과(규칙 id와 WCAG 태그)를 「한국형 웹 콘텐츠 접근성 지침 2.2」(KWCAG 2.2) 검사항목으로 옮기는 표입니다. 화면 테스트의 axe 결과나 운영 중인 사이트를 axe 엔진으로 검사한 결과를 KWCAG 번호로 묶어 보고할 때 사용합니다. 항목별 자동 검사와 사람 확인은 `a11y-checklist.md`에 있습니다.

| 항목 | 내용 |
| --- | --- |
| 확인한 axe-core 버전 | **4.14.1** (`frontend/package-lock.json`의 `axe-core`, `@axe-core/playwright` 4.14.1). 규칙 105개 전부. 버전을 업그레이드하면 `frontend/packages/kasl/test/a11y-axe-kwcag.test.ts`가 실패합니다: 새 버전의 규칙 목록과 이 표를 맞추고 이 항목의 버전을 수정합니다 |
| KWCAG 원문 대조 날짜 | **2026-12-02**. KWCAG 2.2(KS X OT0003:2022, 2022-12-28 개정) 원문과 WCAG 2.2(W3C 권고안 2024-12-12판) 원문을 항목별로 대조했습니다 |
| 목표 | KWCAG 2.2의 33개 항목과 WCAG 2.2 AA를 모두 지키고, 같은 것을 두 기준이 다르게 정하면 더 엄격한 기준을 따릅니다. KWCAG에 없는 WCAG AA 기준은 "**WCAG 추가 기준**"으로 WCAG 번호 그대로 표기합니다(KWCAG는 5~8, WCAG는 1~4로 시작해 번호가 겹치지 않습니다) |
| KWCAG 열 | KWCAG 검사항목 번호(여럿이면 쉼표). KWCAG에 항목이 없는 WCAG AA 기준은 `WCAG 추가 <번호>`. 어느 쪽 기준에도 걸리지 않는 규칙(axe의 best-practice, AAA, 검사 안내)은 `해당 없음(권고)` |
| axe 태그 열 | 판정에 사용하는 태그만 기재합니다: WCAG 버전·수준(`wcag2a`, `wcag21aa`, `wcag22aa` 등), `best-practice`, `experimental`, `deprecated`, `review-item`. 다른 나라 기준(Section 508, EN 301 549, RGAA 등)과 분류(`cat.*`)는 제외했습니다 |
| 기본 실행 | axe를 옵션 없이 실행하면 `experimental`·`deprecated` 규칙과 기본으로 비활성화된 규칙(AAA 셋, `target-size`)은 실행되지 않습니다. 비고에 "기본 실행에서 꺼짐"으로 표기했습니다. KWCAG와 KASL 기준의 보고에는 **`target-size`, `duplicate-id`, `duplicate-id-active`를 활성화해서** 실행합니다(KASL의 화면 테스트가 그렇게 합니다) |

## 읽는 법

- axe가 통과했다고 그 항목을 지킨 것은 아닙니다. axe는 있는지·모양이 맞는지를 확인하고, 뜻(대체 텍스트가 내용을 전하는지, 링크 문구가 목적을 드러내는지)은 사람이 확인합니다. 항목마다 사람이 확인할 것은 `a11y-checklist.md`에 있습니다.
- 한 규칙이 여러 항목에 걸리면 모두 기재했습니다. 보고서에서 한 위반을 두 번 세지 않으려면 첫 번호로 묶습니다.
- `best-practice` 규칙을 KWCAG 번호에 이은 것은 그 항목의 오류로 이어지기 쉬운 경우입니다. 위반 하나가 곧 KWCAG 위반이라는 뜻은 아닙니다(비고에 기재했습니다).
- 결과에 이 표에 없는 규칙 id가 표시되면 axe 버전이 이 표와 다릅니다. 위 "확인한 axe-core 버전"과 같은 버전으로 다시 실행하거나 표를 새 버전에 맞춥니다.

## WCAG 2.2 A·AA 성공 기준 → KWCAG 2.2

axe 태그의 WCAG 번호를 KWCAG로 옮기는 표입니다.

| WCAG | 수준 | KWCAG 2.2 |
| --- | --- | --- |
| 1.1.1 텍스트 아닌 콘텐츠 | A | 5.1.1 |
| 1.2.1 오디오 전용·비디오 전용(녹화) | A | 5.2.1 |
| 1.2.2 자막(녹화) | A | 5.2.1 (WCAG가 더 엄격: 대본만으로는 안 됩니다) |
| 1.2.3 오디오 해설 또는 미디어 대체(녹화) | A | 5.2.1 |
| 1.2.4 자막(실시간) | AA | 5.2.1 (KWCAG는 녹화·실시간을 나누지 않습니다) |
| 1.2.5 오디오 해설(녹화) | AA | 5.2.1 일부 (WCAG가 더 엄격) |
| 1.3.1 정보와 관계 | A | 5.3.1(표), 6.4.2(제목), 7.3.2(레이블), 8.1.1(목록의 포함 관계). 그 밖의 구조는 WCAG로 |
| 1.3.2 의미 있는 순서 | A | 5.3.2 |
| 1.3.3 감각적 특성 | A | 5.3.3 |
| 1.3.4 화면 방향 | AA | WCAG 추가 1.3.4 |
| 1.3.5 입력 목적 식별 | AA | WCAG 추가 1.3.5 (7.3.4와 가깝습니다) |
| 1.4.1 색 사용 | A | 5.4.1 |
| 1.4.2 오디오 제어 | A | 5.4.2 |
| 1.4.3 대비(최소) | AA | 5.4.3 |
| 1.4.4 글자 크기 조정 | AA | WCAG 추가 1.4.4 |
| 1.4.5 글자 이미지 | AA | WCAG 추가 1.4.5 |
| 1.4.10 리플로우 | AA | WCAG 추가 1.4.10 |
| 1.4.11 텍스트 아닌 콘텐츠의 대비 | AA | WCAG 추가 1.4.11 (5.4.4와 가깝습니다) |
| 1.4.12 글자 간격 | AA | WCAG 추가 1.4.12 |
| 1.4.13 마우스 올림이나 초점으로 나타나는 콘텐츠 | AA | WCAG 추가 1.4.13 |
| 2.1.1 키보드 | A | 6.1.1 |
| 2.1.2 키보드 함정 없음 | A | 6.1.2 |
| 2.1.4 문자 단축키 | A | 6.1.4 |
| 2.2.1 시간 조절 | A | 6.2.1 |
| 2.2.2 일시 정지, 정지, 숨기기 | A | 6.2.2 |
| 2.3.1 세 번 번쩍임 또는 임계값 이하 | A | 6.3.1 |
| 2.4.1 블록 건너뛰기 | A | 6.4.1 |
| 2.4.2 페이지 제목 | A | 6.4.2 |
| 2.4.3 초점 순서 | A | 6.1.2 |
| 2.4.4 링크 목적(맥락 안) | A | 6.4.3 |
| 2.4.5 여러 방법 | AA | WCAG 추가 2.4.5 |
| 2.4.6 제목과 레이블 | AA | 6.4.2, 7.3.2 |
| 2.4.7 초점 표시 | AA | 6.1.2 |
| 2.4.11 초점이 가려지지 않음(최소) | AA | WCAG 추가 2.4.11 |
| 2.5.1 포인터 제스처 | A | 6.5.1 |
| 2.5.2 포인터 취소 | A | 6.5.2 |
| 2.5.3 이름 속의 레이블 | A | 6.5.3 |
| 2.5.4 동작 작동 | A | 6.5.4 |
| 2.5.7 끌기 동작 | AA | 6.5.1 (KWCAG 6.5.1이 "끌기와 놓기"를 경로기반 동작에 포함합니다) |
| 2.5.8 누르는 영역의 크기(최소) | AA | 6.1.3 |
| 3.1.1 페이지 언어 | A | 7.1.1 |
| 3.1.2 부분 언어 | AA | WCAG 추가 3.1.2 |
| 3.2.1 초점을 받을 때 | A | 7.2.1 |
| 3.2.2 입력할 때 | A | 7.2.1 |
| 3.2.3 일관된 내비게이션 | AA | WCAG 추가 3.2.3 (7.2.2와 가깝습니다) |
| 3.2.4 일관된 식별 | AA | WCAG 추가 3.2.4 |
| 3.2.6 일관된 도움 | A | 7.2.2 |
| 3.3.1 오류 식별 | A | 7.3.1 |
| 3.3.2 레이블 또는 지시 | A | 7.3.2 |
| 3.3.3 오류 수정 제안 | AA | 7.3.1 |
| 3.3.4 오류 예방(법률, 금융, 데이터) | AA | WCAG 추가 3.3.4 |
| 3.3.7 중복 입력 | A | 7.3.4 |
| 3.3.8 접근 가능한 인증(최소) | AA | 7.3.3 |
| 4.1.2 이름, 역할, 값 | A | 8.2.1 |
| 4.1.3 상태 메시지 | AA | WCAG 추가 4.1.3 (8.2.1과 가깝습니다) |
| 4.1.1 구문 분석 (WCAG 2.2에서 삭제) | — | 8.1.1 (KWCAG에는 남아 있습니다) |

KWCAG에만 있는 항목: 5.4.4 콘텐츠 간의 구분, 6.4.4 고정된 참조 위치 정보, 8.1.1 마크업 오류 방지(WCAG 2.2에서 4.1.1이 삭제됨). axe에는 5.4.4·6.4.4를 확인하는 규칙이 없습니다.

## axe 규칙

규칙 id의 알파벳 순서입니다(axe의 `getRules()` 순서).

| axe 규칙 | axe 태그 | WCAG | KWCAG 2.2 | 비고 |
| --- | --- | --- | --- | --- |
| `accesskeys` | best-practice | — | 해당 없음(권고) | `accesskey` 값이 겹치지 않는지. 한 글자 단축키는 6.1.4와 함께 확인합니다 |
| `area-alt` | wcag2a | 2.4.4, 4.1.2 | 5.1.1, 6.4.3 | 이미지 맵의 링크 영역 |
| `aria-allowed-attr` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-allowed-role` | best-practice | — | 8.2.1 | best-practice |
| `aria-braille-equivalent` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-command-name` | wcag2a | 4.1.2 | 8.2.1 | `role=button`·`link`·`menuitem`의 이름 |
| `aria-conditional-attr` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-deprecated-role` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-dialog-name` | best-practice | — | 6.4.2, 8.2.1 | best-practice. 대화상자(레이어 팝업)에도 제목을 줍니다(KWCAG 6.4.2 (2)) |
| `aria-hidden-body` | wcag2a | 1.3.1, 4.1.2 | 8.2.1 | |
| `aria-hidden-focus` | wcag2a | 4.1.2 | 6.1.2, 8.2.1 | 보이지 않는(읽히지 않는) 요소에 초점이 갑니다(심사 오류 11-5) |
| `aria-input-field-name` | wcag2a | 4.1.2 | 7.3.2, 8.2.1 | |
| `aria-meter-name` | wcag2a | 1.1.1 | 5.1.1, 8.2.1 | |
| `aria-progressbar-name` | wcag2a | 1.1.1 | 5.1.1, 8.2.1 | |
| `aria-prohibited-attr` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-required-attr` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-required-children` | wcag2a | 1.3.1 | 8.2.1 | |
| `aria-required-parent` | wcag2a | 1.3.1 | 8.2.1 | |
| `aria-roledescription` | wcag2a, deprecated | 4.1.2 | 8.2.1 | deprecated, 기본 실행에서 꺼짐 |
| `aria-roles` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-tab-name` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-text` | best-practice | — | 8.2.1 | best-practice |
| `aria-toggle-field-name` | wcag2a | 4.1.2 | 7.3.2, 8.2.1 | |
| `aria-tooltip-name` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-treeitem-name` | best-practice | — | 8.2.1 | best-practice |
| `aria-valid-attr-value` | wcag2a | 4.1.2 | 8.2.1 | |
| `aria-valid-attr` | wcag2a | 4.1.2 | 8.2.1 | |
| `audio-caption` | wcag2a, deprecated | 1.2.1 | 5.2.1 | deprecated, 기본 실행에서 꺼짐. 오디오의 자막·대본은 사람이 확인합니다 |
| `autocomplete-valid` | wcag21aa | 1.3.5 | 7.3.4, WCAG 추가 1.3.5 | 값이 올바른 토큰인지만 확인합니다. 같은 정보를 다시 묻지 않는지(7.3.4)는 사람이 확인합니다 |
| `avoid-inline-spacing` | wcag21aa | 1.4.12 | WCAG 추가 1.4.12 | 인라인 `style`의 `!important` 간격만 확인합니다. 간격을 늘렸을 때 잘리는지는 사람이 확인합니다 |
| `blink` | wcag2a | 2.2.2 | 6.2.2 | 초당 3회 이상 깜빡이면 6.3.1도 확인합니다 |
| `button-name` | wcag2a | 4.1.2 | 5.1.1, 8.2.1 | 이미지·아이콘 버튼의 이름은 5.1.1로 확인합니다 |
| `bypass` | wcag2a | 2.4.1 | 6.4.1 | axe는 제목·랜드마크가 있어도 통과시킵니다. KWCAG는 맨 앞의 표시되는 건너뛰기 링크를 요구합니다(더 엄격) |
| `color-contrast-enhanced` | wcag2aaa | 1.4.6 | 해당 없음(권고) | AAA(7:1), 기본 실행에서 꺼짐 |
| `color-contrast` | wcag2aa | 1.4.3 | 5.4.3 | KWCAG의 "화면 확대가 가능하면 3:1" 예외는 사용하지 않습니다(WCAG가 더 엄격) |
| `css-orientation-lock` | wcag21aa, experimental | 1.3.4 | WCAG 추가 1.3.4 | experimental, 기본 실행에서 꺼짐 |
| `definition-list` | wcag2a | 1.3.1 | 8.1.1 | WCAG 1.3.1. 요소의 포함 관계 오류 |
| `dlitem` | wcag2a | 1.3.1 | 8.1.1 | WCAG 1.3.1. 요소의 포함 관계 오류 |
| `document-title` | wcag2a | 2.4.2 | 6.4.2 | 제목이 있는지만 확인합니다. 페이지마다 다른지·내용에 맞는지는 KWCAG가 더 엄격합니다 |
| `duplicate-id-active` | wcag2a-obsolete, deprecated | 4.1.1 | 8.1.1 | deprecated, 기본 실행에서 꺼짐. WCAG 2.2는 4.1.1을 없앴지만 KWCAG 8.1.1은 `id` 중복을 금지합니다. KWCAG 보고에는 활성화해서 실행합니다 |
| `duplicate-id-aria` | wcag2a | 4.1.2 | 8.1.1, 8.2.1 | |
| `duplicate-id` | wcag2a-obsolete, deprecated | 4.1.1 | 8.1.1 | deprecated, 기본 실행에서 꺼짐. `duplicate-id-active`와 같은 이유로 활성화해서 실행합니다 |
| `empty-heading` | best-practice | — | 6.4.2 | best-practice |
| `empty-table-header` | best-practice | — | 5.3.1 | best-practice |
| `focus-order-semantics` | best-practice, experimental | — | 해당 없음(권고) | experimental, 기본 실행에서 꺼짐 |
| `form-field-multiple-labels` | wcag2a | 3.3.2 | 7.3.2 | 레이블은 1:1로 연결합니다 |
| `frame-focusable-content` | wcag2a | 2.1.1 | 6.1.1 | |
| `frame-tested` | best-practice, review-item | — | 해당 없음(권고) | 프레임 안을 검사하지 못했다는 알림(review-item) |
| `frame-title-unique` | wcag2a | 4.1.2 | 6.4.2 | |
| `frame-title` | wcag2a | 4.1.2 | 6.4.2 | 빈 프레임에도 제목을 줍니다(KWCAG 6.4.2 (3)) |
| `heading-order` | best-practice | — | 6.4.2 | best-practice. 단계를 건너뛰었다고 곧 KWCAG 위반은 아닙니다 |
| `hidden-content` | best-practice, experimental, review-item | — | 해당 없음(권고) | experimental, review-item, 기본 실행에서 꺼짐 |
| `html-has-lang` | wcag2a | 3.1.1 | 7.1.1 | |
| `html-lang-valid` | wcag2a | 3.1.1 | 7.1.1 | |
| `html-xml-lang-mismatch` | wcag2a | 3.1.1 | 7.1.1 | |
| `identical-links-same-purpose` | wcag2aaa | 2.4.9 | 해당 없음(권고) | AAA(2.4.9), 기본 실행에서 꺼짐. KWCAG 6.4.3 (라)의 권장과 가깝습니다 |
| `image-alt` | wcag2a | 1.1.1 | 5.1.1 | 있는지만 확인합니다. 뜻을 전하는지는 사람이 확인합니다 |
| `image-redundant-alt` | best-practice | — | 5.1.1 | best-practice. 같은 정보를 거듭 읽히지 않습니다(KWCAG 5.1.1 (5)) |
| `input-button-name` | wcag2a | 4.1.2 | 8.2.1 | |
| `input-image-alt` | wcag2a | 1.1.1, 4.1.2 | 5.1.1 | |
| `label-content-name-mismatch` | wcag21a | 2.5.3 | 6.5.3 | 표시되는 글자가 이름에 들어 있는지. 아이콘만 있는 요소는 확인하지 않습니다 |
| `label-title-only` | best-practice | — | 7.3.2 | best-practice. `title`만으로 레이블을 주지 않습니다(심사지침 29-1은 `title`도 인정하지만 KASL은 표시되는 레이블을 사용합니다) |
| `label` | wcag2a | 4.1.2 | 7.3.2 | |
| `landmark-banner-is-top-level` | best-practice | — | 해당 없음(권고) | best-practice |
| `landmark-complementary-is-top-level` | best-practice, deprecated | — | 해당 없음(권고) | deprecated, 기본 실행에서 꺼짐 |
| `landmark-contentinfo-is-top-level` | best-practice | — | 해당 없음(권고) | best-practice |
| `landmark-main-is-top-level` | best-practice | — | 해당 없음(권고) | best-practice |
| `landmark-no-duplicate-banner` | best-practice | — | 해당 없음(권고) | best-practice |
| `landmark-no-duplicate-contentinfo` | best-practice | — | 해당 없음(권고) | best-practice |
| `landmark-no-duplicate-main` | best-practice | — | 해당 없음(권고) | best-practice |
| `landmark-one-main` | best-practice | — | 해당 없음(권고) | best-practice. 6.4.1의 건너뛰기 링크가 갈 본문 영역 |
| `landmark-unique` | best-practice | — | 해당 없음(권고) | best-practice |
| `link-in-text-block` | wcag2a | 1.4.1 | 5.4.1 | 문장 속 링크를 색만으로 구분하지 않습니다 |
| `link-name` | wcag2a | 2.4.4, 4.1.2 | 6.4.3, 5.1.1 | 이름이 있는지만 확인합니다. 목적이 드러나는지는 사람이 확인합니다. 이미지 링크의 대체 텍스트는 5.1.1 |
| `list` | wcag2a | 1.3.1 | 8.1.1 | WCAG 1.3.1. 요소의 포함 관계 오류 |
| `listitem` | wcag2a | 1.3.1 | 8.1.1 | WCAG 1.3.1. 요소의 포함 관계 오류 |
| `marquee` | wcag2a | 2.2.2 | 6.2.2 | |
| `meta-refresh-no-exceptions` | wcag2aaa | 2.2.4, 3.2.5 | 해당 없음(권고) | AAA, 기본 실행에서 꺼짐 |
| `meta-refresh` | wcag2a | 2.2.1 | 6.2.1, 7.2.1 | 자동으로 변경되거나 넘어가는 페이지 |
| `meta-viewport-large` | best-practice | — | 해당 없음(권고) | best-practice |
| `meta-viewport` | wcag2aa | 1.4.4 | WCAG 추가 1.4.4 | 확대를 차단하지 않습니다 |
| `nested-interactive` | wcag2a | 4.1.2 | 8.2.1 | 누르는 요소 안의 누르는 요소. 6.1.1도 함께 확인합니다 |
| `no-autoplay-audio` | wcag2a | 1.4.2 | 5.4.2 | KWCAG는 3초 미만만 허용합니다(3초 이상은 제어 수단) |
| `object-alt` | wcag2a | 1.1.1 | 5.1.1 | |
| `p-as-heading` | wcag2a, experimental | 1.3.1 | 6.4.2 | experimental, 기본 실행에서 꺼짐 |
| `page-has-heading-one` | best-practice | — | 6.4.2 | best-practice. KASL은 페이지마다 `<h1>` 하나를 규칙으로 둡니다 |
| `presentation-role-conflict` | best-practice | — | 8.2.1 | best-practice |
| `region` | best-practice | — | 해당 없음(권고) | best-practice. 모든 내용이 랜드마크 안에 있는지 |
| `role-img-alt` | wcag2a | 1.1.1 | 5.1.1 | |
| `scope-attr-valid` | best-practice | — | 5.3.1 | best-practice |
| `scrollable-region-focusable` | wcag2a | 2.1.1, 2.1.3 | 6.1.1 | 스크롤되는 영역도 키보드로 스크롤할 수 있어야 합니다 |
| `select-name` | wcag2a | 4.1.2 | 7.3.2 | |
| `server-side-image-map` | wcag2a | 2.1.1 | 6.1.1 | |
| `skip-link` | best-practice | — | 6.4.1 | best-practice. 건너뛰기 링크의 목적지가 있는지만 확인합니다 |
| `summary-name` | wcag2a | 4.1.2 | 8.2.1 | |
| `svg-img-alt` | wcag2a | 1.1.1 | 5.1.1 | |
| `tabindex` | best-practice | — | 6.1.2 | best-practice. 양수 `tabindex`는 초점 순서를 흐트러뜨립니다 |
| `table-duplicate-name` | best-practice | — | 5.3.1 | best-practice. 표 제목과 요약을 같은 글로 작성하지 않습니다 |
| `table-fake-caption` | experimental, wcag2a | 1.3.1 | 5.3.1 | experimental, 기본 실행에서 꺼짐 |
| `target-size` | wcag22aa | 2.5.8 | 6.1.3 | 기본 실행에서 꺼짐. axe는 간격 예외(24px 원)와 문장 속 링크 예외를 인정하지만 KASL은 간격과 관계없이 24×24px을 지킵니다. 심사지침에는 문장 속 링크 예외가 없어 그 크기는 사람이 확인합니다 |
| `td-has-header` | experimental, wcag2a | 1.3.1 | 5.3.1 | experimental, 기본 실행에서 꺼짐 |
| `td-headers-attr` | wcag2a | 1.3.1 | 5.3.1 | |
| `th-has-data-cells` | wcag2a | 1.3.1 | 5.3.1 | |
| `valid-lang` | wcag2aa | 3.1.2 | WCAG 추가 3.1.2 | 본문 안의 다른 언어 부분 |
| `video-caption` | wcag2a | 1.2.2 | 5.2.1 | 자막이 있는지만 확인합니다. 대본만 있는 동영상은 KWCAG는 통과지만 WCAG 1.2.2는 자막을 요구합니다 |
