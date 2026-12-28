import type { Node as PMNode } from '@tiptap/pm/model';
import type { NodeView } from '@tiptap/pm/view';
import { describeImage } from './describe.ts';
import type { ExtensionContext } from './extensions.ts';
import { imageAttrs } from './lint.ts';

/** 만료까지 남은 시간의 이만큼이 지나면 주소를 다시 받는다 */
const REFRESH_AT = 0.8;
const MIN_REFRESH_DELAY = 200;
/** 주소를 받지 못했을 때 다시 시도하는 간격(ms). 실패할 때마다 두 배, 최대 1분 */
const RETRY_DELAY = 5_000;
const MAX_RETRY_DELAY = 60_000;

/**
 * 이미지 노드의 편집 화면.
 * 파일 id로 주소를 받아 보이고 만료 전에 다시 받는다. 화면 낭독기에는 파일 이름이 아니라 설명과 상태를 읽힌다.
 *
 * React 부품이 아니라 DOM으로 직접 그린다. React로 그리면 선택 표시가 한 박자 늦게(비동기로) 바뀌는데,
 * 그 사이에 들어온 키 입력과 어긋나 방금 잡은 선택이 풀릴 수 있다.
 */
export function createImageView(
  node: PMNode,
  getPos: () => number | undefined,
  context: ExtensionContext,
): NodeView {
  const { t } = context;
  let current = node;
  let alive = true;
  let timer: ReturnType<typeof setTimeout> | undefined;
  let controller: AbortController | undefined;
  let retryDelay = RETRY_DELAY;

  const dom = document.createElement('figure');
  dom.className = 'kasl-image';
  dom.contentEditable = 'false';
  const image = document.createElement('img');
  image.draggable = false;
  const error = document.createElement('p');
  error.className = 'kasl-image-error';
  error.hidden = true;
  const caption = document.createElement('figcaption');
  const summary = document.createElement('span');
  const button = document.createElement('button');
  button.type = 'button';
  // 키보드로는 이미지를 선택하고 Enter로 연다. 버튼은 마우스 편의라 Tab 순서에 넣지 않는다
  button.tabIndex = -1;
  button.textContent = t('kasl.editor.image.edit');
  button.addEventListener('click', () => {
    const pos = getPos();
    if (pos !== undefined) context.onRequestEdit('image', pos);
  });
  caption.append(summary);
  // 버튼은 figcaption 밖에 둔다. 안에 두면 그림의 이름에 버튼 글자가 섞여 읽힌다
  dom.append(image, error, caption, button);

  const paint = () => {
    const attrs = imageAttrs(current);
    const description = describeImage(current, t);
    // 편집 화면에서는 장식용·요청 상태도 화면 낭독기가 알 수 있게 이름을 준다
    image.alt = t('kasl.editor.image.alt', { description });
    const name = attrs.fileId === null ? undefined : context.fileNames.get(attrs.fileId);
    summary.textContent =
      (name === undefined ? description : `${name} — ${description}`) +
      (attrs.longDesc === '' ? '' : ` / ${t('kasl.editor.image.hasLongDescription')}`);
    dom.toggleAttribute('data-invalid', attrs.altState === null);
  };

  const load = () => {
    const { fileId } = imageAttrs(current);
    clearTimeout(timer);
    controller?.abort();
    if (fileId === null) return;
    controller = new AbortController();
    const { signal } = controller;
    context.getImageSource(fileId, signal).then(
      (source) => {
        if (!alive || signal.aborted) return;
        retryDelay = RETRY_DELAY;
        image.src = source.url;
        image.hidden = false;
        error.hidden = true;
        if (source.width !== undefined) image.width = source.width;
        if (source.height !== undefined) image.height = source.height;
        if (source.name !== undefined) context.fileNames.set(fileId, source.name);
        paint();
        if (source.expiresAt !== undefined) {
          const remaining = source.expiresAt - Date.now();
          timer = setTimeout(load, Math.max(MIN_REFRESH_DELAY, remaining * REFRESH_AT));
        }
      },
      () => {
        if (!alive || signal.aborted) return;
        image.hidden = true;
        error.hidden = false;
        error.textContent = t('kasl.editor.image.loadFailed');
        timer = setTimeout(load, retryDelay);
        retryDelay = Math.min(retryDelay * 2, MAX_RETRY_DELAY);
      },
    );
  };

  paint();
  load();

  return {
    dom,
    update: (next) => {
      if (next.type !== current.type) return false;
      const changedFile = imageAttrs(next).fileId !== imageAttrs(current).fileId;
      current = next;
      paint();
      if (changedFile) load();
      return true;
    },
    selectNode: () => {
      dom.classList.add('is-selected');
    },
    deselectNode: () => {
      dom.classList.remove('is-selected');
    },
    ignoreMutation: () => true,
    stopEvent: (event) => event.target === button,
    destroy: () => {
      alive = false;
      clearTimeout(timer);
      controller?.abort();
    },
  };
}
