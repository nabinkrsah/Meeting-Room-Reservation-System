import { Pipe, PipeTransform } from '@angular/core';

/**
 * Formats a plain "YYYY-MM-DD" venue-local date string for display. Deliberately avoids
 * `new Date(dateOnlyString)` + the browser's local timezone, which can shift the displayed day
 * backward or forward depending on where the browser happens to be.
 */
@Pipe({ name: 'venueDate', standalone: true })
export class VenueDatePipe implements PipeTransform {
  transform(dateOnly: string | null | undefined): string {
    if (!dateOnly) {
      return '';
    }
    const [year, month, day] = dateOnly.split('-').map(Number);
    if (!year || !month || !day) {
      return dateOnly;
    }
    const utcDate = new Date(Date.UTC(year, month - 1, day));
    return new Intl.DateTimeFormat('en-US', {
      timeZone: 'UTC',
      weekday: 'short',
      month: 'short',
      day: 'numeric',
      year: 'numeric'
    }).format(utcDate);
  }
}
