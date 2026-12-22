import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { finalize } from 'rxjs';
import { BookingsApiService } from '../../core/api/bookings-api.service';
import { BookingResponse } from '../../core/models/booking.model';
import { ToastService } from '../../core/services/toast.service';
import { VenueDatePipe } from '../../shared/pipes/venue-date.pipe';
import { VenueTimePipe } from '../../shared/pipes/venue-time.pipe';

@Component({
  selector: 'app-my-bookings-page',
  standalone: true,
  imports: [CommonModule, VenueTimePipe, VenueDatePipe],
  templateUrl: './my-bookings-page.component.html',
  styleUrl: './my-bookings-page.component.css'
})
export class MyBookingsPageComponent {
  private readonly bookingsApi = inject(BookingsApiService);
  private readonly toast = inject(ToastService);

  readonly loading = signal(true);
  readonly bookings = signal<BookingResponse[]>([]);
  readonly pendingCancel = signal<BookingResponse | null>(null);
  readonly cancelling = signal(false);

  constructor() {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.bookingsApi
      .getMyBookings()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (bookings) => this.bookings.set(bookings)
      });
  }

  isUpcomingConfirmed(booking: BookingResponse): boolean {
    return booking.status === 'CONFIRMED' && new Date(booking.slotEndUtc).getTime() > Date.now();
  }

  requestCancel(booking: BookingResponse): void {
    this.pendingCancel.set(booking);
  }

  dismissCancelDialog(): void {
    this.pendingCancel.set(null);
  }

  confirmCancel(): void {
    const booking = this.pendingCancel();
    if (!booking || this.cancelling()) {
      return;
    }
    this.cancelling.set(true);

    this.bookingsApi
      .cancelBooking(booking.id)
      .pipe(finalize(() => this.cancelling.set(false)))
      .subscribe({
        next: () => {
          this.toast.success('Meeting cancelled. The slot is open again.');
          this.pendingCancel.set(null);
          this.load();
        }
      });
  }
}
