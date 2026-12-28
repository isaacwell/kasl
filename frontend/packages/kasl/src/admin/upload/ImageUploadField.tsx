import { EditorHostProvider } from '../../editor/host.tsx';
import {
  type ImageUploadFieldProps as SharedImageUploadFieldProps,
  ImageUploadField as SharedImageUploadField,
} from '../../editor/upload/ImageUploadField.tsx';
import type { ImageFileStatus } from '../../editor/upload/types.ts';
import { ADMIN_EDITOR_HOST } from '../editor/host.ts';
import { FileStatusBadges } from './parts.tsx';

export { IMAGE_ACCEPT } from '../../editor/upload/ImageUploadField.tsx';

export interface ImageUploadFieldProps extends Omit<SharedImageUploadFieldProps, 'statuses'> {
  /** 이미지의 상태. 글자로 보인다 */
  statuses?: readonly ImageFileStatus[];
}

/** 관리자 화면의 이미지 한 장을 올리는 칸. 편집기의 것에 파일의 상태(비공개, 격리 등)와 AI의 대체 텍스트 제안을 더한다 */
export function ImageUploadField({ statuses = [], ...props }: ImageUploadFieldProps) {
  return (
    <EditorHostProvider host={ADMIN_EDITOR_HOST}>
      <SharedImageUploadField
        {...props}
        {...(statuses.length === 0 ? {} : { statuses: <FileStatusBadges statuses={statuses} /> })}
      />
    </EditorHostProvider>
  );
}
