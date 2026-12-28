import { useQuery } from '@tanstack/react-query';
import {
  type ComponentType,
  type ReactNode,
  type Ref,
  useCallback,
  useEffect,
  useImperativeHandle,
  useMemo,
  useRef,
  useState,
} from 'react';
import type { ApiClient } from '../api/client.ts';
import { hasProblemCode, isApiError } from '../api/errors.ts';
import { apiKey } from '../api/query.ts';
import type { BodyFieldHandle } from '../editor/BodyField.tsx';
import type { BodyRequest, BodyView } from '../editor/body.ts';
import type { RichTextEditorProps } from '../editor/types.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { loadEditorStyles } from '../site/editor-styles.ts';
import { Notice } from '../ui/Alert.tsx';
import { Button } from '../ui/Button.tsx';
import { FieldErrorIcon, labelClass } from '../ui/form.tsx';
import { MEMBER_EDITOR_URL, createMemberApi } from './api.ts';
import type { MemberBodyEditorProps } from './MemberBodyEditor.tsx';
import { useMember } from './MemberSession.tsx';
import { useMemberT } from './messages/index.ts';

/** 서버가 본문을 거부한 오류인지(400 `validation`의 `<필드>.html`, `<필드>.images…`). 그 오류는 `saveError`로 넘기면 칸이 이유를 보인다 */
export function isMemberBodyError(error: unknown, field = 'body'): boolean {
  return (
    isApiError(error, 'validation') &&
    error.fieldErrors.some((each) => each.field === field || each.field.startsWith(`${field}.`))
  );
}

/**
 * 글을 쓰기 시작한 회원과 지금 로그인한 회원이 달라 서버가 저장하지 않은 오류인지(409 `writer-changed`). 다른 탭에서 다른 회원이
 * 로그인한 경우다. 폼은 쓰던 글을 남기고, 글을 쓰기 시작한 회원으로 다시 로그인하면 저장할 수 있다고 알린다
 */
export function isWriterChanged(error: unknown): boolean {
  return hasProblemCode(error, 'writer-changed');
}

/**
 * 편집기를 불러오는 동안 잡아 두는 높이. 불러온 편집기(도구 모음, 편집 영역, 아래의 상태 영역)와 거의 같다: 낮으면 불러온 순간 아래의
 * 버튼이 밀리고, 그때의 누름은 브라우저에 따라 사라진다(WebKit). 도구 모음이 접히는 줄 수가 폭마다 달라 높이도 다르다
 */
const EDITOR_SIZE = 'min-h-222 min-[22.5rem]:min-h-216 sm:min-h-150 lg:min-h-116';

/** 저장 요청의 본문. 그대로 보낸다: `writerId`를 빼면 다른 회원의 이름으로 저장되는 것을 서버가 막지 못한다 */
export type MemberBodyRequest = BodyRequest & {
  /** 이 칸에서 글을 쓰기 시작한 회원의 id */
  writerId: number;
};

/** 폼이 본문 칸을 부르는 창구. 관리자 화면의 본문 칸과 같은 이름이다 */
export interface MemberBodyFieldHandle extends Pick<
  BodyFieldHandle,
  'check' | 'focus' | 'saved' | 'baseVersion'
> {
  /** 저장 요청의 본문. 고칠 곳이 있으면 칸이 이유를 보이고 초점을 옮긴 뒤 null을 준다 */
  read: () => MemberBodyRequest | null;
}

export interface MemberBodyFieldProps extends Pick<
  RichTextEditorProps,
  'languages' | 'sectionHeadingLevel'
> {
  /** 칸의 이름 (예: "내용"). 보이는 레이블이자 편집 영역의 이름이다 */
  label: string;
  /** 고칠 글의 본문(서버가 준 `BodyView`). 새 글이면 주지 않는다. 바뀌어도 다시 읽지 않는다 */
  initialValue?: BodyView | null | undefined;
  /** 고칠 글의 버전. 자동 보관한 내용을 복구했을 때 `baseVersion`이 쓴다. 새 글이면 주지 않는다 */
  version?: number | null | undefined;
  /** 저장 요청이 실패한 오류를 그대로 넘긴다. 본문을 거부한 오류면 칸 아래에 이유와 고칠 곳을 보인다 */
  saveError?: unknown;
  /** 요청에서 본문의 필드 이름. 기본 `body` */
  field?: string;
  help?: ReactNode;
  required?: boolean;
  /** 본문이 바뀔 때. 폼이 "쓰던 내용이 있음"을 아는 데 쓴다 */
  onChange?: () => void;
  /**
   * 제목 칸에 입력한 값. 본문과 함께 이 탭에 자동 보관한다. 제목이 있는 글이면 꼭 준다: 주지 않으면 다시 로그인해 복구할 때 본문만
   * 돌아오고 제목은 사라진다
   */
  draftTitle?: string;
  /** [복구]를 눌렀을 때 보관했던 제목을 제목 칸에 넣는다 */
  onRestoreTitle?: (title: string) => void;
  handleRef?: Ref<MemberBodyFieldHandle>;
  client?: ApiClient;
}

/**
 * 회원이 글을 쓰는 본문 칸: 관리자와 같은 편집기다. 구현(`MemberBodyEditor`)과 그 문구·스타일은 이 칸을 놓을 때 불러오므로 공개 화면의
 * 첫 묶음에는 들어가지 않는다.
 *
 * ```tsx
 * const body = useRef<MemberBodyFieldHandle>(null);
 * <MemberBodyField label="내용" required handleRef={body} saveError={error} onChange={markDirty} />
 * // 저장할 때
 * const request = body.current?.read();
 * if (request === null || request === undefined) return; // 칸이 이유를 보이고 초점을 옮겼다
 * ```
 *
 * - 관리자와 다른 것: 이미지는 회원 업로드로 올린 자기 것만 넣고(회원 업로드를 끈 사이트에는 이미지 버튼이 없다), 웹 접근성 문제는
 *   안내만 하고 저장을 막지 않는다(이미지의 대체 텍스트나 장식용 선택만 꼭 있어야 한다). AI의 제안과 "설명 요청"은 없다.
 * - 보내는 본문은 화면이 만든 HTML이라 믿을 수 없다. 서버는 `MemberBodies`로 정화해 저장한다.
 * - 작성하던 본문과 제목(`draftTitle`)은 이 탭에 자동 보관한다. 세션이 끝나 다시 로그인하면 복구할 수 있고, 로그아웃하면 지운다.
 */
export function MemberBodyField({
  label,
  required = false,
  handleRef,
  client,
  onChange,
  ...props
}: MemberBodyFieldProps) {
  const t = useMemberT();
  const [api] = useState(() => createMemberApi(client));
  const member = useMember(api, true);
  const settings = useQuery({
    queryKey: apiKey(MEMBER_EDITOR_URL),
    queryFn: () => api.editorSettings(),
    staleTime: Infinity,
    retry: false,
  });
  const [Editor, setEditor] = useState<ComponentType<MemberBodyEditorProps> | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [codeFailed, setCodeFailed] = useState(false);
  useEffect(() => {
    let active = true;
    Promise.all([
      import('./MemberBodyEditor.tsx').then(async (module) => {
        await module.preload();
        return module.MemberBodyEditor;
      }),
      loadEditorStyles(),
    ]).then(
      ([loaded]) => {
        if (active) setEditor(() => loaded);
      },
      () => {
        if (active) setCodeFailed(true);
      },
    );
    return () => {
      active = false;
    };
  }, [attempt]);

  const editor = useRef<BodyFieldHandle | null>(null);
  const waiting = useRef<HTMLDivElement>(null);
  /** 편집기가 놓이기 전에 저장하려 했을 때 칸 아래에 보일 글 */
  const [notReady, setNotReady] = useState(false);
  const attach = useCallback((handle: BodyFieldHandle | null) => {
    editor.current = handle;
    if (handle !== null) setNotReady(false);
  }, []);
  // 놓은 뒤에는 내 정보가 비거나 다른 회원으로 바뀌어도 쓰던 편집기를 치우지 않는다. 바뀐 회원으로 저장하는 것은 서버가 막는다
  const [ownerId, setOwnerId] = useState<number | null>(null);
  const memberId = member.data?.me?.id;
  if (ownerId === null && memberId !== undefined) setOwnerId(memberId);
  const handle = useMemo<MemberBodyFieldHandle>(
    () => ({
      read: () => {
        if (editor.current !== null && ownerId !== null) {
          const request = editor.current.read();
          return request === null ? null : { ...request, writerId: ownerId };
        }
        setNotReady(true);
        announce(t('kasl.member.body.notReady'), 'assertive');
        return null;
      },
      check: () => {
        if (editor.current !== null) return editor.current.check();
        setNotReady(true);
        return false;
      },
      focus: () => {
        if (editor.current !== null) editor.current.focus();
        else waiting.current?.focus();
      },
      saved: () => {
        editor.current?.saved();
      },
      baseVersion: (loaded) => editor.current?.baseVersion(loaded) ?? loaded,
    }),
    [t, ownerId],
  );
  useImperativeHandle(handleRef, () => handle, [handle]);

  if (Editor !== null && settings.data !== undefined && ownerId !== null) {
    return (
      <Editor
        {...props}
        label={label}
        required={required}
        api={api}
        settings={settings.data}
        ownerId={String(ownerId)}
        handleRef={attach}
        {...(onChange === undefined ? {} : { onChange })}
      />
    );
  }
  const failed =
    codeFailed ||
    settings.isError ||
    member.isError ||
    (member.isSuccess && memberId === undefined);
  return (
    <div className="flex flex-col gap-1.5" data-kasl-member-body="">
      <p className={labelClass}>
        {label}
        {required && (
          <span className="text-danger font-normal">{` (${t('kasl.a11y.required')})`}</span>
        )}
      </p>
      <div
        ref={waiting}
        role="group"
        aria-label={label}
        tabIndex={-1}
        className={`border-line-input rounded-card border p-4 ${failed ? 'min-h-96' : EDITOR_SIZE}`}
      >
        {failed ? (
          <Notice
            tone="danger"
            title={t('kasl.member.body.loadFailed')}
            actions={
              <Button
                onClick={() => {
                  setCodeFailed(false);
                  if (Editor === null) setAttempt((count) => count + 1);
                  if (settings.isError) void settings.refetch();
                  if (memberId === undefined) void member.refetch();
                }}
              >
                {t('kasl.member.body.reload')}
              </Button>
            }
          >
            {t('kasl.member.body.loadFailed.help')}
          </Notice>
        ) : (
          <p role="status">{t('kasl.member.body.loading')}</p>
        )}
      </div>
      {notReady && (
        <p className="text-danger flex items-start gap-1 font-medium">
          <FieldErrorIcon />
          {t('kasl.member.body.notReady')}
        </p>
      )}
    </div>
  );
}
