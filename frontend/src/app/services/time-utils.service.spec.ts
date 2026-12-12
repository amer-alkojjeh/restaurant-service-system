import { TestBed } from '@angular/core/testing';

import { TimeUtilsService } from './time-utils.service';

describe('TimeUtilsService', () => {
  let service: TimeUtilsService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(TimeUtilsService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('should apply the Vienna winter offset', () => {
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date('2026-01-15T12:34:00.000Z'));

    expect(service.getCurrentLocalTimeAsIsoString()).toBe('2026-01-15T13:34');

    jasmine.clock().uninstall();
  });

  it('should apply the Vienna summer daylight-saving offset', () => {
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date('2026-07-15T12:34:00.000Z'));

    expect(service.getCurrentLocalTimeAsIsoString()).toBe('2026-07-15T14:34');

    jasmine.clock().uninstall();
  });

  it('should preserve Vienna winter wall-clock time when formatting reservations', () => {
    expect(service.formatRestaurantLocalDateTime('2026-01-15T12:34:00'))
      .toBe('Jan 15, 2026, 12:34 PM');
  });

  it('should preserve Vienna summer wall-clock time when formatting reservations', () => {
    expect(service.formatRestaurantLocalDateTime('2026-07-15T12:34:00'))
      .toBe('Jul 15, 2026, 12:34 PM');
  });

  it('should never produce minute 60 at the end of the day', () => {
    expect(service.getMinutesRoundedUpToNextQuarterOfHour(23, 59)).toBe(59);
  });

  it('should cap an end time exactly at midnight to the final same-day minute', () => {
    expect(service.getEndTimeByStartTimeAndOffsetInMinutes('23:30', 30)).toBe('23:59');
  });

  it('should create a Vienna-local timestamp without a UTC suffix', () => {
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date('2026-01-15T12:34:56.789Z'));

    expect(service.getCurrentLocalDateTimeAsIsoString()).toBe('2026-01-15T13:34:56.789');

    jasmine.clock().uninstall();
  });

});
