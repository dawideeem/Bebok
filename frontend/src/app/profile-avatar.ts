import { Component, computed, input, signal } from '@angular/core';

@Component({
  selector: 'app-profile-avatar',
  template: `
    @if (showPhoto()) {
      <img [src]="photoUrl()" alt="" (error)="onPhotoError()" />
    } @else {
      {{ displayName().charAt(0) }}
    }
  `,
  styles: `
    :host {
      overflow: hidden;
    }

    img {
      display: block;
      width: 100%;
      height: 100%;
      object-fit: cover;
    }
  `,
  host: {
    class: 'avatar',
    'aria-hidden': 'true',
  },
})
export class ProfileAvatar {
  readonly displayName = input.required<string>();
  readonly photoUrl = input<string | null>(null);
  private readonly failedPhotoUrl = signal<string | null>(null);
  readonly showPhoto = computed(
    () => !!this.photoUrl() && this.failedPhotoUrl() !== this.photoUrl(),
  );

  onPhotoError(): void {
    this.failedPhotoUrl.set(this.photoUrl());
  }
}
