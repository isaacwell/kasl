// @vitest-environment jsdom
import { Editor } from '@tiptap/core';
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import { VideoDialog } from '../src/editor/dialogs.tsx';
import { type ExtensionContext, buildExtensions } from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';

/*
 * 동영상 대화상자. 제목, 소리 세 가지, 화면 해설 네 가지("해설 없음" 출구 없음)의 필수 선택과 조건부 필수를 본다.
 * 실제 넣기와 저장본은 E2E(`e2e/editor.spec.ts`)가 본다.
 */

const t = translator('ko');
const editors: Editor[] = [];

afterEach(() => {
  cleanup();
  for (const editor of editors.splice(0)) editor.destroy();
});

function createEditor(): Editor {
  const context: ExtensionContext = {
    t,
    background: DEFAULT_CONTENT_BACKGROUND,
    getImageSource: () => new Promise(() => undefined),
    descriptions: new Map(),
    fileNames: new Map(),
    knownFiles: new Set(),
    onRequestEdit: () => undefined,
    onRequestReplace: () => undefined,
    onPaste: () => undefined,
    onImageFiles: () => undefined,
    onRowAdded: () => undefined,
    onCellContentFixed: () => undefined,
    onMarkToggled: () => undefined,
  };
  const editor = new Editor({
    element: document.createElement('div'),
    extensions: buildExtensions(context),
    content: '<p>본문</p>',
    injectCSS: false,
  });
  editors.push(editor);
  return editor;
}

const PROVIDERS = [
  {
    id: 'youtube',
    label: 'YouTube',
    urlPatterns: ['^https?://youtu\\.be/([A-Za-z0-9_-]{6,20})'],
  },
];

function renderDialog(close = vi.fn()) {
  const editor = createEditor();
  render(<VideoDialog editor={editor} close={close} providers={PROVIDERS} />);
  return { dialog: screen.getByRole('dialog', { name: '동영상 추가' }), close, editor };
}

async function submit(dialog: HTMLElement) {
  await act(async () => {
    fireEvent.click(within(dialog).getByRole('button', { name: '추가' }));
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
}

function type(dialog: HTMLElement, name: RegExp, value: string) {
  fireEvent.change(within(dialog).getByRole('textbox', { name }), { target: { value } });
}

function pick(dialog: HTMLElement, name: string | RegExp) {
  fireEvent.click(within(dialog).getByRole('radio', { name }));
}

function described(element: Element): string {
  return (element.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent ?? '')
    .join(' ');
}

describe('편집기 대화상자를 닫을 때', () => {
  const press = (target: HTMLElement) => fireEvent.keyDown(target, { key: 'Escape' });

  it('입력하지 않았으면 바로 닫는다', () => {
    const { dialog, close } = renderDialog();
    press(dialog);
    expect(close).toHaveBeenCalledTimes(1);
  });

  it('입력했으면 묻고, 묻는 중의 Esc는 쓰던 칸으로 돌아가며, 적용하지 않고 닫으면 닫힌다', () => {
    const { dialog, close } = renderDialog();
    const title = within(dialog).getByRole<HTMLInputElement>('textbox', { name: /제목/ });
    title.focus();
    type(dialog, /제목/, '행사 영상');
    press(title);
    const keep = within(dialog).getByRole('button', { name: '계속 입력' });
    expect(document.activeElement).toBe(keep);
    press(keep);
    expect(document.activeElement).toBe(title);
    expect(title.value).toBe('행사 영상');
    expect(close).not.toHaveBeenCalled();

    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    fireEvent.click(within(dialog).getByRole('button', { name: '적용하지 않고 닫기' }));
    expect(close).toHaveBeenCalledTimes(1);
  });
});

describe('동영상 대화상자: 제목·소리·화면 해설', () => {
  it('제목은 필수이고 이유를 도움말로 보인다. 주소 칸은 실시간 방송을 넣을 수 없다고 알린다', () => {
    const { dialog } = renderDialog();

    const title = within(dialog).getByRole('textbox', { name: /^동영상 제목/ });
    expect(
      title.getAttribute('aria-required') ?? String((title as HTMLInputElement).required),
    ).toBe('true');
    expect(described(title)).toContain('화면 낭독기는 이 이름으로 동영상을 찾습니다');
    const address = within(dialog).getByRole('textbox', { name: /^동영상 주소 또는 id/ });
    expect(described(address)).toContain('진행 중인 실시간 방송은 추가할 수 없습니다');
  });

  it('소리는 세 가지의 필수 선택이고, 고르기 전에는 자막·화면 해설 칸이 없다', () => {
    const { dialog } = renderDialog();

    const sound = within(dialog).getByRole('radiogroup', { name: /^소리/ });
    expect(sound.getAttribute('aria-required')).toBe('true');
    expect(
      within(sound)
        .getAllByRole('radio')
        .map((radio) => radio.getAttribute('value')),
    ).toEqual(['speech', 'music', 'none']);
    expect(within(dialog).queryByRole('checkbox')).toBeNull();
    expect(within(dialog).queryByRole('radiogroup', { name: /^화면 해설/ })).toBeNull();
  });

  it('말소리: 자막 확인이 필수이고 화면 해설 네 가지를 이유와 함께 보인다(①은 확인법)', () => {
    const { dialog } = renderDialog();
    pick(dialog, '말소리가 있음');

    expect(
      within(dialog).getByRole('checkbox', { name: /동영상에 자막이 들어 있음을 확인했습니다/ }),
    ).toBeDefined();
    const group = within(dialog).getByRole('radiogroup', { name: /^화면 해설/ });
    expect(group.getAttribute('aria-required')).toBe('true');
    expect(described(group)).toContain('화면에만 표시되는 정보를 알 수 있어야 합니다');
    const radios = within(group).getAllByRole('radio');
    expect(radios.map((radio) => radio.getAttribute('value'))).toEqual([
      'none-needed',
      'talking-head',
      'in-audio',
      'separate',
    ]);
    // "해설 없음" 같은 빠져나갈 선택지는 없다
    expect(within(group).queryByRole('radio', { name: /해설 없음$/ })).toBeNull();
    const noneNeeded = radios[0];
    if (noneNeeded === undefined) throw new Error('선택지가 없습니다');
    expect(described(noneNeeded)).toContain('화면을 보지 않고 소리만 들어 봅니다');
    expect(described(noneNeeded)).toContain('말하는 사람의 이름·소속');
    // 특정 도구를 권하지 않는다
    expect(group.textContent).not.toContain('무료');
  });

  it('음악·효과음만: 자막 확인을 받지 않고 화면 해설은 "소리에 들어 있음"·"해설판"만, 대본은 필수다', () => {
    const { dialog } = renderDialog();
    pick(dialog, '음악·효과음만 있음');

    expect(within(dialog).queryByRole('checkbox', { name: /동영상에 자막이/ })).toBeNull();
    const group = within(dialog).getByRole('radiogroup', { name: /^화면 해설/ });
    expect(
      within(group)
        .getAllByRole('radio')
        .map((radio) => radio.getAttribute('value')),
    ).toEqual(['in-audio', 'separate']);
    const transcript = within(dialog).getByRole('textbox', { name: /^대본/ });
    expect(
      (transcript as HTMLTextAreaElement).required ||
        transcript.getAttribute('aria-required') === 'true',
    ).toBe(true);
  });

  it('소리 없음: 화면 해설 칸 없이 대본(화면 설명)만 필수다', async () => {
    const { dialog, close } = renderDialog();
    type(dialog, /^동영상 주소 또는 id/, 'dQw4w9WgXcQ');
    type(dialog, /^동영상 제목/, '행사장 풍경');
    pick(dialog, '소리 없음');

    expect(within(dialog).queryByRole('radiogroup', { name: /^화면 해설/ })).toBeNull();
    await submit(dialog);
    expect(close).not.toHaveBeenCalled();
    const transcript = within(dialog).getByRole('textbox', { name: /^대본/ });
    expect(document.activeElement).toBe(transcript);
    expect(described(transcript)).toContain('대본을 입력해 주세요');

    type(dialog, /^대본/, '행사장 입구와 안내 데스크가 차례로 보인다.');
    await submit(dialog);
    expect(close).toHaveBeenCalledWith(true, '동영상을 추가했습니다.');
  });

  it('빠진 것을 화면 차례대로 알리고 그 칸으로 초점을 옮긴다: 제목 → 소리 → 자막 → 화면 해설', async () => {
    const { dialog, close } = renderDialog();
    type(dialog, /^동영상 주소 또는 id/, 'dQw4w9WgXcQ');

    await submit(dialog);
    expect(document.activeElement).toBe(
      within(dialog).getByRole('textbox', { name: /^동영상 제목/ }),
    );
    expect(within(dialog).getByText('동영상 제목을 입력해 주세요.')).toBeDefined();

    type(dialog, /^동영상 제목/, '봄 행사 안내');
    await submit(dialog);
    expect(within(dialog).getByText('소리를 선택해 주세요.')).toBeDefined();
    expect((document.activeElement as HTMLInputElement | null)?.type).toBe('radio');

    pick(dialog, '말소리가 있음');
    await submit(dialog);
    const captions = within(dialog).getByRole('checkbox', { name: /동영상에 자막이/ });
    expect(document.activeElement).toBe(captions);

    fireEvent.click(captions);
    await submit(dialog);
    expect(within(dialog).getByText('화면 해설 항목 중 하나를 선택해 주세요.')).toBeDefined();
    expect(close).not.toHaveBeenCalled();

    pick(dialog, '해설이 소리에 들어 있음');
    await submit(dialog);
    expect(close).toHaveBeenCalledWith(true, '동영상을 추가했습니다.');
  });

  it('한 사람만 말함을 고르면 대본이 필수다', async () => {
    const { dialog, close } = renderDialog();
    type(dialog, /^동영상 주소 또는 id/, 'dQw4w9WgXcQ');
    type(dialog, /^동영상 제목/, '원장 인사말');
    pick(dialog, '말소리가 있음');
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /동영상에 자막이/ }));
    pick(dialog, /^처음부터 끝까지 한 사람만/);

    await submit(dialog);
    expect(close).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(within(dialog).getByRole('textbox', { name: /^대본/ }));
  });

  it('화면 해설판: 출처의 주소로 받아 출처와 id로 넣고, 본 동영상과 같으면 "소리에 들어 있음"을 고르게 한다', async () => {
    const { dialog, close, editor } = renderDialog();
    type(dialog, /^동영상 주소 또는 id/, 'https://youtu.be/mainVideo01');
    type(dialog, /^동영상 제목/, '봄 행사 안내');
    pick(dialog, '말소리가 있음');
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /동영상에 자막이/ }));
    pick(dialog, '화면 해설판 따로 있음');

    type(dialog, /^화면 해설판 주소 또는 id/, 'https://youtu.be/mainVideo01');
    fireEvent.click(within(dialog).getByRole('checkbox', { name: /해설판에도 자막이/ }));
    await submit(dialog);
    expect(close).not.toHaveBeenCalled();
    expect(within(dialog).getByText(/해설판이 본 동영상과 같습니다/)).toBeDefined();

    type(dialog, /^화면 해설판 주소 또는 id/, 'https://example.org/video/1');
    await submit(dialog);
    expect(within(dialog).getByText(/화면 해설판의 주소나 id를 알아볼 수 없습니다/)).toBeDefined();

    type(dialog, /^화면 해설판 주소 또는 id/, 'https://youtu.be/describedV1');
    await submit(dialog);
    expect(close).toHaveBeenCalledWith(true, '동영상을 추가했습니다.');
    const html = editor.getHTML();
    expect(html).toContain(
      'data-description="separate" data-described-video="youtube" data-described-id="describedV1" data-described-captions="true"',
    );
    expect(html).toContain(
      'data-video-id="mainVideo01" data-title="봄 행사 안내" data-sound="speech"',
    );
  });

  it('소리를 바꿔 지금 화면 해설을 고를 수 없게 되면 그 선택을 비운다', () => {
    const { dialog } = renderDialog();
    pick(dialog, '말소리가 있음');
    pick(dialog, /^해설 필요 없음/);
    pick(dialog, '음악·효과음만 있음');

    const group = within(dialog).getByRole('radiogroup', { name: /^화면 해설/ });
    expect(
      within(group)
        .getAllByRole('radio')
        .some((radio) => (radio as HTMLInputElement).checked),
    ).toBe(false);
  });

  it('문제가 있는 동영상을 고치려고 열면 첫 문제 칸에서 시작한다', async () => {
    const editor = createEditor();
    editor.commands.setContent(
      '<div data-kasl-video="youtube" data-video-id="dQw4w9WgXcQ" data-title="행사" ' +
        'data-sound="speech" data-captions="true">대본</div>',
    );
    let pos = -1;
    editor.state.doc.descendants((node, at) => {
      if (node.type.name === 'kaslVideo') pos = at;
    });
    render(<VideoDialog editor={editor} close={vi.fn()} pos={pos} providers={PROVIDERS} />);
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 0));
    });

    const group = screen.getByRole('radiogroup', { name: /^화면 해설/ });
    expect(group.contains(document.activeElement)).toBe(true);
  });
});
