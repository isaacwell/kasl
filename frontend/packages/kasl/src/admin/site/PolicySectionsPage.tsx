import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router';
import { isApiError } from '../../api/errors.ts';
import { AdminNotFoundPage } from '../auth/pages.tsx';
import { LinkButton } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { PolicyDraftSections } from './PolicyDraftSections.tsx';
import { EDIT_QUERY, editKey, policyDocumentPath, useSiteApi } from './site-api.ts';

/**
 * 바뀌는 항목만 선택해 넣기 (`/policy-documents/:id/sections`, 최고관리자).
 *
 * 초안 작성 도우미의 "초안에 넣기" 대화상자에서 온다. 답은 이미 저장돼 있고, 여기서는 초안의 항목마다 답으로 다시 만든 내용을 보고
 * 넣을지 고른다. 도우미의 입력란과 함께 두지 않는다: 저장하지 않은 답을 고치면서 항목을 다시 만들면 무엇이 들어가는지 알 수 없다.
 * 초안이 아닌 버전(그사이 시행한 버전 등)은 고칠 수 없어 없는 화면으로 본다.
 */
export function PolicySectionsPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const queryClient = useQueryClient();
  const { id: param } = useParams();
  const id = Number(param);
  const valid = Number.isInteger(id) && id > 0;
  const document = useQuery({
    queryKey: editKey(id),
    queryFn: ({ signal }) => api.policy(id, signal),
    enabled: valid,
    ...EDIT_QUERY,
  });

  if (!valid) return <AdminNotFoundPage />;
  if (document.isPending) return <LoadingState />;
  if (document.isError) {
    return isApiError(document.error, 'not-found') ? (
      <AdminNotFoundPage />
    ) : (
      <ErrorState onRetry={() => void document.refetch()} />
    );
  }
  const draft = document.data;
  if (draft.status !== 'DRAFT') return <AdminNotFoundPage />;
  return (
    <>
      <PageHeader
        title={t('kasl.policy.sections.title')}
        description={t('kasl.policy.sections.help')}
        parent={{
          label: t('kasl.policy.questions.editorParent'),
          to: policyDocumentPath(id, draft.kind),
        }}
      />
      <PolicyDraftSections
        detail={draft}
        onRegenerated={(next) => {
          queryClient.setQueryData(editKey(id), next);
        }}
        onReload={() => {
          void queryClient.invalidateQueries({ queryKey: editKey(id) });
        }}
      />
      <p>
        <LinkButton to={policyDocumentPath(id, draft.kind)}>
          {t('kasl.policy.questions.backToEditor')}
        </LinkButton>
      </p>
    </>
  );
}
