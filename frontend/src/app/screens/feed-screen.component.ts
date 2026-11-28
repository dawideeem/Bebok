import { DatePipe, NgTemplateOutlet } from '@angular/common';
import { Component, TemplateRef, input } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import type { App } from '../app';
import { ProfileAvatar } from '../profile-avatar';

@Component({
  selector: 'app-feed-screen',
  imports: [
    DatePipe,
    NgTemplateOutlet,
    ReactiveFormsModule,
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    ProfileAvatar,
  ],
  templateUrl: './feed-screen.component.html',
  styleUrl: './feed-screen.component.scss',
})
export class FeedScreenComponent {
  readonly app = input.required<App>();
  readonly postInteractions = input.required<TemplateRef<unknown>>();
}
