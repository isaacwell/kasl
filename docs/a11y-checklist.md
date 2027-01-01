# 접근성 점검표 (항목별: 자동 검사 / 사람 확인)

KASL의 접근성 요구를 KWCAG 2.2 검사항목별로 "자동 검사가 보는 것"과 "사람이 봐야 하는 것"으로 나눈 표입니다. KWCAG에 없는 WCAG 2.2 AA 기준은 아래 "WCAG 추가 기준"에 WCAG 번호로 덧붙였습니다. 데모 사이트 전체 범위 점검과, 사이트를 내기 전 점검의 바탕으로 사용합니다.

| 항목 | 내용 |
| --- | --- |
| 기준 | 항목 번호와 이름은 「한국형 웹 콘텐츠 접근성 지침 2.2」(KS X OT0003:2022, 2022-12-28 개정) 원문의 것입니다(2026-12-01 대조: 번호 33개와 지침 14개 묶음이 원문과 맞고, 이름은 원문 표 2~5의 이름). 심사 기준 값(누르는 크기 PC 17×17px·모바일 24×24px, 세션 연장 10회·10배 등)은 표준이 아니라 「웹 접근성 품질인증기관 표준심사 지침」(2024.12, 2025-01-01 시행)의 값이며, 2026-12-03에 그 원문과 NIA 「웹 접근성을 고려한 콘텐츠 제작기법 2.2 개정판」(2025-03)으로 다시 대조했습니다. 인증 신청 전에 그때의 버전으로 다시 확인합니다. WCAG 2.2 AA와는 2026-12-02에 원문으로 대조했습니다: 두 기준이 다르면 더 엄격한 값을 사용합니다. axe 규칙의 KWCAG 번호는 `a11y-axe-kwcag.md` |
| 대상 | KASL 저장소의 코어 관리자 화면과 데모 사이트. 사이트는 자기 화면으로 같은 표를 채웁니다 |
| 판정 | 이 문서는 판정이 아닙니다. 판정은 사람이 보조기기로 확인한 뒤 `a11y-review` 스킬이 만든 점검표(`docs/a11y/YYYY-MM-DD-<범위>.md`)에 기록합니다 |
| 자동 검사의 한계 | 아래 "자동 검사" 열에는 **그 검사가 실제로 있는 파일**만 기재했습니다. 자동 검사가 통과해도 그 항목이 지켜졌다는 뜻이 아닙니다. 문구, 순서, 의미, 깜빡임은 사람이 확인합니다 |

## 자동 검사가 도는 곳

| 묶음 | 위치 | 실행 | 엔진·테마 |
| --- | --- | --- | --- |
| 린트 | `frontend/packages/kasl-config/config/eslint.js`(`jsx-a11y` 엄격, `kasl/no-raw-color`, `kasl/no-hardcoded-text`, 입력란의 placeholder 금지 `kasl/no-placeholder`), `config/stylelint.js`(`outline: none` 금지) | `./kasl-repo build frontend`(`./kasl-repo build`에서도) | — |
| 토큰 대비 | `frontend/packages/kasl/src/theme/contrast.ts`, 명령 `kasl-contrast`, 테스트 `test/contrast.test.ts` | 코어는 `npm run build`의 `contrast`(`styles/admin-tokens.css`), 사이트는 `kasl()` 플러그인(기본 토큰 뒤에 `src/ui/tokens.css`를 합쳐 검사). 여러 파일을 합친 값은 `kasl-contrast --merge` | 밝은·어두운 테마, 대비 증가 값, 초점 표시 3:1 |
| 타입·빌드 검사 | 라우트의 제목·`render` 선언은 타입(`src/routing/routes.ts`의 `PublicRoute`)이 강제하고, 빌드(`src/vite/`)가 공개 앱 HTML 템플릿의 `<html lang>`과 프리렌더 결과를 확인합니다 | `./kasl-repo build frontend` | — |
| 부품 단위 테스트 | `frontend/packages/kasl/test/`(`headless-a11y.test.tsx`, `headless-parts.test.tsx`, `router-shell.test.tsx`, `session.test.tsx`, `public-form.test.tsx`, `editor-rules.test.ts` 등) | `./kasl-repo build frontend` | jsdom |
| 코어 화면 E2E (가짜 API) | `frontend/packages/kasl/e2e/*.spec.ts`. axe는 `src/testing/axe.ts`(`@isaacwell/kasl/testing/axe`)의 `expectNoViolations`(위반 0건). 데모와 사이트도 같은 것을 사용합니다. 주문·결제 모듈의 화면은 `commerce.spec.ts`(구매자), `commerce-admin.spec.ts`(관리자), `commerce-subscription.spec.ts`(정기 결제)가 확인합니다 | `./kasl-repo test ui core` | Chromium, Firefox, WebKit(Playwright의 Linux 빌드). 화면마다 밝은·어두운 테마 |
| 데모 화면 E2E (가짜 API) | `examples/demo-site/frontend/e2e/*.spec.ts`(관리자), `e2e/public/*.spec.ts`(공개: 빌드 결과를 첫 HTML과 같은 방식으로 내주는 서버) | `./kasl-repo test ui demo` | Chromium, Firefox, WebKit(Playwright의 Linux 빌드). 밝은·어두운 테마 |
| 새 사이트의 실제 서버 E2E | 사이트의 `frontend/e2e/real/site.spec.ts`(원본은 `tools/kasl-new-site/src/main/site-template/`). axe는 `expectNoViolationsInThemes` | 사이트에서 `./kasl test e2e`(사이트 CI에는 없습니다), KASL 저장소에서는 `./kasl-repo test new-site` | Chromium, Firefox. 밝은 테마, 어두운 테마가 있는 화면은 둘 다 |
| 서버 쪽 콘텐츠 규칙 | `backend/kasl-core/src/test/java/dev/isaacwell/kasl/html/HtmlSanitizerTest.java`·`ColorContrastTest.java`, `…/files/HtmlBodiesTest.java`·`PublicImagesTest.java`, 계약 테스트(`kasl-test`) | `./kasl-repo build backend` | — |

아직 없는 자동 검사(요구 사항으로 정했으나 구현되지 않았습니다):

| 없는 것 | 영향 |
| --- | --- |
| 실제 Safari | 화면 E2E와 실제 서버 E2E를 Playwright의 WebKit(Linux 빌드, 컨테이너)으로 실행합니다(`./kasl-repo test ui`, `./kasl-repo test e2e demo`에 `--project=webkit`이나 `--all-engines`). 이 빌드는 macOS·iOS의 Safari와 같지 않습니다(예: 버튼을 눌렀을 때의 초점). Safari 계열은 사람이 실기기로 확인합니다 |
| HTML 검사기(마크업 오류, 8.1.1) | 도구가 없습니다. axe의 규칙과 프리렌더 검사로 일부만 확인합니다 |
| 지원 범위 밖 CSS·JS 기능의 린트(Baseline) | 도구가 없습니다 |
| 운영 사이트의 정기 axe 순회 | 없습니다 |
| 사이트(템플릿으로 만든 것)의 화면별 E2E | 사이트의 `./kasl test e2e`는 첫 화면·소개·관리자 화면 몇 곳과 사이트가 목록에 추가한 화면의 axe만 확인합니다. 사이트 CI에 없어 직접 실행합니다. 사이트의 화면은 데모 샘플의 검사를 물려받지 않습니다 |
| 결제대행 업체의 결제창 | 업체가 제공하는 화면이라 KASL이 검사하지 않습니다. 사이트를 공개하기 전에 키보드와 화면 낭독기로 결제를 끝까지 진행할 수 있는지 사람이 확인하고, 문제가 있으면 업체에 알립니다 |
| 실제 서버 E2E(`./kasl-repo test e2e demo`)의 axe | 몇 화면만 확인합니다(처리방침, 만 14세 미만 가입, 데모의 상점과 주문·결제·청약철회·환급·정기 결제 화면). 화면 전체의 axe와 구조 스냅샷은 가짜 API의 E2E가 확인합니다 |

## 항목별

"자동 검사"에 기재된 테스트 이름은 그 파일의 `test(…)`·`it(…)` 제목입니다.

| 번호 | 항목 | 자동 검사로 확인하는 것 (어느 테스트가) | 사람이 봐야 하는 것 (어떻게) |
| --- | --- | --- | --- |
| 5.1.1 | 적절한 대체 텍스트 제공 | 저장 규칙: `HtmlBodiesTest`·`PublicImagesTest`(설명 상태 없는 이미지의 거부), 계약 테스트(설명 요청 이미지가 있는 글의 공개 거부). 화면: `e2e/upload.spec.ts` "설명 상태를 키보드로 고른다: … 파일 이름은 거부한다", `e2e/editor.spec.ts` "키보드로 올리고 설명을 고른다. 파일 이름은 거부…", `e2e/content.spec.ts` "공개 글: 제목 구조, 이미지의 대체 텍스트, 표 제목, 새 창 알림, 대본이 출력본 그대로 그려진다". axe(이미지에 `alt`가 있는지) | 대체 텍스트가 **뜻을 전하는지**(axe는 있는지만 확인합니다). 글자나 도표가 있는 이미지의 "이미지 내용을 글로 입력"이 글자와 도표의 내용을 모두 담는지. 장식용으로 표시한 이미지가 정말 장식인지. 화면 낭독기로 샘플 글과 팝업존 카드를 읽습니다 |
| 5.2.1 | 자막 제공 | `HtmlSanitizerTest`(제목·소리 종류·자막 확인·화면 해설 방법·대본 규칙의 저장 거부), `HtmlBodiesTest`(해설판 링크, 배경 음악 알림, "화면 해설 필요 없음" 감사 기록), `test/editor-video-dialog.test.tsx`, `e2e/editor.spec.ts`(키보드로 동영상 추가, 점검 목록에서 대화상자 열기), `e2e/content.spec.ts` "공개 글: … 대본이 출력본 그대로 그려진다"(해설판 링크 포함), axe `video-caption`(자막 트랙이 있는지) | 자막·대본의 내용이 동영상과 맞는지(대사, 말하는 사람, 효과음·음악, 화면에만 표시되는 글), 자동 생성 자막이면 검토했는지, 대본이 동영상 바로 아래에 보이는지. 심사지침의 "대본과 영상은 동기화"(지금 대본은 재생 위치를 표시하지 않습니다. 남은 구현입니다). WCAG 기준: 소리가 있는 동영상에 **자막**이 있는지(대본만으로는 WCAG 1.2.2 미달), 소리로 전해지지 않는 화면 정보에 화면 해설이 있는지(WCAG 1.2.5). 관리자가 "해설 필요 없음(중요한 정보가 모두 소리로 전해짐)"을 선택한 동영상(감사 로그 `file.video.description-not-needed`)을 실제로 시청해 그 선택이 맞는지 |
| 5.3.1 | 표의 구성 | `HtmlSanitizerTest`·`test/editor-rules.test.ts` "구조를 본다: 표 제목과 제목 칸, 표 안의 표, …", `e2e/editor.spec.ts` "키보드만으로 표 만들기, 칸 이동, 마지막 칸의 Tab은 새 행, 병합, 제목 편집", 코어 표 부품은 `e2e/styleguide.spec.ts`의 axe | 표 제목과 요약이 내용에 맞는지, 병합한 표를 화면 낭독기가 제목 셀과 함께 읽는지 |
| 5.3.2 | 콘텐츠의 선형구조 | 화면 구조 스냅샷이 순서를 고정합니다: `e2e/public/layout.spec.ts` "첫 화면: 머리글, 주 메뉴, 본문, 푸터의 순서와 이름", 관리자 화면의 `toMatchAriaSnapshot`(코어 `e2e/*.spec.ts`, 데모 `e2e/example-*.spec.ts`). 메뉴 계층: `test/headless-parts.test.tsx` "2단계 이상은 ul > li > ul 계층으로 그리고…" | 화면 낭독기로 처음부터 끝까지 읽어 순서가 뜻에 맞는지. CSS를 비활성화하고 읽기. 스냅샷은 "바뀌지 않았다"만 보므로 처음 정한 순서가 맞는지는 사람이 확인합니다 |
| 5.3.3 | 명확한 지시사항 제공 | 없음 | 문구 사전(코어 `src/i18n/messages/`, 사이트 `src/i18n.ts`와 `src/features/*/messages.ts`)과 고정 페이지 글에서 "오른쪽", "빨간", "위의" 같은 지시를 찾습니다 |
| 5.4.1 | 색에 무관한 콘텐츠 인식 | 직접 확인하는 검사는 없습니다. 관련: `test/headless-parts.test.tsx`의 `aria-current`, `e2e/styleguide.spec.ts` "메뉴: 이동하면 … 지금 위치가 표시된다", `e2e/content.spec.ts` "… 상태가 글자와 aria-live로 전해지고…" | 오류·필수·지금 위치·선택 상태가 색 말고 글자·굵기·밑줄·아이콘으로도 구분되는지. 화면을 흑백으로 변경해 확인합니다. 본문 링크의 밑줄 |
| 5.4.2 | 자동 재생 금지 | `test/headless-parts.test.tsx`의 동영상·오디오 부품(자동 재생이면 무음) | 고정 페이지에 추가한 동영상·오디오, 바깥 동영상(삽입)이 소리 없이 시작하는지 |
| 5.4.3 | 텍스트 콘텐츠의 명도 대비 | 토큰 대비: `test/contrast.test.ts`("두 테마 모두 기준을 넘으면 통과다", "어두운 테마만 미달이어도 실패다", "초점 표시는 3:1이 기준이다", "대비 증가에서 바뀐 값도 검사한다")와 빌드의 대비 검사. 본문 글자 색: `ColorContrastTest`, `e2e/editor.spec.ts` "대비가 모자란 색은 적용되지 않고…", `test/editor-rules.test.ts` "어두운 테마용 밝기 보정". axe의 대비 규칙(밝은·어두운 테마, `e2e/styleguide.spec.ts` "대비 증가 설정(prefers-contrast: more)에서도 위반이 없다") | 토큰에 선언하지 않은 조합(선언한 조합만 계산합니다), 이미지 속 글자, 겹쳐진 배경 위의 글자. Colour Contrast Analyser로 잽니다(표준: 4.5:1, 18pt 또는 굵은 14pt 이상은 3:1. 이미지 속 글자는 굵기와 관계없이 24px 미만이면 4.5:1. 값은 반올림하지 않습니다) |
| 5.4.4 | 콘텐츠 간의 구분 | 없음 | 이웃한 콘텐츠가 테두리·간격·배경으로 구분되는지 눈으로 확인합니다(두 테마, Windows 대비 테마) |
| 6.1.1 | 키보드 사용 보장 | 키보드 시나리오: 코어 `e2e/styleguide.spec.ts` "키보드 시나리오", `e2e/auth.spec.ts` "키보드만으로: 링크 설정 → 로그인 → 패스키 관리 → 로그아웃", `e2e/content.spec.ts` "키보드만으로: …"(공개·숨김·예약·저장·순서 변경), `e2e/upload.spec.ts` "기준점을 화살표 키로 고른다", `e2e/editor.spec.ts`, `e2e/commerce.spec.ts` "키보드만으로 주문을 확인한다: 선택하지 않은 확인란으로 초점이 가고, 모두 선택하면 확정된다", `e2e/commerce-admin.spec.ts` "키보드만으로 청약철회를 수락한다: 수락과 근거를 선택하고 금액을 입력하면 상세로 이동한다", `e2e/commerce-subscription.spec.ts` "키보드만으로 목록에서 해지까지 진행한다: 추가 확인 없이 끝나고 결과로 초점이 간다". 데모 `e2e/public/example-post.spec.ts` "쪽 이동(키보드)", "검색(키보드)", `e2e/public/contact.spec.ts` "보내기 (키보드만으로)", `e2e/public/popup-zone.spec.ts` "키보드만으로: 정지, 이전, 다음, 전체 보기" | 시나리오에 없는 화면과 동작. 모든 공개 화면과 관리자 주요 화면을 키보드만으로 끝까지. 스크롤되는 영역의 키보드 스크롤 |
| 6.1.2 | 초점 이동과 표시 | `stylelint`의 `outline` 금지, 대비 검사의 초점 표시 3:1. 초점 이동: `test/router-shell.test.tsx`("제목을 바꾸고 본문 `<h1>`으로 초점을 옮기고…", "로딩 중에는 제목만 바꾸고 초점을 옮기지 않는다", "초점이 `<h1>`을 떠나면 tabindex를 지운다"), `test/headless-a11y.test.tsx`의 `Dialog`("Tab과 Shift+Tab이 대화상자 안에서 돈다", "Esc로 닫으면 … 초점이 연 버튼으로 돌아간다"), `e2e/public/layout.spec.ts` "주 메뉴로 이동하면 제목이 바뀌고 초점이 새 페이지의 제목으로 간다", `e2e/styleguide.spec.ts` "Windows 대비 테마(forced-colors)에서 버튼 테두리와 초점 표시가 남는다" | 초점 표시가 모든 요소에서 **눈에 보이는지**(두 테마), Tab 순서가 논리적인지, 보이지 않는 요소로 초점이 가지 않는지. `<h1>` 초점 방식이 심사에서 인정되는지는 인증기관에 확인할 것으로 남아 있습니다(아래 "원문 확인 결과와 남은 것") |
| 6.1.3 | 조작 가능 | 누르는 크기: `e2e/styleguide.spec.ts`·`e2e/content.spec.ts` "누르는 요소는 24×24px 이상이다 (화면 폭 …px)", `e2e/editor.spec.ts` "도구 모음의 버튼은 24×24px 이상이다", 데모 `e2e/public/layout.spec.ts` "누르는 요소는 24×24px 이상이다"(`e2e/public/helpers.ts`의 `smallTargets`: 문장 속 링크는 제외합니다). axe `target-size`(WCAG 2.5.8, 모든 axe 검사에서 활성화합니다. 간격 예외를 인정하므로 24×24px 검사보다 느슨합니다) | 검사한 화면 밖의 화면, 붙은 컨트롤 사이의 1px 간격, 실제 휴대폰에서 누르기(표준은 대각선 6.0mm 이상과 안쪽 여백 1px, 17·24px은 심사지침의 값). **문장 속 링크**: 자동 검사에서 빠지지만 심사지침에는 예외가 없으므로 PC 17×17px 이상인지 재고, 모바일 24×24px은 인증기관의 측정 방법을 따릅니다 |
| 6.1.4 | 문자 단축키 | 직접 확인하는 검사는 없습니다. 관련: `e2e/editor.spec.ts` "단축키 도움말(Alt+0)…" | 코드에서 한 글자 단축키(조합 키 없는 `keydown`)를 찾습니다. 사이트가 추가한 화면 포함 |
| 6.2.1 | 응답시간 조절 | `test/session.test.tsx`("13분에 aria-live로 예고만 한다", "14분에 경고 대화상자를 띄우고…", "[계속 작업]을 한 번 누르면…", "15분에 만료를 알리고, 버튼을 눌렀을 때만 로그인 화면으로 간다"), `e2e/auth.spec.ts`의 "세션", 데모 `e2e/public/member.spec.ts` "만료 1분 전에 경고 대화상자가 뜨고 [계속 이용] 한 번으로 연장된다". 인증 코드의 입력 시간: `test/code-step.test.tsx`(8분 예고, 9분 경고와 초점, [닫기], 연장 뒤 새 기한, 다 사용한 코드), 데모 `e2e/public/member.spec.ts` "인증 코드의 입력 시간", 백엔드 `MemberSignupLoginTest`·`MemberEmailChangeTest`의 연장(10번, 100분, 기한, 횟수 제한, 감사 기록). 관리자 복구의 제한 세션: `test/recovery-timer.test.tsx`(13분 예고, 14분 경고와 초점, [닫기]·Esc, 연장 뒤 새 시각, 다 사용한 경우), `e2e/account.spec.ts`(키보드 연장, 경고의 axe), 백엔드 `AdminRecoveryTest`의 연장(15분, 10번, 165분, 제한 세션에서만, 감사 기록) | 화면 낭독기로 예고와 경고가 작업을 끊지 않고 읽히는지. 자동으로 넘어가는 페이지가 없는지. 알림이 자동으로 사라지지 않는지. 인증 코드 화면에서 남은 시간·연장 안내가 읽히고, 경고에서 Space·Enter 한 번으로 연장되는지(코드 하나에 10번, 처음부터 100분). 로그인 화면에서 비활동 만료 시간의 안내가 로그인 전에 읽히는지. 관리자 복구 뒤의 제한 세션에서 남은 시간·연장 안내가 읽히고 경고에서 한 번으로 연장되는지(10번, 시작부터 165분) |
| 6.2.2 | 정지 기능 제공 | `test/headless-parts.test.tsx`의 `Carousel`("정지·이전·다음 버튼을 항상 그리고…", "마우스가 올라가면 멈추고…", "안에 초점이 있는 동안 멈추고…", "\"움직임 줄이기\" 설정이면 자동으로 넘기지 않는다")와 `PopupZone`, `e2e/styleguide.spec.ts` "캐러셀: 초점이 들어가면 멈추고, 정지·이전·다음 버튼이 동작한다", 데모 `e2e/public/popup-zone.spec.ts` | 사이트가 직접 추가한 움직이는 콘텐츠(배경 동영상, 흐르는 글)에 정지·이전·다음이 있는지 |
| 6.3.1 | 깜빡임과 번쩍임 사용 제한 | 없음 | 고정 페이지의 애니메이션과 동영상에 초당 3~50회 깜빡이거나 번쩍이는 부분이 없는지 눈으로 확인합니다. KWCAG는 3~50회, WCAG는 3회 초과를 제한하므로 **초당 3회부터** 없는지 확인합니다 |
| 6.4.1 | 반복 영역 건너뛰기 | `test/headless-a11y.test.tsx` "누르면 주소를 바꾸지 않고 초점을 본문으로 옮긴다", `e2e/styleguide.spec.ts` "건너뛰기 링크: 맨 앞에 있고 누르면 초점이 본문으로 간다", 데모 `e2e/public/layout.spec.ts` "맨 앞에 있고, 누르면 초점이 본문으로 간다" | 화면 낭독기와 키보드로 실제로 건너뛰어지는지(센스리더, NVDA) |
| 6.4.2 | 제목 제공 | 타입 검사: 제목이나 `render`가 누락된 라우트는 타입 오류입니다(`test/routes.test.ts` "제목이나 render가 빠진 공개 라우트는 타입 오류다"). `test/router-shell.test.tsx`("제목을 \"페이지 제목 - 사이트명\"으로 맞추고…", "`<title>` 요소를 따로 그리지 않는다"). 데모 `e2e/public/first-html.spec.ts` "…제목이 서버가 낸 것과 같고…", "2쪽: 제목에 쪽 번호가 붙고 서버가 낸 제목과 같다". 계약 테스트의 첫 HTML. axe의 제목·헤딩 규칙 | 제목이 그 페이지의 내용을 가리키는지, 콘텐츠 블록마다 헤딩이 있는지. 검색어·페이지 번호가 다른 목록의 제목이 서로 다른지 |
| 6.4.3 | 적절한 링크 텍스트 | `e2e/editor.spec.ts` "링크: 뜻 없는 문구는 경고, 새 창 표시, 받지 않는 주소는 거부", `test/editor-document.test.ts` "링크: 문구가 주소(URL)뿐이면 경고…", axe의 링크 이름 규칙(이름이 있는지) | 링크 문구만 읽어도 목적지가 드러나는지. 관리자가 작성한 본문의 링크 |
| 6.4.4 | 고정된 참조 위치 정보 | 해당 없음(전자출판 문서를 다루지 않습니다) | 전자출판 문서를 다루게 되면 다시 확인합니다 |
| 6.5.1 | 단일 포인터 입력 지원 | `test/headless-parts.test.tsx` "스와이프로도 넘어간다 (버튼이 대안이다)", 순서 변경의 버튼(`e2e/styleguide.spec.ts` "순서 바꾸기: 위로 버튼으로 옮기면…") | 사이트가 추가한 지도·갤러리·슬라이더에 탭·클릭 대안이 있는지 |
| 6.5.2 | 포인터 입력 취소 | 없음 | 누를 때가 아니라 뗄 때 실행되는지(누른 채 밖으로 끌어 떼면 취소되는지) 마우스와 터치로 확인합니다 |
| 6.5.3 | 레이블과 네임 | axe의 이름 규칙. `e2e/editor.spec.ts`의 도구 모음(기능 이름) | 표시되는 글자가 접근 가능한 이름에 들어 있는지 음성 명령이나 화면 낭독기로 확인합니다 |
| 6.5.4 | 동작기반 작동 | 없음 | 기기 흔들기·기울이기에 반응하는 코드가 없는지 코드에서 찾습니다 |
| 7.1.1 | 기본 언어 표시 | 빌드: 공개 앱 HTML 템플릿에 `<html lang>`이 없으면 실패(`test/vite-checks.test.ts` "`<html lang>`이 없으면 문제다"), `test/router-shell.test.tsx` "`<html lang>`을 라우트의 언어로 맞춘다", 데모 `e2e/public/layout.spec.ts` "같은 주소의 영어판으로 가고 문서의 언어와 제목이 바뀐다", axe의 `lang` 규칙 | 본문 안의 다른 언어 부분에 `lang`이 지정됐는지(관리자가 에디터에서 지정합니다) |
| 7.2.1 | 사용자 요구에 따른 실행 | `e2e/styleguide.spec.ts`·데모 `e2e/public/popup-zone.spec.ts` "페이지를 열 때 화면을 가리는 대화상자가 없다", 새 창 알림: `e2e/content.spec.ts` "공개 글: … 새 창 알림…" | 초점·선택·입력만으로 화면이 변경되거나 이동하지 않는지. 새 창 링크의 알림이 화면 낭독기에 읽히는지 |
| 7.2.2 | 찾기 쉬운 도움 정보 | 데모 `e2e/public/layout.spec.ts`의 화면 구조 스냅샷(푸터의 연락처와 링크 순서) | 연락처·문의·도움말이 모든 페이지의 같은 자리, 같은 마크업 순서에 있는지 |
| 7.3.1 | 오류 정정 | `test/public-form.test.tsx` "빈 폼: 칸 옆에 원인과 고칠 방법을 보이고, 첫 오류 칸으로 초점을 옮기며…", `e2e/styleguide.spec.ts` "폼: 오류가 있으면 첫 오류 칸으로 초점이 가고 입력값이 남는다", `e2e/content.spec.ts`의 저장 오류, `e2e/commerce-admin.spec.ts` "남은 금액을 넘는 환급은 입력란에 오류를 연결하고 초점을 옮긴다", 데모 `e2e/public/contact.spec.ts` "비우고 보내면 칸 옆에 고칠 방법이 나오고…" | 오류 문구가 원인과 수정할 방법을 알려 주는지, 화면 낭독기가 오류를 읽는지 |
| 7.3.2 | 레이블 제공 | ESLint `jsx-a11y`, axe의 레이블 규칙, `test/public-form.test.tsx` "항목 여섯 종류를 정의의 순서대로 그리고, 입력마다 보이는 레이블이 하나씩 있다" | 레이블이 그 입력란의 뜻을 전하는지. 사이트가 만든 폼 |
| 7.3.3 | 접근 가능한 인증 | 데모 `e2e/public/member.spec.ts` "붙여넣기를 막지 않고, 보기 전환이 되며, 규칙과 오류가 칸에 이어져 읽힌다". CAPTCHA는 코드에 없습니다 | 실제 비밀번호 관리자의 자동 채움, 메일의 링크·번호 붙여넣기, 실제 패스키 기기(Windows Hello, iCloud 키체인, 보안 키) |
| 7.3.4 | 반복 입력 정보 | `test/public-form.test.tsx` "브라우저가 채워 줄 수 있게 autocomplete와 글자 수 상한을 준다 (KWCAG 7.3.4)" | 한 흐름 안에서 같은 정보를 다시 묻지 않는지 |
| 8.1.1 | 마크업 오류 방지 | HTML 검사기는 없습니다. 일부만: axe의 `duplicate-id`·`duplicate-id-active`(WCAG 2.2에서 4.1.1이 없어져 axe가 기본으로 비활성화하는 규칙을 모든 axe 검사에서 활성화합니다)와 `duplicate-id-aria`, `list`·`listitem`(목록의 포함 관계), `test/vite-checks.test.ts`(프리렌더 결과, HTML 템플릿의 자리), `HtmlSanitizerTest`(저장본에 `id` 없음), 데모 `e2e/public/first-html.spec.ts`(hydration 오류 0건) | 첫 HTML과 그려진 결과를 HTML 검사기에 입력해 확인합니다(열고 닫음, 중첩, 중복 속성) |
| 8.2.1 | 웹 애플리케이션 접근성 준수 | axe(모든 E2E 묶음, 위반 0건), `test/headless-parts.test.tsx`(메뉴·탭·디스클로저·페이지 이동의 ARIA와 키보드), `test/headless-a11y.test.tsx`의 `announce` | 화면 낭독기로 부품의 역할·상태·알림이 실제로 읽히는지. 같은 알림이 다시 읽히는지, 두 번 읽히지 않는지 |

## WCAG 추가 기준

KWCAG 2.2에 항목이 없는 WCAG 2.2 AA 성공 기준입니다. 번호는 WCAG 번호입니다(KWCAG는 5~8, WCAG는 1~4로 시작합니다). 판정은 33개 항목과 같은 점검표에 이 번호로 줄을 추가해 기록합니다.

| 번호 | 기준 | 자동 검사로 확인하는 것 (어느 테스트가) | 사람이 봐야 하는 것 (어떻게) |
| --- | --- | --- | --- |
| 1.3.4 | 화면 방향 | 없음(axe `css-orientation-lock`은 experimental이라 실행하지 않습니다) | 휴대폰·태블릿을 가로·세로로 돌려 내용이 모두 표시되고 사용할 수 있는지 |
| 1.3.5 | 입력 목적 식별 | `test/public-form.test.tsx` "브라우저가 채워 줄 수 있게 autocomplete와 글자 수 상한을 준다 (KWCAG 7.3.4)", axe `autocomplete-valid` | 사용자 자신의 정보를 받는 입력란마다 `autocomplete` 값이 그 뜻에 맞는지. 사이트가 만든 폼 |
| 1.4.4 | 글자 크기 조정 | axe `meta-viewport`(확대를 차단하는지) | 브라우저 설정에서 글자 크기만 200%로 키워 잘리거나 겹치는 글이 없는지 |
| 1.4.5 | 글자 이미지 | 없음 | 글을 이미지로 만든 곳(배너, 팝업존 카드, 고정 페이지)이 없는지. 로고와 포스터 원본처럼 이미지여야 하는 것은 같은 내용이 글로도 있는지 |
| 1.4.10 | 리플로우 | "좁은 화면(320px)…가로 스크롤이 없다"(코어 `e2e/auth.spec.ts`·`styleguide.spec.ts`·`content.spec.ts`, 데모 `e2e/public/layout.spec.ts`·`member.spec.ts`·`ai.spec.ts`) | 검사한 화면 밖의 화면을 브라우저 400% 확대(가로 1280px 기준)로. 표는 표 안에서만 가로로 스크롤되는지 |
| 1.4.11 | 텍스트 아닌 콘텐츠의 대비 | `test/contrast.test.ts` "초점 표시는 3:1이 기준이다"와 빌드의 `@contrast … ui` 선언(입력란 테두리 `--color-line-strong`, 대표 색, 초점 표시) | 아이콘, 체크박스·라디오의 모양, 그래프의 선과 막대가 이웃한 색과 3:1 이상인지(두 테마). 토큰에 선언하지 않은 색 |
| 1.4.12 | 글자 간격 | axe `avoid-inline-spacing`(인라인 `!important` 간격만). E2E가 간격 스타일을 적용하고 잘리거나 고정 상자 밖으로 넘친 글을 찾습니다: 부품 목록 `components.spec.ts`, 코어 `page-a11y.spec.ts`, 주문·결제 `commerce.spec.ts`·`commerce-admin.spec.ts` "화면마다 확대, 휴대폰 폭, 초점, 글자 간격, 두 테마의 axe", 데모 `public/layout.spec.ts`(1280·320px) | 글자 간격 북마클릿(줄 1.5배, 문단 뒤 2배, 글자 0.12배, 단어 0.16배)을 적용하고 잘리거나 겹치는 글이 없는지 |
| 1.4.13 | 마우스 올림·초점으로 나타나는 콘텐츠 | KASL 툴팁(`Tooltip`): `test/components/tooltip.test.tsx`와 `e2e/components/tooltip.spec.ts`(Esc로 닫히고 초점은 그대로, 포인터를 툴팁 위로 옮겨도 남음, 시간이 지나도 자동으로 사라지지 않음) | 사이트가 직접 만든 것은 검사하지 않습니다. 마우스를 올리거나 초점을 주면 나타나는 것이 Esc로 닫히는지, 그 위로 포인터를 옮겨도 남는지, 자동으로 사라지지 않는지 |
| 2.4.5 | 여러 방법 | 공개 사이트맵(`/site-map`)이 메뉴와 같은 항목을 같은 순서로 갖는지와 푸터 링크(데모 `public/site-map.spec.ts`), 관리자의 "전체 메뉴"(`/all-menus`)가 권한으로 거른 메뉴를 모두 펼치는지(코어 `page-a11y.spec.ts`) | 사이트가 배치를 통째로 변경했으면 푸터에 사이트맵 링크가 남아 있는지. 사이트맵의 계층이 메뉴와 같은지 |
| 2.4.11 | 초점이 가려지지 않음(최소) | E2E가 화면 처음부터 Tab으로 지나며 초점 받은 요소가 창 안에 있고 다른 요소에 덮이지 않는지 확인합니다: 부품 목록, 코어 `page-a11y.spec.ts`(창 높이 600px, 1280·320px), 데모 `public/layout.spec.ts`(창 높이 500px) | Tab으로 모든 요소를 지나며 초점을 받은 요소가 고정된 머리글·띠·떠 있는 버튼에 완전히 가려지는 일이 없는지(200% 확대 포함) |
| 3.1.2 | 부분 언어 | `e2e/editor.spec.ts` "글자 범위와 문단에 lang을 지정한다", axe `valid-lang` | 본문·안내에서 화면 언어와 다른 부분에 `lang`이 지정됐는지(관리자가 에디터에서 지정합니다) |
| 3.2.3 | 일관된 내비게이션 | 데모 `e2e/public/layout.spec.ts`의 화면 구조 스냅샷(첫 화면만) | 여러 쪽에서 머리글·주 메뉴·푸터의 순서가 같은지 |
| 3.2.4 | 일관된 식별 | 없음 | 같은 기능(검색, 닫기, 저장 등)이 쪽마다 같은 이름·아이콘인지 |
| 3.3.4 | 오류 예방(법률, 금융, 데이터) | 흐름별 확인 단계를 E2E가 고정합니다 | 회원 탈퇴, 동의 철회, 관리자의 영구 삭제가 되돌릴 수 있거나 확인 단계를 거치는지 |
| 4.1.3 | 상태 메시지 | `test/headless-a11y.test.tsx`의 `announce`("polite와 assertive 문구를 각자의 알림 영역에 넣는다" 등), `e2e/content.spec.ts`의 상태 알림 | 저장 결과·검색 결과 수 같은 알림이 초점을 옮기지 않고 화면 낭독기에 읽히는지 |

## 항목에 묶이지 않는 확인

| 확인 | 자동 검사 | 사람 |
| --- | --- | --- |
| 화면 구조 안정성 | 관리자·공개 화면의 `toMatchAriaSnapshot`(메뉴, 제목 구조, 주요 버튼 이름) | 스냅샷을 갱신한 변경이 꼭 필요한 변경인지, `CHANGELOG.md`에 변경된 점을 기재했는지 |
| 화면 밀림 | 데모 `e2e/public/first-html.spec.ts` "화면이 뜬 뒤 내용이 밀리지 않는다", "팝업존: 공지가 넘어가도 아래 내용이 밀리지 않는다"(레이아웃 이동 점수는 Chromium만, 요소의 자리는 두 엔진) | 느린 연결과 실제 이미지에서 |
| 좁은 화면·확대 | "좁은 화면(320px)…가로 스크롤이 없다"(코어 `e2e/auth.spec.ts`·`styleguide.spec.ts`·`content.spec.ts`, 데모 `e2e/public/layout.spec.ts`·`member.spec.ts`·`ai.spec.ts`) | 브라우저 200% 확대, 글자 크기만 키우기 |
| 기기의 대비 설정 | `e2e/styleguide.spec.ts`의 대비 증가와 Windows 대비 테마(스타일 가이드 화면만) | 실제 Windows 대비 테마에서 모든 화면 |
| 움직임 줄이기 | 부품 테스트, 데모 `e2e/public/popup-zone.spec.ts` "자동으로 넘기지 않는다(시작을 누르면 넘긴다)" | 고정 페이지의 애니메이션 |
| 에디터 | `e2e/editor.spec.ts`, `e2e/editor-paste.spec.ts`, `e2e/editor-ime.spec.ts` | 센스리더·NVDA·VoiceOver와 실제 한글 입력기로(`frontend/packages/kasl/docs/editor-manual-check.md`). 실제 한글·워드·엑셀에서 붙여넣기 |
| JavaScript 없이 | 데모 `e2e/public/first-html.spec.ts` "JavaScript 없이" | — |

## 사람 확인의 환경과 순서

지금까지 사람이 보조기기로 확인한 것은 없습니다(화면 낭독기 확인은 모두 대기 중입니다).

| 점검 | 환경 |
| --- | --- |
| 화면 낭독기 | 센스리더와 NVDA + Chrome·Firefox(Windows), VoiceOver + Safari(macOS, iOS), TalkBack(Android) |
| 키보드만 | 모든 공개 화면과 관리자 주요 화면 |
| 관리자 시나리오(화면 낭독기) | 로그인 → 글쓰기 → 이미지 업로드(설명 입력, 설명 요청, 기준점, 규격 초과 거부 안내) → 공개 → 휴지통 복원 |
| 확대·고대비 | 브라우저 200% 확대, Windows 고대비 모드 |
| 움직임 | 움직임 줄이기 설정, 깜빡임 |
| 실기기 | 아이폰 Safari, 안드로이드 삼성 인터넷, 카카오톡 인앱, Mac Safari |
| 사용자 심사 모의 | 인증 신청 전 |

데모 사이트 전체 범위 점검의 순서: ① `./kasl-repo check all --only backend,frontend,ui`로 자동 검사를 통과시킵니다 ② `a11y-review` 스킬(전체 범위)로 `docs/a11y/`에 점검표를 만듭니다 ③ 위 환경으로 사람이 확인해 판정란을 채웁니다.

## 원문 확인 결과와 남은 것

번호·이름(KWCAG 2.2 원문)과 깜빡임·대비·누르는 크기·응답시간의 값은 2026-12-01에 원문과 대조했습니다. 심사지침 값은 2026-12-03에 원문으로 대조했습니다(페이지 번호는 심사지침 원문의 것).

| 대상 | 결과 |
| --- | --- |
| 심사 기준 값과 오류 유형 번호(`1-4`, `26-2` 등) | **확인함.** 누르는 크기(대각선 6.0mm·안쪽 여백 1px, PC 17×17px·모바일 24×24px, 26페이지), 연장(만료 20초 전 안내, 10회 이상 또는 10배 이상, 27페이지), 깜빡임(사전 경고 없는 초당 3~50회, 28페이지), 대비 예외(장식 글자·로고·`disabled`, 이미지 글자는 굵기와 관계없이 18.66px 경계, 22페이지), 표본(20페이지 이하 전체, 21~100페이지 20페이지, 100페이지 이상 25페이지, 10페이지)와 합격 기준(항목마다 95% 이상, 과업 성공률 100%·과업당 15분, 9·14·40페이지), 오류 유형 번호(`1-4` 17페이지, `11-3`·`11-5` 25페이지, `26-2` 35페이지 등)가 KASL이 사용하는 값과 맞습니다. 이미지 글자 대비는 제작기법(24px 경계)이 심사지침(18.66px)보다 엄격해 24px을 사용합니다. 인증 신청 전에는 그때의 버전으로 다시 확인합니다 |
| 문장 속 링크를 누르는 크기 검사에서 제외하는 것 | **심사지침에는 이 예외가 없습니다.** 준수 기준이 "모든 이웃한 컨트롤"이고 12-2가 "링크"를 대상으로 적으며(26페이지), 제작기법(161페이지)도 예외를 두지 않습니다. E2E는 WCAG 2.5.8에 따라 계속 빼되, 문장 속 링크는 사람이 PC 17×17px 이상인지 재고 모바일의 측정 방법은 인증기관에 확인합니다(남은 확인) |
| `<h1>`으로 초점을 옮기는 방식의 인정 여부 | **심사지침과 제작기법 모두 말하지 않습니다.** 가까운 문장(25페이지: 화면낭독프로그램 초점에는 11-3을 적용하지 않음, 주목적 영역으로 일관된 초기 초점은 준수, 레이어 팝업은 팝업 자체나 첫 콘텐츠로 초점)뿐입니다. 인증기관에 확인(남은 확인) |
