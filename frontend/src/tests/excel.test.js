import { describe, expect, it } from 'vitest';
import { utils, write } from 'xlsx';
import { readStatement } from '../services/statement/index.js';

const fileOf = (content, name) => new File([content], name);
const rows = [['My Bank'], [], ['Txn Date', 'Description', 'Ref No./Cheque No.', 'Debit', 'Credit', 'Balance'],
  [{ t: 'n', v: 45992, z: 'dd/mm/yyyy' }, 'TO TRANSFER-UPI/DR/533512345678/ZOMATO/HDFC/zomato@hdfc/UPI', '', 250.5, null, 9749.5], ['02/12/2025', 'INTEREST', '', null, 1250, 10999.5]];

describe('Excel statements', () => {
  for (const type of ['xlsx', 'biff8']) {
    it(`reads ${type}, including real date cells`, async () => {
      const book = utils.book_new();
      utils.book_append_sheet(book, utils.aoa_to_sheet([['Notes']]), 'Cover');
      utils.book_append_sheet(book, utils.aoa_to_sheet(rows), 'Statement');
      const r = await readStatement(fileOf(write(book, { type: 'array', bookType: type }), 'statement.xls'));
      expect(r.balance).toBe('ok');
      expect(r.rows.map((x) => [x.date, x.title, x.type, x.amount])).toEqual([['2025-12-01', 'Zomato', 'expense', 250.5], ['2025-12-02', 'Interest', 'income', 1250]]);
      expect(r.rows[0].reference).toBe('533512345678');
    });
  }

  it('reads a web page or plain text named .xls, keeping the day first', async () => {
    const html = '<html><table><tr><th>Date</th><th>Narration</th><th>Debit</th><th>Credit</th></tr><tr><td>05/12/2025</td><td>Tea</td><td>20.00</td><td></td></tr></table></html>';
    const text = 'Date\tNarration\tDebit\tCredit\n05/12/2025\tTea\t20.00\t\n';
    for (const s of [html, text]) expect((await readStatement(fileOf(s, 'a.xls'))).rows).toMatchObject([{ date: '2025-12-05', title: 'Tea', amount: 20, type: 'expense' }]);
  });
});
