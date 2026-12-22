import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CreateRoomRequest, LocationSummary, RoomsResponse } from '../models/room.model';

@Injectable({ providedIn: 'root' })
export class RoomsApiService {
  constructor(private readonly http: HttpClient) {}

  getLocations(): Observable<LocationSummary[]> {
    return this.http.get<LocationSummary[]>(`${environment.apiBaseUrl}/locations`);
  }

  getRooms(location: string, date: string): Observable<RoomsResponse> {
    return this.http.get<RoomsResponse>(`${environment.apiBaseUrl}/rooms`, {
      params: { location, date }
    });
  }

  createRoom(request: CreateRoomRequest): Observable<unknown> {
    return this.http.post(`${environment.apiBaseUrl}/rooms`, request);
  }
}
