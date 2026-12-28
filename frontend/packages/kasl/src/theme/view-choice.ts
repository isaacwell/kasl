import { useSyncExternalStore } from 'react';
import { THEME_STORAGE_KEY } from './inline-scripts.ts';
import {
  CONTRAST_STORAGE_KEY,
  type ThemeChoice,
  type ThemeScope,
  applyMoreContrast,
  applyThemeChoice,
  readMoreContrast,
  readThemeChoice,
} from './theme.ts';

/**
 * 화면의 보기 설정: 색 테마(기기 설정 / 밝게 / 어둡게)와 "선명하게"(대비 높이기).
 * 관리자 화면과 공개 화면이 같은 방식으로 쓴다: 한 화면 안의 모든 부품(관리자 머리글의 메뉴, 로그인 전 화면의 메뉴,
 * 내 계정의 선택, 공개 머리글의 메뉴·토글)이 이 한 상태를 보고, 다른 탭에서 바꾼 값(저장소의 `storage` 이벤트)도 따른다.
 * 저장 키는 화면마다 따로다(관리자 `kasl-admin-theme`·`kasl-admin-contrast`, 공개 `kasl-theme`·`kasl-contrast`).
 * 계정이 아니라 이 브라우저에 저장하고, 다음 방문에는 `<head>`의 인라인 스크립트가 먼저 적용한다.
 *
 * 관리자 코드가 아니다: 공개 번들에도 들어가므로 `admin/` 아래에 두지 않는다.
 */
export const THEME_CHOICES = ['system', 'light', 'dark'] as const satisfies readonly ThemeChoice[];

export interface ViewChoice {
  theme: ThemeChoice;
  /** "선명하게"를 골랐는지. 고르지 않았으면 기기의 "대비 증가" 설정을 따른다 */
  moreContrast: boolean;
}

const SERVER_SNAPSHOT: ViewChoice = { theme: 'system', moreContrast: false };

interface Store {
  listeners: Set<() => void>;
  /** 저장소를 쓸 수 없는 브라우저(사생활 보호 모드 등)에서 이번 화면 동안 기억하는 선택 */
  unsaved: { theme: ThemeChoice | null; moreContrast: boolean | null };
  /** useSyncExternalStore는 값이 같으면 같은 객체를 받아야 한다 */
  cached: ViewChoice;
}

const stores: Record<ThemeScope, Store> = {
  admin: {
    listeners: new Set(),
    unsaved: { theme: null, moreContrast: null },
    cached: SERVER_SNAPSHOT,
  },
  public: {
    listeners: new Set(),
    unsaved: { theme: null, moreContrast: null },
    cached: SERVER_SNAPSHOT,
  },
};

function notify(scope: ThemeScope): void {
  for (const listener of stores[scope].listeners) listener();
}

function subscriber(scope: ThemeScope) {
  return (listener: () => void): (() => void) => {
    stores[scope].listeners.add(listener);
    // 다른 탭에서 바꾼 값도 따른다(그 탭이 저장소에 쓴 값). 이 탭의 화면에도 바로 적용한다
    const onStorage = (event: StorageEvent) => {
      if (
        event.key !== null &&
        event.key !== THEME_STORAGE_KEY[scope] &&
        event.key !== CONTRAST_STORAGE_KEY[scope]
      ) {
        return;
      }
      applyThemeChoice(scope, readThemeChoice(scope));
      applyMoreContrast(scope, readMoreContrast(scope));
      notify(scope);
    };
    window.addEventListener('storage', onStorage);
    return () => {
      stores[scope].listeners.delete(listener);
      window.removeEventListener('storage', onStorage);
    };
  };
}

function snapshotter(scope: ThemeScope) {
  return (): ViewChoice => {
    const store = stores[scope];
    const theme = store.unsaved.theme ?? readThemeChoice(scope);
    const moreContrast = store.unsaved.moreContrast ?? readMoreContrast(scope);
    if (store.cached.theme !== theme || store.cached.moreContrast !== moreContrast) {
      store.cached = { theme, moreContrast };
    }
    return store.cached;
  };
}

const subscribe = { admin: subscriber('admin'), public: subscriber('public') };
const snapshot = { admin: snapshotter('admin'), public: snapshotter('public') };

/** 색 테마를 바꾸고 저장한다. 그 화면의 선택을 보는 모든 부품이 함께 바뀐다 */
export function setViewTheme(scope: ThemeScope, choice: ThemeChoice): void {
  applyThemeChoice(scope, choice);
  stores[scope].unsaved.theme = readThemeChoice(scope) === choice ? null : choice;
  notify(scope);
}

/** "선명하게"(대비 높이기)를 켜거나 끄고 저장한다 */
export function setViewMoreContrast(scope: ThemeScope, on: boolean): void {
  applyMoreContrast(scope, on);
  stores[scope].unsaved.moreContrast = readMoreContrast(scope) === on ? null : on;
  notify(scope);
}

/**
 * 지금의 보기 설정(브라우저에 저장한 값, 없으면 기기 설정). 미리 만든 HTML(프리렌더)과 그 HTML에 붙는 첫 그리기는
 * 저장된 값을 모르므로 "기기 설정, 선명하게 꺼짐"으로 그리고, 붙은 뒤에 저장된 값으로 다시 그린다(`useSyncExternalStore`의 서버 값).
 */
export function useViewChoice(scope: ThemeScope): ViewChoice {
  return useSyncExternalStore(subscribe[scope], snapshot[scope], () => SERVER_SNAPSHOT);
}
