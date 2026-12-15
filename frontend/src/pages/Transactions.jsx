import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { FileUp, Plus, Search, Pencil, Trash2, ScanLine, Download, Paperclip, ArrowLeftRight, X } from 'lucide-react';
import { fetchImageUrl, parseError, reportsApi, transactionsApi } from '../services/api.js';
import { useAsync, useDebounce } from '../hooks/useAsync.js';
import { ConfirmDialog, EmptyState, ErrorState, Loading, Modal, Pagination } from '../components/ui.jsx';
import TransactionForm from '../components/TransactionForm.jsx';
import ReceiptScanner from '../components/ReceiptScanner.jsx';
import { useCategories } from '../context/CategoriesContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { CategoryIcon } from '../utils/categories.jsx';
import { formatDate, money, signedMoney } from '../utils/format.js';

export { downloadBlob } from '../utils/download.js';
import { useOnLive } from '../context/LiveContext.jsx';
import { downloadBlob } from '../utils/download.js';

const dayLabel = (d) => {
  const x = new Date(d);
  const today = new Date();
  const y = new Date();
  y.setDate(today.getDate() - 1);
  if (x.toDateString() === today.toDateString()) return 'Today';
  if (x.toDateString() === y.toDateString()) return 'Yesterday';
  return formatDate(x, { weekday: 'short', day: 'numeric', month: 'short', year: x.getFullYear() === today.getFullYear() ? undefined : 'numeric' });
};

/** Group rows by day when sorted by date; otherwise one flat group. */
function groupRows(rows, byDate) {
  if (!byDate) return [{ key: 'all', items: rows }];
  const groups = [];
  for (const t of rows) {
    const key = new Date(t.date).toDateString();
    let g = groups[groups.length - 1];
    if (!g || g.key !== key) {
      g = { key, label: dayLabel(t.date), items: [], net: 0 };
      groups.push(g);
    }
    g.items.push(t);
    g.net += t.type === 'income' ? t.amount : -t.amount;
  }
  return groups;
}

export default function Transactions() {
  const { categories } = useCategories();
  const toast = useToast();
  const [filters, setFilters] = useState({ search: '', type: '', category: '', from: '', to: '', sortBy: 'date', order: 'desc', page: 1, limit: 20 });
  const search = useDebounce(filters.search);
  const [editing, setEditing] = useState(null);
  const [formOpen, setFormOpen] = useState(false);
  const [scanOpen, setScanOpen] = useState(false);
  const [deleting, setDeleting] = useState(null);
  const [deleteBusy, setDeleteBusy] = useState(false);
  const [viewing, setViewing] = useState(null);

  const params = Object.fromEntries(Object.entries({ ...filters, search }).filter(([, v]) => v !== ''));
  const { data, loading, error, reload } = useAsync(() => transactionsApi.list(params), [JSON.stringify(params)]);

  const set = (k) => (e) => setFilters((f) => ({ ...f, [k]: e.target.value, page: 1, ...(k === 'type' ? { category: '' } : {}) }));
  const activeFilters = filters.search || filters.type || filters.category || filters.from || filters.to;
  useOnLive(reload);
  const changed = () => {
    reload();
    window.dispatchEvent(new Event('data:changed'));
  };

  async function confirmDelete() {
    setDeleteBusy(true);
    try {
      await transactionsApi.remove(deleting._id);
      toast.success('Transaction deleted');
      setDeleting(null);
      changed();
    } catch (err) {
      toast.error(parseError(err).message);
    } finally {
      setDeleteBusy(false);
    }
  }

  async function exportCsv() {
    try {
      const { search: s, type, category, from, to } = params;
      const res = await reportsApi.exportCsv({ search: s, type, category, from, to });
      downloadBlob(res.data, `spendwise-transactions-${new Date().toISOString().slice(0, 10)}.csv`);
    } catch (err) {
      toast.error(parseError(err).message);
    }
  }

  const catOptions = filters.type ? categories?.[filters.type] || [] : [...(categories?.expense || []), ...(categories?.income || [])];

  return (
    <>
      <div className="page-header">
        <div>
          <h1>Transactions</h1>
          <p>Every rupee in and out, searchable and filterable.</p>
        </div>
        <div className="page-actions">
          <button className="btn btn-secondary" onClick={exportCsv}>
            <Download size={16} /> Export CSV
          </button>
          <Link className="btn btn-secondary" to="/import">
            <FileUp size={16} /> Add bank statement
          </Link>
          <button className="btn btn-secondary" onClick={() => setScanOpen(true)}>
            <ScanLine size={16} /> Scan receipt
          </button>
          <button className="btn btn-secondary" onClick={() => { setEditing({ type: 'income' }); setFormOpen(true); }}>
            <Plus size={16} /> Income
          </button>
          <button className="btn btn-primary" onClick={() => { setEditing({ type: 'expense' }); setFormOpen(true); }}>
            <Plus size={16} /> Expense
          </button>
        </div>
      </div>

      <div className="card">
        <div className="toolbar">
          <div className="search">
            <Search size={16} />
            <input className="input" placeholder="Search title, description or category…" value={filters.search} onChange={set('search')} aria-label="Search transactions" />
          </div>
          <select className="select" value={filters.type} onChange={set('type')} aria-label="Filter by type">
            <option value="">All types</option>
            <option value="income">Income</option>
            <option value="expense">Expense</option>
          </select>
          <select className="select" value={filters.category} onChange={set('category')} aria-label="Filter by category">
            <option value="">All categories</option>
            {catOptions.map((c) => <option key={c}>{c}</option>)}
          </select>
          <select className="select" value={`${filters.sortBy}:${filters.order}`} aria-label="Sort" onChange={(e) => { const [sortBy, order] = e.target.value.split(':'); setFilters((f) => ({ ...f, sortBy, order, page: 1 })); }}>
            <option value="date:desc">Newest first</option>
            <option value="date:asc">Oldest first</option>
            <option value="amount:desc">Highest amount</option>
            <option value="amount:asc">Lowest amount</option>
            <option value="title:asc">Name A–Z</option>
          </select>
          <input type="date" className="input" value={filters.from} onChange={set('from')} aria-label="From date" max={filters.to || undefined} />
          <input type="date" className="input" value={filters.to} onChange={set('to')} aria-label="To date" min={filters.from || undefined} />
          {activeFilters && (
            <button className="btn btn-ghost" onClick={() => setFilters((f) => ({ ...f, search: '', type: '', category: '', from: '', to: '', page: 1 }))}>
              <X size={15} /> Clear
            </button>
          )}
        </div>

        <div className="chip-scroll" role="group" aria-label="Quick category filter">
          <button className={`chip ${!filters.category ? 'active' : ''}`} onClick={() => setFilters((f) => ({ ...f, category: '', page: 1 }))}>All</button>
          {catOptions.map((c) => (
            <button key={c} className={`chip ${filters.category === c ? 'active' : ''}`} onClick={() => setFilters((f) => ({ ...f, category: f.category === c ? '' : c, page: 1 }))}>{c}</button>
          ))}
        </div>

        {error ? (
          <ErrorState message={error} onRetry={reload} />
        ) : loading && !data ? (
          <Loading />
        ) : !data?.data?.length ? (
          <EmptyState
            icon={ArrowLeftRight}
            title={activeFilters ? 'No matching transactions' : 'No transactions yet'}
            message={activeFilters ? 'Try different filters or clear them.' : 'Add your first income or expense to get started.'}
            action={!activeFilters && <button className="btn btn-primary" onClick={() => setFormOpen(true)}><Plus size={16} /> Add transaction</button>}
          />
        ) : (
          <>
            <div style={{ opacity: loading ? 0.6 : 1, transition: 'opacity .15s' }}>
              {groupRows(data.data, filters.sortBy === 'date').map((grp) => (
                <div key={grp.key}>
                  {grp.label && (
                    <div className="list-group-label">
                      <span>{grp.label}</span>
                      <span className="num">{grp.net >= 0 ? '+' : '−'}{money(Math.abs(grp.net))}</span>
                    </div>
                  )}
                  <div className="list">
                    {grp.items.map((t) => (
                      <div className="list-item clickable" key={t._id} onClick={() => setViewing(t)} role="button" tabIndex={0} onKeyDown={(e) => e.key === 'Enter' && setViewing(t)}>
                        <CategoryIcon name={t.category} />
                        <div className="grow">
                          <div className="title row" style={{ gap: 6 }}>
                            {t.title} {t.receiptUrl && <Paperclip size={13} className="muted" aria-label="Has receipt" />}
                          </div>
                          <div className="meta">
                            {t.category} · {t.paymentMethod}
                            {!grp.label && ` · ${formatDate(t.date)}`}
                            {t.description ? ` · ${t.description.slice(0, 50)}` : ''}
                          </div>
                        </div>
                        <div className={`amount ${t.type}`}>{signedMoney(t.amount, t.type)}</div>
                        <div className="row desktop-only" style={{ gap: 2 }} onClick={(e) => e.stopPropagation()}>
                          <button className="icon-btn sm" aria-label={`Edit ${t.title}`} onClick={() => { setEditing(t); setFormOpen(true); }}><Pencil size={15} /></button>
                          <button className="icon-btn sm danger" aria-label={`Delete ${t.title}`} onClick={() => setDeleting(t)}><Trash2 size={15} /></button>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              ))}
            </div>
            <Pagination meta={data.meta} onPage={(page) => setFilters((f) => ({ ...f, page }))} />
          </>
        )}
      </div>

      <TransactionForm open={formOpen} initial={editing} onClose={() => setFormOpen(false)} onSaved={changed} />
      <ReceiptScanner open={scanOpen} onClose={() => setScanOpen(false)} onSaved={changed} />
      <ConfirmDialog open={!!deleting} loading={deleteBusy} title="Delete transaction?" message={deleting ? `"${deleting.title}" (${money(deleting.amount)}) will be permanently deleted.` : ''} onConfirm={confirmDelete} onClose={() => setDeleting(null)} />
      <TransactionDetails tx={viewing} onClose={() => setViewing(null)} onEdit={(t) => { setViewing(null); setEditing(t); setFormOpen(true); }} onDelete={(t) => { setViewing(null); setDeleting(t); }} />
    </>
  );
}

function TransactionDetails({ tx, onClose, onEdit, onDelete }) {
  const [img, setImg] = useState(null);
  const [imgError, setImgError] = useState(false);
  useEffect(() => {
    setImg(null);
    setImgError(false);
    if (!tx?.receiptUrl) return undefined;
    let url;
    fetchImageUrl(tx.receiptUrl).then((u) => { url = u; setImg(u); }).catch(() => setImgError(true));
    return () => url && URL.revokeObjectURL(url);
  }, [tx]);
  if (!tx) return null;
  return (
    <Modal open title="Transaction details" onClose={onClose} footer={<><button className="btn btn-ghost" style={{ color: 'var(--negative)', marginRight: 'auto' }} onClick={() => onDelete(tx)}><Trash2 size={15} /> Delete</button><button className="btn btn-secondary" onClick={onClose}>Close</button><button className="btn btn-primary" onClick={() => onEdit(tx)}><Pencil size={15} /> Edit</button></>}>
      <div className="row" style={{ marginBottom: 20 }}>
        <CategoryIcon name={tx.category} />
        <div>
          <div style={{ fontWeight: 600, fontSize: 16 }}>{tx.title}</div>
          <div className={`amount ${tx.type}`} style={{ fontSize: 26 }}>{signedMoney(tx.amount, tx.type)}</div>
        </div>
      </div>
      <dl className="kv">
        <dt>Type</dt><dd style={{ textTransform: 'capitalize' }}>{tx.type}</dd>
        <dt>Category</dt><dd>{tx.category}</dd>
        <dt>Date</dt><dd>{formatDate(tx.date, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })}</dd>
        <dt>Payment method</dt><dd>{tx.paymentMethod}</dd>
        <dt>Description</dt><dd>{tx.description || <span className="muted">—</span>}</dd>
        <dt>Added</dt><dd>{formatDate(tx.createdAt)}</dd>
      </dl>
      {tx.receiptUrl && (
        <div style={{ marginTop: 20 }}>
          <div style={{ fontWeight: 600, marginBottom: 8 }}>Receipt</div>
          {img ? <img src={img} alt="Receipt" className="receipt-preview" /> : imgError ? <p className="muted">Receipt image could not be loaded.</p> : <Loading label="Loading receipt…" />}
        </div>
      )}
    </Modal>
  );
}
