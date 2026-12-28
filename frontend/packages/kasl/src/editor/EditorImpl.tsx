import { useKaslEditorT } from './messages/index.ts';
import type { Editor } from '@tiptap/core';
import { NodeSelection, Selection, TextSelection } from '@tiptap/pm/state';
import type { Node as PMNode } from '@tiptap/pm/model';
import type { EditorView } from '@tiptap/pm/view';
import { EditorContent, useEditor, useEditorState } from '@tiptap/react';
import { flushSync } from 'react-dom';
import {
  useCallback,
  useEffect,
  useId,
  useImperativeHandle,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { tabbableElements } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { Button } from '../ui/Button.tsx';
import { StatusBadge } from '../ui/StatusBadge.tsx';
import {
  type Tool,
  type ToolGroup,
  type ToolSelect,
  TOOLBAR_ATTRIBUTE,
  Toolbar,
} from './Toolbar.tsx';
import { FindBar, QUIET_SELECTION } from './FindBar.tsx';
import { FormatReadout } from './FormatReadout.tsx';
import { IssuesHelp, ManualChecks } from './ManualChecks.tsx';
import {
  IssuesTitle,
  STATUS_HELP,
  STATUS_SECTION,
  STATUS_TEXT,
  StatusArea,
} from './StatusArea.tsx';
import {
  BLOCK_TYPES,
  blockTypeName,
  blockTypeTexts,
  headingName,
  isHeadingLevel,
} from './block-type.ts';
import { DEFAULT_CONTENT_BACKGROUND } from './contrast.ts';
import {
  blockTypeOf,
  describeBlock,
  describeCell,
  describeFormat,
  describeImage,
  describeVideo,
} from './describe.ts';
import {
  CONTENT_SLOT,
  ColorDialog,
  type DialogState,
  HelpDialog,
  ImageDialog,
  LangDialog,
  LinkDialog,
  TableDialog,
  VideoDialog,
  currentCell,
} from './dialogs.tsx';
import { type ExtensionContext, buildExtensions } from './extensions.ts';
import { FillInHighlight, fillInsOf } from './fill-in.ts';
import { SCROLL_MARGIN, revealTools, showSelection, trackEditorHeight } from './height.ts';
import { useAccessibilityAdvice } from './host.tsx';
import {
  MOVE_KINDS,
  type MoveKind,
  isMoveKind,
  moveKindName,
  moveKindTexts,
} from './move-kinds.ts';
import { NavHighlight, setNavMark } from './nav-highlight.ts';
import { moveTargets, pickTarget } from './navigate.ts';
import { collectImages, lint, toSavedHtml } from './lint.ts';
import { describeReport } from './paste.ts';
import { cellPosition, findTablePos } from './table-info.ts';
import { toolbarLayout, type ToolId } from './toolbar-layout.ts';
import {
  type EditorImageCopyResult,
  type EditorIssue,
  type EditorLanguage,
  type EditorSnapshot,
  type EditorVideoProvider,
  MAX_IMAGE_COPIES,
  type RichTextEditorHandle,
  type RichTextEditorProps,
} from './types.ts';

/** 알림을 모으는 시간(ms). 한 동작에서 나온 여러 알림을 한 문장으로 이어 읽힌다 */
const ANNOUNCE_BATCH = 40;
/** 본문이 바뀐 뒤 검사를 다시 돌리기까지 기다리는 시간(ms) */
const LINT_DELAY = 200;

const MODIFIER_KEYS = new Set(['Shift', 'Control', 'Alt', 'Meta', 'AltGraph', 'CapsLock']);

/**
 * 본문 에디터의 구현. `RichTextEditor`가 필요할 때 이 파일을 불러온다(관리자 기본 번들에 들어가지 않는다).
 *
 * 화면 낭독기로 끝까지 쓸 수 있게 하는 장치:
 * - 편집 영역은 이름이 있는 여러 줄 글 상자이고, 처음 들어올 때 사용법을 한 번 알린다.
 * - Esc 뒤 Tab(Shift+Tab)으로 편집 영역을 나간다. 표와 목록에서 Tab이 다른 일을 해도 갇히지 않는다.
 * - Alt+F10 도구 모음, Alt+F9 현재 서식 읽기, Alt+0 단축키 도움말. 현재 서식 읽기는 같은 문장을 도구 모음 아래에도 보인다.
 * - Alt+PageDown·Alt+PageUp 다음·이전 제목·표·이미지·검사 문제, Alt+Shift+PageDown·PageUp 이동 대상 바꾸기,
 *   Alt+Shift+F 본문 찾기(대체 텍스트까지).
 * - 서식, 문단 종류, 표, 이미지, 붙여넣기의 변화는 모두 `aria-live`로 알린다.
 */
export default function EditorImpl({
  label,
  initialValue,
  services,
  onChange,
  handleRef,
  contentBackground = DEFAULT_CONTENT_BACKGROUND,
  languages,
  images = true,
  videos = true,
  imageSlot = CONTENT_SLOT,
  imageLimits,
  imageDescriptionStates,
  sectionHeadingLevel = 2,
  highlightFillIns = false,
}: RichTextEditorProps) {
  const SectionHeading = `h${sectionHeadingLevel}` as const;
  const t = useKaslEditorT();
  const advice = useAccessibilityAdvice();
  const editorId = useId();
  const pasteHeadingId = useId();
  const issuesHeadingId = useId();
  const wrapperRef = useRef<HTMLDivElement>(null);
  const frameRef = useRef<HTMLDivElement>(null);
  /** 편집 영역 위에 붙는 것: 도구 모음과 찾기 줄, 현재 서식 상자 */
  const headRef = useRef<HTMLDivElement>(null);
  const [dialog, setDialog] = useState<DialogState | null>(null);
  const [pasteLines, setPasteLines] = useState<readonly string[]>([]);
  /** 그 결과가 끌어 놓은 파일의 것인지. 제목이 달라진다 */
  const [fromDrop, setFromDrop] = useState(false);
  const [issues, setIssues] = useState<readonly EditorIssue[] | null>(null);
  const [providers, setProviders] = useState<readonly EditorVideoProvider[]>([]);

  const languageList = useMemo<readonly EditorLanguage[]>(
    () =>
      languages ?? [
        { code: 'en', label: t('kasl.editor.lang.en') },
        { code: 'ja', label: t('kasl.editor.lang.ja') },
        { code: 'zh', label: t('kasl.editor.lang.zh') },
        { code: 'fr', label: t('kasl.editor.lang.fr') },
        { code: 'de', label: t('kasl.editor.lang.de') },
        { code: 'es', label: t('kasl.editor.lang.es') },
        { code: 'ko', label: t('kasl.editor.lang.ko') },
      ],
    [languages, t],
  );

  /* ---------- 알림: 한 동작의 알림을 모아 한 번에 ---------- */
  const pending = useRef<string[]>([]);
  const pendingTimer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const say = useCallback((message: string) => {
    if (message === '') return;
    pending.current.push(message);
    clearTimeout(pendingTimer.current);
    pendingTimer.current = setTimeout(() => {
      announce(pending.current.join(' '));
      pending.current = [];
    }, ANNOUNCE_BATCH);
  }, []);
  useEffect(
    () => () => {
      clearTimeout(pendingTimer.current);
    },
    [],
  );

  /* ---------- 확장이 화면과 주고받는 창구. 한 번만 만들고 최신 값은 ref로 읽는다 ---------- */
  const latest = useRef({ t, say, services, onChange });
  useEffect(() => {
    latest.current = { t, say, services, onChange };
  });
  const editorRef = useRef<Editor | null>(null);
  /**
   * 키 입력 처리가 끝난 뒤에 대화상자를 연다. 같은 키 입력 안에서 열면 그 Enter가 방금 열린 대화상자의 폼을 제출한다.
   * 타이머 안의 상태 변경은 React가 한 박자 늦게 그리므로, 바로 그리고 초점까지 옮기도록 flushSync로 연다.
   * 늦으면 대화상자가 보인 뒤에도 잠깐 본문에 초점이 남아, 이어서 친 글자가 본문에 들어간다.
   */
  const openLater = (next: DialogState) => {
    setTimeout(() => {
      flushSync(() => {
        setDialog(next);
      });
    }, 0);
  };
  /** 붙여 넣은 다른 글의 이미지로 사본을 만드는 일. 에디터가 생긴 뒤에 채운다 */
  const copyImagesRef = useRef<() => void>(() => undefined);
  const [context] = useState<ExtensionContext>(() => {
    const described = initialValue?.images ?? [];
    return {
      t: (key, ...args) => latest.current.t(key, ...args),
      background: contentBackground,
      getImageSource: (fileId, signal) => latest.current.services.getImageSource(fileId, signal),
      descriptions: new Map(
        described.map((image) => [
          image.fileId,
          { altState: image.altState, alt: image.alt, longDescription: image.longDescription },
        ]),
      ),
      fileNames: new Map(),
      images,
      knownFiles: new Set(described.map((image) => image.fileId)),
      onRequestEdit: (kind, pos) => {
        openLater({ kind, pos });
      },
      onRequestReplace: (pos, alt) => {
        openLater({ kind: 'image', replace: { pos, alt } });
      },
      // 붙여넣기 결과는 문장을 이어 한 번에 알리고, 다시 읽을 수 있게 화면에도 남긴다
      onPaste: (report) => {
        const lines = describeReport(report, latest.current.t);
        // 첫 문장("붙여 넣었습니다")은 알리기만 하고, 더 볼 것만 화면에 남긴다
        setPasteLines(lines.slice(1));
        setFromDrop(false);
        latest.current.say(lines.join(' '));
        // 다른 글에서 온 이미지는 서버에 이 글의 사본을 요청한다
        if (report.imagesToCopy > 0) copyImagesRef.current();
      },
      onImageFiles: (files, from) => {
        const [first] = files;
        if (first === undefined) return;
        latest.current.say(
          latest.current.t(
            from === 'drop' ? 'kasl.editor.drop.imageFiles' : 'kasl.editor.paste.imageFiles',
            { count: files.length },
          ),
        );
        openLater({ kind: 'image', file: first });
      },
      onFilesRefused: (count) => {
        const line = latest.current.t(
          images ? 'kasl.editor.drop.filesRefused' : 'kasl.editor.drop.noFiles',
          { count },
        );
        setPasteLines([line]);
        setFromDrop(true);
        latest.current.say(line);
      },
      onImagesRefused: (count) => {
        const line = latest.current.t('kasl.editor.paste.imagesOmitted', { count });
        setPasteLines([line]);
        setFromDrop(false);
        latest.current.say(line);
      },
      onRowAdded: () => {
        const editor = editorRef.current;
        if (editor === null) return;
        latest.current.say(
          `${latest.current.t('kasl.editor.table.rowAddedByTab')} ${currentCell(editor, latest.current.t)}`,
        );
      },
      // 칸 안에 올 수 없는 블록을 에디터가 고쳤다. 조용히 바뀌지 않게 무엇을 어떻게 했는지 읽어 준다
      onCellContentFixed: (kinds) => {
        const { t: translate, say: speak } = latest.current;
        speak(
          translate('kasl.editor.cell.fixed', {
            changes: kinds.map((kind) => translate(`kasl.editor.cell.fixed.${kind}`)).join(' '),
          }),
        );
      },
      onMarkToggled: (mark) => {
        const editor = editorRef.current;
        if (editor === null) return;
        const on = editor.isActive(mark);
        if (mark === 'bold') {
          latest.current.say(latest.current.t(on ? 'kasl.editor.bold.on' : 'kasl.editor.bold.off'));
        } else {
          latest.current.say(
            latest.current.t(on ? 'kasl.editor.italic.on' : 'kasl.editor.italic.off'),
          );
        }
      },
    };
  });
  const [extensions] = useState(() => [
    ...buildExtensions(context),
    NavHighlight,
    ...(highlightFillIns ? [FillInHighlight] : []),
  ]);
  const fillInHelpId = useId();

  /* ---------- 검사 ---------- */
  const runLint = useCallback(
    (editor: Editor, translate: typeof t): EditorIssue[] =>
      lint(editor.state.doc, translate, {
        fileName: (fileId) => context.fileNames.get(fileId),
        background: context.background.light,
        fillIns: highlightFillIns,
        advice,
      }),
    [advice, context, highlightFillIns],
  );
  const lintTimer = useRef<ReturnType<typeof setTimeout>>(undefined);
  /** 본문에 든 이미지의 설명과 파일 id를 등록부에 옮겨 적는다(복사해 붙이거나 되돌릴 때 설명이 따라오게) */
  const syncRegistry = useCallback(
    (editor: Editor) => {
      editor.state.doc.descendants((node) => {
        if (node.type.name !== 'kaslImage') return true;
        const fileId: unknown = node.attrs['fileId'];
        if (typeof fileId === 'string') context.knownFiles.add(fileId);
        return false;
      });
      for (const image of collectImages(editor.state.doc)) {
        context.descriptions.set(image.fileId, {
          altState: image.altState,
          alt: image.alt,
          longDescription: image.longDescription,
        });
      }
    },
    [context],
  );

  /* ---------- 다른 글에서 복사한 이미지의 서버 사본 (ATAG B.1.2.2) ---------- */
  // 사본을 요청 중인 원본 id. 이어 붙여 넣어도 같은 원본을 두 번 요청하지 않는다
  const copying = useRef(new Set<string>());
  useEffect(() => {
    /** 자리 표시 가운데 사본을 기다리는 것의 위치(뒤에서부터 바꾸도록 뒤쪽이 먼저) */
    const pendingHolders = (editor: Editor, sources: ReadonlySet<string>) => {
      const found: { pos: number; node: PMNode }[] = [];
      editor.state.doc.descendants((node, pos) => {
        if (node.type.name !== 'kaslMissingImage') return true;
        const from: unknown = node.attrs['copyFrom'];
        if (node.attrs['copyState'] === 'pending' && typeof from === 'string' && sources.has(from))
          found.push({ pos, node });
        return false;
      });
      return found.reverse();
    };
    /** 결과를 본문에 반영한다: 만든 사본은 이미지로, 못 만든 것은 "만들 수 없었음" 자리 표시로. 되돌리기 기록에는 넣지 않는다 */
    const apply = (sources: ReadonlySet<string>, results: readonly EditorImageCopyResult[]) => {
      const editor = editorRef.current;
      if (editor === null || editor.isDestroyed) return { copied: 0, failed: 0 };
      const bySource = new Map(results.map((result) => [result.sourceFileId, result.copy]));
      const { tr, schema } = editor.state;
      let copied = 0;
      let failed = 0;
      for (const { pos, node } of pendingHolders(editor, sources)) {
        const copy = bySource.get(String(node.attrs['copyFrom']));
        const imageType = schema.nodes['kaslImage'];
        if (copy !== undefined && copy !== null && imageType !== undefined) {
          // 서버가 돌려준 새 id만 이 글의 파일로 받는다(원본 id는 본문에 들어가지 않는다)
          context.knownFiles.add(copy.fileId);
          context.fileNames.set(copy.fileId, copy.name);
          if (copy.altState !== null) {
            context.descriptions.set(copy.fileId, {
              altState: copy.altState,
              alt: copy.alt,
              longDescription: copy.longDescription,
            });
          }
          tr.replaceWith(
            pos,
            pos + node.nodeSize,
            imageType.create({
              fileId: copy.fileId,
              altState: copy.altState,
              alt: copy.alt,
              longDesc: copy.longDescription,
            }),
          );
          copied++;
        } else {
          tr.setNodeMarkup(pos, undefined, { ...node.attrs, copyFrom: null, copyState: 'failed' });
          failed++;
        }
      }
      if (copied + failed > 0) {
        tr.setMeta('addToHistory', false);
        editor.view.dispatch(tr);
      }
      return { copied, failed };
    };
    const report = (lines: string[]) => {
      if (lines.length === 0) return;
      setPasteLines((previous) => [...previous, ...lines]);
      latest.current.say(lines.join(' '));
    };
    copyImagesRef.current = () => {
      const editor = editorRef.current;
      if (editor === null) return;
      const { t: translate, services: current } = latest.current;
      const requests: { fileId: string; alt?: string }[] = [];
      const seen = new Set<string>();
      editor.state.doc.descendants((node) => {
        if (node.type.name !== 'kaslMissingImage') return true;
        const from: unknown = node.attrs['copyFrom'];
        if (
          node.attrs['copyState'] === 'pending' &&
          typeof from === 'string' &&
          !copying.current.has(from) &&
          !seen.has(from)
        ) {
          seen.add(from);
          const alt = String(node.attrs['alt'] ?? '');
          requests.push(alt === '' ? { fileId: from } : { fileId: from, alt });
        }
        return false;
      });
      if (requests.length === 0) return;
      const batch = requests.slice(0, MAX_IMAGE_COPIES);
      const over = new Set(requests.slice(MAX_IMAGE_COPIES).map((request) => request.fileId));
      const lines: string[] = [];
      if (over.size > 0) {
        const { failed } = apply(over, []);
        lines.push(
          translate('kasl.editor.paste.copyTooMany', { max: MAX_IMAGE_COPIES, count: failed }),
        );
      }
      const copyImages = current.copyImages;
      const sources = new Set(batch.map((request) => request.fileId));
      if (copyImages === undefined) {
        const { failed } = apply(sources, []);
        lines.push(translate('kasl.editor.paste.copyFailed', { count: failed }));
        report(lines);
        return;
      }
      report(lines);
      for (const source of sources) copying.current.add(source);
      copyImages(batch)
        .then((results) => {
          const { copied, failed } = apply(sources, results);
          const done: string[] = [];
          if (copied > 0)
            done.push(latest.current.t('kasl.editor.paste.copyDone', { count: copied }));
          if (failed > 0)
            done.push(latest.current.t('kasl.editor.paste.copyFailed', { count: failed }));
          report(done);
        })
        .catch(() => {
          apply(sources, []);
          report([latest.current.t('kasl.editor.paste.copyError')]);
        })
        .finally(() => {
          for (const source of sources) copying.current.delete(source);
        });
    };
  }, [context]);

  /* ---------- 키: 나가기, 도구 모음, 현재 서식 읽기, 도움말 ---------- */
  const escapeArmed = useRef(false);
  const lastBlock = useRef('');
  const enteredOnce = useRef(false);

  const leave = useCallback((view: EditorView, backward: boolean): boolean => {
    const all = tabbableElements(document.body).filter((element) => !view.dom.contains(element));
    const after = (element: HTMLElement) =>
      (view.dom.compareDocumentPosition(element) & Node.DOCUMENT_POSITION_FOLLOWING) !== 0;
    const target = backward
      ? all.findLast((element) => !after(element))
      : all.find((element) => after(element));
    if (target === undefined) return false;
    target.focus();
    return true;
  }, []);

  const focusToolbar = useCallback(() => {
    const toolbar = wrapperRef.current?.querySelector(`[${TOOLBAR_ATTRIBUTE}]`);
    toolbar?.querySelector<HTMLElement>('[tabindex="0"]')?.focus();
  }, []);

  /**
   * 눈으로 보이는 "현재 서식 읽기" 결과. 낭독기 알림과 같은 문장이다. 커서 이동·입력, Esc, [닫기]로 치운다.
   * 다른 알림(문단 종류, 서식 적용 등)은 보이지 않는다: 사용자가 직접 요청한 읽기만 띄운다
   */
  const [readout, setReadout] = useState<string | null>(null);
  const readFormat = useCallback(() => {
    const editor = editorRef.current;
    if (editor === null) return;
    const text = describeFormat(editor.state, latest.current.t, languageList);
    say(text);
    setReadout(text);
  }, [languageList, say]);
  const readFormatRef = useRef(readFormat);
  useEffect(() => {
    readFormatRef.current = readFormat;
  }, [readFormat]);

  /* ---------- 구조 단위 이동과 찾기 (ATAG A.3.4.1·A.3.5.1). 키 처리에서 쓰므로 에디터보다 먼저 둔다 ---------- */
  const [moveKind, setMoveKind] = useState<MoveKind>('heading');
  const [findOpen, setFindOpen] = useState(false);
  const [docVersion, setDocVersion] = useState(0);
  const findOpenRef = useRef(false);
  useEffect(() => {
    findOpenRef.current = findOpen;
  }, [findOpen]);
  const findInputRef = useRef<HTMLInputElement>(null);
  const moveRef = useRef<(direction: 'next' | 'prev') => void>(() => undefined);
  const cycleMoveKindRef = useRef<(forward: boolean) => void>(() => undefined);
  const openFindRef = useRef<() => void>(() => undefined);
  /** 바로 앞에 이동 명령으로 옮겨 간 자리. 선택과 본문이 그대로면 다음·이전을 이 자리에서 센다 */
  const lastMove = useRef<{
    kind: MoveKind;
    pos: number;
    selection: Selection;
    doc: PMNode;
  } | null>(null);

  const handle = useRef<RichTextEditorHandle>({
    getSnapshot: () => ({
      html: '',
      images: [],
      issues: [],
      canSave: true,
      hasRequestedImages: false,
    }),
    focus: () => undefined,
    goToIssue: () => undefined,
    goToFillIn: () => undefined,
  });
  const [api] = useState<RichTextEditorHandle>(() => ({
    getSnapshot: () => handle.current.getSnapshot(),
    focus: () => {
      handle.current.focus();
    },
    goToIssue: (issue) => {
      handle.current.goToIssue(issue);
    },
    goToFillIn: (index) => {
      handle.current.goToFillIn(index);
    },
  }));

  const editor = useEditor({
    extensions,
    content: initialValue?.html ?? '',
    // 스타일은 styles/editor.css에 있다. <style> 끼워 넣기는 CSP에 막힌다
    injectCSS: false,
    editorProps: {
      attributes: {
        id: editorId,
        role: 'textbox',
        'aria-multiline': 'true',
        'aria-label': label,
        class: 'kasl-editor-content',
      },
      // 커서를 보이게 스크롤하기 전에 도구 모음이 창 안에 있게 한다. 거짓을 돌려줘 스크롤은 ProseMirror가 그대로 한다
      scrollMargin: SCROLL_MARGIN,
      handleScrollToSelection: (view) => {
        revealTools({ view });
        return false;
      },
      handleKeyDown: (view, event) => {
        if (view.composing || MODIFIER_KEYS.has(event.key)) return false;
        const armed = escapeArmed.current;
        escapeArmed.current = false;
        const plain = !event.altKey && !event.ctrlKey && !event.metaKey;
        // Esc 뒤의 Tab은 편집 영역 밖으로 나간다 (KWCAG 부속서의 예시, ATAG A.3.1.2)
        if (armed && event.key === 'Tab' && plain) return leave(view, event.shiftKey);
        if (event.key === 'Escape' && plain && !event.shiftKey) {
          // 보이는 현재 서식 상자도 닫는다. 나가기 준비와 그 알림은 그대로다(낭독기 사용자에게는 상자가 없던 것과 같다)
          setReadout(null);
          escapeArmed.current = true;
          latest.current.say(latest.current.t('kasl.editor.escapeArmed'));
          return true;
        }
        if (event.altKey && !event.ctrlKey && !event.metaKey) {
          if (event.key === 'F10') {
            focusToolbar();
            return true;
          }
          if (event.key === 'F9') {
            readFormatRef.current();
            return true;
          }
          // Mac에서는 Alt+0이 다른 글자를 내므로 물리 키로 본다
          if (event.code === 'Digit0') {
            setDialog({ kind: 'help' });
            return true;
          }
          // 구조 단위 이동·찾기. Mac의 Option+Shift+F도 다른 글자를 내므로 물리 키로 본다
          if (event.key === 'PageDown' || event.key === 'PageUp') {
            const forward = event.key === 'PageDown';
            if (event.shiftKey) cycleMoveKindRef.current(forward);
            else moveRef.current(forward ? 'next' : 'prev');
            return true;
          }
          if (event.shiftKey && event.code === 'KeyF') {
            openFindRef.current();
            return true;
          }
        }
        return false;
      },
    },
    onFocus: () => {
      if (enteredOnce.current) return;
      enteredOnce.current = true;
      latest.current.say(latest.current.t('kasl.editor.enterHelp'));
    },
    onBlur: () => {
      escapeArmed.current = false;
    },
    onUpdate: ({ editor: updated, transaction }) => {
      clearTimeout(lintTimer.current);
      lintTimer.current = setTimeout(() => {
        syncRegistry(updated);
        setIssues(runLint(updated, latest.current.t));
      }, LINT_DELAY);
      // 사용자가 고친 것만 바깥에 알린다. 초점만 옮겼는데 에디터가 스스로 문서를 맞춘 것(이미지·표로 끝나는 본문 뒤에
      // 빈 문단을 붙이는 것 등)은 저장본이 같으므로 "저장하지 않은 변경"으로 치지 않는다
      if (transaction.docChanged) latest.current.onChange?.(api);
      // 찾기 칸이 열려 있으면 찾은 수를 다시 센다
      if (transaction.docChanged && findOpenRef.current) setDocVersion((version) => version + 1);
    },
    onTransaction: ({ editor: updated, transaction }) => {
      // 커서가 옮겨 가거나 글이 바뀌면 보이는 현재 서식은 지금 위치와 맞지 않는다. 초점 표시 등 메타만 바꾸는 트랜잭션은 두고 본다
      if (transaction.docChanged || transaction.selectionSet) setReadout(null);
      const block = describeBlock(updated.state, latest.current.t);
      const quiet =
        !transaction.docChanged ||
        transaction.getMeta('paste') === true ||
        transaction.getMeta('uiEvent') === 'paste' ||
        transaction.getMeta('uiEvent') === 'drop';
      // 문단의 종류가 바뀌면 알린다: 도구 모음, 자동 변환("1. " → 번호 목록), 제목 끝의 Enter 모두
      if (!quiet && block !== lastBlock.current) latest.current.say(block);
      lastBlock.current = block;
    },
    onSelectionUpdate: ({ editor: updated, transaction }) => {
      // 구조 단위 이동·찾기가 옮긴 선택은 그쪽이 자리를 알린다(겹쳐 읽히지 않게)
      if (transaction.getMeta(QUIET_SELECTION) === true) return;
      const { selection } = updated.state;
      if (!(selection instanceof NodeSelection)) return;
      // 이미지에 닿으면 파일 이름이 아니라 설명과 상태를 읽는다
      const { node } = selection;
      const { t: translate, say: speak } = latest.current;
      if (node.type.name === 'kaslImage') {
        speak(
          translate('kasl.editor.image.selected', { description: describeImage(node, translate) }),
        );
      } else if (node.type.name === 'kaslVideo') {
        speak(
          translate('kasl.editor.video.selected', { description: describeVideo(node, translate) }),
        );
      } else if (node.type.name === 'kaslMissingImage') {
        speak(translate('kasl.editor.missingImage.selected'));
      }
    },
  });
  useEffect(
    () => () => {
      clearTimeout(lintTimer.current);
    },
    [],
  );

  // 글이 길어도 도구 모음이 창 안에 있게 편집기 틀의 높이를 창에 맞춘다
  useLayoutEffect(
    () => trackEditorHeight(wrapperRef.current, frameRef.current, headRef.current, editor),
    [editor],
  );

  // 처음 한 번: 확장이 쓸 에디터를 알려 주고 불러온 본문의 파일을 등록부에 적는다
  useEffect(() => {
    editorRef.current = editor;
    lastBlock.current = describeBlock(editor.state, latest.current.t);
    syncRegistry(editor);
  }, [editor, syncRegistry]);
  // 불러온 본문의 검사 결과. 본문이 바뀌면 그때부터는 다시 검사한 결과(issues)를 쓴다
  const initialIssues = useMemo(() => runLint(editor, t), [editor, runLint, t]);
  const shownIssues = issues ?? initialIssues;

  useEffect(() => {
    let alive = true;
    services.listVideoProviders().then(
      (list) => {
        if (alive) setProviders(list);
      },
      () => {
        if (alive) setProviders([]);
      },
    );
    return () => {
      alive = false;
    };
    // 목록은 에디터를 열 때 한 번만 받는다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  /* ---------- 바깥에 내주는 창구 ---------- */
  const goToIssue = useCallback(
    (issue: EditorIssue) => {
      const { doc } = editor.state;
      const pos = Math.min(issue.pos, doc.content.size);
      const node = doc.nodeAt(pos);
      let selection: Selection;
      if (node === null || node.isText) selection = TextSelection.near(doc.resolve(pos));
      else if (node.isAtom) selection = NodeSelection.create(doc, pos);
      else selection = Selection.near(doc.resolve(pos + 1));
      editor.view.dispatch(editor.state.tr.setSelection(selection));
      showSelection(editor);
      editor.view.focus();
      say(t('kasl.editor.issues.moved', { where: describeBlock(editor.state, t) }));
      // 동영상의 문제(제목, 소리, 화면 해설 등)는 대화상자에서만 고칠 수 있으므로 바로 연다.
      // [이동]을 누른 키 입력이 끝난 뒤에 연다(`openLater`와 같은 이유로 그 Enter가 대화상자의 폼을 제출하지 않게)
      if (node?.type.name === 'kaslVideo' && issue.code.startsWith('video')) {
        setTimeout(() => {
          flushSync(() => {
            setDialog({ kind: 'video', pos });
          });
        }, 0);
      }
    },
    [editor, say, t],
  );

  /* ---------- 구조 단위 이동 (ATAG A.3.4.1) ---------- */
  /** 옮겨 간 자리를 한 문장으로: "대제목: 개요로 옮겼습니다.", "이미지로 옮겼습니다. 설명: …" */
  const describeMove = useCallback(
    (kind: MoveKind, node: PMNode | undefined, found: readonly EditorIssue[]): string => {
      if (kind === 'issue') {
        return t('kasl.editor.move.issue', {
          issues: found
            .map((issue) =>
              t('kasl.editor.move.issueItem', {
                level: t(
                  issue.level === 'error'
                    ? 'kasl.editor.issues.error'
                    : advice
                      ? 'kasl.editor.advice.level'
                      : 'kasl.editor.issues.warning',
                ),
                message: issue.message,
              }),
            )
            .join(' '),
        });
      }
      if (node === undefined) return '';
      if (kind === 'heading') {
        const text = node.textContent.trim();
        const level = headingName(Number(node.attrs['level']), t);
        return text === ''
          ? t('kasl.editor.move.emptyHeading', { kind: level })
          : t('kasl.editor.move.named', { kind: level, name: text });
      }
      if (kind === 'table') {
        const title: unknown = node.attrs['title'];
        return t('kasl.editor.move.named', {
          kind: moveKindName('table', t),
          name:
            typeof title === 'string' && title.trim() !== ''
              ? title.trim()
              : t('kasl.editor.table.untitled'),
        });
      }
      return t('kasl.editor.move.described', {
        kind: moveKindName('image', t),
        description:
          node.type.name === 'kaslImage'
            ? describeImage(node, t)
            : t('kasl.editor.format.missingImage'),
      });
    },
    [advice, t],
  );

  /**
   * 다음·이전 대상(도구 모음 "이동 대상"에서 고른 것)으로 커서를 옮기고 한 번 알린다. 끝을 넘어 돌지 않고 "다음 제목이
   * 없습니다"를 알린다. 초점은 옮기지 않는다: 편집 영역의 키로 부르면 편집 영역에, 도구 모음에서 누르면 도구 모음에 남아
   * 이어서 누를 수 있다. 제목·표는 칠해 보인다(도구 모음에 초점이 있으면 커서가 보이지 않으므로)
   */
  const move = useCallback(
    (direction: 'next' | 'prev') => {
      const current = editor.state;
      const kind = moveKind;
      const kindName = moveKindName(kind, t);
      const targets = moveTargets(current.doc, kind, kind === 'issue' ? runLint(editor, t) : []);
      if (targets.length === 0) {
        say(t('kasl.editor.move.noneAtAll', { kind: kindName }));
        return;
      }
      const last = lastMove.current;
      const from =
        last !== null &&
        last.kind === kind &&
        last.doc === current.doc &&
        last.selection.eq(current.selection)
          ? last.pos
          : null;
      const target = pickTarget(targets, current.selection, direction, from);
      if (target === undefined) {
        say(
          t(direction === 'next' ? 'kasl.editor.move.noneNext' : 'kasl.editor.move.nonePrev', {
            kind: kindName,
          }),
        );
        return;
      }
      const { doc } = current;
      const node = target.node ?? doc.nodeAt(target.pos);
      let selection: Selection;
      if (node === null || node.isText) selection = TextSelection.near(doc.resolve(target.pos));
      else if (node.isAtom) selection = NodeSelection.create(doc, target.pos);
      else selection = Selection.near(doc.resolve(target.pos + 1));
      let tr = current.tr.setSelection(selection).setMeta(QUIET_SELECTION, true);
      if (target.node !== undefined && !target.node.isAtom) {
        tr = setNavMark(tr, { from: target.pos, to: target.end, node: true });
      }
      editor.view.dispatch(tr);
      showSelection(editor);
      lastMove.current = {
        kind,
        pos: target.pos,
        selection: editor.state.selection,
        doc: editor.state.doc,
      };
      say(describeMove(kind, target.node, target.issues ?? []));
    },
    [describeMove, editor, moveKind, runLint, say, t],
  );

  /** 이동 대상을 고른다(도구 모음의 콤보박스, Alt+Shift+PageDown·PageUp) */
  const chooseMoveKind = useCallback(
    (kind: MoveKind) => {
      setMoveKind(kind);
      lastMove.current = null;
      say(t('kasl.editor.move.target', { kind: moveKindName(kind, t) }));
    },
    [say, t],
  );
  const cycleMoveKind = useCallback(
    (forward: boolean) => {
      const index = MOVE_KINDS.indexOf(moveKind);
      const step = forward ? 1 : MOVE_KINDS.length - 1;
      chooseMoveKind(MOVE_KINDS[(index + step) % MOVE_KINDS.length] ?? 'heading');
    },
    [chooseMoveKind, moveKind],
  );

  /* ---------- 찾기 (ATAG A.3.5.1) ---------- */
  /** 찾기 칸을 열고(열려 있으면 그대로) 찾을 글 칸으로 초점을 옮긴다. 이미 쓴 글은 골라 두어 바로 고쳐 칠 수 있다 */
  const openFind = useCallback(() => {
    setReadout(null);
    if (!findOpenRef.current) {
      findOpenRef.current = true;
      flushSync(() => {
        setFindOpen(true);
      });
    }
    findInputRef.current?.focus();
    findInputRef.current?.select();
  }, []);
  /** 찾기 칸을 닫고 찾은 자리(지금 선택)에서 이어 쓴다 */
  const closeFind = useCallback(() => {
    findOpenRef.current = false;
    setFindOpen(false);
    editor.view.focus();
  }, [editor]);
  useEffect(() => {
    moveRef.current = move;
    cycleMoveKindRef.current = cycleMoveKind;
    openFindRef.current = openFind;
  }, [cycleMoveKind, move, openFind]);

  /** `index`번째 작성할 자리를 고르고 무엇을 골랐는지 알린다 */
  const selectFillIn = useCallback(
    (index: number) => {
      const ranges = fillInsOf(editor.state);
      const range = ranges[index];
      if (range === undefined) return;
      editor.view.dispatch(
        editor.state.tr.setSelection(TextSelection.create(editor.state.doc, range.from, range.to)),
      );
      showSelection(editor);
      editor.view.focus();
      say(
        t('kasl.editor.fillIn.moved', { index: index + 1, count: ranges.length, text: range.text }),
      );
    },
    [editor, say, t],
  );

  // 레이아웃 효과로 바꿔 두어 `handleRef`가 붙는 순간(아래 `useImperativeHandle`)에는 이미 실제 저장본을 꺼낸다.
  // 수동 효과로 두면 그 사이에 저장을 누를 때 빈 자리(`html: ''`)의 저장본이 나가 본문이 빈 채로 저장될 수 있다
  useLayoutEffect(() => {
    handle.current = {
      getSnapshot: (): EditorSnapshot => {
        const found = runLint(editor, latest.current.t);
        const images = collectImages(editor.state.doc);
        return {
          html: toSavedHtml(editor.getHTML()),
          images,
          issues: found,
          canSave: found.every((issue) => issue.level !== 'error'),
          hasRequestedImages: images.some((image) => image.altState === 'REQUESTED'),
        };
      },
      focus: () => {
        editor.view.focus();
      },
      goToIssue,
      goToFillIn: (index) => {
        if (fillInsOf(editor.state)[index] === undefined) editor.view.focus();
        else selectFillIn(index);
      },
    };
  }, [editor, goToIssue, runLint, selectFillIn]);
  useImperativeHandle(handleRef, () => api, [api]);

  /* ---------- 대화상자 ---------- */
  const closeDialog = useCallback(
    (applied: boolean, message?: string) => {
      setDialog(null);
      // 대화상자가 사라진 뒤(초점이 연 자리로 돌아간 뒤)에 본문으로 옮긴다
      setTimeout(() => {
        // commands.focus()는 다음 화면 갱신까지 초점을 미룬다. 그 사이의 키 입력과 어긋나지 않게 바로 옮긴다
        if (applied) editor.view.focus();
        if (message !== undefined) say(message);
      }, 0);
    },
    [editor, say],
  );

  /* ---------- 도구 모음 ---------- */
  const state = useEditorState({
    editor,
    selector: ({ editor: current }) => ({
      bold: current.isActive('bold'),
      italic: current.isActive('italic'),
      blockType: blockTypeOf(current.state),
      bulletList: current.isActive('bulletList'),
      orderedList: current.isActive('orderedList'),
      quote: current.isActive('blockquote'),
      link: current.isActive('link'),
      colored: current.isActive('textColor'),
      empty: current.state.selection.empty,
      inTable: current.isActive('table'),
      canMerge: current.can().mergeCells(),
      canSplit: current.can().splitCell(),
      canRight: current.can().mergeWithNeighbor('right'),
      canDown: current.can().mergeWithNeighbor('down'),
      canUndo: current.can().undo(),
      canRedo: current.can().redo(),
      fillIns: fillInsOf(current.state).length,
      docEmpty: current.isEmpty,
    }),
  });

  /** 지금 커서 뒤의 작성할 자리를 고른다. 끝에서는 처음으로 돌아간다 */
  const nextFillIn = useCallback(() => {
    const ranges = fillInsOf(editor.state);
    if (ranges.length === 0) {
      say(t('kasl.editor.fillIn.none'));
      return;
    }
    const after = editor.state.selection.to;
    selectFillIn(
      Math.max(
        0,
        ranges.findIndex((range) => range.from >= after),
      ),
    );
  }, [editor, say, selectFillIn, t]);

  const groups = useMemo<ToolGroup[]>(() => {
    const chain = () => editor.chain();
    /** 명령을 실행하고, 됐으면 결과를 알린다 */
    const run = (command: () => boolean, done?: () => string) => () => {
      if (command() && done !== undefined) say(done());
    };
    const cell = () => {
      const position = cellPosition(editor.state);
      return position === null ? '' : describeCell(position, t);
    };
    const outside = state.inTable ? undefined : t('kasl.editor.disabled.outsideTable');
    const blockType: ToolSelect = {
      kind: 'select',
      id: 'blockType',
      label: t('kasl.editor.tool.blockType'),
      help: t('kasl.editor.tool.blockType.help'),
      options: BLOCK_TYPES.map((type) => ({ value: type, label: blockTypeName(type, t) })),
      value: state.blockType === 'mixed' || state.blockType === 'none' ? null : state.blockType,
      emptyText: t(
        state.blockType === 'mixed' ? 'kasl.editor.blockType.mixed' : 'kasl.editor.blockType.none',
      ),
      sizes: blockTypeTexts(t),
      shortcut: 'Control+Alt+0 Control+Alt+2 Control+Alt+3 Control+Alt+4',
      // 고르면 편집 영역으로 돌아가 이어 쓴다. 바뀐 모양은 문단 종류 알림(onTransaction)이 읽어 준다
      onSelect: (value) => {
        const level = Number(value.slice(1));
        if (value === 'paragraph') chain().setParagraph().run();
        else if (isHeadingLevel(level)) chain().setHeading({ level }).run();
        editor.view.focus();
      },
    };
    const tools: Record<ToolId, Tool> = {
      blockType,
      bold: {
        id: 'bold',
        label: t('kasl.editor.tool.bold'),
        pressed: state.bold,
        shortcut: 'Control+B',
        run: run(
          () => chain().toggleBold().run(),
          () => t(editor.isActive('bold') ? 'kasl.editor.bold.on' : 'kasl.editor.bold.off'),
        ),
      },
      italic: {
        id: 'italic',
        label: t('kasl.editor.tool.italic'),
        pressed: state.italic,
        shortcut: 'Control+I',
        run: run(
          () => chain().toggleItalic().run(),
          () => t(editor.isActive('italic') ? 'kasl.editor.italic.on' : 'kasl.editor.italic.off'),
        ),
      },
      color: {
        id: 'color',
        label: t('kasl.editor.tool.color'),
        popup: true,
        disabledReason:
          state.empty && !state.colored ? t('kasl.editor.disabled.selectText') : undefined,
        run: () => {
          setDialog({ kind: 'color' });
        },
      },
      lang: {
        id: 'lang',
        label: t('kasl.editor.tool.lang'),
        popup: true,
        run: () => {
          setDialog({ kind: 'lang' });
        },
      },
      bulletList: {
        id: 'bulletList',
        label: t('kasl.editor.tool.bulletList'),
        pressed: state.bulletList,
        run: run(() => chain().toggleBulletList().run()),
      },
      orderedList: {
        id: 'orderedList',
        label: t('kasl.editor.tool.orderedList'),
        pressed: state.orderedList,
        run: run(() => chain().toggleOrderedList().run()),
      },
      quote: {
        id: 'quote',
        label: t('kasl.editor.tool.quote'),
        pressed: state.quote,
        run: run(() => chain().toggleBlockquote().run()),
      },
      link: {
        id: 'link',
        label: t('kasl.editor.tool.link'),
        pressed: state.link,
        popup: true,
        run: () => {
          setDialog({ kind: 'link' });
        },
      },
      image: {
        id: 'image',
        label: t('kasl.editor.tool.image'),
        popup: true,
        run: () => {
          setDialog({ kind: 'image' });
        },
      },
      table: {
        id: 'table',
        label: t('kasl.editor.tool.table'),
        popup: true,
        disabledReason: state.inTable ? t('kasl.editor.disabled.insideTable') : undefined,
        run: () => {
          setDialog({ kind: 'table' });
        },
      },
      video: {
        id: 'video',
        label: t('kasl.editor.tool.video'),
        popup: true,
        disabledReason:
          providers.length === 0 ? t('kasl.editor.disabled.noVideoProviders') : undefined,
        run: () => {
          setDialog({ kind: 'video' });
        },
      },
      rule: {
        id: 'rule',
        label: t('kasl.editor.tool.rule'),
        run: run(
          () => chain().setHorizontalRule().run(),
          () => t('kasl.editor.rule.inserted'),
        ),
      },
      tableTitle: {
        id: 'tableTitle',
        label: t('kasl.editor.tool.tableTitle'),
        popup: true,
        shortcut: 'Alt+Enter',
        disabledReason: outside,
        run: () => {
          const pos = findTablePos(editor.state);
          if (pos !== null) setDialog({ kind: 'table', pos });
        },
      },
      rowAdd: {
        id: 'rowAdd',
        label: t('kasl.editor.tool.rowAdd'),
        disabledReason: outside,
        run: run(
          () => chain().addRowAfter().run(),
          () => `${t('kasl.editor.table.rowAdded')} ${cell()}`,
        ),
      },
      rowDelete: {
        id: 'rowDelete',
        label: t('kasl.editor.tool.rowDelete'),
        disabledReason: outside,
        run: run(
          () => chain().deleteRow().run(),
          () => `${t('kasl.editor.table.rowDeleted')} ${cell()}`,
        ),
      },
      columnAdd: {
        id: 'columnAdd',
        label: t('kasl.editor.tool.columnAdd'),
        disabledReason: outside,
        run: run(
          () => chain().addColumnAfter().run(),
          () => `${t('kasl.editor.table.columnAdded')} ${cell()}`,
        ),
      },
      columnDelete: {
        id: 'columnDelete',
        label: t('kasl.editor.tool.columnDelete'),
        disabledReason: outside,
        run: run(
          () => chain().deleteColumn().run(),
          () => `${t('kasl.editor.table.columnDeleted')} ${cell()}`,
        ),
      },
      mergeRight: {
        id: 'mergeRight',
        label: t('kasl.editor.tool.mergeRight'),
        disabledReason: state.canRight ? undefined : (outside ?? t('kasl.editor.disabled.noRight')),
        run: run(
          () => chain().mergeWithNeighbor('right').run(),
          () => `${t('kasl.editor.table.mergedRight')} ${cell()}`,
        ),
      },
      mergeDown: {
        id: 'mergeDown',
        label: t('kasl.editor.tool.mergeDown'),
        disabledReason: state.canDown ? undefined : (outside ?? t('kasl.editor.disabled.noDown')),
        run: run(
          () => chain().mergeWithNeighbor('down').run(),
          () => `${t('kasl.editor.table.mergedDown')} ${cell()}`,
        ),
      },
      mergeSelected: {
        id: 'mergeSelected',
        label: t('kasl.editor.tool.mergeSelected'),
        disabledReason: state.canMerge
          ? undefined
          : (outside ?? t('kasl.editor.disabled.selectCells')),
        run: run(
          () => chain().mergeCells().run(),
          () => `${t('kasl.editor.table.mergedSelected')} ${cell()}`,
        ),
      },
      split: {
        id: 'split',
        label: t('kasl.editor.tool.split'),
        disabledReason: state.canSplit
          ? undefined
          : (outside ?? t('kasl.editor.disabled.notMerged')),
        run: run(
          () => chain().splitCell().run(),
          () => `${t('kasl.editor.table.split')} ${cell()}`,
        ),
      },
      headerRow: {
        id: 'headerRow',
        label: t('kasl.editor.tool.headerRow'),
        disabledReason: outside,
        run: run(
          () => chain().toggleHeaderRow().run(),
          () => t('kasl.editor.table.headerRowToggled'),
        ),
      },
      headerColumn: {
        id: 'headerColumn',
        label: t('kasl.editor.tool.headerColumn'),
        disabledReason: outside,
        run: run(
          () => chain().toggleHeaderColumn().run(),
          () => t('kasl.editor.table.headerColumnToggled'),
        ),
      },
      tableDelete: {
        id: 'tableDelete',
        label: t('kasl.editor.tool.tableDelete'),
        disabledReason: outside,
        run: run(
          () => chain().deleteTable().run(),
          () => t('kasl.editor.table.deleted'),
        ),
      },
      undo: {
        id: 'undo',
        label: t('kasl.editor.tool.undo'),
        shortcut: 'Control+Z',
        disabledReason: state.canUndo ? undefined : t('kasl.editor.disabled.noUndo'),
        run: run(
          () => chain().undo().run(),
          () => t('kasl.editor.undo.done'),
        ),
      },
      redo: {
        id: 'redo',
        label: t('kasl.editor.tool.redo'),
        shortcut: 'Control+Shift+Z',
        disabledReason: state.canRedo ? undefined : t('kasl.editor.disabled.noRedo'),
        run: run(
          () => chain().redo().run(),
          () => t('kasl.editor.redo.done'),
        ),
      },
      readFormat: {
        id: 'readFormat',
        label: t('kasl.editor.tool.readFormat'),
        shortcut: 'Alt+F9',
        run: readFormat,
      },
      moveTarget: {
        kind: 'select',
        id: 'moveTarget',
        label: t('kasl.editor.tool.moveTarget'),
        help: t('kasl.editor.tool.moveTarget.help'),
        options: MOVE_KINDS.map((kind) => ({ value: kind, label: moveKindName(kind, t) })),
        value: moveKind,
        emptyText: '',
        sizes: moveKindTexts(t),
        shortcut: 'Alt+Shift+PageDown Alt+Shift+PageUp',
        // 고르면 도구 모음에 남는다: 바로 옆의 [이전]·[다음]으로 이어 간다
        onSelect: (value) => {
          if (isMoveKind(value)) chooseMoveKind(value);
        },
      },
      movePrev: {
        id: 'movePrev',
        label: t('kasl.editor.tool.movePrev', { kind: moveKindName(moveKind, t) }),
        shortcut: 'Alt+PageUp',
        run: () => {
          move('prev');
        },
      },
      moveNext: {
        id: 'moveNext',
        label: t('kasl.editor.tool.moveNext', { kind: moveKindName(moveKind, t) }),
        shortcut: 'Alt+PageDown',
        run: () => {
          move('next');
        },
      },
      find: {
        id: 'find',
        label: t('kasl.editor.tool.find'),
        shortcut: 'Alt+Shift+F',
        run: openFind,
      },
      help: {
        id: 'help',
        label: t('kasl.editor.tool.help'),
        popup: true,
        shortcut: 'Alt+0',
        run: () => {
          setDialog({ kind: 'help' });
        },
      },
    };
    // 묶음과 차례는 불러오는 동안의 자리와 같은 `toolbarLayout`을 따른다
    return toolbarLayout(images, videos).map(({ group, tools: ids }) => ({
      id: group,
      label: t(`kasl.editor.group.${group}`),
      // 표 밖에서 표 도구를 쓸 수 없는 이유는 버튼마다가 아니라 묶음 끝에 한 번만 글로 보인다
      ...(group === 'table'
        ? { note: { text: t('kasl.editor.disabled.outsideTable'), shown: !state.inTable } }
        : {}),
      items: ids.map((id) => tools[id]),
    }));
  }, [
    chooseMoveKind,
    editor,
    images,
    move,
    moveKind,
    openFind,
    providers.length,
    readFormat,
    say,
    state,
    t,
    videos,
  ]);

  const errorCount = shownIssues.filter((issue) => issue.level === 'error').length;
  const warningCount = shownIssues.length - errorCount;
  // 빈 본문에 "문제가 없습니다"를 보이면 아래의 "본문 입력란이 비어 있습니다" 오류와 반대로 읽힌다
  const noIssues = state.docEmpty ? 'empty' : 'none';
  const issuesHeading =
    errorCount > 0
      ? warningCount > 0
        ? 'both'
        : 'errors'
      : warningCount > 0
        ? 'warnings'
        : noIssues;
  const issuesTone =
    errorCount > 0 ? 'error' : warningCount > 0 ? (advice ? 'advice' : 'warning') : noIssues;

  const closePasteReport = () => {
    setPasteLines([]);
    // 닫기 버튼이 사라져 초점을 잃지 않게 본문의 원래 자리로 돌아가고, 그 자리가 보이게 한다
    editor.view.focus();
    showSelection(editor);
  };

  return (
    <div ref={wrapperRef} role="group" aria-label={t('kasl.editor.region', { label })}>
      {highlightFillIns && (
        // 남은 수는 글로만 둔다(live 영역이 아니다): 입력할 때마다 읽히지 않게. 다음 자리로 옮길 때 그 자리를 읽는다
        <div className="mb-2 flex flex-wrap items-center gap-2" data-kasl-fill-in-bar="">
          <p>{t('kasl.editor.fillIn.remaining', { count: state.fillIns })}</p>
          <Button
            size="sm"
            aria-disabled={state.fillIns === 0 ? true : undefined}
            aria-describedby={state.fillIns === 0 ? fillInHelpId : undefined}
            onClick={nextFillIn}
          >
            {t('kasl.editor.fillIn.next')}
          </Button>
          {state.fillIns === 0 && (
            <span id={fillInHelpId} className="text-text-muted">
              {t('kasl.editor.fillIn.none')}
            </span>
          )}
        </div>
      )}
      {/* 편집기 틀(KRDS): 도구 모음과 편집 영역을 네 변 테두리 하나로 묶는다. 편집 영역에 초점이 있으면 틀의 네 변에 2px 초점 선을 그린다(`editor.css`) */}
      <div ref={frameRef} className="kasl-editor-frame">
        <div ref={headRef}>
          <Toolbar
            label={t('kasl.editor.toolbar', { label })}
            controls={editorId}
            groups={groups}
            onEscape={() => {
              setReadout(null);
              editor.view.focus();
            }}
            onDisabled={(item) => {
              say(
                t('kasl.editor.disabled.announce', {
                  name: item.label,
                  reason: item.disabledReason ?? '',
                }),
              );
            }}
          />
          {findOpen && (
            <FindBar
              editor={editor}
              docVersion={docVersion}
              inputRef={findInputRef}
              say={say}
              onClose={closeFind}
            />
          )}
          {readout !== null && (
            <FormatReadout
              text={readout}
              label={t('kasl.editor.readout.label')}
              closeText={t('kasl.editor.readout.close')}
              closeLabel={t('kasl.editor.readout.closeNamed')}
              onClose={() => {
                setReadout(null);
                // 닫기 버튼이 사라져 초점을 잃지 않게 본문의 원래 자리로 돌아간다
                editor.view.focus();
              }}
            />
          )}
        </div>
        <EditorContent editor={editor} />
      </div>
      <StatusArea>
        <p className={STATUS_HELP}>{t('kasl.editor.help.short')}</p>

        {pasteLines.length > 0 && (
          <section
            aria-labelledby={pasteHeadingId}
            className={STATUS_SECTION}
            data-kasl-paste-report=""
            data-kasl-status-grows=""
          >
            <div className="flex items-start justify-between gap-3">
              <SectionHeading id={pasteHeadingId} className="font-bold">
                {t(fromDrop ? 'kasl.editor.drop.heading' : 'kasl.editor.paste.heading')}
              </SectionHeading>
              <Button
                size="sm"
                aria-label={t(
                  fromDrop ? 'kasl.editor.drop.closeNamed' : 'kasl.editor.paste.closeNamed',
                )}
                onClick={closePasteReport}
                onKeyDown={(event) => {
                  if (event.key !== 'Escape') return;
                  event.preventDefault();
                  closePasteReport();
                }}
              >
                {t('kasl.editor.paste.close')}
              </Button>
            </div>
            <ul className={`list-disc pl-6 ${STATUS_TEXT}`}>
              {pasteLines.map((line) => (
                <li key={line}>{line}</li>
              ))}
            </ul>
          </section>
        )}

        <section aria-labelledby={issuesHeadingId} className={STATUS_SECTION}>
          {/* 자동 검사의 결과. 아래의 확인 목록과 섞이지 않게 `[data-kasl-issues] li`는 문제만 가리킨다 */}
          <div data-kasl-issues="">
            <IssuesHelp>
              <SectionHeading id={issuesHeadingId} className="font-bold">
                <IssuesTitle tone={issuesTone}>
                  {t(`kasl.editor.issues.heading.${issuesHeading}`, {
                    errors: errorCount,
                    warnings: warningCount,
                  })}
                </IssuesTitle>
              </SectionHeading>
            </IssuesHelp>
            {advice && warningCount > 0 && (
              <p className={`mt-1 ${STATUS_TEXT}`} data-kasl-status-grows="">
                {t('kasl.editor.advice.intro')}
              </p>
            )}
            {shownIssues.length > 0 && (
              <ul className={`mt-2 flex flex-col gap-2 ${STATUS_TEXT}`} data-kasl-status-grows="">
                {shownIssues.map((issue, index) => (
                  <li
                    // 같은 문제가 여러 곳에 있을 수 있어 자리까지 넣어 구분한다
                    key={`${issue.code}-${issue.pos}-${index}`}
                    data-level={issue.level}
                    className="flex flex-wrap items-center gap-2"
                  >
                    <StatusBadge
                      tone={issue.level === 'error' ? 'danger' : advice ? 'info' : 'warning'}
                    >
                      {t(
                        issue.level === 'error'
                          ? 'kasl.editor.issues.error'
                          : advice
                            ? 'kasl.editor.advice.level'
                            : 'kasl.editor.issues.warning',
                      )}
                    </StatusBadge>
                    {/* 좁은 화면에서는 버튼이 다음 줄로 내려가 글이 세로로 길어지지 않는다 */}
                    <span className="min-w-0 grow basis-48">{issue.message}</span>
                    <Button
                      size="sm"
                      aria-label={t('kasl.editor.issues.goToNamed', { message: issue.message })}
                      onClick={() => {
                        goToIssue(issue);
                      }}
                    >
                      {t('kasl.editor.issues.goTo')}
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </div>
          {/* 자동 검사가 못 잡는 것 */}
          <ManualChecks images={images} />
        </section>
      </StatusArea>

      {dialog?.kind === 'image' && (
        <ImageDialog
          editor={editor}
          close={closeDialog}
          pos={dialog.pos}
          file={dialog.file}
          replace={dialog.replace}
          context={context}
          upload={services.uploadImage}
          slot={imageSlot}
          limits={imageLimits}
          descriptionStates={imageDescriptionStates}
        />
      )}
      {dialog?.kind === 'table' && (
        <TableDialog editor={editor} close={closeDialog} pos={dialog.pos} />
      )}
      {dialog?.kind === 'video' && (
        <VideoDialog editor={editor} close={closeDialog} pos={dialog.pos} providers={providers} />
      )}
      {dialog?.kind === 'link' && <LinkDialog editor={editor} close={closeDialog} />}
      {dialog?.kind === 'color' && (
        <ColorDialog editor={editor} close={closeDialog} background={contentBackground} />
      )}
      {dialog?.kind === 'lang' && (
        <LangDialog editor={editor} close={closeDialog} languages={languageList} />
      )}
      {dialog?.kind === 'help' && <HelpDialog close={closeDialog} />}
    </div>
  );
}
