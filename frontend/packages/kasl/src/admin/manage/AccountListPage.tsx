import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { AdminAccount } from '../../api/types.ts';
import { formatLocalDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ReasonDialog } from '../AdminDialog.tsx';
import { AdminForm, TextField } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { PersonalDataNotice } from '../PersonalDataNotice.tsx';
import { Notice } from '../Notice.tsx';
import { AccountStateBadges, LinkMailBadge } from './account-status.tsx';
import { useManageAction } from './actions.ts';
import {
  ACCOUNTS_URL,
  ACTIVE_SUPER_ADMIN_COUNT_URL,
  REAUTH_QUERY,
  accountsUrl,
  useManageApi,
} from './manage-api.ts';
import { FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { keepSize, paginationOf, usePagingParams } from '../paging.ts';

export const ACCOUNTS_PATH = '/accounts';

/**
 * 계정 관리 목록 (최고관리자 전용, `/api/admin/accounts`).
 *
 * 조회부터 재인증이 필요하다. 메뉴를 눌러 들어오면 API 클라이언트가 재인증 창을 띄우고 같은 조회를 다시 보낸다.
 * 초대 메일이 발송에 실패한 계정에는 [다시 보내기]를 바로 보인다.
 *
 * 1280px 창에서도 표가 넘치지 않게(넘침 스크롤은 좁은 화면용) 마지막 로그인 칸에서 KST를 뺀다. 한국 시간은 영어 등의 열 머리에만 밝힌다.
 * 다시 보내기 버튼은 열 머리("초대 이메일")가 대상을 말하므로 "다시 보내기"만 보이고 접근 이름에 계정 이름까지 담는다.
 * 보내는 중에는 [다시 보내기]를 쓸 수 없고(`aria-disabled`, 누르면 대화상자가 열리지 않는다) 상태 줄이 "처리하는 중"을 읽는다.
 * 버튼은 줄바꿈하지 않는다: 버튼은 줄어들지 않아(`shrink-0`) 글이 접힌다고 계산된 칸 폭을 넘쳐 옆 칸을 덮는다.
 */
export function AccountListPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useManageApi();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const q = params.get('q') ?? '';
  const paging = usePagingParams();
  const [search, setSearch] = useState(q);
  const [resend, setResend] = useState<AdminAccount | null>(null);
  /** 상태 표시의 기준 시각. 화면을 그릴 때마다 달라지지 않게 처음 값을 쓴다 */
  const [now] = useState(() => Date.now());

  const url = accountsUrl(q, paging.page, paging.size);
  const accounts = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.accounts(q, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  const { busy, run } = useManageAction();
  /** 보내는 중에는 다시 열지 않는다: 같은 계정에 두 번 보내게 된다 */
  const startResend = (account: AdminAccount) => {
    if (busy) return;
    setResend(account);
  };
  // 다시 보내면 그 줄의 [다시 보내기]가 사라진다
  const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);
  const superAdmins = useQuery({
    queryKey: apiKey(ACTIVE_SUPER_ADMIN_COUNT_URL),
    queryFn: ({ signal }) => api.activeSuperAdminCount(signal),
    ...REAUTH_QUERY,
  });
  // 최고관리자가 한 명뿐이라는 경고가 늦게 오면 검색 폼 위에 붙어 폼과 목록을 민다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!accounts.isPending);

  const submitSearch = (event: SyntheticEvent) => {
    event.preventDefault();
    const trimmed = search.trim();
    setParams({ ...(trimmed === '' ? {} : { q: trimmed }), ...keepSize(params) });
  };

  const header = (
    <PageHeader
      title={t('kasl.accounts.title')}
      description={t('kasl.accounts.description')}
      actions={
        <LinkButton to={`${ACCOUNTS_PATH}/new`} variant="primary">
          {t('kasl.accounts.create')}
        </LinkButton>
      }
    />
  );

  if (accounts.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      {header}
      {superAdmins.data?.count === 1 && (
        <div className="mb-6">
          <Notice tone="warning">{t('kasl.accounts.singleSuperAdmin')}</Notice>
        </div>
      )}
      <PersonalDataNotice />
      <AdminForm role="search" className="mb-4" onSubmit={submitSearch}>
        <FilterBar>
          <TextField
            label={t('kasl.accounts.search.label')}
            type="search"
            autoComplete="off"
            value={search}
            onChange={setSearch}
          />
          <FilterBarControls>
            <Button type="submit">{t('kasl.accounts.search.action')}</Button>
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {accounts.isError && (
        <ErrorState
          description={
            isReauthRequired(accounts.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(accounts.error, t)
          }
          onRetry={() => {
            void accounts.refetch();
          }}
        />
      )}
      {accounts.data !== undefined && (
        <DataTable
          busy={accounts.isPlaceholderData}
          captionRef={captionRef}
          caption={t('kasl.accounts.caption')}
          summary={t('kasl.accounts.summary', { total: accounts.data.totalItems })}
          columns={[
            {
              id: 'name',
              header: t('kasl.accounts.column.name'),
              rowHeader: true,
              cell: (account) => (
                <span className="flex flex-col">
                  <TextLink to={`${ACCOUNTS_PATH}/${account.id}`}>{account.displayName}</TextLink>
                  <span className="text-text-muted font-normal">{account.username}</span>
                </span>
              ),
            },
            {
              id: 'state',
              header: t('kasl.accounts.column.state'),
              cell: (account) => <AccountStateBadges account={account} now={now} />,
            },
            {
              id: 'role',
              nowrap: true,
              header: t('kasl.accounts.column.role'),
              cell: (account) => account.roleName,
            },
            {
              id: 'lastLogin',
              nowrap: true,
              header: t('kasl.accounts.column.lastLoginKst'),
              cell: (account) =>
                (account.lastLoginAt ?? null) === null
                  ? t('kasl.accounts.never')
                  : formatLocalDateTime(account.lastLoginAt ?? 0, locale),
            },
            {
              id: 'passkeys',
              nowrap: true,
              align: 'end',
              header: t('kasl.accounts.column.passkeys'),
              cell: (account) => t('kasl.accounts.passkeyCount', { count: account.passkeyCount }),
            },
            {
              id: 'mail',
              header: t('kasl.accounts.column.mail'),
              cell: (account) => (
                <span className="flex flex-wrap items-center gap-2">
                  <LinkMailBadge status={account.linkMailStatus} />
                  {account.linkMailStatus === 'FAILED' && account.status === 'PENDING' && (
                    <Button
                      size="sm"
                      className="whitespace-nowrap"
                      aria-label={t('kasl.accounts.mail.resendOf', { name: account.displayName })}
                      aria-disabled={busy ? true : undefined}
                      onClick={() => {
                        startResend(account);
                      }}
                    >
                      {t('kasl.accounts.mail.resendShort')}
                    </Button>
                  )}
                </span>
              ),
            },
          ]}
          rows={accounts.data.items}
          getRowId={(account) => String(account.id)}
          getRowName={(account) => account.displayName}
          rowActions={(account) => [
            {
              id: 'detail',
              label: t('kasl.accounts.action.detail'),
              onSelect: () => {
                void navigate(`${ACCOUNTS_PATH}/${account.id}`);
              },
            },
          ]}
          empty={q === '' ? t('kasl.accounts.empty') : t('kasl.accounts.emptySearch', { q })}
          pagination={paginationOf(paging, accounts.data)}
        />
      )}
      <p role="status">{busy ? t('kasl.account.working') : ''}</p>
      <ReasonDialog
        open={resend !== null}
        title={t('kasl.accounts.mail.resend')}
        description={t('kasl.accounts.resend.body', { name: resend?.displayName ?? '' })}
        confirmLabel={t('kasl.accounts.mail.resend')}
        reasonExample={t('kasl.reason.example.linkResend')}
        busy={busy}
        onCancel={() => {
          setResend(null);
        }}
        onConfirm={(reason) => {
          const target = resend;
          if (target === null) return;
          run(async () => {
            await api.resendInvite(target.id, reason);
            await queryClient.invalidateQueries({ queryKey: [ACCOUNTS_URL] });
            setResend(null);
            focusList();
            return t('kasl.accounts.resend.done', { name: target.displayName });
          });
        }}
      />
    </WhenSettled>
  );
}
