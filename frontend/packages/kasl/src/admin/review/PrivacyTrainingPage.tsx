import { useId, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type {
  PrivacyTrainingOverview,
  PrivacyTrainingPerson,
  PrivacyTrainingSchedule,
} from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { CheckboxGroupError } from '../../ui/form.tsx';
import { ActionStatus, useActionStatus } from '../ActionStatus.tsx';
import { CheckboxField, RadioGroupField } from '../AdminForm.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { FormDialog } from '../FormDialog.tsx';
import { LeaveGuardScope } from '../LeaveGuardScope.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useManageAction } from '../manage/actions.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { OFFICIAL_SITES } from '../official-sites.ts';
import { ErrorState, PageHeader, type ParentPage, WhenSettled } from '../parts.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { ReviewRetentionNote } from '../site/ReviewRetentionSection.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import { trainingPersonName } from './PrivacyTrainingNewPage.tsx';
import {
  PRIVACY_TRAININGS_URL,
  PRIVACY_TRAINING_NEW_PATH,
  PRIVACY_TRAINING_URL,
  REVIEWS_PATH,
  REVIEW_ALERTS_URL,
  useReviewApi,
} from './review-api.ts';

const RECENT = 10;
const INTERVALS = ['YEARLY', 'HALF_YEARLY'] as const;
const FIRST_TRAININGS = ['BEFORE_ACCESS', 'WITHIN_7_DAYS', 'WITHIN_30_DAYS'] as const;
const METHODS = ['ONLINE', 'HANDOUT', 'IN_PERSON', 'EXTERNAL'] as const;

type State = NonNullable<PrivacyTrainingPerson['state']>;
/** 상태의 색조. 뜻은 배지의 글자가 전하고 색은 보조다 */
const STATE_TONE: Record<State, Tone> = {
  FIRST_OVERDUE: 'danger',
  OVERDUE: 'danger',
  NO_RECORD: 'danger',
  FIRST_NEEDED: 'warning',
  FIRST_SOON: 'warning',
  SOON: 'warning',
  DONE: 'success',
};

/**
 * 개인정보취급자 교육 (`/reviews/training`, 최고관리자 전용, 보호법 제28조 ②).
 *
 * 차례: 의무인지와 할 일 → 관리자별 현황(누가 언제까지) → 지난 교육 기록 → 교육 일정(정한 값, 변경은 대화상자).
 * 기록을 추가하는 폼은 자기 주소의 화면이다(`PrivacyTrainingNewPage`): 관리자를 여러 명 고르는 칸이 있어 대화상자에는 길다.
 * 내부 관리계획을 생략하는 사이트도 교육은 해야 하므로 이행 점검 화면과 따로 둔다.
 */
export function PrivacyTrainingPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const api = useReviewApi();
  const overview = useQuery({
    queryKey: apiKey(PRIVACY_TRAINING_URL),
    queryFn: ({ signal }) => api.privacyTraining(signal),
  });
  // 보관 문구와 지난 기록이 늦게 오면 칸이 밀린다: 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!overview.isPending);
  const back: ParentPage = { to: REVIEWS_PATH, label: t('kasl.review.title') };
  if (overview.isPending) return <WhenSettled settled={false} />;
  const header = (
    <PageHeader
      title={t('kasl.review.training.title')}
      description={t('kasl.review.training.description')}
      descriptionBasis={lawBasis(
        'pipa',
        t('kasl.review.training.description.basis.article'),
        t('kasl.review.training.description.basis.summary'),
      )}
      actions={
        <LinkButton to={PRIVACY_TRAINING_NEW_PATH} variant="primary">
          {t('kasl.review.training.add')}
        </LinkButton>
      }
      parent={back}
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
  const { duty, people, schedule } = overview.data;
  return (
    <WhenSettled settled={settled}>
      {header}
      <div className="mb-10 flex max-w-3xl flex-col gap-4">
        <Notice tone="info" title={t(`kasl.review.training.duty.${duty}.title`)}>
          {t(`kasl.review.training.duty.${duty}`)}
        </Notice>
        <section aria-labelledby="kasl-training-how">
          <h2 id="kasl-training-how" className="mb-2 text-xl font-bold">
            {t('kasl.review.training.how.title')}
          </h2>
          <ol className="flex list-decimal flex-col gap-1.5 ps-6">
            <li>{t('kasl.review.training.how.check')}</li>
            <li>
              {t('kasl.review.training.how.train')}{' '}
              <TextLink href={OFFICIAL_SITES.privacyEducation} newWindow>
                {t('kasl.review.training.how.train.link')}
              </TextLink>
            </li>
            <li>{t('kasl.review.training.how.record')}</li>
          </ol>
        </section>
      </div>
      <PeopleSection people={people} />
      <RecordsSection />
      <LeaveGuardScope>
        <ScheduleSection schedule={schedule} />
      </LeaveGuardScope>
    </WhenSettled>
  );
}

/** 관리자별 현황. 급한 사람이 앞이다(서버가 차례를 정한다) */
function PeopleSection({ people }: { people: readonly PrivacyTrainingPerson[] }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const handlers = people.filter((person) => person.handlesPersonalData);
  const excluded = people.length - handlers.length;
  return (
    <section aria-labelledby="kasl-training-people" className="mb-12">
      <h2 id="kasl-training-people" className="mb-2 text-xl font-bold">
        {t('kasl.review.training.people.title')}
      </h2>
      <p className="mb-3 max-w-3xl">{t('kasl.review.training.people.description')}</p>
      {handlers.length === 0 ? (
        <p>{t('kasl.review.training.people.none')}</p>
      ) : (
        <DataTable
          caption={t('kasl.review.training.people.title')}
          captionHidden
          columns={[
            {
              id: 'name',
              header: t('kasl.review.training.people.column.name'),
              rowHeader: true,
              cell: trainingPersonName,
            },
            {
              id: 'role',
              header: t('kasl.review.training.people.column.role'),
              cell: (person) => person.roleName,
            },
            {
              id: 'state',
              header: t('kasl.review.training.people.column.state'),
              cell: (person) =>
                person.state === null ? null : (
                  <StatusBadge tone={STATE_TONE[person.state]} wrap>
                    {t(`kasl.review.training.state.${person.state}`)}
                  </StatusBadge>
                ),
            },
            {
              id: 'due',
              header: t('kasl.review.training.people.column.due'),
              cell: (person) =>
                person.dueOn !== null
                  ? day(person.dueOn)
                  : t(
                      person.state === 'NO_RECORD'
                        ? 'kasl.review.training.people.due.unknown'
                        : 'kasl.review.training.people.due.beforeAccess',
                    ),
            },
            {
              id: 'last',
              header: t('kasl.review.training.people.column.last'),
              cell: (person) =>
                person.lastTrainedOn === null
                  ? t('kasl.review.training.people.last.none')
                  : day(person.lastTrainedOn),
            },
          ]}
          rows={handlers}
          getRowId={(person) => String(person.accountId)}
          getRowName={(person) => person.displayName}
        />
      )}
      {excluded > 0 && (
        <p className="text-text-muted mt-3">
          {t('kasl.review.training.people.excluded', { count: excluded })}
        </p>
      )}
    </section>
  );
}

/**
 * 교육 일정. 처음부터 기본값이 있어 그대로 두어도 된다: 정한 값을 보이고 [교육 일정 변경]으로 대화상자를 연다.
 * 바꾸면 관리자별 기한과 알림이 바로 따라 바뀐다.
 */
function ScheduleSection({ schedule }: { schedule: PrivacyTrainingSchedule }) {
  const t = useKaslAdminT();
  const [editing, setEditing] = useState(false);
  const status = useActionStatus();
  const values = [
    ['interval', t(`kasl.review.training.schedule.interval.${schedule.interval}`)],
    ['firstTraining', t(`kasl.review.training.schedule.firstTraining.${schedule.firstTraining}`)],
    [
      'methods',
      schedule.methods.map((each) => t(`kasl.review.training.schedule.methods.${each}`)).join(', '),
    ],
  ] as const;
  return (
    <section aria-labelledby="kasl-training-schedule">
      <h2 id="kasl-training-schedule" className="mb-2 text-xl font-bold">
        {t('kasl.review.training.schedule.title')}
      </h2>
      <p className="mb-4 max-w-3xl">{t('kasl.review.training.schedule.description')}</p>
      <dl className="mb-4 flex max-w-3xl flex-col gap-1.5">
        {values.map(([key, value]) => (
          <div key={key} className="flex flex-wrap gap-x-2">
            <dt className="font-bold">{t(`kasl.review.training.schedule.${key}`)}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      <Button
        onClick={() => {
          status.reset();
          setEditing(true);
        }}
      >
        {t('kasl.review.training.schedule.edit')}
      </Button>
      {editing && (
        <ScheduleDialog
          schedule={schedule}
          onSaved={() => {
            setEditing(false);
            status.succeed((time) => t('kasl.review.training.schedule.saved', { time }));
          }}
          onClose={() => {
            setEditing(false);
          }}
        />
      )}
      <ActionStatus state={status.state} className="mt-2" />
    </section>
  );
}

function ScheduleDialog({
  schedule,
  onSaved,
  onClose,
}: {
  schedule: PrivacyTrainingSchedule;
  /** 저장하면 대화상자가 닫히므로 결과는 구역이 보인다 */
  onSaved: () => void;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const queryClient = useQueryClient();
  const [interval, setInterval] = useState<string>(schedule.interval);
  const [firstTraining, setFirstTraining] = useState<string>(schedule.firstTraining);
  const [methods, setMethods] = useState<ReadonlySet<string>>(new Set(schedule.methods));
  const [errors, setErrors] = useFieldErrors<{ methods?: string }>({
    methods: [...methods].join(','),
  });
  const { busy, run } = useManageAction();
  const methodsErrorId = useId();
  const methodsHelpId = useId();
  const methodRef = useRef<HTMLInputElement>(null);

  const submit = () => {
    if (methods.size === 0) {
      setErrors({ methods: t('kasl.review.training.schedule.methods.required') });
      if (methodRef.current !== null) focusByCode(methodRef.current);
      return;
    }
    setErrors({});
    run(async () => {
      const saved = await api.savePrivacyTrainingSchedule({
        interval: interval as PrivacyTrainingSchedule['interval'],
        firstTraining: firstTraining as PrivacyTrainingSchedule['firstTraining'],
        methods: METHODS.filter((method) => methods.has(method)),
      });
      queryClient.setQueryData<PrivacyTrainingOverview>(apiKey(PRIVACY_TRAINING_URL), (before) =>
        before === undefined ? before : { ...before, schedule: saved },
      );
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: apiKey(PRIVACY_TRAINING_URL) }),
        queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
      ]);
      onSaved();
      return null;
    });
  };

  return (
    <FormDialog
      title={t('kasl.review.training.schedule.edit')}
      submitLabel={t('kasl.review.training.schedule.save')}
      busy={busy}
      onSubmit={submit}
      onClose={onClose}
    >
      <RadioGroupField
        label={t('kasl.review.training.schedule.interval')}
        lead={t('kasl.review.training.schedule.interval.help')}
        name="kasl-training-interval"
        required
        value={interval}
        onChange={setInterval}
        options={INTERVALS.map((value) => ({
          value,
          label: t(`kasl.review.training.schedule.interval.${value}`),
        }))}
      />
      <RadioGroupField
        label={t('kasl.review.training.schedule.firstTraining')}
        lead={t('kasl.review.training.schedule.firstTraining.help')}
        name="kasl-training-first"
        required
        value={firstTraining}
        onChange={setFirstTraining}
        options={FIRST_TRAININGS.map((value) => ({
          value,
          label: t(`kasl.review.training.schedule.firstTraining.${value}`),
        }))}
      />
      <fieldset aria-describedby={methodsHelpId} className="flex flex-col gap-2">
        <legend className="mb-1 font-bold">{t('kasl.review.training.schedule.methods')}</legend>
        <p id={methodsHelpId} className="text-help max-w-3xl">
          {t('kasl.review.training.schedule.methods.help')}
        </p>
        {METHODS.map((method, index) => (
          <CheckboxField
            key={method}
            label={t(`kasl.review.training.schedule.methods.${method}`)}
            value={methods.has(method)}
            {...(index === 0 ? { inputRef: methodRef } : {})}
            error={errors.methods}
            errorAt={methodsErrorId}
            announceError={index === 0}
            onChange={(checked) => {
              setMethods((before) => {
                const next = new Set(before);
                if (checked) next.add(method);
                else next.delete(method);
                return next;
              });
            }}
          />
        ))}
        <CheckboxGroupError id={methodsErrorId} error={errors.methods} />
      </fieldset>
    </FormDialog>
  );
}

function RecordsSection() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const records = useQuery({
    queryKey: apiKey(`${PRIVACY_TRAININGS_URL}?page=1&size=${RECENT}`),
    queryFn: ({ signal }) => api.privacyTrainings(1, RECENT, signal),
  });
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  return (
    <section aria-labelledby="kasl-training-records" className="mb-12">
      <h2 id="kasl-training-records" className="mb-2 text-xl font-bold">
        {t('kasl.review.training.records')}
      </h2>
      <ReviewRetentionNote className="mb-3 max-w-3xl" />
      {isLoadFailed(records) ? (
        <ErrorState error={records.error} onRetry={() => void records.refetch()} />
      ) : records.data === undefined || records.data.items.length === 0 ? (
        <p>{t('kasl.review.records.none')}</p>
      ) : (
        <DataTable
          caption={t('kasl.review.training.records')}
          captionHidden
          summary={t('kasl.review.records.recent', { count: RECENT })}
          columns={[
            {
              id: 'on',
              nowrap: true,
              header: t('kasl.review.training.trainedOn'),
              rowHeader: true,
              cell: (row) => day(row.trainedOn),
            },
            {
              id: 'attendees',
              header: t('kasl.review.training.attendees'),
              cell: (row) => (row.attendees.length === 0 ? '-' : row.attendees.join(', ')),
            },
            {
              id: 'other',
              header: t('kasl.review.training.otherAudience'),
              cell: (row) => row.otherAudience ?? '-',
            },
            {
              id: 'summary',
              header: t('kasl.review.training.summary'),
              cell: (row) => row.summary,
            },
            {
              id: 'recorder',
              header: t('kasl.review.training.column.recorder'),
              cell: (row) => `${row.recordedByName} (${row.recordedByRole})`,
            },
          ]}
          rows={records.data.items}
          getRowId={(row) => String(row.id)}
          getRowName={(row) => day(row.trainedOn)}
        />
      )}
    </section>
  );
}
