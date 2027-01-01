import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import type {
  PlanCheckRequest,
  PlanChecklistForm,
  PlanGroupAnswer,
  PlanGroupView,
  PlanReviewForm,
} from '../../api/types.ts';
import { type SyntheticEvent, useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { isConflict } from '../../api/errors.ts';
import { announce } from '../../headless/a11y/live-region.tsx';
import { focusByCode, useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDate, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, TextAreaField, TextField } from '../AdminForm.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { Notice } from '../Notice.tsx';
import { useNotify } from '../Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import {
  ACCESS_REVIEW_PATH,
  ACCOUNT_REVIEW_PATH,
  DORMANT_ACCOUNTS_PATH,
  PLAN_REVIEW_FORM_URL,
  PLAN_REVIEW_PATH,
  PRIVACY_TRAINING_PATH,
  PLAN_REVIEWS_URL,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';
import {
  type CheckAnswer,
  EMPTY_CHECK,
  type PlanFields,
  PlanGroup,
  isNotTrue,
  needsFixed,
} from './PlanGroup.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { Alert } from '../../ui/Alert.tsx';
import { INTERNAL_PLAN_DOCUMENTS_PATH, INTERNAL_PLAN_PATH } from '../site/site-api.ts';
import { ReviewRetentionNote } from '../site/ReviewRetentionSection.tsx';
import { useLeaveGuard } from '../content/edit.tsx';
import { checkName, plusYears } from './PlanFollowUp.tsx';

/** [이행 점검 답변 저장] 버튼의 id */
const PLAN_SAVE_ID = 'kasl-plan-save';

/**
 * 내부 관리계획 이행 점검을 하는 화면 (`/reviews/plan/new`, 최고관리자 전용, 안전성 확보조치 기준 제4조 제1항·제4항).
 * 저장하면 첫 화면(`PlanReviewPage`)으로 돌아가 결과를 알리고, 답하다가 나가면 확인한다.
 *
 * 법이 내부 관리계획에 넣도록 정한 18개 호를 하나씩 묻지 않고 다섯 묶음(사람과 권한, 접속과 기기, 파일과 문서, 보안 관리, 계획과 업체)으로
 * 묻는다. 묶음마다 이 사이트의 지금 값(고치는 화면은 새 창으로 연다), 답하기 전에 확인할 사실, 확인할 것의 문장을 보이고
 * "모두 그렇습니다"와 "그렇지 않은 것이 있습니다"를 기본값 없이 고르게 한다. 그렇지 않은 것에는 무엇이 다른지·어떻게 고칠지·기한(점검일부터
 * 1년 안)이 필수다. 지난 점검에서 고치기로 하고 조치 완료를 기록하지 않은 것을 이번에 그렇다고 답하면 어떻게 고쳤는지 적는다.
 * 기록은 서버가 호마다 한 줄(18줄)로 펼쳐 남기고 고치거나 지울 수 없다(3년 뒤 자동 파기).
 *
 * 값과 사실은 저장을 막지 않는다: 사이트가 아는 것은 일부여서 답은 점검하는 사람이 정한다. 빠진 칸은 저장 버튼 위의 요약에 한 번에
 * 모으고 첫 칸으로 초점을 옮긴다. 내부 관리계획을 생략했거나 시행 중인 계획이 없으면 대조할 것이 없어 묻지 않고 할 일을 안내한다.
 */
export function PlanReviewFormPage() {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const [dirty, setDirty] = useState(false);
  const leave = useLeaveGuard(dirty);
  const form = useQuery({
    queryKey: apiKey(PLAN_REVIEW_FORM_URL),
    queryFn: ({ signal }) => api.planReviewForm(signal),
  });
  const settled = useFirstLoadsSettled(!form.isPending);
  if (form.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.review.plan.form.title')}
        parent={{ to: PLAN_REVIEW_PATH, label: t('kasl.review.plan.title') }}
      />
      {isLoadFailed(form) ? (
        <div className="mb-10 max-w-2xl">
          <ErrorState
            description={t('kasl.review.plan.formError')}
            onRetry={() => void form.refetch()}
          />
        </div>
      ) : form.data.checklist === null ? (
        <PlanUnavailable form={form.data} />
      ) : (
        <PlanForm
          form={form.data}
          checklist={form.data.checklist}
          reload={() => form.refetch({ throwOnError: true })}
          onDirtyChange={setDirty}
          onSaved={() => {
            leave.allowNext();
            notify(t('kasl.review.plan.saved'), { keepOnNavigate: true });
            void navigate(PLAN_REVIEW_PATH);
          }}
        />
      )}
      {leave.dialog}
    </WhenSettled>
  );
}

/** 이행 점검을 할 수 없을 때(내부 관리계획을 생략했거나 시행 중인 계획이 없음)의 안내 */
export function PlanUnavailable({ form }: { form: PlanReviewForm }) {
  const t = useKaslAdminT();
  if (form.omission !== null) return <OmittedPanel omission={form.omission} />;
  return (
    <div className="mb-10 max-w-3xl" data-kasl-plan-none="">
      <Notice
        tone="warning"
        title={t('kasl.review.plan.noPlan.title')}
        actions={
          <LinkButton to={INTERNAL_PLAN_DOCUMENTS_PATH}>
            {t('kasl.review.plan.noPlan.link')}
          </LinkButton>
        }
      >
        {t('kasl.review.plan.noPlan.body')}
      </Notice>
    </div>
  );
}

/** 내부 관리계획을 생략한 기관: 이행 점검 대신 생략해도 해야 하는 일을 안내한다 */
function OmittedPanel({ omission }: { omission: NonNullable<PlanReviewForm['omission']> }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  return (
    <div className="mb-10 max-w-3xl" data-kasl-plan-omitted="">
      <Notice
        tone="info"
        title={t('kasl.review.plan.omitted.title')}
        actions={
          <TextLink to={INTERNAL_PLAN_DOCUMENTS_PATH}>
            {t('kasl.review.plan.omitted.link')}
          </TextLink>
        }
      >
        <p>
          {t('kasl.review.plan.omitted.body', {
            date: formatDate(`${omission.recordedOn}T00:00:00+09:00`, locale),
            name: omission.recordedByName,
          })}
        </p>
        <ul className="mt-2 flex list-disc flex-col gap-1 ps-6">
          <li>
            <TextLink to={PRIVACY_TRAINING_PATH}>{t('kasl.review.plan.omitted.training')}</TextLink>
          </li>
          <li>
            <TextLink to={ACCESS_REVIEW_PATH}>{t('kasl.review.plan.omitted.access')}</TextLink>
          </li>
          <li>
            <TextLink to={ACCOUNT_REVIEW_PATH}>{t('kasl.review.plan.omitted.accounts')}</TextLink>
          </li>
          <li>
            <TextLink to={DORMANT_ACCOUNTS_PATH}>{t('kasl.review.plan.omitted.dormant')}</TextLink>
          </li>
        </ul>
      </Notice>
    </div>
  );
}

/** 이행 점검의 폼: 점검일, 다섯 묶음, 종합 의견. 시행 중인 내부 관리계획이 있을 때만 그린다 */
function PlanForm({
  form,
  checklist,
  reload,
  onDirtyChange,
  onSaved,
}: {
  form: PlanReviewForm;
  checklist: PlanChecklistForm;
  /** 값을 다시 불러온다. 불러오지 못하면 그 오류로 거부된다 */
  reload: () => Promise<unknown>;
  onDirtyChange: (dirty: boolean) => void;
  /** 저장했다. 첫 화면으로 돌아간다 */
  onSaved: () => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  const [today] = useState(() => isoDate(Date.now()));
  const [reviewedOn, setReviewedOn] = useState(today);
  const [answers, setAnswers] = useState<Record<string, PlanGroupAnswer>>({});
  const [checks, setChecks] = useState<Record<string, CheckAnswer>>({});
  const [summary, setSummary] = useState('');
  const checkOf = (key: string): CheckAnswer => checks[key] ?? EMPTY_CHECK;
  const allChecks = checklist.groups.flatMap((group) =>
    group.checks.map((check) => ({ group, check })),
  );
  const [errors, setErrors] = useFieldErrors<PlanFields>({
    reviewedOn,
    summary,
    // 칸의 오류는 그 묶음의 답에 따라, 기한의 오류는 점검일에 따라서도 달라진다
    ...Object.fromEntries(
      checklist.groups.flatMap((group) => [
        [`groups.${group.key}.answer`, answers[group.key] ?? ''],
        [
          `groups.${group.key}.checks`,
          `${answers[group.key] ?? ''} ${group.checks.map((check) => String(checkOf(check.key).notTrue)).join()}`,
        ],
      ]),
    ),
    ...Object.fromEntries(
      allChecks.flatMap(({ group, check }) => {
        const answer = checkOf(check.key);
        const at = `${answers[group.key] ?? ''} ${String(answer.notTrue)}`;
        return [
          [`checks.${check.key}.memo`, `${at} ${answer.memo} ${answer.fixed}`],
          [`checks.${check.key}.action`, `${at} ${answer.action}`],
          [`checks.${check.key}.actionDueOn`, `${at} ${reviewedOn} ${answer.actionDueOn}`],
        ];
      }),
    ),
  });
  const [busy, setBusy] = useState(false);
  const saveStatus = useActionStatus();
  const reloadStatus = useActionStatus();
  const [reloading, setReloading] = useState(false);
  const focusAfterRender = useFocusAfterRender();
  const dateRef = useRef<HTMLInputElement>(null);
  const summaryRef = useRef<HTMLTextAreaElement>(null);
  /** 칸 이름(`groups.<묶음>.answer`, `checks.<확인할 것>.memo` 등)마다 초점을 옮길 칸 */
  const fieldRefs = useRef(new Map<string, HTMLElement | null>());

  const reportDirty = (nextAnswers: Record<string, PlanGroupAnswer>, nextSummary: string) => {
    onDirtyChange(Object.keys(nextAnswers).length > 0 || nextSummary.trim() !== '');
  };
  const setAnswer = (group: PlanGroupView, answer: PlanGroupAnswer | null) => {
    // 새로 적기 시작했다: 앞의 결과가 지금 적는 것의 결과로 읽히지 않게 지운다
    saveStatus.reset();
    const next = Object.fromEntries(
      Object.entries(answers).filter(([answered]) => answered !== group.key),
    );
    if (answer !== null) next[group.key] = answer;
    setAnswers(next);
    reportDirty(next, summary);
    if (answer !== null) return;
    // 묶음의 답을 지우면 그 묶음에 적은 것도 지운다. 누른 버튼이 사라지므로 다시 답할 칸으로 초점을 옮긴다
    setChecks((current) =>
      Object.fromEntries(
        Object.entries(current).filter(([key]) => !group.checks.some((check) => check.key === key)),
      ),
    );
    announce(t('kasl.review.plan.answer.cleared'));
    focusAfterRender(() => fieldRefs.current.get(`groups.${group.key}.answer`) ?? null);
  };
  const updateCheck = (key: string, patch: Partial<CheckAnswer>) => {
    saveStatus.reset();
    setChecks((current) => ({
      ...current,
      [key]: { ...(current[key] ?? EMPTY_CHECK), ...patch },
    }));
  };
  const dueLimit = reviewedOn === '' ? undefined : plusYears(reviewedOn, form.actionDueLimitYears);

  /** 화면의 검사: 서버와 같은 규칙으로 모든 칸을 한 번에 본다 */
  const validate = (): PlanFields => {
    const found: PlanFields = {};
    if (reviewedOn !== '' && reviewedOn > today) {
      found.reviewedOn = t('kasl.review.plan.reviewedOn.future');
    }
    for (const group of checklist.groups) {
      const answer = answers[group.key];
      if (answer === undefined) {
        found[`groups.${group.key}.answer`] = t('kasl.review.plan.group.required');
        continue;
      }
      if (answer === 'SOME_NOT' && !group.checks.some((check) => checkOf(check.key).notTrue)) {
        found[`groups.${group.key}.checks`] = t('kasl.review.plan.group.which.required');
        continue;
      }
      for (const check of group.checks) {
        const entry = checkOf(check.key);
        const field = `checks.${check.key}` as const;
        if (needsFixed(check, answer, entry) && entry.fixed.trim() === '') {
          found[`${field}.memo`] = t('kasl.review.plan.check.fixed.required');
        }
        if (!isNotTrue(answer, entry)) continue;
        if (entry.memo.trim() === '') {
          found[`${field}.memo`] = t('kasl.review.plan.check.memo.required');
        }
        if (entry.action.trim() === '') {
          found[`${field}.action`] = t('kasl.review.plan.check.action.required');
        }
        if (entry.actionDueOn === '') {
          found[`${field}.actionDueOn`] = t('kasl.review.plan.check.dueOn.required');
        } else if (reviewedOn !== '' && entry.actionDueOn < reviewedOn) {
          found[`${field}.actionDueOn`] = t('kasl.review.plan.check.dueOn.before');
        } else if (dueLimit !== undefined && entry.actionDueOn > dueLimit) {
          found[`${field}.actionDueOn`] = t('kasl.review.plan.check.dueOn.tooLate');
        }
      }
    }
    return found;
  };

  /** 칸마다 화면 차례와 오류 요약에 보일 이름 */
  const fields: { field: string; label: string }[] = [
    { field: 'reviewedOn', label: t('kasl.review.plan.reviewedOn') },
    ...checklist.groups.flatMap((group) => [
      {
        field: `groups.${group.key}.answer`,
        label: t('kasl.review.plan.group.name', { group: group.title }),
      },
      {
        field: `groups.${group.key}.checks`,
        label: `${group.title}: ${t('kasl.review.plan.group.which')}`,
      },
      ...group.checks.flatMap((check) => {
        const entry = checkOf(check.key);
        const name = checkName(check, t);
        const memo = needsFixed(check, answers[group.key], entry) ? 'fixed' : 'memo';
        return [
          {
            field: `checks.${check.key}.memo`,
            label: `${name}: ${t(`kasl.review.plan.check.${memo}`)}`,
          },
          {
            field: `checks.${check.key}.action`,
            label: `${name}: ${t('kasl.review.plan.check.action')}`,
          },
          {
            field: `checks.${check.key}.actionDueOn`,
            label: `${name}: ${t('kasl.review.plan.check.dueOn')}`,
          },
        ];
      }),
    ]),
    { field: 'groups', label: t('kasl.review.plan.errors.other') },
    { field: 'summary', label: t('kasl.review.plan.summary') },
  ];
  const errorOf = (found: PlanFields, field: string) => found[field as keyof PlanFields];
  const focusField = (field: string) => {
    const target =
      field === 'reviewedOn'
        ? dateRef.current
        : field === 'summary'
          ? summaryRef.current
          : (fieldRefs.current.get(field) ?? null);
    if (target !== null) focusByCode(target);
  };
  /** 오류를 보이고 화면 차례로 첫 오류 칸으로 초점을 옮긴다 */
  const show = (found: PlanFields) => {
    setErrors(found);
    const first = fields.find(({ field }) => errorOf(found, field) !== undefined);
    if (first !== undefined) focusField(first.field);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found = validate();
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    saveStatus.reset();
    reloadStatus.reset();
    api
      .savePlanReview({
        ...(reviewedOn === '' ? {} : { reviewedOn }),
        checklistRevision: checklist.revision,
        checkedText: checklist.checkedText,
        groups: checklist.groups.map((group) => {
          const answer = answers[group.key];
          return {
            key: group.key,
            answer: answer ?? null,
            checks: group.checks.flatMap((check): PlanCheckRequest[] => {
              const entry = checkOf(check.key);
              if (isNotTrue(answer, entry)) {
                return [
                  {
                    key: check.key,
                    notTrue: true,
                    memo: entry.memo.trim(),
                    action: entry.action.trim(),
                    actionDueOn: entry.actionDueOn,
                  },
                ];
              }
              return needsFixed(check, answer, entry)
                ? [{ key: check.key, notTrue: false, memo: entry.fixed.trim() }]
                : [];
            }),
          };
        }),
        ...(summary.trim() === '' ? {} : { summary: summary.trim() }),
      })
      .then(
        async () => {
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PLAN_REVIEWS_URL] }),
            queryClient.invalidateQueries({ queryKey: [PLAN_REVIEW_FORM_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          onSaved();
        },
        async (error: unknown) => {
          const fromApi = fieldErrorsFromApi<PlanFields>(error);
          if (fromApi !== undefined && Object.keys(fromApi).length > 0) {
            show(fromApi);
            saveStatus.failAtField();
            return;
          }
          // 답하는 사이에 계획이나 확인할 것의 문장이 바뀌었다: 지금 것을 받아 두고 이유를 알린다. 답은 그대로 둔다
          if (isConflict(error)) {
            await queryClient.invalidateQueries({ queryKey: [PLAN_REVIEW_FORM_URL] });
          }
          saveStatus.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  const reloadValues = () => {
    if (reloading) return;
    setReloading(true);
    reloadStatus.start();
    void reload()
      .then(
        () => {
          reloadStatus.succeed((time) => t('kasl.review.plan.reload.done', { time }));
        },
        (error: unknown) => {
          reloadStatus.fail(error, { as: 'action' });
        },
      )
      .finally(() => {
        setReloading(false);
      });
  };

  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const lastReview = form.lastReview;
  const anyNotTrue = allChecks.some(({ group, check }) =>
    isNotTrue(answers[group.key], checkOf(check.key)),
  );
  const errorLinks = fields.filter(({ field }) => errorOf(errors, field) !== undefined);
  return (
    // eslint-disable-next-line kasl/form-leave-guard -- 화면(`PlanReviewFormPage`)이 `onDirtyChange`로 받아 묻는다
    <AdminForm className="mb-10" onSubmit={submit}>
      <div className="flex max-w-3xl flex-col gap-3">
        <HelpParagraph
          subject={t('kasl.review.plan.title')}
          basis={lawBasis(
            'safetyStandard',
            t('kasl.review.plan.checklist.lead.basis.article'),
            t('kasl.review.plan.checklist.lead.basis.summary'),
          )}
        >
          {t('kasl.review.plan.checklist.lead')}
        </HelpParagraph>
        <p>
          <TextLink to={INTERNAL_PLAN_PATH}>{t('kasl.review.plan.checklist.viewPlan')}</TextLink>
        </p>
        <ReviewRetentionNote />
        {lastReview !== null && lastReview.checklistRevision !== checklist.revision && (
          <Notice tone="info">{t('kasl.review.plan.revisionChanged')}</Notice>
        )}
      </div>
      <TextField
        label={t('kasl.review.plan.reviewedOn')}
        help={t('kasl.review.plan.reviewedOn.help')}
        type="date"
        autoComplete="off"
        max={today}
        value={reviewedOn}
        error={errors.reviewedOn}
        inputRef={dateRef}
        onChange={setReviewedOn}
      />
      {lastReview !== null && reviewedOn !== '' && reviewedOn < lastReview.reviewedOn && (
        <Notice tone="info">
          {t('kasl.review.plan.reviewedOn.beforeLast', { date: day(lastReview.reviewedOn) })}
        </Notice>
      )}
      <div className="flex max-w-3xl flex-col items-start gap-2" data-kasl-plan-reload="">
        <p className="text-text-muted">{t('kasl.review.plan.reload.help')}</p>
        <Button aria-disabled={reloading ? true : undefined} onClick={reloadValues}>
          {t('kasl.review.plan.reload')}
        </Button>
        <ActionStatus state={reloadStatus.state} />
        {reloadStatus.state.kind === 'failed' && <p>{t('kasl.review.plan.reload.failed')}</p>}
      </div>
      {checklist.groups.map((group) => (
        <PlanGroup
          key={group.key}
          group={group}
          accounts={group.key === 'people' ? checklist.accounts : []}
          answer={answers[group.key]}
          checkOf={checkOf}
          errors={errors}
          reviewedOn={reviewedOn}
          dueLimit={dueLimit}
          onAnswer={(answer) => {
            setAnswer(group, answer);
          }}
          onCheck={updateCheck}
          clearButton={
            <ClearAnswerButton
              label={t('kasl.review.plan.group.name', { group: group.title })}
              onClick={() => {
                setAnswer(group, null);
              }}
            />
          }
          registerRef={(field, element) => {
            fieldRefs.current.set(field, element);
          }}
        />
      ))}
      {anyNotTrue && (
        <Notice tone="info" title={t('kasl.review.plan.insufficient.title')}>
          <HelpParagraph
            subject={t('kasl.review.plan.insufficient.title')}
            moreHelp={t('kasl.review.plan.insufficient.source')}
          >
            {t('kasl.review.plan.insufficient.body')}
          </HelpParagraph>
        </Notice>
      )}
      <TextAreaField
        label={t('kasl.review.plan.summary')}
        help={t('kasl.review.plan.summary.help')}
        rows={4}
        maxLength={2000}
        value={summary}
        error={errors.summary}
        inputRef={summaryRef}
        onChange={(value) => {
          setSummary(value);
          reportDirty(answers, value);
        }}
      />
      {errorLinks.length > 0 && (
        <div className="max-w-2xl" data-kasl-plan-errors="">
          <Alert
            tone="danger"
            title={t('kasl.review.plan.errors.summary', { count: errorLinks.length })}
          >
            <ul className="flex list-disc flex-col gap-1 ps-6">
              {errorLinks.map((link) => (
                <li key={link.field}>
                  <a
                    href={`#${PLAN_SAVE_ID}`}
                    className="underline"
                    onClick={(event) => {
                      event.preventDefault();
                      focusField(link.field);
                    }}
                  >
                    {link.label}
                  </a>
                </li>
              ))}
            </ul>
          </Alert>
        </div>
      )}
      <div className="flex flex-col gap-2">
        <p className="text-text-muted max-w-2xl">{t('kasl.review.plan.save.note')}</p>
        <div>
          <Button
            id={PLAN_SAVE_ID}
            type="submit"
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t('kasl.review.plan.save')}
          </Button>
        </div>
        {/* 비어 있을 때 폼의 칸 간격만큼 빈 자리가 생기지 않게 버튼과 함께 묶는다 */}
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
        <ActionStatus state={saveStatus.state} />
      </div>
    </AdminForm>
  );
}

/** 답 하나를 지우는 버튼. 답이 있을 때만 보인다. 이름에 무엇의 답인지를 함께 넣는다 */
function ClearAnswerButton({ label, onClick }: { label: string; onClick: () => void }) {
  const t = useKaslAdminT();
  return (
    <p>
      <Button
        size="sm"
        aria-label={t('kasl.review.plan.answer.clearOf', { label })}
        onClick={onClick}
      >
        {t('kasl.review.plan.answer.clear')}
      </Button>
    </p>
  );
}
