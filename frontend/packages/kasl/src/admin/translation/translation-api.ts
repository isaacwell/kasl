import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import { useAuth } from '../auth/AuthProvider.tsx';

type Schemas = components['schemas'];

/** 번역 묶음 API의 주소 (`TranslationController.BASE`) */
export const TRANSLATIONS_URL = '/api/admin/translations';
export const translationUrl = (type: string, id: number) =>
  `${TRANSLATIONS_URL}/${encodeURIComponent(type)}/${id}`;
export const translationOriginalUrl = (type: string, id: number) =>
  `${translationUrl(type, id)}/original`;

/** "번역 만들기" 화면의 주소(관리자 주소 아래). 번역할 언어는 쿼리 `locale`로 미리 고를 수 있다 */
export const TRANSLATION_NEW_PATH = '/translations/:type/:id/new';
export const translationNewPath = (type: string, id: number, locale?: string) =>
  `/translations/${encodeURIComponent(type)}/${id}/new${
    locale === undefined ? '' : `?locale=${encodeURIComponent(locale)}`
  }`;

/** AI 도움 기록의 종류 (`AiAssistKind`). `kasl-ai`를 넣지 않은 사이트에서는 늘 null이다 */
export type AiAssistKind = NonNullable<Schemas['Entry']['aiAssist']>;

/** 같은 묶음의 글 하나 (`TranslationViews.Entry`) */
export type TranslationEntry = Schemas['Entry'];
/** 켠 언어 하나의 칸. `entry`가 null이면 그 언어판이 없다 (`TranslationViews.LocaleSlot`) */
export type TranslationSlot = Schemas['LocaleSlot'];
/** 글 하나의 번역 현황 (`TranslationViews.Overview`) */
export type TranslationOverview = Schemas['Overview'];
/** 번역 화면에 보일 원문 (`Translations.Original`). `bodyHtml`은 저장본이다 */
export type TranslationOriginal = Schemas['Original'];

/**
 * 번역 글 만들기 요청 (`TranslationDraftRequest`). `title`·`body`를 보내지 않으면 서버가 원문을 복사한다.
 * `aiTranslated`는 AI 번역 초안을 사람이 확인하고 저장할 때만 참이다("AI 번역"으로 기록된다).
 */
export type TranslationDraftRequest = Schemas['TranslationDraftRequest'];

/** 번역 묶음의 관리자 API. 권한은 그 종류의 메뉴로 서버가 본다(현황은 `VIEW`, 원문과 만들기는 `CREATE`) */
export function createTranslationApi(client: ApiClient) {
  return {
    overview: (type: string, id: number, options?: RequestOptions) =>
      client.get<TranslationOverview>(translationUrl(type, id), options),
    original: (type: string, id: number, options?: RequestOptions) =>
      client.get<TranslationOriginal>(translationOriginalUrl(type, id), options),
    /** 새 글은 늘 임시 상태다. 켜지 않은 언어·원문과 같은 언어·이미 있는 언어는 400 `validation`(`locale`) */
    createDraft: (type: string, id: number, request: TranslationDraftRequest) =>
      client.post<TranslationEntry>(`${translationUrl(type, id)}/drafts`, request),
  };
}

export type TranslationApi = ReturnType<typeof createTranslationApi>;

export function useTranslationApi(): TranslationApi {
  const { client } = useAuth();
  return useMemo(() => createTranslationApi(client), [client]);
}
