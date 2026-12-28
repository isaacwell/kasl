import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { api } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import type { AccessibilityMarkNotice, AccessibilityMarkView } from '../api/types.ts';
import { formatDate, koreanToday } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { useHydrated } from './DataSection.tsx';
import { Image } from './Image.tsx';

/** 인증마크의 공개 API (`AccessibilityMarkPublicController`). 보일 마크가 있으면 기본 언어의 모든 공개 페이지의 첫 HTML에 응답이 실려 온다 */
export const ACCESSIBILITY_MARK_URL = '/api/public/accessibility-mark';

export interface AccessibilityMarkFigureProps {
  mark: AccessibilityMarkNotice;
  /** 바깥 상자의 클래스 */
  className?: string;
}

/**
 * 웹 접근성 품질인증 마크의 모양. 공개 화면의 푸터 자리(`AccessibilityMark`)가 쓴다.
 *
 * - 그림은 인증기관이 준 마크 파일이다(KASL은 마크 그림을 넣어 두지 않는다).
 * - 대체 텍스트는 인증기관과 만료일로 만든다: "웹 접근성 품질인증 마크 (인증기관 …, 유효기간 …까지)". 관리자가 적지 않는다.
 * - 인증기관·유효기간·인증 범위를 그림 옆에 글로도 적는다: 시행령 별표 3은 인증기관과 유효기간을 명확히 표시하게 하고, 제23조 ②는 홍보할 때 범위와
 *   유효기간을 함께 밝히게 한다. 그림 안의 글자만으로 알리지 않는다(KWCAG 5.1.1).
 * - 인증기관과 범위는 관리자가 한국어로 적은 글이라 `lang="ko"`를 붙인다 (WCAG 3.1.2).
 * - 어두운 테마에서는 마크 뒤에 밝은 배경판(`kasl-logo-plate`)을 깐다. 이 규칙은 공개 화면의 다크 모드를 켠 사이트의 스타일에만 있다.
 * - 좁은 화면(320px)에서는 글이 그림 아래로 내려온다.
 */
export function AccessibilityMarkFigure({
  mark,
  className = 'flex flex-wrap items-center gap-x-4 gap-y-2',
}: AccessibilityMarkFigureProps) {
  const t = useKaslT();
  const locale = useLocale();
  const alt = t('kasl.accessibilityMark.alt', {
    certifier: mark.certifier,
    expiresOn: formatDate(mark.expiresOn, locale),
  });
  return (
    <div className={className} data-kasl-accessibility-mark="">
      <span className="kasl-logo-plate -m-1 max-w-full p-1">
        <Image
          file={{ ...mark.image, alt }}
          slot="logo"
          sizes="120px"
          className="h-auto w-30 max-w-full"
        />
      </span>
      <dl className="flex min-w-0 flex-col break-words">
        <div>
          <dt className="inline">{t('kasl.accessibilityMark.certifier')}</dt>{' '}
          <dd className="inline" lang="ko">
            {mark.certifier}
          </dd>
        </div>
        <div>
          <dt className="inline">{t('kasl.accessibilityMark.period')}</dt>{' '}
          <dd className="inline">
            {t('kasl.accessibilityMark.periodValue', {
              from: formatDate(mark.certifiedOn, locale),
              to: formatDate(mark.expiresOn, locale),
            })}
          </dd>
        </div>
        <div>
          <dt className="inline">{t('kasl.accessibilityMark.scope')}</dt>{' '}
          <dd className="inline" lang="ko">
            {mark.scope}
          </dd>
        </div>
      </dl>
    </div>
  );
}

export interface AccessibilityMarkProps {
  /** 바깥 상자의 클래스 */
  className?: string;
}

/**
 * 웹 접근성 품질인증 마크 자리. 기본 배치(`DefaultLayout`)는 푸터의 연락처와 처리방침 링크 사이에 둔다. 배치를 꺼낸 사이트는 모든 페이지의 같은
 * 자리에 이 부품을 둔다(KWCAG 7.2.2 일관성).
 *
 * - 서버가 첫 HTML에 실어 준 응답만 쓴다(`AccessibilityMarkLayoutData`). 화면이 뜬 뒤에 API를 더 부르지 않는다:
 *   실린 것이 없으면 마크가 없는 것이다. 다른 언어판으로 옮겨 그 언어의 응답이 없을 때만 한 번 부른다.
 * - 기본 언어의 화면에만 보인다. 외국어 화면은 따로 인증받아야 하는 별도의 사이트라 서버가 싣지 않는다.
 * - 유효기간 안(인증일부터 만료일까지, 한국 날짜)에만 그린다. 서버가 먼저 거르고, 열어 둔 화면에서 날이 바뀌어도 만료일 뒤에는 그리지 않는다.
 * - 미리 만든 HTML에는 없다(요청할 때 서버가 싣는다): 이어 붙는 첫 렌더에서는 그리지 않는다.
 */
export function AccessibilityMark({ className }: AccessibilityMarkProps) {
  const apiUrl = useApiUrl();
  const url = apiUrl(ACCESSIBILITY_MARK_URL);
  const queryClient = useQueryClient();
  // 첫 HTML에 어느 언어의 응답이든 실려 있었는지: 서버는 보일 마크가 있을 때만 싣는다
  const [seeded] = useState(() =>
    queryClient
      .getQueryCache()
      .findAll({ queryKey: [ACCESSIBILITY_MARK_URL] })
      .some((query) => query.state.data !== undefined),
  );
  const result = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.get<AccessibilityMarkView>(url, { signal }).catch(() => null),
    enabled: seeded,
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
  });
  const hydrated = useHydrated();
  const mark = result.data?.mark ?? null;
  if (!hydrated || mark === null) return null;
  const today = koreanToday();
  if (today < mark.certifiedOn || today > mark.expiresOn) return null;
  return (
    <AccessibilityMarkFigure mark={mark} {...(className === undefined ? {} : { className })} />
  );
}
