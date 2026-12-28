import { collectStrings } from './strings.js';

/** 한글 자모(U+1100~11FF), 호환 자모(U+3130~318F), 완성형 음절(U+AC00~D7A3) */
const HANGUL = /[ᄀ-ᇿ㄰-㆏가-힣]/;

const DEFAULT_ATTRIBUTES = ['aria-label', 'title', 'alt', 'placeholder'];

/**
 * 화면 코드에 한글 문구를 직접 쓰지 못하게 한다.
 * 문구는 사전에 두고 `t()`로 읽어야 언어를 늘릴 수 있고 키 누락을 타입 검사가 잡는다.
 * 잘못 잡는 일을 줄이려고 범위를 JSX 글자와 접근성 이름이 되는 속성으로 좁혔다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: 'JSX 글자와 접근성 이름 속성에 한글 문구를 직접 쓰지 않습니다' },
    schema: [
      {
        type: 'object',
        properties: { attributes: { type: 'array', items: { type: 'string' } } },
        additionalProperties: false,
      },
    ],
    messages: {
      text: '한글 문구를 코드에 직접 쓰지 마세요. 사전에 키를 두고 t()로 읽으세요.',
      attribute:
        '{{name}} 속성의 한글 문구를 코드에 직접 쓰지 마세요. 사전에 키를 두고 t()로 읽으세요.',
    },
  },
  create(context) {
    const attributes = new Set(context.options[0]?.attributes ?? DEFAULT_ATTRIBUTES);

    /** @param {any} expression @param {string} messageId @param {Record<string, string>} [data] */
    function checkExpression(expression, messageId, data) {
      for (const found of collectStrings(expression)) {
        if (HANGUL.test(found.value)) context.report({ node: found.node, messageId, data });
      }
    }

    return {
      JSXText(node) {
        if (HANGUL.test(node.value)) context.report({ node, messageId: 'text' });
      },
      JSXExpressionContainer(node) {
        const parentType = node.parent.type;
        if (parentType === 'JSXElement' || parentType === 'JSXFragment') {
          checkExpression(node.expression, 'text');
        }
      },
      JSXAttribute(node) {
        const name = node.name.type === 'JSXIdentifier' ? node.name.name : null;
        if (name === null || !attributes.has(name) || !node.value) return;
        const expression =
          node.value.type === 'JSXExpressionContainer' ? node.value.expression : node.value;
        checkExpression(expression, 'attribute', { name });
      },
    };
  },
};
