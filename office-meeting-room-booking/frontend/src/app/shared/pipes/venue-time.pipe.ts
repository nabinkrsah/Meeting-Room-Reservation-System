import { Pipe, PipeTransform } from '@angular/core';

/**
 * Formats a UTC ISO instant in the room's own IANA venue timezone, never the browser's local
 * timezone, and always makes the zone explicit (e.g. "9:00 AM PST") so traveling employees never
 * misread a meeting start time.
 */
@Pipe({ name: 'venueTime', standalone: true })
export class VenueTimePipe implements PipeTransform {
  transform(utcIso: string | null | undefined, timezone: string, includeZoneAbbreviation = true): string {
    if (!utcIso || !timezone) {
      return '';
    }
    const date = new Date(utcIso);
    if (Number.isNaN(date.getTime())) {
      return '';
    }

    const formatter = new Intl.DateTimeFormat('en-US', {
      timeZone: timezone,
      hour: 'numeric',
      minute: '2-digit',
      hour12: true,
      timeZoneName: includeZoneAbbreviation ? 'short' : undefined
    });

    return formatter.format(date);
  }
}
