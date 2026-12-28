import { useAiAdminT } from './messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useState } from 'react';
import { AdminForm } from '../../admin/AdminForm.tsx';
import { LinkButton } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { YearMonthFields } from '../../admin/site/setting-inputs.tsx';
import { SETTING_GROUPS, settingsTabPath } from '../../admin/site/site-api.ts';
import { isApiError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { formatMonth, formatNumber, koreanMonth } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AI_STATUS_URL, type AiUsage, aiUsageUrl, useAiAdminApi } from './api.ts';
import { VisitorBlockedNotice } from './VisitorBlockedNotice.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';

/** 조회할 달로 고를 수 있는 해의 수(올해 포함) */
const YEARS_TO_CHOOSE = 5;

const PROFILE_KEYS = {
  ADMIN_ASSISTANT: 'kasl.ai.usage.profile.ADMIN_ASSISTANT',
  VISITOR_ASSISTANT: 'kasl.ai.usage.profile.VISITOR_ASSISTANT',
} as const;
const EVENT_KEYS = {
  QUESTION: 'kasl.ai.usage.event.QUESTION',
  LIMIT_VISITOR: 'kasl.ai.usage.event.LIMIT_VISITOR',
  LIMIT_CONVERSATION: 'kasl.ai.usage.event.LIMIT_CONVERSATION',
  LIMIT_SITE: 'kasl.ai.usage.event.LIMIT_SITE',
  QUOTA: 'kasl.ai.usage.event.QUOTA',
  PERSONAL_DATA: 'kasl.ai.usage.event.PERSONAL_DATA',
  REFUSED: 'kasl.ai.usage.event.REFUSED',
  OFF: 'kasl.ai.usage.event.OFF',
} as const;

const KEY_KEYS = {
  ADMIN: 'kasl.ai.usage.quota.ADMIN',
  VISITOR: 'kasl.ai.usage.quota.VISITOR',
} as const;

/**
 * AI 사용량 (`/ai/usage`, 최고관리자). 점검 알림 `ai-quota`가 이리로 온다.
 *
 * 그 달(한국 시간)의 요청 수와 토큰 수, 작업별 사용량, 챗봇·방문자 AI의 사건 횟수를 보인다. **금액은 보이지 않는다**: 금액 한도와
 * 알림은 공급자의 콘솔에서 키(프로젝트·작업 공간)마다 정한다. 어느 키가 공급자의 사용 한도에 닿아 멈췄으면 맨 위에 알린다.
 * AI가 일시 중지 중이면 맨 위에 알리고 끄기 스위치가 있는 사이트 설정으로 잇는다. 횟수 한도는 사이트 설정에서 바꾼다.
 */
export function AiUsagePage() {
  const t = useAiAdminT();
  const locale = useLocale();
  const api = useAiAdminApi();
  const meterId = useId();
  /** 조회할 달. 처음에는 이번 달(한국 시간)을 채워 둔다(기본값은 입력란에 미리 채운다) */
  const [month, setMonth] = useState(koreanMonth);
  const [thisMonth] = useState(koreanMonth);
  const [text, setText] = useState(koreanMonth);
  // 이 화면은 지금 상태를 보여야 한다: 다른 화면이 받아 둔 값을 쓰지 않고 다시 받는다
  const status = useQuery({
    queryKey: [...apiKey(AI_STATUS_URL), 'usage'],
    queryFn: async ({ signal }) => {
      try {
        return await api.status({ signal });
      } catch (error) {
        if (isApiError(error, 'not-found')) return null;
        throw error;
      }
    },
    retry: false,
    gcTime: 0,
  });
  const enabled = status.data?.enabled === true;
  const usage = useQuery({
    queryKey: apiKey(aiUsageUrl(month)),
    queryFn: ({ signal }) => api.usage(month, { signal }),
    enabled,
    retry: false,
    placeholderData: (previous) => previous,
  });

  if (status.isPending || (enabled && usage.isPending)) return <LoadingState />;
  const header = (
    <PageHeader title={t('kasl.ai.usage.title')} description={t('kasl.ai.usage.description')} />
  );
  if (status.isError) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void status.refetch()} />
      </>
    );
  }
  if (!enabled) {
    return (
      <>
        {header}
        <Notice tone="info" title={t('kasl.ai.usage.off.title')}>
          {t('kasl.ai.usage.off.body')}
        </Notice>
      </>
    );
  }

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    setMonth(text);
  };
  const data: AiUsage | undefined = usage.data;

  return (
    <>
      {header}
      <div className="flex flex-col gap-6">
        <VisitorBlockedNotice status={status.data} />
        {status.data?.paused === true && (
          <Notice
            tone="warning"
            title={t('kasl.ai.usage.paused.title')}
            actions={
              <LinkButton size="sm" to={settingsTabPath(SETTING_GROUPS.ai)}>
                {t('kasl.ai.usage.paused.action')}
              </LinkButton>
            }
          >
            {t('kasl.ai.usage.paused.body')}
          </Notice>
        )}
        <AdminForm onSubmit={submit}>
          <FilterBar>
            {/* 연·월을 고른다. 글로 적는 `type="month"`는 Firefox·Safari에서 글 칸이 된다 */}
            <YearMonthFields
              yearLabel={t('kasl.ai.usage.year')}
              monthLabel={t('kasl.ai.usage.month')}
              help={t('kasl.ai.usage.month.help')}
              value={text}
              max={thisMonth}
              fromYear={Number(thisMonth.slice(0, 4)) - YEARS_TO_CHOOSE + 1}
              onChange={setText}
            />
            <FilterBarControls>
              <FilterApplyButton />
            </FilterBarControls>
          </FilterBar>
        </AdminForm>
        {usage.isError || data === undefined ? (
          <ErrorState onRetry={() => void usage.refetch()} />
        ) : (
          <>
            {data.quota.length > 0 && (
              <Notice tone="warning" title={t('kasl.ai.usage.quota.title')}>
                <ul className="flex list-disc flex-col gap-1 ps-6">
                  {data.quota.map((entry) => (
                    <li key={entry.key}>
                      {entry.key in KEY_KEYS
                        ? t(KEY_KEYS[entry.key as keyof typeof KEY_KEYS])
                        : entry.key}
                    </li>
                  ))}
                </ul>
              </Notice>
            )}
            <section aria-labelledby={meterId} className="flex flex-col gap-3">
              <h2 id={meterId} className="text-xl font-bold">
                {t('kasl.ai.usage.summary', {
                  month: formatMonth(data.month, locale),
                })}
              </h2>
              <p className="text-text-muted">{t('kasl.ai.usage.noCost')}</p>
              <dl className="grid gap-x-6 gap-y-2 sm:grid-cols-3">
                <div>
                  <dt className="text-text-muted">{t('kasl.ai.usage.requests')}</dt>
                  <dd className="text-lg font-bold">{formatNumber(data.requests, locale)}</dd>
                </div>
                <div>
                  <dt className="text-text-muted">{t('kasl.ai.usage.tasks.inputTokens')}</dt>
                  <dd className="text-lg font-bold">{formatNumber(data.inputTokens, locale)}</dd>
                </div>
                <div>
                  <dt className="text-text-muted">{t('kasl.ai.usage.tasks.outputTokens')}</dt>
                  <dd className="text-lg font-bold">{formatNumber(data.outputTokens, locale)}</dd>
                </div>
              </dl>
            </section>
            <DataTable
              busy={usage.isPlaceholderData}
              caption={t('kasl.ai.usage.tasks.caption')}
              summary={t('kasl.ai.usage.tasks.summary')}
              columns={[
                {
                  id: 'task',
                  header: t('kasl.ai.usage.tasks.task'),
                  rowHeader: true,
                  cell: (row) => row.label,
                },
                {
                  id: 'requests',
                  nowrap: true,
                  align: 'end',
                  header: t('kasl.ai.usage.requests'),
                  cell: (row) => formatNumber(row.requests, locale),
                },
                {
                  id: 'failures',
                  nowrap: true,
                  align: 'end',
                  header: t('kasl.ai.usage.tasks.failures'),
                  cell: (row) => formatNumber(row.failures, locale),
                },
                {
                  id: 'inputTokens',
                  nowrap: true,
                  align: 'end',
                  header: t('kasl.ai.usage.tasks.inputTokens'),
                  cell: (row) => formatNumber(row.inputTokens, locale),
                },
                {
                  id: 'outputTokens',
                  nowrap: true,
                  align: 'end',
                  header: t('kasl.ai.usage.tasks.outputTokens'),
                  cell: (row) => formatNumber(row.outputTokens, locale),
                },
              ]}
              rows={data.tasks}
              getRowId={(row) => row.task}
              getRowName={(row) => row.label}
              empty={t('kasl.ai.usage.tasks.empty')}
            />
            {data.events.length > 0 && (
              <DataTable
                busy={usage.isPlaceholderData}
                caption={t('kasl.ai.usage.events.caption')}
                summary={t('kasl.ai.usage.events.summary')}
                columns={[
                  {
                    id: 'event',
                    header: t('kasl.ai.usage.events.event'),
                    rowHeader: true,
                    // 모르는 프로필과 사건(새로 생긴 값)은 서버의 이름 그대로 적는다
                    cell: (row) =>
                      t('kasl.ai.usage.events.name', {
                        profile:
                          row.profile in PROFILE_KEYS
                            ? t(PROFILE_KEYS[row.profile as keyof typeof PROFILE_KEYS])
                            : row.profile,
                        event:
                          row.event in EVENT_KEYS
                            ? t(EVENT_KEYS[row.event as keyof typeof EVENT_KEYS])
                            : row.event,
                      }),
                  },
                  {
                    id: 'hits',
                    nowrap: true,
                    align: 'end',
                    header: t('kasl.ai.usage.events.hits'),
                    cell: (row) => formatNumber(row.hits, locale),
                  },
                ]}
                rows={data.events}
                getRowId={(row) => `${row.profile}:${row.event}`}
                getRowName={(row) => `${row.profile} ${row.event}`}
              />
            )}
          </>
        )}
      </div>
    </>
  );
}
