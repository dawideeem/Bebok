import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import type { App } from '../app';

@Component({
  selector: 'app-admin-screen',
  imports: [DatePipe, MatButtonModule, MatCardModule],
  templateUrl: './admin-screen.component.html',
  styleUrl: './admin-screen.component.scss',
})
export class AdminScreenComponent {
  readonly app = input.required<App>();
}
