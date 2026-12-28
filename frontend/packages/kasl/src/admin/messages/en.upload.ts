import type { Dictionary } from '../../i18n/dictionary.ts';
import type { koUpload } from './ko.upload.ts';

/** 업로드 부품(이미지 올리기, 문서 첨부) 문구(영어). */
export const enUpload: Dictionary<typeof koUpload> = {
  'kasl.upload.status.private': 'Private',
  'kasl.upload.status.usedElsewhere': 'Also used in other posts',
  'kasl.upload.error.macro':
    'Documents containing macros are not accepted. Remove the macros, save it in a macro-free format (DOCX, XLSX, PPTX, etc.), and upload again.',

  'kasl.dropzone.pick': 'Choose files',
  'kasl.dropzone.help.formats': 'Accepted formats: {formats}. Up to {limit} per file.',
  'kasl.dropzone.help.body':
    'Write the key content of the document in the body too, so people who cannot open it still get the content. A PDF made by scanning paper stores its text as images, so screen readers cannot read it.',
  'kasl.dropzone.help.metadata':
    'The properties of a document file such as Word or PDF may hold the author’s name or company name, and anyone who downloads the file can see them. Before uploading, check the file properties and remove anything that must not be public. Also check for tracked changes and comments left in the document.',
  'kasl.dropzone.help.personalData':
    'You will not be warned if an attached file contains personal data such as resident registration, account or phone numbers. Open files such as lists and application forms and check them yourself before uploading.',
  'kasl.dropzone.queueLabel': '{label} files being uploaded',
  'kasl.dropzone.state.waiting': 'Waiting',
  'kasl.dropzone.state.uploading': 'Uploading',
  'kasl.dropzone.state.done': 'Uploaded',
  'kasl.dropzone.state.failed': 'Not uploaded',
  'kasl.dropzone.state.canceled': 'Canceled',
  'kasl.dropzone.cancel': 'Cancel upload of {name}',
  'kasl.dropzone.dismiss': 'Dismiss notice for {name}',
  'kasl.dropzone.start': 'Uploading {position} of {total}: {name}',
  'kasl.dropzone.failed': '{name}: {reason}',
  'kasl.dropzone.reject.extension':
    'This format is not accepted. Only {formats} files can be uploaded.',
  'kasl.dropzone.reject.empty': 'The file is empty.',
  'kasl.dropzone.idle': 'Uploads finished. {done} uploaded, {failed} failed.',
  'kasl.dropzone.idleAllDone': 'All {done} files uploaded.',

  'kasl.attachment.empty': 'No files attached.',
  'kasl.attachment.remove': 'Remove {name}',
  'kasl.attachment.removed':
    'Removed {name} from the list. It takes effect when you save the post.',
};
