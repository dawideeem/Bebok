import { Component, input, output } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

type AuthForm = FormGroup<{
  displayName: FormControl<string>;
  username: FormControl<string>;
  email: FormControl<string>;
  password: FormControl<string>;
}>;

@Component({
  selector: 'app-auth-screen',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './auth-screen.component.html',
  styleUrl: './auth-screen.component.scss',
})
export class AuthScreenComponent {
  readonly form = input.required<AuthForm>();
  readonly registerMode = input(false);
  readonly busy = input(false);
  readonly errorMessage = input('');
  readonly registerModeChanged = output<boolean>();
  readonly submitted = output<void>();
}
