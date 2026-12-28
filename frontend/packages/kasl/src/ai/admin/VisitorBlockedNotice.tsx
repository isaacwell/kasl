import { useQuery } from '@tanstack/react-query';
import { TextLink } from '../../admin/Button.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { POLICY_DOCUMENTS_PATH } from '../../admin/site/site-api.ts';
import { apiKey } from '../../api/query.ts';
import { AI_STATUS_URL, type AiStatus, useAiAdminApi } from './api.ts';
import { useAiAdminT } from './messages/index.ts';

/**
 * 방문자 AI를 켰는데 그것을 다루는 개인정보 처리방침이 시행 중이 아니라 방문자의 질문을 받지 않는다는 안내. 막혀 있지 않거나 상태를
 * 받지 못했으면 아무것도 그리지 않는다. 최고관리자의 화면에만 놓는다(처리방침은 최고관리자만 시행한다)
 */
export function VisitorBlockedNotice({ status }: { status: AiStatus | null | undefined }) {
  const t = useAiAdminT();
  if (status?.visitorBlockedByPrivacy !== true) return null;
  return (
    <div data-kasl-visitor-ai-blocked="">
      <Notice
        tone="warning"
        title={t('kasl.ai.visitorBlocked.title')}
        actions={<TextLink to={POLICY_DOCUMENTS_PATH}>{t('kasl.ai.visitorBlocked.link')}</TextLink>}
      >
        {t('kasl.ai.visitorBlocked.body')}
      </Notice>
    </div>
  );
}

/** 사이트 설정의 AI 탭 맨 위의 안내. 처리방침을 시행하고 돌아왔을 때 지금 상태를 보이게 다른 화면이 받아 둔 값을 쓰지 않는다 */
export function VisitorBlockedSection() {
  const api = useAiAdminApi();
  const status = useQuery({
    queryKey: [...apiKey(AI_STATUS_URL), 'settings'],
    queryFn: ({ signal }) => api.status({ signal }),
    retry: false,
    gcTime: 0,
  });
  return <VisitorBlockedNotice status={status.data} />;
}
