import { useMemo, useSyncExternalStore } from 'react';
import type { ApiClient, RequestOptions } from '../api/client.ts';
import type {
  AdminThemeColorRequest,
  AdminThemeLogoRemoveRequest,
  AdminThemeLogoRequest,
  AdminThemePalette,
  AdminThemeResetRequest,
  AdminThemeState,
} from '../api/types.ts';
import type { LocalizedText } from '../i18n/dictionary.ts';
import { useAuth } from './auth/AuthProvider.tsx';

/**
 * 관리자 화면의 로고와 대표 색.
 *
 * 서버는 관리자 화면의 진입 HTML에 로고 주소·대체 텍스트를 메타로 싣고, 고른 대표 색이 기본값과 다르면 관리자 주소의
 * 테마 스타일(`kasl-admin-theme.css`)을 잇는다. 첫 화면부터 그 모양이라 깜빡이지 않는다. 사이트 설정에서 바꾸면
 * 이 상태를 고쳐 머리글·로그인 화면의 로고와 스타일을 새로 고침 없이 바꾼다.
 */

export const ADMIN_THEME_URL = '/api/admin/admin-theme';
export const ADMIN_THEME_CHECK_URL = `${ADMIN_THEME_URL}/check`;
export const ADMIN_THEME_COLOR_URL = `${ADMIN_THEME_URL}/color`;
export const ADMIN_THEME_LOGO_URL = `${ADMIN_THEME_URL}/logo`;
/** 서버가 관리자 HTML에 넣는 로고 메타의 이름 (`FirstHtml.ADMIN_LOGO_META`) */
export const ADMIN_LOGO_META = 'kasl-admin-logo';
export const ADMIN_LOGO_ALT_META = 'kasl-admin-logo-alt';
/** 관리자 주소 아래 테마 스타일의 파일 이름 (`AdminThemes.STYLESHEET`) */
export const ADMIN_THEME_STYLESHEET = 'kasl-admin-theme.css';
/** 사이트 설정의 대표 색 키. 설정 카드로 그리지 않고 "관리자 화면 모양" 구역이 다룬다 */
export const ADMIN_PRIMARY_COLOR_KEY = 'kasl.admin-theme.primary-color';
/** 관리자 화면 모양 구역이 다루는 설정 키 전부(대표 색, 어두운 테마 대표 색, 초점 색) */
export const ADMIN_THEME_SETTING_KEYS: ReadonlySet<string> = new Set([
  ADMIN_PRIMARY_COLOR_KEY,
  'kasl.admin-theme.dark-primary-color',
  'kasl.admin-theme.focus-color',
]);

/** 머리글·로그인 화면에 보일 로고 */
export interface AdminLogo {
  url: string;
  alt: string;
}

let logo: AdminLogo | null | undefined;
const listeners = new Set<() => void>();

function readServedLogo(): AdminLogo | null {
  if (typeof document === 'undefined') return null;
  const url = document.querySelector(`meta[name="${ADMIN_LOGO_META}"]`)?.getAttribute('content');
  const alt = document
    .querySelector(`meta[name="${ADMIN_LOGO_ALT_META}"]`)
    ?.getAttribute('content');
  return url === null || url === undefined || url === '' ? null : { url, alt: alt ?? '' };
}

function currentLogo(): AdminLogo | null {
  if (logo === undefined) logo = readServedLogo();
  return logo;
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/** 지금 관리자 로고. 없으면 null(사이트 이름만 보인다) */
export function useAdminLogo(): AdminLogo | null {
  return useSyncExternalStore(subscribe, currentLogo, () => null);
}

let siteName: string | null = null;

/**
 * 관리자 화면 머리글과 창 제목의 사이트 이름. 서버가 HTML에 적은 이름(`served`)을 쓰고, 이 창의 사이트 설정에서 이름을 저장하면 새로 고침
 * 없이 저장한 이름을 쓴다.
 */
export function useAdminSiteName(served: LocalizedText): LocalizedText {
  return (
    useSyncExternalStore(
      subscribe,
      () => siteName,
      () => null,
    ) ?? served
  );
}

/** 사이트 설정에서 저장한 이름을 화면에 바로 반영한다. null이면 서버가 HTML에 적은 이름으로 돌아간다 */
export function applyAdminSiteName(name: string | null): void {
  siteName = name;
  for (const listener of listeners) listener();
}

/** 사이트 설정에서 바꾼 값을 화면에 바로 반영한다: 로고, 테마 스타일 */
export function applyAdminTheme(state: AdminThemeState, adminBase: string | null): void {
  const image = state.logoImage ?? null;
  logo = image === null ? null : { url: image.url, alt: image.alt };
  for (const listener of listeners) listener();
  if (typeof document === 'undefined' || adminBase === null) return;
  const href = `${adminBase.replace(/\/$/, '')}/${ADMIN_THEME_STYLESHEET}?v=${state.stylesheetVersion}`;
  let link = document.querySelector<HTMLLinkElement>(
    `link[rel="stylesheet"][href*="${ADMIN_THEME_STYLESHEET}"]`,
  );
  if (link === null) {
    link = document.createElement('link');
    link.rel = 'stylesheet';
    document.head.append(link);
  }
  link.href = href;
}

/** 서버가 HTML에 넣은 관리자 주소. 개발 서버처럼 없으면 null */
export function servedAdminBase(): string | null {
  if (typeof document === 'undefined') return null;
  const base = document.querySelector('meta[name="kasl-admin-base"]')?.getAttribute('content');
  return base === null || base === undefined || !base.startsWith('/') ? null : base;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/** 관리자 화면 모양의 API. 보기는 누구나, 바꾸기와 색 확인은 최고관리자만이다 */
export function createAdminThemeApi(client: ApiClient) {
  return {
    state: (signal?: AbortSignal) =>
      client.get<AdminThemeState>(ADMIN_THEME_URL, withSignal(signal)),
    /** 저장 전 계산. 어두운 테마 대표 색·초점 색은 빈 값이면 대표 색에서 계산한다 */
    check: (body: AdminThemeColorRequest, signal?: AbortSignal) =>
      client.post<AdminThemePalette>(ADMIN_THEME_CHECK_URL, body, withSignal(signal)),
    changeColor: (body: AdminThemeColorRequest) =>
      client.put<AdminThemeState>(ADMIN_THEME_COLOR_URL, body),
    resetColor: (body: AdminThemeResetRequest) =>
      client.request<AdminThemeState>('DELETE', ADMIN_THEME_COLOR_URL, body),
    saveLogo: (body: AdminThemeLogoRequest) =>
      client.put<AdminThemeState>(ADMIN_THEME_LOGO_URL, body),
    removeLogo: (body: AdminThemeLogoRemoveRequest) =>
      client.request<AdminThemeState>('DELETE', ADMIN_THEME_LOGO_URL, body),
  };
}

export type AdminThemeApi = ReturnType<typeof createAdminThemeApi>;

export function useAdminThemeApi(): AdminThemeApi {
  const { client } = useAuth();
  return useMemo(() => createAdminThemeApi(client), [client]);
}
