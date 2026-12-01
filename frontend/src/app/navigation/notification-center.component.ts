import { DatePipe } from '@angular/common';
import { Component, inject, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { PushNotificationService } from '../push-notification.service';
import { AppNotification } from '../social.models';

@Component({
  selector: 'app-notification-center',
  imports: [DatePipe, MatButtonModule],
  templateUrl: './notification-center.component.html',
  styleUrl: './notification-center.component.scss',
})
export class NotificationCenterComponent {
  readonly pushNotifications = inject(PushNotificationService);
  readonly notifications = input<AppNotification[]>([]);
  readonly unreadNotifications = input(0);
  readonly notificationsOpen = input(false);
  readonly clearingNotifications = input(false);
  readonly notificationSoundEnabled = input(false);

  readonly toggled = output<void>();
  readonly cleared = output<void>();
  readonly soundChanged = output<Event>();
  readonly soundTested = output<void>();
  readonly pushToggled = output<void>();
  readonly notificationOpened = output<AppNotification>();

  staggerDelay(index: number): number {
    return Math.min(index, 6) * 22;
  }

  notificationTitle(notification: AppNotification): string {
    switch (notification.type) {
      case 'NEW_USER_JOINED':
        return 'Nowy użytkownik';
      case 'FRIEND_REQUEST':
        return 'Zaproszenie do znajomych';
      case 'NEW_MESSAGE':
        return 'Nowa wiadomość';
      case 'NEW_POST':
        return 'Nowy wpis';
      case 'NEW_COMMENT':
        return 'Nowy komentarz';
      case 'POST_LIKED':
        return 'Polubienie wpisu';
      case 'COMMENT_LIKED':
        return 'Polubienie komentarza';
      case 'CROWN_TRANSFERRED':
        return 'Korona przeszła dalej';
      case 'EVENT_INVITATION':
        return 'Zaproszenie na wydarzenie';
    }
  }

  notificationSummary(notification: AppNotification): string {
    switch (notification.type) {
      case 'NEW_USER_JOINED':
        return `${notification.user.displayName} dołączył do Bebooka.`;
      case 'FRIEND_REQUEST':
        return `${notification.user.displayName} zaprasza Cię do znajomych.`;
      case 'NEW_MESSAGE':
        return `${notification.user.displayName}: ${notification.messagePreview ?? 'wysłał wiadomość.'}`;
      case 'NEW_POST':
        return `${notification.user.displayName} opublikował(a) nowy wpis.`;
      case 'NEW_COMMENT':
        return `${notification.user.displayName} dodał(a) komentarz.`;
      case 'POST_LIKED':
        return `${notification.user.displayName} polubił(a) Twój wpis.`;
      case 'COMMENT_LIKED':
        return `${notification.user.displayName} polubił(a) Twój komentarz.`;
      case 'CROWN_TRANSFERRED':
        return `${notification.user.displayName} przejął(a) koronę Twojej grupy.`;
      case 'EVENT_INVITATION':
        return `${notification.user.displayName} zaprasza Cię na wydarzenie.`;
    }
  }
}
