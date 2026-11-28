import { Component, input } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import type { App } from '../app';
import { ProfileAvatar } from '../profile-avatar';

@Component({
  selector: 'app-people-screen',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    ProfileAvatar,
  ],
  templateUrl: './people-screen.component.html',
  styleUrl: './people-screen.component.scss',
})
export class PeopleScreenComponent {
  readonly app = input.required<App>();
}
