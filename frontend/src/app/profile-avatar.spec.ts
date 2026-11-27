import { TestBed } from '@angular/core/testing';
import { ProfileAvatar } from './profile-avatar';

describe('ProfileAvatar', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ProfileAvatar],
    }).compileComponents();
  });

  it('renders the profile photo when one is available', () => {
    const fixture = TestBed.createComponent(ProfileAvatar);
    fixture.componentRef.setInput('displayName', 'Ala');
    fixture.componentRef.setInput('photoUrl', '/api/users/1/photo');
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('img')?.getAttribute('src')).toBe(
      '/api/users/1/photo',
    );
  });

  it('falls back to the display-name initial if the photo cannot load', () => {
    const fixture = TestBed.createComponent(ProfileAvatar);
    fixture.componentRef.setInput('displayName', 'Ala');
    fixture.componentRef.setInput('photoUrl', '/api/users/1/photo');
    fixture.detectChanges();
    fixture.nativeElement.querySelector('img')?.dispatchEvent(new Event('error'));
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('img')).toBeFalsy();
    expect(fixture.nativeElement.textContent.trim()).toBe('A');
  });
});
