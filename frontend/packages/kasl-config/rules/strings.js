/**
 * 표현식 안에서 문자열 조각을 모은다.
 * 조건식·논리식·덧셈·템플릿처럼 문구가 흔히 숨는 자리만 따라간다.
 *
 * @param {import('estree').Node | null | undefined} node
 * @returns {{ node: import('estree').Node, value: string }[]}
 */
export function collectStrings(node) {
  if (!node) return [];
  switch (node.type) {
    case 'Literal':
      return typeof node.value === 'string' ? [{ node, value: node.value }] : [];
    case 'TemplateLiteral':
      return [
        ...node.quasis.map((quasi) => ({ node: quasi, value: quasi.value.cooked ?? '' })),
        ...node.expressions.flatMap((expression) => collectStrings(expression)),
      ];
    case 'ConditionalExpression':
      return [...collectStrings(node.consequent), ...collectStrings(node.alternate)];
    case 'LogicalExpression':
      return [...collectStrings(node.left), ...collectStrings(node.right)];
    case 'BinaryExpression':
      return node.operator === '+'
        ? [...collectStrings(node.left), ...collectStrings(node.right)]
        : [];
    default:
      return [];
  }
}
