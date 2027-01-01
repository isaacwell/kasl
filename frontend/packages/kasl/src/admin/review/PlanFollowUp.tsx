import { useShowFailure } from '../Failure.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { isConflict } from '../../api/errors.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { useQueryClient } from '@tanstack/react-query';
import type {
  PlanActionKind,
  PlanActionView,
  PlanCheckLast,
  PlanFollowUp,
  PlanFollowUpCounts,
  PlanReviewForm,
} from '../../api/types.ts';
import { type SyntheticEvent, useId, useLayoutEffect, useRef, useState } from 'react';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { formatDate, formatDateTime, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { TextAreaField, TextField } from '../AdminForm.tsx';
import { Button } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { ToneIcon } from '../../ui/Alert.tsx';
import {
  PLAN_REVIEW_FORM_URL,
  PLAN_REVIEWS_URL,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';

type Translate = ReturnType<typeof useKaslAdminT>;
type DayFormat = (value: string) => string;

/** 가장 최근 점검에서 고치기로 한 것 하나와 그 조치 상태 */
type OpenItem = PlanCheckLast;

/** 조치 상태의 순서: 기한 지남 → 조치 중(기한이 이른 순) → 다음 점검에서 다시 판단함 → 조치 완료 */
const STATE_ORDER = { OVERDUE: 0, IN_PROGRESS: 1, CARRIED: 2, DONE: 3 } as const;

/** 날짜(YYYY-MM-DD)를 화면의 날짜 글로 */
export function useDay(): DayFormat {
  const locale = useLocale();
  return (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
}

/** 조치 상태의 글. 색만으로 구분하지 않게 늘 아이콘과 함께 쓴다(1.4.1) */
export function followUpText(followUp: PlanFollowUp, t: Translate, day: DayFormat): string {
  switch (followUp.state) {
    case 'DONE':
      return followUp.doneOn === null
        ? t('kasl.review.plan.followUp.DONE')
        : t('kasl.review.plan.followUp.DONE.on', { date: day(followUp.doneOn) });
    case 'IN_PROGRESS':
      return t('kasl.review.plan.followUp.IN_PROGRESS', { due: day(followUp.dueOn) });
    case 'OVERDUE':
      return t('kasl.review.plan.followUp.OVERDUE', {
        due: day(followUp.dueOn),
        days: followUp.overdueDays ?? 0,
      });
    case 'CARRIED':
      return t('kasl.review.plan.followUp.CARRIED');
  }
}

const STATE_TONE = {
  DONE: 'success',
  IN_PROGRESS: 'info',
  OVERDUE: 'warning',
  CARRIED: 'info',
} as const;

/** 조치 상태: 아이콘 + 글 */
export function FollowUpStatus({ followUp }: { followUp: PlanFollowUp }) {
  const t = useKaslAdminT();
  const day = useDay();
  return (
    <span className="inline-flex items-start gap-1">
      <ToneIcon tone={STATE_TONE[followUp.state]} />
      <span>{followUpText(followUp, t, day)}</span>
    </span>
  );
}

/** 지난 이행 점검 표의 "고치기로 한 것" 칸: 상태별 개수. 그런 것이 없으면 "없음" */
export function followUpCountsText(counts: PlanFollowUpCounts, t: Translate): string {
  const parts = (
    [
      ['overdue', counts.overdue],
      ['inProgress', counts.inProgress],
      ['done', counts.done],
      ['carried', counts.carried],
    ] as const
  )
    .filter(([, count]) => count > 0)
    .map(([state, count]) => t(`kasl.review.plan.followUpCounts.${state}`, { count }));
  return parts.length === 0 ? t('kasl.review.plan.followUpCounts.none') : parts.join(' · ');
}

/** 기한: 바꿨으면 처음 기한을 함께 */
function dueText(followUp: PlanFollowUp, t: Translate, day: DayFormat): string {
  return followUp.dueOn === followUp.originalDueOn
    ? day(followUp.dueOn)
    : t('kasl.review.plan.followUp.dueChanged', {
        due: day(followUp.dueOn),
        original: day(followUp.originalDueOn),
      });
}

/** 확인할 것의 이름: 맡은 호의 번호와 짧은 이름 ("9호 업무용 컴퓨터의 백신") */
export function checkName(
  check: { numbers: readonly number[]; title: string },
  t: Translate,
): string {
  return t('kasl.review.plan.check.name', {
    numbers: check.numbers.join('·'),
    title: check.title,
  });
}

/** 지난 점검에서 고치기로 한 것 가운데 아직 끝나지 않은 것(조치 중, 기한 지남)인지 */
export function isOpen(followUp: PlanFollowUp | null | undefined): boolean {
  return followUp?.state === 'IN_PROGRESS' || followUp?.state === 'OVERDUE';
}

/**
 * 구역 "지난 이행 점검에서 조치하기로 한 것" (이행 점검 화면 머리말 바로 아래).
 * 가장 최근 점검에서 그렇지 않다고 답한 것을 기한 지남 → 기한이 이른 순서 → 조치 완료 순서로 보이고, 하나마다 [조치 완료 기록]·[기한 변경]
 * (완료면 [완료 취소])을 둔다. 기록은 고치거나 지우지 않고 덧붙인다. 없었으면 한 줄만 보인다.
 */
export function PlanFollowUpSection({ form }: { form: PlanReviewForm }) {
  const t = useKaslAdminT();
  const day = useDay();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const [dialog, setDialog] = useState<{ open: OpenItem; kind: PlanActionKind } | null>(null);
  // 기록하면 버튼이 바뀌어(완료 → [완료 취소]) 연 버튼이 사라질 수 있다. 대화상자가 닫히며 연 버튼으로 초점을 돌린 뒤
  // 구역 제목으로 옮긴다(대화상자를 뗄 때의 정리가 이 효과보다 먼저 돈다)
  const [saved, setSaved] = useState(0);
  const status = useActionStatus();
  useLayoutEffect(() => {
    if (saved > 0 && headingRef.current !== null) focusByCode(headingRef.current);
  }, [saved]);
  const lastReview = form.lastReview;
  if (lastReview === null) return null;
  const open: OpenItem[] = [...form.followUps].sort(
    (a, b) =>
      STATE_ORDER[a.followUp.state] - STATE_ORDER[b.followUp.state] ||
      a.followUp.dueOn.localeCompare(b.followUp.dueOn) ||
      (a.numbers[0] ?? 0) - (b.numbers[0] ?? 0),
  );
  const reviewedOn = lastReview.reviewedOn;
  return (
    <section aria-labelledby="kasl-plan-follow-up" className="mb-10 flex max-w-5xl flex-col gap-3">
      <h2
        id="kasl-plan-follow-up"
        ref={headingRef}
        tabIndex={-1}
        className="text-xl font-bold outline-none"
      >
        {t('kasl.review.plan.followUp.title')}
      </h2>
      {/* 기록하면 초점이 위의 제목으로 온다. 결과를 그 아래에 보인다 */}
      <ActionStatus state={status.state} />
      {open.length === 0 ? (
        <p>{t('kasl.review.plan.followUp.none', { date: day(reviewedOn) })}</p>
      ) : (
        <>
          <p>{t('kasl.review.plan.followUp.lead', { date: day(reviewedOn) })}</p>
          <DataTable
            caption={t('kasl.review.plan.followUp.title')}
            columns={[
              {
                id: 'item',
                header: t('kasl.review.plan.column.item'),
                rowHeader: true,
                cell: (row) => checkName(row, t),
              },
              {
                id: 'memo',
                header: t('kasl.review.plan.followUp.memo'),
                cell: (row) => row.memo ?? '',
              },
              {
                id: 'action',
                header: t('kasl.review.plan.followUp.action'),
                cell: (row) => row.action ?? '',
              },
              {
                id: 'due',
                header: t('kasl.review.plan.column.due'),
                cell: (row) => dueText(row.followUp, t, day),
              },
              {
                id: 'state',
                header: t('kasl.review.plan.column.followUp'),
                cell: (row) => <FollowUpStatus followUp={row.followUp} />,
              },
              {
                id: 'manage',
                header: t('kasl.review.plan.column.manage'),
                cell: (row) => {
                  if (!row.followUp.canRecord) return null;
                  const name = checkName(row, t);
                  const button = (kind: PlanActionKind) => (
                    <Button
                      size="sm"
                      aria-label={t(`kasl.review.plan.actionKind.${kind}.open`, { item: name })}
                      onClick={() => {
                        status.reset();
                        setDialog({ open: row, kind });
                      }}
                    >
                      {t(`kasl.review.plan.actionKind.${kind}.button`)}
                    </Button>
                  );
                  return (
                    <div className="flex flex-wrap gap-2">
                      {row.followUp.state === 'DONE' ? (
                        button('REOPENED')
                      ) : (
                        <>
                          {button('DONE')}
                          {button('DUE_CHANGED')}
                        </>
                      )}
                    </div>
                  );
                },
              },
            ]}
            rows={open}
            getRowId={(row) => String(row.itemId)}
            getRowName={(row) => checkName(row, t)}
          />
        </>
      )}
      {dialog !== null && (
        <PlanActionDialog
          key={`${String(dialog.open.itemId)}-${dialog.kind}`}
          open={dialog.open}
          kind={dialog.kind}
          reviewedOn={reviewedOn}
          dueLimitYears={form.actionDueLimitYears}
          onClose={(recorded, message) => {
            setDialog(null);
            if (recorded) setSaved((count) => count + 1);
            if (message !== undefined) status.finish(message);
          }}
        />
      )}
    </section>
  );
}

type ActionFields = {
  doneOn?: string;
  doneBy?: string;
  note?: string;
  evidence?: string;
  newDueOn?: string;
};

/** 날짜(YYYY-MM-DD)에 햇수를 더한다. 2월 29일은 2월 28일로 (서버의 `LocalDate.plus(Period)`와 같다) */
export function plusYears(date: string, years: number): string {
  const [y, m, d] = date.split('-').map(Number) as [number, number, number];
  const last = new Date(Date.UTC(y + years, m, 0)).getUTCDate();
  return `${String(y + years).padStart(4, '0')}-${String(m).padStart(2, '0')}-${String(Math.min(d, last)).padStart(2, '0')}`;
}

/**
 * 조치 기록 대화상자 하나: 조치 완료(완료일·한 일·조치한 사람이나 부서·증빙이 있는 곳), 기한 변경(새 기한·사유), 완료 취소(사유).
 * 머리에 항목·다른 점·고칠 방법·지금 기한을 읽기 전용으로 보인다. 저장하면 고치거나 지울 수 없다고 저장 버튼 옆에 적는다.
 */
function PlanActionDialog({
  open,
  kind,
  reviewedOn,
  dueLimitYears,
  onClose,
}: {
  open: OpenItem;
  kind: PlanActionKind;
  reviewedOn: string;
  dueLimitYears: number;
  /** `message`는 기록한 결과의 글. 구역의 상태 줄에 보인다 */
  onClose: (saved: boolean, message?: string) => void;
}) {
  const t = useKaslAdminT();
  const day = useDay();
  const api = useReviewApi();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const formId = useId();
  const [today] = useState(() => isoDate(Date.now()));
  const [doneOn, setDoneOn] = useState(today);
  const [doneBy, setDoneBy] = useState('');
  const [note, setNote] = useState('');
  const [evidence, setEvidence] = useState('');
  const [newDueOn, setNewDueOn] = useState('');
  const [errors, setErrors] = useFieldErrors<ActionFields>({
    doneOn,
    doneBy,
    note,
    evidence,
    newDueOn,
  });
  const [busy, setBusy] = useState(false);
  const dateRef = useRef<HTMLInputElement>(null);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  const doneByRef = useRef<HTMLInputElement>(null);
  const evidenceRef = useRef<HTMLTextAreaElement>(null);
  const dueLimit = plusYears(reviewedOn, dueLimitYears);
  const name = checkName(open, t);

  const show = (found: ActionFields) => {
    setErrors(found);
    const target =
      found.doneOn !== undefined || found.newDueOn !== undefined
        ? dateRef.current
        : found.note !== undefined
          ? noteRef.current
          : found.doneBy !== undefined
            ? doneByRef.current
            : evidenceRef.current;
    if (target !== null) focusByCode(target);
  };

  const guard = useCloseGuard(busy, () => {
    onClose(false);
  });

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: ActionFields = {};
    if (kind === 'DONE') {
      if (doneOn === '') found.doneOn = t('kasl.review.plan.actionKind.DONE.doneOn.required');
      else if (doneOn > today) found.doneOn = t('kasl.review.plan.actionKind.DONE.doneOn.future');
      else if (doneOn < reviewedOn) {
        found.doneOn = t('kasl.review.plan.actionKind.DONE.doneOn.before');
      }
    }
    if (kind === 'DUE_CHANGED') {
      if (newDueOn === '') found.newDueOn = t('kasl.review.plan.check.dueOn.required');
      else if (newDueOn < today) found.newDueOn = t('kasl.review.plan.actionKind.DUE_CHANGED.past');
      else if (newDueOn > dueLimit) found.newDueOn = t('kasl.review.plan.check.dueOn.tooLate');
      else if (newDueOn === open.followUp.dueOn) {
        found.newDueOn = t('kasl.review.plan.actionKind.DUE_CHANGED.same');
      }
    }
    if (note.trim() === '') found.note = t(`kasl.review.plan.actionKind.${kind}.note.required`);
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    api
      .recordPlanAction(open.itemId, {
        kind,
        note: note.trim(),
        ...(kind === 'DONE'
          ? {
              doneOn,
              ...(doneBy.trim() === '' ? {} : { doneBy: doneBy.trim() }),
              ...(evidence.trim() === '' ? {} : { evidence: evidence.trim() }),
            }
          : {}),
        ...(kind === 'DUE_CHANGED' ? { newDueOn } : {}),
      })
      .then(
        async () => {
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PLAN_REVIEW_FORM_URL] }),
            queryClient.invalidateQueries({ queryKey: [PLAN_REVIEWS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          setBusy(false);
          onClose(true, t(`kasl.review.plan.actionKind.${kind}.saved`, { item: name }));
        },
        async (error: unknown) => {
          const fields = fieldErrorsFromApi<ActionFields>(error);
          if (fields !== undefined && Object.keys(fields).length > 0) {
            setBusy(false);
            show(fields);
            return;
          }
          // 상태가 바뀌었으면(다른 관리자가 먼저 기록했거나 새 점검이 저장됨) 이유를 알리고 새 상태를 받는다
          await queryClient.invalidateQueries({ queryKey: [PLAN_REVIEW_FORM_URL] });
          setBusy(false);
          if (isConflict(error)) onClose(true);
          showFailure(error, { reloaded: isConflict(error) });
        },
      );
  };

  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t(`kasl.review.plan.actionKind.${kind}.title`)}
      description={
        <dl className="flex flex-col gap-1 text-sm">
          {(
            [
              [t('kasl.review.plan.column.item'), name],
              [t('kasl.review.plan.followUp.memo'), open.memo ?? ''],
              [t('kasl.review.plan.followUp.action'), open.action ?? ''],
              [t('kasl.review.plan.followUp.currentDue'), dueText(open.followUp, t, day)],
            ] as const
          ).map(([label, value]) => (
            <div key={label}>
              <dt className="inline font-bold">{label}: </dt>
              <dd className="inline">{value}</dd>
            </div>
          ))}
        </dl>
      }
      initialFocus={kind === 'REOPENED' ? noteRef : dateRef}
      footer={
        <>
          <Button aria-disabled={busy ? true : undefined} onClick={guard.close}>
            {t(kind === 'REOPENED' ? 'kasl.confirm.close' : 'kasl.confirm.cancel')}
          </Button>
          <Button
            type="submit"
            form={formId}
            variant="primary"
            aria-disabled={busy ? true : undefined}
          >
            {t(`kasl.review.plan.actionKind.${kind}.confirm`)}
          </Button>
        </>
      }
    >
      <form id={formId} noValidate className="flex flex-col gap-4" onSubmit={submit}>
        {kind === 'DONE' && (
          <TextField
            label={t('kasl.review.plan.actionKind.DONE.doneOn')}
            help={t('kasl.review.plan.actionKind.DONE.doneOn.help')}
            type="date"
            autoComplete="off"
            required
            min={reviewedOn}
            max={today}
            value={doneOn}
            error={errors.doneOn}
            inputRef={dateRef}
            onChange={setDoneOn}
          />
        )}
        {kind === 'DUE_CHANGED' && (
          <TextField
            label={t('kasl.review.plan.actionKind.DUE_CHANGED.newDueOn')}
            help={t('kasl.review.plan.actionKind.DUE_CHANGED.newDueOn.help')}
            type="date"
            autoComplete="off"
            required
            min={today}
            max={dueLimit}
            value={newDueOn}
            error={errors.newDueOn}
            inputRef={dateRef}
            onChange={setNewDueOn}
          />
        )}
        <TextAreaField
          label={t(`kasl.review.plan.actionKind.${kind}.note`)}
          help={t(`kasl.review.plan.actionKind.${kind}.note.help`)}
          required
          rows={3}
          maxLength={2000}
          value={note}
          error={errors.note}
          inputRef={noteRef}
          onChange={setNote}
        />
        {kind === 'DONE' && (
          <>
            <TextField
              label={t('kasl.review.plan.actionKind.DONE.doneBy')}
              help={t('kasl.review.plan.actionKind.DONE.doneBy.help')}
              autoComplete="off"
              maxLength={100}
              value={doneBy}
              error={errors.doneBy}
              inputRef={doneByRef}
              onChange={setDoneBy}
            />
            <TextAreaField
              label={t('kasl.review.plan.actionKind.DONE.evidence')}
              help={t('kasl.review.plan.actionKind.DONE.evidence.help')}
              rows={2}
              maxLength={1000}
              value={evidence}
              error={errors.evidence}
              inputRef={evidenceRef}
              onChange={setEvidence}
            />
          </>
        )}
        <p className="text-text-muted text-sm">
          {t(`kasl.review.plan.actionKind.${kind}.saveNote`)}
        </p>
      </form>
    </AdminDialog>
  );
}

/** 상세 화면의 조치 이력: 적은 순서대로 종류·적은 일시·적은 사람과 그 기록의 값 */
export function FollowUpHistory({ followUp }: { followUp: PlanFollowUp }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = useDay();
  if (followUp.records.length === 0) {
    return <p className="text-text-muted text-sm">{t('kasl.review.plan.history.none')}</p>;
  }
  return (
    <ol className="flex list-decimal flex-col gap-2 ps-6 text-sm">
      {followUp.records.map((record: PlanActionView) => (
        <li key={record.id}>
          <p>
            <strong>{t(`kasl.review.plan.actionKind.${record.kind}`)}</strong>{' '}
            {t('kasl.review.plan.history.by', {
              at: formatDateTime(record.recordedAt, locale),
              name: `${record.recordedByName} (${record.recordedByRole})`,
            })}
          </p>
          {record.doneOn !== null && (
            <p>{t('kasl.review.plan.history.doneOn', { date: day(record.doneOn) })}</p>
          )}
          {record.newDueOn !== null && (
            <p>{t('kasl.review.plan.history.newDueOn', { date: day(record.newDueOn) })}</p>
          )}
          <p>
            {t(`kasl.review.plan.history.note.${record.kind}`, {
              note: record.note,
            })}
          </p>
          {record.doneBy !== null && (
            <p>{t('kasl.review.plan.history.doneBy', { doneBy: record.doneBy })}</p>
          )}
          {record.evidence !== null && (
            <p>{t('kasl.review.plan.history.evidence', { evidence: record.evidence })}</p>
          )}
        </li>
      ))}
    </ol>
  );
}
