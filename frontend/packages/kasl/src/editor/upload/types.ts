import { EMPTY_DESCRIPTION, type ImageDescription } from './alt.ts';

/** 서버가 받아 준 이미지 (임시 상태의 파일) */
export interface UploadedImage {
  fileId: string;
  name: string;
  /** 보관본의 가로·세로(px) */
  width: number;
  height: number;
  sizeBytes: number;
  /** 미리보기 주소(서명 주소 등). 없으면 미리보기를 그리지 않는다 */
  previewUrl?: string;
  /** 미리보기 주소가 만료되는 시각(ISO 8601). 서버가 서명 주소를 줄 때 함께 준다 */
  previewExpiresAt?: string;
  /** 슬롯의 권장 폭보다 작은 이미지인지(서버 판정). 흐리게 보일 수 있다 */
  small?: boolean;
}

export interface UploadContext {
  /** 취소 신호. 부품이 사라지거나 사용자가 취소하면 끊는다 */
  signal: AbortSignal;
  /** 0~1. 단계별 알림에 쓴다 */
  onProgress?: (fraction: number) => void;
}

/** 이미지 올리기. 화면이 서버 API를 감싸 넣는다. 거부 사유는 `UploadError`로 던진다 */
export type UploadImage = (file: File, context: UploadContext) => Promise<UploadedImage>;

export interface UploadedDocument {
  fileId: string;
  name: string;
  sizeBytes: number;
}

/** 문서 올리기. */
export type UploadDocument = (file: File, context: UploadContext) => Promise<UploadedDocument>;

/**
 * 올리지 못한 이유. 올리기 함수가 `UploadError`로 던지면 이유에 맞는 문구로 보인다.
 * 그 밖의 예외는 `failed`로 본다.
 */
export type UploadErrorCode =
  /** 악성프로그램 검사에서 탐지됨 */
  | 'blocked'
  /** 검사기가 응답하지 않음 */
  | 'scanUnavailable'
  /** 암호가 걸렸거나 너무 복잡해 검사할 수 없음 */
  | 'unscannable'
  /** 매크로가 든 문서 */
  | 'macro'
  /** 세로가 슬롯 상한을 넘음 */
  | 'tooTall'
  /** 원본 용량·화소 한도를 넘음 */
  | 'overLimit'
  /** 인터레이스 PNG */
  | 'interlaced'
  /** 받지 않는 형식 */
  | 'unsupported'
  /** 문서 용량 한도를 넘음 */
  | 'tooLarge'
  /** 회원 한 사람이 올릴 수 있는 총 용량을 다 씀 */
  | 'quotaExceeded'
  | 'failed';

export class UploadError extends Error {
  readonly code: UploadErrorCode;

  constructor(code: UploadErrorCode, message?: string) {
    super(message ?? code);
    this.name = 'UploadError';
    this.code = code;
  }
}

/** 던져진 값에서 이유를 읽는다. `UploadError`가 아니면 `failed` */
export function uploadErrorCode(error: unknown): UploadErrorCode {
  return error instanceof UploadError ? error.code : 'failed';
}

/** 업로드 안내에 쓰는 이미지 슬롯 정의 (`/api/admin/image-slots`가 주는 값의 일부) */
export interface ImageSlotInfo {
  name: string;
  /** 최대 표시 폭(px) */
  displayWidth: number;
  /** 보관 최대 폭(px). 넘는 폭은 서버가 줄인다. 권장 크기로 안내하고, 이보다 작으면 흐리게 보일 수 있다고 알린다 */
  storeWidth: number;
  /** 보관본의 세로 상한(px). 넘으면 거부 */
  maxHeight?: number;
  /** 비율이 정해진 슬롯("16:9" 등). 있으면 기준점을 고른다 */
  aspect?: string;
}

/** 잘라 보여 줄 때의 기준점. 끌기 대신 선택지로 고른다 (KWCAG 6.1.1) */
export type FocalPoint = 'center' | 'top' | 'bottom' | 'left' | 'right';

/** 파일의 상태. 썸네일이 아니라 글자로 보인다 */
export type ImageFileStatus = 'private' | 'altRequested' | 'quarantined' | 'usedElsewhere';

export interface ImageFieldValue {
  image: UploadedImage | null;
  description: ImageDescription;
  focalPoint: FocalPoint;
}

export const EMPTY_IMAGE_FIELD: ImageFieldValue = {
  image: null,
  description: EMPTY_DESCRIPTION,
  focalPoint: 'center',
};
