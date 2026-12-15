import { afterEach, expect, it, vi } from 'vitest';
import { act, render, screen, waitFor } from '@testing-library/react';
import { LiveProvider, useOnLive } from '../context/LiveContext.jsx';
import { ToastProvider } from '../context/ToastContext.jsx';
import { liveApi } from '../services/api.js';

afterEach(() => vi.useRealTimers());

it('announces a new bank payment once and tells the page to reload', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true });
  const reply = (id, text) => ({ data: { connected: true, lastTransactionId: id, lastPayment: text } });
  const status = vi.spyOn(liveApi, 'status').mockResolvedValue(reply('1', 'old'));
  const reload = vi.fn();
  const Page = () => {
    useOnLive(reload);
    return null;
  };
  render(<ToastProvider><LiveProvider><Page /></LiveProvider></ToastProvider>);
  await waitFor(() => expect(status).toHaveBeenCalledTimes(1));
  await act(() => vi.advanceTimersByTimeAsync(15000));
  expect(reload).not.toHaveBeenCalled();

  status.mockResolvedValue(reply('2', '₹250 paid · Swiggy'));
  await act(() => vi.advanceTimersByTimeAsync(15000));
  expect(await screen.findByText('₹250 paid · Swiggy')).toBeInTheDocument();
  await act(() => vi.advanceTimersByTimeAsync(15000));
  expect(reload).toHaveBeenCalledTimes(1);
});
