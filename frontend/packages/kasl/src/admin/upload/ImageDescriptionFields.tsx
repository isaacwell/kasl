import { EditorHostProvider } from '../../editor/host.tsx';
import {
  type ImageDescriptionFieldsProps,
  ImageDescriptionFields as SharedImageDescriptionFields,
} from '../../editor/upload/ImageDescriptionFields.tsx';
import { ADMIN_EDITOR_HOST } from '../editor/host.ts';

export type { ImageDescriptionFieldsProps } from '../../editor/upload/ImageDescriptionFields.tsx';

/** 관리자 화면의 이미지 설명 칸. 편집기의 것과 같고, AI 모듈이 있으면 대체 텍스트 제안을 받을 수 있다 */
export function ImageDescriptionFields(props: ImageDescriptionFieldsProps) {
  return (
    <EditorHostProvider host={ADMIN_EDITOR_HOST}>
      <SharedImageDescriptionFields {...props} />
    </EditorHostProvider>
  );
}
