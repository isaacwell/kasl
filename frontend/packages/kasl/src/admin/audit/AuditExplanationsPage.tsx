import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useRef, useState } from 'react';
import { fieldErrorsFromApi } from '../../api/form-errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { ExplanationRequestView } from '../../api/types.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { formatLocalDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminForm, TextAreaField } from '../AdminForm.tsx';
import { LeaveGuardScope, useUnsavedInput } from '../LeaveGuardScope.tsx';
import { Button } from '../Button.tsx';
import { useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { MENU_ALERTS_URL, REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { AUDIT_EXPLANATIONS_URL, useAuditApi } from './audit-api.ts';

/** 소명의 글자 수 상한(서버와 같다) */
const NOTE_MAX = 4000;

/**
 * 받은 사유 확인(소명) 요청 (`/audit-explanations`, 로그인한 관리자 누구나).
 *
 * 최고관리자가 감사 로그를 확인하다 내가 한 일의 사유를 물으면 여기와 대시보드 "할 일"에 뜬다. 그 일을 한 까닭을 적으면
 * 그 감사 기록의 확인 이력에 붙는다. 요청 하나에 한 번만 적고 고칠 수 없다(적은 소명은 감사 기록이다).
 * 감사 기록의 접속지와 정보주체는 보이지 않는다(본인이 한 일의 시각·작업·대상만).
 */
export function AuditExplanationsPage() {
  const t = useKaslAdminT();
  const api = useAuditApi();
  const requests = useQuery({
    queryKey: apiKey(AUDIT_EXPLANATIONS_URL),
    queryFn: ({ signal }) => api.explanations(signal),
  });

  const header = (
    <PageHeader
      title={t('kasl.auditCheck.explanations.title')}
      description={t('kasl.auditCheck.explanations.description')}
    />
  );
  if (requests.isPending) return <LoadingState />;
  if (isLoadFailed(requests)) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void requests.refetch()} />
      </>
    );
  }
  return (
    <LeaveGuardScope>
      {header}
      {requests.data.length === 0 ? (
        <EmptyState title={t('kasl.auditCheck.explanations.empty')} />
      ) : (
        <ul className="flex flex-col gap-4">
          {requests.data.map((request) => (
            <li key={request.requestId} className="border-line rounded-card border p-4">
              <RequestItem request={request} />
            </li>
          ))}
        </ul>
      )}
    </LeaveGuardScope>
  );
}

function RequestItem({ request }: { request: ExplanationRequestView }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useAuditApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [note, setNote] = useState('');
  useUnsavedInput(request.answeredAt === null && note.trim() !== '');
  const [error, setError] = useState<string | undefined>(undefined);
  const [saving, setSaving] = useState(false);
  const noteRef = useRef<HTMLTextAreaElement>(null);
  // 제출하면 입력란과 버튼이 사라지고 제출한 소명이 보인다
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>();
  const at = (value: string) => formatLocalDateTime(value, locale);
  const headingId = `kasl-explanation-${request.requestId}`;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    if (saving) return;
    if (note.trim() === '') {
      setError(t('kasl.auditCheck.explanations.note.required'));
      if (noteRef.current !== null) focusByCode(noteRef.current);
      return;
    }
    setError(undefined);
    setSaving(true);
    api
      .explain(request.requestId, note.trim())
      .then(
        async () => {
          setNote('');
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [AUDIT_EXPLANATIONS_URL] }),
            queryClient.invalidateQueries({ queryKey: [MENU_ALERTS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          notify(t('kasl.auditCheck.explanations.saved'));
          focusHeading();
        },
        (failure: unknown) => {
          const fields = fieldErrorsFromApi<{ note: string }>(failure);
          if (fields?.note !== undefined) {
            setError(fields.note);
            if (noteRef.current !== null) focusByCode(noteRef.current);
            return;
          }
          showFailure(failure);
        },
      )
      .finally(() => {
        setSaving(false);
      });
  };

  return (
    <section aria-labelledby={headingId}>
      <h2 ref={headingRef} id={headingId} className="mb-2 text-lg font-bold">
        {request.answeredAt === null
          ? t('kasl.auditCheck.explanations.item.open', { at: at(request.requestedAt) })
          : t('kasl.auditCheck.explanations.item.answered', { at: at(request.requestedAt) })}
      </h2>
      <dl className="mb-3 flex flex-col gap-1">
        <Row label={t('kasl.auditCheck.explanations.requestedBy')}>{request.requestedByName}</Row>
        <Row label={t('kasl.auditCheck.explanations.what')}>
          {[
            request.occurredAt === null ? null : at(request.occurredAt),
            request.actionLabel,
            request.targetName,
          ]
            .filter((part) => part !== null)
            .join(' · ')}
        </Row>
        <Row label={t('kasl.auditCheck.request.note')}>{request.request}</Row>
        {request.explanation !== null && (
          <Row label={t('kasl.auditCheck.explanation')}>{request.explanation}</Row>
        )}
      </dl>
      {request.answeredAt === null && (
        <AdminForm onSubmit={submit}>
          <TextAreaField
            label={t('kasl.auditCheck.explanation')}
            help={t('kasl.auditCheck.explanations.note.help')}
            required
            rows={4}
            maxLength={NOTE_MAX}
            value={note}
            error={error}
            inputRef={noteRef}
            onChange={(value) => {
              setNote(value);
              setError(undefined);
            }}
          />
          <div>
            <Button type="submit" variant="primary" aria-disabled={saving ? true : undefined}>
              {t('kasl.auditCheck.explanations.action')}
            </Button>
          </div>
          <p role="status">{saving ? t('kasl.content.working') : ''}</p>
        </AdminForm>
      )}
    </section>
  );
}

function Row({ label, children }: { label: string; children: string }) {
  return (
    <div className="flex flex-col sm:flex-row sm:gap-2">
      <dt className="text-text-muted sm:min-w-32">{label}</dt>
      <dd className="break-words whitespace-pre-wrap">{children}</dd>
    </div>
  );
}
