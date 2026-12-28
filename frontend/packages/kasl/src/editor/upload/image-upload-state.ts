import type { ImagePrecheck } from './image-file.ts';
import type { UploadErrorCode } from './types.ts';

/** 올린 뒤에 함께 알릴 것 */
export type ImageNote = 'converted' | 'firstFrameOnly' | 'small' | 'shrunk';

/** 화면이 미리 거부한 이유 */
export type RejectReason =
  | 'bytes'
  | 'pixels'
  | 'progressivePixels'
  | 'interlaced'
  | 'heic'
  | 'unsupported'
  | 'tooTall'
  | 'convertFailed'
  | 'shrinkFailed';

/** [줄여서 업로드]로 풀 수 있는 이유 (원본 한도 초과) */
const SHRINKABLE: readonly RejectReason[] = ['bytes', 'pixels', 'progressivePixels'];

export type ImageUploadStatus =
  | { phase: 'idle' }
  | { phase: 'checking'; fileName: string }
  | { phase: 'converting'; fileName: string }
  | { phase: 'shrinking'; fileName: string }
  | { phase: 'uploading'; fileName: string; progress: number }
  | { phase: 'rejected'; fileName: string; reason: RejectReason; canShrink: boolean }
  | { phase: 'failed'; fileName: string; error: UploadErrorCode };

export interface ImageUploadState {
  status: ImageUploadStatus;
  /** 마지막으로 올린 이미지에 대한 안내. 이미지를 바꾸거나 빼면 지운다 */
  notes: readonly ImageNote[];
}

export const INITIAL_IMAGE_UPLOAD: ImageUploadState = { status: { phase: 'idle' }, notes: [] };

export type ImageUploadAction =
  /** 파일을 골랐다(끌어 놓았다) */
  | { type: 'pick'; fileName: string }
  | { type: 'reject'; reason: RejectReason }
  | { type: 'convert' }
  /** [줄여서 업로드]를 눌렀다 */
  | { type: 'shrink' }
  | { type: 'upload' }
  | { type: 'progress'; fraction: number }
  | { type: 'uploaded'; notes: readonly ImageNote[] }
  | { type: 'fail'; error: UploadErrorCode }
  /** 취소했거나 이미지를 뺐다 */
  | { type: 'reset' };

/** 사전 검사 결과를 거부 이유로 바꾼다. 통과면 null */
export function rejectReasonOf(check: ImagePrecheck): RejectReason | null {
  switch (check.kind) {
    case 'ok':
      return null;
    case 'overLimit':
      return check.reason;
    default:
      return check.kind;
  }
}

function fileNameOf(status: ImageUploadStatus): string | null {
  return status.phase === 'idle' ? null : status.fileName;
}

/**
 * 이미지 한 장을 올리는 과정의 상태.
 *
 * ```
 * idle ─pick─▶ checking ─┬─reject─▶ rejected ─shrink(한도 초과만)─▶ shrinking ─┬─upload─▶ uploading
 *                        ├─convert─▶ converting ─┬─upload─▶ uploading          └─reject(shrinkFailed)─▶ rejected
 *                        │                       └─reject(convertFailed)─▶ rejected
 *                        └─upload─▶ uploading ─┬─uploaded─▶ idle (notes)
 *                                              └─fail─▶ failed
 * ```
 * 어느 단계에서든 `pick`은 새로 시작하고 `reset`은 `idle`로 돌린다.
 * 단계에 맞지 않는 동작(취소한 뒤 늦게 온 결과 등)은 무시한다.
 */
export function imageUploadReducer(
  state: ImageUploadState,
  action: ImageUploadAction,
): ImageUploadState {
  const { status } = state;
  const fileName = fileNameOf(status);
  switch (action.type) {
    case 'pick':
      return { status: { phase: 'checking', fileName: action.fileName }, notes: [] };
    case 'reset':
      return INITIAL_IMAGE_UPLOAD;
    case 'reject':
      if (fileName === null || !['checking', 'converting', 'shrinking'].includes(status.phase)) {
        return state;
      }
      return {
        ...state,
        status: {
          phase: 'rejected',
          fileName,
          reason: action.reason,
          canShrink: SHRINKABLE.includes(action.reason),
        },
      };
    case 'convert':
      if (status.phase !== 'checking') return state;
      return { ...state, status: { phase: 'converting', fileName: status.fileName } };
    case 'shrink':
      if (status.phase !== 'rejected' || !status.canShrink) return state;
      return { ...state, status: { phase: 'shrinking', fileName: status.fileName } };
    case 'upload':
      if (fileName === null || !['checking', 'converting', 'shrinking'].includes(status.phase)) {
        return state;
      }
      return { ...state, status: { phase: 'uploading', fileName, progress: 0 } };
    case 'progress':
      if (status.phase !== 'uploading') return state;
      return {
        ...state,
        status: { ...status, progress: Math.min(1, Math.max(status.progress, action.fraction)) },
      };
    case 'uploaded':
      if (status.phase !== 'uploading') return state;
      return { status: { phase: 'idle' }, notes: action.notes };
    case 'fail':
      if (status.phase !== 'uploading') return state;
      return {
        ...state,
        status: { phase: 'failed', fileName: status.fileName, error: action.error },
      };
  }
}

/** 새 파일을 받을 수 없는 단계인지 */
export function isBusy(status: ImageUploadStatus): boolean {
  return ['checking', 'converting', 'shrinking', 'uploading'].includes(status.phase);
}
