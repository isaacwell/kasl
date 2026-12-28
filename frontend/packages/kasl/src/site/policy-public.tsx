import { useQuery } from '@tanstack/react-query';
import { type ComponentType, type ReactNode, Suspense, lazy, useId, useRef } from 'react';
import { Link, useParams } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { apiQuery } from '../api/query.ts';
import type {
  PublicPolicyComparisonView,
  PublicPolicyVersionView,
  PublicPolicyView,
} from '../api/types.ts';
import { formatDate, isoDate } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import {
  PageHeading,
  useApiUrl,
  useDefaultLocale,
  useLocalePath,
} from '../routing/RouterShell.tsx';
import { type PublicRoute, dataTitle } from '../routing/routes.ts';
import { SingleLanguageContent } from '../site-ui/SingleLanguageContent.tsx';
import { ToneIcon } from '../ui/Alert.tsx';
import type { RenderedHtml } from '../api/rendered-html.ts';
import { BodyHtml } from './BodyHtml.tsx';
import { useSectionLinks } from './section-links.ts';

/*
 * 버전마다 공개하는 문서(개인정보 처리방침 `PrivacyPolicy.tsx`, 이용약관 `Terms.tsx`)의 공개 화면이 함께 쓰는 부품.
 * 문서마다 다른 것(주소, 공개 API, 문구, 개인정보 요구 링크)은 `PolicyPublicDocument`로 받는다. 백엔드의 `VersionedPolicyPages`와 짝이다.
 */

export interface PolicyPublicClassNames {
  root?: string;
  header?: string;
  title?: string;
  /** 시행일과 버전 번호를 적은 줄 */
  meta?: string;
  /** 예고(다음 버전이 시행될 예정)와 "지금 시행 중인 버전이 아님" 안내 */
  notice?: string;
  /** 본문(`[data-kasl-body]`) */
  body?: string;
  /** 이전 버전 목록의 영역 */
  history?: string;
  historyTitle?: string;
  historyList?: string;
  /** 빠뜨리면 링크가 본문과 구분되지 않으므로 반드시 적는다 */
  link: string | undefined;
  /** 본문 아래의 시행 중인 버전으로 가는 줄 */
  back?: string;
  /** 본문 위의 "개인정보 열람·정정·삭제·처리정지 요구하기" 줄(처리방침과 아동용 안내에만 있다) */
  requestLink?: string;
}

export interface PolicyPublicOptions {
  /** 불러오는 동안 그릴 사이트의 화면 */
  loading: ComponentType;
  /** 불러오지 못했을 때 그릴 사이트의 화면 */
  failed: ComponentType<{ onRetry: () => void }>;
  /** 없는 버전일 때(아동용 안내는 만 14세 미만 가입을 켜지 않은 사이트, 이용약관은 회원 모듈이 없는 사이트일 때도) 그릴 사이트의 404 화면. 시행 중인 버전이 없으면 404가 아니라 "준비 중"이다 */
  notFound: ComponentType;
  classNames?: PolicyPublicClassNames;
}

/** 문서의 문구. 언어와 자리에 넣을 값을 받는다. 날짜는 글로 받는다(화면은 그 자리에 `<time>`을 넣는다) */
export interface PolicyPublicTexts {
  title: (locale: string) => string;
  /** 처리자 이름을 붙인 제목 */
  titleOf: (locale: string, name: string) => string;
  /** 이전 버전이나 시행 중인 버전 하나의 제목 */
  versionTitle: (locale: string, version: number) => string;
  /** 시행 예정인 버전의 제목 */
  upcomingTitle: (locale: string, version: number) => string;
  /** 버전을 부르는 말("제2판", "버전 2"). 비교 링크와 비교표에 쓴다 */
  versionName: (locale: string, version: number) => string;
  /** 버전 하나와 직전 버전의 비교 화면의 제목 */
  comparisonTitle: (locale: string, version: number, previous: number) => string;
  /** 시행 중인 버전의 시행일 줄 */
  effective: (locale: string, version: number, date: string) => string;
  /** 시행 예정인 버전의 시행일 줄 */
  scheduledOn: (locale: string, date: string) => string;
  /** 이전 버전의 적용 기간 줄의 이름 */
  period: (locale: string) => string;
  /** 다음 버전의 예고와 그 버전으로 가는 링크의 글 */
  upcomingNotice: (locale: string, version: number, date: string) => string;
  upcomingLink: (locale: string, version: number, date: string) => string;
  /** 예고한 변경이 중대할 때, 다시 동의가 필요할 때 덧붙이는 말. 쓰지 않는 문서에는 없다 */
  majorChange?: (locale: string, reconsentRequired: boolean) => string;
  reconsent?: (locale: string) => string;
  /** 바꾸는 이유. 파는 사이트가 약관을 바꿀 때만 온다 */
  changeReason?: (locale: string, reason: string) => string;
  /** 이전 버전 목록의 제목과 링크 */
  history: (locale: string) => string;
  previousLink: (locale: string, version: number, from: string, to: string) => string;
  preparing: (locale: string) => string;
  /** 버전 하나의 화면에서 그 버전의 상태를 알리는 말 */
  scheduledNotice: (locale: string) => string;
  archivedNotice: (locale: string) => string;
  currentNotice: (locale: string) => string;
  /** 시행 중인 버전으로 가는 링크 */
  toCurrent: (locale: string) => string;
}

export interface PolicyPublicDocument {
  /** 시행 중인 버전의 주소(언어 접두어 제외). 버전 하나는 그 아래 `/:version`이다 */
  path: string;
  /** 버전 하나의 공개 API 주소 */
  versionUrl: (version: string | number | undefined) => string;
  /** 버전 하나와 직전 버전을 함께 주는 공개 API 주소 */
  comparisonUrl: (version: string | number | undefined) => string;
  /** 문서를 가리키는 표시(테스트와 스타일이 쓴다) */
  marker: 'data-kasl-privacy-policy' | 'data-kasl-terms';
  /** 본문 위에 개인정보 요구 화면으로 가는 링크를 둘지 */
  requestLink: boolean;
  texts: PolicyPublicTexts;
}

/** 버전 하나의 공개 API 주소. 주소의 자리 값(`007`)은 수로 다듬는다: 서버가 초기 데이터에 적는 주소가 버전 번호 그대로(`7`)라 같은 글자여야 화면이 다시 부르지 않는다 */
export const versionUrlOf = (url: string, version: string | number | undefined): string =>
  `${url}/versions/${
    typeof version === 'string' && /^[0-9]{1,9}$/.test(version) ? Number(version) : (version ?? '')
  }`;

/** 버전 하나의 화면·공개 API 주소 뒤에 붙는, 직전 버전과의 비교. 백엔드 `PolicyPublicController.COMPARISON`과 같은 글자다 */
export const COMPARISON_SUFFIX = '/comparison';

/**
 * 개인정보 열람·정정·삭제·처리정지 요구 화면의 주소 (언어 접두어 제외, `PrivacyRequest.tsx`). 백엔드 `PrivacyFeature.REQUEST_PAGE`와 같은 글자다.
 * 처리방침의 모든 화면(준비 중, 이전 버전 포함)이 이리로 잇는다
 */
export const PRIVACY_REQUEST_PATH = '/privacy-request';

/** 모양을 주지 않은 화면 */
export const NO_CLASS_NAMES: PolicyPublicClassNames = { link: undefined };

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

/** 버전 번호로 쓸 수 있는 자리 값인지. 서버는 수가 아닌 값을 없는 주소로 본다 */
export const isVersion = (value: string | undefined): value is string =>
  value !== undefined && /^[0-9]{1,9}$/.test(value);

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

/**
 * 버전 하나의 라우트. 제목은 서버(`VersionedPolicyPages`)의 것과 같은 글자다
 */
export function policyVersionRoute(
  doc: PolicyPublicDocument,
  options: PolicyPublicOptions,
): PublicRoute {
  return {
    path: `${doc.path}/:version`,
    page: () => <PolicyVersionPage {...options} doc={doc} />,
    render: 'server',
    title: dataTitle<PublicPolicyVersionView>({
      api: (params) => doc.versionUrl(params['version']),
      from: (policy, locale) =>
        (policy.status === 'SCHEDULED' ? doc.texts.upcomingTitle : doc.texts.versionTitle)(
          locale,
          policy.version,
        ),
    }),
  };
}

/** 비교 화면은 열 때만 받는다: 비교 계산과 표를 모든 공개 화면이 받는 번들에 넣지 않는다 */
const PolicyComparisonPage = lazy(() => import('./PolicyComparison.tsx'));

/** 버전 하나와 직전 버전의 비교 라우트. 제목은 서버(`VersionedPolicyPages`)의 것과 같은 글자다 */
export function policyComparisonRoute(
  doc: PolicyPublicDocument,
  options: PolicyPublicOptions,
): PublicRoute {
  const { loading: Loading } = options;
  return {
    path: `${doc.path}/:version${COMPARISON_SUFFIX}`,
    page: () => (
      <Suspense fallback={<Loading />}>
        <PolicyComparisonPage {...options} doc={doc} />
      </Suspense>
    ),
    render: 'server',
    title: dataTitle<PublicPolicyComparisonView>({
      api: (params) => doc.comparisonUrl(params['version']),
      from: ({ target, previous }, locale) =>
        doc.texts.comparisonTitle(locale, target.version, previous.version),
    }),
  };
}

/** 시행 중인 버전의 제목: 그 버전을 만들 때의 처리자 이름을 붙인다(서버의 `title-of`와 같은 글자) */
export function policyTitle(
  { texts }: PolicyPublicDocument,
  policy: PublicPolicyView | null,
  locale: string,
): string {
  const name = policy?.processorName ?? null;
  return name === null ? texts.title(locale) : texts.titleOf(locale, name);
}
