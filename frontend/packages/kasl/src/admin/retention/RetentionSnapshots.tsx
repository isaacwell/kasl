import { useKaslAdminT } from '../messages/index.ts';
import { HelpParagraph } from '../../ui/form.tsx';
import { useQuery } from '@tanstack/react-query';
import { type RefObject, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { apiKey } from '../../api/query.ts';
import type {
  RetentionHoldView,
  RetentionSnapshotContent,
  RetentionSnapshotFileContent,
  RetentionSnapshotView,
} from '../../api/types.ts';
import {
  focusByCode,
  useRemovedRowFocus,
  useFocusAfterRender,
} from '../../headless/a11y/focus.tsx';
import { formatBytes, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ReasonDialog } from '../AdminDialog.tsx';
import { Button } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { useManageAction } from '../manage/actions.ts';
import { REAUTH_QUERY } from '../manage/manage-api.ts';
import { Notice } from '../Notice.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { PersonalDataDownloadCare } from '../PersonalDataNotice.tsx';
import { saveBlob } from '../review/review-api.ts';
import { useLawBasis } from '../legal-basis.ts';
import { retentionSnapshotsUrl, useRetentionApi } from './retention-api.ts';

const ACCESS_LOG_TYPE = 'access-log';

/** Base64로 받은 파일을 Blob으로 */
function base64Blob(content: string, type: string): Blob {
  const binary = atob(content);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index++) bytes[index] = binary.charCodeAt(index);
  return new Blob([bytes], { type });
}

/** 이 보류가 사본을 뜨는지: 근거가 영장·법원 명령이나 법령상 보존 의무이고 접속 로그 보전이 아니다 */
export function holdKeepsSnapshots(hold: RetentionHoldView): boolean {
  return hold.basis !== 'OTHER' && hold.targetType !== ACCESS_LOG_TYPE;
}

/** 보관한 칸의 시각 글자(ISO 8601)인지 */
const INSTANT = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:?\d{2})$/;

/** 저장된 기록(JSON 객체·배열)이면 줄을 나눈 글, 아니면 null */
function recordText(value: string): string | null {
  if (!/^\s*[[{]/.test(value)) return null;
  try {
    return JSON.stringify(JSON.parse(value), null, 2);
  } catch {
    return null;
  }
}

/**
 * 보관한 칸 하나의 값. 보관한 글자는 증거라 바꾸지 않고 보일 때만 풀어 쓴다: 시각은 다른 화면과 같은 형식으로, 기록 전체(JSON)는 무엇인지 알리는
 * 글과 함께 줄을 나눠 보인다
 */
function SnapshotValue({ value }: { value: string }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  if (INSTANT.test(value)) return <>{formatDateTime(value, locale)}</>;
  const record = recordText(value);
  if (record === null) return <>{value}</>;
  return (
    <>
      <span className="text-text-muted block">{t('kasl.retention.snapshot.record.help')}</span>
      <code className="mt-1 block text-sm break-all">{record}</code>
    </>
  );
}

type Opened = {
  snapshot: RetentionSnapshotView;
  content: RetentionSnapshotContent;
  reason: string;
};

/**
 * 보류 상세의 "보관한 사본". 근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 등록하는 순간 대상의
 * 그때 내용을 따로 보관했다. 목록에는 내용이 없고 하나씩 연다(열 때마다 감사 로그와 개인정보 열람 기록). 불법촬영물 등 신고로
 * 열람을 제한한 사본은 사유를 적어야 열리고 그림은 먼저 흐리게 보인다. 수사기관 제출용 내보내기는 사유를 받고
 * 칸·파일·목록(SHA-256)을 ZIP 하나로 준다.
 */
export function RetentionSnapshotsPart({ hold }: { hold: RetentionHoldView }) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useRetentionApi();
  const snapshots = useQuery({
    queryKey: apiKey(retentionSnapshotsUrl(hold.id)),
    queryFn: ({ signal }) => api.snapshots(hold.id, signal),
    ...REAUTH_QUERY,
  });
  const [asking, setAsking] = useState<RetentionSnapshotView | null>(null);
  const [opened, setOpened] = useState<Opened | null>(null);
  const [exporting, setExporting] = useState(false);
  const { busy, run } = useManageAction();
  const openedHeading = useRef<HTMLHeadingElement>(null);
  // 연 사본을 닫으면 누른 [닫기]가 함께 사라진다
  const [headingRef, focusHeading] = useRemovedRowFocus<HTMLHeadingElement>();
  const name = (snapshot: RetentionSnapshotView) =>
    t('kasl.retention.target', { typeName: snapshot.targetTypeLabel, id: snapshot.targetId });

  useLayoutEffect(() => {
    // 연 내용으로 초점을 옮겨 화면 읽기 프로그램이 이어서 읽게 한다
    if (opened !== null && openedHeading.current !== null) focusByCode(openedHeading.current);
  }, [opened]);

  const open = (snapshot: RetentionSnapshotView, reason: string) => {
    run(async () => {
      const content = await api.openSnapshot(hold.id, snapshot.id, reason);
      setAsking(null);
      setOpened({ snapshot, content, reason });
      return null;
    });
  };

  const exportAll = (reason: string) => {
    run(async () => {
      const file = await api.exportSnapshots(hold.id, reason);
      const fileName = file.filename ?? `hold-${hold.id}-snapshots.zip`;
      saveBlob(file.blob, fileName);
      setExporting(false);
      return t('kasl.retention.snapshot.export.done', { name: fileName });
    });
  };

  const list = snapshots.data ?? [];
  const restrictedAny = list.some((snapshot) => snapshot.restricted);

  return (
    <section
      aria-labelledby="kasl-retention-snapshots"
      className="mb-6"
      data-kasl-retention-snapshots=""
    >
      <h2 ref={headingRef} id="kasl-retention-snapshots" className="mb-2 text-xl font-bold">
        {t('kasl.retention.snapshot.title')}
      </h2>
      <HelpParagraph
        className="text-text-muted mb-3"
        subject={t('kasl.retention.snapshot.title')}
        moreHelp={t('kasl.retention.snapshot.help.more')}
      >
        {t('kasl.retention.snapshot.help', { at: formatDateTime(hold.createdAt, locale) })}
      </HelpParagraph>
      {snapshots.isPending ? (
        <LoadingState />
      ) : snapshots.isError ? (
        <ErrorState
          description={t('kasl.retention.snapshot.loadFailed')}
          onRetry={() => void snapshots.refetch()}
        />
      ) : list.length === 0 ? (
        <p data-kasl-retention-snapshots-empty="">
          {t(hold.active ? 'kasl.retention.snapshot.empty' : 'kasl.retention.snapshot.destroyed')}
        </p>
      ) : (
        <>
          {restrictedAny && (
            <div className="mb-3">
              <Notice tone="warning" title={t('kasl.retention.snapshot.restricted.title')}>
                <HelpParagraph
                  subject={t('kasl.retention.snapshot.restricted.title.short')}
                  basis={lawBasis(
                    'sexualCrimesAct',
                    t('kasl.retention.snapshot.restricted.basis.article'),
                    t('kasl.retention.snapshot.restricted.basis.summary'),
                  )}
                >
                  {t('kasl.retention.snapshot.restricted')}
                </HelpParagraph>
              </Notice>
            </div>
          )}
          <DataTable
            caption={t('kasl.retention.snapshot.caption')}
            summary={t('kasl.retention.snapshot.summary', { count: list.length })}
            empty={t('kasl.retention.snapshot.empty')}
            columns={[
              {
                id: 'target',
                header: t('kasl.retention.column.target'),
                rowHeader: true,
                cell: (snapshot) => name(snapshot),
              },
              {
                id: 'via',
                header: t('kasl.retention.snapshot.column.via'),
                cell: (snapshot) => t(`kasl.retention.snapshot.via.${snapshot.via}`),
              },
              {
                id: 'capturedAt',
                nowrap: true,
                header: t('kasl.retention.snapshot.column.capturedAt'),
                cell: (snapshot) => formatDateTime(snapshot.capturedAt, locale),
              },
              {
                id: 'size',
                header: t('kasl.retention.snapshot.column.size'),
                cell: (snapshot) =>
                  t('kasl.retention.snapshot.size', {
                    fields: snapshot.fieldCount,
                    files: snapshot.fileCount,
                    bytes: formatBytes(snapshot.fileBytes, locale),
                  }),
              },
              {
                id: 'access',
                header: t('kasl.retention.snapshot.column.access'),
                // 색이 아니라 글로 구분한다 (1.4.1)
                cell: (snapshot) => (
                  <span
                    data-kasl-retention-snapshot-restricted={snapshot.restricted ? '' : undefined}
                  >
                    {t(
                      snapshot.restricted
                        ? 'kasl.retention.snapshot.access.restricted'
                        : 'kasl.retention.snapshot.access.normal',
                    )}
                  </span>
                ),
              },
              {
                id: 'open',
                header: t('kasl.retention.snapshot.column.open'),
                cell: (snapshot) => (
                  <Button
                    aria-disabled={busy ? true : undefined}
                    aria-label={t('kasl.retention.snapshot.open.named', { target: name(snapshot) })}
                    onClick={() => {
                      if (busy) return;
                      if (snapshot.restricted) setAsking(snapshot);
                      else open(snapshot, '');
                    }}
                  >
                    {t('kasl.retention.snapshot.open')}
                  </Button>
                ),
              },
            ]}
            rows={list}
            getRowId={(snapshot) => String(snapshot.id)}
            getRowName={name}
          />
          {opened !== null && (
            <OpenedSnapshot
              hold={hold}
              opened={opened}
              headingRef={openedHeading}
              title={t('kasl.retention.snapshot.opened.title', { target: name(opened.snapshot) })}
              onClose={() => {
                setOpened(null);
                focusHeading();
              }}
            />
          )}
          <div className="mt-4 flex flex-col gap-2" data-kasl-retention-snapshot-export="">
            <h3 className="font-bold">{t('kasl.retention.snapshot.export.title')}</h3>
            <p>{t('kasl.retention.snapshot.export.description')}</p>
            <div>
              <Button
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  if (busy) return;
                  setExporting(true);
                }}
              >
                {t('kasl.retention.snapshot.export.download')}
              </Button>
            </div>
          </div>
        </>
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      <ReasonDialog
        open={asking !== null}
        title={t('kasl.retention.snapshot.open')}
        description={t('kasl.retention.snapshot.reason')}
        confirmLabel={t('kasl.retention.snapshot.open')}
        reasonExample={t('kasl.reason.example.snapshotOpen')}
        busy={busy}
        onCancel={() => {
          setAsking(null);
        }}
        onConfirm={(reason) => {
          if (asking !== null) open(asking, reason);
        }}
      />
      <ReasonDialog
        open={exporting}
        title={t('kasl.retention.snapshot.export.download')}
        description={
          <>
            {t('kasl.retention.snapshot.export.reason')}
            <PersonalDataDownloadCare />
          </>
        }
        confirmLabel={t('kasl.retention.snapshot.export.download')}
        reasonExample={t('kasl.reason.example.snapshotExport')}
        busy={busy}
        onCancel={() => {
          setExporting(false);
        }}
        onConfirm={exportAll}
      />
    </section>
  );
}

/** 연 사본: 칸과 파일. 열람 제한 사본의 파일은 사본을 연 사유로 열고 그림은 먼저 흐리게 보인다 */
function OpenedSnapshot({
  hold,
  opened,
  headingRef,
  title,
  onClose,
}: {
  hold: RetentionHoldView;
  opened: Opened;
  headingRef: RefObject<HTMLHeadingElement | null>;
  title: string;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useRetentionApi();
  const { busy, run } = useManageAction();
  const fileHeading = useRef<HTMLParagraphElement>(null);
  const [file, setFile] = useState<{
    content: RetentionSnapshotFileContent;
    revealed: boolean;
  } | null>(null);
  const focusAfterRender = useFocusAfterRender();
  const { content, snapshot, reason } = opened;
  return (
    <section
      aria-labelledby="kasl-retention-snapshot-opened"
      className="border-line mt-4 flex flex-col gap-3 rounded border p-3"
      data-kasl-retention-snapshot-opened=""
    >
      <h3 id="kasl-retention-snapshot-opened" ref={headingRef} tabIndex={-1} className="font-bold">
        {title}
      </h3>
      <p className="text-text-muted">
        {t('kasl.retention.snapshot.opened.help', {
          at: formatDateTime(snapshot.capturedAt, locale),
        })}
      </p>
      <dl className="flex flex-col gap-2">
        {content.fields.map((field, index) => (
          <div key={`${field.label}-${String(index)}`}>
            <dt className="font-bold">{field.label}</dt>
            <dd className="break-words whitespace-pre-wrap">
              <SnapshotValue value={field.value} />
            </dd>
          </div>
        ))}
      </dl>
      {content.files.length > 0 && (
        <ul className="flex flex-col gap-2" aria-label={t('kasl.retention.snapshot.files')}>
          {content.files.map((each) => (
            <li key={each.id} className="flex flex-col gap-1">
              <span className="font-bold">{each.name}</span>
              <span className="text-text-muted">
                {formatBytes(each.sizeBytes, locale)} · SHA-256{' '}
                <span className="break-all">{each.sha256}</span>
              </span>
              <div>
                <Button
                  aria-disabled={busy ? true : undefined}
                  aria-label={t('kasl.retention.snapshot.file.open.named', { name: each.name })}
                  onClick={() => {
                    run(async () => {
                      const loaded = await api.openSnapshotFile(
                        hold.id,
                        snapshot.id,
                        each.id,
                        reason,
                      );
                      setFile({ content: loaded, revealed: !loaded.blurFirst });
                      return null;
                    });
                  }}
                >
                  {t('kasl.retention.snapshot.file.open')}
                </Button>
              </div>
            </li>
          ))}
        </ul>
      )}
      {file !== null && (
        <FileViewer
          file={file.content}
          headingRef={fileHeading}
          revealed={file.revealed}
          onReveal={() => {
            setFile({ ...file, revealed: true });
            focusAfterRender(fileHeading);
          }}
          onClose={() => {
            setFile(null);
            focusAfterRender(headingRef);
          }}
        />
      )}
      <div>
        <Button onClick={onClose}>{t('kasl.retention.snapshot.opened.close')}</Button>
      </div>
    </section>
  );
}

/** 풀어 낸 파일. 그림은 화면에 그리고(먼저 흐리게면 한 번 더 눌러야 원본), 그 밖의 파일은 내려받는다 */
function FileViewer({
  file,
  headingRef,
  revealed,
  onReveal,
  onClose,
}: {
  file: RetentionSnapshotFileContent;
  /** 파일 이름. [원본 보기]를 누르면 그 버튼이 사라져 초점을 여기로 옮긴다 */
  headingRef: RefObject<HTMLParagraphElement | null>;
  revealed: boolean;
  onReveal: () => void;
  onClose: () => void;
}) {
  const t = useKaslAdminT();
  return (
    <div
      className="border-line flex flex-col gap-2 rounded border p-3"
      data-kasl-retention-snapshot-file=""
    >
      <p ref={headingRef} tabIndex={-1} className="font-bold">
        {file.name}
      </p>
      {file.contentType.startsWith('image/') ? (
        <SnapshotImage key={file.id} file={file} revealed={revealed} onReveal={onReveal} />
      ) : (
        <FileDownload file={file} message={t('kasl.retention.snapshot.file.notImage')} />
      )}
      <div>
        <Button onClick={onClose}>{t('kasl.retention.snapshot.file.close')}</Button>
      </div>
    </div>
  );
}

function FileDownload({ file, message }: { file: RetentionSnapshotFileContent; message: string }) {
  const t = useKaslAdminT();
  return (
    <>
      <p>{message}</p>
      <div>
        <Button
          onClick={() => {
            saveBlob(base64Blob(file.content, file.contentType), file.name);
          }}
        >
          {t('kasl.retention.snapshot.file.save')}
        </Button>
      </div>
    </>
  );
}

/**
 * 사본의 그림을 캔버스에 그린다. CSP의 img-src를 넓히지 않으려고 data:·blob: 주소를 쓰지 않고 받은 내용을 바로
 * 디코딩한다(createImageBitmap은 주소를 불러오지 않는다). 흐림은 화면의 CSS 필터다. 그리지 못하는 형식이면
 * 안내와 내려받기로 바꾼다
 */
function SnapshotImage({
  file,
  revealed,
  onReveal,
}: {
  file: RetentionSnapshotFileContent;
  revealed: boolean;
  onReveal: () => void;
}) {
  const t = useKaslAdminT();
  const canvas = useRef<HTMLCanvasElement>(null);
  const [state, setState] = useState<'drawing' | 'drawn' | 'failed'>('drawing');
  useEffect(() => {
    let cancelled = false;
    const draw = async () => {
      const bitmap = await createImageBitmap(base64Blob(file.content, file.contentType));
      try {
        const target = canvas.current;
        if (cancelled || target === null) return;
        const context = target.getContext('2d');
        if (context === null) throw new Error('2d context unavailable');
        target.width = bitmap.width;
        target.height = bitmap.height;
        context.drawImage(bitmap, 0, 0);
        setState('drawn');
      } finally {
        bitmap.close();
      }
    };
    draw().catch(() => {
      if (!cancelled) setState('failed');
    });
    return () => {
      cancelled = true;
    };
  }, [file]);
  if (state === 'failed') {
    return <FileDownload file={file} message={t('kasl.retention.snapshot.file.drawFailed')} />;
  }
  return (
    <>
      {/* 캔버스에는 img 역할을 줄 수 없어(jsx-a11y) 감싼 상자가 그림의 이름을 갖는다. 흐림이 밖으로 번지지 않게 자른다 */}
      <div
        role="img"
        aria-label={t('kasl.retention.snapshot.file.imageAlt', { name: file.name })}
        className="w-fit max-w-full overflow-hidden"
        data-blurred={revealed ? undefined : 'true'}
        data-drawn={state === 'drawn' ? 'true' : undefined}
      >
        <canvas
          ref={canvas}
          className={revealed ? 'block h-auto max-w-full' : 'block h-auto max-w-full blur-2xl'}
        />
      </div>
      {!revealed && (
        <div>
          <p className="mb-2">{t('kasl.retention.snapshot.file.blurred')}</p>
          <Button onClick={onReveal}>{t('kasl.retention.snapshot.file.reveal')}</Button>
        </div>
      )}
    </>
  );
}
