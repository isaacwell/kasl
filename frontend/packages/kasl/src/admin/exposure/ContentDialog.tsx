import { useQuery } from '@tanstack/react-query';
import { apiKey } from '../../api/query.ts';
import { AdminDialog } from '../AdminDialog.tsx';
import { Button } from '../Button.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { LoadingState } from '../parts.tsx';
import { type ExposureFindingView, exposureContentUrl, useExposureApi } from './exposure-api.ts';

/**
 * 관리 화면이 없는 종류의 글의 지금 내용. 찾은 것이 정말 개인정보인지, 작성자가 고친 글을 다시 공개해도 되는지 관리자가 읽고 정한다.
 * 본문은 글 그대로 그린다(HTML로 그리지 않는다). 열 때마다 접속기록에 남도록 받은 내용을 화면을 닫은 뒤에 남기지 않는다.
 */
export function ContentDialog({
  row,
  name,
  onClose,
}: {
  /** 연 글. 닫혀 있으면 null */
  row: ExposureFindingView | null;
  name: string;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const api = useExposureApi();
  const id = row?.id ?? 0;
  const content = useQuery({
    queryKey: apiKey(exposureContentUrl(id)),
    queryFn: ({ signal }) => api.content(id, signal),
    enabled: row !== null,
    gcTime: 0,
    staleTime: 0,
    retry: false,
  });
  return (
    <AdminDialog
      open={row !== null}
      onClose={onClose}
      title={t('kasl.exposure.content.title')}
      description={t('kasl.exposure.content.about', { name })}
      pinFooter
      footer={<Button onClick={onClose}>{t('kasl.exposure.content.close')}</Button>}
    >
      {content.isPending ? (
        <LoadingState />
      ) : content.data === undefined ? (
        <p>{t('kasl.exposure.content.unavailable')}</p>
      ) : (
        <dl className="flex flex-col gap-3" data-kasl-exposure-content="">
          {content.data.title !== null && (
            <div>
              <dt className="font-semibold">{t('kasl.exposure.field.title')}</dt>
              <dd className="break-words">{content.data.title}</dd>
            </div>
          )}
          <div>
            <dt className="font-semibold">{t('kasl.exposure.field.body')}</dt>
            <dd className="border-line rounded-control border p-3 break-words whitespace-pre-wrap">
              {content.data.body}
            </dd>
          </div>
        </dl>
      )}
    </AdminDialog>
  );
}
