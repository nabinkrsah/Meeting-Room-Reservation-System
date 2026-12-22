import { HttpClient, HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { BookingResponse, CreateBookingRequest, OccupiedSlotsResponse } from '../models/booking.model';

@Injectable({ providedIn: 'root' })
export class BookingsApiService {
  private readonly baseUrl = `${environment.apiBaseUrl}/bookings`;

  constructor(private readonly http: HttpClient) {}

  getOccupiedSlots(location: string, date: string): Observable<OccupiedSlotsResponse> {
    return this.http.get<OccupiedSlotsResponse>(`${this.baseUrl}/occupied-slots`, {
      params: { location, date }
    });
  }

  createBooking(request: CreateBookingRequest, idempotencyKey: string): Observable<HttpResponse<BookingResponse>> {
    return this.http.post<BookingResponse>(this.baseUrl, request, {
      headers: { 'Idempotency-Key': idempotencyKey },
      observe: 'response'
    });
  }

  getMyBookings(): Observable<BookingResponse[]> {
    return this.http.get<BookingResponse[]>(this.baseUrl, { params: { scope: 'MINE' } });
  }

  getLocationBookings(location: string, date: string): Observable<BookingResponse[]> {
    return this.http.get<BookingResponse[]>(this.baseUrl, {
      params: { scope: 'LOCATION', location, date }
    });
  }

  cancelBooking(id: string): Observable<BookingResponse> {
    return this.http.patch<BookingResponse>(`${this.baseUrl}/${id}/cancel`, {});
  }
}
