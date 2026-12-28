import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useRef, useState } from 'react';
import { useParams } from 'react-router';
import { isApiError, isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { AdminAccount } from '../../api/types.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useFocusAfterRender, useRemountFocus } from '../../headless/a11y/focus.tsx';
import { formatDate, formatDateTime, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { ReasonDialog } from '../AdminDialog.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button } from '../Button.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { ConflictNotice, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { Notice } from '../Notice.tsx';
import {
  AdminTabs,
  BackLink,
  ErrorState,
  LoadingState,
  PageHeader,
  type ParentPage,
} from '../parts.tsx';
import { type OptionalDateMode, OptionalDateField } from '../OptionalDateField.tsx';
import { PersonalDataNotice } from '../PersonalDataNotice.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { useTabParam } from '../tab-param.ts';
import { AccountStateBadges, LinkMailBadge } from './account-status.tsx';
import { EMAIL_PATTERN } from '../email-format.ts';
import { ACCOUNTS_PATH } from './AccountListPage.tsx';
import { useManageAction } from './actions.ts';
import { ACCOUNTS_URL, REAUTH_QUERY, ROLES_URL, useManageApi } from './manage-api.ts';
import { FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

/** 정보 수정 폼의 칸별 오류 */
interface EditErrors {
  displayName?: string | undefined;
  email?: string | undefined;
  expiresOn?: string | undefined;
}

/** 사유 입력 대화상자를 거치는 작업 */
type ActionKind =
  'update' | 'role' | 'suspend' | 'resume' | 'resend' | 'reset' | 'revoke' | 'terminate';

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section
      aria-label={title}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8 last:mb-0 last:border-b-0 last:pb-0"
    >
      <h2 className="text-xl font-bold">{title}</h2>
      {children}
    </section>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-wrap gap-x-4">
      <dt className="text-text-muted w-32 shrink-0">{label}</dt>
      <dd className="flex min-w-0 flex-wrap items-center gap-2">{children}</dd>
    </div>
  );
}

/**
 * 계정 상세·수정 (최고관리자 전용). 표시 이름·이메일·사용 기간 수정, 역할 변경, 정지·정지 해제,
 * 초대 다시 보내기, 재설정 링크 발급, 링크 취소, 세션 종료가 모두 **사유 입력 대화상자**를 거친다.
 *
 * 자기 자신의 정지, 역할 변경, 재설정 링크 발급은 버튼을 그리지 않고 이유를 적는다. 마지막 최고관리자처럼 화면이 알 수 없는
 * 금지는 서버의 거부 응답(409)을 글로 보인다. 다른 사람이 먼저 고쳤으면(409) 최신 내용을 다시 불러오되,
 * 고치던 칸이 있으면 그대로 두고 [최신 내용 다시 불러오기]를 누를 때만 새로 채운다.
 */
export function AccountDetailPage() {
  const t = useKaslAdminT();
  const api = useManageApi();
  const id = Number(useParams()['id']);
  const account = useQuery({
    queryKey: apiKey(`${ACCOUNTS_URL}/${id}`),
    queryFn: ({ signal }) => api.account(id, signal),
    enabled: Number.isInteger(id),
    ...REAUTH_QUERY,
  });
  const roles = useQuery({
    queryKey: apiKey(ROLES_URL),
    queryFn: ({ signal }) => api.roles(signal),
    enabled: account.data !== undefined,
    ...REAUTH_QUERY,
  });

  // 처리하면 누른 버튼이 사라질 수 있다([계정 정지]가 [계정 정지 해제]로)
  const areaRef = useRemountFocus<HTMLDivElement>(account.data?.version, ADMIN_MAIN_ID);

  const back: ParentPage = { to: ACCOUNTS_PATH, label: t('kasl.accounts.title') };
  if (!Number.isInteger(id) || isApiError(account.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.accounts.notFound.title')}
          description={t('kasl.accounts.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (account.isPending) return <LoadingState />;
  if (isLoadFailed(account)) {
    return (
      <>
        <PageHeader title={t('kasl.accounts.detail.title')} />
        <ErrorState
          description={
            isReauthRequired(account.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(account.error, t)
          }
          onRetry={() => {
            void account.refetch();
          }}
        />
      </>
    );
  }
  return (
    <div ref={areaRef} className="contents">
      <LeaveGuardScope>
        <AccountDetail
          // 다른 계정이면 새로 시작한다. 버전이 바뀌어도 고치던 칸은 남긴다(`useHeldForms`)
          key={account.data.id}
          account={account.data}
          roles={(roles.data ?? []).map((role) => ({ value: String(role.id), label: role.name }))}
          query={account}
        />
      </LeaveGuardScope>
    </div>
  );
}

interface AccountDetailProps {
  account: AdminAccount;
  roles: readonly { value: string; label: string }[];
  /** 그 계정의 조회 */
  query: UseQueryResult<AdminAccount>;
}

/** 정보 수정 폼의 칸 */
interface EditValues {
  displayName: string;
  email: string;
  expiresOn: string;
  /** 사용 기한: 지금 값에 맞춰 "제한 없음" 또는 "기한 정함"을 골라 둔다 */
  expiryMode: OptionalDateMode;
}

function AccountDetail({ account, roles, query }: AccountDetailProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const me = useMe();
  const tabParam = useTabParam();
  const api = useManageApi();
  const queryClient = useQueryClient();
  // 정보 수정과 역할은 따로 저장한다. 한쪽을 저장하거나 계정을 정지해도 고치던 다른 쪽은 남는다
  const forms = useHeldForms(account, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const editForm = forms.form('edit');
  const roleForm = forms.form('role');
  const edited = useHeldDraft<AdminAccount, EditValues>(editForm, {
    displayName: account.displayName,
    email: account.email ?? '',
    expiresOn: account.expiresOn ?? '',
    expiryMode: (account.expiresOn ?? null) === null ? 'none' : 'date',
  });
  const { displayName, email, expiresOn, expiryMode } = edited.values;
  const role = useHeldDraft(roleForm, { roleId: String(account.roleId) });
  const { roleId } = role.values;
  const expiresOnRef = useRef<HTMLInputElement>(null);
  const [errors, setErrors] = useState<EditErrors>({});
  const [action, setAction] = useState<ActionKind | null>(null);
  const [now] = useState(() => Date.now());
  const nameRef = useRef<HTMLInputElement>(null);
  const emailRef = useRef<HTMLInputElement>(null);
  // 결과는 누른 버튼이 있는 구역의 상태 줄에 보인다
  const editStatus = useActionStatus();
  const roleStatus = useActionStatus();
  const accessStatus = useActionStatus();
  const linkStatus = useActionStatus();
  const { busy, runAt } = useManageAction({
    onConflict: () => {
      setAction(null);
      return forms.conflict(() => query.refetch());
    },
  });
  const focusAfterRender = useFocusAfterRender();
  /** 작업 중이거나 409 뒤 최신 내용을 다시 불러오는 동안에는 열지 않는다: 낡은 버전으로 보내게 된다 */
  const start = (kind: ActionKind) => {
    if (busy) return;
    setAction(kind);
  };

  const self = account.id === me.id;
  // 최고관리자 계정에는 기한을 두지 않는다: 모두 만료되면 사이트를 관리할 사람이 없다
  const limited = expiryMode === 'date' && !account.superAdmin;
  const hadEmail = (account.email ?? null) !== null;
  const savedExpiry = account.superAdmin ? null : (account.expiresOn ?? null);
  // 정보 수정과 역할은 탭도 저장도 다르다: 어느 쪽이든 저장한 값과 다르면 떠나기 전에 묻는다
  useUnsavedInput(
    displayName !== account.displayName ||
      email !== (account.email ?? '') ||
      limited !== (savedExpiry !== null) ||
      (limited && expiresOn !== savedExpiry) ||
      roleId !== String(account.roleId),
  );
  const name = account.displayName;
  const roleOptions = roles.some((role) => role.value === String(account.roleId))
    ? roles
    : [{ value: String(account.roleId), label: account.roleName }, ...roles];

  /**
   * 바뀐 계정을 캐시에 넣고 목록을 낡은 것으로 표시한다. 먼저 대화상자를 닫아, 사라지는 버튼([계정 정지]가 [계정 정지 해제]로 바뀐다)으로 초점이
   * 돌아간 뒤 새 화면이 자리를 정하게 한다
   */
  const store = async (from: AdminAccount, updated: AdminAccount, saved?: 'edit' | 'role') => {
    setAction(null);
    // 버전을 보내지 않는 처리(링크 발급)의 답에는 그 사이 다른 관리자가 바꾼 것이 섞일 수 있다. 이 처리로는 1만 오르므로, 더 올랐으면
    // 고치던 칸은 옛 버전에 둔다(저장할 때 서버가 409로 막는다)
    if (updated.version <= from.version + 1) forms.done(from, updated, saved);
    queryClient.setQueryData(apiKey(`${ACCOUNTS_URL}/${account.id}`), updated);
    await queryClient.invalidateQueries({ queryKey: [ACCOUNTS_URL] });
  };
  const refetch = async () => {
    await queryClient.invalidateQueries({ queryKey: apiKey(`${ACCOUNTS_URL}/${account.id}`) });
    await queryClient.invalidateQueries({ queryKey: [ACCOUNTS_URL] });
  };

  /** 칸을 고치면 그 칸의 오류를 지운다 */
  const edit = (field: keyof EditErrors) => (value: string) => {
    edited.change({ [field]: value });
    editStatus.reset();
    setErrors((current) => ({ ...current, [field]: undefined }));
  };
  /** 오류를 칸 옆에 보이고 첫 오류 칸으로 초점을 옮긴다 (KWCAG 7.3.1). 오류가 있었는지 알린다 */
  const showErrors = (found: EditErrors): boolean => {
    setErrors(found);
    const first = [
      { message: found.displayName, ref: nameRef },
      { message: found.email, ref: emailRef },
      { message: found.expiresOn, ref: expiresOnRef },
    ].find((field) => field.message !== undefined);
    if (first === undefined) return false;
    // 사유 대화상자를 닫으면서 옮길 수도 있어 화면을 그린 뒤에 옮긴다
    focusAfterRender(first.ref);
    return true;
  };

  const submitUpdate = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const next: EditErrors = {};
    const trimmedEmail = email.trim();
    if (displayName.trim() === '') next.displayName = t('kasl.accounts.field.displayName.required');
    // 등록된 주소를 비우면 보안 알림과 복구를 쓸 수 없게 되므로 화면에서는 지우지 못하게 한다
    if (trimmedEmail === '' ? hadEmail : !EMAIL_PATTERN.test(trimmedEmail)) {
      next.email = t('kasl.account.emailChange.format');
    }
    if (limited && expiresOn === '') {
      next.expiresOn = t('kasl.accounts.field.expiresOn.required');
    } else if (
      limited &&
      // 이미 지난 기한을 그대로 두고 이름만 고치는 저장은 막지 않는다
      expiresOn !== (account.expiresOn ?? null) &&
      expiresOn < isoDate(Date.now())
    ) {
      next.expiresOn = t('kasl.accounts.field.expiresOn.past');
    }
    if (!showErrors(next)) start('update');
  };

  const perform: Record<ActionKind, (reason: string) => Promise<string | null>> = {
    update: async (reason) => {
      const trimmedEmail = email.trim();
      let updated: AdminAccount;
      try {
        updated = await api.updateAccount(account.id, {
          displayName: displayName.trim(),
          ...(trimmedEmail === '' ? {} : { email: trimmedEmail }),
          ...(limited ? { expiresOn } : {}),
          version: editForm.data.version,
          reason,
        });
      } catch (cause) {
        // 서버의 필드 오류는 사유 대화상자를 닫고 칸 옆에 보인다. 다시 던져 오류 대화상자로도 알린다
        if (showErrors(fieldErrorsFromApi<EditErrors>(cause) ?? {})) setAction(null);
        throw cause;
      }
      await store(editForm.data, updated, 'edit');
      return t('kasl.accounts.update.done', { name: updated.displayName });
    },
    role: async (reason) => {
      const updated = await api.changeRole(account.id, {
        roleId: Number(roleId),
        version: roleForm.data.version,
        reason,
      });
      await store(roleForm.data, updated, 'role');
      return t('kasl.accounts.role.done', { name, role: updated.roleName });
    },
    suspend: async (reason) => {
      await store(account, await api.suspend(account.id, { reason, version: account.version }));
      return t('kasl.accounts.suspend.done', { name });
    },
    resume: async (reason) => {
      await store(account, await api.resume(account.id, { reason, version: account.version }));
      return t('kasl.accounts.resume.done', { name });
    },
    resend: async (reason) => {
      await store(account, await api.resendInvite(account.id, reason));
      return t('kasl.accounts.resend.done', { name });
    },
    reset: async (reason) => {
      await store(account, await api.issueResetLink(account.id, reason));
      return t('kasl.accounts.reset.done', { name });
    },
    revoke: async (reason) => {
      const { count } = await api.revokeLinks(account.id, reason);
      await refetch();
      return t('kasl.accounts.revoke.done', { count });
    },
    terminate: async (reason) => {
      const { count } = await api.terminateSessions(account.id, reason);
      await refetch();
      return t('kasl.accounts.terminate.done', { count });
    },
  };

  const DIALOG = {
    update: {
      title: 'kasl.accounts.update.title',
      body: 'kasl.accounts.update.body',
      example: 'kasl.reason.example.accountUpdate',
    },
    role: {
      title: 'kasl.accounts.role.title',
      body: 'kasl.accounts.role.body',
      example: 'kasl.reason.example.accountRole',
    },
    suspend: {
      title: 'kasl.accounts.suspend.title',
      body: 'kasl.accounts.suspend.body',
      example: 'kasl.reason.example.accountSuspend',
    },
    resume: {
      title: 'kasl.accounts.resume.title',
      body: 'kasl.accounts.resume.body',
      example: 'kasl.reason.example.accountResume',
    },
    resend: {
      title: 'kasl.accounts.mail.resend',
      body: 'kasl.accounts.resend.body',
      example: 'kasl.reason.example.linkResend',
    },
    reset: {
      title: 'kasl.accounts.reset.title',
      body: 'kasl.accounts.reset.body',
      example: 'kasl.reason.example.linkReset',
    },
    revoke: {
      title: 'kasl.accounts.revoke.title',
      body: 'kasl.accounts.revoke.body',
      example: 'kasl.reason.example.linkRevoke',
    },
    terminate: {
      title: 'kasl.accounts.terminate.title',
      body: 'kasl.accounts.terminate.body',
      example: 'kasl.reason.example.sessions',
    },
  } as const satisfies Record<ActionKind, { title: string; body: string; example: string }>;
  const dialog = action === null ? null : DIALOG[action];

  const selectedTab = tabParam.selected(['info', 'access', 'login']);
  const never = t('kasl.accounts.never');
  const lockedUntil = account.lockedUntil ?? null;

  return (
    <>
      <PageHeader
        title={t('kasl.accounts.detail.heading', { name })}
        description={account.username}
        parent={{ to: ACCOUNTS_PATH, label: t('kasl.accounts.title') }}
      />
      {forms.stale && (
        <div className="mb-4">
          <ConflictNotice
            onReload={() => {
              reloadLatest(query, forms.discard);
            }}
          />
        </div>
      )}
      <PersonalDataNotice />

      <AdminTabs
        label={t('kasl.accounts.tabs')}
        {...(selectedTab === undefined ? {} : { value: selectedTab })}
        onChange={tabParam.select}
        items={[
          {
            id: 'info',
            label: t('kasl.accounts.tab.info'),
            panel: (
              <>
                <Section title={t('kasl.accounts.section.status')}>
                  <dl className="flex flex-col gap-2">
                    <Row label={t('kasl.accounts.column.state')}>
                      <AccountStateBadges account={account} now={now} />
                      {lockedUntil !== null && Date.parse(lockedUntil) > now && (
                        <span>
                          {t('kasl.accounts.lockedUntil', {
                            time: formatDateTime(lockedUntil, locale),
                          })}
                        </span>
                      )}
                    </Row>
                    <Row label={t('kasl.account.role')}>{account.roleName}</Row>
                    <Row label={t('kasl.account.email')}>
                      {account.email ?? t('kasl.account.emailNone')}
                      {hadEmail && (
                        <StatusBadge tone={account.emailVerified ? 'success' : 'warning'}>
                          {account.emailVerified
                            ? t('kasl.account.emailVerified')
                            : t('kasl.account.emailUnverified')}
                        </StatusBadge>
                      )}
                    </Row>
                    {(account.pendingEmail ?? null) !== null && (
                      <Row label={t('kasl.account.emailPending')}>{account.pendingEmail}</Row>
                    )}
                    <Row label={t('kasl.accounts.column.lastLogin')}>
                      {(account.lastLoginAt ?? null) === null
                        ? never
                        : formatDateTime(account.lastLoginAt ?? 0, locale)}
                    </Row>
                    <Row label={t('kasl.accounts.column.passkeys')}>
                      {t('kasl.accounts.passkeyCount', { count: account.passkeyCount })}
                    </Row>
                    <Row label={t('kasl.accounts.field.expiresOn')}>
                      {(account.expiresOn ?? null) === null
                        ? t('kasl.accounts.noExpiry')
                        : formatDate(`${account.expiresOn ?? ''}T00:00:00+09:00`, locale)}
                    </Row>
                    {(account.linkMailStatus ?? null) !== null && (
                      <Row label={t('kasl.accounts.column.mail')}>
                        <LinkMailBadge status={account.linkMailStatus} />
                      </Row>
                    )}
                  </dl>
                </Section>

                <Section title={t('kasl.accounts.section.edit')}>
                  <AdminForm onSubmit={submitUpdate}>
                    <TextField
                      label={t('kasl.accounts.field.displayName')}
                      required
                      autoComplete="off"
                      maxLength={50}
                      value={displayName}
                      error={errors.displayName}
                      inputRef={nameRef}
                      onChange={edit('displayName')}
                    />
                    <TextField
                      label={t('kasl.account.email')}
                      help={t('kasl.accounts.field.email.editHelp')}
                      required={hadEmail}
                      type="email"
                      autoComplete="off"
                      maxLength={254}
                      value={email}
                      error={errors.email}
                      inputRef={emailRef}
                      onChange={edit('email')}
                    />
                    {account.superAdmin ? (
                      <p data-kasl-no-expiry="">{t('kasl.accounts.superAdmin.noExpiry')}</p>
                    ) : (
                      <OptionalDateField
                        name="kasl-account-expiry"
                        label={t('kasl.accounts.field.expiry')}
                        help={t('kasl.accounts.field.expiry.help')}
                        moreHelp={t('kasl.accounts.field.expiry.help.more')}
                        noneLabel={t('kasl.accounts.field.expiry.none')}
                        dateLabel={t('kasl.accounts.field.expiry.date')}
                        dateFieldLabel={t('kasl.accounts.field.expiresOn')}
                        dateHelp={t('kasl.accounts.field.expiresOn.help')}
                        mode={expiryMode}
                        onModeChange={(mode) => {
                          edited.change({ expiryMode: mode });
                          editStatus.reset();
                        }}
                        date={expiresOn}
                        onDateChange={edit('expiresOn')}
                        error={errors.expiresOn}
                        dateRef={expiresOnRef}
                        min={isoDate(now)}
                      />
                    )}
                    <div>
                      <Button
                        type="submit"
                        variant="primary"
                        aria-disabled={busy ? true : undefined}
                      >
                        {t('kasl.accounts.update.action')}
                      </Button>
                    </div>
                    <ActionStatus state={editStatus.state} />
                  </AdminForm>
                </Section>
              </>
            ),
          },
          {
            id: 'access',
            label: t('kasl.accounts.tab.access'),
            panel: (
              <>
                <Section title={t('kasl.accounts.section.role')}>
                  {self ? (
                    <p>{t('kasl.accounts.self.role')}</p>
                  ) : (
                    <>
                      <p>{t('kasl.accounts.role.hint')}</p>
                      {account.superAdmin && (
                        <p className="text-text-muted">{t('kasl.accounts.lastSuperAdmin')}</p>
                      )}
                      <FilterBar className="max-w-xl">
                        <SelectField
                          label={t('kasl.account.role')}
                          value={roleId}
                          onChange={(value) => {
                            role.change({ roleId: value });
                            roleStatus.reset();
                          }}
                          options={roleOptions}
                        />
                        <FilterBarControls>
                          <Button
                            aria-disabled={
                              roleId === String(account.roleId) || busy ? true : undefined
                            }
                            onClick={() => {
                              if (roleId !== String(account.roleId)) start('role');
                            }}
                          >
                            {t('kasl.accounts.role.title')}
                          </Button>
                        </FilterBarControls>
                      </FilterBar>
                      <ActionStatus state={roleStatus.state} />
                    </>
                  )}
                </Section>

                <Section title={t('kasl.accounts.section.access')}>
                  {self && <p>{t('kasl.accounts.self.suspend')}</p>}
                  {!self && account.status === 'DISABLED' && (
                    <div className="flex flex-col items-start gap-2">
                      <p>{t('kasl.accounts.resume.hint')}</p>
                      <Button
                        aria-disabled={busy ? true : undefined}
                        onClick={() => {
                          start('resume');
                        }}
                      >
                        {t('kasl.accounts.resume.title')}
                      </Button>
                    </div>
                  )}
                  {!self && account.status !== 'DISABLED' && (
                    <div className="flex flex-col items-start gap-2">
                      <p>{t('kasl.accounts.suspend.hint')}</p>
                      <div data-kasl-account-offboarding="">
                        <HelpParagraph
                          className="text-text-muted"
                          subject={t('kasl.accounts.suspend.offboarding.subject')}
                          moreHelp={t('kasl.accounts.suspend.offboarding.more')}
                          basis={lawBasis(
                            'safetyStandard',
                            t('kasl.accounts.suspend.offboarding.basis.article'),
                            t('kasl.accounts.suspend.offboarding.basis.summary'),
                          )}
                        >
                          {t('kasl.accounts.suspend.offboarding')}
                        </HelpParagraph>
                      </div>
                      {account.superAdmin && (
                        <p className="text-text-muted">{t('kasl.accounts.lastSuperAdmin')}</p>
                      )}
                      <Button
                        aria-disabled={busy ? true : undefined}
                        onClick={() => {
                          start('suspend');
                        }}
                      >
                        {t('kasl.accounts.suspend.title')}
                      </Button>
                    </div>
                  )}
                  <ActionStatus state={accessStatus.state} />
                </Section>
              </>
            ),
          },
          {
            id: 'login',
            label: t('kasl.accounts.tab.login'),
            panel: (
              <Section title={t('kasl.accounts.section.links')}>
                <div className="flex flex-wrap gap-2">
                  {account.status === 'PENDING' && (
                    <Button
                      aria-disabled={busy ? true : undefined}
                      onClick={() => {
                        start('resend');
                      }}
                    >
                      {t('kasl.accounts.mail.resend')}
                    </Button>
                  )}
                  <Button
                    aria-disabled={busy ? true : undefined}
                    onClick={() => {
                      start('revoke');
                    }}
                  >
                    {t('kasl.accounts.revoke.title')}
                  </Button>
                  <Button
                    aria-disabled={busy ? true : undefined}
                    onClick={() => {
                      start('terminate');
                    }}
                  >
                    {t('kasl.accounts.terminate.title')}
                  </Button>
                </div>
                {self && <p className="mt-4">{t('kasl.accounts.self.reset')}</p>}
                {!self && account.status !== 'DISABLED' && (
                  <div className="mt-4 flex flex-col items-start gap-2">
                    <Notice tone="warning">{t('kasl.accounts.reset.warning')}</Notice>
                    <Button
                      variant="danger"
                      aria-disabled={busy ? true : undefined}
                      onClick={() => {
                        start('reset');
                      }}
                    >
                      {t('kasl.accounts.reset.title')}
                    </Button>
                  </div>
                )}
                <ActionStatus state={linkStatus.state} />
              </Section>
            ),
          },
        ]}
      />
      <p role="status">{busy ? t('kasl.account.working') : ''}</p>

      <ReasonDialog
        open={dialog !== null}
        danger={action === 'reset'}
        title={dialog === null ? '' : t(dialog.title)}
        description={dialog === null ? '' : t(dialog.body, { name })}
        confirmLabel={dialog === null ? '' : t(dialog.title)}
        cancelLabel={t(action === 'revoke' ? 'kasl.confirm.close' : 'kasl.confirm.cancel')}
        reasonExample={dialog === null ? '' : t(dialog.example)}
        busy={busy}
        onCancel={() => {
          setAction(null);
        }}
        onConfirm={(reason) => {
          const kind = action;
          if (kind === null) return;
          const status = {
            update: editStatus,
            role: roleStatus,
            suspend: accessStatus,
            resume: accessStatus,
            resend: linkStatus,
            reset: linkStatus,
            revoke: linkStatus,
            terminate: linkStatus,
          }[kind];
          runAt(status, async () => {
            const message = await perform[kind](reason);
            setAction(null);
            return message;
          });
        }}
      />
    </>
  );
}
