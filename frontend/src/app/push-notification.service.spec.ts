import { describePushError } from './push-notification.service';

describe('describePushError', () => {
  it('includes the name and message from a browser push exception', () => {
    const error = new DOMException('Subscription is not allowed', 'NotAllowedError');

    expect(describePushError(error)).toBe(
      'Nie udało się skonfigurować powiadomień: NotAllowedError: Subscription is not allowed',
    );
  });
});
