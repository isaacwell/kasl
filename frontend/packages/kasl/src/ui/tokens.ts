/**
 * 기본 UI의 토큰 계약. `@isaacwell/kasl/ui`의 부품은 **이 이름들만** 쓴다.
 * 관리자 토큰(`styles/admin-tokens.css`)과 공개 토큰(`styles/public-tokens.css`, 사이트의 `src/ui/tokens.css`가 덮어씀)이
 * 모두 이 이름을 정의하므로 같은 부품이 두 화면에서 각자의 색으로 그려진다.
 * 색 토큰은 두 파일의 Windows 대비 테마(`forced-colors`) 블록에서도 시스템 색으로 다시 정한다.
 *
 * 이름을 더하면 두 토큰 파일에 값(`light-dark()`), 대비 선언(`@contrast`), `forced-colors` 값을 함께 더한다.
 * `test/ui-tokens.test.ts`가 어긋나면 실패한다.
 */
export const UI_COLOR_TOKENS = [
  // 배경
  'surface',
  'surface-raised',
  // 글자
  'text',
  'text-muted',
  // 선: 장식 구분선과, 요소를 알아보는 데 필요한 선(3:1)
  'line',
  'line-strong',
  // 링크, 대표 색과 그 위의 글자
  'link',
  'primary',
  'on-primary',
  // 흰 글자 등을 얹는 채움(주 버튼, 누름 상태, 지금 위치)과 그 위의 글자
  'primary-fill',
  'on-primary-fill',
  // 상태: 글자·아이콘 색, 위험 버튼 위의 글자, 옅은 바탕
  'danger',
  'on-danger',
  'danger-fill',
  'on-danger-fill',
  'success',
  'warning',
  'info',
  'danger-surface',
  'success-surface',
  'warning-surface',
  'info-surface',
  // 지금 위치(메뉴), 선택한 행·항목의 바탕
  'selected',
  // 대화상자 뒤를 덮는 막 (글자를 올리지 않는다)
  'backdrop',
  // 초점 표시
  'focus-ring',
  // 입력란·체크박스의 경계(3:1), 진행 막대의 빈 부분, 툴팁의 말풍선과 글자
  'line-input',
  // 보조 버튼·도구 모음 버튼의 테두리(3:1)
  'line-button',
  'track',
  'tooltip',
  'on-tooltip',
] as const;

/** 색 밖의 토큰 (`--radius-*`) */
export const UI_RADIUS_TOKENS = ['control', 'card'] as const;

/** 글자 크기 토큰 (`--text-*`): 버튼·표 칸의 글자, 칸의 도움말·글자 수 */
export const UI_TEXT_TOKENS = ['control', 'help'] as const;

export type UiColorToken = (typeof UI_COLOR_TOKENS)[number];
