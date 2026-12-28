// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { TAG_MAX_COUNT, TagsField, cleanTag } from '../src/admin/index.ts';
import { ME, createBackend, heading, json, me, mountApp } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';
import { expectVisibleText } from './visible-helpers.ts';

const SUGGEST = 'GET /api/admin/tags/notice?locale=ko';
const suggestFor = (q: string) => `GET /api/admin/tags/notice?locale=ko&q=${encodeURIComponent(q)}`;

/** 태그 칸 하나를 띄운 화면. 지금 값은 화면에 글로 보인다(저장 요청에 실릴 값) */
function TagsPage() {
  const [tags, setTags] = useState<string[]>(['행사']);
  return (
    <>
      <h1>태그 칸</h1>
      <TagsField label="태그" type="notice" locale="ko" value={tags} onChange={setTags} />
      <p data-testid="value">{JSON.stringify(tags)}</p>
    </>
  );
}

function mount(routes: Parameters<typeof createBackend>[0] = {}) {
  const backend = createBackend({
    [ME]: () => json(200, me()),
    [SUGGEST]: () => json(200, ['행사', '안내', '모집']),
    ...routes,
  });
  mountApp(backend.client, '/tags', {
    routes: [{ path: '/tags', page: TagsPage, title: '태그 칸', menu: 'notice' }],
  });
  return backend;
}

const value = () => JSON.parse(screen.getByTestId('value').textContent) as string[];
const input = () => screen.getByRole('combobox', { name: '태그' });
const tagList = () => screen.getByRole('list', { name: '붙인 태그 1개' });

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  document.body.innerHTML = '';
  document.head.innerHTML = '';
});

describe('cleanTag', () => {
  it('앞뒤·이어진 공백과 앞의 #을 정리한다(서버 TagNames와 같은 규칙)', () => {
    expect(cleanTag('  ##봄   행사 ')).toBe('봄 행사');
  });
});

describe('태그 칸 (TagsField)', () => {
  it('붙인 태그를 이름 있는 목록으로 보이고 태그마다 이름이 다른 [제거] 버튼이 있다', async () => {
    mount();
    await heading('태그 칸');
    expect(within(tagList()).getByRole('button', { name: '행사 제거' })).toBeDefined();
  });

  it('글자를 치고 Enter를 누르면 다듬어 붙이고 입력란을 비운다(폼을 제출하지 않는다)', async () => {
    mount({ [suggestFor('봄 소식')]: () => json(200, []) });
    await heading('태그 칸');
    fireEvent.change(input(), { target: { value: '  #봄   소식 ' } });
    fireEvent.keyDown(input(), { key: 'Enter' });
    await waitFor(() => {
      expect(value()).toEqual(['행사', '봄 소식']);
    });
    expect((input() as HTMLInputElement).value).toBe('');
  });

  it('붙인 뒤 입력란이 비면 제안 목록을 닫는다(이미 쓰인 태그 전부가 떠서 아래 버튼을 가리지 않게)', async () => {
    // 빈 글의 제안(이 종류에 쓰인 태그 전부)을 먼저 받아 둔다
    mount({ [suggestFor('봄')]: () => json(200, []) });
    await heading('태그 칸');
    fireEvent.change(input(), { target: { value: '봄' } });
    await waitFor(() => {
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });
    fireEvent.keyDown(input(), { key: 'Enter' });

    await waitFor(() => {
      expect(value()).toEqual(['행사', '봄']);
    });
    // 빈 글의 제안('안내', '모집')이 있어도 목록은 닫혀 있다
    expect((input() as HTMLInputElement).value).toBe('');
    expect(input().getAttribute('aria-expanded')).toBe('false');
    expect(screen.getByRole('listbox', { hidden: true }).hidden).toBe(true);
    // 다시 치면 연다
    fireEvent.change(input(), { target: { value: '모' } });
    fireEvent.change(input(), { target: { value: '' } });
    await waitFor(() => {
      expect(input().getAttribute('aria-expanded')).toBe('true');
    });
  });

  it('쉼표로 여러 태그를 한 번에 붙이고, 대소문자만 다른 태그는 다시 붙이지 않는다', async () => {
    mount();
    await heading('태그 칸');
    fireEvent.change(input(), { target: { value: 'Java, 모집, java' } });
    fireEvent.click(screen.getByRole('button', { name: '태그 추가' }));
    await waitFor(() => {
      expect(value()).toEqual(['행사', 'Java', '모집']);
    });
  });

  it('이미 붙인 태그를 다시 붙이면 칸 아래에 그렇다고 보이고, 다시 치면 지운다', async () => {
    mount({ [suggestFor('행')]: () => json(200, []) });
    await heading('태그 칸');
    fireEvent.change(input(), { target: { value: '행사' } });
    fireEvent.click(screen.getByRole('button', { name: '태그 추가' }));

    await waitFor(() => {
      expectVisibleText('이미 붙인 태그입니다.');
    });
    expect(value()).toEqual(['행사']);
    fireEvent.change(input(), { target: { value: '행' } });
    expect(document.querySelector('[data-kasl-tags-already]')).toBeNull();
  });

  it('입력 제안은 서버가 준 태그 중 아직 붙이지 않은 것이고, 고르면 붙는다', async () => {
    mount({ [suggestFor('모')]: () => json(200, ['모집', '행사']) });
    await heading('태그 칸');
    fireEvent.change(input(), { target: { value: '모' } });
    const option = await screen.findByRole('option', { name: '모집' });
    expect(screen.queryByRole('option', { name: '행사' })).toBeNull();
    fireEvent.click(option);
    await waitFor(() => {
      expect(value()).toEqual(['행사', '모집']);
    });
  });

  it('[제거]를 누르면 그 태그를 제거하고 초점을 입력란으로 돌린다', async () => {
    mount();
    await heading('태그 칸');
    fireEvent.click(within(tagList()).getByRole('button', { name: '행사 제거' }));
    await waitFor(() => {
      expect(value()).toEqual([]);
    });
    expect(document.activeElement).toBe(input());
  });

  it('쓸 수 없는 글자가 든 태그는 붙이지 않고 칸에 이유를 보인다', async () => {
    mount();
    await heading('태그 칸');
    fireEvent.change(input(), { target: { value: 'a/b' } });
    fireEvent.click(screen.getByRole('button', { name: '태그 추가' }));
    expect(await screen.findByText(/태그에는 \/ \\ \? # % 를 사용할 수 없습니다/)).toBeDefined();
    expect(value()).toEqual(['행사']);
  });

  it(`태그가 ${String(TAG_MAX_COUNT)}개를 넘게 되면 붙이지 않고 이유를 보인다`, async () => {
    mount();
    await heading('태그 칸');
    const many = Array.from({ length: TAG_MAX_COUNT }, (_, index) => `태그${String(index)}`);
    fireEvent.change(input(), { target: { value: many.join(',') } });
    fireEvent.click(screen.getByRole('button', { name: '태그 추가' }));
    expect(await screen.findByText(/태그는 10개까지 붙일 수 있습니다/)).toBeDefined();
    expect(value()).toEqual(['행사']);
  });
});
