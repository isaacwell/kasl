/** 고르기만 하는 칸. 하나뿐이면 다시 고르면 되므로 보호하지 않아도 된다 */
const CHOICE_FIELDS = new Set([
  'RadioGroupField',
  'CheckboxField',
  'CheckboxChoiceField',
  'SelectField',
  'SwitchField',
]);
/** 글이나 값을 입력하는 칸: 이름이 `…Field`·`…Fields`·`…Input`·`…Picker`로 끝나는 부품과 기본 입력 요소 */
const INPUT_NAME = /(?:Fields?|Input|Picker)$|^(?:input|textarea|select)$/;

/**
 * 입력란이 있는 관리자 대화상자(`AdminDialog`)가 `closeGuard` 없이 닫히지 못하게 한다. 없으면 Esc, 닫기 버튼, 바깥 누름, [취소]에
 * 입력한 내용이 확인 없이 사라진다. `useCloseGuard(busy, onClose)`의 값을 `closeGuard`에 주고 `onClose`와 [취소]에는 그 값의
 * `close`를 준다. `FormDialog`와 `ReasonDialog`는 스스로 묻는다.
 *
 * 고르는 칸이 하나뿐인 대화상자는 잡지 않는다. 대화상자의 파일 밖에 있는 부품이 그리는 입력란은 보지 못한다(부품의 이름이 위의 규칙에
 * 맞으면 잡는다). 다른 방법으로 묻는 대화상자는 이유를 적고 그 줄만 끈다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '입력란이 있는 AdminDialog는 closeGuard로 닫기 전에 묻습니다' },
    schema: [],
    messages: {
      unguarded:
        '입력란이 있는 대화상자입니다. closeGuard가 없으면 Esc나 [취소]에 입력한 내용이 확인 없이 사라집니다. useCloseGuard(busy, onClose)의 값을 closeGuard에 주고 onClose와 [취소]에는 그 값의 close를 주세요. 다른 방법으로 묻는 대화상자이면 이유를 적고 이 줄만 끄세요.',
    },
  },
  create(context) {
    /** 지금 들어와 있는 대화상자들. 안쪽이 끝이다 */
    const stack = [];
    return {
      JSXElement(node) {
        const { name } = node.openingElement;
        if (name.type !== 'JSXIdentifier') return;
        if (name.name === 'AdminDialog') {
          stack.push({ node, choices: 0, inputs: 0 });
          return;
        }
        const dialog = stack.at(-1);
        if (dialog === undefined) return;
        if (CHOICE_FIELDS.has(name.name)) dialog.choices += 1;
        else if (INPUT_NAME.test(name.name)) dialog.inputs += 1;
      },
      'JSXElement:exit'(node) {
        const dialog = stack.at(-1);
        if (dialog?.node !== node) return;
        stack.pop();
        if (dialog.inputs === 0 && dialog.choices < 2) return;
        const guarded = node.openingElement.attributes.some((attribute) =>
          attribute.type === 'JSXAttribute'
            ? attribute.name.name === 'closeGuard'
            : // 조건에 따라 주는 것: {...(asks ? { closeGuard: guard } : {})}
              /\bcloseGuard\b/.test(context.sourceCode.getText(attribute)),
        );
        if (!guarded) context.report({ node: node.openingElement, messageId: 'unguarded' });
      },
    };
  },
};
