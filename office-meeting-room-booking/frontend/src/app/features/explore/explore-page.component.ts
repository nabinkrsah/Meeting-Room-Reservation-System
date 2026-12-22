import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize, forkJoin } from 'rxjs';
import { BookingsApiService } from '../../core/api/bookings-api.service';
import { RoomsApiService } from '../../core/api/rooms-api.service';
import { OccupiedSlotPair } from '../../core/models/booking.model';
import { LocationSummary, RoomSummary, RoomsResponse, SlotSummary } from '../../core/models/room.model';
import { AuthSessionService } from '../../core/services/auth-session.service';
import { BookingIntentService } from '../../core/services/booking-intent.service';
import { ToastService } from '../../core/services/toast.service';
import { VenueDatePipe } from '../../shared/pipes/venue-date.pipe';
import { VenueTimePipe } from '../../shared/pipes/venue-time.pipe';

interface SlotView extends SlotSummary {
  occupied: boolean;
}

interface RoomView extends Omit<RoomSummary, 'slots'> {
  slots: SlotView[];
}

type PanelState = 'form' | 'success' | 'conflict';

function todayIso(): string {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}

@Component({
  selector: 'app-explore-page',
  standalone: true,
  imports: [CommonModule, FormsModule, ReactiveFormsModule, VenueTimePipe, VenueDatePipe],
  templateUrl: './explore-page.component.html',
  styleUrl: './explore-page.component.css'
})
export class ExplorePageComponent {
  private readonly roomsApi = inject(RoomsApiService);
  private readonly bookingsApi = inject(BookingsApiService);
  private readonly bookingIntent = inject(BookingIntentService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);
  readonly session = inject(AuthSessionService);

  readonly locations = signal<LocationSummary[]>([]);
  readonly selectedLocation = signal<string | null>(null);
  readonly selectedDate = signal<string>(todayIso());
  readonly minDate = todayIso();

  readonly loading = signal(false);
  readonly rooms = signal<RoomView[]>([]);
  readonly venueTimezone = signal<string>('');
  readonly hasSearched = signal(false);

  readonly panelOpen = signal(false);
  readonly panelState = signal<PanelState>('form');
  readonly activeRoom = signal<RoomView | null>(null);
  readonly activeSlot = signal<SlotView | null>(null);
  readonly confirming = signal(false);
  readonly lastBookingReference = signal<string | null>(null);

  readonly meetingTitleControl = this.fb.nonNullable.control('', [Validators.maxLength(140)]);

  constructor() {
    this.roomsApi.getLocations().subscribe({
      next: (locations) => {
        this.locations.set(locations);
        if (locations.length > 0) {
          this.selectedLocation.set(locations[0].locationCode);
          this.search();
        }
      }
    });
  }

  search(): void {
    const location = this.selectedLocation();
    const date = this.selectedDate();
    if (!location || !date) {
      return;
    }

    this.loading.set(true);
    this.hasSearched.set(true);

    forkJoin({
      catalog: this.roomsApi.getRooms(location, date),
      occupied: this.bookingsApi.getOccupiedSlots(location, date)
    })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: ({ catalog, occupied }) => this.applyAvailability(catalog, occupied.occupiedSlots)
      });
  }

  private applyAvailability(catalog: RoomsResponse, occupied: OccupiedSlotPair[]): void {
    this.venueTimezone.set(catalog.venueTimezone);
    const occupiedKeys = new Set(occupied.map((o) => `${o.roomId}:${o.slotId}`));

    this.rooms.set(
      catalog.rooms.map((room) => ({
        ...room,
        slots: room.slots.map((slot) => ({
          ...slot,
          occupied: occupiedKeys.has(`${room.roomId}:${slot.slotId}`)
        }))
      }))
    );
  }

  selectSlot(room: RoomView, slot: SlotView): void {
    if (slot.occupied) {
      return;
    }
    this.activeRoom.set(room);
    this.activeSlot.set(slot);
    this.panelState.set('form');
    this.meetingTitleControl.reset('');
    this.panelOpen.set(true);
  }

  closePanel(): void {
    this.panelOpen.set(false);
    this.bookingIntent.clear();
    this.activeRoom.set(null);
    this.activeSlot.set(null);
  }

  confirmBooking(): void {
    const room = this.activeRoom();
    const slot = this.activeSlot();
    if (!room || !slot || this.meetingTitleControl.invalid || this.confirming()) {
      this.meetingTitleControl.markAsTouched();
      return;
    }

    const idempotencyKey = this.bookingIntent.keyFor(room.roomId, slot.slotId);
    const meetingTitle = this.meetingTitleControl.value.trim();
    this.confirming.set(true);

    this.bookingsApi
      .createBooking({ roomId: room.roomId, slotId: slot.slotId, meetingTitle: meetingTitle || undefined }, idempotencyKey)
      .pipe(finalize(() => this.confirming.set(false)))
      .subscribe({
        next: (response) => {
          const booking = response.body;
          this.lastBookingReference.set(booking?.bookingReference ?? null);
          this.panelState.set('success');
          this.bookingIntent.clear();
          this.toast.success(`Booking confirmed — ${booking?.bookingReference}`);
          this.search();
          setTimeout(() => this.closePanel(), 1800);
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 409) {
            this.panelState.set('conflict');
            this.search();
          }
        }
      });
  }

  pickAnotherSlot(): void {
    this.closePanel();
  }

  amenitiesLabel(amenities: string[]): string {
    return amenities.length ? amenities.join(' · ') : 'No listed amenities';
  }
}
