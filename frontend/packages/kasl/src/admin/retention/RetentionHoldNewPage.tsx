import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { isoDate } from '../../i18n/format.ts';
import { describeAuthError } from '../auth/errors.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { useNotify } from '../Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { REVIEW_ALERTS_URL } from '../review/review-api.ts';
import { RetentionRegisterForm } from './RetentionRegisterForm.tsx';
import {
  RETENTION_HOLDS_PATH,
  RETENTION_HOLDS_URL,
  RETENTION_HOLD_TYPES_URL,
  RETENTION_PROFILE_URL,
  useRetentionApi,
} from './retention-api.ts';

/**
 * 새 보류 등록 (`/retention-holds/new`, 최고관리자 전용 + 재인증).
 *
 * 보류 목록 화면의 [보류 등록]으로 온다. 근거마다 받는 것이 많아 목록과 한 화면에 두지 않는다.
 * 등록하면 보류 목록으로 돌아가 알린다.
 */
export function RetentionHoldNewPage() {
  const t = useKaslAdminT();
  const api = useRetentionApi();
  const navigate = useNavigate();
  const notify = useNotify();
  const queryClient = useQueryClient();
  const [today] = useState(() => isoDate(Date.now()));
  // 회원·폼 제출의 상세에서 왔으면 그 대상을 채운다(`retentionHoldNewPathFor`)
  const [params] = useSearchParams();
  const presetType = params.get('targetType');
  const presetId = Number(params.get('targetId') ?? '');
  const initialTarget =
    presetType !== null && Number.isSafeInteger(presetId) && presetId > 0
      ? { type: presetType, id: presetId }
      : undefined;
  const types = useQuery({
    queryKey: apiKey(RETENTION_HOLD_TYPES_URL),
    queryFn: ({ signal }) => api.types(signal),
    ...REAUTH_QUERY,
  });
  const profile = useQuery({
    queryKey: apiKey(RETENTION_PROFILE_URL),
    queryFn: ({ signal }) => api.profile(signal),
    enabled: types.data !== undefined,
    ...REAUTH_QUERY,
  });
  const parent = { label: t('kasl.retention.title'), to: RETENTION_HOLDS_PATH };
  const header = (
    <PageHeader
      title={t('kasl.retention.add.title')}
      description={t('kasl.retention.add.description')}
      parent={parent}
    />
  );
  // 근거 선택지의 안내(영리 목적이 아닌 사이트)는 프로필이 오면 붙는다. 폼이 늦게 늘지 않게 함께 기다린다
  if (types.isPending || (types.data !== undefined && profile.isPending)) {
    return <WhenSettled settled={false} />;
  }
  if (isLoadFailed(types)) {
    return (
      <>
        {header}
        <ErrorState
          description={
            isReauthRequired(types.error)
              ? t('kasl.manage.reauthNeeded')
              : describeAuthError(types.error, t)
          }
          onRetry={() => void types.refetch()}
        />
      </>
    );
  }
  return (
    <>
      {header}
      <RetentionRegisterForm
        types={types.data}
        profile={profile.data}
        today={today}
        initialTarget={initialTarget}
        onAdded={async (target) => {
          await Promise.all([
            queryClient.invalidateQueries({ queryKey: [RETENTION_HOLDS_URL] }),
            queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] }),
          ]);
          notify(t('kasl.retention.add.doneNotice', { target }), { keepOnNavigate: true });
          await navigate(RETENTION_HOLDS_PATH);
        }}
      />
    </>
  );
}
