import {
  ADMIN_CONTRAST_STORAGE_KEY,
  CONTRAST_ATTRIBUTE,
  PUBLIC_CONTRAST_STORAGE_KEY,
  THEME_STORAGE_KEY,
} from './inline-scripts.ts';

/** 사용자의 테마 선택. `system`은 저장하지 않고 기기 설정을 따른다. */
export type ThemeChoice = 'light' | 'dark' | 'system';

export type ThemeScope = keyof typeof THEME_STORAGE_KEY;

/** 저장된 테마 선택을 읽는다. 저장소를 쓸 수 없거나 값이 없으면 `system` */
export function readThemeChoice(scope: ThemeScope): ThemeChoice {
  try {
    const stored = localStorage.getItem(THEME_STORAGE_KEY[scope]);
    return stored === 'light' || stored === 'dark' ? stored : 'system';
  } catch {
    return 'system';
  }
}

/**
 * 테마 선택을 브라우저에 저장하고 바로 적용한다.
 * 계정이 아니라 브라우저에 저장한다: 첫 HTML은 캐시되어 서버가 테마를 정할 수 없고,
 * 다음 방문에서는 `<head>`의 인라인 스크립트가 같은 키를 읽어 적용한다.
 * Windows 대비 테마가 켜져 있으면 저장만 하고 적용하지 않는다(그 설정이 이긴다).
 */
export function applyThemeChoice(scope: ThemeScope, choice: ThemeChoice): void {
  try {
    if (choice === 'system') localStorage.removeItem(THEME_STORAGE_KEY[scope]);
    else localStorage.setItem(THEME_STORAGE_KEY[scope], choice);
  } catch {
    // 저장할 수 없으면(사생활 보호 모드 등) 이번 화면에만 적용한다
  }
  const root = document.documentElement;
  const forcedColors = window.matchMedia('(forced-colors: active)').matches;
  if (choice === 'system' || forcedColors) root.removeAttribute('data-theme');
  else root.setAttribute('data-theme', choice);
}

/** "선명하게"의 저장 키. 관리자와 공개 화면이 따로다 */
export const CONTRAST_STORAGE_KEY: Record<ThemeScope, string> = {
  admin: ADMIN_CONTRAST_STORAGE_KEY,
  public: PUBLIC_CONTRAST_STORAGE_KEY,
};

/** "선명하게"(대비 높이기)를 골랐는지 읽는다. 저장소를 쓸 수 없거나 값이 없으면 `false`(기기 설정을 따른다) */
export function readMoreContrast(scope: ThemeScope): boolean {
  try {
    return localStorage.getItem(CONTRAST_STORAGE_KEY[scope]) === 'more';
  } catch {
    return false;
  }
}

/**
 * "선명하게"를 브라우저에 저장하고 바로 적용한다. 끄면 기기의 "대비 증가" 설정을 따른다.
 * 다음 방문에서는 `<head>`의 인라인 스크립트가 같은 키를 읽어 적용한다.
 * Windows 대비 테마가 켜져 있으면 저장만 하고 적용하지 않는다(그 설정이 이긴다).
 */
export function applyMoreContrast(scope: ThemeScope, on: boolean): void {
  try {
    if (on) localStorage.setItem(CONTRAST_STORAGE_KEY[scope], 'more');
    else localStorage.removeItem(CONTRAST_STORAGE_KEY[scope]);
  } catch {
    // 저장할 수 없으면(사생활 보호 모드 등) 이번 화면에만 적용한다
  }
  const root = document.documentElement;
  const forcedColors = window.matchMedia('(forced-colors: active)').matches;
  if (on && !forcedColors) root.setAttribute(CONTRAST_ATTRIBUTE, 'more');
  else root.removeAttribute(CONTRAST_ATTRIBUTE);
}

/** 방문자가 공개 화면에서 "선명하게"를 골랐는지 (`readMoreContrast('public')`) */
export function readPublicMoreContrast(): boolean {
  return readMoreContrast('public');
}

/** 공개 화면의 "선명하게"를 저장하고 바로 적용한다 (`applyMoreContrast('public', on)`) */
export function applyPublicMoreContrast(on: boolean): void {
  applyMoreContrast('public', on);
}
