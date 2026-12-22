export type BookingStatus = 'CONFIRMED' | 'CANCELLED';

export interface BookingResponse {
  id: string;
  bookingReference: string;
  roomId: string;
  slotId: string;
  locationCode: string;
  roomName: string;
  venueTimezone: string;
  slotDate: string;
  slotStartUtc: string;
  slotEndUtc: string;
  meetingTitle: string | null;
  organizerEmail: string;
  status: BookingStatus;
  createdAt: string;
  cancelledAt: string | null;
}

export interface OccupiedSlotPair {
  roomId: string;
  slotId: string;
}

export interface OccupiedSlotsResponse {
  locationCode: string;
  date: string;
  occupiedSlots: OccupiedSlotPair[];
}

export interface CreateBookingRequest {
  roomId: string;
  slotId: string;
  meetingTitle?: string;
}
