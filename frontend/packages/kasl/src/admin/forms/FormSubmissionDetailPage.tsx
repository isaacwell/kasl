import { useKaslAdminT } from '../messages/index.ts';
import { type UseQueryResult, useQuery, useQueryClient } from '@tanstack/react-query';
import { type ReactNode, type SyntheticEvent, useId, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import type { FormSubmissionDetail, FormSubmissionStatus } from '../../api/types.ts';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useLanguageName } from '../type-names.ts';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { CheckboxField, RadioGroupField, SelectField, TextAreaField } from '../AdminForm.tsx';
import { useCan, useMe } from '../auth/AuthProvider.tsx';
import { ForbiddenPage } from '../auth/pages.tsx';
import { Button } from '../Button.tsx';
import { useManageAction } from '../manage/actions.ts';
import { ConflictNotice, useLeaveGuard, useReloadLatest } from '../content/edit.tsx';
import { useHeldDraft, useHeldForms } from '../held-forms.ts';
import { PersonalDataNotice } from '../PersonalDataNotice.tsx';
import { BackLink, ErrorState, LoadingState, PageHeader, type ParentPage } from '../parts.tsx';
import { RETENTION_HOLDS_PATH, retentionHoldNewPathFor } from '../retention/retention-api.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  FORMS_URL,
  FORM_PURGE_CAUSES,
  type FormPurgeCause,
  SUBMISSION_STATUS,
  formMenu,
  formPath,
  selectableStatuses,
  submissionUrl,
  useFormsApi,
} from './forms-api.ts';
import { FilterBar, FilterBarControls } from '../FilterBar.tsx';

/** 답변의 글자 수 상한 (`FormReplies.MAX_REPLY_LENGTH`) */
const MAX_REPLY_LENGTH = 5000;

/**
 * 접수 상세 (`/forms/:key/:id`). 제출 내용, 동의 기록, 답변(답변하는 폼), 처리 상태 변경, 파기.
 *
 * 개인정보 열람이다: 이 화면을 여는 것이 감사 로그에 남는다는 것을 알린다. 그래서 창으로 돌아왔다고 다시 부르지 않는다
 * (열람 기록이 사용자가 하지 않은 만큼 늘지 않게). 상태 변경은 `UPDATE`, 파기는 `DELETE` 권한이 있을 때만 그린다.
 * 파기는 바로 지워지고 되돌릴 수 없어 위험 확인을 거치고, 끝나면 목록으로 돌아간다.
 * 답변은 `UPDATE` 권한이 있을 때 쓴다. 처음 쓰면 상태가 "답변 완료"가 되고 문의자에게 알림 메일이 간다.
 * 고칠 때는 "문의자에게 다시 알리기"를 고른 때만 알린다(오타를 고칠 때마다 메일이 가지 않게).
 * 목록에 제목(한 줄 글 항목)을 보이는 폼이면 "목록에서 가리기"로 이 접수의 제목을 목록에서만 가리거나 다시 보인다
 * (`UPDATE` 권한). 원문은 이 화면에 남는다.
 */
export function FormSubmissionDetailPage() {
  const t = useKaslAdminT();
  const api = useFormsApi();
  const params = useParams();
  const key = params['key'] ?? '';
  const id = Number(params['id']);
  const detail = useQuery({
    queryKey: apiKey(submissionUrl(key, id)),
    queryFn: ({ signal }) => api.submission(key, id, signal),
    enabled: Number.isInteger(id),
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  });
  const forms = useQuery({
    queryKey: apiKey(FORMS_URL),
    queryFn: ({ signal }) => api.forms(signal),
  });

  // 폼 목록을 받지 못했으면 이름 자리에 내부 키만 보이지 않는다
  const unnamed = forms.data === undefined ? t('kasl.state.nameUnavailable', { key }) : key;
  const formName = forms.data?.find((candidate) => candidate.key === key)?.label ?? unnamed;
  const back: ParentPage = {
    to: formPath(key),
    label: t('kasl.forms.submissions.heading', { form: formName }),
  };
  if (isApiError(detail.error, 'forbidden')) return <ForbiddenPage />;
  if (!Number.isInteger(id) || isApiError(detail.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.forms.submission.notFound.title')}
          description={t('kasl.forms.submission.notFound.body')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (detail.isPending || !forms.isFetched) return <LoadingState />;
  if (isLoadFailed(detail)) {
    return (
      <>
        <PageHeader title={t('kasl.forms.submission.name', { id })} parent={back} />
        <ErrorState onRetry={() => void detail.refetch()} />
      </>
    );
  }
  const form = forms.data?.find((candidate) => candidate.key === key);
  return (
    <SubmissionDetail
      // 다른 접수면 새로 시작한다. 버전이 바뀌어도 쓰던 답변은 남긴다(`useHeldForms`)
      key={detail.data.id}
      submission={detail.data}
      formLabel={formName}
      personalData={form?.personalData ?? detail.data.values.some((value) => value.personalData)}
      query={detail}
    />
  );
}

interface SubmissionDetailProps {
  submission: FormSubmissionDetail;
  formLabel: string;
  personalData: boolean;
  /** 그 접수의 조회 */
  query: UseQueryResult<FormSubmissionDetail>;
}

function SubmissionDetail({ submission, formLabel, personalData, query }: SubmissionDetailProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const languageName = useLanguageName();
  const me = useMe();
  const api = useFormsApi();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const key = submission.formKey;
  const canUpdate = useCan(`${formMenu(key)}:UPDATE`);
  const canDelete = useCan(`${formMenu(key)}:DELETE`);
  // 답변과 처리 상태는 따로 저장한다. 상태를 바꿔도 쓰던 답변은 남는다
  const forms = useHeldForms(submission, (each) => each.version);
  const reloadLatest = useReloadLatest();
  const replyForm = forms.form('reply');
  const statusForm = forms.form('status');
  const reply = useHeldDraft(replyForm, {
    body: submission.reply?.body ?? '',
    notifyAgain: false,
  });
  const { body: replyText, notifyAgain } = reply.values;
  const chosen = useHeldDraft<FormSubmissionDetail, { status: string }>(statusForm, {
    status: submission.status,
  });
  const { status } = chosen.values;
  const [purging, setPurging] = useState(false);
  const [replyError, setReplyError] = useState<string | undefined>(undefined);
  // 결과는 누른 버튼이 있는 구역의 상태 줄에 보인다
  const replyStatus = useActionStatus();
  const listStatus = useActionStatus();
  const handlingStatus = useActionStatus();
  const { busy, run, runAt } = useManageAction({
    onConflict: () => {
      setPurging(false);
      return forms.conflict(() => query.refetch());
    },
  });
  // 보내지 않은 답변이 있으면 다른 화면으로 가기 전에 묻는다
  const leave = useLeaveGuard(replyText.trim() !== (submission.reply?.body ?? '').trim());
  const name = t('kasl.forms.submission.name', { id: submission.id });
  const current = SUBMISSION_STATUS[submission.status];

  const listColumns = submission.hideableListColumns.join(', ');
  const toggleListTitle = () => {
    const hidden = !submission.listTitleHidden;
    runAt(listStatus, async () => {
      const updated = await api.setListTitleHidden(key, submission.id, { hidden });
      queryClient.setQueryData(apiKey(submissionUrl(key, submission.id)), updated);
      await queryClient.invalidateQueries({ queryKey: [FORMS_URL] });
      return hidden
        ? t('kasl.forms.list.hidden.done', { name, columns: listColumns })
        : t('kasl.forms.list.shown.done', { name, columns: listColumns });
    });
  };

  const changeStatus = () => {
    if (status === submission.status) return;
    runAt(handlingStatus, async () => {
      const updated = await api.changeStatus(key, submission.id, {
        status: status as FormSubmissionStatus,
        version: statusForm.data.version,
      });
      forms.done(statusForm.data, updated, 'status');
      queryClient.setQueryData(apiKey(submissionUrl(key, submission.id)), updated);
      await queryClient.invalidateQueries({ queryKey: [FORMS_URL] });
      return t('kasl.forms.status.changed', {
        name,
        status: t(SUBMISSION_STATUS[updated.status].label),
      });
    });
  };

  const saveReply = () => {
    const body = replyText.trim();
    if (body === '') {
      setReplyError(t('kasl.forms.reply.required'));
      return;
    }
    if (body.length > MAX_REPLY_LENGTH) {
      setReplyError(t('kasl.forms.reply.tooLong', { max: MAX_REPLY_LENGTH }));
      return;
    }
    setReplyError(undefined);
    const first = submission.reply === null;
    runAt(replyStatus, async () => {
      const updated = await api.reply(key, submission.id, {
        body,
        version: replyForm.data.version,
        notifyAgain,
      });
      forms.done(replyForm.data, updated, 'reply');
      queryClient.setQueryData(apiKey(submissionUrl(key, submission.id)), updated);
      await queryClient.invalidateQueries({ queryKey: [FORMS_URL] });
      if (first) return t('kasl.forms.reply.saved', { name });
      return notifyAgain
        ? t('kasl.forms.reply.updatedNotified', { name })
        : t('kasl.forms.reply.updated', { name });
    });
  };

  const replier = (adminId: number | null, adminName: string | null) => {
    if (adminId === null) return '';
    if (adminId === me.id) return t('kasl.trash.deletedBy.me', { name: me.displayName });
    return adminName ?? t('kasl.trash.deletedBy.admin', { id: adminId });
  };

  const purge = (cause: FormPurgeCause, reason?: string) => {
    run(async () => {
      await api.purge(key, submission.id, cause, reason);
      queryClient.removeQueries({ queryKey: apiKey(submissionUrl(key, submission.id)) });
      await queryClient.invalidateQueries({ queryKey: [FORMS_URL] });
      leave.allowNext();
      await navigate(formPath(key));
      return t('kasl.forms.purge.done', { name });
    }, true);
  };

  // 다른 관리자가 처리했으면 서버가 준 이름을 쓴다(없어진 계정이면 이름이 없어 번호로 적는다)
  const handlerName = submission.handledByName ?? null;
  let handledBy = '';
  if (submission.handledBy === me.id) {
    handledBy = t('kasl.trash.deletedBy.me', { name: me.displayName });
  } else if (handlerName !== null) handledBy = handlerName;
  else if (submission.handledBy !== null) {
    handledBy = t('kasl.trash.deletedBy.admin', { id: submission.handledBy });
  }

  return (
    <>
      {leave.dialog}
      <PageHeader
        title={t('kasl.forms.submission.heading', { form: formLabel, id: submission.id })}
        parent={{
          to: formPath(key),
          label: t('kasl.forms.submissions.heading', { form: formLabel }),
        }}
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
      {personalData && <PersonalDataNotice />}

      <section aria-labelledby="kasl-form-values" className="border-line mb-8 border-b pb-8">
        <h2 id="kasl-form-values" className="mb-3 text-xl font-bold">
          {t('kasl.forms.section.values')}
        </h2>
        <dl className="flex flex-col gap-3">
          {submission.values.map((value) => (
            <div key={value.name} className="flex flex-col gap-1">
              <dt className="text-text-muted flex flex-wrap items-center gap-2">
                {value.label}
                {value.personalData && (
                  <StatusBadge tone="warning">{t('kasl.forms.personalItem')}</StatusBadge>
                )}
              </dt>
              <dd className="break-words whitespace-pre-wrap">
                {/* 목록과 같게 읽는다: 예/아니요 항목은 예·아니요, 선택 항목은 서버가 준 선택지의 글 */}
                {value.value === ''
                  ? t('kasl.forms.value.empty')
                  : value.type === 'CHECKBOX'
                    ? value.value === 'true'
                      ? t('kasl.forms.value.yes')
                      : t('kasl.forms.value.no')
                    : value.value}
              </dd>
            </div>
          ))}
        </dl>
      </section>

      <section aria-labelledby="kasl-form-record" className="border-line mb-8 border-b pb-8">
        <h2 id="kasl-form-record" className="mb-3 text-xl font-bold">
          {t('kasl.forms.section.record')}
        </h2>
        <dl className="flex flex-col gap-2">
          <Row label={t('kasl.forms.column.status')}>
            <StatusBadge tone={current.tone}>{t(current.label)}</StatusBadge>
          </Row>
          <Row label={t('kasl.forms.column.receivedAt')}>
            {formatDateTime(submission.receivedAt, locale)}
          </Row>
          <Row label={t('kasl.forms.column.handledAt')}>
            {submission.handledAt === null
              ? t('kasl.forms.notHandled')
              : `${formatDateTime(submission.handledAt, locale)} ${handledBy}`.trim()}
          </Row>
          <Row label={t('kasl.forms.column.purgeAt')}>{formatDate(submission.purgeAt, locale)}</Row>
          <Row label={t('kasl.forms.field.locale')}>{languageName(submission.locale)}</Row>
          <Row label={t('kasl.forms.field.consentedAt')}>
            {submission.consentedAt === null
              ? t('kasl.forms.consent.none')
              : formatDateTime(submission.consentedAt, locale)}
          </Row>
          {submission.consentedAt !== null && (
            <Row label={t('kasl.forms.field.policyVersion')}>
              {submission.policyVersion ?? t('kasl.forms.policyVersion.unknown')}
            </Row>
          )}
          {submission.consentText !== null && (
            // 동의 당시의 문구 전체는 확인할 때만 펼친다: 펼쳐 두면 자주 쓰는 답변이 아래로 밀린다
            <Row label={t('kasl.forms.field.consentText')}>
              <details data-kasl-form-consent-text="">
                <summary className="cursor-pointer underline">
                  {t('kasl.forms.consentText.show')}
                </summary>
                <p className="mt-1">{submission.consentText}</p>
              </details>
            </Row>
          )}
        </dl>
      </section>

      {submission.replyable && (
        <section aria-labelledby="kasl-form-reply" className="border-line mb-8 border-b pb-8">
          <h2 id="kasl-form-reply" className="mb-3 text-xl font-bold">
            {t('kasl.forms.section.reply')}
          </h2>
          <p className="text-text-muted mb-3">
            {submission.memberSubmitted
              ? t('kasl.forms.reply.toMember')
              : t('kasl.forms.reply.toVisitor')}
          </p>
          {submission.reply !== null && (
            <dl className="mb-4 flex flex-col gap-2">
              <Row label={t('kasl.forms.reply.repliedAt')}>
                {`${formatDateTime(submission.reply.repliedAt, locale)} ${replier(
                  submission.reply.repliedBy,
                  submission.reply.repliedByName,
                )}`.trim()}
              </Row>
              {submission.reply.updatedAt !== null && (
                <Row label={t('kasl.forms.reply.updatedAt')}>
                  {`${formatDateTime(submission.reply.updatedAt, locale)} ${replier(
                    submission.reply.updatedBy,
                    submission.reply.updatedByName,
                  )}`.trim()}
                </Row>
              )}
            </dl>
          )}
          {canUpdate ? (
            <div className="flex max-w-2xl flex-col gap-4">
              <TextAreaField
                label={t('kasl.forms.reply.body')}
                help={t('kasl.forms.reply.body.help', { max: MAX_REPLY_LENGTH })}
                moreHelp={t('kasl.forms.reply.body.help.more')}
                required
                rows={8}
                maxLength={MAX_REPLY_LENGTH}
                value={replyText}
                error={replyError}
                onChange={(value) => {
                  reply.change({ body: value });
                  replyStatus.reset();
                }}
              />
              {submission.reply !== null && (
                <CheckboxField
                  label={t('kasl.forms.reply.notifyAgain')}
                  help={t('kasl.forms.reply.notifyAgain.help')}
                  value={notifyAgain}
                  onChange={(value) => {
                    reply.change({ notifyAgain: value });
                  }}
                />
              )}
              <div>
                <Button
                  variant="primary"
                  aria-disabled={busy ? true : undefined}
                  onClick={() => {
                    if (!busy) saveReply();
                  }}
                >
                  {submission.reply === null
                    ? t('kasl.forms.reply.save')
                    : t('kasl.forms.reply.update')}
                </Button>
              </div>
              <ActionStatus state={replyStatus.state} />
            </div>
          ) : submission.reply === null ? (
            <p>{t('kasl.forms.reply.none')}</p>
          ) : (
            <p className="break-words whitespace-pre-wrap">{submission.reply.body}</p>
          )}
        </section>
      )}

      {submission.hideableListColumns.length > 0 && (
        <section aria-labelledby="kasl-form-list" className="border-line mb-8 border-b pb-8">
          <h2 id="kasl-form-list" className="mb-3 text-xl font-bold">
            {t('kasl.forms.section.list')}
          </h2>
          <p className="mb-2" data-kasl-form-list-state="">
            {submission.listTitleHidden
              ? t('kasl.forms.list.state.hidden', { columns: listColumns })
              : submission.listAutoHidden
                ? t('kasl.forms.list.state.auto', { columns: listColumns })
                : t('kasl.forms.list.state.shown', { columns: listColumns })}
          </p>
          <p className="text-text-muted mb-3 max-w-2xl">{t('kasl.forms.list.hint')}</p>
          {canUpdate && (
            <Button
              aria-disabled={busy ? true : undefined}
              onClick={() => {
                if (!busy) toggleListTitle();
              }}
            >
              {submission.listTitleHidden
                ? t('kasl.forms.list.show', { columns: listColumns })
                : t('kasl.forms.list.hide', { columns: listColumns })}
            </Button>
          )}
          <ActionStatus state={listStatus.state} className="mt-2" />
        </section>
      )}

      {canUpdate && (
        <section aria-labelledby="kasl-form-status" className="border-line mb-8 border-b pb-8">
          <h2 id="kasl-form-status" className="mb-3 text-xl font-bold">
            {t('kasl.forms.section.status')}
          </h2>
          <FilterBar className="max-w-xl">
            <SelectField
              label={t('kasl.forms.field.status')}
              help={t('kasl.forms.field.status.help')}
              value={status}
              onChange={(value) => {
                chosen.change({ status: value });
                handlingStatus.reset();
              }}
              options={selectableStatuses(submission.replyable, submission.reply !== null).map(
                (value) => ({
                  value,
                  label: t(SUBMISSION_STATUS[value].label),
                }),
              )}
            />
            <FilterBarControls>
              <Button
                variant="primary"
                aria-disabled={status === submission.status || busy ? true : undefined}
                onClick={() => {
                  if (!busy) changeStatus();
                }}
              >
                {t('kasl.forms.status.change')}
              </Button>
            </FilterBarControls>
          </FilterBar>
          <ActionStatus state={handlingStatus.state} className="mt-2" />
        </section>
      )}

      {canDelete && (
        <section aria-labelledby="kasl-form-purge" className="mb-8 flex flex-col items-start gap-3">
          <h2 id="kasl-form-purge" className="text-xl font-bold">
            {t('kasl.forms.section.purge')}
          </h2>
          <p>{t('kasl.forms.purge.hint')}</p>
          {/* 수사·분쟁으로 이 제출을 남겨야 하면 여기서 바로 보류를 건다(대상을 채워 연다) */}
          {me.superAdmin && (
            <p>
              <Link
                to={retentionHoldNewPathFor('form-submission', submission.id)}
                className="underline"
                data-kasl-retention-new=""
              >
                {t('kasl.forms.retention.new')}
              </Link>
            </p>
          )}
          {/* 근거가 "기타"인 자동 삭제 보류가 걸린 제출: 경고와 함께 까닭을 받는다. 법적 근거의 보류는 사본이 있어 막지 않는다 */}
          {submission.purgeCheck !== 'FREE' && (
            <p className="border-warning bg-warning-surface text-text rounded-card border p-3">
              {t(`kasl.forms.purge.retention.${submission.purgeCheck}`)}{' '}
              {me.superAdmin && (
                <Link to={RETENTION_HOLDS_PATH} className="underline">
                  {t('kasl.trash.retention.link')}
                </Link>
              )}
            </p>
          )}
          <Button
            variant="danger"
            onClick={() => {
              setPurging(true);
            }}
          >
            {t('kasl.forms.purge.action')}
          </Button>
        </section>
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>

      {purging && (
        <PurgeDialog
          name={name}
          reasonRequired={submission.purgeCheck === 'REASON_REQUIRED'}
          busy={busy}
          onConfirm={purge}
          onCancel={() => {
            setPurging(false);
          }}
        />
      )}
    </>
  );
}

/**
 * 파기 대화상자. 까닭의 종류를 기본값 없이 고르고, "기타"이거나 근거가 "기타"인 보류가 걸렸으면 까닭의 글을
 * 꼭 받는다. 파기가 감사 로그와 파기 기록에 어떻게 남는지를 함께 보인다.
 */
function PurgeDialog({
  name,
  reasonRequired,
  busy,
  onConfirm,
  onCancel,
}: {
  name: string;
  reasonRequired: boolean;
  /** 처리 중인지. 확인을 다시 누르지 못하고 취소·Esc로도 닫히지 않는다 */
  busy: boolean;
  onConfirm: (cause: FormPurgeCause, reason?: string) => void;
  onCancel: () => void;
}) {
  const t = useKaslAdminT();
  const formId = useId();
  const [cause, setCause] = useState<FormPurgeCause | ''>('');
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<{ cause?: string; reason?: string }>({});
  const causeRef = useRef<HTMLInputElement>(null);
  const reasonRef = useRef<HTMLTextAreaElement>(null);
  const needsReason = reasonRequired || cause === 'OTHER';

  const guard = useCloseGuard(busy, onCancel);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const trimmed = reason.trim();
    const found: { cause?: string; reason?: string } = {};
    if (cause === '') found.cause = t('kasl.forms.purge.cause.required');
    if (needsReason && trimmed === '') found.reason = t('kasl.forms.purge.reason.required');
    if (cause === '' || found.reason !== undefined) {
      setErrors(found);
      const target = cause === '' ? causeRef.current : reasonRef.current;
      if (target !== null) focusByCode(target);
      return;
    }
    onConfirm(cause, trimmed === '' ? undefined : trimmed);
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.forms.purge.action')}
      description={t('kasl.forms.purge.body', { name })}
      initialFocus={causeRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="danger"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.forms.purge.action')}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate onSubmit={submit} className="flex flex-col gap-4">
        <RadioGroupField
          label={t('kasl.forms.purge.cause')}
          moreHelp={t('kasl.forms.purge.cause.more')}
          name="purgeCause"
          required
          value={cause}
          error={errors.cause}
          inputRef={causeRef}
          onChange={(value) => {
            setCause(value as FormPurgeCause);
            // 이유의 종류에 따라서만 묻던 글의 오류도 함께 지운다
            setErrors((current) =>
              reasonRequired && current.reason !== undefined ? { reason: current.reason } : {},
            );
          }}
          options={FORM_PURGE_CAUSES.map((value) => ({
            value,
            label: t(`kasl.forms.purge.cause.${value}`),
            help: t(`kasl.forms.purge.cause.${value}.help`),
          }))}
        />
        <TextAreaField
          label={t('kasl.forms.purge.reason')}
          help={t('kasl.forms.purge.reason.help')}
          required={needsReason}
          rows={3}
          maxLength={500}
          autoComplete="off"
          value={reason}
          error={errors.reason}
          inputRef={reasonRef}
          onChange={(value) => {
            setReason(value);
            setErrors((current) => (current.cause === undefined ? {} : { cause: current.cause }));
          }}
        />
        <p className="text-text-muted" data-kasl-form-purge-recorded="">
          {t('kasl.forms.purge.recorded')}
        </p>
      </form>
    </AdminDialog>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-wrap gap-x-4">
      <dt className="text-text-muted w-40 shrink-0">{label}</dt>
      {/* 좁은 화면에서는 값이 다음 줄로 내려간다(줄 안에 눌러 두면 배지가 카드 밖으로 넘친다) */}
      <dd className="flex min-w-0 flex-wrap items-center gap-2 break-words">{children}</dd>
    </div>
  );
}
