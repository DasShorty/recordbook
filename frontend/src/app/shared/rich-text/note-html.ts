import {Pipe, PipeTransform} from '@angular/core';

const HTML_TAGS = /<\/?(p|br|ul|ol|li|strong|em|u|s)\b/i;

/** Notes written before the rich text editor are plain text; turn them into paragraphs. */
export function noteToHtml(note: string | null | undefined): string {
  if (!note) {
    return '';
  }

  if (HTML_TAGS.test(note)) {
    return note;
  }

  const escaped = note.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  return escaped.split(/\r?\n/).map(line => `<p>${line}</p>`).join('');
}

/** Use as `[innerHTML]="week.text | noteHtml"`; Angular still sanitizes the result. */
@Pipe({name: 'noteHtml'})
export class NoteHtmlPipe implements PipeTransform {
  transform(note: string | null | undefined): string {
    return noteToHtml(note);
  }
}
