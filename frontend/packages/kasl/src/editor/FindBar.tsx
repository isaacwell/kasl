import { useKaslEditorT } from './messages/index.ts';
import type { Editor } from '@tiptap/core';
import { NodeSelection, Selection, TextSelection } from '@tiptap/pm/state';
import {
  type KeyboardEvent,
  type MouseEvent,
  type RefObject,
  useEffect,
  useId,
  useMemo,
  useRef,
  useState,
} from 'react';
import { isComposingKey } from '../headless/a11y/keys.ts';
import { controlClass, helpClass, labelClass } from '../ui/form.tsx';
import { Button } from '../ui/Button.tsx';
import { describeBlock } from './describe.ts';
import { showSelection } from './height.ts';
import { setNavMark } from './nav-highlight.ts';
import {
  type FindMatch,
  type FindSource,
  findMatches,
  selectsNode,
  stepMatch,
} from './navigate.ts';

/** 찾은 수를 알리기까지 입력이 멈춰야 하는 시간(ms). 칠 때마다 읽히지 않게 */
const COUNT_DELAY = 500;

/** 선택을 옮긴 트랜잭션에 붙여, 이미지를 고른 알림(`onSelectionUpdate`)이 찾기 알림과 겹쳐 읽히지 않게 한다 */
export const QUIET_SELECTION = 'kaslQuietSelection';

/** 찾기 칸을 찾는 표식(E2E) */
export const FIND_BAR_ATTRIBUTE = 'data-kasl-find';

export interface FindBarProps {
  editor: Editor;
  /** 본문이 바뀔 때마다 늘어나는 수. 찾은 곳을 다시 센다 */
  docVersion: number;
  inputRef: RefObject<HTMLInputElement | null>;
  say: (message: string) => void;
  /** 닫는다. 부르는 쪽이 찾은 자리(지금 선택)로 편집 영역에 초점을 돌려보낸다 */
  onClose: () => void;
}

/**
 * 본문 찾기 (ATAG A.3.5.1). 도구 모음 아래(편집기 틀 안)의 찾기 칸이다. 대화상자가 아니라서 본문을 가리지 않는다.
 *
 * - 본문 글과 함께 브라우저 찾기(Ctrl+F)로는 찾을 수 없는 대체 텍스트(이미지 설명·이미지 내용 글, 표 제목·요약, 동영상 제목·대본)를
 *   찾는다. Ctrl+F는 브라우저 찾기로 남긴다.
 * - Enter는 다음, Shift+Enter는 이전, Esc는 닫고 찾은 자리에서 이어 쓴다. 찾은 곳으로 편집 영역의 선택을 옮기고(이미지 설명에서
 *   찾았으면 그 이미지를 고른다) 칠해 보인다. 초점은 찾기 칸에 남아 이어 찾을 수 있다.
 * - "3/7"처럼 위치와 찾은 자리(본문, 이미지 설명 등)를 글로 보이고, 같은 내용과 앞뒤 글을 알림 영역으로 한 번 읽는다.
 *   찾은 수는 입력을 멈추면 한 번 읽는다. 이 칸은 live 영역이 아니다(두 번 읽히지 않게).
 */
export function FindBar({ editor, docVersion, inputRef, say, onClose }: FindBarProps) {
  const t = useKaslEditorT();
  const id = useId();
  const inputId = `${id}-input`;
  const helpId = `${id}-help`;
  const statusId = `${id}-status`;
  const [query, setQuery] = useState('');
  // 지금 보이는 찾은 곳. 찾는 글이나 본문이 바뀌면 처음부터 다시 센다
  const [current, setCurrent] = useState<{ index: number; key: string } | null>(null);
  const key = `${String(docVersion)}:${query}`;
  const matches = useMemo<FindMatch[]>(
    () => findMatches(editor.state.doc, query),
    // docVersion이 본문이 바뀐 것을 알린다
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [editor, query, docVersion],
  );
  const index = current !== null && current.key === key ? current.index : null;

  const sourceText = (source: FindSource) => t(`kasl.editor.find.in.${source}`);

  // 찾은 수는 입력을 멈춘 뒤 한 번 읽는다
  const countTimer = useRef<ReturnType<typeof setTimeout>>(undefined);
  useEffect(() => {
    clearTimeout(countTimer.current);
    if (query.trim() === '') return undefined;
    countTimer.current = setTimeout(() => {
      say(
        matches.length === 0
          ? t('kasl.editor.find.none')
          : t('kasl.editor.find.count', { count: matches.length }),
      );
    }, COUNT_DELAY);
    return () => {
      clearTimeout(countTimer.current);
    };
    // 찾는 글이 바뀔 때만 읽는다(본문을 고칠 때마다 읽지 않는다)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query]);

  // 닫으면 칠한 표시를 지운다
  useEffect(
    () => () => {
      if (!editor.isDestroyed) editor.view.dispatch(setNavMark(editor.state.tr, null));
    },
    [editor],
  );

  const go = (direction: 'next' | 'prev') => {
    clearTimeout(countTimer.current);
    if (query.trim() === '') {
      say(t('kasl.editor.find.empty'));
      return;
    }
    const found = findMatches(editor.state.doc, query);
    const step = stepMatch(found, index, editor.state.selection.from, direction);
    const match = step === null ? undefined : found[step.index];
    if (step === null || match === undefined) {
      editor.view.dispatch(setNavMark(editor.state.tr, null));
      say(t('kasl.editor.find.none'));
      return;
    }
    const { doc } = editor.state;
    const node = selectsNode(match.source);
    let selection: Selection;
    if (match.source === 'text') selection = TextSelection.create(doc, match.from, match.to);
    else if (node) selection = NodeSelection.create(doc, match.from);
    else selection = Selection.near(doc.resolve(match.from + 1));
    const tr = setNavMark(editor.state.tr.setSelection(selection), {
      from: match.from,
      to: match.to,
      node: match.source !== 'text',
    }).setMeta(QUIET_SELECTION, true);
    editor.view.dispatch(tr);
    showSelection(editor);
    setCurrent({ index: step.index, key });
    const where =
      match.source === 'text' ? describeBlock(editor.state, t) : sourceText(match.source);
    const position = t('kasl.editor.find.position', {
      index: step.index + 1,
      count: found.length,
    });
    const wrapped = step.wrapped
      ? `${t(direction === 'next' ? 'kasl.editor.find.wrappedNext' : 'kasl.editor.find.wrappedPrev')} `
      : '';
    say(`${wrapped}${t('kasl.editor.find.at', { position, where, text: match.context })}`);
  };

  // 찾기 칸 어디서든 Esc는 닫고 찾은 자리로 돌아간다
  const escape = (event: KeyboardEvent) => {
    if (event.key !== 'Escape') return;
    event.preventDefault();
    onClose();
  };
  const keepFocus = (event: MouseEvent) => {
    // 눌러도 찾기 칸의 초점이 남게(이어서 Enter로 찾을 수 있게)
    event.preventDefault();
  };

  const shown = index === null ? undefined : matches[index];
  let status: string;
  if (query.trim() === '') status = '';
  else if (matches.length === 0) status = t('kasl.editor.find.none');
  else if (index === null || shown === undefined)
    status = t('kasl.editor.find.count', { count: matches.length });
  else
    status = t('kasl.editor.find.status', {
      position: t('kasl.editor.find.position', { index: index + 1, count: matches.length }),
      where: sourceText(shown.source),
    });

  return (
    <div
      role="search"
      aria-label={t('kasl.editor.find.label')}
      className="bg-surface border-line flex flex-col gap-1 border-b px-3 py-2"
      {...{ [FIND_BAR_ATTRIBUTE]: '' }}
    >
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <label htmlFor={inputId} className={labelClass}>
          {t('kasl.editor.find.input')}
        </label>
        <input
          ref={inputRef}
          id={inputId}
          type="text"
          value={query}
          autoComplete="off"
          aria-describedby={`${statusId} ${helpId}`}
          className={`${controlClass} max-w-64 min-w-40 flex-1`}
          onChange={(event) => {
            setQuery(event.target.value);
          }}
          onKeyDown={(event) => {
            if (isComposingKey(event)) return;
            if (event.key === 'Enter') {
              event.preventDefault();
              go(event.shiftKey ? 'prev' : 'next');
            } else {
              escape(event);
            }
          }}
        />
        <Button
          size="sm"
          aria-label={t('kasl.editor.find.prevNamed')}
          onMouseDown={keepFocus}
          onKeyDown={escape}
          onClick={() => {
            go('prev');
          }}
        >
          {t('kasl.editor.find.prev')}
        </Button>
        <Button
          size="sm"
          aria-label={t('kasl.editor.find.nextNamed')}
          onMouseDown={keepFocus}
          onKeyDown={escape}
          onClick={() => {
            go('next');
          }}
        >
          {t('kasl.editor.find.next')}
        </Button>
        <p id={statusId} className="min-w-0 flex-1 tabular-nums" data-kasl-find-status="">
          {status}
        </p>
        <Button
          size="sm"
          aria-label={t('kasl.editor.find.closeNamed')}
          onClick={onClose}
          onKeyDown={escape}
        >
          {t('kasl.editor.find.close')}
        </Button>
      </div>
      <p id={helpId} className={helpClass}>
        {t('kasl.editor.find.help')}
      </p>
    </div>
  );
}
