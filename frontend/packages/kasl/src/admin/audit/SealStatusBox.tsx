import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { apiKey } from '../../api/query.ts';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { LinkButton } from '../Button.tsx';
import { ArrowRightIcon, ErrorIcon, LockIcon } from '../icons.tsx';
import {
  AUDIT_SEALS_PATH,
  AUDIT_SEALS_URL,
  lastCheckedAt,
  mismatchedSeals,
  useAuditApi,
} from './audit-api.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useLawBasis } from '../legal-basis.ts';

/**
 * 감사 로그 목록 위의 봉인 상태 상자. 하위 화면(봉인)으로 가는 길은 머리의 버튼이 아니라 이 상자의 [봉인 확인하기](오른쪽 아래)다.
 *
 * - 평소: 봉인이 무엇인지 한 문장과 마지막 봉인 시각·봉인 수.
 * - 마지막 검증 시각(감사 로그에 남은 검증 기록 가운데 가장 최근 것). 검증한 적이 없으면 그렇다고 적는다.
 * - 파기하지 않은 봉인 가운데 마지막 검증 결과가 "기록이 바뀜"인 것이 있으면 위험 톤의 경고 상자가 된다(`role="alert"`,
 *   봉인 화면의 경고와 같은 문구). 결과는 서버 기록이라 새로 고쳐도 남는다.
 * - 봉인 목록을 읽지 못하면 상자 없이 링크만 남긴다(목록 화면을 막지 않는다).
 */
export function SealStatusBox() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useAuditApi();
  const seals = useQuery({
    queryKey: apiKey(AUDIT_SEALS_URL),
    queryFn: ({ signal }) => api.seals(signal),
  });
  const items = seals.data?.items ?? [];
  const mismatched = mismatchedSeals(items);
  const bad = mismatched.length > 0;
  const latest = items[0];
  const count = items.length;
  const checkedAt = lastCheckedAt(items);

  return (
    <div
      role={bad ? 'alert' : undefined}
      className={`rounded-card mb-6 flex flex-col gap-3 border p-4 ${
        bad ? 'bg-danger-surface border-danger' : 'bg-surface-raised border-transparent'
      }`}
      data-kasl-audit-seal-box=""
    >
      <div className="flex items-start gap-3">
        {bad ? (
          <ErrorIcon className="text-danger mt-0.5 size-5 shrink-0" />
        ) : (
          <LockIcon className="text-text-muted mt-0.5 size-5 shrink-0" />
        )}
        <div className="flex flex-col gap-1">
          <h2 className="font-bold">
            {bad ? t('kasl.audit.seals.mismatch.title') : t('kasl.audit.sealBox.title')}
          </h2>
          {bad ? (
            <HelpParagraph
              className="text-sm"
              subject={t('kasl.audit.seals.mismatch.title.short')}
              basis={lawBasis(
                'safetyStandard',
                t('kasl.audit.seals.mismatch.body.basis.article'),
                t('kasl.audit.seals.mismatch.body.basis.summary'),
              )}
            >
              {t('kasl.audit.seals.mismatch.body', {
                seqs: mismatched.map((seal) => seal.seq).join(', '),
              })}
            </HelpParagraph>
          ) : (
            <p className="text-text-muted text-sm">{t('kasl.audit.sealBox.body')}</p>
          )}
          {seals.isSuccess && (
            <p className="text-sm">
              {latest === undefined
                ? t('kasl.audit.sealBox.none')
                : t('kasl.audit.sealBox.last', {
                    at: formatDateTime(latest.sealedAt, locale),
                    count,
                  })}
            </p>
          )}
          {seals.isSuccess && latest !== undefined && (
            <p className="text-sm" data-kasl-audit-seal-last-check="">
              {checkedAt === null
                ? t('kasl.audit.sealBox.neverChecked')
                : t('kasl.audit.sealBox.lastCheck', { at: formatDateTime(checkedAt, locale) })}
            </p>
          )}
        </div>
      </div>
      <LinkButton to={AUDIT_SEALS_PATH} size="sm" className="self-end">
        {t('kasl.audit.sealBox.open')}
        <ArrowRightIcon className="size-4 shrink-0 rtl:rotate-180" />
      </LinkButton>
    </div>
  );
}
