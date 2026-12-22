import { TestBed } from '@angular/core/testing';
import { BookingIntentService } from './booking-intent.service';

describe('BookingIntentService', () => {
  let service: BookingIntentService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(BookingIntentService);
  });

  it('reuses the same key for retries of the same room+slot', () => {
    const first = service.keyFor('room-1', 'slot-1');
    const second = service.keyFor('room-1', 'slot-1');
    expect(second).toBe(first);
  });

  it('generates a new key when a different slot is selected', () => {
    const first = service.keyFor('room-1', 'slot-1');
    const second = service.keyFor('room-1', 'slot-2');
    expect(second).not.toBe(first);
  });

  it('generates a new key after clear()', () => {
    const first = service.keyFor('room-1', 'slot-1');
    service.clear();
    const second = service.keyFor('room-1', 'slot-1');
    expect(second).not.toBe(first);
  });
});
