import {
  type KaslEditorMessageArgs,
  type KaslEditorMessageKey,
  kaslEditorI18n,
} from './messages/index.ts';

/** 코어 사전에서 문구를 읽는 함수. React 밖(에디터 확장, 검사, 붙여넣기 요약)에서도 같은 모양으로 쓴다. */
export type Translate = <Key extends KaslEditorMessageKey>(
  key: Key,
  ...args: KaslEditorMessageArgs<Key>
) => string;

/** 정해진 언어로 읽는 `t()`. 부품 안에서는 `useKaslEditorT()`를 쓴다. */
export function translator(locale: string): Translate {
  return (key, ...args) => kaslEditorI18n.t(locale, key, ...args);
}
