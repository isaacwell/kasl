import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useMemberAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { AdminDialog, useCloseGuard } from '../../admin/AdminDialog.tsx';
import { RadioGroupField, TextAreaField } from '../../admin/AdminForm.tsx';
import { useCan, useMe } from '../../admin/auth/AuthProvider.tsx';
import { Button } from '../../admin/Button.tsx';
import { LeaveGuardScope, useAllowLeave, useUnsavedInput } from '../../admin/LeaveGuardScope.tsx';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { REAUTH_QUERY } from '../../admin/manage/manage-api.ts';
import {
  RETENTION_HOLDS_PATH,
  retentionHoldNewPathFor,
} from '../../admin/retention/retention-api.ts';
import { AUDIT_LOGS_PATH } from '../../admin/audit/audit-api.ts';
import { Notice } from '../../admin/Notice.tsx';
import { AdminTabs, BackLink, PageHeader, WhenSettled } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { useTabParam } from '../../admin/tab-param.ts';
import { isApiError } from '../../api/errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { NewWindowLink } from '../../headless/NewWindowLink.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useLanguageName } from '../../admin/type-names.ts';
import { MEMBER_SIGNUP_OPTIONS_URL } from '../api.ts';
import type { MemberContentChoice, MemberExtensionOption } from '../types.ts';
import {
  MEMBERS_MENU,
  MEMBERS_PATH,
  MEMBERS_URL,
  type MemberDetail,
  memberUrl,
  useMemberAdminApi,
} from './api.ts';
import { extensionText } from './extension-text.ts';
import { MemberSiteSections } from './MemberSiteSections.tsx';
import { MemberStatusBadge, QueryFailed, Row, Section } from './parts.tsx';
import {
  MemberTermsCancelAction,
  MemberTermsCancelDialog,
  type TermsCancelDecision,
  type TermsCancelFieldErrors,
} from './MemberTermsCancel.tsx';
import {
  MemberTwoStepAction,
  MemberTwoStepDialog,
  type TwoStepDisableDecision,
  type TwoStepDisableErrors,
} from './MemberTwoStep.tsx';
import { MemberUsageNoticeSection } from './MemberUsageNoticeProxy.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { useReasonHelp } from '../../admin/reason-help.ts';
import { TERMS_PATH } from '../../site/Terms.tsx';

type ActionKind =
  'approve' | 'reject' | 'suspend' | 'resume' | 'under14' | 'under14Revert' | 'withdraw';

/** 조치마다의 대화상자: 사유가 꼭 있어야 하는지, 글의 처리를 고르는지, 회원에게 알릴 사유를 받는지, 되돌릴 수 없는지 */
const ACTIONS = {
  approve: { reason: 'none', choice: false, notice: false, danger: false },
  reject: { reason: 'optional', choice: false, notice: false, danger: true },
  suspend: { reason: 'required', choice: false, notice: true, danger: false },
  resume: { reason: 'optional', choice: false, notice: false, danger: false },
  // "만 14세 미만 확인됨" 표시와 되돌리기: 계정을 멈추고 회원에게 기한을 알리는 일이라 사유를 받는다
  under14: { reason: 'required', choice: false, notice: false, danger: true },
  under14Revert: { reason: 'required', choice: false, notice: false, danger: false },
  withdraw: { reason: 'required', choice: true, notice: true, danger: true },
} as const satisfies Record<
  ActionKind,
  { reason: 'none' | 'optional' | 'required'; choice: boolean; notice: boolean; danger: boolean }
>;

interface FieldErrors {
  reason?: string | undefined;
  choice?: string | undefined;
  notice?: string | undefined;
  early?: string | undefined;
}

interface Decision {
  reason: string;
  contentChoice: MemberContentChoice | '';
  /** 회원의 이메일로 알리는 사유(정지, 강제 탈퇴) */
  memberNotice: string;
  /** 정지하고 의견을 받는 기간이 지나기 전에 강제 탈퇴하는 사유. 묻지 않았으면 undefined */
  earlyReason: string | undefined;
}

interface DecisionDialogProps {
  action: ActionKind | null;
  /** 처리 중인지. 확인을 다시 누르지 못하고 취소·Esc로도 닫히지 않는다 */
  busy: boolean;
  name: string;
  /** "만 14세 미만 확인됨"의 보호자 동의 기한(예: "5일") */
  under14Deadline: string;
  /** 사이트가 보호자 동의를 받을 수 있는지: 못 받으면 "동의를 기다린다"가 아니라 기한 뒤 파기를 알린다 */
  guardianConsentAvailable: boolean;
  /** 되돌릴 수 있는 기한(만 14세 미만 표시를 되돌릴 때) */
  revertUntil: string;
  /** 근거가 "기타"인 자동 삭제 보류가 걸린 회원: 가입 거절의 사유도 꼭 받는다 */
  reasonRequired: boolean;
  /** 복원 뒤 본인 확인이 필요해 정지된 회원: 해제해도 메일을 보내지 않는다 */
  identityCheck: boolean;
  /** 정지한 때. 정지 중이 아니면 null */
  suspendedAt: string | null;
  /** 강제 탈퇴 전에 정지하고 의견을 받는 기간 */
  termination: MemberDetail['termination'];
  onConfirm: (decision: Decision) => void;
  onCancel: () => void;
}

/**
 * 회원 조치의 확인 대화상자. 사유는 감사 로그에 남는다. 강제 탈퇴는 그 회원이 쓴 글을 남길지 지울지를 **반드시 고른다**
 * (기본 선택 없음). 오류가 있으면 보내지 않고 첫 오류 칸으로 초점을 옮긴다.
 */
function DecisionDialog({ action, ...props }: DecisionDialogProps) {
  // 열려 있는 동안만 그린다: 다른 조치로 열 때마다 빈 칸에서 시작한다
  return action === null ? null : <OpenDecisionDialog action={action} {...props} />;
}

function OpenDecisionDialog({
  action,
  busy,
  name,
  under14Deadline,
  guardianConsentAvailable,
  revertUntil,
  reasonRequired,
  identityCheck,
  suspendedAt,
  termination,
  onConfirm,
  onCancel,
}: DecisionDialogProps & { action: ActionKind }) {
  const t = useMemberAdminT();
  const locale = useLocale();
  const reasonHelp = useReasonHelp();
  const lawBasis = useLawBasis();
  const formId = useId();
  const [reason, setReason] = useState('');
  const [choice, setChoice] = useState<MemberContentChoice | ''>('');
  const [notice, setNotice] = useState('');
  const [early, setEarly] = useState('');
  const [errors, setErrors] = useState<FieldErrors>({});
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const choiceRef = useRef<HTMLInputElement>(null);
  const noticeRef = useRef<HTMLTextAreaElement>(null);
  const earlyRef = useRef<HTMLTextAreaElement>(null);
  const cancelRef = useRef<HTMLButtonElement>(null);
  const base = ACTIONS[action];
  const spec =
    reasonRequired && base.reason === 'optional' ? { ...base, reason: 'required' as const } : base;
  /** 정지하고 의견을 받는 기간이 지나기 전의 강제 탈퇴: 기다리지 않는 사유를 받는다 */
  const askEarly = action === 'withdraw' && !termination.passed;
  useUnsavedInput([reason, choice, notice, early].some((each) => each !== ''));

  const guard = useCloseGuard(busy, onCancel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: FieldErrors = {};
    if (spec.choice && choice === '') found.choice = t('kasl.members.withdraw.choice.required');
    if (spec.reason === 'required' && reason.trim() === '')
      found.reason = t('kasl.reason.required');
    if (spec.notice && notice.trim() === '') found.notice = t('kasl.members.memberNotice.required');
    if (askEarly && early.trim() === '')
      found.early = t('kasl.members.withdraw.earlyReason.required');
    setErrors(found);
    // 화면의 차례대로 첫 오류 칸
    const first = (
      [
        [found.early, earlyRef],
        [found.choice, choiceRef],
        [found.reason, reasonRef],
        [found.notice, noticeRef],
      ] as const
    ).find(([error]) => error !== undefined);
    if (first !== undefined) {
      if (first[1].current !== null) focusByCode(first[1].current);
      return;
    }
    onConfirm({
      reason: reason.trim(),
      contentChoice: choice,
      memberNotice: notice.trim(),
      earlyReason: askEarly ? early.trim() : undefined,
    });
  };

  // 되돌릴 수 없는 일은 처음 초점을 취소에 둔다(Enter를 잘못 눌러 실행되지 않게)
  const cancelFirst = spec.danger || spec.reason === 'none';
  const title = t(`kasl.members.${action}.title`);
  // 정지와 만 14세 미만 표시는 입력할 사실이 정해져 있어 전용 도움말을 쓰고, 나머지는 공용 도움말에 조치마다의 예를 붙인다
  const reasonGuide = (): string => {
    if (action === 'approve') return '';
    if (action === 'suspend' || action === 'under14') return t(`kasl.members.${action}.reasonHelp`);
    const example = t(`kasl.members.${action}.reasonExample`);
    return spec.reason === 'required'
      ? reasonHelp(example)
      : `${t('kasl.members.reason.optional')} ${example}`;
  };
  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={title}
      description={
        action === 'under14' ? (
          <HelpParagraph
            subject={t('kasl.members.under14.subject')}
            // 기한은 법이 직접 정한 값이 아니라 지침 제13조 ②에 맞춘 것이라 근거 버튼이 아니라 (?)로 설명한다
            moreHelp={t('kasl.members.under14.body.more')}
            basis={lawBasis(
              'pipa',
              t('kasl.members.under14.body.basis.article'),
              t('kasl.members.under14.body.basis.summary'),
            )}
          >
            {t(
              guardianConsentAvailable
                ? 'kasl.members.under14.body'
                : 'kasl.members.under14.body.unavailable',
              { name, deadline: under14Deadline },
            )}
          </HelpParagraph>
        ) : action === 'under14Revert' ? (
          t('kasl.members.under14Revert.body', { name, until: revertUntil })
        ) : action === 'resume' ? (
          `${t('kasl.members.resume.body', { name })} ${t(
            identityCheck ? 'kasl.members.resume.noMail' : 'kasl.members.resume.mail',
          )}`
        ) : (
          t(`kasl.members.${action}.body`, { name })
        )
      }
      initialFocus={cancelFirst ? cancelRef : reasonRef}
      pinFooter={cancelFirst}
      footer={
        <>
          <Button ref={cancelRef} aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant={spec.danger ? 'danger' : 'primary'}
            aria-disabled={busy ? true : undefined}
          >
            {title}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate className="flex flex-col gap-4" onSubmit={submit}>
        {action === 'withdraw' && (
          <p data-kasl-member-termination="">
            {suspendedAt === null || termination.suspendedDays === null
              ? t('kasl.members.withdraw.notSuspended', { period: termination.periodDays })
              : t(
                  termination.passed
                    ? 'kasl.members.withdraw.period.passed'
                    : 'kasl.members.withdraw.period.early',
                  {
                    date: formatDate(suspendedAt, locale),
                    days: termination.suspendedDays,
                    period: termination.periodDays,
                  },
                )}
          </p>
        )}
        {askEarly && (
          <TextAreaField
            label={t('kasl.members.withdraw.earlyReason')}
            help={t('kasl.members.withdraw.earlyReason.help')}
            required
            rows={2}
            maxLength={300}
            autoComplete="off"
            value={early}
            error={errors.early}
            inputRef={earlyRef}
            onChange={(value) => {
              setEarly(value);
              setErrors((current) => ({ ...current, early: undefined }));
            }}
          />
        )}
        {spec.choice && (
          <RadioGroupField
            label={t('kasl.members.withdraw.choice.label')}
            help={t('kasl.members.withdraw.choice.help')}
            name="contentChoice"
            required
            value={choice}
            error={errors.choice}
            inputRef={choiceRef}
            onChange={(value) => {
              setChoice(value as MemberContentChoice);
              setErrors((current) => ({ ...current, choice: undefined }));
            }}
            options={[
              {
                value: 'KEEP',
                label: t('kasl.members.withdraw.choice.keep'),
                // 남긴 글과 사람을 잇는 기록은 남지 않는다: 고르는 순간에 알린다
                help: t('kasl.members.withdraw.choice.keepNotice'),
              },
              { value: 'DELETE', label: t('kasl.members.withdraw.choice.delete') },
            ]}
          />
        )}
        {spec.reason !== 'none' && (
          <TextAreaField
            label={t('kasl.reason.label')}
            help={reasonGuide()}
            // 정지 사유는 나중의 다툼과 해제 판단에 쓴다: 묻는 이유는 같은 칸의 (?)에 둔다
            {...(action === 'suspend'
              ? { moreHelp: t('kasl.members.suspend.reasonHelp.more') }
              : {})}
            required={spec.reason === 'required'}
            rows={3}
            maxLength={500}
            autoComplete="off"
            value={reason}
            error={errors.reason}
            inputRef={reasonRef}
            onChange={(value) => {
              setReason(value);
              setErrors((current) => ({ ...current, reason: undefined }));
            }}
          />
        )}
        {(action === 'suspend' || action === 'withdraw') && (
          <>
            <TextAreaField
              label={t('kasl.members.memberNotice.label')}
              help={
                action === 'suspend'
                  ? `${t('kasl.members.suspend.memberNotice.help')} ${t('kasl.members.suspend.memberNotice.example')}`
                  : t('kasl.members.withdraw.memberNotice.help')
              }
              required
              rows={4}
              maxLength={500}
              autoComplete="off"
              value={notice}
              error={errors.notice}
              inputRef={noticeRef}
              onChange={(value) => {
                setNotice(value);
                setErrors((current) => ({ ...current, notice: undefined }));
              }}
            />
            {/* 어느 조항에 해당하는지 확인한다. 적던 글이 남게 새 창으로 연다 */}
            <p>
              <NewWindowLink
                href={TERMS_PATH}
                className="text-link inline-flex min-h-6 items-center underline underline-offset-4"
              >
                {t('kasl.members.terms.link')}
              </NewWindowLink>
            </p>
          </>
        )}
      </form>
    </AdminDialog>
  );
}

/**
 * 회원 상세 (`/members/:id`, 메뉴 `members`). **재인증이 필요하다**: 이메일 원문이 들어 있고, 이 화면을 여는 것이
 * 감사 로그에 남는다(민감정보 칸에 값이 있으면 `member.sensitive.view`도 남는다). 그 사실을 화면 위에 알린다.
 *
 * 조치는 상태에 맞는 것만 그린다: 승인·거절(승인 대기), 정지(활성), 정지 해제(정지), 강제 탈퇴(언제나, `DELETE` 권한).
 * 다른 사람이 먼저 바꿨으면(409) 최신 내용을 다시 불러온다.
 */
export function MemberDetailPage() {
  const t = useMemberAdminT();
  const api = useMemberAdminApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const member = useQuery({
    queryKey: apiKey(memberUrl(id)),
    queryFn: ({ signal }) => api.member(id, { signal }),
    enabled: valid,
    // 열 때마다 열람 기록이 남는 화면이다: 저절로 다시 부르지 않는다
    staleTime: Infinity,
    ...REAUTH_QUERY,
  });
  const options = useQuery({
    queryKey: apiKey(MEMBER_SIGNUP_OPTIONS_URL),
    queryFn: ({ signal }) => api.signupOptions({ signal }),
    enabled: member.data !== undefined,
  });
  // 추가 항목과 이용 내역 통지 구역이 늦게 오면 조치 구역 위에 붙어 조치 버튼을 민다: 첫 응답이 모두 온 뒤 한 번에
  // 보인다. 주소의 번호만 바뀌면 다시 기다린다
  const settled = useFirstLoadsSettled(!member.isPending, id);

  if (!valid || isApiError(member.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.members.notFound.title')}
          description={t('kasl.members.notFound.body')}
        />
        <BackLink to={MEMBERS_PATH} label={t('kasl.members.title')} />
      </>
    );
  }
  if (member.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(member)) {
    return (
      <QueryFailed
        title={t('kasl.members.detail.title')}
        error={member.error}
        onRetry={() => void member.refetch()}
      />
    );
  }
  return (
    <WhenSettled settled={settled}>
      <LeaveGuardScope>
        <Detail
          member={member.data}
          extensions={options.data?.extensions ?? []}
          reload={() => member.refetch()}
        />
      </LeaveGuardScope>
    </WhenSettled>
  );
}

/** 보호자 동의 기한을 사람이 읽는 길이로: 날 단위로 나누어떨어지면 일, 아니면 시간이나 분 */
function deadlineText(minutes: number, t: ReturnType<typeof useMemberAdminT>): string {
  if (minutes % (24 * 60) === 0)
    return t('kasl.members.deadline.days', { count: minutes / (24 * 60) });
  if (minutes % 60 === 0) return t('kasl.members.deadline.hours', { count: minutes / 60 });
  return t('kasl.members.deadline.minutes', { count: minutes });
}

/** 화면의 탭 (`?tab=`) */
const MEMBER_TAB = { info: 'info', consents: 'consents', actions: 'actions' } as const;

interface DetailProps {
  member: MemberDetail;
  extensions: readonly MemberExtensionOption[];
  reload: () => Promise<unknown>;
}

function Detail({ member, extensions, reload }: DetailProps) {
  const t = useMemberAdminT();
  const tabParam = useTabParam();
  const under14HintId = useId();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const languageName = useLanguageName();
  const api = useMemberAdminApi();
  const navigate = useNavigate();
  const allowLeave = useAllowLeave();
  const queryClient = useQueryClient();
  const canUpdate = useCan(`${MEMBERS_MENU}:UPDATE`);
  const canDelete = useCan(`${MEMBERS_MENU}:DELETE`);
  const me = useMe();
  // 근거가 "기타"인 자동 삭제 보류는 가입 거절·강제 탈퇴에 사유를 꼭 받는다. 법적 근거의 보류는 사본이 있어 막지 않는다
  const [action, setAction] = useState<ActionKind | null>(null);
  const [cancellingTerms, setCancellingTerms] = useState(false);
  const [disablingTwoStep, setDisablingTwoStep] = useState(false);
  const [now] = useState(() => Date.now());
  const status = useActionStatus();
  const { busy, run, runAt } = useManageAction({
    onConflict: () => {
      setAction(null);
      setCancellingTerms(false);
      setDisablingTwoStep(false);
      return reload();
    },
  });
  // 조치하면 상태가 바뀌어 누른 버튼이 사라진다(정지와 해제는 한 버튼이라 남는다)
  const [actionsRef, focusActions] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  /** 작업 중이거나 409 뒤 최신 내용을 다시 불러오는 동안에는 열지 않는다: 낡은 버전으로 보내게 된다 */
  const start = (kind: ActionKind) => {
    if (busy) return;
    setAction(kind);
  };
  const name = member.nickname;
  const time = (value: string | null) =>
    value === null ? t('kasl.members.none') : formatDateTime(value, locale);

  const store = async (updated: MemberDetail) => {
    queryClient.setQueryData(apiKey(memberUrl(member.id)), updated);
    await queryClient.invalidateQueries({ queryKey: [MEMBERS_URL] });
  };
  /** 회원 행이 없어지는 조치(거절, 강제 탈퇴): 목록으로 돌아가 결과를 알린다 */
  const gone = async () => {
    queryClient.removeQueries({ queryKey: apiKey(memberUrl(member.id)) });
    await queryClient.invalidateQueries({ queryKey: [MEMBERS_URL] });
    // 조치를 마쳤지만 대화상자에는 아직 적은 사유가 있다
    allowLeave();
    await navigate(MEMBERS_PATH);
  };

  const confirm = ({ reason, contentChoice, memberNotice, earlyReason }: Decision) => {
    const kind = action;
    if (kind === null) return;
    const optional = reason === '' ? undefined : reason;
    const act = async () => {
      switch (kind) {
        case 'approve':
          await store(await api.approve(member.id, member.version));
          break;
        case 'suspend':
          await store(await api.suspend(member.id, member.version, reason, memberNotice));
          break;
        case 'resume':
          await store(await api.resume(member.id, member.version, optional));
          break;
        case 'under14':
          await store(await api.markUnder14(member.id, member.version, reason));
          break;
        case 'under14Revert':
          await store(await api.revertUnder14(member.id, member.version, reason));
          break;
        case 'reject':
          await api.reject(member.id, member.version, optional);
          await gone();
          break;
        case 'withdraw':
          if (contentChoice === '') return null;
          try {
            await api.forceWithdraw(member.id, reason, contentChoice, memberNotice, earlyReason);
          } catch (error) {
            // 대화상자를 연 사이 기간이 지났거나 정지가 풀렸다: 다시 읽어 묻는 칸을 맞춘다
            if (isApiError(error, 'validation')) await reload();
            throw error;
          }
          await gone();
          break;
      }
      setAction(null);
      focusActions();
      return t(`kasl.members.${kind}.done`, { name });
    };
    // 목록으로 가는 조치만 알림으로, 이 화면에 머무는 조치는 조치 버튼 아래에 결과를 보인다
    if (kind === 'reject' || kind === 'withdraw') run(act, { keepOnNavigate: true });
    else runAt(status, act);
  };

  const cancelTerms = (
    decision: TermsCancelDecision,
    showErrors: (found: TermsCancelFieldErrors) => void,
  ) => {
    runAt(status, async () => {
      let updated: MemberDetail;
      try {
        updated = await api.cancelTermsAgreement(member.id, {
          version: member.version,
          agreedVersion: member.terms.agreedVersion,
          ...decision,
        });
      } catch (error: unknown) {
        // 서버가 거절한 칸은 그 칸에 알린다(확인한 방법에 든 신분증의 번호)
        const verification = fieldErrorsFromApi<TermsCancelDecision>(error)?.verification;
        if (verification === undefined) throw error;
        showErrors({ verification });
        return null;
      }
      await store(updated);
      setCancellingTerms(false);
      // 더 취소할 재동의가 없으면 이 조치의 버튼이 사라진다
      focusActions();
      return t('kasl.members.termsCancel.done', { name, version: updated.terms.agreedVersion });
    });
  };

  const disableTwoStep = (
    decision: TwoStepDisableDecision,
    showErrors: (found: TwoStepDisableErrors) => void,
  ) => {
    runAt(status, async () => {
      let updated: MemberDetail;
      try {
        updated = await api.disableTwoStep(member.id, { version: member.version, ...decision });
      } catch (error: unknown) {
        // 서버가 거절한 칸은 그 칸에 알린다(신분증의 번호)
        const found = fieldErrorsFromApi<TwoStepDisableDecision>(error);
        if (found?.verification === undefined && found?.reason === undefined) throw error;
        showErrors(found);
        return null;
      }
      await store(updated);
      setDisablingTwoStep(false);
      // 이 조치의 버튼이 사라진다
      focusActions();
      return t(
        member.identityCheck ? 'kasl.members.twoStep.done.noMail' : 'kasl.members.twoStep.done',
        { name },
      );
    });
  };

  const actionable = canUpdate || canDelete;
  const selectedTab = tabParam.selected([
    MEMBER_TAB.info,
    MEMBER_TAB.consents,
    ...(actionable ? [MEMBER_TAB.actions] : []),
  ]);
  const locked = member.lockedUntil !== null && Date.parse(member.lockedUntil) > now;
  const sensitiveShown = extensions.some((extension) =>
    extension.fields.some(
      (field) =>
        field.sensitive && (member.extensions[extension.key]?.[field.name] ?? null) !== null,
    ),
  );
  return (
    <>
      <PageHeader
        title={t('kasl.members.detail.heading', { name })}
        parent={{ to: MEMBERS_PATH, label: t('kasl.members.title') }}
      />
      <PersonalDataNotice>
        {sensitiveShown && t('kasl.members.detail.audit.sensitive')}
      </PersonalDataNotice>

      {/* 복원 뒤 이메일이 이전 값으로 돌아가 자동으로 정지된 계정: 본인 확인 뒤 정지를 풀라고 안내한다 */}
      {member.identityCheck && (
        <div className="mb-4" data-kasl-identity-check="">
          <Notice tone="warning">{t('kasl.members.identityCheck')}</Notice>
        </div>
      )}
      <AdminTabs
        label={t('kasl.members.tabs')}
        {...(selectedTab === undefined ? {} : { value: selectedTab })}
        onChange={tabParam.select}
        items={[
          {
            id: MEMBER_TAB.info,
            label: t('kasl.members.tab.info'),
            panel: (
              <>
                <Section title={t('kasl.members.section.basic')}>
                  <dl className="flex flex-col gap-2">
                    <Row label={t('kasl.members.field.status')}>
                      <MemberStatusBadge status={member.status} />
                      {locked && (
                        <StatusBadge tone="warning">
                          {t('kasl.members.lockedUntil', { time: time(member.lockedUntil) })}
                        </StatusBadge>
                      )}
                    </Row>
                    <Row label={t('kasl.members.field.email')}>
                      {member.email}
                      <StatusBadge tone="success">
                        {t('kasl.members.emailVerified', {
                          date: formatDate(member.emailVerifiedAt, locale),
                        })}
                      </StatusBadge>
                    </Row>
                    <Row label={t('kasl.members.field.nickname')}>{member.nickname}</Row>
                    <Row label={t('kasl.members.field.locale')}>{languageName(member.locale)}</Row>
                    <Row label={t('kasl.members.field.createdAt')}>{time(member.createdAt)}</Row>
                    <Row label={t('kasl.members.field.lastLoginAt')}>
                      {member.lastLoginAt === null
                        ? t('kasl.members.never')
                        : time(member.lastLoginAt)}
                    </Row>
                    <Row label={t('kasl.members.field.twoStep')}>
                      {member.twoStepEnabledAt === null
                        ? t('kasl.members.twoStep.off')
                        : t('kasl.members.twoStep.on', {
                            date: formatDate(member.twoStepEnabledAt, locale),
                          })}
                    </Row>
                    <Row label={t('kasl.members.field.statusChangedAt')}>
                      {time(member.statusChangedAt)}
                    </Row>
                    {/* 처리하지 않은 가입 신청은 보관 기간이 지나면 야간 작업이 삭제한다 */}
                    {member.approvalExpiresAt !== null && (
                      <Row label={t('kasl.members.field.approvalExpiresAt')}>
                        {t('kasl.members.approval.expires', {
                          until: time(member.approvalExpiresAt),
                        })}
                      </Row>
                    )}
                    <Row label={t('kasl.members.field.policyVersion')}>
                      {member.policyVersion === null
                        ? t('kasl.members.none')
                        : t('kasl.members.policyVersion', { version: member.policyVersion })}
                    </Row>
                    <Row label={t('kasl.members.field.terms')}>
                      {t('kasl.members.terms', {
                        version: member.terms.agreedVersion,
                        date: formatDate(member.terms.agreedAt, locale),
                      })}
                      {member.terms.agreementRequired && (
                        <>
                          {' '}
                          <span data-kasl-member-terms-required="">
                            {t('kasl.members.termsRequired', {
                              version: member.terms.currentVersion ?? '',
                            })}
                          </span>
                        </>
                      )}
                      {member.terms.previousAgreements.length > 0 && (
                        <>
                          {' '}
                          <span data-kasl-member-terms-previous="">
                            {t('kasl.members.termsPrevious', {
                              versions: member.terms.previousAgreements
                                .map(({ version, agreedAt }) =>
                                  t('kasl.members.termsRecord', {
                                    version,
                                    date: formatDate(agreedAt, locale),
                                  }),
                                )
                                .join(', '),
                            })}
                          </span>
                        </>
                      )}
                    </Row>
                    {member.dormantNoticeAt !== null && (
                      <Row label={t('kasl.members.field.dormantNoticeAt')}>
                        {time(member.dormantNoticeAt)}
                      </Row>
                    )}
                    {/* 아동 가입과 "만 14세 미만 확인됨"의 법정대리인 동의. 보호자의 DI는 서버가 내보내지 않는다 */}
                    {member.guardian !== null && (
                      <Row label={t('kasl.members.field.guardian')}>
                        {member.guardian.stage === 'REQUIRED'
                          ? t(
                              member.guardianConsentAvailable
                                ? 'kasl.members.guardian.required'
                                : 'kasl.members.guardian.required.unavailable',
                              {
                                until:
                                  member.guardian.expiresAt === null
                                    ? ''
                                    : time(member.guardian.expiresAt),
                              },
                            )
                          : t(
                              member.guardian.basis === 'restore'
                                ? 'kasl.members.guardian.restored'
                                : 'kasl.members.guardian.consented',
                              {
                                at:
                                  member.guardian.consentedAt === null
                                    ? ''
                                    : time(member.guardian.consentedAt),
                                provider: member.guardian.provider ?? '',
                                version: member.guardian.statementVersion ?? '',
                              },
                            )}
                        {member.guardian.turned14At !== null && (
                          <>
                            {' '}
                            {t('kasl.members.guardian.turned14', {
                              at: time(member.guardian.turned14At),
                            })}
                          </>
                        )}
                      </Row>
                    )}
                  </dl>
                  {/* 보호자가 동의한 아동 회원: 법정대리인의 요청·이의를 처리하는 순서 (제38조 ②). 만 14세가 된 뒤에는 본인이 요청한다 */}
                  {member.guardian !== null &&
                    member.guardian.stage !== 'REQUIRED' &&
                    member.guardian.turned14At === null && (
                      <div className="mt-4" data-kasl-member-guardian-requests="">
                        <Notice tone="info" title={t('kasl.members.guardianRequests.title')}>
                          <div className="flex flex-col gap-2">
                            <HelpParagraph
                              subject={t('kasl.members.guardianRequests.title')}
                              moreHelp={t('kasl.members.guardianRequests.lead.more')}
                              basis={lawBasis(
                                'pipa',
                                t('kasl.members.guardianRequests.lead.basis.article'),
                                t('kasl.members.guardianRequests.lead.basis.summary'),
                              )}
                            >
                              {t('kasl.members.guardianRequests.lead')}
                            </HelpParagraph>
                            <span>{t('kasl.members.guardianRequests.verify')}</span>
                            <span>{t('kasl.members.guardianRequests.handle')}</span>
                            <span>{t('kasl.members.guardianRequests.objection')}</span>
                          </div>
                        </Notice>
                      </div>
                    )}
                </Section>

                {extensions.length > 0 && (
                  <Section title={t('kasl.members.section.extensions')}>
                    <dl className="flex flex-col gap-2">
                      {extensions.flatMap((extension) =>
                        extension.fields.map((field) => {
                          const unreadable = member.unreadableExtensions.includes(extension.key);
                          const value = member.extensions[extension.key]?.[field.name] ?? null;
                          return (
                            <Row key={`${extension.key}.${field.name}`} label={field.label}>
                              {/* 여러 줄 글의 줄바꿈을 그대로 보인다 */}
                              <span className="whitespace-pre-line">
                                {unreadable
                                  ? t('kasl.members.extension.unreadable')
                                  : extensionText(field, value, locale, t)}
                              </span>
                              {field.sensitive && (
                                <StatusBadge tone="warning">
                                  {t('kasl.members.sensitive')}
                                </StatusBadge>
                              )}
                            </Row>
                          );
                        }),
                      )}
                    </dl>
                  </Section>
                )}
                <MemberSiteSections memberId={member.id} />
              </>
            ),
          },
          {
            id: MEMBER_TAB.consents,
            label: t('kasl.members.tab.consents'),
            panel: (
              <>
                <Section title={t('kasl.members.section.consents')}>
                  {member.consents.length === 0 ? (
                    <p>{t('kasl.members.consents.none')}</p>
                  ) : (
                    <ul className="flex list-disc flex-col gap-1 ps-6">
                      {member.consents.map((consent) => (
                        <li key={consent.item}>
                          {consent.name}:{' '}
                          {consent.agreed
                            ? t('kasl.members.consents.agreed', {
                                date: formatDate(consent.agreedAt ?? '', locale),
                              })
                            : t('kasl.members.consents.notAgreed')}
                        </li>
                      ))}
                    </ul>
                  )}
                </Section>

                {/* 개인정보 이용·제공 내역 통지의 거부: 사이트가 통지 대상일 때만 보인다 */}
                <MemberUsageNoticeSection memberId={member.id} createdAt={member.createdAt} />
              </>
            ),
          },
          ...(actionable
            ? [
                {
                  id: MEMBER_TAB.actions,
                  label:
                    member.status === 'APPROVAL_PENDING'
                      ? t('kasl.members.tab.actionsApproval')
                      : t('kasl.members.tab.actions'),
                  panel: (
                    <Section headingRef={actionsRef} title={t('kasl.members.section.actions')}>
                      {/* 자동 삭제 보류가 걸린 회원: 가입 거절·강제 탈퇴를 누르기 전에 알린다 */}
                      {member.purgeCheck !== 'FREE' && (
                        <div className="mb-4">
                          <Notice tone="warning">
                            {t(`kasl.members.retention.${member.purgeCheck}`)}{' '}
                            {me.superAdmin && (
                              <Link to={RETENTION_HOLDS_PATH} className="underline">
                                {t('kasl.members.retention.link')}
                              </Link>
                            )}
                          </Notice>
                        </div>
                      )}
                      {/* 정지 메일이 "확인한 뒤 결과를 알려 드립니다"라고 약속한다. 사유는 감사 로그에만 있으므로 그 자리로 잇는다 */}
                      {member.status === 'SUSPENDED' && (
                        <div className="mb-4" data-kasl-suspended-guide="">
                          <Notice tone="info">
                            {!member.identityCheck && (
                              <p>{t('kasl.members.suspended.objection')}</p>
                            )}
                            <p>
                              {me.superAdmin ? (
                                <Link
                                  to={`${AUDIT_LOGS_PATH}?targetType=member&targetId=${member.id}&action=member.suspend`}
                                  className="underline"
                                >
                                  {t('kasl.members.suspended.reasonLink')}
                                </Link>
                              ) : (
                                t('kasl.members.suspended.reasonAsk')
                              )}
                            </p>
                          </Notice>
                        </div>
                      )}
                      {/* 수사·분쟁으로 이 회원의 정보를 남겨야 하면 여기서 바로 보류를 건다(대상을 채워 연다) */}
                      {me.superAdmin && (
                        <p className="mb-4">
                          <Link
                            to={retentionHoldNewPathFor('member', member.id)}
                            className="underline"
                            data-kasl-retention-new=""
                          >
                            {t('kasl.members.retention.new')}
                          </Link>
                        </p>
                      )}
                      <div className="flex flex-wrap gap-2">
                        {canUpdate && member.status === 'APPROVAL_PENDING' && (
                          <>
                            <Button
                              variant="primary"
                              aria-disabled={busy ? true : undefined}
                              onClick={() => {
                                start('approve');
                              }}
                            >
                              {t('kasl.members.approve.title')}
                            </Button>
                            <Button
                              aria-disabled={busy ? true : undefined}
                              onClick={() => {
                                start('reject');
                              }}
                            >
                              {t('kasl.members.reject.title')}
                            </Button>
                          </>
                        )}
                        {canUpdate &&
                          (member.status === 'ACTIVE' || member.status === 'SUSPENDED') && (
                            <Button
                              aria-disabled={busy ? true : undefined}
                              onClick={() => {
                                start(member.status === 'ACTIVE' ? 'suspend' : 'resume');
                              }}
                            >
                              {t(
                                member.status === 'ACTIVE'
                                  ? 'kasl.members.suspend.title'
                                  : 'kasl.members.resume.title',
                              )}
                            </Button>
                          )}
                        {/* 나이를 속인 가입: 아동 가입이 아닌 활성 계정만 표시하고, 기한 안에만 되돌린다 */}
                        {canUpdate && member.status === 'ACTIVE' && member.guardian === null && (
                          <Button
                            aria-disabled={busy ? true : undefined}
                            aria-describedby={under14HintId}
                            onClick={() => {
                              start('under14');
                            }}
                          >
                            {t('kasl.members.under14.title')}
                          </Button>
                        )}
                        {canUpdate &&
                          member.status === 'GUARDIAN_REQUIRED' &&
                          member.guardian !== null &&
                          member.guardian.expiresAt !== null &&
                          Date.parse(member.guardian.expiresAt) > now && (
                            <Button
                              aria-disabled={busy ? true : undefined}
                              onClick={() => {
                                start('under14Revert');
                              }}
                            >
                              {t('kasl.members.under14Revert.title')}
                            </Button>
                          )}
                      </div>
                      {canUpdate && member.status === 'ACTIVE' && member.guardian === null && (
                        <p id={under14HintId} className="text-text-muted text-help mt-2 max-w-3xl">
                          {t('kasl.members.under14.hint')}
                        </p>
                      )}
                      {canUpdate && member.terms.previousAgreements.length > 0 && (
                        <MemberTermsCancelAction
                          busy={busy}
                          onOpen={() => {
                            setCancellingTerms(true);
                          }}
                        />
                      )}
                      {canUpdate && member.twoStepEnabledAt !== null && (
                        <MemberTwoStepAction
                          busy={busy}
                          onOpen={() => {
                            setDisablingTwoStep(true);
                          }}
                        />
                      )}
                      <ActionStatus state={status.state} className="mt-3" />
                      {canDelete && (
                        <div className="mt-4 flex flex-col items-start gap-2">
                          <Notice tone="warning">{t('kasl.members.withdraw.warning')}</Notice>
                          {/* 본인의 요구로 탈퇴시킬 때도 이 버튼을 쓴다고 알린다: "강제"만 보면 제재로 읽힌다 */}
                          <p
                            className="text-text-muted text-help max-w-3xl"
                            data-kasl-withdraw-request=""
                          >
                            {t('kasl.members.withdraw.byRequest')}
                          </p>
                          <Button
                            variant="danger"
                            aria-disabled={busy ? true : undefined}
                            onClick={() => {
                              start('withdraw');
                            }}
                          >
                            {t('kasl.members.withdraw.title')}
                          </Button>
                        </div>
                      )}
                    </Section>
                  ),
                },
              ]
            : []),
        ]}
      />
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>

      <MemberTermsCancelDialog
        open={cancellingTerms}
        busy={busy}
        member={member}
        onConfirm={cancelTerms}
        onCancel={() => {
          setCancellingTerms(false);
        }}
      />
      <MemberTwoStepDialog
        open={disablingTwoStep}
        busy={busy}
        member={member}
        onConfirm={disableTwoStep}
        onCancel={() => {
          setDisablingTwoStep(false);
        }}
      />
      <DecisionDialog
        action={action}
        busy={busy}
        name={name}
        under14Deadline={deadlineText(member.guardianDeadlineMinutes, t)}
        guardianConsentAvailable={member.guardianConsentAvailable}
        revertUntil={
          member.guardian?.expiresAt === undefined || member.guardian.expiresAt === null
            ? ''
            : time(member.guardian.expiresAt)
        }
        reasonRequired={member.purgeCheck === 'REASON_REQUIRED'}
        identityCheck={member.identityCheck}
        suspendedAt={member.suspendedAt}
        termination={member.termination}
        onConfirm={confirm}
        onCancel={() => {
          setAction(null);
        }}
      />
    </>
  );
}
