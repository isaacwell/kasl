import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { apiQuery } from '../api/query.ts';
import type { PublicChildPrivacyView, PublicPolicyView } from '../api/types.ts';
import { useKaslT } from '../i18n/react.tsx';
import { PageHeading, useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import {
  CHILD_PRIVACY_URL,
  PRIVACY_POLICY,
  PRIVACY_POLICY_PATH,
  PRIVACY_POLICY_URL,
  type PrivacyPolicyOptions,
} from './PrivacyPolicy.tsx';
import { DateText, PolicyCurrentView, PolicyFrame } from './policy-public.tsx';
import { NO_CLASS_NAMES } from './policy-routes.tsx';

/** 시행 중인 처리방침 (`/privacy`) */
export function PrivacyPolicyPage({
  loading: Loading,
  failed: Failed,
  classNames,
}: PrivacyPolicyOptions) {
  const apiUrl = useApiUrl();
  const policy = useQuery(apiQuery<PublicPolicyView>(apiUrl(PRIVACY_POLICY_URL)));

  if (policy.isPending) return <Loading />;
  // 아직 시행한 처리방침이 없다(공개 API 404): 404 화면이 아니라 "준비 중"을 보인다. 모든 페이지의 푸터와
  // 가입·문의·댓글 양식이 이 주소로 링크한다(아동용 안내와 같은 방식, 첫 HTML은 `PolicyPublicPages`)
  if (policy.isError && !isApiError(policy.error, 'not-found')) {
    return <Failed onRetry={() => void policy.refetch()} />;
  }
  return (
    <PolicyCurrentView doc={PRIVACY_POLICY} policy={policy.data ?? null} classNames={classNames} />
  );
}

/** 아동용 개인정보 안내 (`/privacy/children`): 시행 중인 버전의 본문, 없으면 준비 중과 처리방침 링크 */
export function ChildPrivacyPage({
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames = NO_CLASS_NAMES,
}: PrivacyPolicyOptions) {
  const t = useKaslT();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const guide = useQuery(apiQuery<PublicChildPrivacyView>(apiUrl(CHILD_PRIVACY_URL)));

  if (guide.isPending) return <Loading />;
  if (guide.isError) {
    return isApiError(guide.error, 'not-found') ? (
      <NotFound />
    ) : (
      <Failed onRetry={() => void guide.refetch()} />
    );
  }
  const back = (
    <p className={classNames.back}>
      <Link to={to(PRIVACY_POLICY_PATH)} className={classNames.link}>
        {t('kasl.privacy.children.toPolicy')}
      </Link>
    </p>
  );
  const { current } = guide.data;
  if (current === null) {
    return (
      <article className={classNames.root} data-kasl-child-privacy="">
        <header className={classNames.header}>
          <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
            {t('kasl.privacy.children.title')}
          </PageHeading>
        </header>
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {t('kasl.privacy.children.preparing')}
        </p>
        {back}
      </article>
    );
  }
  return (
    <PolicyFrame
      marker="data-kasl-privacy-policy"
      requestLink
      title={t('kasl.privacy.children.title')}
      meta={
        <>
          {t('kasl.privacy.children.effective', { version: current.version })}{' '}
          <DateText value={current.effectiveFrom} />
        </>
      }
      html={current.renderedHtml}
      classNames={classNames}
    >
      {back}
    </PolicyFrame>
  );
}
