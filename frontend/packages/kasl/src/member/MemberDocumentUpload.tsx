import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useId, useRef, useState } from 'react';
import type { ApiClient } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import { UploadError } from '../editor/upload/types.ts';
import { uploadErrorFromApi } from '../editor/upload/upload-error.ts';
import { useRemovedItemFocus } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { formatBytes } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { Notice } from '../ui/Alert.tsx';
import { Button } from '../ui/Button.tsx';
import { FieldError, helpClass, labelClass } from '../ui/form.tsx';
import { createMemberApi, memberUploadUsageUrl } from './api.ts';
import { useMemberT } from './messages/index.ts';
import { describeFailure } from './parts.tsx';

/** 첨부한 문서 하나 */
export interface MemberDocument {
  /** 파일 id. 글을 저장할 때 보낸다 */
  fileId: string;
  name: string;
  sizeBytes: number;
}

export interface MemberDocumentUploadProps {
  /** 입력란의 이름(예: "첨부 문서") */
  label: string;
  value: readonly MemberDocument[];
  onChange: (value: MemberDocument[]) => void;
  /** 용량을 집계할 단체(예: `club:12`). 주지 않으면 회원 본인의 용량이다. 백엔드의 `MemberUploadQuotas`가 허용해야 한다 */
  scope?: string | undefined;
  /** 첨부할 수 있는 개수. 기본 10. 서버의 검증과 같은 값을 준다 */
  max?: number;
  /** 저장한 뒤 서버가 이 입력란에 준 오류 */
  error?: string | undefined;
  client?: ApiClient;
}

/**
 * 회원의 글에 문서를 첨부하는 입력란: 받는 형식·크기·남은 용량의 안내, 업로드, 목록에서 제외. 값은 화면이 갖고, 저장할 때 `fileId`를 보낸다.
 *
 * ```tsx
 * const [documents, setDocuments] = useState<MemberDocument[]>([]);
 * <MemberDocumentUpload label="첨부 문서" value={documents} onChange={setDocuments} />
 * // 저장할 때: { fileIds: documents.map((document) => document.fileId) }
 * ```
 *
 * 형식과 크기는 화면에서도 미리 확인하지만 안내일 뿐이고 서버가 다시 판단한다. 문서의 내용에 개인정보가 있는지는 서버도 확인하지 않는다.
 */
export function MemberDocumentUpload({
  label,
  value,
  onChange,
  scope,
  max = 10,
  error,
  client,
}: MemberDocumentUploadProps) {
  const t = useMemberT();
  const locale = useLocale();
  const id = useId();
  const [api] = useState(() => createMemberApi(client));
  const queries = useQueryClient();
  const usageKey = apiKey(memberUploadUsageUrl(scope));
  const usage = useQuery({
    queryKey: usageKey,
    queryFn: () => api.uploadUsage(scope),
    retry: false,
  });
  const input = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState<{ name: string; abort: AbortController } | null>(null);
  const running = useRef<AbortController | null>(null);
  const [problem, setProblem] = useState<string | undefined>();
  const { listRef, fallbackRef, focusNext } = useRemovedItemFocus<HTMLUListElement>();
  // 업로드가 끝났을 때의 목록에 더한다: 그 사이 다른 문서를 제외했을 수 있다
  const latest = useRef({ value, onChange });
  useEffect(() => {
    latest.current = { value, onChange };
  });
  useEffect(
    () => () => {
      running.current?.abort();
    },
    [],
  );

  const limits = usage.data?.documents ?? null;
  const formats = (limits?.types ?? []).map((type) => type.toUpperCase()).join(', ');
  const limit = formatBytes(limits?.maxFileBytes ?? 0, locale);
  const full = value.length >= max;

  const fail = (text: string) => {
    setProblem(text);
    announce(text, 'assertive');
  };

  const failureText = (cause: unknown, name: string): string => {
    const reason = uploadErrorFromApi(cause, 'document');
    if (!(reason instanceof UploadError)) return describeFailure(cause, t);
    switch (reason.code) {
      case 'unsupported':
        return t('kasl.member.document.error.unsupported', { name, formats });
      case 'tooLarge':
      case 'overLimit':
        return t('kasl.member.document.error.tooLarge', { name, limit });
      case 'blocked':
        return t('kasl.member.document.error.blocked', { name });
      case 'scanUnavailable':
        return t('kasl.member.document.error.scanUnavailable', { name });
      case 'unscannable':
        return t('kasl.member.document.error.unscannable', { name });
      case 'macro':
        return t('kasl.member.document.error.macro', { name });
      case 'quotaExceeded':
        return t('kasl.member.document.error.quota', { name });
      default:
        return describeFailure(cause, t);
    }
  };

  const upload = async (file: File) => {
    if (limits === null || running.current !== null) return;
    const { name } = file;
    const extension = /\.([^./\\]+)$/.exec(name)?.[1]?.toLowerCase() ?? '';
    if (!limits.types.includes(extension)) {
      fail(t('kasl.member.document.error.unsupported', { name, formats }));
      return;
    }
    if (file.size === 0) {
      fail(t('kasl.member.document.error.empty', { name }));
      return;
    }
    if (file.size > limits.maxFileBytes) {
      fail(t('kasl.member.document.error.tooLarge', { name, limit }));
      return;
    }
    const abort = new AbortController();
    running.current = abort;
    setProblem(undefined);
    setUploading({ name, abort });
    announce(t('kasl.member.document.uploading', { name }));
    try {
      const stored = await api.uploadDocument(file, scope, abort.signal);
      if (abort.signal.aborted) return;
      latest.current.onChange([
        ...latest.current.value,
        { fileId: stored.fileId, name: stored.name, sizeBytes: stored.sizeBytes },
      ]);
      announce(t('kasl.member.document.uploaded', { name: stored.name }));
    } catch (cause) {
      if (!abort.signal.aborted) fail(failureText(cause, name));
    } finally {
      if (running.current === abort) {
        running.current = null;
        setUploading(null);
      }
      void queries.invalidateQueries({ queryKey: usageKey });
    }
  };

  const cancel = () => {
    uploading?.abort.abort();
    running.current = null;
    setUploading(null);
    announce(t('kasl.member.document.cancelled'));
    fallbackRef.current?.focus();
  };

  const remove = (document: MemberDocument, index: number) => {
    onChange(value.filter((each) => each.fileId !== document.fileId));
    announce(t('kasl.member.document.removed', { name: document.name }));
    focusNext(index);
  };

  const shownError = problem ?? error;
  const helpId = `${id}-help`;
  const errorId = `${id}-error`;
  return (
    <div role="group" aria-labelledby={`${id}-label`} className="flex flex-col gap-2">
      <p id={`${id}-label`} className={labelClass}>
        {label}
      </p>
      {usage.data === undefined && !usage.isError ? (
        <p role="status">{t('kasl.member.document.loading')}</p>
      ) : usage.data === undefined ? (
        <Notice
          tone="danger"
          title={t('kasl.member.document.loadFailed')}
          actions={
            <Button onClick={() => void usage.refetch()}>{t('kasl.member.document.reload')}</Button>
          }
        >
          {describeFailure(usage.error, t)}
        </Notice>
      ) : limits === null ? (
        <p className={helpClass}>{t('kasl.member.document.disabled')}</p>
      ) : (
        <>
          <div id={helpId} className={`${helpClass} flex flex-col gap-1`}>
            <p>{t('kasl.member.document.help', { formats, limit })}</p>
            <p>
              {t('kasl.member.document.remaining', {
                remaining: formatBytes(
                  Math.max(0, usage.data.quotaBytes - usage.data.usedBytes),
                  locale,
                ),
                quota: formatBytes(usage.data.quotaBytes, locale),
              })}
            </p>
            <p>{t('kasl.member.document.personalData')}</p>
            <p>{t('kasl.member.document.metadata')}</p>
            <p>{t('kasl.member.document.accessible')}</p>
          </div>
          <input
            ref={input}
            type="file"
            hidden
            tabIndex={-1}
            accept={limits.types.map((type) => `.${type}`).join(',')}
            aria-label={t('kasl.member.document.choose', { label })}
            onChange={(event) => {
              const file = event.target.files?.[0];
              // 같은 파일을 다시 선택해도 change가 발생하게 비운다
              event.target.value = '';
              if (file !== undefined) void upload(file);
            }}
          />
          <div className="flex flex-wrap items-center gap-3">
            <Button
              ref={fallbackRef}
              aria-disabled={uploading !== null || full ? true : undefined}
              aria-describedby={shownError === undefined ? helpId : `${errorId} ${helpId}`}
              onClick={() => {
                if (uploading === null && !full) input.current?.click();
              }}
            >
              {t('kasl.member.document.choose', { label })}
            </Button>
            {uploading !== null && (
              <>
                <span>{t('kasl.member.document.uploading', { name: uploading.name })}</span>
                <Button onClick={cancel}>{t('kasl.member.document.cancel')}</Button>
              </>
            )}
          </div>
          {full && <p>{t('kasl.member.document.full', { max })}</p>}
        </>
      )}
      {shownError !== undefined && <FieldError id={errorId}>{shownError}</FieldError>}
      {value.length > 0 && (
        <ul
          ref={listRef}
          aria-label={t('kasl.member.document.list', { label })}
          className="flex flex-col gap-2"
        >
          {value.map((document, index) => (
            <li key={document.fileId} className="flex flex-wrap items-center gap-3">
              <span className="min-w-0 break-words">
                {document.name} ({formatBytes(document.sizeBytes, locale)})
              </span>
              <Button
                size="sm"
                onClick={() => {
                  remove(document, index);
                }}
              >
                {t('kasl.member.document.remove', { name: document.name })}
              </Button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
