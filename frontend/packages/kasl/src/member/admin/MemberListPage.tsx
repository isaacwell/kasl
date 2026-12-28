import { useMemberAdminT } from './messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import type { SyntheticEvent } from 'react';
import { useSearchParams } from 'react-router';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { AdminForm, SelectField, TextField } from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { LinkButton, TextLink } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';
import { keepSize, paginationOf, usePagingParams } from '../../admin/paging.ts';
import { useFilterDraft } from '../../admin/filter-draft.ts';
import { ErrorState, PageHeader, WhenSettled } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { formatDate, formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import type { MemberStatus } from '../types.ts';
import {
  MEMBERS_MENU,
  MEMBER_INVITES_PATH,
  MEMBER_STATS_URL,
  MEMBER_STATUSES,
  memberPath,
  membersUrl,
  useMemberAdminApi,
} from './api.ts';
import { MEMBER_SIGNUP_OPTIONS_URL } from '../api.ts';
import { MailLimitResetButton } from './MailLimitReset.tsx';
import { MemberStatusBadge } from './parts.tsx';

const ALL = '';

/**
 * 회원 목록 (`/members`, 메뉴 `members`). 이메일은 가려서 온다. 원문은 상세에서만 보이고 그 열람은 감사 로그에 남는다.
 * 내려받기는 없다: 필요한 수는 위의 집계로 본다. 초대로만 가입하는 사이트가 아니면 초대로 가는 버튼이 없다. 상태 필터와 검색어는 [적용]을 눌러야 바뀐다 (KWCAG 7.2.1).
 */
export function MemberListPage() {
  const t = useMemberAdminT();
  const locale = useLocale();
  const api = useMemberAdminApi();
  const canUpdate = useCan(`${MEMBERS_MENU}:UPDATE`);
  const [params, setParams] = useSearchParams();
  const paging = usePagingParams();
  const requested = params.get('status') ?? ALL;
  const status: MemberStatus | '' = (MEMBER_STATUSES as readonly string[]).includes(requested)
    ? (requested as MemberStatus)
    : ALL;
  const q = params.get('q') ?? '';
  const { draft, setDraft, willApply } = useFilterDraft<{ status: string; q: string }>(
    { status, q },
    `${status}|${q}`,
  );

  const query = { status, q, page: paging.page, size: paging.size };
  const members = useQuery({
    queryKey: apiKey(membersUrl(query)),
    queryFn: ({ signal }) => api.members(query, { signal }),
    placeholderData: (previous) => previous,
  });
  const stats = useQuery({
    queryKey: apiKey(MEMBER_STATS_URL),
    queryFn: ({ signal }) => api.stats({ signal }),
  });
  const signupOptions = useQuery({
    queryKey: apiKey(MEMBER_SIGNUP_OPTIONS_URL),
    queryFn: ({ signal }) => api.signupOptions({ signal }),
    retry: false,
  });
  /** 이메일 발송 한도를 초기화한 결과. 대화상자가 닫힌 뒤 머리말 아래에 보인다 */
  const mailLimit = useActionStatus();
  // 통계가 늦게 오면 머리말 아래에 구역이 생겨 필터 폼과 표를 민다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!members.isPending);

  const apply = (event: SyntheticEvent) => {
    event.preventDefault();
    const text = draft.q.trim();
    willApply(`${draft.status}|${text}`);
    setParams({
      ...(draft.status === ALL ? {} : { status: draft.status }),
      ...(text === '' ? {} : { q: text }),
      ...keepSize(params),
    });
  };

  if (members.isPending) return <WhenSettled settled={false} />;
  const count = (value: number) => formatNumber(value, locale);
  // 이 사이트의 가입 방식에서 생기지 않는 상태와 초대는 감춘다. 남은 회원·초대가 있거나, 수나 가입 방식을 읽지 못했으면 보인다
  const options = signupOptions.data;
  const byStatus = stats.data?.byStatus;
  const occurs = (value: MemberStatus) => {
    if (options === undefined || byStatus === undefined || byStatus[value] > 0) return true;
    if (value === status) return true;
    if (value === 'APPROVAL_PENDING') return options.signupMode === 'APPROVAL';
    if (value === 'GUARDIAN_REQUIRED') return options.under14 === 'GUARDIAN_CONSENT';
    return true;
  };
  const statuses = MEMBER_STATUSES.filter(occurs);
  const invites =
    options === undefined ||
    options.signupMode === 'INVITE' ||
    stats.data === undefined ||
    stats.data.pendingInvites > 0;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.members.title')}
        description={t('kasl.members.description')}
        actions={
          <>
            {canUpdate && (
              <MailLimitResetButton
                onOpen={mailLimit.reset}
                onDone={(email) => {
                  mailLimit.finish(t('kasl.members.mailLimit.done', { email }));
                }}
              />
            )}
            {invites && (
              <LinkButton to={MEMBER_INVITES_PATH}>
                {t(canUpdate ? 'kasl.members.invites.title' : 'kasl.members.invites.view')}
              </LinkButton>
            )}
          </>
        }
      />
      <ActionStatus state={mailLimit.state} className="mb-4" />
      <PersonalDataNotice>{t('kasl.members.list.note')}</PersonalDataNotice>
      {stats.data !== undefined && (
        <section aria-labelledby="kasl-members-stats" className="border-line mb-6 border-b pb-6">
          <h2 id="kasl-members-stats" className="mb-2 text-xl font-bold">
            {t('kasl.members.stats.title')}
          </h2>
          <dl className="flex flex-wrap gap-x-8 gap-y-2">
            {[
              [t('kasl.members.stats.total'), stats.data.total],
              ...statuses.map(
                (value) => [t(`kasl.members.status.${value}`), stats.data.byStatus[value]] as const,
              ),
              [t('kasl.members.stats.signups'), stats.data.signupsLast30Days],
              ...(invites
                ? [[t('kasl.members.stats.invites'), stats.data.pendingInvites] as const]
                : []),
            ].map(([label, value]) => (
              <div key={label} className="flex gap-2">
                <dt className="text-text-muted">{label}</dt>
                <dd className="font-bold">
                  {t('kasl.members.stats.count', { count: count(Number(value)) })}
                </dd>
              </div>
            ))}
          </dl>
        </section>
      )}
      <AdminForm
        role="search"
        aria-label={t('kasl.members.filter.form')}
        className="mb-4"
        onSubmit={apply}
      >
        <FilterBar>
          <SelectField
            label={t('kasl.members.field.status')}
            value={draft.status}
            onChange={(next) => {
              setDraft((current) => ({ ...current, status: next }));
            }}
            options={[
              { value: ALL, label: t('kasl.members.filter.all') },
              ...statuses.map((value) => ({
                value,
                label: t(`kasl.members.status.${value}`),
              })),
            ]}
          />
          <TextField
            label={t('kasl.members.filter.q')}
            help={t('kasl.members.filter.q.help')}
            type="search"
            autoComplete="off"
            maxLength={254}
            value={draft.q}
            onChange={(next) => {
              setDraft((current) => ({ ...current, q: next }));
            }}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {isLoadFailed(members) ? (
        <ErrorState onRetry={() => void members.refetch()} />
      ) : (
        <DataTable
          busy={members.isPlaceholderData}
          caption={t('kasl.members.list.caption')}
          summary={t('kasl.members.list.summary', { total: members.data.totalItems })}
          columns={[
            {
              id: 'nickname',
              header: t('kasl.members.field.nickname'),
              rowHeader: true,
              cell: (member) => <TextLink to={memberPath(member.id)}>{member.nickname}</TextLink>,
            },
            {
              id: 'email',
              nowrap: true,
              header: t('kasl.members.field.maskedEmail'),
              cell: (member) => member.maskedEmail,
            },
            {
              id: 'status',
              nowrap: true,
              header: t('kasl.members.field.status'),
              cell: (member) => (
                <span className="flex flex-wrap items-center gap-2">
                  <MemberStatusBadge status={member.status} />
                  {member.locked && (
                    <StatusBadge tone="warning">{t('kasl.members.locked')}</StatusBadge>
                  )}
                </span>
              ),
            },
            {
              id: 'createdAt',
              nowrap: true,
              header: t('kasl.members.field.createdAt'),
              cell: (member) => formatDate(member.createdAt, locale),
            },
            {
              id: 'lastLoginAt',
              nowrap: true,
              header: t('kasl.members.field.lastLoginAt'),
              cell: (member) =>
                member.lastLoginAt === null
                  ? t('kasl.members.never')
                  : formatDateTime(member.lastLoginAt, locale),
            },
          ]}
          rows={members.data.items}
          getRowId={(member) => String(member.id)}
          getRowName={(member) => member.nickname}
          empty={
            status === ALL && q === '' ? t('kasl.members.empty') : t('kasl.members.emptyFiltered')
          }
          pagination={paginationOf(paging, members.data)}
        />
      )}
    </WhenSettled>
  );
}
