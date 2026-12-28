import type { ApiClient } from '../../api/client.ts';
import { type ApiError, hasProblemCode } from '../../api/errors.ts';
import type { VideoProviderView } from '../../api/types.ts';
import type { EditorServices } from '../../editor/types.ts';
import { createFileApi } from '../upload/file-api.ts';

export {
  type BodyErrorPart,
  type BodyServerError,
  bodyErrorFromApi,
  describeBodyError,
  toBodyRequest,
  toEditorDocument,
} from '../../editor/body.ts';

export const VIDEO_PROVIDERS_URL = '/api/admin/editor/video-providers';

/** 공개 거부의 `code` (`DescriptionRequiredException`): 설명이 끝나지 않은 이미지가 있다 */
export const DESCRIPTION_REQUIRED = 'description-required';

export interface EditorServicesOptions {
  /** 본문 이미지를 올릴 슬롯. 기본은 코어의 `content` */
  slot?: string;
}

/**
 * 본문 에디터가 서버와 주고받는 것(`EditorServices`)을 실제 API에 잇는다:
 * 이미지 주소(`/api/admin/files/{id}/preview-url`), 이미지 올리기(`/api/admin/files/images`),
 * 다른 글에서 복사한 이미지의 사본(`/api/admin/files/images/copies`),
 * 동영상 출처(`/api/admin/editor/video-providers`).
 */
export function createEditorServices(
  client: ApiClient,
  { slot = 'content' }: EditorServicesOptions = {},
): EditorServices {
  const files = createFileApi(client);
  return {
    getImageSource: (fileId, signal) => files.imageSource(fileId, signal),
    uploadImage: files.uploadImage(slot),
    copyImages: (items) => files.copyImages(items),
    listVideoProviders: () => client.get<VideoProviderView[]>(VIDEO_PROVIDERS_URL),
  };
}

/**
 * 409 `description-required`인지: 설명이 필요한 이미지가 있어 공개(또는 공개 중인 글의 저장)를 거부했다.
 * 다른 사람이 먼저 고친 409 `conflict`와 다르다: "다시 불러오기"가 아니라 "이미지 설명 채우기"를 안내한다.
 */
export function isDescriptionRequired(error: unknown): error is ApiError {
  return hasProblemCode(error, DESCRIPTION_REQUIRED);
}

/**
 * 409 `description-required`의 이미지 수(응답의 확장 멤버 `imageCount`). 없으면 null이다.
 * 공개 거부에서는 설명이 필요한 이미지 수, 공개된 글의 저장 거부에서는 그 요청이 설명 요청으로 넣으려 한 이미지 수다.
 */
export function descriptionRequiredCount(error: ApiError): number | null {
  const count = error.problem['imageCount'];
  return typeof count === 'number' && Number.isInteger(count) && count > 0 ? count : null;
}
