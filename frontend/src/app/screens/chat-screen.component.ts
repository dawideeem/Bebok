import { DOCUMENT } from '@angular/common';
import {
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  inject,
  input,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import type { App } from '../app';
import { ChatComposerComponent } from '../chat/chat-composer.component';
import { ChatMessageComponent } from '../chat/chat-message.component';
import { ProfileAvatar } from '../profile-avatar';
import { ConversationListComponent } from './conversation-list.component';

@Component({
  selector: 'app-chat-screen',
  imports: [
    MatButtonModule,
    ProfileAvatar,
    ChatMessageComponent,
    ChatComposerComponent,
    ConversationListComponent,
  ],
  templateUrl: './chat-screen.component.html',
  styleUrl: './chat-screen.component.scss',
})
export class ChatScreenComponent {
  readonly app = input.required<App>();
  private readonly document = inject(DOCUMENT);
  private readonly destroyRef = inject(DestroyRef);
  private readonly messageList = viewChild<ElementRef<HTMLDivElement>>('messageList');

  constructor() {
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
      });
    });
  }

  messageListElement(): HTMLDivElement | undefined {
    return this.messageList()?.nativeElement;
  }

  private updateViewportStyles(viewport: VisualViewport): void {
    this.document.documentElement.style.setProperty(
      '--chat-viewport-height',
      `${Math.round(viewport.height)}px`,
    );
    this.document.documentElement.style.setProperty(
      '--chat-viewport-top',
      `${Math.round(viewport.offsetTop)}px`,
    );
  }
}
