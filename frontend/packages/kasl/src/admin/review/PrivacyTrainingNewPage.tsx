import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { PrivacyTrainingPerson } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { isoDate } from '../../i18n/format.ts';
import { CheckboxGroupError } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { AdminForm, CheckboxField, TextAreaField, TextField, useFormGuard } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice, useNotify } from '../Notice.tsx';
import { OFFICIAL_SITES } from '../official-sites.ts';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { adminPersonLabel } from '../person-label.ts';
import { useFieldErrors } from '../privacy/field-errors.ts';
import {
  PRIVACY_TRAININGS_URL,
  PRIVACY_TRAINING_PATH,
  PRIVACY_TRAINING_URL,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';

/** 표시 이름이 같은 관리자를 로그인 이름으로 가린다 */
export const trainingPersonName = (person: PrivacyTrainingPerson) =>
  adminPersonLabel(person.displayName, person.username);

/**
 * 교육 기록 추가 (`/reviews/training/new`, 최고관리자 전용). 할 일과 사이트 공개 준비의 링크가 바로 여기로 온다.
 * 그래서 아직 교육하지 않은 관리자가 있으면 먼저 교육을 받게 하라는 안내와 온라인 강의의 링크를 폼 위에 둔다.
 */
export function PrivacyTrainingNewPage() {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const overview = useQuery({
    queryKey: apiKey(PRIVACY_TRAINING_URL),
    queryFn: ({ signal }) => api.privacyTraining(signal),
  });
  const settled = useFirstLoadsSettled(!overview.isPending);
  if (overview.isPending) return <WhenSettled settled={false} />;
  const header = (
    <PageHeader
      title={t('kasl.review.training.add')}
      description={t('kasl.review.training.add.description')}
      parent={{ to: PRIVACY_TRAINING_PATH, label: t('kasl.review.training.title') }}
    />
  );
  if (isLoadFailed(overview)) {
    return (
      <>
        {header}
        <ErrorState
          description={describeAuthError(overview.error, t)}
          onRetry={() => void overview.refetch()}
        />
      </>
    );
  }
  const waiting = overview.data.people.filter(
    (person) => person.state !== null && person.state !== 'DONE',
  );
  return (
    <WhenSettled settled={settled}>
      {header}
      {waiting.length > 0 && (
        <div className="mb-6 max-w-3xl">
          <Notice tone="info" title={t('kasl.review.training.waiting', { count: waiting.length })}>
            <p>
              {t('kasl.review.training.waiting.body', {
                names: waiting.map(trainingPersonName).join(', '),
              })}
            </p>
            <p>
              <TextLink href={OFFICIAL_SITES.privacyEducation} newWindow>
                {t('kasl.review.training.how.train.link')}
              </TextLink>
            </p>
          </Notice>
        </div>
      )}
      <RecordForm people={overview.data.people} />
    </WhenSettled>
  );
}

type RecordFields = { trainedOn?: string; accountIds?: string; summary?: string };

/** 교육 기록 추가. 적은 관리자는 서버가 지금 로그인한 계정으로 남긴다. 저장하면 현황과 지난 기록이 있는 화면으로 돌아간다 */
function RecordForm({ people }: { people: readonly PrivacyTrainingPerson[] }) {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const notify = useNotify();
  const status = useActionStatus();
  const guard = useFormGuard();
  const [today] = useState(() => isoDate(Date.now()));
  const [trainedOn, setTrainedOn] = useState(today);
  const [chosen, setChosen] = useState<ReadonlySet<number>>(new Set());
  const [otherAudience, setOtherAudience] = useState('');
  const [summary, setSummary] = useState('');
  const [errors, setErrors] = useFieldErrors<RecordFields>({
    trainedOn,
    // 관리자를 선택하거나 계정이 없는 대상을 입력하면 풀리는 오류다
    accountIds: `${[...chosen].join(',')}|${otherAudience}`,
    summary,
  });
  const [busy, setBusy] = useState(false);
  const attendeesErrorId = useId();
  const attendeesHelpId = useId();
  const dateRef = useRef<HTMLInputElement>(null);
  const attendeeRef = useRef<HTMLInputElement>(null);
  const otherRef = useRef<HTMLInputElement>(null);
  const summaryRef = useRef<HTMLTextAreaElement>(null);
  const handlers = people.filter((person) => person.handlesPersonalData);

  const show = (found: RecordFields) => {
    setErrors(found);
    const target =
      found.trainedOn !== undefined
        ? dateRef.current
        : found.accountIds !== undefined
          ? (attendeeRef.current ?? otherRef.current)
          : summaryRef.current;
    if (target !== null) focusByCode(target);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: RecordFields = {};
    if (trainedOn === '') found.trainedOn = t('kasl.review.training.trainedOn.required');
    else if (trainedOn > today) found.trainedOn = t('kasl.review.training.trainedOn.future');
    if (chosen.size === 0 && otherAudience.trim() === '') {
      found.accountIds = t('kasl.review.training.attendees.required');
    }
    if (summary.trim() === '') found.summary = t('kasl.review.training.summary.required');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setBusy(true);
    status.start();
    api
      .savePrivacyTraining({
        trainedOn,
        accountIds: [...chosen],
        otherAudience: otherAudience.trim() === '' ? null : otherAudience.trim(),
        summary: summary.trim(),
      })
      .then(
        async () => {
          guard.saved();
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [PRIVACY_TRAININGS_URL] }),
            queryClient.invalidateQueries({ queryKey: apiKey(PRIVACY_TRAINING_URL) }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          notify(t('kasl.review.training.saved'), { keepOnNavigate: true });
          void navigate(PRIVACY_TRAINING_PATH);
        },
        (error: unknown) => {
          const fields = fieldErrorsFromApi<Required<RecordFields>>(error);
          if (
            fields !== undefined &&
            (fields.trainedOn ?? fields.accountIds ?? fields.summary) !== undefined
          ) {
            show(fields);
            status.failAtField();
            return;
          }
          status.fail(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  return (
    <AdminForm guardLeave={guard} onSubmit={submit}>
      <TextField
        label={t('kasl.review.training.trainedOn')}
        help={t('kasl.review.training.trainedOn.help')}
        type="date"
        autoComplete="off"
        required
        max={today}
        value={trainedOn}
        error={errors.trainedOn}
        inputRef={dateRef}
        onChange={setTrainedOn}
      />
      <fieldset aria-describedby={attendeesHelpId} className="flex flex-col gap-2">
        <legend className="mb-1 font-bold">{t('kasl.review.training.attendees')}</legend>
        <p id={attendeesHelpId} className="text-help max-w-3xl">
          {t('kasl.review.training.attendees.help')}
        </p>
        {handlers.length > 1 && (
          <div>
            <Button
              onClick={() => {
                setChosen(
                  (before) => new Set([...before, ...handlers.map((each) => each.accountId)]),
                );
                announce(t('kasl.review.training.attendees.allDone', { count: handlers.length }));
              }}
            >
              {t('kasl.review.training.attendees.all')}
            </Button>
          </div>
        )}
        {people.map((person, index) => (
          <CheckboxField
            key={person.accountId}
            label={`${trainingPersonName(person)} · ${person.roleName}`}
            help={
              person.state === null
                ? t('kasl.review.training.attendees.notHandler')
                : t(`kasl.review.training.state.${person.state}`)
            }
            value={chosen.has(person.accountId)}
            {...(index === 0 ? { inputRef: attendeeRef } : {})}
            error={errors.accountIds}
            errorAt={attendeesErrorId}
            announceError={index === 0}
            onChange={(checked) => {
              setChosen((before) => {
                const next = new Set(before);
                if (checked) next.add(person.accountId);
                else next.delete(person.accountId);
                return next;
              });
            }}
          />
        ))}
        <CheckboxGroupError id={attendeesErrorId} error={errors.accountIds} />
      </fieldset>
      <TextField
        label={t('kasl.review.training.otherAudience')}
        help={t('kasl.review.training.otherAudience.help')}
        optional
        autoComplete="off"
        maxLength={500}
        value={otherAudience}
        inputRef={otherRef}
        onChange={setOtherAudience}
      />
      <TextAreaField
        label={t('kasl.review.training.summary')}
        help={t('kasl.review.training.summary.help')}
        moreHelp={t('kasl.review.training.summary.help.more')}
        required
        rows={3}
        maxLength={4000}
        value={summary}
        error={errors.summary}
        inputRef={summaryRef}
        onChange={setSummary}
      />
      <p>{t('kasl.review.training.recorder')}</p>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
          {t('kasl.review.training.save')}
        </Button>
        <LinkButton to={PRIVACY_TRAINING_PATH}>{t('kasl.confirm.cancel')}</LinkButton>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}
