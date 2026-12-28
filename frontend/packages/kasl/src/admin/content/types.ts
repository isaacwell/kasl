/*
 * 콘텐츠 기능(게시물형, 정렬 목록형, 단일 페이지형)의 관리자 API가 함께 쓰는 값의 타입.
 *
 * 코어 명세에 있는 것(이미지 설명, `BodyRequest`, 공개 상태의 값)은 명세에서 만든 타입의 별칭이다. 코어의 엔드포인트가 쓰지 않아
 * 코어 명세에 없는 것(`BodyView`, `PublishStatusRequest`, 관리자 상세의 공통 칸)은 여러 기능이 구조로 맞추는 모양이라 여기에 적는다:
 * 모듈과 사이트의 응답 타입은 각자의 명세에서 만들어지고, 코어 부품에 넘길 때 이 모양과 맞는지 컴파일러가 본다.
 */
import type { components } from '../../api/generated/schema.ts';
import type { InstantString } from '../../api/types.ts';

type Schemas = components['schemas'];

/** 공개 상태 (`PublishStatus`) */
export type PublishStatus = Schemas['Entry']['status'];

/**
 * 공개 상태를 바꾸는 요청 (`POST /api/admin/<기능>/{id}/status`).
 * `publishAt`은 예약(`SCHEDULED`)일 때만 보내고 지금보다 뒤여야 한다. `version`이 다르면 409 `conflict`다.
 */
export interface PublishStatusRequest {
  status: PublishStatus;
  publishAt?: InstantString | null;
  version: number;
}

/** 글에 붙이는 이미지 하나와 그 설명 (본문의 이미지, 대표 이미지 같은 자리의 이미지). 코어 명세의 타입이다 */
export type ImageDescriptionRequest = Schemas['ImageDescriptionRequest'];

export type { BodyRequest, BodyView, ImageDescriptionView } from '../../editor/body.ts';

/** 관리자 상세 응답의 첨부 문서 한 줄 (견본의 `ExamplePostAttachment`와 같은 모양) */
export interface ContentAttachment {
  fileId: string;
  name: string;
  sizeBytes: number;
}

/** 공개 상태 부품이 읽는 값. 게시물형 관리자 상세 응답이 이 항목들을 갖는다 */
export interface PublishState {
  status: PublishStatus;
  /** 처음 공개한 시각. 다시 공개해도 바뀌지 않는다 */
  publishedAt: InstantString | null;
  /** 예약 시각 */
  scheduledAt: InstantString | null;
  /** 설명이 필요한 이미지 수. 0이 아니면 공개할 수 없다 */
  missingDescriptions: number;
  version: number;
}
