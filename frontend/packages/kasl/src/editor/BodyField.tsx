import { useKaslEditorT } from './messages/index.ts';
import {
  useCallback,
  type ReactNode,
  type Ref,
  useEffect,
  useId,
  useImperativeHandle,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { announce } from '../headless/a11y/live-region.tsx';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { formatTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { Alert } from '../ui/Alert.tsx';
import { Button } from '../ui/Button.tsx';
import { RichTextEditor } from './RichTextEditor.tsx';
import type {
  EditorDocument,
  EditorIssue,
  EditorServices,
  EditorSnapshot,
  RichTextEditorHandle,
  RichTextEditorProps,
} from './types.ts';
import { ErrorIcon, SuccessIcon } from '../ui/icons.tsx';
import { labelClass, useMoreHelp } from '../ui/form.tsx';
import {
  type BodyDraft,
  type DraftOwner,
  DRAFT_SAVE_DELAY,
  draftKey,
  readDraft,
  registerDraftField,
  removeDraft,
  writeDraft,
} from './draft.ts';
import { type BodyRequest, type BodyView, toBodyRequest, toEditorDocument } from './body.ts';

/** 설명이 끝나지 않은 이미지를 가리키는 검사 항목인지 (설명 요청, 설명 없음) */
function needsDescription(issue: EditorIssue): boolean {
  return issue.code === 'imageRequested' || issue.code === 'imageNoDescription';
}

/** 폼이 본문 칸을 부르는 창구 */
export interface BodyFieldHandle {
  /**
   * 저장할 본문을 꺼낸다. 저장할 수 없으면(검사 오류, 필수인데 빔, 에디터를 아직 불러오는 중) null을 돌려주고
   * 이유를 칸 아래에 글로 보이고 알린 뒤, 고칠 자리(첫 오류)로 초점을 옮긴다.
   */
  read: () => BodyRequest | null;
  /**
   * 저장할 수 있는지 보고, 없으면 이유를 칸 아래에 글로 보인다. 초점은 옮기지 않고 알리지도 않는다: 다른 칸의 오류와
   * 함께 보일 때 `useForm`의 `checkBody`로 넘긴다(폼이 가장 앞의 오류 칸으로 초점을 옮기고 오류 수를 알린다). 저장할 수 있으면 true.
   */
  check: () => boolean;
  /** 지금 본문의 저장본과 검사 결과. 에디터를 아직 불러오는 중이면 null */
  snapshot: () => EditorSnapshot | null;
  /** 편집 영역으로 초점을 옮긴다 */
  focus: () => void;
  /**
   * 본문에서 `index`번째(0부터) 작성할 자리(`[작성 필요: …]`)를 고르고 초점을 옮긴다. 에디터를 아직 불러오는 중이면 불러온 뒤에 옮긴다.
   * `highlightFillIns`를 켠 칸에서만 쓴다
   */
  goToFillIn: (index: number) => void;
  /**
   * 설명이 필요한 이미지(설명 요청, 설명 없음)로 간다. 본문에 그런 이미지가 없으면 false를 돌려준다
   * (대표 이미지 같은 본문 밖의 자리에 있을 수 있다). 그때 부른 쪽이 `kasl.content.body.noImageToDescribe`를 누른
   * 버튼 가까이의 상태 줄에 보인다: 본문 칸은 누른 버튼에서 멀 수 있어 칸 아래 글로는 놓친다.
   */
  goToImageNeedingDescription: () => boolean;
  /**
   * 본문을 통째로 바꾼다(에디터를 새 내용으로 다시 만든다). 사람이 제안(번역 초안, AI 작성 보조)을 [적용]했을 때만 쓴다.
   * 바뀐 본문은 "저장하지 않은 변경"이다(`onChange`가 불린다). 되돌리기(Ctrl+Z) 기록은 이어지지 않는다.
   */
  replace: (document: EditorDocument) => void;
  /**
   * 마지막으로 꺼낸(`read`) 본문을 서버에 저장했다. 탭에 자동 저장한 작성분을 지운다(그 뒤에 더 고쳤거나, 앞서 보관한
   * 작성분을 복구할지 묻는 중이면 남긴다). 다른 화면으로 옮긴 뒤에 불러도 칸을 놓았던 화면의 것을 지운다.
   * `useSaveFailure().run`이 저장에 성공하면 부른다. 그것을 쓰지 않는 화면은 저장에 성공한 뒤 직접 부른다.
   */
  saved: () => void;
  /**
   * 저장 요청에 실을 버전. 탭에 자동 저장한 작성분을 복구했으면 그 작성분이 바탕으로 한 버전이고, 아니면 `loaded`(화면이 읽은
   * 버전)다. 복구한 내용이 그 뒤 서버에서 고쳐진 글을 덮어쓰지 않고 버전 대조(409)를 타게 한다.
   */
  baseVersion: (loaded: number) => number;
}

export interface BodyFieldProps extends Pick<
  RichTextEditorProps,
  | 'contentBackground'
  | 'languages'
  | 'sectionHeadingLevel'
  | 'images'
  | 'videos'
  | 'imageSlot'
  | 'imageLimits'
  | 'imageDescriptionStates'
  | 'highlightFillIns'
> {
  /** 칸의 이름 (예: "본문"). 보이는 레이블이자 편집 영역의 이름이다 */
  label: string;
  /**
   * 처음 채울 본문(서버가 준 `BodyView`). 바뀌어도 다시 읽지 않는다.
   * 최신 내용을 다시 불러와 채우려면 `key`를 바꿔 새로 만든다(`useHeldForms`의 `form.key`. 버전을 바로 `key`로 쓰면 뒤에서 다시 받을 때 쓰던 글이 사라진다).
   */
  initialValue?: BodyView | null | undefined;
  /** 서버가 거부한 이유(`describeBodyError`로 만든 글). 칸 아래에 보인다 */
  error?: string | undefined;
  help?: ReactNode;
  /** 접어 두는 보조 도움말((?) 버튼) */
  moreHelp?: ReactNode;
  /** 본문이 비면 저장하지 않는다 */
  required?: boolean;
  /** 본문이 바뀔 때. 폼이 "저장하지 않은 변경"을 아는 데 쓴다 */
  onChange?: () => void;
  handleRef?: Ref<BodyFieldHandle>;
  /**
   * 처음 채운 본문(`initialValue`)의 버전(낙관적 잠금 값). 탭에 자동 저장하는 작성분에 함께 적어, 복구한 뒤 저장하면
   * 그 버전으로 대조하게 한다(`baseVersion`). 새 글이면 주지 않는다
   */
  version?: number | null | undefined;
  /** 에디터가 서버와 주고받는 것 */
  services: EditorServices;
  /** 탭에 자동 저장하는 작성분의 주인. 로그인하지 않았으면 null이고 자동 저장하지 않는다 */
  draftOwner: DraftOwner | null;
  /**
   * 화면에서 빠질 때 세션이 이미 끝났는지. 참이면 다시 로그인한 뒤 복구하게 작성분을 남긴다. 세션이 끝날 때
   * `flushDraftsForSessionEnd`를 부르는 화면(관리자)은 주지 않는다
   */
  sessionEnded?: () => boolean;
  /**
   * 같은 글의 제목 칸에 입력한 값. 주면 본문의 작성분과 함께 보관하고, [복구]를 누르면 `onRestoreTitle`로 돌려준다. 주지 않으면 복구한 글의
   * 제목은 비어 있다
   */
  draftTitle?: string;
  onRestoreTitle?: (title: string) => void;
}

/**
 * 본문 폼 칸(관리자 화면과 회원 화면이 함께 쓴다. 화면마다의 연결은 `admin/content/BodyField.tsx`와 `member/MemberBodyEditor.tsx`): 본문 에디터에 보이는 레이블과 오류 자리, 저장할 때 쓰는 창구를 붙인 것이다.
 *
 * ```tsx
 * const body = useRef<BodyFieldHandle>(null);
 * <BodyField label="본문" initialValue={detail.body} handleRef={body} error={failure.bodyError} onChange={markDirty} />
 * // 저장할 때
 * const request = body.current?.read();
 * if (request === null || request === undefined) return; // 칸이 이유를 보이고 초점을 옮겼다
 * ```
 *
 * 저장본의 검사(표 제목, 이미지 설명, 글자 색 대비)는 에디터가 하고 서버가 다시 한다.
 */
export function BodyField({
  label,
  initialValue,
  error,
  help,
  moreHelp,
  required = false,
  onChange,
  handleRef,
  version,
  services,
  draftOwner,
  sessionEnded,
  draftTitle,
  onRestoreTitle,
  ...editorProps
}: BodyFieldProps) {
  const t = useKaslEditorT();
  const locale = useLocale();
  const ownerId = draftOwner?.id ?? null;
  const ownerPrefix = draftOwner?.prefix;
  const baseId = useId();
  const more = useMoreHelp(label, moreHelp);
  const editor = useRef<RichTextEditorHandle>(null);
  /** 에디터를 불러온 뒤에 갈 작성할 자리. 없으면 null */
  const awaitedFillIn = useRef<number | null>(null);
  const attachEditor = useCallback((handle: RichTextEditorHandle | null) => {
    editor.current = handle;
    if (handle === null || awaitedFillIn.current === null) return;
    // 편집 영역은 창구보다 한 커밋 늦게 화면에 붙는다
    setTimeout(() => {
      const index = awaitedFillIn.current;
      if (index === null || editor.current !== handle) return;
      awaitedFillIn.current = null;
      handle.goToFillIn(index);
    }, 0);
  }, []);
  /** 꺼내려다 막힌 이유. 본문을 고치면 지운다 */
  const [blocked, setBlocked] = useState<string | null>(null);
  // 에디터는 처음 값만 읽는다. 그릴 때마다 새 객체를 넘기지 않게 한 번만 바꾼다
  // `replace`가 부르면 버전 번호를 올려 에디터를 새 내용으로 다시 만든다
  const [content, setContent] = useState(() => ({
    revision: 0,
    document: toEditorDocument(initialValue),
  }));
  const changed = useRef(onChange);
  useEffect(() => {
    changed.current = onChange;
  });

  // 작성 중인 본문의 탭 저장소 자동 저장 (ATAG A.3.2.1). 키는 사이트·쓰는 사람·화면과 글 번호(경로)다
  const latest = useRef({ ownerId, ownerPrefix, version, sessionEnded, draftTitle });
  useEffect(() => {
    latest.current = { ownerId, ownerPrefix, version, sessionEnded, draftTitle };
  });
  /**
   * 작성분의 키에 넣는 화면(경로와 쿼리). 칸을 놓을 때의 주소로 정해 두고 바꾸지 않는다: 새 글을 저장하면 그 글의 화면으로 옮긴 뒤에
   * 작성분을 지우는데, 그때의 주소로 키를 만들면 다른 글의 것을 지우고 쓰던 화면(`/new`)의 작성분은 남는다
   */
  const [screen] = useState(() => `${window.location.pathname}${window.location.search}`);
  /** 복구를 묻는 작성분. 고르기 전에는 새로 저장하지 않는다(묻는 작성분을 덮어쓰지 않게) */
  const [offer, setOffer] = useState<BodyDraft | null>(() => {
    if (ownerId === null) return null;
    const draft = readDraft(draftKey(window.location.host, ownerId, screen, ownerPrefix));
    if (draft === null) return null;
    const sameTitle =
      draftTitle === undefined || draft.title === undefined || draft.title === draftTitle;
    return sameTitle && draft.html === content.document.html ? null : draft;
  });
  const draft = useRef({
    /** 본문을 고친 횟수 */
    changes: 0,
    /** 저장소에 쓴 때의 `changes` */
    written: 0,
    /** 마지막으로 `read`가 본문을 꺼낸 때의 `changes`. 꺼내지 못했으면 null */
    readAt: null as number | null,
    /** 서버에 저장한 때의 `changes` */
    savedAt: 0,
    /** 로그아웃해 더 저장하지 않는다 */
    stopped: false,
    /** 복구를 묻는 중인지(`offer`와 같다. 이벤트에서 바로 읽으려고 둔다) */
    offering: offer !== null,
    /** 복구한 작성분이 바탕으로 한 버전. 복구하지 않았으면 undefined */
    restoredVersion: undefined as number | null | undefined,
    timer: undefined as ReturnType<typeof setTimeout> | undefined,
  });
  const draftApi = useMemo(() => {
    const state = draft.current;
    const key = () => {
      const { ownerId: id, ownerPrefix: prefix } = latest.current;
      return id === null ? null : draftKey(window.location.host, id, screen, prefix);
    };
    const write = () => {
      clearTimeout(state.timer);
      state.timer = undefined;
      if (state.stopped || state.offering) return;
      if (state.changes === state.written || state.changes === state.savedAt) return;
      const where = key();
      const snapshot = editor.current?.getSnapshot();
      if (where === null || snapshot === undefined) return;
      writeDraft(where, {
        html: snapshot.html,
        images: snapshot.images,
        version:
          state.restoredVersion === undefined
            ? (latest.current.version ?? null)
            : state.restoredVersion,
        ...(latest.current.draftTitle === undefined ? {} : { title: latest.current.draftTitle }),
        savedAt: Date.now(),
      });
      state.written = state.changes;
    };
    return {
      key,
      write,
      /** 본문이 바뀌었다. 입력을 멈추면 저장한다 */
      changed: () => {
        state.changes += 1;
        clearTimeout(state.timer);
        state.timer = setTimeout(write, DRAFT_SAVE_DELAY);
      },
      stop: () => {
        state.stopped = true;
        clearTimeout(state.timer);
        state.timer = undefined;
      },
    };
  }, [screen]);
  // 제목만 고쳐도 보관한다. 처음 값은 고친 것이 아니다
  const keptTitle = useRef(draftTitle);
  useEffect(() => {
    if (keptTitle.current === draftTitle) return;
    keptTitle.current = draftTitle;
    draftApi.changed();
  }, [draftTitle, draftApi]);
  useEffect(() => {
    const unregister = registerDraftField({
      key: draftApi.key,
      flush: draftApi.write,
      stop: draftApi.stop,
      keep: () => draft.current.offering || latest.current.sessionEnded?.() === true,
    });
    // 새로 고치거나 탭을 닫기 직전에도 기다리던 저장을 한다
    window.addEventListener('pagehide', draftApi.write);
    return () => {
      window.removeEventListener('pagehide', draftApi.write);
      unregister();
    };
  }, [draftApi]);

  /** 복구하거나 버린 결과. 본문을 다시 고치면 지운다 */
  const [autosaveResult, setAutosaveResult] = useState<string | null>(null);
  const resultRef = useRef<HTMLParagraphElement>(null);
  // 누른 버튼이 사라지므로 결과 글로 초점을 옮긴다. 초점을 받은 글이 읽히므로 따로 알리지 않는다(다음 Tab이 편집기다)
  useLayoutEffect(() => {
    if (autosaveResult !== null && resultRef.current !== null) focusByCode(resultRef.current);
  }, [autosaveResult]);
  const restoreDraft = () => {
    if (offer === null) return;
    const state = draft.current;
    state.offering = false;
    state.restoredVersion = offer.version;
    // 복구한 내용은 저장소의 작성분과 같다
    state.changes += 1;
    state.written = state.changes;
    setOffer(null);
    setBlocked(null);
    setContent((current) => ({
      revision: current.revision + 1,
      document: { html: offer.html, images: offer.images },
    }));
    if (offer.title !== undefined) onRestoreTitle?.(offer.title);
    changed.current?.();
    setAutosaveResult(t('kasl.content.autosave.restored'));
  };
  const discardDraft = () => {
    const state = draft.current;
    state.offering = false;
    const where = draftApi.key();
    if (where !== null) removeDraft(where);
    setOffer(null);
    // 묻는 동안 고친 것이 있으면 이제 저장한다
    if (state.changes > state.written) draftApi.changed();
    setAutosaveResult(t('kasl.content.autosave.discarded'));
  };

  const handle = useMemo<BodyFieldHandle>(() => {
    const block = (message: string) => {
      setBlocked(message);
      announce(message, 'assertive');
    };
    const state = draft.current;
    return {
      read: () => {
        state.readAt = null;
        const current = editor.current;
        if (current === null) {
          block(t('kasl.content.body.notReady'));
          return null;
        }
        const snapshot = current.getSnapshot();
        const errors = snapshot.issues.filter((issue) => issue.level === 'error');
        const first = errors[0];
        if (!snapshot.canSave || first !== undefined) {
          block(t('kasl.content.body.blocked', { count: Math.max(errors.length, 1) }));
          if (first === undefined) current.focus();
          else current.goToIssue(first);
          return null;
        }
        if (required && snapshot.html === '') {
          block(t('kasl.content.body.required', { label }));
          current.focus();
          return null;
        }
        setBlocked(null);
        state.readAt = state.changes;
        return toBodyRequest(snapshot);
      },
      check: () => {
        const current = editor.current;
        if (current === null) {
          setBlocked(t('kasl.content.body.notReady'));
          return false;
        }
        const snapshot = current.getSnapshot();
        const errors = snapshot.issues.filter((issue) => issue.level === 'error');
        if (!snapshot.canSave || errors.length > 0) {
          setBlocked(t('kasl.content.body.blocked', { count: Math.max(errors.length, 1) }));
          return false;
        }
        if (required && snapshot.html === '') {
          setBlocked(t('kasl.content.body.required', { label }));
          return false;
        }
        setBlocked(null);
        return true;
      },
      snapshot: () => editor.current?.getSnapshot() ?? null,
      focus: () => {
        editor.current?.focus();
      },
      goToFillIn: (index) => {
        if (editor.current === null) awaitedFillIn.current = index;
        else editor.current.goToFillIn(index);
      },
      goToImageNeedingDescription: () => {
        const current = editor.current;
        const issue = current?.getSnapshot().issues.find(needsDescription);
        if (current === null || issue === undefined) return false;
        current.goToIssue(issue);
        return true;
      },
      replace: (document) => {
        setBlocked(null);
        setContent((current) => ({ revision: current.revision + 1, document }));
        changed.current?.();
        draftApi.changed();
      },
      saved: () => {
        const readAt = state.readAt;
        if (readAt === null) return;
        state.readAt = null;
        state.savedAt = readAt;
        state.restoredVersion = undefined;
        // 저장하는 동안 더 고쳤으면 그 작성분은 남긴다(기다리던 저장이 새 버전으로 쓴다)
        if (state.changes !== readAt) return;
        clearTimeout(state.timer);
        state.timer = undefined;
        state.written = state.changes;
        // 복구할지 아직 고르지 않은 작성분은 지금 저장한 글이 아니므로 남긴다
        if (state.offering) return;
        const where = draftApi.key();
        if (where !== null) removeDraft(where);
      },
      baseVersion: (loaded) => {
        const restored = state.restoredVersion;
        return restored === undefined || restored === null ? loaded : restored;
      },
    };
  }, [draftApi, label, required, t]);
  useImperativeHandle(handleRef, () => handle, [handle]);

  const shown = blocked ?? (error === undefined || error === '' ? null : error);
  return (
    <div
      role="group"
      aria-labelledby={`${baseId}-label`}
      aria-describedby={
        [shown === null ? null : `${baseId}-error`, help === undefined ? null : `${baseId}-help`]
          .filter((id) => id !== null)
          .join(' ') || undefined
      }
      className="flex flex-col gap-1.5"
      data-kasl-body-field=""
    >
      <div className="flex min-h-6 flex-wrap items-center gap-x-1">
        <p id={`${baseId}-label`} className={labelClass}>
          {label}
          {required && (
            <span className="text-danger font-normal">{` (${t('kasl.a11y.required')})`}</span>
          )}
        </p>
        {more.button}
      </div>
      {/* 편집기는 놓인 너비를 모두 쓰고, 글은 읽기 좋은 48rem까지다 */}
      {more.panel}
      {help !== undefined && (
        <p id={`${baseId}-help`} className="text-text-muted max-w-3xl">
          {help}
        </p>
      )}
      {offer !== null && (
        // 초점을 옮기지 않는 안내 상자. 나타날 때 한 번만 읽힌다(`Alert`). 뜻은 글과 아이콘 모양으로도 전한다
        <div className="max-w-3xl" data-kasl-body-draft="">
          <Alert
            tone="info"
            title={t('kasl.content.autosave.title')}
            actions={
              <>
                <Button size="sm" onClick={restoreDraft}>
                  {t('kasl.content.autosave.restore')}
                </Button>
                <Button size="sm" onClick={discardDraft}>
                  {t('kasl.content.autosave.discard')}
                </Button>
              </>
            }
          >
            {t(
              offer.title === undefined
                ? 'kasl.content.autosave.body'
                : 'kasl.content.autosave.bodyWithTitle',
              { time: formatTime(offer.savedAt, locale), label },
            )}
            {offer.version !== null &&
              version !== undefined &&
              version !== null &&
              offer.version !== version &&
              ` ${t('kasl.content.autosave.outdated')}`}
          </Alert>
        </div>
      )}
      {autosaveResult !== null && (
        <p
          ref={resultRef}
          tabIndex={-1}
          className="text-text flex items-start gap-1"
          data-kasl-body-draft-result=""
        >
          <SuccessIcon className="text-success mt-0.5 size-5 shrink-0" />
          {autosaveResult}
        </p>
      )}
      <div>
        <RichTextEditor
          {...editorProps}
          key={content.revision}
          label={label}
          initialValue={content.document}
          services={services}
          handleRef={attachEditor}
          onChange={() => {
            setBlocked(null);
            setAutosaveResult(null);
            draftApi.changed();
            onChange?.();
          }}
        />
      </div>
      {shown !== null && (
        <p id={`${baseId}-error`} className="text-danger flex items-start gap-1 font-medium">
          <ErrorIcon className="mt-0.5 size-5 shrink-0" />
          {shown}
        </p>
      )}
    </div>
  );
}
