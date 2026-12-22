import { Injectable } from '@angular/core';

/**
 * Owns the Idempotency-Key lifecycle for a single booking attempt (FR-03). The key is generated
 * once when the employee opens the Instant Booking panel for a specific room+slot and reused for
 * every retry of that same attempt. Selecting a different slot, or a successful/replayed
 * response, clears it so the next attempt gets a fresh key.
 */
@Injectable({ providedIn: 'root' })
export class BookingIntentService {
  private key: string | null = null;
  private roomId: string | null = null;
  private slotId: string | null = null;

  keyFor(roomId: string, slotId: string): string {
    if (this.key && this.roomId === roomId && this.slotId === slotId) {
      return this.key;
    }
    this.key = crypto.randomUUID();
    this.roomId = roomId;
    this.slotId = slotId;
    return this.key;
  }

  clear(): void {
    this.key = null;
    this.roomId = null;
    this.slotId = null;
  }
}
