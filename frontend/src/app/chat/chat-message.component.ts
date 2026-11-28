import { DatePipe } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { ChatMessage, Profile } from '../social.models';
import { ProfileAvatar } from '../profile-avatar';
import { REACTION_EMOJIS } from './chat-ui.constants';

@Component({
  selector: 'app-chat-message',
  imports: [DatePipe, ProfileAvatar],
  host: {
    class: 'message-row',
    '[class.mine]': 'mine()',
    '[class.continued]': '!firstInRun()',
    '[class.audio-message]': '!!message().audioUrl',
  },
  templateUrl: './chat-message.component.html',
  styleUrl: './chat-message.component.scss',
})
export class ChatMessageComponent {
  readonly reactionEmojis = REACTION_EMOJIS;
  readonly message = input.required<ChatMessage>();
  readonly currentUsername = input('');
  readonly sender = input<Profile | null>(null);
  readonly senderDisplayName = input.required<string>();
  readonly group = input(false);
  readonly mine = input(false);
  readonly firstInRun = input(false);
  readonly lastInRun = input(false);
  readonly expanded = input(false);
  readonly showActions = input(false);
  readonly statusLabel = input('');
  readonly currentUserReacted = input(false);
  readonly reactionPending = input(false);
  readonly pickerOpen = input(false);

  readonly profileOpened = output<Profile>();
  readonly metaToggled = output<Event>();
  readonly contentLoaded = output<void>();
  readonly pickerToggled = output<void>();
  readonly pickerClosed = output<void>();
  readonly reactionToggled = output<string>();
}
