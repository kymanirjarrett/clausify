import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { ContractsService, MAX_UPLOAD_BYTES, downloadName, formatBytes, validatePdf } from './contracts.service';

const file = (name: string, size: number, type = 'application/pdf') =>
  ({ name, size, type }) as File;

describe('validatePdf', () => {
  it('accepts a PDF within the limit', () => {
    expect(validatePdf(file('nda.pdf', 2048))).toBeNull();
    expect(validatePdf(file('scan.PDF', 2048, ''))).toBeNull();
  });

  it('rejects other file types', () => {
    expect(validatePdf(file('contract.docx', 2048, 'application/msword'))).toBe('Only PDF files are supported.');
  });

  it('rejects files over 10 MB and empty files', () => {
    expect(validatePdf(file('big.pdf', MAX_UPLOAD_BYTES + 1))).toBe('Files must be 10 MB or smaller.');
    expect(validatePdf(file('empty.pdf', 0))).toBe('This file is empty.');
  });
});

describe('formatBytes', () => {
  it('formats sizes for the register', () => {
    expect(formatBytes(512)).toBe('512 B');
    expect(formatBytes(2048)).toBe('2 KB');
    expect(formatBytes(1_887_437)).toBe('1.8 MB');
  });
});

describe('downloadName', () => {
  it('reads the file name from Content-Disposition', () => {
    expect(downloadName('attachment; filename="Clausify_Report_NDA_v1.pdf"', 'x.pdf')).toBe('Clausify_Report_NDA_v1.pdf');
    expect(downloadName('attachment; filename=Clausify_Report_NDA.pdf', 'x.pdf')).toBe('Clausify_Report_NDA.pdf');
  });

  it('falls back when the header is missing or has no name', () => {
    expect(downloadName(null, 'Clausify_Report.pdf')).toBe('Clausify_Report.pdf');
    expect(downloadName('attachment', 'Clausify_Report.pdf')).toBe('Clausify_Report.pdf');
  });
});

describe('ContractsService.delete', () => {
  let contracts: ContractsService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    contracts = TestBed.inject(ContractsService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends DELETE for that contract and completes on 204', () => {
    let done = false;
    contracts.delete(7).subscribe({ complete: () => (done = true) });

    const request = http.expectOne('/api/contracts/7');
    expect(request.request.method).toBe('DELETE');
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(done).toBe(true);
  });

  it('passes a 404 through, so the page can show the error', () => {
    let status = 0;
    contracts.delete(99).subscribe({ error: (e: HttpErrorResponse) => (status = e.status) });

    http.expectOne('/api/contracts/99').flush(
      { title: 'Not Found', status: 404, detail: 'Contract not found.' },
      { status: 404, statusText: 'Not Found' },
    );

    expect(status).toBe(404);
  });
});
