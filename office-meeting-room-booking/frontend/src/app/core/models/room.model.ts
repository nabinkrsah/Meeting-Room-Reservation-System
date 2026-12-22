export interface LocationSummary {
  locationCode: string;
  locationName: string;
  timezone: string;
}

export interface SlotSummary {
  slotId: string;
  slotDate: string;
  startTimeUtc: string;
  endTimeUtc: string;
}

export interface RoomSummary {
  roomId: string;
  name: string;
  floor: string | null;
  capacity: number;
  amenities: string[];
  slots: SlotSummary[];
}

export interface RoomsResponse {
  locationCode: string;
  locationName: string;
  venueTimezone: string;
  date: string;
  rooms: RoomSummary[];
}

export interface SlotWindowRequest {
  localStartTime: string;
  localEndTime: string;
}

export interface CreateRoomRequest {
  locationCode: string;
  name: string;
  floor?: string;
  capacity: number;
  amenities: string[];
  slotDate: string;
  slots: SlotWindowRequest[];
}
