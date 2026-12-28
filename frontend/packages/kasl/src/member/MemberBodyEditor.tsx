import { useMemo } from 'react';
import type { ReactNode, Ref } from 'react';
import { BodyField, type BodyFieldHandle } from '../editor/BodyField.tsx';
import { type BodyView, bodyErrorFromApi, describeBodyError } from '../editor/body.ts';
import { type EditorHost, EditorHostProvider } from '../editor/host.tsx';
import { loadEditor } from '../editor/load.ts';
import { useKaslEditorT } from '../editor/messages/index.ts';
import type { EditorServices, RichTextEditorProps } from '../editor/types.ts';
import { DEFAULT_IMAGE_LIMITS } from '../editor/upload/image-file.ts';
import { uploadErrorFromApi } from '../editor/upload/upload-error.ts';
import { hasMemberHint } from '../site/member-hint.ts';
import { Dialog, type DialogProps } from '../ui/Dialog.tsx';
import type { MemberApi } from './api.ts';
import { MEMBER_DRAFT_PREFIX } from './drafts.ts';
import type { MemberEditorSettings } from './types.ts';

/*
 * 회원의 본문 편집기. 편집기의 구현과 문구가 모두 여기에 딸려 오므로 `MemberBodyField`가 화면에 놓일 때 동적으로만 가져온다.
 * 정적으로 가져오면 공개 첫 묶음에 들어가고, 빌드가 그것을 막는다(`kasl()` 플러그인의 `findEditorLeaks`).
 */

/** 편집기 구현까지 미리 받는다. 놓을 때 자리 표시가 한 번 더 바뀌지 않는다 */
export async function preload(): Promise<void> {
  await loadEditor();
}

/** 회원 글에 저장할 수 있는 이미지 설명 상태. "설명 요청"은 관리자끼리의 절차라 없다 */
const DESCRIPTION_STATES = ['DESCRIBED', 'DECORATIVE'] as const;

/** 대화상자는 문서 끝에 그려져 편집기의 스타일 범위 밖이다. 내용과 버튼 줄을 같은 범위로 감싼다 */
function ScopedDialog({ children, footer, description, ...props }: DialogProps) {
  const scoped = (content: ReactNode) => (
    <div className="kasl-editor-scope kasl-editor-scope-inline">{content}</div>
  );
  return (
    <Dialog
      {...props}
      {...(description === undefined ? {} : { description })}
      {...(footer === undefined ? {} : { footer: scoped(footer) })}
    >
      {scoped(children)}
    </Dialog>
  );
}

const MEMBER_EDITOR_HOST: EditorHost = {
  Dialog: ScopedDialog,
  AltTextSuggest: null,
  accessibility: 'advice',
};

function createServices(api: MemberApi, settings: MemberEditorSettings): EditorServices {
  return {
    getImageSource: async (fileId, signal) => {
      const source = await api.imageSource(fileId, signal);
      return {
        url: source.url,
        expiresAt: Date.parse(source.expiresAt),
        name: source.name,
        ...(source.width === null ? {} : { width: source.width }),
        ...(source.height === null ? {} : { height: source.height }),
        sizeBytes: source.sizeBytes,
      };
    },
    uploadImage: async (file, context) => {
      try {
        const image = await api.uploadImage(file, 'content', undefined, context.signal);
        context.onProgress?.(1);
        return {
          fileId: image.fileId,
          name: image.name,
          width: image.width,
          height: image.height,
          sizeBytes: image.sizeBytes,
          previewUrl: image.previewUrl,
        };
      } catch (error) {
        throw uploadErrorFromApi(error, 'image');
      }
    },
    listVideoProviders: () => Promise.resolve(settings.videoProviders),
  };
}

export interface MemberBodyEditorProps extends Pick<
  RichTextEditorProps,
  'languages' | 'sectionHeadingLevel'
> {
  label: string;
  api: MemberApi;
  settings: MemberEditorSettings;
  /** 로그인한 회원의 번호. 자동 보관한 작성분을 다른 회원의 것과 섞지 않는다 */
  ownerId: string;
  initialValue?: BodyView | null | undefined;
  version?: number | null | undefined;
  saveError?: unknown;
  field?: string;
  help?: ReactNode;
  required?: boolean;
  onChange?: () => void;
  draftTitle?: string;
  onRestoreTitle?: (title: string) => void;
  handleRef?: Ref<BodyFieldHandle>;
}

export function MemberBodyEditor({
  api,
  settings,
  ownerId,
  saveError,
  field = 'body',
  ...props
}: MemberBodyEditorProps) {
  const t = useKaslEditorT();
  const services = useMemo(() => createServices(api, settings), [api, settings]);
  const limits = useMemo(
    () => ({ ...DEFAULT_IMAGE_LIMITS, maxBytes: settings.maxImageBytes }),
    [settings.maxImageBytes],
  );
  const serverError = bodyErrorFromApi(saveError, field);
  return (
    <EditorHostProvider host={MEMBER_EDITOR_HOST}>
      <div className="kasl-editor-scope" data-kasl-member-body="">
        <BodyField
          {...props}
          {...(serverError === null ? {} : { error: describeBodyError(serverError, t) })}
          services={services}
          images={settings.imagesEnabled}
          videos={settings.videoProviders.length > 0 && settings.maxVideos > 0}
          imageLimits={limits}
          imageDescriptionStates={DESCRIPTION_STATES}
          draftOwner={{ id: ownerId, prefix: MEMBER_DRAFT_PREFIX }}
          sessionEnded={() => !hasMemberHint()}
        />
      </div>
    </EditorHostProvider>
  );
}
