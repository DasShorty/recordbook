import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  forwardRef,
  input,
  OnDestroy,
  signal,
  viewChild,
  ViewEncapsulation,
  AfterViewInit,
  effect,
} from '@angular/core';
import {ControlValueAccessor, NG_VALUE_ACCESSOR} from '@angular/forms';
import {MatIconModule} from '@angular/material/icon';
import {MatButtonModule} from '@angular/material/button';
import {Editor} from '@tiptap/core';
import {StarterKit} from '@tiptap/starter-kit';
import {noteToHtml} from './note-html';

/** Rich text field for form controls. Its value is a small HTML subset (p, br, strong, em, u, s, ul, ol, li). */
@Component({
  selector: 'rich-text-editor',
  imports: [MatIconModule, MatButtonModule],
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [{provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => RichTextEditorComponent), multi: true}],
  template: `
    <div class="rte" [class.rte-disabled]="!editable()">
      @if (editable()) {
        <div class="rte-toolbar" role="toolbar" aria-label="Text formatting">
          @for (action of actions; track action.label) {
            <button type="button" mat-icon-button
                    [attr.aria-label]="action.label"
                    [attr.aria-pressed]="isActive(action.mark)"
                    [class.rte-active]="isActive(action.mark)"
                    (click)="run(action.command)">
              <mat-icon>{{ action.icon }}</mat-icon>
            </button>
          }
        </div>
      }
      <div #host class="rte-content"></div>
    </div>
  `,
  styles: [`
    .rte { border: 1px solid var(--mat-sys-outline, #79747e); border-radius: 4px; background: var(--mat-sys-surface, #fff); }
    .rte:focus-within { border-color: var(--mat-sys-primary, #0b57d0); box-shadow: 0 0 0 1px var(--mat-sys-primary, #0b57d0); }
    .rte-disabled { background: var(--mat-sys-surface-container-low, #f7f2fa); }
    .rte-toolbar { display: flex; gap: 2px; padding: 2px 4px; border-bottom: 1px solid var(--mat-sys-outline-variant, #cac4d0); }
    .rte-toolbar .rte-active { background: var(--mat-sys-secondary-container, #e8def8); }
    .rte-content .ProseMirror { min-height: 96px; max-height: 280px; overflow-y: auto; padding: 8px 12px; outline: none; }
    .rte-content .ProseMirror p { margin: 0 0 .5em; }
.rte-content ul { list-style: disc; padding-left: 1.5em; margin: 0 0 .5em; }
.rte-content ol { list-style: decimal; padding-left: 1.5em; margin: 0 0 .5em; }
  `],
})
export class RichTextEditorComponent implements ControlValueAccessor, AfterViewInit, OnDestroy {

  readonly readonly = input(false);

  protected readonly editable = signal(true);
  private readonly host = viewChild.required<ElementRef<HTMLElement>>('host');

  private editor?: Editor;
  private pendingValue = '';
  private disabledByForm = false;
  private onChange: (value: string) => void = () => {};
  private onTouched: () => void = () => {};
  // bumps on every editor transaction so the toolbar re-reads the active marks
  private readonly tick = signal(0);

  protected readonly actions = [
    {label: 'Bold', icon: 'format_bold', mark: 'bold', command: (e: Editor) => e.chain().focus().toggleBold().run()},
    {label: 'Italic', icon: 'format_italic', mark: 'italic', command: (e: Editor) => e.chain().focus().toggleItalic().run()},
    {label: 'Bullet list', icon: 'format_list_bulleted', mark: 'bulletList', command: (e: Editor) => e.chain().focus().toggleBulletList().run()},
    {label: 'Numbered list', icon: 'format_list_numbered', mark: 'orderedList', command: (e: Editor) => e.chain().focus().toggleOrderedList().run()},
  ];

  constructor() {
    effect(() => {
      this.editable.set(!this.readonly() && !this.disabledByForm);
      this.editor?.setEditable(this.editable());
    });
  }

  ngAfterViewInit(): void {
    this.editor = new Editor({
      element: this.host().nativeElement,
      extensions: [StarterKit.configure({
        heading: false, blockquote: false, code: false, codeBlock: false, horizontalRule: false, link: false,
      })],
      content: noteToHtml(this.pendingValue),
      editable: this.editable(),
      onUpdate: ({editor}) => this.onChange(editor.isEmpty ? '' : editor.getHTML()),
      onTransaction: () => this.tick.update(n => n + 1),
      onBlur: () => this.onTouched(),
    });
  }

  ngOnDestroy(): void {
    this.editor?.destroy();
  }

  protected isActive(mark: string): boolean {
    this.tick();
    return this.editor?.isActive(mark) ?? false;
  }

  protected run(command: (editor: Editor) => unknown): void {
    if (this.editor) {
      command(this.editor);
    }
  }

  writeValue(value: string | null): void {
    this.pendingValue = value ?? '';
    this.editor?.commands.setContent(noteToHtml(this.pendingValue), {emitUpdate: false});
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.disabledByForm = isDisabled;
    this.editable.set(!this.readonly() && !isDisabled);
    this.editor?.setEditable(this.editable());
  }
}
