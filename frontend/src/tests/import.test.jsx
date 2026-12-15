import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import ImportStatement from '../pages/ImportStatement.jsx';
import { aiApi, statementsApi } from '../services/api.js';

vi.mock('../context/CategoriesContext.jsx', () => ({ useCategories: () => ({ categories: { expense: ['Food', 'Other Expenses'], income: ['Salary', 'Other Income'] } }) }));

const file = new File(['Date,Narration,Debit,Credit\n01/12/2025,Swiggy,250,\n02/12/2025,Tea,20,\n03/12/2025,Asha,,500\n04/12/2025,Old one,75,\n'], 'bank.csv', { type: 'text/csv' });

describe('Import statement', () => {
  beforeEach(() => {
    vi.spyOn(statementsApi, 'check').mockResolvedValue({ data: [
      { category: 'Food', duplicate: null }, { category: 'Food', duplicate: { kind: 'similar', title: 'Chai', date: '2025-12-02T06:30:00Z' } },
      { category: 'Other Income', duplicate: null }, { category: 'Other Expenses', duplicate: { kind: 'same', title: 'Old one', date: '2025-12-04T06:30:00Z' } },
    ] });
    vi.spyOn(statementsApi, 'save').mockResolvedValue({ data: { imported: 2, skipped: 0 } });
    vi.spyOn(aiApi, 'review').mockResolvedValue({ data: {
      from: '2025-12-01', to: '2025-12-03', totals: { totalIncome: 500, totalExpense: 250, netSavings: 250 }, categories: [], payees: [],
      advice: [{ kind: 'warning', category: 'reduce', title: 'Cut back on Food first', message: 'Less food.' }],
    } });
  });

  it('saves only what the user reviewed and ticked', async () => {
    const user = userEvent.setup();
    render(<MemoryRouter><ImportStatement /></MemoryRouter>);
    await user.upload(screen.getByLabelText('Statement file'), file);

    await screen.findByText('2 selected');
    expect(statementsApi.save).not.toHaveBeenCalled();
    expect(screen.getByLabelText('Include Tea')).not.toBeChecked();
    expect(screen.getByLabelText('Include Old one')).toBeDisabled();
    expect(screen.getByText(/Looks like "Chai"/)).toBeInTheDocument();

    const names = screen.getAllByLabelText('Name');
    await user.clear(names[0]);
    expect(screen.getByRole('button', { name: /Save 2/ })).toBeDisabled();
    await user.type(names[0], 'Dinner');
    await user.click(screen.getByRole('button', { name: /Save 2/ }));

    await screen.findByText('2 transactions saved');
    const sent = statementsApi.save.mock.calls[0][0];
    expect(sent.map((r) => [r.title, r.amount, r.type, r.category, r.date])).toEqual([['Dinner', 250, 'expense', 'Food', '2025-12-01'], ['Asha', 500, 'income', 'Other Income', '2025-12-03']]);

    expect(await screen.findByText('Cut back on Food first')).toBeInTheDocument();
    expect(aiApi.review).toHaveBeenCalledWith({ from: '2025-12-01', to: '2025-12-03' });
    expect(screen.getByRole('link', { name: /Set a budget/ })).toHaveAttribute('href', '/budgets');
  });

  it('explains a file it cannot use', async () => {
    render(<MemoryRouter><ImportStatement /></MemoryRouter>);
    await userEvent.setup().upload(screen.getByLabelText('Statement file'), new File(['name,age\nAsha,30\nRavi Kumar,31\nSomebody else,44'], 'x.csv', { type: 'text/csv' }));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(/No transactions were found/));
  });
});
