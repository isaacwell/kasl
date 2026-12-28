import { useEffect, useMemo, useRef, useState } from 'react';
import {
  Button,
  type EditorDocument,
  type EditorImageSource,
  type EditorImageCopyResult,
  type EditorServices,
  type EditorSnapshot,
  RichTextEditor,
  type RichTextEditorHandle,
  TextField,
  UploadError,
  type UploadedImage,
} from '../src/admin/index.ts';
import { checkAllowlist } from '../src/editor/allowlist.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';

/*
 * 본문 에디터의 견본 화면(개발 전용). 서버가 없으므로 가짜 함수를 연결한다.
 * - `?ttl=3000`: 이미지 주소가 3초마다 만료되어 다시 받는 것을 본다(이미지 안의 t숫자가 바뀐다).
 * - `?empty`: 빈 본문으로 시작한다.
 * - `?no-images`: 이미지를 받지 않는 본문(`images={false}`)으로 연다.
 * - `?no-videos`: 동영상을 받지 않는 본문(`videos={false}`)으로 연다.
 * 화면 낭독기 점검(`docs/editor-manual-check.md`)과 E2E가 이 화면을 쓴다.
 */

interface FakeFile {
  id: string;
  name: string;
  width: number;
  height: number;
}

const FILES: FakeFile[] = [
  { id: 'f_101', name: 'poster-2026.png', width: 640, height: 360 },
  { id: 'f_102', name: 'IMG_0042.jpg', width: 480, height: 320 },
];

const params = new URLSearchParams(window.location.search);
const SIGNED_TTL = Number(params.get('ttl') ?? 600_000);

/** 발급한 주소의 기록. 만료 전에 다시 받는지 E2E가 본다 */
const issued: { fileId: string; token: string; at: number }[] = [];
let tokenSequence = 0;
let uploadSequence = 200;

/**
 * 가짜 서버가 사본을 만들어 주는 다른 글의 이미지. 공개 화면 주소(media)에서 읽은 id와 이 에디터의 조각에 실린 id를 흉내 낸다.
 * 여기 없는 id는 진짜 서버처럼 사유 없이 거부한다(없는 파일과 같은 응답)
 */
const OTHER_POSTS: Record<string, { name: string; alt: string }> = {
  f_301: { name: 'other-post.png', alt: '' },
  '0b9f4c1e-7d2a-4e8b-9c3f-5a6d7e8f9012': { name: 'notice.png', alt: '' },
};

async function wait(ms: number): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, ms));
}

const fakeServices: EditorServices = {
  getImageSource: async (fileId): Promise<EditorImageSource> => {
    await wait(30);
    const file = FILES.find((item) => item.id === fileId);
    if (file === undefined) throw new Error(`파일을 찾을 수 없습니다: ${fileId}`);
    tokenSequence += 1;
    const token = `t${tokenSequence}`;
    issued.push({ fileId, token, at: Date.now() });
    const svg =
      `<svg xmlns="http://www.w3.org/2000/svg" width="${file.width}" height="${file.height}">` +
      `<rect width="100%" height="100%" fill="gray"/>` +
      `<text x="16" y="32" font-size="20">${file.name} ${token}</text></svg>`;
    return {
      url: `data:image/svg+xml;utf8,${encodeURIComponent(svg)}`,
      expiresAt: Date.now() + SIGNED_TTL,
      name: file.name,
      width: file.width,
      height: file.height,
    };
  },
  uploadImage: async (file, context): Promise<UploadedImage> => {
    context.onProgress?.(0.3);
    await wait(60);
    // 가짜 서버의 거부: 파일 이름으로 흉내 낸다
    if (file.name.includes('virus')) throw new UploadError('blocked');
    context.onProgress?.(1);
    uploadSequence += 1;
    const uploaded: FakeFile = {
      id: `f_${uploadSequence}`,
      name: file.name === '' ? 'clipboard.png' : file.name,
      width: 640,
      height: 360,
    };
    FILES.push(uploaded);
    return {
      fileId: uploaded.id,
      name: uploaded.name,
      width: uploaded.width,
      height: uploaded.height,
      sizeBytes: file.size,
    };
  },
  copyImages: async (items): Promise<EditorImageCopyResult[]> => {
    await wait(60);
    return items.map((item) => {
      const source = OTHER_POSTS[item.fileId];
      if (source === undefined) return { sourceFileId: item.fileId, copy: null };
      uploadSequence += 1;
      const copied: FakeFile = {
        id: `f_${uploadSequence}`,
        name: source.name,
        width: 640,
        height: 360,
      };
      FILES.push(copied);
      const alt = item.alt?.trim() ?? '';
      return {
        sourceFileId: item.fileId,
        copy: {
          fileId: copied.id,
          name: copied.name,
          altState: alt === '' ? null : 'DESCRIBED',
          alt: alt.slice(0, 500),
          longDescription: '',
        },
      };
    });
  },
  listVideoProviders: () =>
    Promise.resolve([
      {
        id: 'youtube',
        label: 'YouTube',
        urlPatterns: [
          String.raw`^https?://(?:www\.)?youtube\.com/watch\?(?:.*&)?v=([A-Za-z0-9_-]{6,64})`,
          String.raw`^https?://youtu\.be/([A-Za-z0-9_-]{6,64})`,
        ],
      },
      { id: 'vimeo', label: 'Vimeo', urlPatterns: [String.raw`^https?://vimeo\.com/(\d{6,64})`] },
    ]),
};

const INITIAL: EditorDocument = params.has('empty')
  ? { html: '', images: [] }
  : {
      html:
        '<h2>2026년 사업 안내</h2>' +
        '<p>본문을 여기에 씁니다. <strong>굵은 글자</strong>와 <em>기울인 글자</em>.</p>',
      images: [],
    };

interface Saved {
  snapshot: EditorSnapshot;
  violations: string[];
}

declare global {
  interface Window {
    /** E2E와 사람이 콘솔에서 쓰는 창구 (견본 화면에만 있다) */
    __kasl?: {
      handle: RichTextEditorHandle | null;
      checkAllowlist: typeof checkAllowlist;
      issued: typeof issued;
      load: (document: EditorDocument) => void;
    };
  }
}

export function EditorGuide() {
  const handleRef = useRef<RichTextEditorHandle>(null);
  const [title, setTitle] = useState('검증용 글');
  const [document, setDocument] = useState<{ key: number; value: EditorDocument }>({
    key: 0,
    value: INITIAL,
  });
  const [saved, setSaved] = useState<Saved | null>(null);
  const [saveError, setSaveError] = useState('');
  const [changes, setChanges] = useState(0);

  const api = useMemo(
    () => ({
      get handle() {
        return handleRef.current;
      },
      checkAllowlist,
      issued,
      load: (value: EditorDocument) => {
        setDocument((current) => ({ key: current.key + 1, value }));
      },
    }),
    [],
  );
  useEffect(() => {
    window.__kasl = api;
    return () => {
      delete window.__kasl;
    };
  }, [api]);

  const save = () => {
    const snapshot = handleRef.current?.getSnapshot();
    if (snapshot === undefined) return;
    if (!snapshot.canSave) {
      const errors = snapshot.issues.filter((issue) => issue.level === 'error');
      setSaved(null);
      setSaveError(
        `저장할 수 없습니다. 고쳐야 할 항목 ${errors.length}건: ${errors
          .map((issue) => issue.message)
          .join(' / ')}`,
      );
      return;
    }
    setSaveError('');
    setSaved({ snapshot, violations: checkAllowlist(snapshot.html) });
  };

  return (
    <>
      <PageHeading className="mb-6 text-2xl font-bold">본문 에디터</PageHeading>
      <div className="flex max-w-4xl flex-col gap-6">
        <TextField label="제목" autoComplete="off" value={title} onChange={setTitle} />

        <RichTextEditor
          key={document.key}
          label="본문"
          initialValue={document.value}
          services={fakeServices}
          handleRef={handleRef}
          images={!params.has('no-images')}
          videos={!params.has('no-videos')}
          onChange={() => {
            setChanges((count) => count + 1);
          }}
        />

        <div className="flex flex-wrap items-center gap-3">
          <Button variant="primary" onClick={save}>
            저장본 만들기
          </Button>
          <Button
            onClick={() => {
              if (saved !== null) api.load(saved.snapshot);
            }}
            aria-disabled={saved === null ? true : undefined}
          >
            저장본을 다시 불러오기
          </Button>
          <span className="text-text-muted" data-testid="changes">
            바뀐 횟수 {changes}
          </span>
        </div>
        <p role="alert" className="text-danger font-medium" data-testid="save-error">
          {saveError}
        </p>

        {saved !== null && (
          <section aria-labelledby="saved-heading" className="flex flex-col gap-2">
            <h2 id="saved-heading" className="text-xl font-bold">
              저장본
            </h2>
            <p data-testid="allowlist">
              허용 목록 검사:{' '}
              {saved.violations.length === 0
                ? '통과'
                : `위반 ${saved.violations.length}건 — ${saved.violations.join(', ')}`}
            </p>
            {saved.snapshot.hasRequestedImages && (
              <p>설명 요청 이미지가 있어 공개할 수 없습니다.</p>
            )}
            <h3 className="font-bold">HTML</h3>
            <pre
              data-testid="saved-html"
              className="border-line border p-2 break-all whitespace-pre-wrap"
            >
              {saved.snapshot.html}
            </pre>
            <h3 className="font-bold">이미지 설명 목록 (HTML과 따로 전송)</h3>
            <pre
              data-testid="saved-images"
              className="border-line border p-2 break-all whitespace-pre-wrap"
            >
              {JSON.stringify(saved.snapshot.images, null, 2)}
            </pre>
          </section>
        )}
      </div>
    </>
  );
}
