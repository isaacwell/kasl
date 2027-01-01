import type { PublicPolicyView } from '../api/types.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { type PublicRoute, dataTitle } from '../routing/routes.ts';
import { lazyPage } from './lazy-page.tsx';
import {
  COMPARISON_SUFFIX,
  type PolicyPublicClassNames,
  type PolicyPublicDocument,
  type PolicyPublicOptions,
  policyComparisonRoute,
  policyTitle,
  policyVersionRoute,
  versionUrlOf,
} from './policy-routes.tsx';

export { PRIVACY_REQUEST_PATH } from './policy-routes.tsx';

/*
 * 처리방침의 공개 화면.
 *
 * 코어의 백엔드가 주소(`/privacy`, `/privacy/:version`, `/privacy/:version/comparison`)와 첫 HTML(`PolicyPublicPages`), 공개 API를 내놓는다.
 * 사이트는 `createPrivacyPolicyRoutes()`가 돌려준 라우트를 공개 라우트 목록에 더하면 화면이 열린다(더하지 않으면 그 주소는 404다).
 * 모양은 사이트의 몫이다: 불러오는 중·실패·404 화면과 클래스 이름을 사이트가 넘긴다.
 * 문서는 언어별로 두지 않는다: `/privacy`와 `/en/privacy`는 같은 글이고 둘레의 문구만 그 언어다.
 *
 * 아동용 개인정보 안내(`/privacy/children`)도 같은 함수가 라우트를 더한다. 서버는 처리방침과 따로 둔 제공자
 * (`ChildPrivacyPublicPages`)가 맡는다. 만 14세 미만 가입을 켜지 않은 사이트에서는 404이고, 켰지만 시행한 버전이
 * 없으면 "준비 중"과 처리방침 링크를 보인다(회원 화면의 안내 링크가 404로 가지 않게). 처리방침도 아직 시행한 버전이 없으면
 * `/privacy`는 404가 아니라 "준비 중"이다(푸터와 가입·문의·댓글 양식의 링크가 404로 가지 않게).
 *
 * 자동 목차: 서버가 본문의 제목(h2, 그 아래 h3)에 id를 붙이고 서문 다음에 목차(`<nav data-kasl-toc>`)를 넣어
 * `renderedHtml`로 준다(첫 HTML도 같다). 화면은 목차 링크로 그 제목에 초점을 옮긴다(`useSectionLinks`). 모양은 `body.css`.
 */

/** 공개 화면의 주소 (언어 접두어 제외). 백엔드 `PolicyPublicPages`의 패턴과 같은 글자다 */
export const PRIVACY_POLICY_PATH = '/privacy';
export const PRIVACY_POLICY_VERSION_PATH = '/privacy/:version';
/** 버전 하나와 직전 버전의 변경 전후 비교 */
export const PRIVACY_POLICY_COMPARISON_PATH = '/privacy/:version/comparison';
/** 아동용 개인정보 안내의 주소 (언어 접두어 제외). 백엔드 `ChildPrivacyPublicPages.PATH`와 같은 글자다 */
export const CHILD_PRIVACY_PATH = '/privacy/children';

/** 공개 API (`PolicyPublicController`). 서버가 첫 HTML에 넣는 초기 데이터의 주소와 같은 글자다 */
export const PRIVACY_POLICY_URL = '/api/public/privacy-policy';
/** 아동용 개인정보 안내의 공개 API (`PolicyPublicController.CHILD`) */
export const CHILD_PRIVACY_URL = '/api/public/child-privacy';
/** 버전 하나의 공개 API 주소 */
export const privacyPolicyVersionUrl = (version: string | number | undefined): string =>
  versionUrlOf(PRIVACY_POLICY_URL, version);
/** 버전 하나와 직전 버전을 함께 주는 공개 API 주소 */
export const privacyPolicyComparisonUrl = (version: string | number | undefined): string =>
  `${privacyPolicyVersionUrl(version)}${COMPARISON_SUFFIX}`;

export type PrivacyPolicyClassNames = PolicyPublicClassNames;
export type PrivacyPolicyOptions = PolicyPublicOptions;

export const PRIVACY_POLICY: PolicyPublicDocument = {
  path: PRIVACY_POLICY_PATH,
  versionUrl: privacyPolicyVersionUrl,
  comparisonUrl: privacyPolicyComparisonUrl,
  marker: 'data-kasl-privacy-policy',
  requestLink: true,
  texts: {
    title: kaslI18n.text('kasl.privacy.title'),
    titleOf: (locale, name) => kaslI18n.t(locale, 'kasl.privacy.titleOf', { name }),
    versionTitle: (locale, version) => kaslI18n.t(locale, 'kasl.privacy.versionTitle', { version }),
    upcomingTitle: (locale, version) =>
      kaslI18n.t(locale, 'kasl.privacy.upcomingTitle', { version }),
    versionName: (locale, version) => kaslI18n.t(locale, 'kasl.privacy.versionName', { version }),
    comparisonTitle: (locale, version, previous) =>
      kaslI18n.t(locale, 'kasl.privacy.comparisonTitle', { version, previous }),
    effective: (locale, version) => kaslI18n.t(locale, 'kasl.privacy.effective', { version }),
    scheduledOn: kaslI18n.text('kasl.privacy.version.scheduledOn'),
    period: kaslI18n.text('kasl.privacy.version.period'),
    upcomingNotice: kaslI18n.text('kasl.privacy.upcoming.notice'),
    upcomingLink: (locale, version, date) =>
      kaslI18n.t(locale, 'kasl.privacy.upcoming.link', { version, date }),
    majorChange: kaslI18n.text('kasl.privacy.upcoming.major'),
    reconsent: kaslI18n.text('kasl.privacy.upcoming.reconsent'),
    history: kaslI18n.text('kasl.privacy.history'),
    previousLink: (locale, version, from, to) =>
      kaslI18n.t(locale, 'kasl.privacy.previous.link', { version, from, to }),
    preparing: kaslI18n.text('kasl.privacy.preparing'),
    scheduledNotice: kaslI18n.text('kasl.privacy.version.scheduledNotice'),
    archivedNotice: kaslI18n.text('kasl.privacy.version.archivedNotice'),
    currentNotice: kaslI18n.text('kasl.privacy.version.currentNotice'),
    toCurrent: kaslI18n.text('kasl.privacy.version.toCurrent'),
  },
};

/**
 * 처리방침의 공개 라우트 넷(`/privacy`, `/privacy/:version`, 변경 전후 비교 `/privacy/:version/comparison`, 아동용 개인정보 안내 `/privacy/children`)을 만든다. 사이트의 공개 라우트 목록에 펼쳐 넣는다:
 *
 * ```ts
 * export const routes: PublicRoute[] = [
 *   …,
 *   ...createPrivacyPolicyRoutes({ loading: Loading, failed: LoadFailed, notFound: NotFoundPage, classNames }),
 * ];
 * ```
 *
 * 모두 데이터 페이지(`render: 'server'`)다: 요청할 때 서버(`PolicyPublicPages`, `ChildPrivacyPublicPages`)가 첫 HTML과
 * 초기 데이터를 채운다. 제목은 서버의 것과 같은 글자다(`kasl.policy.public.title`·`title-of`·`version-title`·
 * `upcoming-title`·`comparison-title`·`child-title`). 시행 중인 버전의 제목에는 그 버전을 만들 때의 처리자 이름을 붙인다. `/privacy/children`은 글자 구간이 많아 `/privacy/:version`보다 먼저 맞는다.
 */
export function createPrivacyPolicyRoutes(options: PrivacyPolicyOptions): PublicRoute[] {
  const Current = lazyPage(async () => {
    const { PrivacyPolicyPage } = await import('./PrivacyPolicyPages.tsx');
    return () => <PrivacyPolicyPage {...options} />;
  }, options.loading);
  const Child = lazyPage(async () => {
    const { ChildPrivacyPage } = await import('./PrivacyPolicyPages.tsx');
    return () => <ChildPrivacyPage {...options} />;
  }, options.loading);
  return [
    {
      path: PRIVACY_POLICY_PATH,
      page: Current,
      render: 'server',
      title: dataTitle<PublicPolicyView>({
        api: () => PRIVACY_POLICY_URL,
        from: (policy, locale) => policyTitle(PRIVACY_POLICY, policy, locale),
      }),
    },
    {
      path: CHILD_PRIVACY_PATH,
      page: Child,
      render: 'server',
      title: kaslI18n.text('kasl.privacy.children.title'),
    },
    policyVersionRoute(PRIVACY_POLICY, options),
    policyComparisonRoute(PRIVACY_POLICY, options),
  ];
}
