import { describe, expect, it } from 'vitest';
import { cleanTitle, leadingDate, parseLines, readAmount, referenceOf } from '../services/statement/parse.js';
import { gridToLines, readCsv } from '../services/statement/csv.js';
import { itemsToLines } from '../services/statement/layout.js';

const csv = (text) => parseLines(gridToLines(readCsv(text)), { grid: true });

/** Builds PDF-like text pieces. right: true lines the text up on its right edge, as banks do with amounts. */
const W = 5;
const put = (x, y, str, right) => ({ str, width: str.length * W, height: 9, transform: [9, 0, 0, 9, right ? x - str.length * W : x, 800 - y] });
const pdf = (items, page) => parseLines(itemsToLines(items, page));

describe('statement building blocks', () => {
  it('reads the date formats banks use, day first', () => {
    for (const s of ['05/12/2025', '05-12-25', '5 Dec 2025', '05-DEC-25', '2025-12-05', '05 Dec, 2025', 'Dec 05, 2025', '05/12/2025 10:32:11']) expect(leadingDate(s)).toEqual({ date: '2025-12-05', rest: '' });
    expect(leadingDate('05/12/25 UPI-SWIGGY')).toEqual({ date: '2025-12-05', rest: 'UPI-SWIGGY' });
    for (const s of ['31/02/2025', '12 people', 'March', '05/12/2999', '1,200.00']) expect(leadingDate(s)).toBeNull();
  });

  it('reads amounts with signs and Cr/Dr marks', () => {
    expect(readAmount('1,25,000.50')).toEqual({ value: 125000.5, sign: 0 });
    expect(readAmount('₹250')).toEqual({ value: 250, sign: 0 });
    expect(readAmount('250.00 Dr')).toEqual({ value: 250, sign: -1 });
    expect(readAmount('250.00 (Cr)')).toEqual({ value: 250, sign: 1 });
    expect(readAmount('-99.5')).toEqual({ value: 99.5, sign: -1 });
    expect(readAmount('(99.50)')).toEqual({ value: 99.5, sign: -1 });
    for (const s of ['', 'UPI', '533512345678', '12/05']) expect(readAmount(s)).toBeNull();
  });

  it('turns bank narrations into names', () => {
    expect(cleanTitle('UPI-SWIGGY-SWIGGY8@YBL-YESB0YBLUPI-533512345678-PAYMENT')).toBe('Swiggy');
    expect(cleanTitle('UPI/DR/533512345678/RAVI KUM/SBIN/ravi@oksbi/Payment')).toBe('Ravi Kum');
    expect(cleanTitle('TO TRANSFER-UPI/DR/533512345678/ZOMATO/HDFC/zomato@hdfc/UPI')).toBe('Zomato');
    expect(cleanTitle('NEFT CR-CITI0000001-ACME SOFTWARE LTD-SALARY-CITIN25123456789')).toBe('Acme Software Ltd');
    expect(cleanTitle('POS 416021XXXXXX1234 BIG BAZAAR')).toBe('Big Bazaar');
    expect(cleanTitle('ATM WDL 1234 MG ROAD')).toBe('Cash withdrawal');
    expect(cleanTitle('Interest credited')).toBe('Interest credited');
    expect(cleanTitle('')).toBe('Bank transaction');
  });

  it('keeps only references that other statements share', () => {
    expect(referenceOf('0000533512345678')).toBe('533512345678');
    expect(referenceOf('', 'UPI/DR/533512345678/RAVI')).toBe('533512345678');
    expect(referenceOf('', 'UPI-SWIGGY-5335 12345678-PAYMENT')).toBe('533512345678');
    expect(cleanTitle('NEFT CR-CITI0000001-ACME SOFTWARE LTD- CITIN25123456789 SALARY DEC')).toBe('Acme Software Ltd');
    expect(referenceOf('000123', 'CHQ PAID')).toBeNull();
    expect(referenceOf('', 'NEFT-CITIN25123456789-ACME')).toBe('CITIN25123456789');
  });
});

describe('CSV statements', () => {
  it('reads separate debit and credit columns and proves them with the balance', () => {
    const r = csv(`Account No,XXXX1234\n\nDate,Narration,Chq./Ref.No.,Value Dt,Withdrawal Amt.,Deposit Amt.,Closing Balance
01/12/2025,"UPI-SWIGGY-SWIGGY8@YBL-YESB0YBLUPI-533512345678-PAY, NOW",0000533512345678,01/12/2025,250.00,,"9,750.00"
02/12/2025,NEFT CR-CITI0000001-ACME LTD-SAL,CITIN25123456789,02/12/2025,,"50,000.00","59,750.00"
Total,,,,250.00,"50,000.00",`);
    expect(r.balance).toBe('ok');
    expect(r.rows).toHaveLength(2);
    expect(r.rows[0]).toMatchObject({ date: '2025-12-01', title: 'Swiggy', amount: 250, type: 'expense', paymentMethod: 'UPI', reference: '533512345678', unsure: false });
    expect(r.rows[1]).toMatchObject({ amount: 50000, type: 'income', title: 'Acme Ltd' });
  });

  it('reads one amount column with a Dr/Cr column, newest first, tab separated', () => {
    const r = csv('Txn Date\tDescription\tAmount\tDr/Cr\tBalance\n03-Dec-2025\tRent\t8000.00\tDR\t2000.00\n02-Dec-2025\tRefund\t500.00\tCR\t10000.00');
    expect(r.rows.map((x) => x.type)).toEqual(['expense', 'income']);
    expect(r.balance).toBe('ok');
  });

  it('works out money in and out from the balance, and says when it cannot', () => {
    const r = csv('Date,Details,Amount,Balance\n01/12/2025,First,100.00,1000.00\n02/12/2025,Shop,200.00,800.00\n03/12/2025,Gift,50.00,850.00');
    expect(r.rows.map((x) => [x.type, x.unsure])).toEqual([['expense', true], ['expense', false], ['income', false]]);
  });

  it('warns when the balance does not add up', () => {
    expect(csv('Date,Details,Debit,Credit,Balance\n01/12/2025,A,100,,900\n02/12/2025,B,100,,700').balance).toBe('mismatch');
  });

  it('treats minus as money out', () => {
    expect(csv('Date,Description,Amount\n01/12/2025,Shop,-100.00\n02/12/2025,Gift,50.00').rows.map((x) => x.type)).toEqual(['expense', 'income']);
  });

  it('refuses files that are not statements', () => {
    expect(() => csv('name,age\nAsha,30\nRavi,31\nSomebody Else,45\nAnother Person,50')).toThrow(/No transactions/);
    expect(() => csv('')).toThrow(/no readable text/);
  });
});

describe('PDF layouts', () => {
  const head = (y) => [put(30, y, 'Date'), put(150, y, 'Narration'), put(330, y, 'Chq./Ref.No.'), put(420, y, 'Withdrawal'), put(420, y + 10, 'Amt.'), put(490, y, 'Deposit'), put(490, y + 10, 'Amt.'), put(560, y, 'Closing Balance')];

  it('reads columns by position, wrapped narrations and page footers', () => {
    const r = pdf([
      put(30, 20, 'HDFC BANK'), put(30, 40, 'Statement of account From 01/12/2025 To 31/12/2025'), ...head(80),
      put(30, 110, '01/12/25'), put(80, 110, 'UPI-SWIGGY-SWIGGY8@YBL-YES'), put(330, 110, '0000533512345678'), put(470, 110, '250.00', true), put(635, 110, '9,750.00', true),
      put(80, 121, 'B0YBLUPI-PAYMENT FROM PHONE'),
      put(30, 140, '02/12/25'), put(80, 140, 'NEFT CR-CITI0000001-ACME LTD'), put(330, 140, 'CITIN25123456789'), put(530, 140, '50,000.00', true), put(635, 140, '59,750.00', true),
      put(30, 152, 'Page 1 of 1 This is a computer generated statement'),
    ]);
    expect(r.balance).toBe('ok');
    expect(r.rows).toHaveLength(2);
    expect(r.rows[0]).toMatchObject({ title: 'Swiggy', amount: 250, type: 'expense', reference: '533512345678' });
    expect(r.rows[0].description).toContain('PAYMENT FROM PHONE');
    expect(r.rows[1]).toMatchObject({ amount: 50000, type: 'income' });
    expect(r.rows[1].description).not.toMatch(/Page/);
  });

  it('is not confused by account details above the table', () => {
    const r = pdf([put(30, 60, 'Account No : 50100XXXXXX123   Statement From : 01/12/2025 To : 10/12/2025'), ...head(85),
      put(30, 110, '02/12/25'), put(80, 110, 'NEFT CR-CITI0000001-ACME LTD-'), put(330, 110, 'CITIN25123456789'), put(530, 110, '50,000.00', true), put(635, 110, '50,000.00', true), put(80, 120, 'SALARY DEC')]);
    expect(r.rows).toMatchObject([{ title: 'Acme Ltd', type: 'income', reference: 'CITIN25123456789' }]);
  });

  it('falls back to plain lines when there are no headings', () => {
    const r = pdf([put(30, 20, 'Opening Balance 1,000.00'), put(30, 40, '01/12/2025 Tea stall 20.00 980.00'), put(30, 60, '02/12/2025 Cash deposit 500.00 1,480.00')]);
    expect(r.rows.map((x) => [x.title, x.type, x.amount])).toEqual([['Tea stall', 'expense', 20], ['Cash deposit', 'income', 500]]);
    expect(r.balance).toBe('ok');
  });

  it('reads a Google Pay statement', () => {
    const r = pdf([
      put(30, 20, 'Google Pay'), put(30, 35, 'Transaction statement period 01 December 2025 - 31 December 2025'), put(30, 60, 'Date & time'), put(150, 60, 'Transaction details'), put(500, 60, 'Amount'),
      put(30, 90, '01 Dec, 2025'), put(150, 90, 'Paid to SWIGGY 24'), put(540, 90, '₹1,250', true), put(30, 102, '10:32 AM'), put(150, 102, 'UPI Transaction ID: 533512345678'), put(150, 114, 'Paid by HDFC Bank 1234'),
      put(30, 140, '02 Dec, 2025'), put(150, 140, 'Received from Asha Rao'), put(540, 140, '₹500.50', true), put(30, 152, '09:05 PM'), put(150, 152, 'UPI Transaction ID: 533612345678'), put(150, 164, 'Paid to HDFC Bank 1234'),
      put(30, 190, '03 Dec, 2025'), put(150, 190, 'Self transfer to SBI 9999'), put(540, 190, '₹100', true), put(150, 202, 'UPI Transaction ID: 533712345678'),
    ]);
    expect(r.source).toBe('Google Pay');
    expect(r.rows).toHaveLength(3);
    expect(r.rows[0]).toMatchObject({ date: '2025-12-01', title: 'Swiggy 24', amount: 1250, type: 'expense', reference: '533512345678', paymentMethod: 'UPI', selfTransfer: false });
    expect(r.rows[1]).toMatchObject({ title: 'Asha Rao', amount: 500.5, type: 'income' });
    expect(r.rows[2].selfTransfer).toBe(true);
  });

  it('explains scanned pictures', () => {
    expect(() => pdf([])).toThrow(/scanned picture/);
  });
});
