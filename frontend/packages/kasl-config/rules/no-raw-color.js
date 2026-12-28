/** #rgb, #rgba, #rrggbb, #rrggbbaa */
const HEX = /(?<![\w&/])#(?:[0-9a-fA-F]{8}|[0-9a-fA-F]{6}|[0-9a-fA-F]{3,4})(?![\w-])/;
/** rgb(), hsl(), oklch() 같은 색 함수 */
const COLOR_FUNCTION = /(?<![\w-])(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch|color-mix|color)\(/;

/**
 * 부품 코드에 색 값을 직접 쓰지 못하게 한다.
 * 색은 토큰(`--color-*`)에만 두어야 사이트가 값만 바꿔 모양을 바꾸고, 빌드의 대비 검사가 모든 조합을 본다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '코드에 색 값을 직접 쓰지 않고 토큰을 씁니다' },
    schema: [],
    messages: {
      color: '색 값 "{{value}}"을 직접 쓰지 마세요. 토큰(--color-*)을 쓰세요.',
    },
  },
  create(context) {
    /** @param {import('estree').Node} node @param {string} text */
    function check(node, text) {
      const match = HEX.exec(text) ?? COLOR_FUNCTION.exec(text);
      if (match) context.report({ node, messageId: 'color', data: { value: match[0] } });
    }

    return {
      Literal(node) {
        if (typeof node.value !== 'string') return;
        const parentType = node.parent.type;
        // 가져오기 경로는 색이 아니다
        if (
          parentType === 'ImportDeclaration' ||
          parentType === 'ExportNamedDeclaration' ||
          parentType === 'ExportAllDeclaration' ||
          parentType === 'ImportExpression'
        ) {
          return;
        }
        check(node, node.value);
      },
      TemplateElement(node) {
        check(node, node.value.cooked ?? '');
      },
      JSXText(node) {
        check(node, node.value);
      },
    };
  },
};
