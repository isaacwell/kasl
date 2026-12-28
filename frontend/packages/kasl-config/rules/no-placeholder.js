/**
 * 입력 칸의 요소: 기본 요소(`input`, `textarea`)와 입력 칸 부품(`TextField`, `TextAreaField`, `SearchInput` 등).
 * 이름이 `Field`·`Input`·`TextArea`·`Textarea`로 끝나는 부품을 입력 칸으로 본다.
 * `DataSection placeholder={…}`처럼 같은 이름의 다른 속성(늦게 오는 내용의 자리)은 잡지 않는다.
 */
const INPUT_ELEMENT = /^(?:input|textarea)$|(?:Field|Input|TextArea|Textarea)$/;

/** @param {any} name JSX 요소 이름 */
function elementName(name) {
  if (name.type === 'JSXIdentifier') return name.name;
  if (name.type === 'JSXMemberExpression') return name.property.name;
  return null;
}

/**
 * 입력 칸에 칸 안의 흐린 안내 글(placeholder)을 쓰지 못하게 한다 (`accessibility-design-rules.md` 21).
 * 화면 낭독기가 읽지 않기도 하고, 입력을 시작하면 사라지고, 대비가 낮다.
 * 예시나 형식 안내는 칸 밖의 보이는 설명 글(필드 부품의 `help`)에 쓰고 `aria-describedby`로 칸과 연결한다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '입력 칸에 placeholder를 쓰지 않습니다' },
    schema: [],
    messages: {
      placeholder:
        '입력 칸에 placeholder를 쓰지 마세요(접근성 디자인 규칙 21). 예시나 형식 안내는 보이는 설명 글(help)에 쓰고 aria-describedby로 연결하세요.',
    },
  },
  create(context) {
    return {
      JSXAttribute(node) {
        if (node.name.type !== 'JSXIdentifier' || node.name.name !== 'placeholder') return;
        const opening = /** @type {any} */ (node.parent);
        if (opening.type !== 'JSXOpeningElement') return;
        const name = elementName(opening.name);
        if (name !== null && INPUT_ELEMENT.test(name)) {
          context.report({ node, messageId: 'placeholder' });
        }
      },
    };
  },
};
