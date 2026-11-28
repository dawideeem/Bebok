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
  selector: 'app-profile-screen',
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
  templateUrl: './profile-screen.component.html',
  styleUrl: './profile-screen.component.scss',
})
export class ProfileScreenComponent {
  readonly app = input.required<App>();
  readonly postInteractions = input.required<TemplateRef<unknown>>();
}
