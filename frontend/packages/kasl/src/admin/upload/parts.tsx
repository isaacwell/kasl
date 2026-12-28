import type { ImageFileStatus } from '../../editor/upload/types.ts';
import { Status, StatusBadge } from '../StatusBadge.tsx';
import { EyeOffIcon, InfoIcon } from '../icons.tsx';
import { useKaslAdminT } from '../messages/index.ts';

export { type FilePickerProps, FilePicker, useFormatBytes } from '../../editor/upload/parts.tsx';

/** 파일의 상태를 글자로 보인다. 썸네일만 보고 알게 하지 않는다 */
export function FileStatusBadges({ statuses }: { statuses: readonly ImageFileStatus[] }) {
  const t = useKaslAdminT();
  return (
    <>
      {statuses.map((status) => {
        if (status === 'altRequested' || status === 'quarantined') {
          return <Status key={status} status={status} />;
        }
        return status === 'private' ? (
          <StatusBadge key={status} icon={EyeOffIcon} wrap>
            {t('kasl.upload.status.private')}
          </StatusBadge>
        ) : (
          <StatusBadge key={status} tone="info" icon={InfoIcon} wrap>
            {t('kasl.upload.status.usedElsewhere')}
          </StatusBadge>
        );
      })}
    </>
  );
}
