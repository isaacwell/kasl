import { koEditorBody } from './ko.body.ts';
import { koEditor } from './ko.editor.ts';
import { koEditorUpload } from './ko.upload.ts';

/** 본문 편집기와 이미지 올리기의 문구(한국어). 관리자 사전(`admin/messages/ko.ts`)이 이것을 합친다. */
export const koEditorAll = { ...koEditor, ...koEditorUpload, ...koEditorBody };
