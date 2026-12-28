import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { RadioGroupField, TextAreaField } from '../../admin/AdminForm.tsx';
import { Button } from '../../admin/Button.tsx';
import { useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import {
  type MemberDetail,
  type MemberTermsCancelRequester,
  TERMS_CANCEL_REQUESTERS,
} from './api.ts';
import { useMemberAdminT } from './messages/index.ts';

/**
 * 회원 상세의 조치 구역에 두는 [약관 재동의 취소]와 그 설명: 언제 쓰는지, 가입 자체의 취소는 어디서 하는지. 되돌릴 버전이 있는
 * 회원에게만 그린다
 */
export function MemberTermsCancelAction({
  busy,
  onOpen,
}: {
  /** 다른 조치를 처리하는 중인지 */
  busy: boolean;
  onOpen: () => void;
}) {
  const t = useMemberAdminT();
  const lawBasis = useLawBasis();
  const hintId = useId();
  return (
    <div className="mt-4 flex flex-col items-start gap-2" data-kasl-member-terms-cancel="">
      <HelpParagraph
        id={hintId}
        className="text-text-muted text-help max-w-3xl"
        subject={t('kasl.members.termsCancel.title')}
        moreHelp={t('kasl.members.termsCancel.hint.more')}
        basis={lawBasis(
          'civilAct',
          t('kasl.members.termsCancel.hint.basis.article'),
          t('kasl.members.termsCancel.hint.basis.summary'),
        )}
      >
        {t('kasl.members.termsCancel.hint')}
      </HelpParagraph>
      <Button
        aria-disabled={busy ? true : undefined}
        aria-describedby={hintId}
        onClick={() => {
          if (!busy) onOpen();
        }}
      >
        {t('kasl.members.termsCancel.title')}
      </Button>
    </div>
  );
}

export interface TermsCancelDecision {
  /** 취소할 재동의의 약관 버전. 그 뒤에 한 재동의도 함께 취소된다 */
  termsVersion: number;
  requestedBy: MemberTermsCancelRequester;
  verification: string;
}

export interface TermsCancelFieldErrors {
  termsVersion?: string | undefined;
  requestedBy?: string | undefined;
  verification?: string | undefined;
}

interface MemberTermsCancelDialogProps {
  open: boolean;
  /** 처리 중인지. 확인을 다시 누르지 못하고 취소·Esc로도 닫히지 않는다 */
  busy: boolean;
  member: MemberDetail;
  /** `showErrors`는 서버가 거절한 칸의 오류를 그 칸에 보인다 */
  onConfirm: (
    decision: TermsCancelDecision,
    showErrors: (found: TermsCancelFieldErrors) => void,
  ) => void;
  onCancel: () => void;
}

/**
 * 재동의 취소의 확인 대화상자: 어느 버전에서 어느 버전으로 되돌리는지 보이고, 요청한 사람(기본 선택 없음)과 확인한 방법을 꼭 받는다.
 * 여러 번 다시 동의한 회원이면 취소할 재동의를 먼저 고르고, 함께 취소되는 것과 돌아갈 버전을 선택지마다 보인다.
 * 빈 칸이 있으면 보내지 않고 첫 칸으로 초점을 옮긴다.
 */
export function MemberTermsCancelDialog({ open, ...props }: MemberTermsCancelDialogProps) {
  // 열려 있는 동안만 그린다: 열 때마다 빈 칸에서 시작한다
  return open ? <OpenTermsCancelDialog {...props} /> : null;
}

function OpenTermsCancelDialog({
  busy,
  member,
  onConfirm,
  onCancel,
}: Omit<MemberTermsCancelDialogProps, 'open'>) {
  const t = useMemberAdminT();
  const locale = useLocale();
  const formId = useId();
  const [termsVersion, setTermsVersion] = useState('');
  const [requestedBy, setRequestedBy] = useState<MemberTermsCancelRequester | ''>('');
  const [verification, setVerification] = useState('');
  const [errors, setErrors] = useState<TermsCancelFieldErrors>({});
  const termsRef = useRef<HTMLInputElement>(null);
  const requesterRef = useRef<HTMLInputElement>(null);
  const verificationRef = useRef<HTMLTextAreaElement>(null);
  useUnsavedInput([termsVersion, requestedBy, verification].some((each) => each !== ''));
  const guard = useCloseGuard(busy, onCancel);
  const { agreedVersion, agreedAt, previousAgreements } = member.terms;
  // 마지막은 가입할 때의 동의라 취소할 수 없다. 나머지는 저마다 바로 다음(그 앞에 한) 동의로 돌아간다
  const reagreements = previousAgreements.map((restored, index) => ({
    ...(previousAgreements[index - 1] ?? { version: agreedVersion, agreedAt }),
    restored,
    later: [agreedVersion, ...previousAgreements.map(({ version }) => version)]
      .slice(0, index)
      .reverse(),
  }));
  const many = reagreements.length > 1;

  /** 칸 옆에 오류를 보이고 첫 오류 칸으로 초점을 옮긴다 */
  const show = (found: TermsCancelFieldErrors) => {
    setErrors(found);
    const first =
      found.termsVersion !== undefined
        ? termsRef.current
        : found.requestedBy !== undefined
          ? requesterRef.current
          : found.verification !== undefined
            ? verificationRef.current
            : null;
    if (first !== null) focusByCode(first);
  };
  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const text = verification.trim();
    const found: TermsCancelFieldErrors = {};
    if (many && termsVersion === '') {
      found.termsVersion = t('kasl.members.termsCancel.termsVersion.required');
    }
    if (requestedBy === '') found.requestedBy = t('kasl.members.termsCancel.requestedBy.required');
    if (text === '') found.verification = t('kasl.members.termsCancel.verification.required');
    show(found);
    if (requestedBy === '' || Object.keys(found).length > 0) return;
    onConfirm(
      {
        termsVersion: many ? Number(termsVersion) : agreedVersion,
        requestedBy,
        verification: text,
      },
      show,
    );
  };
  const title = t('kasl.members.termsCancel.title');
  const restored = previousAgreements[0];
  const what = many
    ? t('kasl.members.termsCancel.body.many', {
        name: member.nickname,
        signup: previousAgreements.at(-1)?.version ?? agreedVersion,
      })
    : restored === undefined
      ? ''
      : t('kasl.members.termsCancel.body', {
          name: member.nickname,
          version: agreedVersion,
          previous: restored.version,
          date: formatDate(restored.agreedAt, locale),
        });
  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={[
        what,
        t('kasl.members.termsCancel.effect'),
        t(
          member.identityCheck
            ? 'kasl.members.termsCancel.noMail'
            : 'kasl.members.termsCancel.mail',
        ),
      ].join(' ')}
      initialFocus={many ? termsRef : requesterRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.close')}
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
        {many && (
          <RadioGroupField
            label={t('kasl.members.termsCancel.termsVersion')}
            help={t('kasl.members.termsCancel.termsVersion.help')}
            name="termsCancelVersion"
            required
            value={termsVersion}
            error={errors.termsVersion}
            inputRef={termsRef}
            onChange={(value) => {
              setTermsVersion(value);
              setErrors((current) => ({ ...current, termsVersion: undefined }));
            }}
            options={reagreements.map((item) => {
              const back = {
                version: item.restored.version,
                date: formatDate(item.restored.agreedAt, locale),
              };
              return {
                value: String(item.version),
                label: t('kasl.members.termsCancel.termsVersion.option', {
                  version: item.version,
                  date: formatDate(item.agreedAt, locale),
                }),
                help:
                  item.later.length === 0
                    ? t('kasl.members.termsCancel.termsVersion.restores', back)
                    : t('kasl.members.termsCancel.termsVersion.together', {
                        ...back,
                        versions: item.later.join(', '),
                      }),
              };
            })}
          />
        )}
        <RadioGroupField
          label={t('kasl.members.termsCancel.requestedBy')}
          help={t('kasl.members.termsCancel.requestedBy.help')}
          name="termsCancelRequestedBy"
          required
          value={requestedBy}
          error={errors.requestedBy}
          inputRef={requesterRef}
          onChange={(value) => {
            setRequestedBy(value as MemberTermsCancelRequester);
            setErrors((current) => ({ ...current, requestedBy: undefined }));
          }}
          options={TERMS_CANCEL_REQUESTERS.map((value) => ({
            value,
            label: t(`kasl.members.termsCancel.requestedBy.${value}`),
            ...(value === 'GUARDIAN'
              ? { help: t('kasl.members.termsCancel.requestedBy.GUARDIAN.help') }
              : {}),
          }))}
        />
        <TextAreaField
          label={t('kasl.members.termsCancel.verification')}
          help={t('kasl.members.termsCancel.verification.help')}
          required
          rows={3}
          maxLength={500}
          autoComplete="off"
          value={verification}
          error={errors.verification}
          inputRef={verificationRef}
          onChange={(value) => {
            setVerification(value);
            setErrors((current) => ({ ...current, verification: undefined }));
          }}
        />
      </form>
    </AdminDialog>
  );
}
