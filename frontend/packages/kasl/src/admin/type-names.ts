import { useQuery } from '@tanstack/react-query';
import { useCallback } from 'react';
import { apiKey } from '../api/query.ts';
import { useLocale } from '../i18n/react.tsx';
import { useAuth } from './auth/AuthProvider.tsx';
import { useKaslAdminT } from './messages/index.ts';
import { languageName } from './translation/TranslationPanel.tsx';

/** 종류 키의 이름 목록 (`GET /api/admin/type-names`). 로그인한 관리자 누구나 읽는다 */
export const TYPE_NAMES_URL = '/api/admin/type-names';

export interface TypeNames {
  /**
   * 이름 목록의 첫 응답(실패 포함)이 왔는지. 거짓인 동안 화면은 불러오는 중을 보인다: 먼저 그리면 이름 자리에 내부 키가 잠깐
   * 보인다. 실패한 뒤 뒤에서 다시 불러와도 거짓으로 돌아가지 않는다(쓰던 폼이 사라지지 않는다)
   */
  settled: boolean;
  /** 받은 이름 목록. 받기 전이거나 받지 못했으면 `undefined` */
  names: Readonly<Record<string, string>> | undefined;
  /** 종류 키의 이름. 모르는 종류는 키 그대로, 목록을 받지 못했으면 이름을 불러오지 못했다는 글과 키 */
  typeName: (type: string) => string;
}

/**
 * 종류 키(`member-post`, `example-post`)를 관리자 화면에 보일 이름("회원 글")으로 바꾼다.
 * 이름은 서버가 기능·모듈이 등록한 것(콘텐츠 종류, 신고 대상, 자동 삭제 보류의 종류, 관리자 메뉴)에서 찾는다.
 */
export function useTypeNames(): TypeNames {
  const { client } = useAuth();
  const t = useKaslAdminT();
  const query = useQuery({
    queryKey: apiKey(TYPE_NAMES_URL),
    queryFn: ({ signal }) => client.get<Record<string, string>>(TYPE_NAMES_URL, { signal }),
    staleTime: Number.POSITIVE_INFINITY,
    refetchOnWindowFocus: false,
    retry: false,
  });
  const names = query.data;
  const settled = query.isFetched;
  const typeName = useCallback(
    (type: string) => {
      if (names === undefined && settled) return t('kasl.state.nameUnavailable', { key: type });
      return names?.[type] ?? type;
    },
    [names, settled, t],
  );
  return { settled, names, typeName };
}

/** 종류 키를 이름으로 바꾸는 함수만 (`useTypeNames().typeName`). 목록을 받기 전에는 키 그대로다 */
export function useTypeName(): (type: string) => string {
  return useTypeNames().typeName;
}

/** 언어 태그(`en`)를 지금 화면 언어의 이름("영어")으로 바꾸는 함수 */
export function useLanguageName(): (tag: string) => string {
  const locale = useLocale();
  return useCallback((tag: string) => languageName(tag, locale), [locale]);
}
