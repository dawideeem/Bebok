import { Component, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatToolbarModule } from '@angular/material/toolbar';
import { AppNotification, Profile } from '../social.models';
import { NotificationCenterComponent } from './notification-center.component';

export type NavigationPanel = 'home' | 'chat' | 'people' | 'events' | 'profile' | 'settings' | 'admin';

@Component({
  selector: 'app-navigation',
  imports: [MatButtonModule, MatToolbarModule, NotificationCenterComponent],
  templateUrl: './app-navigation.component.html',
  styleUrl: './app-navigation.component.scss',
})
export class AppNavigationComponent {
  readonly currentUser = input.required<Profile | null>();
  readonly activePanel = input.required<NavigationPanel>();
  readonly ownProfileActive = input(false);
  readonly notifications = input<AppNotification[]>([]);
  readonly unreadNotifications = input(0);
  readonly notificationsOpen = input(false);
  readonly clearingNotifications = input(false);
  readonly notificationSoundEnabled = input(false);
  readonly mobileMenuOpen = input(false);

  readonly homeClicked = output<MouseEvent>();
  readonly notificationsToggled = output<void>();
  readonly notificationsCleared = output<void>();
  readonly notificationSoundChanged = output<Event>();
  readonly soundTested = output<void>();
  readonly pushToggled = output<void>();
  readonly notificationOpened = output<AppNotification>();
  readonly mobileMenuToggled = output<void>();
  readonly menuClosed = output<void>();
  readonly panelSelected = output<NavigationPanel>();
  readonly logoutRequested = output<void>();
}
