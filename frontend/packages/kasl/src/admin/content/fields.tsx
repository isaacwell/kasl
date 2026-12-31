import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useEffect, useMemo, useRef } from 'react';
import { apiKey } from '../../api/query.ts';
import type { FilePreviewUrl } from '../../api/types.ts';
import { ErrorIcon } from '../icons.tsx';
import { Notice } from '../Notice.tsx';
import { ErrorState } from '../parts.tsx';
import { ALT_PROBLEM_MESSAGE, altProblem, savedDescription } from '../../editor/upload/alt.ts';
import { type Attachment, AttachmentList } from '../upload/AttachmentList.tsx';
import {
  DOCUMENT_RULES_URL,
  type DocumentPlace,
  type FileApi,
  IMAGE_SLOTS_URL,
  toSlotInfo,
} from '../upload/file-api.ts';
import { FileDropzone, type FileDropzoneProps } from '../upload/FileDropzone.tsx';
import { ImageUploadField, type ImageUploadFieldProps } from '../upload/ImageUploadField.tsx';
import {
  EMPTY_IMAGE_FIELD,
  type FocalPoint,
  type ImageFieldValue,
  type UploadDocument,
} from '../../editor/upload/types.ts';
import { useFileApi } from './hooks.ts';
import type { ContentAttachment, ImageDescriptionRequest, ImageDescriptionView } from './types.ts';

/* ---------- 첨부 파일 ---------- */

/** 서버가 준 첨부 목록을 첨부 칸의 값으로 바꾼다 */
export function toAttachments(attachments: readonly ContentAttachment[]): Attachment[] {
  return attachments.map(({ fileId, name, sizeBytes }) => ({ fileId, name, sizeBytes }));
}

/** 첨부 칸의 값을 저장 요청의 `attachmentFileIds`로 바꾼다. 목록의 순서가 첨부의 순서다 */
export function toAttachmentFileIds(attachments: readonly Attachment[]): string[] {
  return attachments.map((attachment) => attachment.fileId);
}

export interface AttachmentsFieldProps extends Pick<FileDropzoneProps, 'extensions' | 'maxBytes'> {
  /** 칸의 이름 (예: "첨부 파일") */
  label: string;
  value: readonly Attachment[];
  onChange: (value: Attachment[]) => void;
  /** 서버가 이 칸을 거부한 이유 */
  error?: string | undefined;
  /**
   * 문서 규칙(`DocumentRule`)을 등록한 자리. 주면 받을 형식과 크기를 서버에서 읽어 안내하고 그 규칙으로 올린다
   * (`extensions`와 `maxBytes`는 쓰지 않는다)
   */
  place?: DocumentPlace;
}

/**
 * 첨부 파일 칸: 올리기(`FileDropzone`)와 목록(`AttachmentList`: 순서 바꾸기, 빼기)을 문서 올리기 API에 이은 것이다.
 * 올린 파일은 임시 상태이고, 글을 저장할 때 `attachmentFileIds`로 보내야 글에 붙는다.
 * 목록에서 빼도 글을 저장하기 전에는 지워지지 않는다.
 */
export function AttachmentsField({ place, ...props }: AttachmentsFieldProps) {
  return place === undefined ? (
    <AttachmentsInput {...props} />
  ) : (
    <PlacedAttachmentsField {...props} place={place} />
  );
}

/** 규칙을 등록한 자리의 첨부 칸 */
function PlacedAttachmentsField({
  place: { ownerType, role },
  ...props
}: AttachmentsFieldProps & { place: DocumentPlace }) {
  const t = useKaslAdminT();
  const files = useFileApi();
  const { label } = props;
  const rules = useQuery({
    queryKey: apiKey(DOCUMENT_RULES_URL),
    queryFn: ({ signal }) => files.documentRules(signal),
    // 규칙은 배포로만 바뀐다
    staleTime: Infinity,
  });
  const upload = useMemo(
    () => files.uploadDocumentFor({ ownerType, role }),
    [files, ownerType, role],
  );

  if (rules.isPending) {
    return <p role="status">{t('kasl.content.attachments.loadingRule', { label })}</p>;
  }
  if (rules.isError) {
    return (
      <ErrorState
        title={t('kasl.content.attachments.ruleError', { label })}
        onRetry={() => {
          void rules.refetch();
        }}
      />
    );
  }
  const rule = rules.data.rules.find(
    (candidate) => candidate.ownerType === ownerType && candidate.role === role,
  );
  if (rule === undefined) {
    return (
      <Notice tone="danger">
        {t('kasl.content.attachments.unknownRule', { label, place: `${ownerType}, ${role}` })}
      </Notice>
    );
  }
  return (
    <AttachmentsInput
      {...props}
      extensions={rule.extensions}
      maxBytes={rule.maxBytes}
      upload={upload}
    />
  );
}

function AttachmentsInput({
  label,
  value,
  onChange,
  error,
  extensions,
  maxBytes,
  upload,
}: Omit<AttachmentsFieldProps, 'place'> & { upload?: UploadDocument }) {
  const t = useKaslAdminT();
  const files = useFileApi();
  // 여러 건이 이어서 올라오면 화면이 다시 그려지기 전에 다음 건이 온다. 가장 최근 목록에 더한다
  const latest = useRef(value);
  useEffect(() => {
    latest.current = value;
  }, [value]);
  const change = (next: Attachment[]) => {
    latest.current = next;
    onChange(next);
  };

  return (
    <div className="flex flex-col gap-3" data-kasl-attachments-field="">
      <FileDropzone
        label={label}
        upload={upload ?? files.uploadDocument}
        {...(extensions === undefined ? {} : { extensions })}
        {...(maxBytes === undefined ? {} : { maxBytes })}
        onUploaded={(uploaded) => {
          if (latest.current.some((item) => item.fileId === uploaded.fileId)) return;
          change([
            ...latest.current,
            { fileId: uploaded.fileId, name: uploaded.name, sizeBytes: uploaded.sizeBytes },
          ]);
        }}
      />
      {error !== undefined && error !== '' && (
        <p className="text-danger flex items-start gap-1 font-medium">
          <ErrorIcon className="mt-0.5 size-5 shrink-0" />
          {error}
        </p>
      )}
      <AttachmentList
        label={t('kasl.content.attachments.listLabel', { label })}
        items={value}
        onReorder={change}
        onRemove={(removed) => {
          change(latest.current.filter((item) => item.fileId !== removed.fileId));
        }}
      />
    </div>
  );
}

/* ---------- 이미지 자리 (대표 이미지, 항목의 사진) ---------- */

/** 기준점 선택지의 좌표(0~1). 서버는 `{ x, y }`로 주고받는다 */
const FOCAL_COORDINATES: Record<FocalPoint, { x: number; y: number }> = {
  center: { x: 0.5, y: 0.5 },
  top: { x: 0.5, y: 0 },
  bottom: { x: 0.5, y: 1 },
  left: { x: 0, y: 0.5 },
  right: { x: 1, y: 0.5 },
};

/** 기준점 선택지를 서버의 좌표로 바꾼다. 가운데는 "기준점 없음"과 같다 */
export function toFocalCoordinates(point: FocalPoint): { x: number; y: number } {
  return FOCAL_COORDINATES[point];
}

/** 서버의 기준점 좌표를 가장 가까운 선택지로 바꾼다. 없으면 가운데다 */
export function toFocalChoice(point: { x: number; y: number } | null | undefined): FocalPoint {
  if (point === null || point === undefined) return 'center';
  let best: FocalPoint = 'center';
  let distance = Infinity;
  for (const [choice, at] of Object.entries(FOCAL_COORDINATES) as [
    FocalPoint,
    { x: number; y: number },
  ][]) {
    const candidate = (at.x - point.x) ** 2 + (at.y - point.y) ** 2;
    if (candidate < distance) {
      best = choice;
      distance = candidate;
    }
  }
  return best;
}

/**
 * 서버가 준 이미지 설명(`ImageDescriptionView`)을 이미지 칸의 값으로 되살린다.
 * 응답에는 파일 id와 설명·기준점만 있어 미리보기·이름·가로세로·용량은 미리보기 주소 API의 응답(`preview`)으로 채운다.
 */
export function toImageFieldValue(
  view: ImageDescriptionView | null | undefined,
  preview?: FilePreviewUrl,
): ImageFieldValue {
  if (view === null || view === undefined) return EMPTY_IMAGE_FIELD;
  return {
    image: {
      fileId: view.fileId,
      name: preview?.name ?? '',
      width: preview?.width ?? 0,
      height: preview?.height ?? 0,
      sizeBytes: preview?.sizeBytes ?? 0,
      ...(preview === undefined
        ? {}
        : { previewUrl: preview.url, previewExpiresAt: preview.expiresAt }),
    },
    description: {
      altState: view.altState,
      alt: view.alt,
      longDescription: view.longDescription,
    },
    focalPoint: toFocalChoice(view.focalPoint),
  };
}

/**
 * 서버가 준 이미지 설명을 이미지 칸의 값으로 되살리면서 미리보기 주소를 함께 받는다.
 * 편집 화면의 조회 함수(`queryFn`) 안에서 부른다. 미리보기를 받지 못해도(지워진 파일 등) 설명은 되살린다.
 *
 * @param width 미리보기의 폭(px). 그 폭 이상인 가장 작은 사본의 주소를 받는다
 */
export async function loadImageFieldValue(
  files: Pick<FileApi, 'previewUrl'>,
  view: ImageDescriptionView | null | undefined,
  width = 480,
  signal?: AbortSignal,
): Promise<ImageFieldValue> {
  if (view === null || view === undefined) return EMPTY_IMAGE_FIELD;
  try {
    return toImageFieldValue(view, await files.previewUrl(view.fileId, width, signal));
  } catch (error) {
    if (signal?.aborted === true) throw error;
    return toImageFieldValue(view);
  }
}

/**
 * 이미지 칸의 값이 저장할 수 있는 상태인지 본다. 문제없으면 undefined, 있으면 칸에 보일 오류 문구의 키.
 * 이미지가 없으면 문제없다(필수 여부는 화면이 따로 본다). 서버도 같은 규칙으로 다시 확인한다.
 * 키는 값이 필요 없는 문구라 `t(imageFieldProblem(value))`로 바로 읽을 수 있다.
 */
export function imageFieldProblem(
  value: ImageFieldValue,
): (typeof ALT_PROBLEM_MESSAGE)[keyof typeof ALT_PROBLEM_MESSAGE] | undefined {
  if (value.image === null) return undefined;
  const problem = altProblem(value.description, value.image.name);
  return problem === null ? undefined : ALT_PROBLEM_MESSAGE[problem];
}

export interface ImageRequestOptions {
  /**
   * 기준점을 함께 보낼지. 기준점 선택을 보이는 칸(`<ImageSlotField focalPoint>`)에서만 켠다.
   * 보내지 않으면 서버가 가진 값을 그대로 둔다. 켜면 고른 선택지의 좌표를 보낸다(가운데는 0.5, 0.5).
   */
  focalPoint?: boolean;
}

/**
 * 이미지 칸의 값을 저장 요청의 이미지 자리(`{ fileId, altState, alt, longDescription, focalPoint? } | null`)로 바꾼다.
 * 이미지가 없으면 null(이미지를 뗀다). 설명 상태를 아직 고르지 않은 값은 보낼 수 없으므로
 * 먼저 `imageFieldProblem`으로 검사한다(고르지 않은 채 부르면 던진다).
 */
export function toImageRequest(
  value: ImageFieldValue,
  options: ImageRequestOptions = {},
): ImageDescriptionRequest | null {
  if (value.image === null) return null;
  const { altState, alt, longDescription } = savedDescription(value.description);
  if (altState === null) {
    throw new Error('이미지 설명 상태를 고르지 않았습니다. 먼저 imageFieldProblem으로 검사하세요');
  }
  return {
    fileId: value.image.fileId,
    altState,
    alt,
    longDescription,
    ...(options.focalPoint === true ? { focalPoint: toFocalCoordinates(value.focalPoint) } : {}),
  };
}

export interface ImageSlotFieldProps extends Pick<
  ImageUploadFieldProps,
  | 'required'
  | 'help'
  | 'statuses'
  | 'focalPoint'
  | 'pickRef'
  | 'inputRef'
  | 'codec'
  | 'description'
  | 'descriptionStates'
> {
  /** 칸의 이름 (예: "대표 이미지") */
  label: string;
  /** 이미지 슬롯의 이름 (`card`, `hero` 등) */
  slot: string;
  value: ImageFieldValue;
  onChange: (value: ImageFieldValue) => void;
  /** 설명 묶음의 오류: 화면의 검사(`imageFieldProblem`)나 서버가 이 칸을 거부한 이유 */
  error?: string | undefined;
}

/**
 * 이미지 자리 칸: `ImageUploadField`를 이미지 올리기 API와 슬롯 정의(`GET /api/admin/image-slots`)에 이은 것이다.
 * 슬롯의 권장 크기와 원본 한도를 서버에서 읽어 안내한다. 올린 이미지는 임시 상태이고, 글을 저장할 때
 * `toImageRequest(value)`로 보내야 글에 붙는다.
 *
 * 기준점 선택은 기본으로 보이지 않는다. 잘라 보여 주는 자리면 `focalPoint`를 켜고, 저장할 때
 * `toImageRequest(value, { focalPoint: true })`로 기준점을 함께 보낸다.
 */
export function ImageSlotField({
  label,
  slot,
  value,
  onChange,
  error,
  focalPoint = false,
  ...rest
}: ImageSlotFieldProps) {
  const t = useKaslAdminT();
  const files = useFileApi();
  const slots = useQuery({
    queryKey: apiKey(IMAGE_SLOTS_URL),
    queryFn: ({ signal }) => files.imageSlots(signal),
    // 슬롯 정의는 배포로만 바뀐다
    staleTime: Infinity,
  });
  // 올리기 함수가 그릴 때마다 바뀌면 진행 중인 올리기가 끊긴다
  const upload = useMemo(() => files.uploadImage(slot), [files, slot]);

  if (slots.isPending) return <p role="status">{t('kasl.content.image.loadingSlot', { label })}</p>;
  if (slots.isError) {
    return (
      <ErrorState
        title={t('kasl.content.image.slotError', { label })}
        onRetry={() => {
          void slots.refetch();
        }}
      />
    );
  }
  const definition = slots.data.slots.find((candidate) => candidate.name === slot);
  if (definition === undefined) {
    return <Notice tone="danger">{t('kasl.content.image.unknownSlot', { label, slot })}</Notice>;
  }
  return (
    <div className="flex flex-col gap-3" data-kasl-image-slot-field="">
      {!slots.data.available && (
        <Notice tone="warning">{t('kasl.content.image.unavailable')}</Notice>
      )}
      <ImageUploadField
        {...rest}
        label={label}
        slot={toSlotInfo(definition)}
        value={value}
        onChange={onChange}
        upload={upload}
        limits={slots.data.limits}
        descriptionError={error}
        focalPoint={focalPoint}
      />
    </div>
  );
}
