import {
  THEME_CHOICES,
  type ViewChoice,
  setViewMoreContrast,
  setViewTheme,
  useViewChoice,
} from '../theme/view-choice.ts';
import type { ThemeChoice } from '../theme/theme.ts';

/**
 * 관리자 화면의 보기 설정: 색 테마(기기 설정 / 밝게 / 어둡게)와 "선명하게"(대비 높이기).
 * 내 계정 화면(`ThemeSelect`), 머리글의 메뉴(`ThemeMenu`), 로그인 전 화면의 메뉴가 이 한 상태를 본다.
 * 상태와 다른 탭의 변경 구독은 공개 화면과 같은 것(`theme/view-choice.ts`)이고 저장 키만 관리자 것이다.
 */
export const ADMIN_THEME_CHOICES = THEME_CHOICES;

export type AdminViewChoice = ViewChoice;

/** 관리자 화면 모드를 바꾸고 저장한다. 이 선택을 보는 모든 부품이 함께 바뀐다 */
export function setAdminThemeChoice(choice: ThemeChoice): void {
  setViewTheme('admin', choice);
}

/** "선명하게"(대비 높이기)를 켜거나 끄고 저장한다 */
export function setAdminMoreContrast(on: boolean): void {
  setViewMoreContrast('admin', on);
}

/** 지금의 관리자 화면 보기 설정(브라우저에 저장한 값, 없으면 기기 설정) */
export function useAdminViewChoice(): AdminViewChoice {
  return useViewChoice('admin');
}
