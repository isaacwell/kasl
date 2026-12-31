import { type ApiClient, api } from '../../api/client.ts';
import type {
  DocumentRules,
  FilePreviewUrl,
  ImageSlot,
  ImageSlots,
  UploadedDocumentResponse,
  UploadedImageResponse,
} from '../../api/types.ts';
import type {
  EditorImageCopyRequest,
  EditorImageCopyResult,
  EditorImageSource,
} from '../../editor/types.ts';
import {
  type ImageSlotInfo,
  type UploadDocument,
  type UploadImage,
} from '../../editor/upload/types.ts';
import { uploadErrorFromApi } from '../../editor/upload/upload-error.ts';

export { uploadErrorFromApi } from '../../editor/upload/upload-error.ts';

export const IMAGES_URL = '/api/admin/files/images';
export const DOCUMENTS_URL = '/api/admin/files/documents';
export const DOCUMENT_RULES_URL = '/api/admin/document-rules';
export const IMAGE_SLOTS_URL = '/api/admin/image-slots';
export const IMAGE_COPIES_URL = '/api/admin/files/images/copies';

/** 문서를 붙일 자리. 서버의 `DocumentRule`과 같은 이름을 쓴다 */
export interface DocumentPlace {
  /** 글의 종류(`FileOwnerType`의 이름) */
  ownerType: string;
  /** 글 안에서의 자리(`StoredFiles.link`의 `role`) */
  role: string;
}

/** 서버의 슬롯 정의를 올리기 부품이 쓰는 모양으로 바꾼다(없는 값은 뺀다) */
export function toSlotInfo(slot: ImageSlot): ImageSlotInfo {
  return {
    name: slot.name,
    displayWidth: slot.displayWidth,
    storeWidth: slot.storeWidth,
    ...(slot.maxHeight === null ? {} : { maxHeight: slot.maxHeight }),
    ...(slot.aspect === null ? {} : { aspect: slot.aspect }),
  };
}

/**
 * 파일 API: 이미지·문서 올리기, 이미지 슬롯, 미리보기 주소.
 * 올리기 부품(`ImageUploadField`, `FileDropzone`)과 본문 에디터에 넘길 함수를 만든다.
 * 브라우저의 `fetch`는 올리는 중의 진행률을 알려 주지 않으므로 진행률은 끝났을 때 한 번만 알린다.
 */
export function createFileApi(client: ApiClient = api) {
  /** 미리보기 주소. `width`를 주면 그 폭에 맞는 크기의 주소를 받는다 */
  const previewUrl = (fileId: string, width?: number, signal?: AbortSignal) =>
    client.get<FilePreviewUrl>(
      `/api/admin/files/${encodeURIComponent(fileId)}/preview-url${
        width === undefined ? '' : `?width=${width}`
      }`,
      signal === undefined ? {} : { signal },
    );

  const documentUpload =
    (place?: DocumentPlace): UploadDocument =>
    async (file, context) => {
      const form = new FormData();
      form.set('file', file);
      if (place !== undefined) {
        form.set('ownerType', place.ownerType);
        form.set('role', place.role);
      }
      try {
        const uploaded = await client.post<UploadedDocumentResponse>(DOCUMENTS_URL, form, {
          signal: context.signal,
        });
        context.onProgress?.(1);
        return uploaded;
      } catch (error) {
        throw uploadErrorFromApi(error, 'document');
      }
    };

  return {
    /** 이미지 슬롯과 한도. `available`이 false면 이미지 처리(imaging)를 쓸 수 없는 상태다 */
    imageSlots: (signal?: AbortSignal) =>
      client.get<ImageSlots>(IMAGE_SLOTS_URL, signal === undefined ? {} : { signal }),

    /**
     * 그 슬롯에 이미지를 올리는 함수를 만든다.
     *
     * @param defaultAlt 기본 대체 텍스트(있으면 파일과 함께 저장한다)
     */
    uploadImage:
      (slot: string, defaultAlt?: string): UploadImage =>
      async (file, context) => {
        const form = new FormData();
        form.set('file', file);
        form.set('slot', slot);
        if (defaultAlt !== undefined && defaultAlt !== '') form.set('defaultAlt', defaultAlt);
        try {
          const uploaded = await client.post<UploadedImageResponse>(IMAGES_URL, form, {
            signal: context.signal,
          });
          context.onProgress?.(1);
          return uploaded;
        } catch (error) {
          throw uploadErrorFromApi(error, 'image');
        }
      },

    uploadDocument: documentUpload(),

    /**
     * 정한 자리에 붙일 문서를 올리는 함수를 만든다. 서버가 그 자리의 규칙(`DocumentRule`)과 메뉴 권한을 확인한다.
     *
     * @param place 글의 종류(`FileOwnerType`)와 글 안에서의 자리(`StoredFiles.link`의 `role`)
     */
    uploadDocumentFor: (place: DocumentPlace): UploadDocument => documentUpload(place),

    /** 문서를 받는 자리마다의 규칙(받을 확장자와 크기). 규칙을 등록한 자리만 있다 */
    documentRules: (signal?: AbortSignal) =>
      client.get<DocumentRules>(DOCUMENT_RULES_URL, signal === undefined ? {} : { signal }),

    previewUrl,

    /**
     * 다른 글에서 복사한 이미지로 이 글에 쓸 사본을 만든다. 복사할 수 없는 항목은 `copy: null`이다.
     * 관리자별 횟수 제한을 넘으면 429로 던진다
     */
    async copyImages(items: readonly EditorImageCopyRequest[]): Promise<EditorImageCopyResult[]> {
      const response = await client.post<{ items: EditorImageCopyResult[] }>(IMAGE_COPIES_URL, {
        items,
      });
      return response.items;
    },

    /** 에디터가 이미지를 보일 주소(`EditorServices.getImageSource`). 만료 시각은 epoch ms로 바꿔 준다 */
    async imageSource(fileId: string, signal: AbortSignal): Promise<EditorImageSource> {
      const preview = await previewUrl(fileId, undefined, signal);
      return {
        url: preview.url,
        expiresAt: Date.parse(preview.expiresAt),
        name: preview.name,
        ...(preview.width === null ? {} : { width: preview.width }),
        ...(preview.height === null ? {} : { height: preview.height }),
        sizeBytes: preview.sizeBytes,
      };
    },
  };
}

export type FileApi = ReturnType<typeof createFileApi>;
