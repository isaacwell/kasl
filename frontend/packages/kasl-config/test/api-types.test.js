import { describe, expect, it } from 'vitest';
import { apiTypes } from '../cli/api-types.js';

/** @param {Record<string, object>} properties */
const spec = (properties) => ({
  openapi: '3.1.0',
  info: { title: 'API', version: '1' },
  paths: {},
  components: {
    schemas: { Post: { type: 'object', required: Object.keys(properties), properties } },
  },
});

describe('apiTypes', () => {
  it('본문 출력본은 RenderedHtml로, 저장본 같은 다른 문자열은 string으로 적는다', async () => {
    const text = await apiTypes(
      /** @type {any} */ (
        spec({
          renderedHtml: { type: 'string', format: 'kasl-rendered-html' },
          draftHtml: { type: ['null', 'string'], format: 'kasl-rendered-html' },
          storedHtml: { type: 'string' },
        })
      ),
      '@isaacwell/kasl/api',
    );
    expect(text).toContain("import type { RenderedHtml } from '@isaacwell/kasl/api';");
    expect(text).toMatch(/renderedHtml: RenderedHtml;/);
    expect(text).toMatch(/draftHtml: null \| RenderedHtml;/);
    expect(text).toMatch(/storedHtml: string;/);
  });

  it('출력본이 없는 명세의 타입은 RenderedHtml을 가져오지 않는다', async () => {
    const text = await apiTypes(
      /** @type {any} */ (spec({ title: { type: 'string' } })),
      '@isaacwell/kasl/api',
    );
    expect(text).not.toContain('RenderedHtml');
  });
});
