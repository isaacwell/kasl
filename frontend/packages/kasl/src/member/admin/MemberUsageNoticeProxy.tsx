import { useShowFailure } from '../../admin/Failure.tsx';
import { useMemberAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { RadioGroupField, TextField } from '../../admin/AdminForm.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button } from '../../admin/Button.tsx';
import { REAUTH_QUERY } from '../../admin/manage/manage-api.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate, formatDateTime, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  MEMBERS_MENU,
  type MemberUsageNoticeAdminState,
  USAGE_NOTICE_PROXY_METHODS,
  type UsageNoticeProxyMethod,
  memberUsageNoticeUrl,
  useMemberAdminApi,
} from './api.ts';
import { Row, Section } from './parts.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';

interface Fields {
  method?: string | undefined;
  methodNote?: string | undefined;
  receivedOn?: string | undefined;
}

interface ProxyDialogProps {
  /** 적는 것: 받지 않기(`true`), 다시 받기(`false`) */
  refuse: boolean;
  /** 가입한 날(KST, `YYYY-MM-DD`). 받은 날은 이 날부터 오늘까지다 */
  createdOn: string;
  memberId: number;
  onDone: (state: MemberUsageNoticeAdminState) => void;
  onCancel: () => void;
}

/**
 * 정보주체가 전화·서면·메일 답장·방문으로 밝힌 뜻을 대신 적는 대화상자. 거부의 방법은 법에 정해져 있지 않아
 * 어느 길로 받은 거부도 따라야 하므로, **받은 방법과 받은 날을 꼭 받고** 묻는 이유를 칸 위에 보인다. 열려 있는 동안만 그린다: 열 때마다 빈 칸에서 시작한다.
 */
function ProxyDialog({ refuse, createdOn, memberId, onDone, onCancel }: ProxyDialogProps) {
  const t = useMemberAdminT();
  const api = useMemberAdminApi();
  const showFailure = useShowFailure();
  const formId = useId();
  const [today] = useState(() => isoDate(Date.now()));
  const [method, setMethod] = useState<UsageNoticeProxyMethod | ''>('');
  const [note, setNote] = useState('');
  const [receivedOn, setReceivedOn] = useState(today);
  const [errors, setErrors] = useState<Fields>({});
  const [busy, setBusy] = useState(false);
  const methodRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLInputElement>(null);
  const dateRef = useRef<HTMLInputElement>(null);
  const guard = useCloseGuard(busy, onCancel);

  const show = (found: Fields) => {
    setErrors(found);
    const element =
      found.method !== undefined
        ? methodRef.current
        : found.methodNote !== undefined
          ? noteRef.current
          : dateRef.current;
    if (element !== null) focusByCode(element);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: Fields = {};
    if (method === '') found.method = t('kasl.members.usageNotice.method.required');
    if (method === 'OTHER' && note.trim() === '') {
      found.methodNote = t('kasl.members.usageNotice.methodNote.required');
    }
    if (receivedOn === '' || receivedOn > today || receivedOn < createdOn) {
      found.receivedOn = t('kasl.members.usageNotice.receivedOn.invalid');
    }
    if (method === '' || Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .chooseMemberUsageNotice(memberId, {
        refuse,
        method,
        methodNote: note.trim() === '' ? null : note.trim(),
        receivedOn,
      })
      .then(
        (state) => {
          onDone(state);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<Fields>>(error);
          if (
            fields !== undefined &&
            (fields.method ?? fields.methodNote ?? fields.receivedOn) !== undefined
          ) {
            show(fields);
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const title = refuse
    ? t('kasl.members.usageNotice.refuse.title')
    : t('kasl.members.usageNotice.accept.title');
  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={t('kasl.members.usageNotice.dialog.why')}
      initialFocus={methodRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {title}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate className="flex flex-col gap-4" onSubmit={submit}>
        <RadioGroupField
          label={t('kasl.members.usageNotice.method')}
          name="usageNoticeProxyMethod"
          required
          value={method}
          error={errors.method}
          inputRef={methodRef}
          onChange={(value) => {
            setMethod(value as UsageNoticeProxyMethod);
            setErrors((current) => ({ ...current, method: undefined }));
          }}
          options={USAGE_NOTICE_PROXY_METHODS.map((value) => ({
            value,
            label: t(`kasl.members.usageNotice.method.${value}`),
          }))}
        />
        <TextField
          label={t('kasl.members.usageNotice.methodNote')}
          help={t('kasl.members.usageNotice.methodNote.help')}
          required={method === 'OTHER'}
          maxLength={200}
          autoComplete="off"
          value={note}
          error={errors.methodNote}
          inputRef={noteRef}
          onChange={(value) => {
            setNote(value);
            setErrors((current) => ({ ...current, methodNote: undefined }));
          }}
        />
        <TextField
          label={t('kasl.members.usageNotice.receivedOn')}
          help={t('kasl.members.usageNotice.receivedOn.help')}
          type="date"
          autoComplete="off"
          required
          min={createdOn}
          max={today}
          value={receivedOn}
          error={errors.receivedOn}
          inputRef={dateRef}
          onChange={(value) => {
            setReceivedOn(value);
            setErrors((current) => ({ ...current, receivedOn: undefined }));
          }}
        />
      </form>
    </AdminDialog>
  );
}

interface SectionProps {
  memberId: number;
  /** 가입한 시각. 받은 날의 하한이다 */
  createdAt: string;
}

/**
 * 회원 상세의 "개인정보 이용·제공 내역 통지" 구역. 운영 주체가 이용·제공 내역 통지 화면에서 알릴 의무가 있다고 답했을 때만 보인다.
 * 지금 거부했는지와 어떤 길로 받았는지를 보이고, 회원 관리 변경 권한이 있으면 받은 거부(또는 다시 받기)를 대신 적는다.
 */
export function MemberUsageNoticeSection({ memberId, createdAt }: SectionProps) {
  const t = useMemberAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useMemberAdminApi();
  const status = useActionStatus();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${MEMBERS_MENU}:UPDATE`);
  const [dialog, setDialog] = useState<boolean | null>(null);
  const headingRef = useRef<HTMLButtonElement>(null);
  const state = useQuery({
    queryKey: apiKey(memberUsageNoticeUrl(memberId)),
    queryFn: ({ signal }) => api.memberUsageNotice(memberId, { signal }),
    // 열 때마다 열람 기록이 남는다: 저절로 다시 부르지 않는다
    staleTime: Infinity,
    ...REAUTH_QUERY,
  });
  if (state.data?.applies !== true) return null;
  const current = state.data;
  const refused = current.refusedAt !== null;
  const how =
    current.method === null
      ? ''
      : current.method === 'SELF' || current.method === 'MAIL_LINK'
        ? t(`kasl.members.usageNotice.via.${current.method}`)
        : current.receivedOn === null
          ? t(`kasl.members.usageNotice.method.${current.method}`)
          : t('kasl.members.usageNotice.via.proxy', {
              method: t(`kasl.members.usageNotice.method.${current.method}`),
              date: formatDate(current.receivedOn, locale),
            });
  return (
    <Section title={t('kasl.members.section.usageNotice')}>
      <HelpParagraph
        className="mb-2 max-w-2xl"
        subject={t('kasl.members.section.usageNotice')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.members.usageNotice.lead.basis.article'),
          t('kasl.members.usageNotice.lead.basis.summary'),
        )}
      >
        {t('kasl.members.usageNotice.lead')}
      </HelpParagraph>
      <dl className="flex flex-col gap-2">
        <Row label={t('kasl.members.usageNotice.status')}>
          <span data-kasl-member-usage-notice="">
            {refused
              ? t('kasl.members.usageNotice.refused', {
                  at: formatDateTime(current.refusedAt ?? '', locale),
                  how,
                })
              : t('kasl.members.usageNotice.receiving')}
          </span>
        </Row>
      </dl>
      {canUpdate && (
        <p className="mt-4">
          <Button
            ref={headingRef}
            onClick={() => {
              status.reset();
              setDialog(!refused);
            }}
          >
            {refused
              ? t('kasl.members.usageNotice.accept.title')
              : t('kasl.members.usageNotice.refuse.title')}
          </Button>
        </p>
      )}
      <ActionStatus state={status.state} className="mt-3" />
      {dialog !== null && (
        <ProxyDialog
          refuse={dialog}
          createdOn={isoDate(createdAt)}
          memberId={memberId}
          onCancel={() => {
            setDialog(null);
          }}
          onDone={(next) => {
            const kind = dialog;
            setDialog(null);
            queryClient.setQueryData(apiKey(memberUsageNoticeUrl(memberId)), next);
            status.finish(
              t(
                kind
                  ? 'kasl.members.usageNotice.refuse.done'
                  : 'kasl.members.usageNotice.accept.done',
              ),
            );
            if (headingRef.current !== null) focusByCode(headingRef.current);
          }}
        />
      )}
    </Section>
  );
}
