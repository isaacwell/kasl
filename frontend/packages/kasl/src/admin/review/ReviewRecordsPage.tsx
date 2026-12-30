import { useKaslAdminT } from '../messages/index.ts';
import { type SyntheticEvent, useId, useRef, useState } from 'react';
import type { ReviewExportKind } from '../../api/types.ts';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { isApiError } from '../../api/errors.ts';
import { useFocusAfterRender } from '../../headless/a11y/focus.tsx';
import { exportPeriodStart, isoDate, withinExportPeriod } from '../../i18n/format.ts';
import { ReasonDialog } from '../AdminDialog.tsx';
import { AdminForm, CheckboxField, TextField } from '../AdminForm.tsx';
import { CheckboxGroupError } from '../../ui/form.tsx';
import { Button } from '../Button.tsx';
import { useManageAction } from '../manage/actions.ts';
import { Notice } from '../Notice.tsx';
import { PageHeader } from '../parts.tsx';
import { EXPORT_KINDS, REVIEWS_PATH, saveBlob, useReviewApi } from './review-api.ts';

const KIND_LABEL = {
  ACCESS_REVIEW: 'kasl.review.access.title',
  ACCOUNT_REVIEW: 'kasl.review.accounts.title',
  PLAN_REVIEW: 'kasl.review.plan.title',
  PRIVACY_TRAINING: 'kasl.review.records.kind.privacyTraining',
  USAGE_NOTICE: 'kasl.review.records.kind.usageNotice',
  SCALE_DUTY: 'kasl.review.records.kind.scaleDuty',
  DORMANT_KEEP: 'kasl.review.records.kind.dormantKeep',
  MALWARE_SCAN: 'kasl.review.records.kind.malwareScan',
  DESTRUCTION_REGISTER: 'kasl.review.records.kind.destructionRegister',
  AUDIT_CHECK: 'kasl.review.records.kind.auditCheck',
} as const satisfies Record<ReviewExportKind, string>;

/**
 * 점검 기록 내보내기 (`/reviews/records`, 최고관리자 전용 + 재인증).
 * 기간과 종류를 고르고 [다운로드]를 누르면 **사유**를 묻고, 종류별 CSV를 묶은 zip을 받는다.
 * 점검 결과만 담기고 IP 주소·접속기록 원문·정보주체 참조는 담기지 않는다. 내려받은 사실은 감사 로그에 남는다.
 */
export function ReviewRecordsPage() {
  const kindErrorId = useId();
  const t = useKaslAdminT();
  const api = useReviewApi();
  const [today] = useState(() => isoDate(Date.now()));
  // 한 번에 받을 수 있는 가장 긴 기간(1년)을 채워 둔다
  const [from, setFrom] = useState(() => exportPeriodStart(today));
  const [to, setTo] = useState(today);
  const [kinds, setKinds] = useState<ReadonlySet<ReviewExportKind>>(new Set(EXPORT_KINDS));
  const [errors, setErrors] = useFieldErrors<{ from?: string; to?: string; kinds?: string }>({
    from,
    // 끝 날짜의 오류(순서, 기간의 길이)는 시작 날짜에 따라 달라진다
    to: `${from} ${to}`,
    kinds,
  });
  const [asking, setAsking] = useState(false);
  const fromRef = useRef<HTMLInputElement>(null);
  const toRef = useRef<HTMLInputElement>(null);
  const kindRef = useRef<HTMLInputElement>(null);
  const { busy, run } = useManageAction();
  const focusAfterRender = useFocusAfterRender();

  const show = (found: { from?: string; to?: string; kinds?: string }) => {
    setErrors(found);
    const target = found.from !== undefined ? fromRef : found.to !== undefined ? toRef : kindRef;
    // 사유 대화상자를 닫으면서 옮길 수도 있어 화면을 그린 뒤에 옮긴다
    focusAfterRender(target);
  };

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (busy) return;
    const found: { from?: string; to?: string; kinds?: string } = {};
    if (from === '') found.from = t('kasl.review.records.from.required');
    if (to === '') found.to = t('kasl.review.records.to.required');
    // 기간의 순서와 길이는 두 날짜가 모두 있을 때만 본다
    else if (from !== '' && to < from) found.to = t('kasl.audit.filter.period.order');
    else if (from !== '' && !withinExportPeriod(from, to)) {
      found.to = t('kasl.review.records.period.tooLong');
    }
    if (kinds.size === 0) found.kinds = t('kasl.review.records.kinds.required');
    if (Object.keys(found).length > 0) {
      show(found);
      return;
    }
    setErrors({});
    setAsking(true);
  };

  const download = (reason: string) => {
    run(async () => {
      try {
        // 모두 골랐으면 종류를 보내지 않는다(서버의 "전부")
        const chosen = EXPORT_KINDS.filter((kind) => kinds.has(kind));
        const file = await api.exportRecords(
          from,
          to,
          chosen.length === EXPORT_KINDS.length ? [] : chosen,
          reason,
        );
        const name = file.filename ?? `review-records-${from}_${to}.zip`;
        saveBlob(file.blob, name);
        setAsking(false);
        return t('kasl.review.records.done', { name });
      } catch (error) {
        if (isApiError(error, 'validation')) {
          const field = error.fieldErrors[0];
          if (field !== undefined && (field.field === 'from' || field.field === 'to')) {
            // 고칠 칸이 대화상자 밖에 있다: 닫고 그 칸으로 간다
            setAsking(false);
            show({ [field.field]: field.message });
            return null;
          }
        }
        throw error;
      }
    });
  };

  return (
    <>
      <PageHeader
        title={t('kasl.review.records.title')}
        description={t('kasl.review.records.description')}
        parent={{ to: REVIEWS_PATH, label: t('kasl.review.title') }}
      />
      <div className="mb-6">
        <Notice tone="info">{t('kasl.review.records.contents')}</Notice>
      </div>
      <AdminForm onSubmit={submit}>
        <div className="flex flex-wrap items-start gap-4">
          <TextField
            label={t('kasl.audit.filter.from')}
            required
            type="date"
            autoComplete="off"
            max={today}
            value={from}
            error={errors.from}
            inputRef={fromRef}
            onChange={setFrom}
          />
          <TextField
            label={t('kasl.audit.filter.to')}
            required
            type="date"
            autoComplete="off"
            max={today}
            value={to}
            error={errors.to}
            inputRef={toRef}
            onChange={setTo}
          />
        </div>
        <p className="text-text-muted">{t('kasl.review.records.period.help')}</p>
        <fieldset className="flex flex-col gap-2">
          <legend className="mb-1 font-bold">{t('kasl.review.records.kinds')}</legend>
          {EXPORT_KINDS.map((kind, index) => (
            <CheckboxField
              key={kind}
              label={t(KIND_LABEL[kind])}
              // 파기 기록: 파일에 없는 것과 더해 적고 확인할 것을 항목 옆에 적는다
              {...(kind === 'DESTRUCTION_REGISTER'
                ? { help: t('kasl.review.records.kind.destructionRegister.help') }
                : {})}
              value={kinds.has(kind)}
              {...(index === 0 ? { inputRef: kindRef } : {})}
              error={errors.kinds}
              errorAt={kindErrorId}
              announceError={index === 0}
              onChange={(checked) => {
                setKinds((current) => {
                  const next = new Set(current);
                  if (checked) next.add(kind);
                  else next.delete(kind);
                  return next;
                });
              }}
            />
          ))}
          <CheckboxGroupError id={kindErrorId} error={errors.kinds} />
        </fieldset>
        <div>
          <Button type="submit" variant="primary" aria-disabled={busy ? true : undefined}>
            {t('kasl.review.records.download')}
          </Button>
        </div>
        <p role="status">{busy ? t('kasl.review.records.preparing') : ''}</p>
      </AdminForm>
      <ReasonDialog
        open={asking}
        title={t('kasl.review.records.download')}
        description={t('kasl.review.records.reason.body')}
        confirmLabel={t('kasl.review.records.download')}
        reasonExample={t('kasl.reason.example.download')}
        busy={busy}
        onCancel={() => {
          setAsking(false);
        }}
        onConfirm={download}
      />
    </>
  );
}
