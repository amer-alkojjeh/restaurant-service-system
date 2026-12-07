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
  it('should use the calendar day when generating an invoice identifier', () => {
    const dateTime = new Date(2026, 11, 7, 9, 8, 6, 5);
    expect(service.getDateTimeStringForInvoiceId(dateTime)).toBe('20261207090806005');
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

});
