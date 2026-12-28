import { describe, expect, it } from 'vitest';
import { ai } from '../src/ai/site.tsx';
import { board } from '../src/board/site.ts';
import { comment } from '../src/comment/site.tsx';
import { member } from '../src/member/site.tsx';
import { moderation } from '../src/moderation/site.ts';
import { CORE_PAGE_PATTERNS } from '../src/testing/index.ts';

describe('사이트의 기본 테스트 묶음이 아는 모듈의 첫 HTML 주소 (CORE_PAGE_PATTERNS)', () => {
  it.each([ai(), board(), comment(), member(), moderation()])(
    '$id 모듈이 더하는 데이터 페이지(render: "server")와 같다',
    (module) => {
      const server = module.routes
        .filter((route) => route.render === 'server')
        .map((route) => route.path);

      expect([...CORE_PAGE_PATTERNS[module.id]].sort()).toEqual([...new Set(server)].sort());
    },
  );
});
