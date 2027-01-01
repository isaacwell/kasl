import { useRemovedItemFocus } from '../../headless/a11y/focus.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useEffect, useId, useRef, useState } from 'react';
import { announce } from '../../headless/a11y/live-region.tsx';
import { IconButton } from '../Button.tsx';
import { CloseIcon } from '../icons.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import { FilePicker, useFormatBytes } from './parts.tsx';
import { type QueueItem, type QueueItemState, UploadQueue } from './queue.ts';
import type {
  UploadDocument,
  UploadErrorCode,
  UploadedDocument,
} from '../../editor/upload/types.ts';
import { FieldError as ErrorText, labelClass } from '../../ui/form.tsx';

/** 문서 첨부로 받는 확장자. 서버는 매직 바이트도 본다 */
export const DOCUMENT_EXTENSIONS: readonly string[] = [
  'pdf',
  'hwp',
  'hwpx',
  'doc',
  'docx',
  'xls',
  'xlsx',
  'ppt',
  'pptx',
  'txt',
];

/** 문서 한 개의 용량 한도 기본값(20MB). 사이트 설정으로 바뀐다 */
export const DOCUMENT_MAX_BYTES = 20 * 1024 * 1024;

/** 화면이 미리 거부한 이유. 통과면 null */
export type DocumentReject = 'extension' | 'tooLarge' | 'empty';

/** 올리기 전에 확장자와 용량을 본다. 안내일 뿐이고 서버가 다시 판단한다 */
export function precheckDocument(
  file: { name: string; size: number },
  extensions: readonly string[] = DOCUMENT_EXTENSIONS,
  maxBytes: number = DOCUMENT_MAX_BYTES,
): DocumentReject | null {
  const extension = /\.([^./\\]+)$/.exec(file.name)?.[1]?.toLowerCase();
  if (extension === undefined || !extensions.includes(extension)) return 'extension';
  if (file.size === 0) return 'empty';
  if (file.size > maxBytes) return 'tooLarge';
  return null;
}

export interface FileDropzoneProps {
  /** 칸의 이름 (예: "첨부 파일") */
  label: string;
  upload: UploadDocument;
  /** 한 건이 올라갈 때마다 받는다. 화면이 첨부 목록에 더한다 */
  onUploaded: (document: UploadedDocument) => void;
  /**
   * 받는 확장자(점 없이, 소문자). ZIP을 허용한 사이트는 여기에 더한다. 문서 확장자(`DOCUMENT_EXTENSIONS`)가 하나도 없으면(ZIP만
   * 받는 입력란 등) 문서에만 해당하는 안내(본문에도 입력, 문서 속성)를 표시하지 않는다
   */
  extensions?: readonly string[];
  maxBytes?: number;
  /** 여러 개를 한 번에 고를 수 있는지. 기본 true. 그래도 한 건씩 차례로 보낸다 */
  multiple?: boolean;
}

interface Row {
  key: string;
  name: string;
  state: QueueItemState;
  /** 올리지 못한 이유 문구 */
  reason?: string;
  /** 큐 안의 항목이면 그 id */
  queueId?: number;
}

const STATE_TONE: Record<QueueItemState, Tone> = {
  waiting: 'neutral',
  uploading: 'info',
  done: 'success',
  failed: 'danger',
  canceled: 'neutral',
};

const STATE_LABEL = {
  waiting: 'kasl.dropzone.state.waiting',
  uploading: 'kasl.dropzone.state.uploading',
  done: 'kasl.dropzone.state.done',
  failed: 'kasl.dropzone.state.failed',
  canceled: 'kasl.dropzone.state.canceled',
} as const;

/**
 * 문서 첨부 칸: 허용 형식 안내, 버튼과 끌어 놓기, 차례 올리기.
 *
 * - 여러 개를 골라도 **한 번에 한 건씩** 보낸다. 진행은 "3개 중 1번째 올리는 중"처럼 건마다 한 번 알린다.
 * - 올리지 못한 파일은 이유를 글자로 남기고 자동으로 다시 보내지 않는다.
 * - 올라간 파일은 `onUploaded`로 넘기고 이 칸의 목록에서는 사라진다(첨부 목록에 보인다).
 */
export function FileDropzone({
  label,
  upload,
  onUploaded,
  extensions = DOCUMENT_EXTENSIONS,
  maxBytes = DOCUMENT_MAX_BYTES,
  multiple = true,
}: FileDropzoneProps) {
  const t = useKaslAdminT();
  const formatBytes = useFormatBytes();
  const baseId = useId();
  const helpId = `${baseId}-help`;
  const [items, setItems] = useState<readonly QueueItem<UploadedDocument>[]>([]);
  /** 화면이 미리 거부한 파일. 큐에 넣지 않는다 */
  const [refused, setRefused] = useState<readonly Row[]>([]);
  const refusedSeq = useRef(0);
  const { listRef, fallbackRef, focusNext } = useRemovedItemFocus<HTMLUListElement>();

  const formats = extensions.map((extension) => extension.toUpperCase()).join(', ');
  const limit = formatBytes(maxBytes);
  const documents = extensions.some((extension) => DOCUMENT_EXTENSIONS.includes(extension));

  const errorText = (code: UploadErrorCode): string => {
    switch (code) {
      case 'blocked':
        return t('kasl.upload.error.blocked');
      case 'scanUnavailable':
        return t('kasl.upload.error.scanUnavailable');
      case 'unscannable':
        return t('kasl.upload.error.unscannable');
      case 'macro':
        return t('kasl.upload.error.macro');
      case 'tooLarge':
      case 'overLimit':
        return t('kasl.upload.error.tooLarge', { limit });
      case 'unsupported':
      case 'interlaced':
      case 'tooTall':
        return t('kasl.dropzone.reject.extension', { formats });
      // 회원이 올리는 이미지의 총 용량 한도다. 관리자의 첨부에는 오지 않는다
      case 'quotaExceeded':
        return t('kasl.upload.error.quotaExceeded');
      case 'failed':
        return t('kasl.upload.error.failed');
    }
  };

  // 큐가 부르는 처리기는 항상 지금의 문구·콜백을 쓴다
  const handlers = useRef({ upload, onUploaded, errorText, t });
  useEffect(() => {
    handlers.current = { upload, onUploaded, errorText, t };
  });

  const queueRef = useRef<UploadQueue<UploadedDocument> | null>(null);
  const getQueue = (): UploadQueue<UploadedDocument> => {
    queueRef.current ??= new UploadQueue<UploadedDocument>({
      upload: (file, context) => handlers.current.upload(file, context),
      onChange: setItems,
      onEvent: (event) => {
        const { t } = handlers.current;
        if (event.type === 'start') {
          announce(
            t('kasl.dropzone.start', {
              total: event.total,
              position: event.position,
              name: event.item.file.name,
            }),
          );
        } else if (event.type === 'done') {
          handlers.current.onUploaded(event.result);
          // 올라간 파일의 줄이 사라진다: 그 [취소]에 초점이 있었으면 고르는 버튼으로 옮긴다
          const held = listRef.current?.contains(document.activeElement) === true;
          queueRef.current?.dismiss(event.item.id);
          if (held) focusNext();
        } else if (event.type === 'failed') {
          announce(
            t('kasl.dropzone.failed', {
              name: event.item.file.name,
              reason: handlers.current.errorText(event.error),
            }),
            'assertive',
          );
        } else {
          announce(
            event.failed === 0
              ? t('kasl.dropzone.idleAllDone', { done: event.done })
              : t('kasl.dropzone.idle', { done: event.done, failed: event.failed }),
          );
        }
      },
    });
    return queueRef.current;
  };

  useEffect(
    () => () => {
      queueRef.current?.cancelAll();
    },
    [],
  );

  const onFiles = (files: File[]) => {
    const accepted: File[] = [];
    const rows: Row[] = [];
    for (const file of files) {
      const problem = precheckDocument(file, extensions, maxBytes);
      if (problem === null) {
        accepted.push(file);
        continue;
      }
      const reason =
        problem === 'extension'
          ? t('kasl.dropzone.reject.extension', { formats })
          : problem === 'empty'
            ? t('kasl.dropzone.reject.empty')
            : t('kasl.upload.error.tooLarge', { limit });
      refusedSeq.current += 1;
      rows.push({ key: `r${refusedSeq.current}`, name: file.name, state: 'failed', reason });
    }
    if (rows.length > 0) {
      setRefused((current) => [...current, ...rows]);
      announce(
        rows
          .map((row) => t('kasl.dropzone.failed', { name: row.name, reason: row.reason ?? '' }))
          .join(' '),
        'assertive',
      );
    }
    getQueue().add(accepted);
  };

  const rows: Row[] = [
    ...refused,
    ...items.map((item): Row => ({
      key: `q${item.id}`,
      name: item.file.name,
      state: item.state,
      queueId: item.id,
      ...(item.error === undefined ? {} : { reason: errorText(item.error) }),
    })),
  ];

  return (
    <div role="group" aria-labelledby={`${baseId}-label`} className="flex flex-col gap-3">
      <div id={`${baseId}-label`} className={labelClass}>
        {label}
      </div>
      <div id={helpId} className="text-text-muted flex flex-col gap-1">
        <p>{t('kasl.dropzone.help.formats', { formats, limit })}</p>
        {documents && (
          <>
            <p>{t('kasl.dropzone.help.body')}</p>
            <p>{t('kasl.dropzone.help.metadata')}</p>
          </>
        )}
        {/* 압축 파일 등에도 개인정보가 들어 있을 수 있어 형식과 관계없이 표시한다 */}
        <p>{t('kasl.dropzone.help.personalData')}</p>
      </div>
      <FilePicker
        accept={extensions.map((extension) => `.${extension}`).join(',')}
        multiple={multiple}
        buttonLabel={t('kasl.dropzone.pick')}
        buttonRef={fallbackRef}
        describedBy={helpId}
        onFiles={(files) => {
          onFiles(multiple ? files : files.slice(0, 1));
        }}
      />
      {rows.length > 0 && (
        <ul
          ref={listRef}
          aria-label={t('kasl.dropzone.queueLabel', { label })}
          className="flex flex-col gap-2"
        >
          {rows.map((row, index) => {
            const active = row.state === 'waiting' || row.state === 'uploading';
            return (
              <li
                key={row.key}
                className="border-line rounded-card flex flex-wrap items-center gap-2 border p-2"
              >
                <span className="min-w-0 flex-1 break-all">{row.name}</span>
                <StatusBadge tone={STATE_TONE[row.state]}>{t(STATE_LABEL[row.state])}</StatusBadge>
                <IconButton
                  size="sm"
                  className="text-text"
                  label={
                    active
                      ? t('kasl.dropzone.cancel', { name: row.name })
                      : t('kasl.dropzone.dismiss', { name: row.name })
                  }
                  onClick={() => {
                    if (row.queueId === undefined) {
                      setRefused((current) => current.filter((item) => item.key !== row.key));
                      focusNext(index);
                    } else if (active) {
                      queueRef.current?.cancel(row.queueId);
                    } else {
                      queueRef.current?.dismiss(row.queueId);
                      focusNext(index);
                    }
                  }}
                >
                  <CloseIcon />
                </IconButton>
                {row.reason !== undefined && (
                  <div className="w-full">
                    <ErrorText>{row.reason}</ErrorText>
                  </div>
                )}
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
