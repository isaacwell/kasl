import { useShowFailure } from '../Failure.tsx';
import { isLoadFailed } from '../../api/query.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import type { InternalPlanOmissionGround, InternalPlanOmissionView } from '../../api/types.ts';
import { focusByCode, useHeadingFocus } from '../../headless/a11y/focus.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { AdminDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, CheckboxField, RadioGroupField } from '../AdminForm.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { Button } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useNotify } from '../Notice.tsx';
import { ErrorState } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import { INTERNAL_PLAN_OMISSION_URL, LAUNCH_CHECKLIST_URL, useLaunchApi } from './launch-api.ts';
import { RECENT_ACTIVITY_URL, REVIEW_ALERTS_URL } from './review-api.ts';

/*
 * 내부 관리계획의 생략 기록 (안전성 확보조치 기준 제4조 ① 단서). 기록은 서버의 한 곳(`InternalPlanOmissions`)에 있고
 * 대시보드의 사이트 공개 준비, 초안 작성 도우미(내부 관리계획), 내부 관리계획의 관리 화면이 같은 API와 같은 대화상자로 기록하고 취소한다.
 */

// 다시 시도는 전역 기본값을 따른다. 창을 오가도 다시 읽지 않는다(대시보드와 같다)
const OMISSION_QUERY = {
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
} as const;

/**
 * 지금의 생략 기록. 최고관리자에게만 묻는다(서버도 최고관리자만 준다). `enabled`가 false이면 묻지 않는다(생략 기록을 보이지 않는
 * 화면에서 같은 자리의 훅을 부를 때)
 */
export function useInternalPlanOmissionQuery(enabled = true) {
  const me = useMe();
  const api = useLaunchApi();
  return useQuery({
    queryKey: [INTERNAL_PLAN_OMISSION_URL],
    queryFn: ({ signal }) => api.omission(signal),
    enabled: enabled && me.superAdmin,
    ...OMISSION_QUERY,
  });
}

/** 생략 기록을 바꾼 뒤 다시 읽을 것: 공개 준비 목록, 점검 알림("시행 중인 내부 관리계획 없음"), 생략 기록 */
function useRefreshAfterOmission(): () => Promise<void> {
  const queryClient = useQueryClient();
  return async () => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: [LAUNCH_CHECKLIST_URL] }),
      queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
      queryClient.invalidateQueries({ queryKey: [INTERNAL_PLAN_OMISSION_URL] }),
      queryClient.invalidateQueries({ queryKey: [RECENT_ACTIVITY_URL] }),
    ]);
  };
}

const ENTITIES: readonly InternalPlanOmissionGround[] = [
  'SMALL_BUSINESS',
  'INDIVIDUAL',
  'ORGANIZATION',
];

/** 단서 안내: 생략할 수 있는 곳, 그래도 작성을 권장함, 생략해도 남는 의무 */
function OmissionGuide() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <>
      <HelpParagraph
        subject={t('kasl.launch.omission.title')}
        basis={lawBasis(
          'safetyStandard',
          t('kasl.launch.omission.help.basis.article'),
          t('kasl.launch.omission.help.basis.summary'),
        )}
        moreHelp={t('kasl.launch.omission.smallBusiness')}
      >
        {t('kasl.launch.omission.help')}
      </HelpParagraph>
      {/* 단서의 세 구분이 아닌 곳은 수와 관계없이 세워야 한다는 것을 늘 보인다(펼치지 않아도). 권장과 한 문단으로 두어
          화면 높이 한도 안에 둔다 */}
      <p data-kasl-plan-omission-must="">
        {t('kasl.launch.omission.mustWrite')} {t('kasl.launch.omission.recommend')}
      </p>
      <p>{t('kasl.launch.omission.remains')}</p>
    </>
  );
}

/**
 * 운영 주체의 종류(질문 1)와 고른 구분이 맞지 않아 보일 때의 안내. 막지 않는다: 사회적기업·협동조합 같은 경계와 정의가 없는
 * "개인"·"단체"는 운영 주체가 판단한다. 비영리가 소상공인을, 영리가 개인·단체를 고르면 안내한다
 */
function entityNotice(
  organizationType: InternalPlanOmissionView['organizationType'] | undefined,
  entity: string,
):
  | 'kasl.launch.omission.notice.nonprofitSmallBusiness'
  | 'kasl.launch.omission.notice.commercialOther'
  | null {
  if (organizationType === 'NONPROFIT' && entity === 'SMALL_BUSINESS') {
    return 'kasl.launch.omission.notice.nonprofitSmallBusiness';
  }
  if (organizationType === 'COMMERCIAL' && (entity === 'INDIVIDUAL' || entity === 'ORGANIZATION')) {
    return 'kasl.launch.omission.notice.commercialOther';
  }
  return null;
}

interface OmissionFormProps {
  /** 기록해 여는 버튼이 사라진 뒤에 부른다. 부르는 화면이 구역 제목으로 초점을 옮긴다 */
  onRecorded: () => void;
}

/**
 * 내부 관리계획을 안전성 확보조치 기준 제4조 ① 단서로 생략한다고 기록하는 버튼과 대화상자. 단서의 두 조건(소상공인·개인·단체 가운데
 * 하나, 정보주체 1만 명 미만)을 모두 받는다. 해당하는지는 운영 주체가 판단하고 서버가 고른 사람과 날짜를 기록한다. 단서 안내와 구분의 선택지마다
 * 뜻을 늘 보이고(라디오의 설명), 운영 주체의 종류와 맞지 않아 보이는 구분을 고르면 안내한다.
 */
export function OmissionForm({ onRecorded }: OmissionFormProps) {
  const t = useKaslAdminT();
  const omission = useInternalPlanOmissionQuery();
  const [open, setOpen] = useState(false);

  // 운영 주체의 종류(고른 구분의 안내가 기댄다)를 읽는 동안에는 그리지 않는다. 읽지 못했으면 버튼을 보인다: 서버가 판단한다
  // 시행 중이거나 시행을 예약한 계획이 있으면 기록할 수 없다. 그 까닭은 안내 구역이 알린다
  if (omission.isPending || omission.data?.planExists === true) return null;
  return (
    <>
      <p>
        <Button
          size="sm"
          aria-label={t('kasl.launch.omission.openOf')}
          onClick={() => {
            setOpen(true);
          }}
        >
          {t('kasl.launch.omission.open')}
        </Button>
      </p>
      {/* 열 때마다 빈 칸으로 시작한다 */}
      {open && (
        <OmissionDialog
          organizationType={omission.data?.organizationType}
          onClose={() => {
            setOpen(false);
          }}
          onRecorded={onRecorded}
        />
      )}
    </>
  );
}

function OmissionDialog({
  organizationType,
  onClose,
  onRecorded,
}: OmissionFormProps & {
  organizationType: InternalPlanOmissionView['organizationType'] | undefined;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useLaunchApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const refresh = useRefreshAfterOmission();
  const [entity, setEntity] = useState('');
  const [under, setUnder] = useState(false);
  const [errors, setErrors] = useState<{ entity?: string; underTenThousand?: string }>({});
  const [saving, setSaving] = useState(false);
  const entityRef = useRef<HTMLInputElement>(null);
  const underRef = useRef<HTMLInputElement>(null);
  const formId = useId();
  const notice = entityNotice(organizationType, entity);

  const failAt = (found: { entity?: string; underTenThousand?: string }) => {
    setErrors(found);
    const target = found.entity !== undefined ? entityRef.current : underRef.current;
    if (target !== null) focusByCode(target);
  };

  const guard = useCloseGuard(saving, onClose);

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    const found: { entity?: string; underTenThousand?: string } = {};
    if (entity === '') found.entity = t('kasl.launch.omission.entity.required');
    if (!under) found.underTenThousand = t('kasl.launch.omission.underTenThousand.required');
    if (found.entity !== undefined || found.underTenThousand !== undefined) {
      failAt(found);
      return;
    }
    setErrors({});
    setSaving(true);
    api
      .recordOmission({ entity: entity as InternalPlanOmissionGround, underTenThousand: true })
      .then(
        async () => {
          notify(t('kasl.launch.omission.recorded'), { tone: 'success' });
          onClose();
          // 다시 읽으면 여는 버튼이 사라진다. 그 뒤에 남는 제목으로 초점을 옮긴다
          await refresh();
          onRecorded();
        },
        (error: unknown) => {
          setSaving(false);
          const fields = fieldErrorsFromApi<{ entity: string; underTenThousand: string }>(error);
          if (fields?.entity !== undefined || fields?.underTenThousand !== undefined) {
            failAt(fields);
            return;
          }
          showFailure(error);
        },
      );
  };

  const busyProps = { 'aria-disabled': saving ? true : undefined };
  return (
    <AdminDialog
      open
      onClose={guard.close}
      closeGuard={guard}
      title={t('kasl.launch.omission.title')}
      initialFocus={entityRef}
      footer={
        <>
          <Button {...busyProps} onClick={guard.close}>
            {t('kasl.confirm.cancel')}
          </Button>
          <Button type="submit" form={formId} variant="primary" {...busyProps}>
            {t('kasl.launch.omission.submit')}
          </Button>
        </>
      }
    >
      <OmissionGuide />
      <AdminForm id={formId} onSubmit={submit} data-kasl-plan-omission-form="">
        <RadioGroupField
          label={t('kasl.launch.omission.entity')}
          name={`${formId}-entity`}
          required
          value={entity}
          onChange={(value) => {
            setEntity(value);
          }}
          options={ENTITIES.map((value) => ({
            value,
            label: t(`kasl.launch.omission.entity.${value}`),
            help: t(`kasl.launch.omission.entity.${value}.help`),
          }))}
          inputRef={entityRef}
          error={errors.entity}
        />
        {/* 막지 않는 안내라 상태로 알린다. 글로 보여 색에 기대지 않는다 */}
        <div role="status" data-kasl-plan-omission-notice="">
          {notice !== null && <p className="font-medium">{t(notice)}</p>}
        </div>
        <CheckboxField
          label={t('kasl.launch.omission.underTenThousand')}
          required
          value={under}
          onChange={setUnder}
          inputRef={underRef}
          error={errors.underTenThousand}
        />
      </AdminForm>
      <p role="status">{saving ? t('kasl.content.working') : ''}</p>
    </AdminDialog>
  );
}

/** 생략 기록이 있으면 [생략 기록 취소]. 기록이 없으면 그리지 않는다. 취소하면 이 버튼이 사라지므로 부르는 화면이 초점을 옮긴다 */
export function OmissionCancel({ onCancelled }: { onCancelled: () => void }) {
  const t = useKaslAdminT();
  const api = useLaunchApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const refresh = useRefreshAfterOmission();
  const [saving, setSaving] = useState(false);
  const omission = useInternalPlanOmissionQuery();
  const recorded = omission.data?.omission;
  if (recorded === undefined || recorded === null) return null;
  return (
    <Button
      size="sm"
      aria-disabled={saving ? true : undefined}
      onClick={() => {
        if (saving) return;
        setSaving(true);
        api.cancelOmission().then(
          async () => {
            // 계획이 시행 중이거나 시행을 예약했으면 다시 할 일이 되지 않는다
            notify(
              t(
                omission.data?.planExists === true
                  ? 'kasl.launch.omission.cancelled.planExists'
                  : 'kasl.launch.omission.cancelled',
              ),
              { tone: 'success' },
            );
            await refresh();
            setSaving(false);
            onCancelled();
          },
          (error: unknown) => {
            setSaving(false);
            showFailure(error);
          },
        );
      }}
    >
      {t('kasl.launch.omission.cancel')}
    </Button>
  );
}

interface InternalPlanOmissionPanelProps {
  /** 구역 제목의 단계. 화면 제목 바로 아래면 2, 문서 종류 구역 안이면 3 */
  headingLevel: 2 | 3;
  /**
   * 구역 아래의 여백. 화면 제목 아래에 홀로 두면(도우미) `mb-6`을 주고, 간격(gap)이 있는 문서 종류 구역 안이면 주지 않는다(겹치면
   * 그만큼 목록이 길어진다)
   */
  className?: string;
}

/**
 * 내부 관리계획 화면들의 단서 안내와 생략 기록. 내부 관리계획의 초안 작성 도우미와 관리 화면에 둔다.
 *
 * - 1만 명 미만의 정보주체를 처리하는 소상공인·개인·단체는 생략할 수 있다는 것(원문과 [관련 법령]), 그래도 작성을 권장한다는 것,
 *   생략해도 안전조치와 교육의 의무는 남는다는 것을 보인다.
 * - 생략 기록이 있으면 "생략함" 글 배지와 기록한 날짜·사람·구분, [생략 기록 취소]. 없으면 [생략함으로 기록]으로 공개 준비 목록과 같은 대화상자를
 *   연다. 둘 다 같은 API(`/api/admin/policy-documents/internal-plan/omission`)다.
 * - 최고관리자에게만 보인다(서버도 최고관리자만 준다).
 */
export function InternalPlanOmissionPanel({
  headingLevel,
  className = '',
}: InternalPlanOmissionPanelProps) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const headingId = useId();
  const [headingRef, focusHeading] = useHeadingFocus();
  const omission = useInternalPlanOmissionQuery();
  if (!me.superAdmin) return null;
  const Heading = headingLevel === 2 ? 'h2' : 'h3';
  const recorded = omission.data?.omission ?? null;
  let state;
  if (omission.isPending) state = null;
  else if (isLoadFailed(omission)) {
    // 실패를 "기록 없음"으로 보이지 않는다
    state = <ErrorState error={omission.error} onRetry={() => void omission.refetch()} />;
  } else if (recorded === null) {
    state = omission.data.planExists ? (
      <p data-kasl-plan-omission-plan="">{t('kasl.launch.omission.planExists')}</p>
    ) : (
      <OmissionForm onRecorded={focusHeading} />
    );
  } else if (omission.data.planExists) {
    // 생략을 기록한 뒤에 계획을 시행했다: "생략함" 배지를 두면 어느 쪽이 적용되는지 알 수 없다
    state = (
      <div className="flex flex-col items-start gap-2" data-kasl-plan-omission-recorded="">
        <p>
          {t('kasl.launch.omission.recordedBy', {
            date: formatDate(recorded.recordedAt, locale),
            name: recorded.recordedByName,
            entity: t(`kasl.launch.omission.entity.${recorded.entity}`),
          })}{' '}
          {t('kasl.launch.omission.planExists.recorded')}
        </p>
        <OmissionCancel onCancelled={focusHeading} />
      </div>
    );
  } else {
    state = (
      <div className="flex flex-wrap items-center gap-2" data-kasl-plan-omission-recorded="">
        <StatusBadge tone="info">{t('kasl.launch.omission.badge')}</StatusBadge>
        <span>
          {t('kasl.launch.omission.recordedBy', {
            date: formatDate(recorded.recordedAt, locale),
            name: recorded.recordedByName,
            entity: t(`kasl.launch.omission.entity.${recorded.entity}`),
          })}
        </span>
        <OmissionCancel onCancelled={focusHeading} />
      </div>
    );
  }
  return (
    <section
      aria-labelledby={headingId}
      className={`border-line rounded-card flex max-w-3xl flex-col gap-3 border p-4 ${className}`}
      data-kasl-plan-omission=""
    >
      <Heading ref={headingRef} id={headingId} className="text-lg font-bold">
        {t('kasl.launch.omission.panel.title')}
      </Heading>
      <OmissionGuide />
      {state}
    </section>
  );
}
