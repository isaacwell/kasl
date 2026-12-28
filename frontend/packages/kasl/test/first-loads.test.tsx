// @vitest-environment jsdom
import { act, cleanup, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { readdirSync, readFileSync } from 'node:fs';
import path from 'node:path';
import { afterEach, describe, expect, it } from 'vitest';
import { useFirstLoadsSettled } from '../src/api/first-loads.ts';

afterEach(() => {
  cleanup();
});

describe('useFirstLoadsSettled', () => {
  it('훅을 조회보다 먼저 불러도 같은 커밋에서 시작한 조회를 기다린다', async () => {
    let release: (value: string) => void = () => undefined;
    const answer = new Promise<string>((resolve) => {
      release = resolve;
    });
    function Probe() {
      const settled = useFirstLoadsSettled(true);
      const query = useQuery({ queryKey: ['late'], queryFn: () => answer });
      return <p>{settled ? `보임 ${query.data ?? ''}` : '기다림'}</p>;
    }
    render(
      <QueryClientProvider client={new QueryClient()}>
        <Probe />
      </QueryClientProvider>,
    );
    // 효과와 그 뒤의 마이크로태스크가 여러 번 돌 틈을 준다
    for (let round = 0; round < 5; round += 1) {
      await act(async () => {
        await Promise.resolve();
      });
    }
    expect(screen.getByText('기다림')).toBeDefined();

    await act(async () => {
      release('답');
      await answer;
    });
    expect(await screen.findByText('보임 답')).toBeDefined();
  });

  it('기한을 바꾸는 함수는 패키지 코드(`src/`)가 부르지 않는다: 저장소의 견본 앱과 테스트만 쓴다', () => {
    const src = path.resolve(import.meta.dirname, '../src');
    const users: string[] = [];
    const walk = (dir: string) => {
      for (const entry of readdirSync(dir, { withFileTypes: true })) {
        const file = path.join(dir, entry.name);
        if (entry.isDirectory()) walk(file);
        else if (
          /\.tsx?$/.test(entry.name) &&
          readFileSync(file, 'utf8').includes('setFirstLoadsDeadlineForTests')
        ) {
          users.push(path.relative(src, file).split(path.sep).join('/'));
        }
      }
    };
    walk(src);
    expect(users).toEqual(['api/first-loads.ts']);
    // 공개 진입점에 이 파일을 내보내는 곳이 없다(`exports`는 진입점의 index만 연다)
    const pkg = JSON.parse(
      readFileSync(path.resolve(import.meta.dirname, '../package.json'), 'utf8'),
    ) as { exports: Record<string, unknown> };
    expect(JSON.stringify(pkg.exports)).not.toContain('first-loads');
  });
});
