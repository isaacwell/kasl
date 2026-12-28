import { isApiError } from '../../api/errors.ts';
import { UploadError, type UploadErrorCode } from './types.ts';

/** 서버가 올리기를 거부할 때 쓰는 `code`. 화면의 `UploadErrorCode`와 같은 이름이다 */
const SERVER_CODES: ReadonlySet<string> = new Set<UploadErrorCode>([
  'blocked',
  'scanUnavailable',
  'unscannable',
  'macro',
  'tooTall',
  'overLimit',
  'interlaced',
  'unsupported',
  'tooLarge',
  'failed',
]);

/**
 * 올리기 API의 실패를 `UploadError`로 바꾼다. 올리기 부품이 이유별 문구를 보인다.
 *
 * - 서버의 `code`가 올리기 거부 사유면 그대로 쓴다: `unsupported`(415), `overLimit`·`tooLarge`(413),
 *   `interlaced`·`tooTall`·`blocked`·`unscannable`·`macro`(422), `scanUnavailable`(503), `failed`(500).
 * - `code` 없이 413만 온 경우(앞단 프록시가 막은 경우)는 이미지면 `overLimit`, 문서면 `tooLarge`로 본다.
 * - 그 밖의 실패(세션 종료, 권한 없음, 연결 끊김 등)는 바꾸지 않고 그대로 돌려준다(부품은 "올리지 못했습니다"로 보인다).
 */
export function uploadErrorFromApi(error: unknown, kind: 'image' | 'document'): unknown {
  if (!isApiError(error)) return error;
  const { code } = error;
  // 회원이 올릴 수 있는 총 용량을 다 썼다(413). 파일 하나의 크기 한도와 고치는 방법이 다르다
  if (code === 'upload-quota-exceeded') return new UploadError('quotaExceeded', error.detail);
  if (code !== undefined && SERVER_CODES.has(code)) {
    return new UploadError(code as UploadErrorCode, error.detail);
  }
  if (error.status === 413) {
    return new UploadError(kind === 'image' ? 'overLimit' : 'tooLarge', error.detail);
  }
  return error;
}
