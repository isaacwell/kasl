/**
 * Tailwind 임의 값: `bg-[#fff]`, `w-[13px]`, `md:top-[3px]`, `text-(--x)`.
 * 뒤에 `:`이 오는 것은 임의 값이 아니라 변형(`data-[state=open]:`)이므로 뺀다.
 */
const ARBITRARY_VALUE =
  /(?:^|[\s:!])-?[a-z][a-z0-9]*(?:-[a-z0-9]+)*-(?:\[[^\]\s]+\]|\([^)\s]+\))(?![:\w-])/;
/** 임의 속성: `[color:red]` */
const ARBITRARY_PROPERTY = /(?:^|[\s:!])\[[a-z-]+:[^\]\s]+\](?![:\w-])/;

/**
 * Tailwind 임의 값을 쓰지 못하게 한다.
 * 임의 값은 토큰을 거치지 않으므로 사이트가 토큰만 바꿔서는 모양이 바뀌지 않고 대비 검사도 비켜 간다.
 * 필요한 값은 `@theme`에 토큰으로 더한다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: 'Tailwind 임의 값을 쓰지 않고 토큰을 씁니다' },
    schema: [],
    messages: {
      arbitrary: 'Tailwind 임의 값 "{{value}}"을 쓰지 마세요. @theme에 토큰을 더해 쓰세요.',
    },
  },
  create(context) {
    /** @param {import('estree').Node} node @param {string} text */
    function check(node, text) {
      const match = ARBITRARY_VALUE.exec(text) ?? ARBITRARY_PROPERTY.exec(text);
      if (match) context.report({ node, messageId: 'arbitrary', data: { value: match[0].trim() } });
    }

    return {
      Literal(node) {
        if (typeof node.value === 'string') check(node, node.value);
      },
      TemplateElement(node) {
        check(node, node.value.cooked ?? '');
      },
    };
  },
};
