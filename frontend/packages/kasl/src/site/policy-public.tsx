import { useQuery } from '@tanstack/react-query';
import { type ReactNode, useId, useRef } from 'react';
import { Link, useParams } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { apiQuery } from '../api/query.ts';
import type { PublicPolicyVersionView, PublicPolicyView } from '../api/types.ts';
import { formatDate, isoDate } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import {
  PageHeading,
  useApiUrl,
  useDefaultLocale,
  useLocalePath,
} from '../routing/RouterShell.tsx';
import { SingleLanguageContent } from '../site-ui/SingleLanguageContent.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import type { RenderedHtml } from '../api/rendered-html.ts';
import { BodyHtml } from './BodyHtml.tsx';
import {
  COMPARISON_SUFFIX,
  NO_CLASS_NAMES,
  PRIVACY_REQUEST_PATH,
  type PolicyPublicClassNames,
  type PolicyPublicDocument,
  type PolicyPublicOptions,
  type PolicyPublicTexts,
  isVersion,
} from './policy-routes.tsx';
import { useSectionLinks } from './section-links.ts';

/*
 * 버전마다 공개하는 문서(개인정보 처리방침 `PrivacyPolicy.tsx`, 이용약관 `Terms.tsx`)의 공개 화면이 함께 쓰는 부품.
 * 문서마다 다른 것(주소, 공개 API, 문구, 개인정보 요구 링크)은 `PolicyPublicDocument`로 받는다. 백엔드의 `VersionedPolicyPages`와 짝이다.
 */

/** 한국 시간의 날짜를 `<time>`으로 적는다. 시행일은 한국 시간의 날짜다 */
export function DateText({ value }: { value: string }) {
  const locale = useLocale();
  return <time dateTime={isoDate(value)}>{formatDate(value, locale)}</time>;
}

interface FrameProps {
  marker: PolicyPublicDocument['marker'];
  requestLink: boolean;
  title: ReactNode;
  meta: ReactNode;
  notice?: ReactNode;
  /** 직전 버전과의 비교로 가는 링크 */
  comparison?: ReactNode;
  html: RenderedHtml;
  classNames: PolicyPublicClassNames;
  children?: ReactNode;
}

/** 요구 화면으로 가는 고정 링크. 어느 버전을 보고 있어도 요구하는 길이 보이게 본문 위에 둔다 */
function RequestLink({ classNames }: { classNames: PolicyPublicClassNames }) {
  const t = useKaslT();
  const to = useLocalePath();
  return (
    <p className={classNames.requestLink} data-kasl-privacy-request-link="">
      <Link to={to(PRIVACY_REQUEST_PATH)} className={classNames.link}>
        {t('kasl.privacy.requestLink')}
      </Link>
    </p>
  );
}

/** 값이 들어갈 자리를 찾는 표시. 문구에 나올 수 없는 글자다 */
const MARK = '\u0000';

/** 문구의 날짜 자리에 `<time>`을 넣는다. 문구에 날짜 자리가 없으면 끝에 붙인다 */
function DatedText({ text, value }: { text: (date: string) => string; value: string }) {
  const [before = '', after] = text(MARK).split(MARK);
  return (
    <>
      {before}
      {after === undefined && ' '}
      <DateText value={value} />
      {after}
    </>
  );
}

/** 처리자 이름을 붙인 제목. 이름은 기본 언어로 적은 값이라 다른 언어의 화면에서는 그 언어를 알린다 (WCAG 3.1.2) */
function TitleOf({ texts, name }: { texts: PolicyPublicTexts; name: string }) {
  const locale = useLocale();
  const content = useDefaultLocale();
  if (content.current) return texts.titleOf(locale, name);
  const [before = '', after = ''] = texts.titleOf(locale, MARK).split(MARK);
  return (
    <>
      {before}
      <span lang={content.locale}>{name}</span>
      {after}
    </>
  );
}

/** "이전 버전과 비교" 링크. 비교할 앞선 버전이 없는 첫 버전에는 없다 */
function ComparisonLink({
  doc: { path, texts },
  version,
  previous,
  className,
}: {
  doc: PolicyPublicDocument;
  version: number;
  previous: number | null;
  className: string | undefined;
}) {
  const t = useKaslT();
  const locale = useLocale();
  const to = useLocalePath();
  if (previous === null) return null;
  return (
    <p data-kasl-policy-comparison-link="">
      <Link to={to(`${path}/${version}${COMPARISON_SUFFIX}`)} className={className}>
        {t('kasl.policyVersion.compare', { version: texts.versionName(locale, previous) })}
      </Link>
    </p>
  );
}

export function PolicyFrame({
  marker,
  requestLink,
  title,
  meta,
  notice,
  comparison,
  html,
  classNames,
  children,
}: FrameProps) {
  const root = useRef<HTMLElement>(null);
  useSectionLinks(root, html);
  return (
    <article ref={root} className={classNames.root} {...{ [marker]: '' }}>
      <header className={classNames.header}>
        <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
          {title}
        </PageHeading>
        <p className={classNames.meta}>{meta}</p>
        {comparison}
      </header>
      {notice !== undefined && notice !== null && notice !== false && (
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {/* 글과 링크를 한 덩어리로 둔다: 상자는 가로 배치라 따로 두면 두 열로 갈라진다 */}
          <span>{notice}</span>
        </p>
      )}
      {requestLink && <RequestLink classNames={classNames} />}
      <SingleLanguageContent noticeClassName={classNames.notice}>
        <BodyHtml
          html={html}
          {...(classNames.body === undefined ? {} : { className: classNames.body })}
        />
      </SingleLanguageContent>
      {children}
    </article>
  );
}

/** 시행 중인 버전의 화면: 본문, 예고 중인 다음 버전, 이전 버전의 목록. 시행 중인 버전이 없으면(`policy`가 null) "준비 중" */
export function PolicyCurrentView({
  doc,
  policy,
  classNames = NO_CLASS_NAMES,
}: {
  doc: PolicyPublicDocument;
  policy: PublicPolicyView | null;
  classNames: PolicyPublicClassNames | undefined;
}) {
  const to = useLocalePath();
  const locale = useLocale();
  const historyId = useId();
  const { path, marker, requestLink, texts } = doc;

  if (policy === null) {
    return (
      <article className={classNames.root} {...{ [marker]: '' }} data-kasl-preparing="">
        <header className={classNames.header}>
          <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
            {texts.title(locale)}
          </PageHeading>
        </header>
        <p className={classNames.notice}>
          <ToneIcon tone="info" />
          {texts.preparing(locale)}
        </p>
        {requestLink && <RequestLink classNames={classNames} />}
      </article>
    );
  }
  const { version, effectiveFrom, renderedHtml, previousVersions, upcoming, processorName } =
    policy;
  const upcomingDate = upcoming === null ? '' : formatDate(upcoming.effectiveFrom, locale);
  return (
    <PolicyFrame
      marker={marker}
      requestLink={requestLink}
      title={
        processorName === null ? (
          texts.title(locale)
        ) : (
          <TitleOf texts={texts} name={processorName} />
        )
      }
      meta={
        <DatedText text={(date) => texts.effective(locale, version, date)} value={effectiveFrom} />
      }
      notice={
        upcoming !== null && (
          <>
            {texts.upcomingNotice(locale, upcoming.version, upcomingDate)}
            {upcoming.majorChange &&
              texts.majorChange !== undefined &&
              ` ${texts.majorChange(locale, upcoming.reconsentRequired)}`}
            {upcoming.reconsentRequired &&
              texts.reconsent !== undefined &&
              ` ${texts.reconsent(locale)}`}
            {upcoming.changeReason !== null &&
              texts.changeReason !== undefined &&
              ` ${texts.changeReason(locale, upcoming.changeReason)}`}{' '}
            <Link to={to(`${path}/${upcoming.version}`)} className={classNames.link}>
              {texts.upcomingLink(locale, upcoming.version, upcomingDate)}
            </Link>
          </>
        )
      }
      comparison={
        <ComparisonLink
          doc={doc}
          version={version}
          // 목록은 최근 버전부터다
          previous={previousVersions[0]?.version ?? null}
          className={classNames.link}
        />
      }
      html={renderedHtml}
      classNames={classNames}
    >
      {previousVersions.length > 0 && (
        <nav aria-labelledby={historyId} className={classNames.history}>
          <h2 id={historyId} className={classNames.historyTitle}>
            {texts.history(locale)}
          </h2>
          <ul className={classNames.historyList}>
            {previousVersions.map((period) => (
              <li key={period.version}>
                <Link to={to(`${path}/${period.version}`)} className={classNames.link}>
                  {texts.previousLink(
                    locale,
                    period.version,
                    formatDate(period.effectiveFrom, locale),
                    formatDate(period.effectiveTo, locale),
                  )}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
      )}
    </PolicyFrame>
  );
}

/** 버전 하나의 화면: 이전 버전, 예고 중인 버전, 시행 중인 버전 */
export function PolicyVersionPage({
  doc,
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames = NO_CLASS_NAMES,
}: PolicyPublicOptions & { doc: PolicyPublicDocument }) {
  const locale = useLocale();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const { path, marker, requestLink, texts } = doc;
  const { version: param } = useParams();
  const valid = isVersion(param);
  const policy = useQuery({
    ...apiQuery<PublicPolicyVersionView>(apiUrl(doc.versionUrl(param))),
    enabled: valid,
  });

  if (!valid) return <NotFound />;
  if (policy.isPending) return <Loading />;
  if (policy.isError) {
    // 수가 아닌 버전 번호는 400으로 온다. 방문자에게는 없는 주소다
    return isApiError(policy.error) && [400, 404].includes(policy.error.status) ? (
      <NotFound />
    ) : (
      <Failed onRetry={() => void policy.refetch()} />
    );
  }
  const { version, status, effectiveFrom, effectiveTo, renderedHtml, majorChange, currentVersion } =
    policy.data;
  const { previousVersion, reconsentRequired, changeReason } = policy.data;
  const scheduled = status === 'SCHEDULED';
  const archived = status === 'ARCHIVED';
  return (
    <PolicyFrame
      marker={marker}
      requestLink={requestLink}
      title={(scheduled ? texts.upcomingTitle : texts.versionTitle)(locale, version)}
      meta={
        scheduled ? (
          <DatedText text={(date) => texts.scheduledOn(locale, date)} value={effectiveFrom} />
        ) : archived && effectiveTo !== null ? (
          <>
            {texts.period(locale)} <DateText value={effectiveFrom} />
            {' ~ '}
            <DateText value={effectiveTo} />
          </>
        ) : (
          <DatedText
            text={(date) => texts.effective(locale, version, date)}
            value={effectiveFrom}
          />
        )
      }
      notice={
        scheduled ? (
          <>
            {texts.scheduledNotice(locale)}
            {majorChange &&
              texts.majorChange !== undefined &&
              ` ${texts.majorChange(locale, reconsentRequired)}`}
            {changeReason !== null &&
              texts.changeReason !== undefined &&
              ` ${texts.changeReason(locale, changeReason)}`}
          </>
        ) : archived ? (
          texts.archivedNotice(locale)
        ) : (
          texts.currentNotice(locale)
        )
      }
      comparison={
        <ComparisonLink
          doc={doc}
          version={version}
          previous={previousVersion}
          className={classNames.link}
        />
      }
      html={renderedHtml}
      classNames={classNames}
    >
      {/* 시행 중인 버전이 없으면(모두 이전 버전) 갈 곳이 없다 */}
      {(currentVersion !== null || !archived) && (
        <p className={classNames.back}>
          <Link to={to(path)} className={classNames.link}>
            {(currentVersion === version ? texts.title : texts.toCurrent)(locale)}
          </Link>
        </p>
      )}
    </PolicyFrame>
  );
}
