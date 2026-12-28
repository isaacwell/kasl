/** 제 안의 입력을 스스로 묻는 대화상자. 안의 폼은 보지 않는다 */
const DIALOGS = new Set(['AdminDialog', 'FormDialog', 'ReasonDialog']);
/** 떠나기 전에 묻게 하는 훅. 폼을 그리는 컴포넌트가 부르면 통과한다 */
const GUARDS = new Set(['useLeaveGuard', 'useUnsavedInput']);

/**
 * 여러 줄 글을 입력하는 관리자 폼(`AdminForm`)이 나가기 확인 없이 쓰이지 못하게 한다. 없으면 메뉴 이동, 뒤로 가기, 새로 고침, 탭
 * 닫기에 쓰던 글이 확인 없이 사라진다. 폼 하나면 `guardLeave={useFormGuard()}`, 저장 상태를 직접 쥐거나 폼이 여럿인 화면이면 같은
 * 컴포넌트에서 `useLeaveGuard`나 `useUnsavedInput`을 쓴다.
 *
 * 폼에 바로 든 `TextAreaField`만 본다. 다른 부품이 그리는 입력란과 한 줄 칸이 여럿인 폼은 보지 못한다. 대화상자 안의 폼은
 * `dialog-close-guard`가 본다. 다른 방법으로 글이 남는 폼은 이유를 적고 그 줄만 끈다.
 *
 * @type {import('eslint').Rule.RuleModule}
 */
export default {
  meta: {
    type: 'problem',
    docs: { description: '여러 줄 글을 입력하는 AdminForm은 화면을 떠나기 전에 묻습니다' },
    schema: [],
    messages: {
      unguarded:
        '여러 줄 글을 입력하는 폼입니다. 나가기 확인이 없으면 메뉴 이동이나 새로 고침에 쓰던 글이 확인 없이 사라집니다. useFormGuard()의 값을 guardLeave에 주고 저장에 성공하면 saved()를 부르세요. 폼이 여럿인 화면이면 LeaveGuardScope와 useUnsavedInput을 쓰세요. 다른 방법으로 글이 남는 폼이면 이유를 적고 이 줄만 끄세요.',
    },
  },
  create(context) {
    /** 지금 들어와 있는 폼과 대화상자. 안쪽이 끝이다 */
    const stack = [];
    /** 지금 들어와 있는 함수마다 나가기 확인을 쓰는지. 콜백 안의 폼도 바깥 컴포넌트의 확인을 본다 */
    const functions = [];
    const enter = () => {
      functions.push({ guarded: false, forms: [] });
    };
    const leave = () => {
      const { guarded, forms } = functions.pop();
      if (guarded) return;
      const outer = functions.at(-1);
      if (outer !== undefined) outer.forms.push(...forms);
      else for (const node of forms) context.report({ node, messageId: 'unguarded' });
    };
    return {
      Program: enter,
      'Program:exit': leave,
      ':function': enter,
      ':function:exit': leave,
      CallExpression({ callee }) {
        if (callee.type === 'Identifier' && GUARDS.has(callee.name)) {
          functions.at(-1).guarded = true;
        }
      },
      JSXElement(node) {
        const { name } = node.openingElement;
        if (name.type !== 'JSXIdentifier') return;
        if (name.name === 'AdminForm' || DIALOGS.has(name.name)) {
          stack.push({ node, form: name.name === 'AdminForm', writes: false });
        } else if (name.name === 'TextAreaField' && stack.at(-1)?.form === true) {
          stack.at(-1).writes = true;
        }
      },
      'JSXElement:exit'(node) {
        if (stack.at(-1)?.node !== node) return;
        const { form, writes } = stack.pop();
        if (!form || !writes || stack.some((outer) => !outer.form)) return;
        const guarded = node.openingElement.attributes.some((attribute) =>
          attribute.type === 'JSXAttribute'
            ? attribute.name.name === 'guardLeave'
            : // 조건에 따라 주는 것: {...(asks ? { guardLeave: guard } : {})}
              /\bguardLeave\b/.test(context.sourceCode.getText(attribute)),
        );
        if (!guarded) functions.at(-1).forms.push(node.openingElement);
      },
    };
  },
};
