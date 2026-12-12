import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { BillService } from './bill.service';
import { Bill } from '../dtos/bill';
import { Globals } from '../global/globals';

describe('BillService', () => {
  let service: BillService;
  let http: HttpTestingController;
  let url: string;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(BillService);
    http = TestBed.inject(HttpTestingController);
    url = TestBed.inject(Globals).backendUri + '/bills';
  });

  afterEach(() => {
    http.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('sends an idempotency key with the normal checkout request', () => {
    const bill = { paidAt: '2099-05-01T12:00:00', dishes: [] } as Bill;
    const key = '8a05a1ef-5368-466e-a13c-e54cfdbd0c77';
    service.buyDishes(bill, key).subscribe();

    const req = http.expectOne(url);
    expect(req.request.method).toBe('POST');
    expect(req.request.headers.get('Idempotency-Key')).toBe(key);
    expect(req.request.body).toBe(bill);
    req.flush([]);
  });

  it('retains the existing HTTP contract for callers without a key', () => {
    const bill = { paidAt: '2099-05-01T12:00:00', dishes: [] } as Bill;
    service.buyDishes(bill).subscribe();

    const req = http.expectOne(url);
    expect(req.request.headers.has('Idempotency-Key')).toBeFalse();
    req.flush([]);
  });
});
