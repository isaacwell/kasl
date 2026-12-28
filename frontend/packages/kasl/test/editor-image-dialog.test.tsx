// @vitest-environment jsdom
import { Editor } from '@tiptap/core';
import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import { ImageDialog, type ImageDialogProps } from '../src/editor/dialogs.tsx';
import { type ExtensionContext, buildExtensions } from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';

/* 이미지 설명 대화상자의 선택지. 넣기와 저장본은 E2E(`e2e/editor.spec.ts`)가 본다. */

const editors: Editor[] = [];

afterEach(() => {
  cleanup();
  for (const editor of editors.splice(0)) editor.destroy();
});

function renderDialog(props: Pick<ImageDialogProps, 'descriptionStates'>) {
  const context: ExtensionContext = {
    t: translator('ko'),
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
    content: '<figure><img data-kasl-file="f1" alt="강의실"></figure>',
    injectCSS: false,
  });
  editors.push(editor);
  let pos: number | undefined;
  editor.state.doc.descendants((node, at) => {
    if (node.type.name.toLowerCase().includes('image')) pos ??= at;
  });
  expect(pos).toBeDefined();
  render(
    <ImageDialog
      editor={editor}
      close={vi.fn()}
      pos={pos}
      context={context}
      upload={() => new Promise(() => undefined)}
      slot={{ name: 'body', displayWidth: 760, storeWidth: 1520 }}
      {...props}
    />,
  );
  return within(screen.getByRole('dialog'))
    .getAllByRole('radio')
    .map((radio) => radio.getAttribute('value'));
}

describe('이미지 설명 대화상자', () => {
  it('저장하면 바로 공개되는 종류의 본문에서는 "설명 요청"을 고를 수 없다', () => {
    expect(renderDialog({ descriptionStates: ['DESCRIBED', 'DECORATIVE'] })).toEqual([
      'DESCRIBED',
      'DECORATIVE',
    ]);
  });

  it('정하지 않으면 세 상태를 모두 고를 수 있다', () => {
    expect(renderDialog({})).toEqual(['DESCRIBED', 'DECORATIVE', 'REQUESTED']);
  });
});
