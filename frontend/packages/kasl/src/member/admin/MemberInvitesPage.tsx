import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useMemberAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { AdminDialog, ConfirmDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { AdminForm, SelectField, TextField } from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { useShowFailure } from '../../admin/Failure.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { isConflict } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useLanguageName } from '../../admin/type-names.ts';
import { MEMBER_SIGNUP_OPTIONS_URL } from '../api.ts';
import {
  MEMBERS_MENU,
  MEMBERS_PATH,
  MEMBER_INVITES_URL,
  MEMBER_STATS_URL,
  type MemberInvite,
  useMemberAdminApi,
} from './api.ts';

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export interface MemberInvitesPageProps {
  /** 사이트의 언어. 둘 이상이면 초대 메일의 언어를 고르는 칸이 생긴다 */
  locales: readonly string[];
}

/**
 * 회원 초대 (`/members/invites`, 메뉴 `members`). 기한이 남은 초대의 목록(이메일은 가려서 온다)과 보내기·취소.
 * 보내기와 취소는 `UPDATE` 권한과 재인증이 필요하다. 가입 방식이 "초대"가 아닌 사이트에서는 버튼 대신 보낼 수 없는 까닭을 보인다.
 * 가입 방식을 읽지 못했으면 버튼을 그리고, 서버가 보내기를 거부하면(409) 그 글을 대화상자 안에 그대로 보인다.
 * 보내기는 머리말의 [초대 보내기]로 여는 대화상자에서 한다.
 */
export function MemberInvitesPage({ locales }: MemberInvitesPageProps) {
  const t = useMemberAdminT();
  const locale = useLocale();
  const languageName = useLanguageName();
  const api = useMemberAdminApi();
  /** 초대를 보낸 결과. 대화상자가 닫힌 뒤 머리말 아래에 보인다 */
  const sent = useActionStatus();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${MEMBERS_MENU}:UPDATE`);
  const [adding, setAdding] = useState(false);
  const [cancelling, setCancelling] = useState<MemberInvite | null>(null);
  const { busy, run } = useManageAction();

  const invites = useQuery({
    queryKey: apiKey(MEMBER_INVITES_URL),
    queryFn: ({ signal }) => api.invites({ signal }),
  });
  const signupOptions = useQuery({
    queryKey: apiKey(MEMBER_SIGNUP_OPTIONS_URL),
    queryFn: ({ signal }) => api.signupOptions({ signal }),
    enabled: canUpdate,
    retry: false,
  });
  const inviteMode = signupOptions.data === undefined || signupOptions.data.signupMode === 'INVITE';
  // 취소한 초대는 목록에서 빠져 누른 버튼도 사라진다
  const [captionRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_INVITES_URL) }),
      queryClient.invalidateQueries({ queryKey: apiKey(MEMBER_STATS_URL) }),
    ]);

  const cancel = () => {
    const invite = cancelling;
    if (invite === null) return;
    run(async () => {
      await api.cancelInvite(invite.id);
      await refresh();
      setCancelling(null);
      focusList();
      return t('kasl.members.invites.cancelled', { email: invite.maskedEmail });
    });
  };

  if (invites.isPending || signupOptions.isLoading) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('kasl.members.invites.title')}
        description={t('kasl.members.invites.description')}
        actions={
          canUpdate && inviteMode ? (
            <Button
              variant="primary"
              onClick={() => {
                sent.reset();
                setAdding(true);
              }}
            >
              {t('kasl.members.invites.send.title')}
            </Button>
          ) : undefined
        }
        parent={{ to: MEMBERS_PATH, label: t('kasl.members.title') }}
      />
      <PersonalDataNotice />
      {canUpdate && !inviteMode && (
        <div className="mb-8" data-kasl-member-invite-off="">
          <Notice tone="info">{t('kasl.members.invites.off')}</Notice>
        </div>
      )}
      <ActionStatus state={sent.state} className="mb-4" />
      {invites.isError ? (
        <ErrorState onRetry={() => void invites.refetch()} />
      ) : (
        <DataTable
          captionRef={captionRef}
          caption={t('kasl.members.invites.caption')}
          summary={t('kasl.members.invites.summary', { total: invites.data.length })}
          empty={t('kasl.members.invites.empty')}
          columns={[
            {
              id: 'email',
              header: t('kasl.members.field.maskedEmail'),
              rowHeader: true,
              cell: (invite) => invite.maskedEmail,
            },
            {
              id: 'locale',
              nowrap: true,
              header: t('kasl.members.field.locale'),
              cell: (invite) => languageName(invite.locale),
            },
            {
              id: 'createdAt',
              nowrap: true,
              header: t('kasl.members.invites.sentAt'),
              cell: (invite) => formatDateTime(invite.createdAt, locale),
            },
            {
              id: 'expiresAt',
              nowrap: true,
              header: t('kasl.members.invites.expiresAt'),
              cell: (invite) => formatDateTime(invite.expiresAt, locale),
            },
          ]}
          rows={invites.data}
          getRowId={(invite) => String(invite.id)}
          getRowName={(invite) => invite.maskedEmail}
          rowActions={(invite) =>
            canUpdate
              ? [
                  {
                    id: 'cancel',
                    label: t('kasl.members.invites.cancel'),
                    onSelect: () => {
                      setCancelling(invite);
                    },
                  },
                ]
              : []
          }
        />
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      {adding && (
        <SendInviteDialog
          locales={locales}
          onSent={async (address) => {
            setAdding(false);
            await refresh();
            sent.finish(t('kasl.members.invites.sent', { email: address }));
          }}
          onClose={() => {
            setAdding(false);
          }}
        />
      )}
      <ConfirmDialog
        open={cancelling !== null}
        danger
        title={t('kasl.members.invites.cancel')}
        description={t('kasl.members.invites.cancel.body', {
          email: cancelling?.maskedEmail ?? '',
          // 가린 이메일만으로는 앞 글자가 같은 다른 초대와 구분할 수 없다
          at: cancelling === null ? '' : formatDateTime(cancelling.createdAt, locale),
        })}
        confirmLabel={t('kasl.members.invites.cancel')}
        cancelLabel={t('kasl.confirm.close')}
        busy={busy}
        onConfirm={cancel}
        onCancel={() => {
          setCancelling(null);
        }}
      />
    </>
  );
}

/** 초대 보내기 대화상자. 보내지 못하면 입력을 그대로 두고 이유를 대화상자 안에 보인다. */
function SendInviteDialog({
  locales,
  onSent,
  onClose,
}: {
  locales: readonly string[];
  /** 보냈다. 화면이 대화상자를 닫고 목록을 새로 읽은 뒤 알린다 */
  onSent: (address: string) => Promise<unknown>;
  onClose: () => void;
}) {
  const t = useMemberAdminT();
  const languageName = useLanguageName();
  const api = useMemberAdminApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [email, setEmail] = useState('');
  const [mailLocale, setMailLocale] = useState(locales[0] ?? 'ko');
  const [error, setError] = useState<string | undefined>(undefined);
  const [sending, setSending] = useState(false);
  const emailRef = useRef<HTMLInputElement>(null);

  const send = (event: SyntheticEvent) => {
    event.preventDefault();
    if (sending) return;
    const address = email.trim();
    if (!EMAIL.test(address)) {
      setError(
        t(address === '' ? 'kasl.member.error.emailRequired' : 'kasl.member.error.emailFormat'),
      );
      if (emailRef.current !== null) focusByCode(emailRef.current);
      return;
    }
    setError(undefined);
    setSending(true);
    api
      .invite(address, locales.length > 1 ? mailLocale : undefined)
      .then(
        () => onSent(address),
        (reason: unknown) => {
          const fields = fieldErrorsFromApi<{ email: string }>(reason);
          if (fields?.email !== undefined) {
            setError(fields.email);
            if (emailRef.current !== null) focusByCode(emailRef.current);
            return;
          }
          if (isConflict(reason)) {
            showFailure(reason.detail ?? t('kasl.members.invites.notInviteMode'));
            return;
          }
          showFailure(reason);
        },
      )
      .finally(() => {
        setSending(false);
      });
  };

  const guard = useCloseGuard(sending, onClose);

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.members.invites.send.title')}
      initialFocus={emailRef}
      footer={
        <>
          <Button aria-disabled={sending ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={sending ? true : undefined}
          >
            {t('kasl.members.invites.send.action')}
          </Button>
        </>
      }
    >
      <AdminForm id={formId} onSubmit={send}>
        <TextField
          label={t('kasl.members.field.email')}
          help={t('kasl.members.invites.send.help')}
          required
          type="email"
          autoComplete="off"
          maxLength={254}
          value={email}
          error={error}
          inputRef={emailRef}
          onChange={setEmail}
        />
        {locales.length > 1 && (
          <SelectField
            label={t('kasl.members.invites.locale')}
            value={mailLocale}
            onChange={setMailLocale}
            options={locales.map((value) => ({ value, label: languageName(value) }))}
          />
        )}
      </AdminForm>
      <p role="status">{sending ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}
