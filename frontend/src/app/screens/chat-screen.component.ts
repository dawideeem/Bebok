import { DatePipe, DOCUMENT } from '@angular/common';
import {
  Component,
  DestroyRef,
  ElementRef,
  afterRenderEffect,
  afterNextRender,
  inject,
  input,
  effect,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import type { App } from '../app';
import { ChatComposerComponent } from '../chat/chat-composer.component';
import { ChatMessageComponent } from '../chat/chat-message.component';
import { ProfileAvatar } from '../profile-avatar';
import { ConversationListComponent } from './conversation-list.component';
import { GroupSettingsPanelComponent } from './group-settings-panel.component';
import { ChatSearchComponent } from './chat-search.component';

@Component({
  selector: 'app-chat-screen',
  imports: [
    DatePipe,
    MatButtonModule,
    ReactiveFormsModule,
    ProfileAvatar,
    ChatMessageComponent,
    ChatComposerComponent,
    ConversationListComponent,
    GroupSettingsPanelComponent,
    ChatSearchComponent,
  ],
  templateUrl: './chat-screen.component.html',
  styleUrl: './chat-screen.component.scss',
})
export class ChatScreenComponent {
  readonly app = input.required<App>();
  readonly chatView = signal<'search' | 'album' | null>(null);
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);
  private readonly messageList = viewChild<ElementRef<HTMLDivElement>>('messageList');
  private maxVisualViewportHeight = 0;

  constructor() {
    effect(() => {
      if (!this.app().selectedConversation()?.group && untracked(this.chatView) === 'album') {
        this.chatView.set(null);
      }
    });

    afterRenderEffect((onCleanup) => {
      const messageList = this.messageList()?.nativeElement;
      const ResizeObserverConstructor = this.document.defaultView?.ResizeObserver;
      if (!messageList || !ResizeObserverConstructor) {
        return;
      }

      const observer = new ResizeObserverConstructor(() => this.app().onChatLayoutChanged());
      observer.observe(messageList);
      onCleanup(() => observer.disconnect());
    });

    afterNextRender(() => {
      const viewport = this.document.defaultView?.visualViewport;
      if (!viewport) {
        return;
      }

      const updateViewport = () => this.updateViewportStyles(viewport);
      updateViewport();
      viewport.addEventListener('resize', updateViewport);
      viewport.addEventListener('scroll', updateViewport);
      this.destroyRef.onDestroy(() => {
        viewport.removeEventListener('resize', updateViewport);
        viewport.removeEventListener('scroll', updateViewport);
        this.document.documentElement.style.removeProperty('--chat-viewport-height');
        this.document.documentElement.style.removeProperty('--chat-viewport-top');
        this.document.documentElement.style.removeProperty('--chat-keyboard-safe-area-bottom');
      });
    });
  }

  messageListElement(): HTMLDivElement | undefined {
    return this.messageList()?.nativeElement;
  }

  private updateViewportStyles(viewport: VisualViewport): void {
    this.maxVisualViewportHeight = Math.max(
      this.maxVisualViewportHeight,
      Math.round(viewport.height),
    );
    const composerFocused = this.document.activeElement?.matches('.composer textarea') ?? false;
    const keyboardOpen =
      composerFocused && this.maxVisualViewportHeight - viewport.height > 120;
    this.document.documentElement.style.setProperty(
      '--chat-viewport-height',
      `${Math.round(viewport.height)}px`,
    );
    this.document.documentElement.style.setProperty(
      '--chat-viewport-top',
      `${Math.round(viewport.offsetTop)}px`,
    );
    this.document.documentElement.style.setProperty(
      '--chat-keyboard-safe-area-bottom',
      keyboardOpen ? '0px' : 'env(safe-area-inset-bottom, 0px)',
    );
  }
}
