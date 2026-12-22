import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { RoomsApiService } from '../../core/api/rooms-api.service';
import { LocationSummary } from '../../core/models/room.model';
import { AddRoomFormComponent } from './add-room-form.component';
import { DailyScheduleComponent } from './daily-schedule.component';

@Component({
  selector: 'app-admin-page',
  standalone: true,
  imports: [CommonModule, AddRoomFormComponent, DailyScheduleComponent],
  templateUrl: './admin-page.component.html',
  styleUrl: './admin-page.component.css'
})
export class AdminPageComponent {
  private readonly roomsApi = inject(RoomsApiService);

  readonly locations = signal<LocationSummary[]>([]);

  constructor() {
    this.roomsApi.getLocations().subscribe({
      next: (locations) => this.locations.set(locations)
    });
  }
}
