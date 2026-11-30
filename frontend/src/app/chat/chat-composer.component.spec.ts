import { TestBed } from '@angular/core/testing';
import { FormControl, FormGroup, Validators } from '@angular/forms';
import { ChatComposerComponent } from './chat-composer.component';

describe('ChatComposerComponent', () => {
  it('keeps the message input focused when the send button is pressed', async () => {
    await TestBed.configureTestingModule({ imports: [ChatComposerComponent] }).compileComponents();
    const fixture = TestBed.createComponent(ChatComposerComponent);
    const form = new FormGroup({
      content: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
    });
    form.controls.content.setValue('Cześć');
    fixture.componentRef.setInput('form', form);
    fixture.componentRef.setInput('connected', true);
    fixture.componentInstance.submitRequested.subscribe(() => form.reset());
    document.body.appendChild(fixture.nativeElement);
    fixture.detectChanges();

    try {
      const input = fixture.nativeElement.querySelector('textarea') as HTMLTextAreaElement;
      const button = fixture.nativeElement.querySelector('.chat-send-button') as HTMLButtonElement;
      input.focus();
      const pointerDown = new MouseEvent('pointerdown', { bubbles: true, cancelable: true });
      button.dispatchEvent(pointerDown);
      button.click();
      fixture.detectChanges();

      expect(pointerDown.defaultPrevented).toBe(true);
      expect(document.activeElement).toBe(input);
      expect(form.controls.content.value).toBe('');
    } finally {
      fixture.nativeElement.remove();
      fixture.destroy();
    }
  });
});
