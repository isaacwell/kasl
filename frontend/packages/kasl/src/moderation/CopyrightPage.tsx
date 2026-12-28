import { ToneIcon } from '../ui/Alert.tsx';
import { useQuery } from '@tanstack/react-query';
import type { ComponentType, ReactNode } from 'react';
import { apiQuery } from '../api/query.ts';
import { PageHeading, useApiUrl, useDefaultLocale } from '../routing/RouterShell.tsx';
import type { PublicRoute } from '../routing/routes.ts';
import type { components } from './generated/schema.ts';
import { reportI18n, useReportT } from './messages/index.ts';

/*
 * 공개 페이지 "저작권 보호 안내" (`/copyright`, 저작권법 제103조 ④, 시행령 제44조).
 *
 * 복제·전송의 중단·재개 요구를 받을 수령인과 요청 방법을 보인다. 백엔드의 `CopyrightPublicPages`가 같은 주소의 첫 HTML과
 * 초기 데이터(`/api/public/copyright-agent`)를 내놓는다. 신고 모듈의 사이트 묶음(`moderation()`)이 이 라우트와 바닥글
 * 링크를 더한다. 수령인을 다 적지 않았으면 "준비 중"을 보인다(서버는 색인하지 않게 한다).
 */

/** 공개 화면의 주소(언어 접두어 제외). 백엔드 `CopyrightPublicPages.PATH`와 같은 글자다 */
export const COPYRIGHT_PATH = '/copyright';

/** 공개 API. 서버가 첫 HTML에 넣는 초기 데이터의 주소와 같은 글자다 */
export const COPYRIGHT_AGENT_URL = '/api/public/copyright-agent';

export type CopyrightAgent = components['schemas']['CopyrightAgentView'];

export interface CopyrightPageClassNames {
  root?: string;
  title?: string;
  section?: string;
  sectionTitle?: string;
  /** 수령인 정보의 목록 */
  list?: string;
  term?: string;
  notice?: string;
  link?: string;
}

export interface CopyrightPageOptions {
  /** 불러오는 동안 그릴 사이트의 화면 */
  loading: ComponentType;
  /** 불러오지 못했을 때 그릴 사이트의 화면 */
  failed: ComponentType<{ onRetry: () => void }>;
  classNames?: CopyrightPageClassNames;
}

/** 수령인 정보 한 줄 */
function AgentRow({
  term,
  value,
  classNames,
}: {
  term: string;
  value: ReactNode;
  classNames: CopyrightPageClassNames;
}) {
  return (
    <>
      <dt className={classNames.term}>{term}</dt>
      <dd>{value}</dd>
    </>
  );
}

/**
 * 관리자가 한 언어(사이트의 기본 언어)로 적은 값. 다른 언어의 화면에서는 값의 언어를 `lang`으로 알려 화면 낭독기가 맞는 발음으로
 * 읽게 한다 (WCAG 3.1.2). 전화·팩스 번호와 이메일은 언어가 없어 감싸지 않는다
 */
function Written({ children }: { children: string }) {
  const written = useDefaultLocale();
  return written.current ? children : <span lang={written.locale}>{children}</span>;
}

/** 화면의 언어로 된 문장 안에 관리자가 적은 사유를 넣는다. 사유만 그 언어로 읽히게 나눈다 */
function FaxNone({ reason }: { reason: string }) {
  const t = useReportT();
  const MARK = '\u0000';
  const [before = '', after = ''] = t('kasl.report.copyright.agent.faxNone', {
    reason: MARK,
  }).split(MARK);
  return (
    <>
      {before}
      <Written>{reason}</Written>
      {after}
    </>
  );
}

/** "저작권 보호 안내" 화면 */
export function CopyrightPage({
  loading: Loading,
  failed: Failed,
  classNames = {},
}: CopyrightPageOptions) {
  const t = useReportT();
  const apiUrl = useApiUrl();
  const agent = useQuery(apiQuery<CopyrightAgent>(apiUrl(COPYRIGHT_AGENT_URL)));
  if (agent.isPending) return <Loading />;
  if (agent.isError) return <Failed onRetry={() => void agent.refetch()} />;
  const data = agent.data;
  const name = [data.name, data.department === null ? null : `(${data.department})`]
    .filter((part) => part !== null && part !== '')
    .join(' ');
  return (
    <article className={classNames.root} data-kasl-copyright="">
      <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
        {t('kasl.report.copyright.title')}
      </PageHeading>
      <p>{t('kasl.report.copyright.intro')}</p>
      <section className={classNames.section} aria-labelledby="kasl-copyright-agent">
        <h2 id="kasl-copyright-agent" className={classNames.sectionTitle}>
          {t('kasl.report.copyright.agent')}
        </h2>
        {data.configured ? (
          <dl className={classNames.list}>
            <AgentRow
              term={t('kasl.report.copyright.agent.name')}
              value={<Written>{name}</Written>}
              classNames={classNames}
            />
            <AgentRow
              term={t('kasl.report.copyright.agent.phone')}
              value={data.phone ?? ''}
              classNames={classNames}
            />
            <AgentRow
              term={t('kasl.report.copyright.agent.fax')}
              value={
                data.fax === null || data.fax === '' ? (
                  <FaxNone reason={data.faxNoneReason ?? ''} />
                ) : (
                  data.fax
                )
              }
              classNames={classNames}
            />
            <AgentRow
              term={t('kasl.report.copyright.agent.email')}
              value={data.email ?? ''}
              classNames={classNames}
            />
            <AgentRow
              term={t('kasl.report.copyright.agent.address')}
              value={<Written>{data.address ?? ''}</Written>}
              classNames={classNames}
            />
          </dl>
        ) : (
          <p className={classNames.notice}>
            <ToneIcon tone="info" />
            {t('kasl.report.copyright.agent.preparing')}
          </p>
        )}
      </section>
      <section className={classNames.section} aria-labelledby="kasl-copyright-takedown">
        <h2 id="kasl-copyright-takedown" className={classNames.sectionTitle}>
          {t('kasl.report.copyright.takedown.title')}
        </h2>
        <p>{t('kasl.report.copyright.takedown')}</p>
      </section>
      <section className={classNames.section} aria-labelledby="kasl-copyright-resume">
        <h2 id="kasl-copyright-resume" className={classNames.sectionTitle}>
          {t('kasl.report.copyright.resume.title')}
        </h2>
        <p>{t('kasl.report.copyright.resume', { days: data.resumeRequestDays })}</p>
      </section>
      <p className={classNames.notice}>
        <ToneIcon tone="info" />
        {t('kasl.report.copyright.warning')}
      </p>
      {/* 저작권이 아닌 권리 침해, 특히 로그인해야 보이는 글은 비회원이 "이 글 신고"를 누를 수 없어 이 페이지에서 길을 알린다 */}
      <section className={classNames.section} aria-labelledby="kasl-copyright-other">
        <h2 id="kasl-copyright-other" className={classNames.sectionTitle}>
          {t('kasl.report.copyright.other.title')}
        </h2>
        <p>{t('kasl.report.copyright.other')}</p>
      </section>
    </article>
  );
}

/**
 * "저작권 보호 안내"의 라우트. 공개 라우트 목록에 더한다. 서버가 첫 HTML을 그린다(`render: 'server'`).
 */
export function createCopyrightRoutes(options: CopyrightPageOptions): PublicRoute[] {
  const Page = () => <CopyrightPage {...options} />;
  return [
    {
      path: COPYRIGHT_PATH,
      page: Page,
      render: 'server',
      title: reportI18n.text('kasl.report.copyright.title'),
    },
  ];
}
