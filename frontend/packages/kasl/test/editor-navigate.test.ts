// @vitest-environment jsdom
import { Editor } from '@tiptap/core';
import { NodeSelection, TextSelection } from '@tiptap/pm/state';
import { afterEach, describe, expect, it } from 'vitest';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import { type ExtensionContext, buildExtensions } from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';
import { lint } from '../src/editor/lint.ts';
import { MOVE_KINDS, moveKindTexts } from '../src/editor/move-kinds.ts';
import {
  findMatches,
  moveTargets,
  pickTarget,
  selectsNode,
  stepMatch,
} from '../src/editor/navigate.ts';
import type { EditorImageDescription } from '../src/editor/types.ts';

/*
 * 구조 단위 이동(ATAG A.3.4.1)과 본문 찾기(ATAG A.3.5.1)의 계산. 화면과 키는 E2E(`editor.spec.ts`)가 본다.
 */

const t = translator('ko');
const editors: Editor[] = [];

afterEach(() => {
  for (const editor of editors.splice(0)) editor.destroy();
});

function createContext(images: readonly EditorImageDescription[]): ExtensionContext {
  return {
    t,
    background: DEFAULT_CONTENT_BACKGROUND,
    getImageSource: () => new Promise(() => undefined),
    descriptions: new Map(
      images.map((image) => [
        image.fileId,
        { altState: image.altState, alt: image.alt, longDescription: image.longDescription },
      ]),
    ),
    fileNames: new Map(),
    knownFiles: new Set(images.map((image) => image.fileId)),
    onRequestEdit: () => undefined,
    onRequestReplace: () => undefined,
    onPaste: () => undefined,
    onImageFiles: () => undefined,
    onRowAdded: () => undefined,
    onMarkToggled: () => undefined,
  };
}

function createEditor(html: string, images: readonly EditorImageDescription[] = []): Editor {
  const editor = new Editor({
    element: document.createElement('div'),
    extensions: buildExtensions(createContext(images)),
    content: html,
    injectCSS: false,
  });
  editors.push(editor);
  return editor;
}

const IMAGES: EditorImageDescription[] = [
  {
    fileId: 'f_101',
    altState: 'DESCRIBED',
    alt: '강당 전경 사진',
    longDescription: '무대 위 현수막에 개회식이라고 적혀 있다',
  },
];

const BODY =
  '<h2>개요</h2>' +
  '<p>개회식은 강당에서 합니다.</p>' +
  '<p><img data-kasl-file="f_101"></p>' +
  '<h3>일정</h3>' +
  '<table><caption><span data-kasl-table-title>행사 일정표</span><span data-kasl-table-summary>개회식부터 폐회식까지</span></caption>' +
  '<tbody><tr><th><p>시간</p></th><th><p>순서</p></th></tr><tr><td><p>10시</p></td><td><p>개회식</p></td></tr></tbody></table>' +
  '<div data-kasl-video="youtube" data-video-id="abcdefghijk" data-title="개회식 영상" data-sound="speech" data-captions="true" data-description="in-audio">사회자: 개회식을 시작하겠습니다.</div>' +
  '<p>끝</p>';

describe('구조 단위 이동의 대상', () => {
  it('제목, 표, 이미지를 문서 차례로 모은다', () => {
    const editor = createEditor(BODY, IMAGES);
    const { doc } = editor.state;
    expect(moveTargets(doc, 'heading', []).map((target) => target.node?.textContent)).toEqual([
      '개요',
      '일정',
    ]);
    expect(
      moveTargets(doc, 'table', []).map((target) => target.node?.attrs['title'] as unknown),
    ).toEqual(['행사 일정표']);
    expect(moveTargets(doc, 'image', []).map((target) => target.node?.type.name)).toEqual([
      'kaslImage',
    ]);
  });

  it('검사 문제는 같은 자리의 것을 하나로 묶고 자리 차례로 놓는다', () => {
    const editor = createEditor('<h2>가</h2><h4>건너뜀</h4><p>본문</p><h2></h2>');
    const issues = lint(editor.state.doc, t);
    const targets = moveTargets(editor.state.doc, 'issue', issues);
    expect(targets.length).toBeGreaterThan(0);
    const positions = targets.map((target) => target.pos);
    expect(positions).toEqual([...positions].sort((a, b) => a - b));
    expect(new Set(positions).size).toBe(positions.length);
    expect(targets.flatMap((target) => target.issues ?? [])).toHaveLength(issues.length);
  });

  it('다음·이전은 지금 커서가 든 제목을 건너뛰고, 끝을 넘으면 없다', () => {
    const editor = createEditor(BODY, IMAGES);
    const { doc } = editor.state;
    const headings = moveTargets(doc, 'heading', []);
    const [first, second] = headings;
    if (first === undefined || second === undefined) throw new Error('제목이 둘이어야 합니다');

    // 첫 제목 안(글 중간)의 커서: 다음은 둘째 제목, 이전은 없다(커서가 든 제목은 지나온 자리가 아니다)
    const inFirst = TextSelection.create(doc, first.pos + 2);
    expect(pickTarget(headings, inFirst, 'next', null)).toBe(second);
    expect(pickTarget(headings, inFirst, 'prev', null)).toBeUndefined();

    // 둘째 제목으로 옮겨 온 자리에서: 다음은 없고 이전은 첫 제목
    const atSecond = TextSelection.create(doc, second.pos + 1);
    expect(pickTarget(headings, atSecond, 'next', second.pos)).toBeUndefined();
    expect(pickTarget(headings, atSecond, 'prev', second.pos)).toBe(first);

    // 이미지를 고른 상태: 다음 이미지는 없다(고른 이미지 자신은 건너뛴다)
    const images = moveTargets(doc, 'image', []);
    const [image] = images;
    if (image === undefined) throw new Error('이미지가 있어야 합니다');
    const selected = NodeSelection.create(doc, image.pos);
    expect(pickTarget(images, selected, 'next', null)).toBeUndefined();
    expect(pickTarget(images, selected, 'prev', null)).toBeUndefined();
  });

  it('이동 대상의 이름은 콤보박스의 선택지와 같은 차례다', () => {
    expect(MOVE_KINDS).toEqual(['heading', 'table', 'image', 'issue']);
    expect(moveKindTexts(t)).toEqual(['제목', '표', '이미지', '검사 문제']);
  });
});

describe('본문 찾기', () => {
  it('본문 글과 함께 이미지 설명·이미지 내용 글, 표 제목·요약, 동영상 제목·대본에서 찾는다', () => {
    const editor = createEditor(BODY, IMAGES);
    const matches = findMatches(editor.state.doc, '개회식');
    expect(matches.map((match) => match.source)).toEqual([
      'text', // 개회식은 강당에서
      'imageLong', // 현수막에 개회식
      'tableSummary', // 개회식부터
      'text', // 표 칸의 개회식
      'videoTitle',
      'videoTranscript',
    ]);
    // 본문 글은 찾은 글자를 그대로 가리킨다
    const [first] = matches;
    expect(first === undefined ? '' : editor.state.doc.textBetween(first.from, first.to)).toBe(
      '개회식',
    );
    expect(findMatches(editor.state.doc, '강당 전경').map((match) => match.source)).toEqual([
      'imageAlt',
    ]);
    expect(findMatches(editor.state.doc, '일정표').map((match) => match.source)).toEqual([
      'tableTitle',
    ]);
  });

  it('대소문자를 가리지 않고, 꾸밈(굵게)을 넘어 걸친 글도 찾는다. 빈 글은 찾지 않는다', () => {
    const editor = createEditor('<p>KASL <strong>Edi</strong>tor</p>');
    const [match, ...rest] = findMatches(editor.state.doc, 'editor');
    expect(rest).toHaveLength(0);
    expect(match === undefined ? '' : editor.state.doc.textBetween(match.from, match.to)).toBe(
      'Editor',
    );
    expect(findMatches(editor.state.doc, '   ')).toEqual([]);
  });

  it('앞뒤 글을 줄여 함께 준다', () => {
    const long = '가'.repeat(40);
    const editor = createEditor(`<p>${long}찾을 말${long}</p>`);
    const [match] = findMatches(editor.state.doc, '찾을 말');
    expect(match?.context).toBe(`…${'가'.repeat(20)}찾을 말${'가'.repeat(20)}…`);
  });

  it('이미지·동영상의 대체 텍스트에서 찾으면 그 노드를 고르고, 표 제목·요약이면 표 안에 커서를 둔다', () => {
    expect(selectsNode('imageAlt')).toBe(true);
    expect(selectsNode('videoTranscript')).toBe(true);
    expect(selectsNode('tableTitle')).toBe(false);
    expect(selectsNode('text')).toBe(false);
  });

  it('다음·이전: 커서 뒤의 첫 곳부터, 끝을 넘으면 처음으로 돌아간다', () => {
    const editor = createEditor('<p>사과</p><p>배</p><p>사과</p><p>사과</p>');
    const matches = findMatches(editor.state.doc, '사과');
    expect(matches).toHaveLength(3);
    const second = matches[1]?.from ?? 0;
    // 둘째 문단의 커서: 다음은 셋째 문단의 것(1번), 이전은 첫째(0번)
    expect(stepMatch(matches, null, second - 3, 'next')).toEqual({ index: 1, wrapped: false });
    expect(stepMatch(matches, null, second - 3, 'prev')).toEqual({ index: 0, wrapped: false });
    // 보이는 곳에서 이어 간다
    expect(stepMatch(matches, 1, 0, 'next')).toEqual({ index: 2, wrapped: false });
    expect(stepMatch(matches, 2, 0, 'next')).toEqual({ index: 0, wrapped: true });
    expect(stepMatch(matches, 0, 0, 'prev')).toEqual({ index: 2, wrapped: true });
    expect(stepMatch([], null, 0, 'next')).toBeNull();
  });
});
