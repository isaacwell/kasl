import { useQuery } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { apiKey } from '../../api/query.ts';
import { useLocale } from '../../i18n/react.tsx';
import { SelectField, type SelectOption } from '../AdminForm.tsx';
import { useAuth } from '../auth/AuthProvider.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { languageName } from '../translation/TranslationPanel.tsx';

/**
 * 관리자 목록의 언어 목록 (`GET /api/admin/content-locales`): 사이트 언어와, 사이트 언어 목록에 없는데 글이 남은 언어(꺼진 언어).
 * 로그인한 관리자 누구나 읽는다.
 */
export const CONTENT_LOCALES_URL = '/api/admin/content-locales';

/** 목록의 언어 필터가 쓰는 주소 쿼리의 이름. 값이 없으면 모든 언어다 */
export const LOCALE_FILTER_PARAM = 'locale';

/** 언어 필터의 "모든 언어" */
export const ALL_LOCALES = '';

export interface ContentLocalesView {
  /** 사이트 언어(`kasl.i18n.locales`, 설정 순서) */
  locales: string[];
  /** 사이트 언어 목록에 없는데 글이 남은 언어(꺼진 언어) */
  disabled: string[];
}

/** `useListLocales`가 돌려주는 것 */
export interface ListLocales {
  /**
   * 언어 열과 언어 필터를 보일지. 사이트 언어가 둘 이상이거나, 꺼진 언어의 글이 있거나, 주소에 언어 필터가 있을 때다.
   * 다국어를 쓰지 않는 사이트(`[ko]`)에서는 겉으로 달라지는 것이 없다
   */
  shown: boolean;
  /** 주소의 언어 필터 값. `ALL_LOCALES`이면 모든 언어 */
  current: string;
  /** 언어 필터의 선택지: 모든 언어, 사이트 언어, 꺼진 언어("일본어(꺼진 언어)") */
  options: SelectOption[];
  /** 언어 태그를 목록에 보일 이름으로. 꺼진 언어는 그렇다고 함께 적는다(색만으로 구분하지 않는다) */
  label: (tag: string) => string;
  /** 꺼진 언어가 있는지. 필터 아래에 까닭을 적는다 */
  hasDisabled: boolean;
  /**
   * 글의 공개 화면 주소(`publicContentPath`, 기본 언어는 서버가 준 사이트 언어의 첫째). 목록 행의 [공개 화면에서 보기]가 쓴다.
   * 언어 목록을 받기 전에는 접두어 없이 만든다
   */
  publicPath: (path: string, locale: string) => string;
}

/**
 * 관리자 목록의 언어 표시와 언어 필터. 게시판 게시글, 휴지통, 팝업존, 사이트의 게시물형 목록이 함께 쓴다.
 * 언어 목록은 서버가 준다(사이트 언어 + 꺼진 언어). 받기 전이나 받지 못하면 숨긴다.
 */
export function useListLocales(): ListLocales {
  const t = useKaslAdminT();
  const locale = useLocale();
  const { client } = useAuth();
  const [params] = useSearchParams();
  const current = params.get(LOCALE_FILTER_PARAM) ?? ALL_LOCALES;
  const query = useQuery({
    queryKey: apiKey(CONTENT_LOCALES_URL),
    queryFn: ({ signal }) => client.get<ContentLocalesView>(CONTENT_LOCALES_URL, { signal }),
    staleTime: 60_000,
    retry: false,
  });
  const enabled = query.data?.locales ?? [];
  const disabled = query.data?.disabled ?? [];
  const label = (tag: string) =>
    disabled.includes(tag)
      ? t('kasl.content.locale.disabled', { language: languageName(tag, locale) })
      : languageName(tag, locale);
  const known = [...enabled, ...disabled];
  const options: SelectOption[] = [
    { value: ALL_LOCALES, label: t('kasl.content.locale.all') },
    ...known.map((tag) => ({ value: tag, label: label(tag) })),
    // 주소로 들어온 언어가 목록에 없어도 고른 값이 보이게 한다
    ...(current !== ALL_LOCALES && !known.includes(current)
      ? [{ value: current, label: label(current) }]
      : []),
  ];
  return {
    shown: enabled.length > 1 || disabled.length > 0 || current !== ALL_LOCALES,
    current,
    options,
    label,
    hasDisabled: disabled.length > 0,
    publicPath: (path, tag) => publicContentPath(path, tag, enabled[0] ?? tag),
  };
}

export interface LocaleFilterFieldProps {
  locales: ListLocales;
  /** 입력 중인 값 */
  value: string;
  onChange: (value: string) => void;
}

/** 목록 필터 막대(`FilterBar`)에 넣는 언어 선택 칸. 처음 값은 "모든 언어"다. 꺼진 언어가 있으면 도움말로 까닭을 적는다 */
export function LocaleFilterField({ locales, value, onChange }: LocaleFilterFieldProps) {
  const t = useKaslAdminT();
  return (
    <SelectField
      label={t('kasl.content.locale.filter')}
      value={value}
      onChange={onChange}
      options={locales.options}
      {...(locales.hasDisabled ? { moreHelp: t('kasl.content.locale.disabledHelp') } : {})}
    />
  );
}

/** 주소 쿼리에 언어 필터를 넣거나(모든 언어면) 뺀다 */
export function setLocaleFilter(params: URLSearchParams, value: string): void {
  if (value === ALL_LOCALES) params.delete(LOCALE_FILTER_PARAM);
  else params.set(LOCALE_FILTER_PARAM, value);
}

/**
 * 글의 공개 화면 주소: 기본 언어의 글은 그대로, 다른 언어의 글은 언어 접두어(`/en`)를 붙인다(공개 화면의 `localePrefix`와 같은 규칙).
 * 관리자 화면은 홈페이지와 같은 주소에 있어 앞부분 없이 쓴다. `PublishPanel`의 `publicHref`와 목록 행의 [공개 화면에서 보기]가 쓴다
 */
export function publicContentPath(path: string, locale: string, defaultLocale: string): string {
  if (locale === defaultLocale) return path;
  return `/${locale.toLowerCase()}${path === '/' ? '' : path}`;
}

/**
 * 새 창으로 공개 화면을 연다. 목록 행의 메뉴(`MenuAction.onSelect`)처럼 링크를 그릴 수 없는 곳에서 쓴다. 메뉴 이름에 "(새 창)"을
 * 적는다(`kasl.content.publish.viewPublic.newWindow`)
 */
export function openPublicPage(href: string): void {
  window.open(href, '_blank', 'noopener');
}
