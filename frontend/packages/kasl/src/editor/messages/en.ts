import type { Dictionary } from '../../i18n/dictionary.ts';
import { enEditorBody } from './en.body.ts';
import { enEditor } from './en.editor.ts';
import { enEditorUpload } from './en.upload.ts';
import type { koEditorAll } from './ko.ts';

/** 본문 편집기와 이미지 올리기의 문구(영어). */
export const enEditorAll: Dictionary<typeof koEditorAll> = {
  ...enEditor,
  ...enEditorUpload,
  ...enEditorBody,
};
