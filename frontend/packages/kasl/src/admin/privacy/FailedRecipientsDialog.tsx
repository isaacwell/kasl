import { useQuery } from '@tanstack/react-query';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { formatDate, formatDateTime, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { AdminDialog } from '../AdminDialog.tsx';
import { useCan } from '../auth/AuthProvider.tsx';
import { describeAuthError } from '../auth/errors.ts';
import { MEMBER_ADMIN_MENU } from '../auth/LoginPage.tsx';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Button, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { submissionPath } from '../forms/forms-api.ts';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { paginationOf, usePagingState } from '../paging.ts';
import { ErrorState, LoadingState } from '../parts.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  type FailedRecord,
  type IncidentNotice,
  type PrivacyIncident,
  failedRecipientsUrl,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';

/** 통지를 보낸 근거가 된 기록. 다른 연락처를 확인할 수 있게 회원과 폼 제출은 상세 화면으로 잇는다 */
function RecordName({ record }: { record: FailedRecord }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const canOpenMember = useCan(`${MEMBER_ADMIN_MENU}:VIEW`);
  const values = {
    id: String(record.id),
    name: record.label ?? '',
    date: record.date === null ? '' : formatDate(`${record.date}T00:00:00+09:00`, locale),
  };
  if (record.label === null) return t('kasl.privacyIncidents.failedPeople.record.other', values);
  switch (record.type) {
    case 'member': {
      const name = t('kasl.privacyIncidents.failedPeople.record.member', values);
      return canOpenMember ? <TextLink to={`/members/${values.id}`}>{name}</TextLink> : name;
    }
    case 'form-submission': {
      const name = t('kasl.privacyIncidents.failedPeople.record.form-submission', values);
      return record.parent === null ? (
        name
      ) : (
        <TextLink to={submissionPath(record.parent, record.id)}>{name}</TextLink>
      );
    }
    case 'comment':
      return t('kasl.privacyIncidents.failedPeople.record.comment', values);
    default:
      return t('kasl.privacyIncidents.failedPeople.record.other', values);
  }
}

/**
 * 통지 이메일을 끝내 전송하지 못한 사람. 받지 못한 정보주체에게 다른 방법으로 알리려면 누구인지 알아야 한다. 이메일 하나가 한 사람이고,
 * 발송 결과를 지운 뒤(30일)와 기록이 삭제된 사람은 알 수 없다고 알린다
 */
export function FailedRecipientsDialog({
  incident,
  notice,
  postingMinDays,
  onClose,
}: {
  incident: PrivacyIncident;
  notice: IncidentNotice;
  /** 홈페이지 게시의 최소 일수(사고 프로필, 시행령 제39조 ③) */
  postingMinDays: number;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const lawBasis = useLawBasis();
  const api = usePrivacyIncidentsApi();
  const paging = usePagingState();
  const found = useQuery({
    queryKey: apiKey(failedRecipientsUrl(incident.id, notice.id, paging.page, paging.size)),
    queryFn: ({ signal }) =>
      api.failedRecipients(incident.id, notice.id, paging.page, paging.size, signal),
    placeholderData: (previous) => previous,
    ...REAUTH_QUERY,
  });
  const data = found.data;
  return (
    <AdminDialog
      open
      size="wide"
      title={t('kasl.privacyIncidents.failedPeople.title')}
      description={t('kasl.privacyIncidents.failedPeople.description', {
        at: formatDateTime(notice.sentAt, locale),
      })}
      onClose={onClose}
      footer={<Button onClick={onClose}>{t('kasl.dialog.close')}</Button>}
    >
      {found.isError ? (
        <ErrorState
          // 본인 확인을 취소한 것을 권한이 없는 것으로 읽지 않게 한다. 다시 시도하면 본인 확인부터 다시 한다
          description={
            isReauthRequired(found.error)
              ? t('kasl.privacyIncidents.failedPeople.reauth')
              : describeAuthError(found.error, t)
          }
          onRetry={() => void found.refetch()}
        />
      ) : data === undefined ? (
        <LoadingState />
      ) : (
        <div className="flex flex-col gap-4" data-kasl-incident-failed-people="">
          {incident.status === 'CLOSED' && <p>{t('kasl.privacyIncidents.failedPeople.closed')}</p>}
          {data.forgotten ? (
            <Notice tone="warning">
              {t('kasl.privacyIncidents.failedPeople.forgotten', { days: postingMinDays })}
              {/* 유출되지 않음 통지는 30일이 지나면 받은 사람을 가릴 수 없어 다시 보내지 못한다 */}
              {notice.kind !== 'NOT_LEAKED' &&
                ` ${t('kasl.privacyIncidents.failedPeople.forgotten.resend')}`}
            </Notice>
          ) : (
            <>
              <HelpParagraph
                subject={t('kasl.privacyIncidents.failedPeople.title')}
                basis={lawBasis(
                  'pipaDecree',
                  t('kasl.privacyIncidents.failedPeople.contact.basis.article'),
                  t('kasl.privacyIncidents.failedPeople.contact.basis.summary'),
                )}
              >
                {t('kasl.privacyIncidents.failedPeople.contact', { days: postingMinDays })}
              </HelpParagraph>
              {data.unmatched > 0 && (
                <Notice tone="warning">
                  {t('kasl.privacyIncidents.failedPeople.unmatched', {
                    count: formatNumber(data.unmatched, locale),
                    days: postingMinDays,
                  })}
                  {data.people.items.some((person) => person.addressChanged) &&
                    ` ${t('kasl.privacyIncidents.failedPeople.unmatched.changed')}`}
                </Notice>
              )}
              <DataTable
                busy={found.isPlaceholderData}
                caption={t('kasl.privacyIncidents.failedPeople.caption')}
                summary={t('kasl.privacyIncidents.failedPeople.summary', {
                  total: formatNumber(data.people.totalItems, locale),
                })}
                empty={t('kasl.privacyIncidents.failedPeople.empty')}
                columns={[
                  {
                    id: 'email',
                    header: t('kasl.privacyIncidents.failedPeople.email'),
                    rowHeader: true,
                    cell: (person) => (
                      <span className="flex flex-col items-start gap-1 wrap-anywhere">
                        {person.email}
                        {person.addressChanged && (
                          <StatusBadge tone="warning">
                            {t('kasl.privacyIncidents.failedPeople.addressChanged')}
                          </StatusBadge>
                        )}
                      </span>
                    ),
                  },
                  {
                    id: 'records',
                    header: t('kasl.privacyIncidents.failedPeople.records'),
                    cell: (person) => (
                      <ul className="flex flex-col gap-1">
                        {person.records.map((record) => (
                          <li key={record.ref}>
                            <RecordName record={record} />
                          </li>
                        ))}
                        {person.recordCount > person.records.length && (
                          <li>
                            {t('kasl.privacyIncidents.failedPeople.record.more', {
                              count: formatNumber(
                                person.recordCount - person.records.length,
                                locale,
                              ),
                            })}
                          </li>
                        )}
                      </ul>
                    ),
                  },
                ]}
                rows={data.people.items}
                getRowId={(person) => person.email}
                getRowName={(person) => person.email}
                pagination={paginationOf(paging, data.people)}
              />
            </>
          )}
        </div>
      )}
    </AdminDialog>
  );
}
