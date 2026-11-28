import { CdkTextareaAutosize } from '@angular/cdk/text-field';
import { Component, ElementRef, effect, input, output, signal, viewChild } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MESSAGE_EMOJIS } from './chat-ui.constants';

type MessageForm = FormGroup<{ content: FormControl<string> }>;

@Component({
  selector: 'app-chat-composer',
  imports: [
    CdkTextareaAutosize,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './chat-composer.component.html',
  styleUrl: './chat-composer.component.scss',
})
export class ChatComposerComponent {
  readonly form = input.required<MessageForm>();
  readonly connected = input(false);
  readonly group = input(false);
  readonly scratchMode = input(false);
  readonly anonymousMode = input(false);
  readonly sendingImage = input(false);
  readonly recordingVoice = input(false);
  readonly recordingDuration = input('');
  readonly sendingVoice = input(false);
  readonly conversationId = input<number | null>(null);
  readonly focused = signal(false);
  readonly actionsExpanded = signal(false);
  readonly emojiPickerOpen = signal(false);
  readonly featurePickerOpen = signal(false);
  readonly messageEmojis = MESSAGE_EMOJIS;
  private readonly messageInput = viewChild<ElementRef<HTMLTextAreaElement>>('messageInput');

  readonly submitRequested = output<void>();
  readonly contentInput = output<void>();
  readonly imageSelected = output<Event>();
  readonly voiceStarted = output<void>();
  readonly voiceStopped = output<void>();
  readonly voiceCancelled = output<void>();
  readonly emojiPickerOpened = output<void>();
  readonly modeToggled = output<'scratch' | 'anonymous'>();

  private readonly resetForConversation = effect(() => {
    this.conversationId();
    this.emojiPickerOpen.set(false);
  });

  onFocus(): void {
    this.focused.set(true);
    this.actionsExpanded.set(false);
  }

  onBlur(event: FocusEvent): void {
    const target = event.relatedTarget;
    if (target instanceof Element && target.closest('.composer')) {
      return;
    }
    this.focused.set(false);
    this.actionsExpanded.set(false);
  }

  toggleEmojiPicker(): void {
    this.emojiPickerOpen.update((open) => {
      if (!open) {
        this.emojiPickerOpened.emit();
      }
      return !open;
    });
  }

  insertEmoji(emoji: string): void {
    const control = this.form().controls.content;
    const input = this.messageInput()?.nativeElement;
    const start = input?.selectionStart ?? control.value.length;
    const end = input?.selectionEnd ?? start;
    control.setValue(`${control.value.slice(0, start)}${emoji}${control.value.slice(end)}`);
    this.emojiPickerOpen.set(false);
    input?.focus();
    const cursor = start + emoji.length;
    input?.setSelectionRange(cursor, cursor);
  }

  selectMode(mode: 'scratch' | 'anonymous'): void {
    this.modeToggled.emit(mode);
    this.featurePickerOpen.set(false);
  }

  onEnterKey(event: Event): void {
    const keyboardEvent = event as KeyboardEvent;
    if (keyboardEvent.shiftKey || keyboardEvent.isComposing) {
      return;
    }
    keyboardEvent.preventDefault();
    if (
      this.form().valid &&
      this.connected() &&
      !this.recordingVoice() &&
      !this.sendingVoice()
    ) {
      this.featurePickerOpen.set(false);
      this.submitRequested.emit();
    }
  }
}
