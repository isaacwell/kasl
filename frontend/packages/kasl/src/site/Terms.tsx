import { useQuery } from '@tanstack/react-query';
import { isApiError } from '../api/errors.ts';
import { apiQuery } from '../api/query.ts';
import type { PublicTermsView } from '../api/types.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { type PublicRoute, dataTitle } from '../routing/routes.ts';
import {
  COMPARISON_SUFFIX,
  type PolicyPublicDocument,
  type PolicyPublicOptions,
  PolicyCurrentView,
  policyComparisonRoute,
  policyTitle,
  policyVersionRoute,
  versionUrlOf,
} from './policy-public.tsx';

/*
 * 이용약관의 공개 화면(`/terms`, `/terms/:version`, `/terms/:version/comparison`). 처리방침 화면과 같은 부품을 쓴다.
 *
 * 문서와 첫 HTML(`TermsPublicPages`), 공개 API는 코어의 백엔드가 맡지만 이용약관은 회원 모듈이 있는 사이트에만 있으므로 라우트와
 * 푸터 링크는 회원 모듈의 사이트 묶음(`member()`)이 더한다. 시행한 버전이 없으면 404가 아니라 "준비 중"이다(푸터의 링크가 404로 가지 않게).
 */

/** 공개 화면의 주소 (언어 접두어 제외). 백엔드 `TermsPublicPages.PATH`와 같은 글자다 */
export const TERMS_PATH = '/terms';
export const TERMS_VERSION_PATH = '/terms/:version';
/** 버전 하나와 직전 버전의 변경 전후 비교 */
export const TERMS_COMPARISON_PATH = '/terms/:version/comparison';
/** 버전 하나의 공개 화면 주소 */
export const termsVersionPath = (version: number): string => `${TERMS_PATH}/${version}`;

/** 공개 API (`PolicyPublicController.TERMS`). 서버가 첫 HTML에 넣는 초기 데이터의 주소와 같은 글자다 */
export const TERMS_URL = '/api/public/terms';
/** 버전 하나의 공개 API 주소 */
export const termsVersionUrl = (version: string | number | undefined): string =>
  versionUrlOf(TERMS_URL, version);
/** 버전 하나와 직전 버전을 함께 주는 공개 API 주소 */
export const termsComparisonUrl = (version: string | number | undefined): string =>
  `${termsVersionUrl(version)}${COMPARISON_SUFFIX}`;

/** 이용약관 화면의 옵션. 모양의 이름은 처리방침 화면과 같다 */
export type TermsOptions = PolicyPublicOptions;

const TERMS: PolicyPublicDocument = {
  path: TERMS_PATH,
  versionUrl: termsVersionUrl,
  comparisonUrl: termsComparisonUrl,
  marker: 'data-kasl-terms',
  requestLink: false,
  texts: {
    title: kaslI18n.text('kasl.terms.title'),
    titleOf: (locale, name) => kaslI18n.t(locale, 'kasl.terms.titleOf', { name }),
    versionTitle: (locale, version) => kaslI18n.t(locale, 'kasl.terms.versionTitle', { version }),
    upcomingTitle: (locale, version) => kaslI18n.t(locale, 'kasl.terms.upcomingTitle', { version }),
    versionName: (locale, version) => kaslI18n.t(locale, 'kasl.terms.versionName', { version }),
    comparisonTitle: (locale, version, previous) =>
      kaslI18n.t(locale, 'kasl.terms.comparisonTitle', { version, previous }),
    effective: (locale, version, date) =>
      kaslI18n.t(locale, 'kasl.terms.effective', { version, date }),
    scheduledOn: (locale, date) => kaslI18n.t(locale, 'kasl.terms.version.scheduledOn', { date }),
    period: kaslI18n.text('kasl.terms.version.period'),
    upcomingNotice: (locale, version, date) =>
      kaslI18n.t(locale, 'kasl.terms.upcoming.notice', { version, date }),
    upcomingLink: kaslI18n.text('kasl.terms.upcoming.link'),
    // 약관의 중대한 변경은 불리한 변경이다. 회원이 있는 사이트는 늘 다시 동의를 받고, 회원이 없는 사이트에는 다시 동의할 사람이 없다.
    // 한 문장으로 알리므로 `reconsent`는 두지 않는다
    majorChange: (locale, reconsentRequired) =>
      kaslI18n.t(
        locale,
        reconsentRequired ? 'kasl.terms.upcoming.adverse' : 'kasl.terms.upcoming.adverse.guest',
      ),
    changeReason: (locale, reason) => kaslI18n.t(locale, 'kasl.terms.upcoming.reason', { reason }),
    history: kaslI18n.text('kasl.terms.history'),
    previousLink: (locale, version, from, to) =>
      kaslI18n.t(locale, 'kasl.terms.previous.link', { version, from, to }),
    preparing: kaslI18n.text('kasl.terms.preparing'),
    scheduledNotice: kaslI18n.text('kasl.terms.version.scheduledNotice'),
    archivedNotice: kaslI18n.text('kasl.terms.version.archivedNotice'),
    currentNotice: kaslI18n.text('kasl.terms.version.currentNotice'),
    toCurrent: kaslI18n.text('kasl.terms.version.toCurrent'),
  },
};

/** 시행 중인 이용약관 (`/terms`). 약관을 둘 수 없는 서버면(공개 API 404) 사이트의 404 화면이다 */
function CurrentPage({
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames,
}: TermsOptions) {
  const apiUrl = useApiUrl();
  const terms = useQuery(apiQuery<PublicTermsView>(apiUrl(TERMS_URL)));

  if (terms.isPending) return <Loading />;
  if (terms.isError) {
    return isApiError(terms.error, 'not-found') ? (
      <NotFound />
    ) : (
      <Failed onRetry={() => void terms.refetch()} />
    );
  }
  return <PolicyCurrentView doc={TERMS} policy={terms.data.current} classNames={classNames} />;
}

/**
 * 이용약관의 공개 라우트 셋(`/terms`, `/terms/:version`, `/terms/:version/comparison`)을 만든다. 회원 모듈의 사이트 묶음(`member()`)이 더하므로 사이트가 따로 넣지 않는다.
 *
 * 모두 데이터 페이지(`render: 'server'`)다. 제목은 서버의 것과 같은 글자다(`kasl.terms.public.title`·`title-of`·`version-title`·
 * `upcoming-title`·`comparison-title`).
 */
export function createTermsRoutes(options: TermsOptions): PublicRoute[] {
  return [
    {
      path: TERMS_PATH,
      page: () => <CurrentPage {...options} />,
      render: 'server',
      title: dataTitle<PublicTermsView>({
        api: () => TERMS_URL,
        from: (terms, locale) => policyTitle(TERMS, terms.current, locale),
      }),
    },
    policyVersionRoute(TERMS, options),
    policyComparisonRoute(TERMS, options),
  ];
}
