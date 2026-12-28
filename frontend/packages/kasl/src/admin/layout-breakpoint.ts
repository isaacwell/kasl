/**
 * 관리자 화면의 넓은 배치 기준 폭. CSS의 `--breakpoint-admin-wide`(`styles/admin-tokens.css`, 변형 `admin-wide:`)와 같은 값이다.
 * 둘이 갈리지 않게 `test/ui-tokens.test.ts`가 비교한다. 이 폭 아래에서는 메뉴가 [메뉴] 버튼으로 접히고 곁 패널이 화면을 덮는다.
 */
export const ADMIN_WIDE_MIN = '64rem';

/** 넓은 배치 기준 폭 아래인지 묻는 미디어 쿼리(`max-admin-wide:`와 같은 범위) */
export const ADMIN_NARROW_QUERY = `not all and (min-width: ${ADMIN_WIDE_MIN})`;
