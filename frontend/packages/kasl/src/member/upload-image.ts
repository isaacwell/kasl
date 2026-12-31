import { uploadErrorFromApi } from '../editor/upload/upload-error.ts';
import type { UploadImage } from '../editor/upload/types.ts';
import type { MemberApi } from './api.ts';

/** 편집기의 이미지 올리기를 회원 업로드 API에 잇는다. 거부 사유는 `UploadError`로 바꿔 던진다 */
export function memberImageUpload(api: MemberApi, slot: string, scope?: string): UploadImage {
  return async (file, context) => {
    try {
      const image = await api.uploadImage(file, slot, undefined, context.signal, scope);
      context.onProgress?.(1);
      return {
        fileId: image.fileId,
        name: image.name,
        width: image.width,
        height: image.height,
        sizeBytes: image.sizeBytes,
        previewUrl: image.previewUrl,
      };
    } catch (error) {
      throw uploadErrorFromApi(error, 'image');
    }
  };
}
