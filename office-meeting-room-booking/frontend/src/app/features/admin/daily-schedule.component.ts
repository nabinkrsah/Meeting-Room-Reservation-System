import { CommonModule } from '@angular/common';
import { Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { BookingsApiService } from '../../core/api/bookings-api.service';
import { BookingResponse } from '../../core/models/booking.model';
import { LocationSummary } from '../../core/models/room.model';
import { VenueTimePipe } from '../../shared/pipes/venue-time.pipe';

function todayIso(): string {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

@Component({
  selector: 'app-daily-schedule',
  standalone: true,
  imports: [CommonModule, FormsModule, VenueTimePipe],
  templateUrl: './daily-schedule.component.html',
  styleUrl: './daily-schedule.component.css'
})
export class DailyScheduleComponent {
  readonly locations = input.required<LocationSummary[]>();

  private readonly bookingsApi = inject(BookingsApiService);

  readonly selectedLocation = signal<string | null>(null);
  readonly selectedDate = signal<string>(todayIso());
  readonly loading = signal(false);
  readonly bookings = signal<BookingResponse[]>([]);

  setLocation(code: string): void {
    this.selectedLocation.set(code);
    this.search();
  }

  setDate(date: string): void {
    this.selectedDate.set(date);
    this.search();
  }

  search(): void {
    const location = this.selectedLocation();
    const date = this.selectedDate();
    if (!location || !date) {
      return;
    }
    this.loading.set(true);
    this.bookingsApi
      .getLocationBookings(location, date)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (bookings) => this.bookings.set(bookings)
      });
  }

  venueTimezoneOf(booking: BookingResponse): string {
    return booking.venueTimezone;
  }
}
