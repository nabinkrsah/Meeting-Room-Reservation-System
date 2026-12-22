import { CommonModule } from '@angular/common';
import { Component, inject, input, signal } from '@angular/core';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { finalize } from 'rxjs';
import { RoomsApiService } from '../../core/api/rooms-api.service';
import { LocationSummary } from '../../core/models/room.model';
import { ToastService } from '../../core/services/toast.service';

@Component({
  selector: 'app-add-room-form',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './add-room-form.component.html',
  styleUrl: './add-room-form.component.css'
})
export class AddRoomFormComponent {
  readonly locations = input.required<LocationSummary[]>();

  private readonly fb = inject(FormBuilder);
  private readonly roomsApi = inject(RoomsApiService);
  private readonly toast = inject(ToastService);

  readonly saving = signal(false);

  readonly form = this.fb.nonNullable.group({
    locationCode: ['', Validators.required],
    name: ['', [Validators.required, Validators.maxLength(100)]],
    floor: ['', Validators.maxLength(32)],
    capacity: [4, [Validators.required, Validators.min(1)]],
    amenities: [''],
    slotDate: [this.todayIso(), Validators.required],
    slots: this.fb.array([this.buildSlotGroup('09:00', '10:00')])
  });

  get slotsArray(): FormArray {
    return this.form.controls.slots;
  }

  addSlotRow(): void {
    this.slotsArray.push(this.buildSlotGroup('', ''));
  }

  removeSlotRow(index: number): void {
    if (this.slotsArray.length > 1) {
      this.slotsArray.removeAt(index);
    }
  }

  submit(): void {
    if (this.form.invalid || this.saving()) {
      this.form.markAllAsTouched();
      return;
    }

    const raw = this.form.getRawValue();
    const amenities = raw.amenities
      .split(',')
      .map((a) => a.trim())
      .filter((a) => a.length > 0);

    this.saving.set(true);
    this.roomsApi
      .createRoom({
        locationCode: raw.locationCode,
        name: raw.name,
        floor: raw.floor || undefined,
        capacity: raw.capacity,
        amenities,
        slotDate: raw.slotDate,
        slots: raw.slots.map((s) => ({ localStartTime: s.localStartTime, localEndTime: s.localEndTime }))
      })
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: () => {
          this.toast.success(`Room "${raw.name}" created with ${raw.slots.length} slot(s).`);
          this.resetForm();
        }
      });
  }

  private resetForm(): void {
    const locationCode = this.form.controls.locationCode.value;
    this.form.reset({
      locationCode,
      name: '',
      floor: '',
      capacity: 4,
      amenities: '',
      slotDate: this.todayIso()
    });
    while (this.slotsArray.length > 1) {
      this.slotsArray.removeAt(0);
    }
    this.slotsArray.at(0).reset({ localStartTime: '09:00', localEndTime: '10:00' });
  }

  private buildSlotGroup(start: string, end: string) {
    return this.fb.nonNullable.group({
      localStartTime: [start, Validators.required],
      localEndTime: [end, Validators.required]
    });
  }

  private todayIso(): string {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  }
}
