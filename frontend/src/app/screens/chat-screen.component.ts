import { Component, ElementRef, input, viewChild } from '@angular/core';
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
  private readonly messageList = viewChild<ElementRef<HTMLDivElement>>('messageList');

  messageListElement(): HTMLDivElement | undefined {
    return this.messageList()?.nativeElement;
  }
}
