import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { apiQuery } from '../api/query.ts';
import type { PublicPolicyComparisonView } from '../api/types.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import {
  PageHeading,
  useApiUrl,
  useDefaultLocale,
  useLocalePath,
} from '../routing/RouterShell.tsx';
import { SingleLanguageNotice } from '../site-ui/SingleLanguageContent.tsx';
import { PolicyVersionDiff } from '../ui/diff/PolicyDiff.tsx';
import {
  NO_CLASS_NAMES,
  type PolicyPublicDocument,
  type PolicyPublicOptions,
  isVersion,
} from './policy-public.tsx';

type Side = PublicPolicyComparisonView['target'];

const sideOf = ({ version, status, effectiveFrom, renderedHtml }: Side) => ({
  version,
  effectiveFrom,
  scheduled: status === 'SCHEDULED',
  html: renderedHtml,
});

/**
 * 버전 하나와 직전 버전의 비교 화면(`/privacy/:version/comparison`, `/terms/:version/comparison`). 표준 개인정보 보호지침 제21조의
 * "변경 전후를 비교하여 공개"가 이 화면이다. 비교 계산과 표가 첫 화면의 번들에 들지 않게 `policy-public.tsx`가 `lazy`로 불러온다.
 */
export default function PolicyComparisonPage({
  doc,
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames = NO_CLASS_NAMES,
}: PolicyPublicOptions & { doc: PolicyPublicDocument }) {
  const t = useKaslT();
  const locale = useLocale();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const content = useDefaultLocale();
  const { path, marker, texts } = doc;
  const { version: param } = useParams();
  const valid = isVersion(param);
  const comparison = useQuery({
    ...apiQuery<PublicPolicyComparisonView>(apiUrl(doc.comparisonUrl(param))),
    enabled: valid,
  });

  if (!valid) return <NotFound />;
  if (comparison.isPending) return <Loading />;
  if (comparison.isError) {
    // 없는 버전, 초안, 비교할 앞선 버전이 없는 첫 버전은 404다
    return isApiError(comparison.error) && [400, 404].includes(comparison.error.status) ? (
      <NotFound />
    ) : (
      <Failed onRetry={() => void comparison.refetch()} />
    );
  }
  const { previous, target } = comparison.data;
  return (
    <article className={classNames.root} {...{ [marker]: '' }} data-kasl-policy-comparison="">
      <header className={classNames.header}>
        <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
          {texts.comparisonTitle(locale, target.version, previous.version)}
        </PageHeading>
      </header>
      <SingleLanguageNotice noticeClassName={classNames.notice} />
      <PolicyVersionDiff
        before={sideOf(previous)}
        after={sideOf(target)}
        versionName={(version) => texts.versionName(locale, version)}
        contentLang={content.current ? undefined : content.locale}
      />
      <ul className={classNames.back} data-kasl-policy-versions="">
        {[target, previous].map(({ version, status }) => (
          <li key={version}>
            <Link
              to={to(status === 'CURRENT' ? path : `${path}/${version}`)}
              className={classNames.link}
            >
              {t('kasl.policyVersion.full', { version: texts.versionName(locale, version) })}
            </Link>
          </li>
        ))}
      </ul>
    </article>
  );
}
