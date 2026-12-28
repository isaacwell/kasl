/*
 * 저장 요청의 본문(`BodyRequest`)과 편집기의 본문을 서로 바꾸고, 서버가 본문을 거부한 이유를 글로 만든다.
 * 관리자 화면과 회원 화면이 함께 쓴다.
 */
import type { components } from '../api/generated/schema.ts';
import { isApiError } from '../api/errors.ts';
import type { useKaslEditorT } from './messages/index.ts';
import type { EditorDocument } from './types.ts';
import { IMAGE_TEXT_MAX } from './upload/alt.ts';

type Schemas = components['schemas'];

/** 저장 요청의 본문: 저장본 HTML과 이미지별 설명 목록 */
export type BodyRequest = Schemas['BodyRequest'];

/** 글에 붙은 이미지 하나의 설명. 에디터의 `EditorImageDescription`과 같은 모양이다 (`alt`·`longDescription`은 없으면 빈 글) */
export type ImageDescriptionView = Schemas['ImageDescriptionView'];

/** 편집 화면에 넣는 본문. 설명 상태를 아직 정하지 않은 이미지는 `images`에 없다 */
export interface BodyView {
  html: string;
  images: ImageDescriptionView[];
}

/**
 * 에디터의 본문(스냅숏)을 저장 요청의 본문으로 바꾼다.
 * 대체 텍스트는 `DESCRIBED`일 때만 뜻이 있어 그 밖에는 빈 글로 보낸다. 이미지 내용 글은 지웠으면 빈 글로 보내 서버의 값도 지운다.
 */
export function toBodyRequest(document: EditorDocument): BodyRequest {
  return {
    html: document.html,
    images: document.images.map((image) => ({
      fileId: image.fileId,
      altState: image.altState,
      alt: image.altState === 'DESCRIBED' ? image.alt : '',
      longDescription: image.longDescription,
    })),
  };
}

/**
 * 서버가 준 본문을 에디터에 넣을 값으로 바꾼다. 서버가 준 설명 목록으로 이미지의 설명 상태를 되살린다.
 * 설명 상태를 정하지 않은 이미지는 서버 목록에 없고, 에디터가 "설명 없음"으로 보여 저장 전 검사에서 잡는다.
 * 아직 저장한 적이 없는 글(null)은 빈 본문이다.
 */
export function toEditorDocument(body: BodyView | null | undefined): EditorDocument {
  if (body === null || body === undefined) return { html: '', images: [] };
  return {
    html: body.html,
    images: body.images.map((image) => ({
      fileId: image.fileId,
      altState: image.altState,
      alt: image.alt,
      longDescription: image.longDescription,
    })),
  };
}

/** 서버가 본문을 거부한 이유가 어느 쪽인지: 저장본 HTML(표 제목, 글자 색 대비, 동영상 출처, 동영상의 제목·소리·자막·화면 해설·대본) / 이미지 설명 */
export type BodyErrorPart = 'html' | 'images';

export interface BodyServerError {
  part: BodyErrorPart;
  /** 서버가 요청의 언어로 풀어낸 글 */
  message: string;
  /** 설명이 너무 긴 이미지들. 있으면 `message` 대신 몇 번째 이미지인지를 알린다 */
  tooLong?: readonly { /** 본문에서 몇 번째 이미지인지(1부터) */ image: number; max: number }[];
}

/**
 * 400 `validation`에서 본문 필드의 오류를 꺼낸다. `errors[].field`가 `<필드>.html`, `<필드>.images`,
 * `<필드>.images[n].…`(이미지 하나의 설명)인 것이다.
 * 본문 오류가 없으면 null.
 *
 * @param field 요청에서 본문의 필드 이름. 기본 `body`
 */
export function bodyErrorFromApi(error: unknown, field = 'body'): BodyServerError | null {
  if (!isApiError(error, 'validation')) return null;
  const tooLong: { image: number; max: number }[] = [];
  let ofImage: string | undefined;
  for (const fieldError of error.fieldErrors) {
    if (fieldError.field === `${field}.html` || fieldError.field === field) {
      return { part: 'html', message: fieldError.message };
    }
    if (fieldError.field === `${field}.images`) {
      return { part: 'images', message: fieldError.message };
    }
    if (!fieldError.field.startsWith(`${field}.images[`)) continue;
    ofImage ??= fieldError.message;
    const match = /^\[(\d+)\]\.(alt|longDescription)$/.exec(
      fieldError.field.slice(`${field}.images`.length),
    );
    // 설명 글의 칸을 서버가 거부하는 이유는 길이뿐이다
    if (match !== null) {
      tooLong.push({
        image: Number(match[1]) + 1,
        max: IMAGE_TEXT_MAX[match[2] as keyof typeof IMAGE_TEXT_MAX],
      });
    }
  }
  if (ofImage === undefined) return null;
  return {
    part: 'images',
    message: ofImage,
    ...(tooLong.length === 0 ? {} : { tooLong: tooLong.sort((a, b) => a.image - b.image) }),
  };
}

type Translate = ReturnType<typeof useKaslEditorT>;

/** 본문 오류를 본문 칸 아래에 보일 글로 만든다: 서버의 글 + 어느 쪽을 고치면 되는지 */
export function describeBodyError(error: BodyServerError, t: Translate): string {
  const guide =
    error.part === 'images'
      ? t('kasl.content.body.error.imagesGuide')
      : t('kasl.content.body.error.htmlGuide');
  const reason =
    error.tooLong === undefined
      ? error.message
      : error.tooLong.map((each) => t('kasl.content.body.error.imageTooLong', each)).join(' ');
  return `${reason} ${guide}`;
}
