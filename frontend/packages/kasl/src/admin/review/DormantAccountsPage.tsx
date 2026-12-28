import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { DormantAccount } from '../../api/types.ts';
import { useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { formatDateTime, formatLocalDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ReasonDialog } from '../AdminDialog.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { DataTable } from '../DataTable.tsx';
import { useManageAction } from '../manage/actions.ts';
import { ACCOUNTS_URL, REAUTH_QUERY, useManageApi } from '../manage/manage-api.ts';
import { useLawBasis } from '../legal-basis.ts';
import { Notice } from '../Notice.tsx';
import { EmptyState, ErrorState, LoadingState, PageHeader, type ParentPage } from '../parts.tsx';
import { adminPersonLabel } from '../person-label.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  DORMANT_ACCOUNTS_URL,
  REVIEWS_PATH,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';

type Pending = { action: 'keep' | 'suspend'; account: DormantAccount };

/**
 * 장기 미사용 계정 (`/reviews/dormant-accounts`, 최고관리자 전용 + 재인증).
 * 오래 로그인하지 않은 계정과, 초대 링크가 만료됐는데 설정을 마치지 않은 계정을 보이고 계정마다 [유지] / [계정 정지]를 고른다.
 * 둘 다 사유가 필수다. 유지하면 사유를 남기고 다음 안내 때까지 목록에서 빠진다. 자기 계정은 정지할 수 없어 버튼을 그리지 않는다.
 */
export function DormantAccountsPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const me = useMe();
  const api = useReviewApi();
  const manageApi = useManageApi();
  const queryClient = useQueryClient();
  const [pending, setPending] = useState<Pending | null>(null);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);
  const list = useQuery({
    queryKey: apiKey(DORMANT_ACCOUNTS_URL),
    queryFn: ({ signal }) => api.dormantAccounts(signal),
    ...REAUTH_QUERY,
  });
  const { busy, run } = useManageAction({
    onConflict: () => {
      setPending(null);
      return list.refetch();
    },
  });
  /** 작업 중이거나 409 뒤 최신 목록을 다시 불러오는 동안에는 열지 않는다: 낡은 버전으로 보내게 된다 */
  const start = (next: Pending) => {
    if (busy) return;
    setPending(next);
  };

  const back: ParentPage = { to: REVIEWS_PATH, label: t('kasl.review.title') };
  if (list.isPending) return <LoadingState />;
  if (list.isError) {
    return (
      <>
        <PageHeader title={t('kasl.review.dormant.title')} parent={back} />
        <ErrorState
          description={
            isReauthRequired(list.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(list.error, t)
          }
          onRetry={() => void list.refetch()}
        />
      </>
    );
  }
  const data = list.data;

  const confirm = (reason: string) => {
    const chosen = pending;
    if (chosen === null) return;
    const { action, account } = chosen;
    run(async () => {
      let message: string;
      if (action === 'keep') {
        const record = await api.keepDormant(account.id, reason);
        message = t('kasl.review.dormant.keep.done', {
          name: account.displayName,
          next: formatDateTime(record.nextNoticeAt, locale),
        });
      } else {
        await manageApi.suspend(account.id, { reason, version: account.version });
        message = t('kasl.accounts.suspend.done', { name: account.displayName });
      }
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: apiKey(DORMANT_ACCOUNTS_URL) }),
        queryClient.invalidateQueries({ queryKey: [ACCOUNTS_URL] }),
        queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
      ]);
      setPending(null);
      focusList();
      return message;
    });
  };

  return (
    <>
      <PageHeader
        title={t('kasl.review.dormant.title')}
        description={t('kasl.review.dormant.description', { days: data.dormantDays })}
        descriptionBasis={lawBasis(
          'safetyStandard',
          t('kasl.review.dormant.description.basis.article'),
          t('kasl.review.dormant.description.basis.summary'),
        )}
        parent={back}
      />
      {data.autoSuspend && (
        <div className="mb-4">
          <Notice tone="info">{t('kasl.review.dormant.autoSuspend')}</Notice>
        </div>
      )}
      {data.items.length === 0 ? (
        <EmptyState
          title={t('kasl.review.dormant.empty')}
          description={t('kasl.review.dormant.empty.body')}
        />
      ) : (
        <DataTable
          captionRef={listRef}
          caption={t('kasl.review.dormant.caption')}
          summary={t('kasl.review.dormant.summary', { total: data.items.length })}
          columns={[
            {
              id: 'name',
              header: t('kasl.review.column.account'),
              rowHeader: true,
              cell: (account) => adminPersonLabel(account.displayName, account.username),
            },
            {
              id: 'role',
              nowrap: true,
              header: t('kasl.account.role'),
              cell: (account) => account.roleName,
            },
            {
              id: 'kind',
              nowrap: true,
              align: 'center',
              header: t('kasl.review.dormant.column.kind'),
              cell: (account) => (
                <StatusBadge tone={account.kind === 'DORMANT' ? 'warning' : 'info'}>
                  {t(
                    account.kind === 'DORMANT'
                      ? 'kasl.review.dormant.kind.dormant'
                      : 'kasl.review.dormant.kind.setupExpired',
                  )}
                </StatusBadge>
              ),
            },
            {
              id: 'lastLogin',
              nowrap: true,
              // 칸에서 KST를 뺀다. 한국 시간은 영어 등의 열 머리에만 밝힌다
              header: t('kasl.accounts.column.lastLoginKst'),
              cell: (account) =>
                account.lastLoginAt === null
                  ? t('kasl.accounts.never')
                  : formatLocalDateTime(account.lastLoginAt, locale),
            },
            {
              id: 'since',
              nowrap: true,
              header: t('kasl.review.dormant.column.since'),
              cell: (account) => formatLocalDateTime(account.since, locale),
            },
          ]}
          rows={data.items}
          getRowId={(account) => String(account.id)}
          getRowName={(account) => account.displayName}
          rowActions={(account) => [
            {
              id: 'keep',
              label: t('kasl.review.dormant.keep'),
              disabled: busy,
              onSelect: () => {
                start({ action: 'keep', account });
              },
            },
            ...(account.id === me.id || account.status === 'DISABLED'
              ? []
              : [
                  {
                    id: 'suspend',
                    label: t('kasl.accounts.suspend.title'),
                    disabled: busy,
                    onSelect: () => {
                      start({ action: 'suspend', account });
                    },
                  },
                ]),
          ]}
        />
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      <ReasonDialog
        open={pending !== null}
        title={
          pending?.action === 'suspend'
            ? t('kasl.accounts.suspend.title')
            : t('kasl.review.dormant.keep')
        }
        description={
          pending === null
            ? ''
            : pending.action === 'suspend'
              ? t('kasl.accounts.suspend.body', { name: pending.account.displayName })
              : t('kasl.review.dormant.keep.body', {
                  name: pending.account.displayName,
                  days: data.dormantDays,
                })
        }
        reasonExample={t(
          pending?.action === 'suspend'
            ? 'kasl.reason.example.accountSuspend'
            : 'kasl.reason.example.accountKeep',
        )}
        confirmLabel={
          pending?.action === 'suspend'
            ? t('kasl.accounts.suspend.title')
            : t('kasl.review.dormant.keep')
        }
        onCancel={() => {
          setPending(null);
        }}
        busy={busy}
        onConfirm={confirm}
      />
    </>
  );
}
