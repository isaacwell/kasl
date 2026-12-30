import { useKaslEditorT } from './messages/index.ts';
import { Suspense, lazy, useCallback, useLayoutEffect, useRef } from 'react';
import { ToolbarPlaceholder } from './Toolbar.tsx';
import { blockTypeTexts } from './block-type.ts';
import { SELECT_TOOLS, toolbarLayout } from './toolbar-layout.ts';
import { loadEditor } from './load.ts';
import { moveKindTexts } from './move-kinds.ts';
import { ManualChecks } from './ManualChecks.tsx';
import { usePressWatch, useWaitForRelease } from './press.ts';
import { IssuesTitle, STATUS_HELP, STATUS_SECTION, StatusArea } from './StatusArea.tsx';
import type { RichTextEditorProps } from './types.ts';

// 에디터 구현(Tiptap, 약 150KB gzip)은 화면에 에디터가 놓일 때에만 불러온다.
// 이 파일은 구현을 정적으로 가져오지 않으므로 관리자 화면과 공개 화면의 첫 묶음에 에디터 구현이 들어가지 않는다.
// 관리자 화면은 쉬는 틈에 같은 함수로 미리 받아 둔다(`prefetchEditor`)
const EditorImpl = lazy(loadEditor);

type EditorT = ReturnType<typeof useKaslEditorT>;

/**
 * 도구 모음의 묶음과 도구. `EditorImpl`의 도구 모음과 같은 묶음·차례(`toolbarLayout`)와 같은 묶음 이름이다. 아이콘 도구는 같은
 * 크기의 네모로, 콤보박스는 같은 글로 폭을 잡는다. 다르면 불러온 뒤 도구 모음의 줄 수가 달라져 화면이 밀린다(E2E `content.spec.ts`가 비교한다).
 */
function toolbarShape(t: EditorT, images: boolean, videos: boolean) {
  return toolbarLayout(images, videos).map(({ group, tools }) => ({
    id: group,
    label: t(`kasl.editor.group.${group}`),
    ...(group === 'table' ? { note: t('kasl.editor.disabled.outsideTable') } : {}),
    tools: tools.map((id) =>
      SELECT_TOOLS.has(id)
        ? { id, sizes: id === 'moveTarget' ? moveKindTexts(t) : blockTypeTexts(t) }
        : { id },
    ),
  }));
}

/**
 * 에디터를 불러오는 동안의 자리. 에디터와 같은 틀(도구 모음, 편집 영역의 최소 높이, 아래의 상태 영역)을 그려
 * 불러온 뒤에 아래 칸이 밀리지 않게 한다. 밀리는 순간의 누름은 브라우저에 따라 사라질 수 있다(WebKit).
 * 본문이 편집 영역의 최소 높이보다 길거나 검사 목록이 있으면 그만큼은 불러온 뒤에 늘어난다. 그래서 누르고 있는 동안에는 에디터로
 * 바꾸지 않는다(`AfterRelease`).
 *
 * 접근성: 불러오는 중임은 편집 영역 자리의 상태 글(`role="status"`)로 알린다. 나머지 틀은 보조기기에 숨기고, 초점을 받는
 * 것이 없어 불러온 뒤에도 초점이 옮겨지지 않는다.
 */
function EditorLoading({
  label,
  images,
  videos,
  measureRef,
}: {
  label: string;
  images: boolean;
  videos: boolean;
  measureRef: (element: HTMLDivElement | null) => (() => void) | undefined;
}) {
  const t = useKaslEditorT();
  const groups = toolbarShape(t, images, videos);
  return (
    <div ref={measureRef} data-kasl-editor-loading={label}>
      <div className="kasl-editor-frame">
        <div>
          <ToolbarPlaceholder groups={groups} />
        </div>
        <div className="kasl-editor-placeholder">
          <p role="status">{t('kasl.editor.loading')}</p>
        </div>
      </div>
      <StatusArea>
        <p aria-hidden="true" className={STATUS_HELP}>
          {t('kasl.editor.help.short')}
        </p>
        {/* 저장 전 검사(제목 한 줄과 직접 확인할 내용)의 자리. 검사 전이므로 글은 보이지 않는다 */}
        <div aria-hidden="true" inert className={STATUS_SECTION}>
          <div className="invisible">
            <div className="font-bold">
              <IssuesTitle tone="none">{t('kasl.editor.issues.heading.none')}</IssuesTitle>
            </div>
            <ManualChecks images={images} placeholder />
          </div>
        </div>
      </StatusArea>
    </div>
  );
}

/**
 * 포인터를 누르고 있으면 뗄 때까지 자리를 그대로 둔다. `EditorImpl` 바로 앞의 형제로 둔다. 누르는 사이에 에디터로 바뀌면 본문이 긴
 * 만큼 아래의 버튼이 밀려, 떼는 곳이 다른 요소가 되어 클릭이 사라진다(예: 처리방침 초안을 열자마자 누른 [초안 삭제])
 */
function AfterRelease() {
  useWaitForRelease();
  return null;
}

/** 에디터의 틀이 붙은 커밋의 레이아웃 효과에서 부른다. `EditorImpl` 바로 뒤의 형제로 둔다 */
function AfterEditorMount({ onMounted }: { onMounted: () => (() => void) | undefined }) {
  useLayoutEffect(onMounted, [onMounted]);
  return null;
}

/**
 * 본문 에디터. 에디터는 하나이고, 화면 낭독기와 키보드만으로 글을 쓰고 고칠 수 있다.
 *
 * - 저장 형식은 허용 목록 HTML이다. 이미지는 파일 id만 담고, 설명은 `images` 목록으로 따로 주고받는다.
 * - 서버와 주고받는 것(이미지 주소, 올리기, 동영상 출처)은 `services`로 넣는다.
 * - 저장본은 `handleRef`의 `getSnapshot()`으로 꺼낸다. `canSave`가 false면 저장하지 않고 검사 목록을 보인다.
 * - 구현을 불러오는 동안은 같은 높이의 자리를 그린다(`EditorLoading`).
 *
 * 자리를 에디터로 바꾸는 한 번의 커밋 안에서 DOM은 "자리를 뺌 → 에디터의 틀을 넣음 → 편집 영역을 붙임(Tiptap의
 * `EditorContent`가 마운트 때 붙인다)" 차례로 바뀐다. 그 사이에 레이아웃이 한 번이라도 계산되면 이 칸이 잠깐 줄었다가
 * 다시 늘어난다. WebKit은 줄 때 스크롤 위치를 문서 끝에 맞춰 깎고 늘 때는 스크롤 기준점(scroll anchoring)만큼 더해,
 * 페이지 끝 근처를 보던 화면이 그만큼 위로 밀린다(누르는 사이에 밀리면 누름이 사라진다). 그래서 자리의 높이를 재어 두고
 * 편집 영역이 붙을 때까지 이 칸의 최소 높이로 잡아 둔다(편집 영역은 틀보다 한 커밋 늦게 붙는다).
 *
 * 최소 높이는 상태(state)가 아니라 DOM에 바로 쓴다. 상태로 두면 그 갱신의 렌더가 아직 불러오는 중인 에디터에서 멈춰
 * (React는 동시 렌더에서 지연 로딩이 끝나기를 기다린다) 에디터가 도착한 커밋에서야 반영되는데, 그 커밋은 자식(자리 빼기,
 * 틀 넣기)을 먼저 바꾸고 이 칸의 style을 나중에 바꾸므로 그 사이에 칸이 줄어든다(WebKit).
 *
 * 편집 영역이 붙은 뒤에도 레이아웃을 한 번 끝낸 다음에 푼다. 에디터의 도구 모음은 컨테이너 쿼리의 컨테이너(`@container`)인데,
 * WebKit은 새로 붙은 컨테이너를 처음 배치할 때 안쪽을 비운 채 한 번 배치하고(도구 모음 높이 0) 안쪽의 스타일을 정한 뒤 다시
 * 배치한다. 붙는 커밋에서 바로 풀면 그 첫 배치에서 칸이 도구 모음 높이만큼 줄어 스크롤이 깎이거나(문서 끝 근처) 스크롤
 * 기준점이 움직여, 에디터 아래를 보던 화면이 그만큼 밀린다(밀리는 사이의 누름은 사라진다. 예: 선택 칸의 선택지를 누르는 도중에 밀리면 목록이 닫히지 않는다). 같은
 * 까닭으로 잡아 두는 동안은 이 칸 안을 스크롤 기준점으로 고르지 않게 한다 (`overflow-anchor: none`. 칸의 높이는 그대로여도 첫 배치에서 안쪽의 편집
 * 영역이 도구 모음 높이만큼 올라간다).
 */
export function RichTextEditor(props: RichTextEditorProps) {
  const frame = useRef<HTMLDivElement>(null);
  const waiting = useCallback(
    () => (frame.current?.querySelector('[data-kasl-editor-loading]') ?? null) !== null,
    [],
  );
  usePressWatch(waiting);
  // 자리의 높이를 재어 틀(자리의 부모)의 최소 높이로 쓴다. 처음 한 번은 자리가 붙는 커밋에서 바로 잰다(레이아웃을 한 번
  // 계산한다). ResizeObserver만 기다리면 그 알림은 다음 렌더링 갱신에야 오는데, 그 전에 에디터가 도착하면(미리 받아 두었거나
  // 브라우저가 갱신을 늦출 때. WebKit은 수백 ms 늦추기도 한다) 잡아 둔 높이 없이 자리가 빠진다. 그 뒤로 자리의 크기가 바뀌면
  // (창 너비가 바뀌어 도구 모음이 줄을 바꿈) ResizeObserver로 따라간다. 부모의 ref는 자식의 ref보다 늦게 붙으므로
  // `frame`이 아니라 `parentElement`에 쓴다(Suspense는 DOM을 더하지 않아 부모가 곧 틀이다). jsdom에는 크기가 없어 잡아 두지 않는다
  const measureRef = useCallback((element: HTMLDivElement | null) => {
    const target = element?.parentElement;
    if (element === null || target === null || target === undefined) return undefined;
    const hold = (height: number | undefined) => {
      if (height !== undefined && height > 0) target.style.minHeight = `${String(height)}px`;
    };
    target.style.overflowAnchor = 'none';
    hold(element.getBoundingClientRect().height);
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(([entry]) => {
      hold(entry?.borderBoxSize[0]?.blockSize);
    });
    observer.observe(element);
    return () => {
      observer.disconnect();
    };
  }, []);
  // 편집 영역은 틀이 붙은 뒤의 커밋에서 Tiptap이 옮겨 붙인다(`EditorContent`). 그것이 붙은 것을 보고 푼다
  const release = useCallback(() => {
    const target = frame.current;
    if (target === null) return undefined;
    const attached = () => target.querySelector('[contenteditable]') !== null;
    const done = () => {
      // 잡아 둔 채로 레이아웃을 끝낸다(WebKit의 컨테이너 첫 배치가 이 안에서 끝난다). 그 뒤에 풀어야 칸이 줄지 않는다
      target.getBoundingClientRect();
      target.style.removeProperty('min-height');
      target.style.removeProperty('overflow-anchor');
    };
    if (attached() || typeof MutationObserver === 'undefined') {
      done();
      return undefined;
    }
    const observer = new MutationObserver(() => {
      if (!attached()) return;
      observer.disconnect();
      done();
    });
    observer.observe(target, { childList: true, subtree: true });
    return () => {
      observer.disconnect();
    };
  }, []);
  return (
    <div ref={frame}>
      <Suspense
        fallback={
          <EditorLoading
            label={props.label}
            images={props.images ?? true}
            videos={props.videos ?? true}
            measureRef={measureRef}
          />
        }
      >
        <AfterRelease />
        <EditorImpl {...props} />
        <AfterEditorMount onMounted={release} />
      </Suspense>
    </div>
  );
}
